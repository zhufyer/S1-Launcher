package com.winlator.s1;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import androidx.core.content.FileProvider;
import com.winlator.container.Container;
import com.winlator.core.FileUtils;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Crash reports + one-tap "share logs" zip (logs/, crash reports, device + container info). */
public final class S1Report {
    private S1Report() {}

    private static String ts() { return new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()); }

    public static String deviceInfo(Context c) {
        DeviceProfile d = DeviceProfile.get(c);
        String ver = "?";
        try { ver = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception ignored) {}
        S1Settings s = new S1Settings(c);
        return "App: " + ver + "\n"
            + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")\n"
            + "Android: " + Build.VERSION.RELEASE + " SDK " + Build.VERSION.SDK_INT + " · " + Build.DISPLAY + "\n"
            + "SoC: " + d.socModel + " · vendor " + d.vendor + "\n"
            + "GPU: " + d.gpuName + " · " + d.gpu + "\n"
            + "RAM: " + d.ramMb + " MB · big cores " + d.bigCores + "\n"
            + "Profile: " + d.profileName + "\n"
            + "Settings: res=" + s.resolution() + " driver=" + s.driver() + " (" + s.resolvedDriver() + ") box64=" + s.box64()
            + " fps=" + s.fpsLimit() + " bigCores=" + s.bigCoresOnly() + " hud=" + s.hudMode() + " steamFirst=" + s.steamFirst()
            + " gameLang=" + LangPack.active() + "\n";
    }

    public static void writeLaunchInfo(Context c, Container ct) {
        try (FileWriter w = new FileWriter(new File(S1Paths.logs(), "last-launch.txt"))) {
            w.write("Launch " + ts() + "\n" + deviceInfo(c));
            w.write("Container " + ct.id + ": screen=" + ct.getScreenSize() + " graphics=" + ct.getGraphicsDriver()
                + " cfg=" + ct.getGraphicsDriverConfig() + " dx=" + ct.getDXWrapper() + " box64=" + ct.getBox64Preset()
                + " cpus=" + ct.getCPUList() + "\nEnv: " + ct.getEnvVars() + "\nDrives: " + ct.getDrives() + "\n");
            File sc = S1Setup.shortcutFile(ct);
            if (sc.isFile()) w.write("\nShortcut:\n" + FileUtils.readString(sc));
            File bat = new File(S1Paths.root(), "s1_start.bat");
            if (bat.isFile()) w.write("\ns1_start.bat:\n" + FileUtils.readString(bat));
            GameVerifier.Result r = GameVerifier.check(S1Paths.game());
            w.write("\nGame check: ok=" + r.ok() + " missing=" + r.missing + " blocked=" + r.blocked + "\n");
        } catch (Exception e) { S1Log.e("launch info", e); }
    }

    /** Installed from S1App: writes logs/crash-*.txt for any uncaught exception, then lets Android handle it. */
    public static void installCrashHandler(Context app) {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                S1Paths.logs().mkdirs();
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                File f = new File(S1Paths.logs(), "crash-" + ts() + ".txt");
                try (FileWriter w = new FileWriter(f)) {
                    w.write("CRASH in thread " + t.getName() + "\n" + deviceInfo(app) + "\n" + sw);
                }
                app.getSharedPreferences("s1", Context.MODE_PRIVATE).edit().putString("pending_crash", f.getName()).commit();
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    /** Android 11+: records why earlier processes of the app ended (native crashes of the renderer, low memory kills…). */
    public static File collectExitReasons(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 30) return null;
        File newest = null;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            android.content.SharedPreferences sp = c.getSharedPreferences("s1", Context.MODE_PRIVATE);
            long last = sp.getLong("last_exit_ts", 0), max = last;
            java.util.List<android.app.ApplicationExitInfo> list = am.getHistoricalProcessExitReasons(c.getPackageName(), 0, 10);
            for (android.app.ApplicationExitInfo e : list) {
                if (e.getTimestamp() <= last) continue;
                max = Math.max(max, e.getTimestamp());
                int r = e.getReason();
                boolean interesting = r == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE || r == android.app.ApplicationExitInfo.REASON_CRASH
                    || r == android.app.ApplicationExitInfo.REASON_LOW_MEMORY || r == android.app.ApplicationExitInfo.REASON_ANR
                    || r == android.app.ApplicationExitInfo.REASON_SIGNALED || r == android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE
                    || r == android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE || r == android.app.ApplicationExitInfo.REASON_DEPENDENCY_DIED;
                if (!interesting) continue;
                String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date(e.getTimestamp()));
                File f = new File(S1Paths.logs(), "exit-" + stamp + ".txt");
                try (FileWriter w = new FileWriter(f)) {
                    w.write("Process exit " + stamp + "\nreason=" + reasonName(r) + " (" + r + ") status=" + e.getStatus()
                        + "\nprocess=" + e.getProcessName() + " importance=" + e.getImportance()
                        + "\npss=" + e.getPss() + " KB rss=" + e.getRss() + " KB\ndescription=" + e.getDescription() + "\n\n" + deviceInfo(c));
                }
                try (java.io.InputStream in = e.getTraceInputStream()) {
                    if (in != null) {
                        File t = new File(S1Paths.logs(), "exit-" + stamp + (r == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE ? "-tombstone.pb" : "-trace.txt"));
                        try (FileOutputStream out = new FileOutputStream(t)) { byte[] b = new byte[1 << 16]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n); }
                    }
                } catch (Exception ignored) {}
                S1Log.i("Recorded process exit: " + reasonName(r) + " " + e.getDescription());
                if (r == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE || r == android.app.ApplicationExitInfo.REASON_ANR)
                    sp.edit().putBoolean("last_exit_bad", true).apply();
                newest = f;
            }
            sp.edit().putLong("last_exit_ts", max).apply();
        } catch (Exception ex) { S1Log.e("exit reasons", ex); }
        return newest;
    }

    private static String reasonName(int r) {
        switch (r) {
            case 1: return "EXIT_SELF"; case 2: return "SIGNALED"; case 3: return "LOW_MEMORY"; case 4: return "CRASH";
            case 5: return "CRASH_NATIVE"; case 6: return "ANR"; case 7: return "INITIALIZATION_FAILURE"; case 8: return "PERMISSION_CHANGE";
            case 9: return "EXCESSIVE_RESOURCE_USAGE"; case 10: return "USER_REQUESTED"; case 11: return "USER_STOPPED"; case 12: return "DEPENDENCY_DIED";
            case 13: return "OTHER"; case 14: return "FREEZER"; case 15: return "PACKAGE_STATE_CHANGE"; case 16: return "PACKAGE_UPDATED";
            default: return "UNKNOWN";
        }
    }

    public static File pendingCrash(Context c) {
        String n = c.getSharedPreferences("s1", Context.MODE_PRIVATE).getString("pending_crash", null);
        if (n == null) return null;
        c.getSharedPreferences("s1", Context.MODE_PRIVATE).edit().remove("pending_crash").apply();
        File f = new File(S1Paths.logs(), n);
        return f.isFile() ? f : null;
    }

    /** Zips logs/ (+ device info) to game/schedule_I/S1-logs-*.zip and opens the share sheet. */
    public static void share(Activity a) {
        try {
            File zip = new File(S1Paths.root(), "S1-logs-" + ts() + ".zip");
            try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) {
                z.putNextEntry(new ZipEntry("device-info.txt"));
                z.write(deviceInfo(a).getBytes("UTF-8"));
                z.closeEntry();
                for (String n : new String[]{"Player.log", "Player-prev.log"}) {   // Unity log (LocalLow is linked to Saves)
                    File f = new File(S1Paths.saves(), n);
                    if (!f.isFile()) continue;
                    z.putNextEntry(new ZipEntry("unity/" + n));
                    try (FileInputStream in = new FileInputStream(f)) { byte[] b = new byte[1 << 16]; int r; while ((r = in.read(b)) > 0) z.write(b, 0, r); }
                    z.closeEntry();
                }
                File[] fs = S1Paths.logs().listFiles();
                if (fs != null) for (File f : fs) {
                    if (!f.isFile() || f.length() > 64L * 1024 * 1024) continue;
                    z.putNextEntry(new ZipEntry("logs/" + f.getName()));
                    try (FileInputStream in = new FileInputStream(f)) { byte[] b = new byte[1 << 16]; int r; while ((r = in.read(b)) > 0) z.write(b, 0, r); }
                    z.closeEntry();
                }
            }
            S1Log.i("Log bundle: " + zip.getName());
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".FileProvider", zip);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("application/zip");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.putExtra(Intent.EXTRA_SUBJECT, zip.getName());
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(i, zip.getName()));
        } catch (Exception e) {
            S1Log.e("share logs", e);
            S1Dialogs.message(a, "Logs", String.valueOf(e.getMessage()) + "\n" + S1Paths.logs().getPath());
        }
    }
}
