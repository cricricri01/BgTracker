package fr.perso.bgtracker;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Donne en lecture, a l'appli choisie seulement, le fichier d'export et rien d'autre. */
public class ShareProvider extends ContentProvider {
    static final String NAME = "BGTracker-parties.bgt"; static final Uri URI = Uri.parse("content://fr.perso.bgtracker.share/" + NAME);
    static File file(Context c) { return new File(c.getCacheDir(), NAME); }
    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException { if (!URI.equals(u) || !"r".equals(mode)) throw new FileNotFoundException(); return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.MODE_READ_ONLY); }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { if (!URI.equals(u)) return null; MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}); c.addRow(new Object[]{NAME, file(getContext()).length()}); return c; }
    @Override public String getType(Uri u) { return "application/octet-stream"; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
