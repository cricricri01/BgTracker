package fr.perso.bgtracker;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Donne en lecture, a l'appli choisie seulement, le fichier d'export ou la mise a jour telechargee, et rien d'autre. */
public class ShareProvider extends ContentProvider {
    static final String NAME = "BGTracker-parties.bgt"; static final Uri URI = Uri.parse("content://fr.perso.bgtracker.share/" + NAME);
    private static final String APK = "BGTracker.apk", APK_TYPE = "application/vnd.android.package-archive"; private static final Uri APK_URI = Uri.parse("content://fr.perso.bgtracker.share/" + APK);
    private File of(Uri u) { return URI.equals(u) ? file(getContext()) : APK_URI.equals(u) ? Update.file(getContext()) : null; }
    /** Ouvre l'installateur d'Android, qui demande confirmation et verifie la signature. */
    static void install(Context c, File f) { c.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(APK_URI, APK_TYPE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK)); }
    static File file(Context c) { return new File(c.getCacheDir(), NAME); }
    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException { File f = of(u); if (f == null || !"r".equals(mode)) throw new FileNotFoundException(); return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY); }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { File f = of(u); if (f == null) return null; MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}); c.addRow(new Object[]{f.getName(), f.length()}); return c; }
    @Override public String getType(Uri u) { return APK_URI.equals(u) ? APK_TYPE : "application/octet-stream"; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
