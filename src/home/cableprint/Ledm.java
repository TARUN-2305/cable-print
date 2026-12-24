package home.cableprint;

import java.io.IOException;
import java.util.regex.*;

/** HP's LEDM scanning, as used by the DeskJet 2130. Positions are in 1/300 inch. */
final class Ledm {
    interface Log { void say(String s); }
    private static final int WAIT = 45000;
    private final Http http; private final Log log;
    int width = 2550, height = 3508;

    Ledm(Http h, Log l) { http = h; log = l; }

    static String tag(String xml, String name) {
        Matcher m = Pattern.compile("<(?:\\w+:)?" + name + "(?:\\s[^>]*)?>\\s*([^<]*?)\\s*</").matcher(xml);
        return m.find() ? m.group(1) : null;
    }
    private static int num(String s, int other) { try { return Integer.parseInt(s); } catch (RuntimeException e) { return other; } }

    /** Learns the glass size and checks that the scanner is free. */
    void prepare() throws IOException {
        http.drain();
        Http.Reply c = http.get("/Scan/ScanCaps", 15000);
        log.say("ScanCaps " + c.code + ", " + c.body.length + " bytes");
        if (c.code != 200) throw new IOException("the scanner refused to describe itself (" + c.code + ")");
        String x = c.text(); int p = x.indexOf("Platen"); String q = p < 0 ? x : x.substring(p);
        int w = num(tag(q, "MaxWidth"), 0), h = num(tag(q, "MaxHeight"), 0);
        if (w >= 1000 && w <= 3600 && h >= 1000 && h <= 5200) { width = w; height = h; }
        log.say("Glass " + width + " x " + height);
        String state = null;
        for (int i = 0; i < 20; i++) {
            Http.Reply s = http.get("/Scan/Status", 15000); state = tag(s.text(), "ScannerState");
            if (i == 0 || "Idle".equals(state)) log.say("Scanner state " + s.code + " " + state);
            if ("Idle".equals(state)) return;
            pause(1000);
        }
        throw new IOException("the scanner is busy (" + state + ")");
    }

    /** Scans the whole glass once at 300 dpi and returns the JPEG. */
    byte[] scan(boolean colour) throws IOException {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><ScanSettings xmlns=\"http://www.hp.com/schemas/imaging/con/cnx/scan/2008/08/19\">"
            + "<XResolution>300</XResolution><YResolution>300</YResolution><XStart>0</XStart><Width>" + width + "</Width><YStart>0</YStart><Height>" + height + "</Height>"
            + "<Format>Jpeg</Format><CompressionQFactor>0</CompressionQFactor><ColorSpace>" + (colour ? "Color" : "Gray") + "</ColorSpace><BitDepth>8</BitDepth>"
            + "<InputSource>Platen</InputSource><InputSourceType>Platen</InputSourceType><GrayRendering>NTSC</GrayRendering>"
            + "<ToneMap><Gamma>0</Gamma><Brightness>1000</Brightness><Contrast>1000</Contrast><Highlite>0</Highlite><Shadow>0</Shadow></ToneMap>"
            + "<ContentType>Photo</ContentType></ScanSettings>";
        Http.Reply r = http.ask("POST", "/Scan/Jobs", xml, 20000);
        String job = r.header("Location");
        log.say("Scan request " + r.code + " " + job);
        if (r.code != 201 || job == null) { log.say(r.text()); throw new IOException("the scanner refused the scan (" + r.code + ")"); }
        job = job.replaceFirst("^https?://[^/]+", "");
        boolean done = false;
        try {
            String last = "", url = null, lines = null;
            for (int i = 0; i < 180 && url == null; i++) {
                String s = http.get(job, 20000).text(), st = tag(s, "JobState"), pg = tag(s, "PageState"), now = st + "/" + pg;
                if (!now.equals(last)) { log.say("Job " + now); last = now; }
                if ("Canceled".equals(st) || (pg != null && pg.startsWith("Canceled"))) throw new IOException("the scan was cancelled on the scanner");
                if ("ReadyToUpload".equals(pg)) { url = tag(s, "BinaryURL"); lines = tag(s, "ImageHeight"); if (url == null) throw new IOException("the scanner gave no picture address"); }
                else if ("Completed".equals(st) || "Aborted".equals(st)) throw new IOException("the scan ended without a picture (" + st + ")");
                else pause(500);
            }
            if (url == null) throw new IOException("the scanner took too long");
            Http.Reply p = http.get(url.replaceFirst("^https?://[^/]+", "").replace("&amp;", "&"), WAIT);
            log.say("Picture " + p.code + ", " + p.body.length + " bytes, lines " + lines);
            if (p.code != 200) throw new IOException("the scanner did not send the picture (" + p.code + ")");
            byte[] jpg = Jpeg.repair(p.body, num(lines, 0));
            done = true;
            log.say("Page is " + Jpeg.size(jpg)[0] + " x " + Jpeg.size(jpg)[1]);
            return jpg;
        } finally {
            if (!done) try {
                http.drain();
                http.ask("PUT", job, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><j:Job xmlns:j=\"http://www.hp.com/schemas/imaging/con/ledm/jobs/2009/04/30\"><j:JobState>Canceled</j:JobState></j:Job>", 5000);
            } catch (IOException e) { log.say("Cancel: " + e.getMessage()); }
        }
    }
    private static void pause(int ms) throws IOException {
        try { Thread.sleep(ms); } catch (InterruptedException e) { throw new IOException("stopped"); }
    }
}