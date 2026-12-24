package home.cableprint;

import android.hardware.usb.*;
import java.io.IOException;

/** The DeskJet 2130's scanning channel. */
final class UsbPipe implements Http.Pipe, AutoCloseable {
    static final int VENDOR = 0x03F0, PRODUCT = 0xE111;
    private final UsbDeviceConnection conn; private final UsbInterface iface;
    private UsbEndpoint in, out;

    /** kind 0 = HP's scan channel, kind 1 = its general web channel */
    UsbPipe(UsbManager m, UsbDevice d, int kind) throws IOException {
        int sub = kind == 0 ? 0xCC : 0x04, proto = kind == 0 ? 0 : 1; UsbInterface f = null;
        for (int i = 0; i < d.getInterfaceCount() && f == null; i++) {
            UsbInterface x = d.getInterface(i); UsbEndpoint a = null, b = null;
            if (x.getInterfaceClass() != 0xFF || x.getInterfaceSubclass() != sub || x.getInterfaceProtocol() != proto) continue;
            for (int e = 0; e < x.getEndpointCount(); e++) {
                UsbEndpoint p = x.getEndpoint(e);
                if (p.getType() != UsbConstants.USB_ENDPOINT_XFER_BULK) continue;
                if (p.getDirection() == UsbConstants.USB_DIR_IN) a = p; else b = p;
            }
            if (a != null && b != null) { f = x; in = a; out = b; }
        }
        if (f == null) throw new IOException("the scanner has no such channel");
        conn = m.openDevice(d);
        if (conn == null) throw new IOException("the phone could not open the scanner");
        if (!conn.claimInterface(f, true)) { conn.close(); throw new IOException("another app is using the scanner"); }
        if (f.getAlternateSetting() != 0) conn.setInterface(f);
        iface = f;
    }
    static UsbDevice find(UsbManager m) {
        for (UsbDevice d : m.getDeviceList().values()) if (d.getVendorId() == VENDOR && d.getProductId() == PRODUCT) return d;
        return null;
    }
    static String describe(UsbDevice d) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < d.getInterfaceCount(); i++) { UsbInterface x = d.getInterface(i);
            s.append(String.format("[%d.%d %02x/%02x/%02x ends %d] ", x.getId(), x.getAlternateSetting(), x.getInterfaceClass(), x.getInterfaceSubclass(), x.getInterfaceProtocol(), x.getEndpointCount())); }
        return s.toString();
    }
    @Override public int read(byte[] b, int ms) { return conn.bulkTransfer(in, b, b.length, ms); }
    @Override public void write(byte[] b) throws IOException {
        for (int o = 0; o < b.length; ) {
            int n = conn.bulkTransfer(out, b, o, Math.min(4096, b.length - o), 15000);
            if (n <= 0) throw new IOException("the scanner is not listening");
            o += n;
        }
    }
    @Override public void close() { conn.releaseInterface(iface); conn.close(); }
}