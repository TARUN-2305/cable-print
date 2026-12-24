package home.cableprint;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Small HTTP/1.1 client that runs over any byte pipe. The DeskJet speaks HTTP over USB. */
final class Http {
    interface Pipe {
        /** Returns the number of bytes read, or a value below 1 if nothing came in time. */
        int read(byte[] b, int timeoutMs) throws IOException;
        void write(byte[] b) throws IOException;
    }
    static final class Reply {
        int code; String head = ""; byte[] body = new byte[0];
        String text() { return new String(body, StandardCharsets.UTF_8); }
        String header(String name) {
            for (String l : head.split("\r\n")) {
                int c = l.indexOf(':');
                if (c > 0 && l.substring(0, c).trim().equalsIgnoreCase(name)) return l.substring(c + 1).trim();
            }
            return null;
        }
    }
    private static final int MAX_BODY = 80 << 20;
    private final Pipe pipe;
    private final byte[] buf = new byte[16384];
    private int pos, end;

    Http(Pipe p) { pipe = p; }

    /** Throws away anything left over from an earlier, interrupted request. */
    void drain() throws IOException { pos = end = 0; for (int i = 0; i < 2000 && pipe.read(buf, 200) > 0; i++) { } }

    Reply get(String path, int timeoutMs) throws IOException { return ask("GET", path, null, timeoutMs); }

    Reply ask(String method, String path, String xml, int timeoutMs) throws IOException {
        byte[] body = xml == null ? new byte[0] : xml.getBytes(StandardCharsets.UTF_8);
        String h = method + " " + path + " HTTP/1.1\r\nHost: localhost\r\nUser-Agent: CablePrint\r\nAccept: */*\r\n"
            + (xml == null ? "" : "Content-Type: text/xml\r\nContent-Length: " + body.length + "\r\n") + "\r\n";
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(h.getBytes(StandardCharsets.ISO_8859_1)); o.write(body);
        pipe.write(o.toByteArray());
        Reply r = new Reply();
        do {
            StringBuilder head = new StringBuilder(); String l;
            do { l = line(timeoutMs); } while (l.isEmpty());
            if (!l.startsWith("HTTP/")) throw new IOException("Unexpected answer: " + l);
            String[] w = l.split(" ");
            try { r.code = Integer.parseInt(w[1]); } catch (RuntimeException e) { throw new IOException("Unexpected answer: " + l); }
            head.append(l).append("\r\n");
            while (!(l = line(timeoutMs)).isEmpty()) head.append(l).append("\r\n");
            r.head = head.toString();
        } while (r.code == 100);
        String te = r.header("Transfer-Encoding"), cl = r.header("Content-Length");
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        if (te != null && te.toLowerCase(Locale.ROOT).contains("chunked")) {
            for (;;) {
                String z = line(timeoutMs); int n;
                try { n = Integer.parseInt(z.split(";")[0].trim(), 16); } catch (NumberFormatException e) { throw new IOException("Broken data from the scanner"); }
                if (n == 0) { while (!line(timeoutMs).isEmpty()) { } break; }
                copy(b, n, timeoutMs);
                if (!line(timeoutMs).isEmpty()) throw new IOException("Broken data from the scanner");
            }
        } else if (cl != null) {
            try { copy(b, Integer.parseInt(cl), timeoutMs); } catch (NumberFormatException e) { throw new IOException("Broken data from the scanner"); }
        }
        r.body = b.toByteArray();
        return r;
    }
    private void fill(int ms) throws IOException {
        pos = 0; end = 0;
        for (int empty = 0; end <= 0; ) {           // a zero-length packet is legal, so allow a few
            end = pipe.read(buf, ms);
            if (end < 0 || (end == 0 && ++empty > 5)) { end = 0; throw new IOException("The scanner stopped answering"); }
        }
    }
    private void copy(ByteArrayOutputStream o, int n, int ms) throws IOException {
        if (n < 0 || o.size() + (long) n > MAX_BODY) throw new IOException("Too much data from the scanner");
        while (n > 0) { if (pos >= end) fill(ms); int k = Math.min(n, end - pos); o.write(buf, pos, k); pos += k; n -= k; }
    }
    private String line(int ms) throws IOException {
        StringBuilder s = new StringBuilder();
        for (;;) {
            if (pos >= end) fill(ms);
            char c = (char) (buf[pos++] & 0xFF);
            if (c == '\n') { int n = s.length(); if (n > 0 && s.charAt(n - 1) == '\r') s.setLength(n - 1); return s.toString(); }
            s.append(c);
            if (s.length() > 8192) throw new IOException("Broken data from the scanner");
        }
    }
}