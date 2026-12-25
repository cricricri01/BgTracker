package android.content; import java.io.*; public class ContentResolver { public InputStream openInputStream(android.net.Uri u) throws IOException { return new FileInputStream(u.toString()); } }
