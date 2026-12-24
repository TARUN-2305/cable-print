package home.cableprint;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Lets another app read only the files you chose to share with it. */
public class ShareProvider extends ContentProvider {
    static File dir(Context c) { File d = new File(c.getCacheDir(), "share"); d.mkdirs(); return d; }
    static Uri uri(File f) { return new Uri.Builder().scheme("content").authority("home.cableprint.share").appendPath(f.getParentFile().getName()).appendPath(f.getName()).build(); }
    private File file(Uri u) throws FileNotFoundException {
        try {
            File root = dir(getContext()).getCanonicalFile(), f = new File(root, String.join("/", u.getPathSegments())).getCanonicalFile();
            if (!f.getPath().startsWith(root.getPath() + File.separator) || !f.isFile()) throw new FileNotFoundException();
            return f;
        } catch (FileNotFoundException e) { throw e; } catch (IOException e) { throw new FileNotFoundException(); }
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return u.getPath() != null && u.getPath().endsWith(".pdf") ? "application/pdf" : "image/jpeg"; }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("read only");
        return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        if (p == null) p = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(p); MatrixCursor.RowBuilder r = c.newRow();
        try { File f = file(u); for (String k : p) r.add(OpenableColumns.DISPLAY_NAME.equals(k) ? f.getName() : OpenableColumns.SIZE.equals(k) ? (Object) f.length() : null); }
        catch (FileNotFoundException e) { return new MatrixCursor(p); }
        return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}