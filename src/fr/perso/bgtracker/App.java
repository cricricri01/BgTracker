package fr.perso.bgtracker;

import android.app.Application;
import java.io.*;

public class App extends Application {
    @Override public void onCreate() {
        super.onCreate(); Lang.start(this);
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() { public void uncaughtException(Thread t, Throwable e) {
            try { PrintWriter w = new PrintWriter(new File(getFilesDir(), "crash.txt"), "UTF-8"); e.printStackTrace(w); w.close(); } catch (Exception ignored) { }
            if (old != null) old.uncaughtException(t, e);
        } });
    }
}
