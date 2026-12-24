package home.cableprint;

import android.hardware.usb.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** One open USB connection to an HP LaserJet P1007. */
final class Printer implements AutoCloseable {
    static final int VENDOR = 0x03F0, PRODUCT = 0x4817;
    private static final int CHUNK = 4096, CHUNK_TIMEOUT_MS = 60000;

    interface Progress { void at(int percent); }

    private final UsbDeviceConnection conn;
    private final UsbInterface iface;
    private final UsbEndpoint out;

    static UsbDevice find(UsbManager m) {
        for (UsbDevice d : m.getDeviceList().values())
            if (d.getVendorId() == VENDOR && d.getProductId() == PRODUCT) return d;
        return null;
    }

    Printer(UsbManager m, UsbDevice d) throws IOException {
        UsbInterface fi = null; UsbEndpoint fo = null;
        for (int i = 0; i < d.getInterfaceCount() && fo == null; i++) {
            UsbInterface x = d.getInterface(i);
            if (x.getInterfaceClass() != UsbConstants.USB_CLASS_PRINTER) continue;
            for (int e = 0; e < x.getEndpointCount(); e++) {
                UsbEndpoint p = x.getEndpoint(e);
                if (p.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK && p.getDirection() == UsbConstants.USB_DIR_OUT) { fi = x; fo = p; }
            }
        }
        if (fo == null) throw new IOException("The printer has no printing channel");
        conn = m.openDevice(d);
        if (conn == null) throw new IOException("The phone could not open the printer");
        if (!conn.claimInterface(fi, true)) { conn.close(); throw new IOException("Another app is using the printer"); }
        iface = fi; out = fo;
    }

    /** The printer's own description of itself. It contains FWVER once the start-up file is running. */
    String deviceId() {
        byte[] b = new byte[1024];
        int n = conn.controlTransfer(0xA1, 0, 0, (iface.getId() << 8) | iface.getAlternateSetting(), b, b.length, 5000);
        return n > 2 ? new String(b, 2, n - 2, StandardCharsets.ISO_8859_1).trim() : "";
    }

    /** USB printer status byte, or -1. 0x20 = no paper, 0x10 = online, 0x08 = no error. */
    int status() {
        byte[] b = new byte[1];
        return conn.controlTransfer(0xA1, 1, 0, iface.getId() << 8, b, 1, 5000) == 1 ? b[0] & 0xFF : -1;
    }

    /** Sends everything once. A failed block is never repeated, because part of it may already have arrived. */
    void send(byte[] data, Progress p) throws IOException {
        int last = -1;
        for (int o = 0; o < data.length; ) {
            int n = conn.bulkTransfer(out, data, o, Math.min(CHUNK, data.length - o), CHUNK_TIMEOUT_MS);
            if (n <= 0) throw new IOException("The printer stopped accepting data at " + o + " of " + data.length + " bytes");
            o += n;
            int pc = (int) (100L * o / data.length);
            if (pc != last) { last = pc; p.at(pc); }
        }
    }

    @Override public void close() { conn.releaseInterface(iface); conn.close(); }
}