package ir.zhufan.s1launcher;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Writes to logs/launcher-YYYYMMDD.log in shared storage. */
public final class Log {
    private Log() {}
    private static final SimpleDateFormat DAY = new SimpleDateFormat("yyyyMMdd", Locale.US);
    private static final SimpleDateFormat TS  = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);

    public static File file() {
        return new File(Paths.logs(), "launcher-" + DAY.format(new Date()) + ".log");
    }

    public static synchronized void i(String msg) { write("I", msg, null); }
    public static synchronized void e(String msg, Throwable t) { write("E", msg, t); }

    private static void write(String lvl, String msg, Throwable t) {
        android.util.Log.println(lvl.equals("E") ? android.util.Log.ERROR : android.util.Log.INFO, "S1Launcher", msg);
        try {
            Paths.logs().mkdirs();
            try (FileWriter w = new FileWriter(file(), true)) {
                w.write(TS.format(new Date()) + " " + lvl + " " + msg + "\n");
                if (t != null) w.write(android.util.Log.getStackTraceString(t) + "\n");
            }
        } catch (Exception ignored) {}
    }
}
