package com.winlator.s1;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class S1Log {
    private S1Log() {}
    private static final SimpleDateFormat DAY = new SimpleDateFormat("yyyyMMdd", Locale.US);
    private static final SimpleDateFormat TS = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private static File session;

    public static File launcherFile() { return new File(S1Paths.logs(), "launcher-" + DAY.format(new Date()) + ".log"); }

    /** New game session log: logs/game-YYYYMMDD-HHMMSS.log (Wine + Box64 output). */
    public static synchronized File newSession() {
        session = new File(S1Paths.logs(), "game-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".log");
        return session;
    }

    public static synchronized void game(String line) { append(session, line); }
    public static synchronized void i(String msg) { append(launcherFile(), TS.format(new Date()) + " I " + msg); }
    public static synchronized void e(String msg, Throwable t) {
        append(launcherFile(), TS.format(new Date()) + " E " + msg + (t != null ? "\n" + android.util.Log.getStackTraceString(t) : ""));
    }

    private static void append(File f, String line) {
        if (f == null) return;
        try { S1Paths.logs().mkdirs(); try (FileWriter w = new FileWriter(f, true)) { w.write(line); w.write('\n'); } }
        catch (Exception ignored) {}
    }
}
