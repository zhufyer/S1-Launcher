package ir.zhufan.s1launcher;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Runs the game through a pluggable compatibility runtime (Box64 + Wine + DXVK, built from open-source
 * releases). The launcher only knows the "runtime contract": runtime/launch.sh receives S1_* variables
 * and is responsible for starting the display, wineserver and the game.
 */
public final class RuntimeManager {
    private final Context ctx;
    private Process proc;

    public RuntimeManager(Context c) { ctx = c; }

    public File home() { return Paths.runtimeHome(ctx); }
    public boolean installed() { return new File(home(), "launch.sh").isFile(); }

    public String describe() {
        File m = new File(home(), "manifest.properties");
        if (!m.isFile()) return installed() ? "runtime" : null;
        Properties pr = new Properties();
        try (InputStream in = new FileInputStream(m)) { pr.load(in); } catch (Exception ignored) {}
        return pr.getProperty("name", "runtime") + " " + pr.getProperty("version", "")
            + " · box64 " + pr.getProperty("box64", "?") + " · wine " + pr.getProperty("wine", "?")
            + " · dxvk " + pr.getProperty("dxvk", "?");
    }

    /** Finds runtime.tar(.gz) in game/schedule_I/runtime and unpacks it to private storage. */
    public File findPackage() {
        File[] fs = Paths.runtimeDrop().listFiles();
        if (fs == null) return null;
        for (File f : fs) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (n.endsWith(".tar") || n.endsWith(".tar.gz") || n.endsWith(".tgz")) return f;
        }
        return null;
    }

    public void install(File pkg, TarExtractor.Progress p) throws Exception {
        File h = home();
        deleteTree(h);
        h.mkdirs();
        Log.i("Installing runtime from " + pkg);
        TarExtractor.extract(pkg, h, p);
        new File(h, "launch.sh").setExecutable(true, false);
        if (!installed()) throw new IllegalStateException("runtime package has no launch.sh");
        Log.i("Runtime installed: " + describe());
    }

    /** Saves: <prefix>/drive_c/users/steamuser/AppData/LocalLow/TVGS/Schedule I -> game/schedule_I/Saves */
    public void linkSaves() throws Exception {
        File parent = new File(Paths.prefix(ctx), "drive_c/users/steamuser/AppData/LocalLow/TVGS");
        parent.mkdirs();
        File link = new File(parent, "Schedule I");
        String target = Paths.saves().getAbsolutePath();
        try {
            String cur = android.system.Os.readlink(link.getAbsolutePath());
            if (target.equals(cur)) return;
        } catch (Exception ignored) {}
        if (link.isDirectory()) { // migrate saves Wine wrote before the link existed
            File[] fs = link.listFiles();
            if (fs != null) for (File f : fs) f.renameTo(new File(Paths.saves(), f.getName()));
            deleteTree(link);
        } else link.delete();
        android.system.Os.symlink(target, link.getAbsolutePath());
        Log.i("Saves linked -> " + target);
    }

    public boolean running() { return proc != null && proc.isAlive(); }

    public void stop() {
        if (proc != null) { proc.destroy(); Log.i("Game process stopped by user"); }
    }

    public interface Exit { void on(int code); }

    public void launch(Settings s, Exit exit) throws Exception {
        Paths.ensure();
        linkSaves();
        Paths.cache(ctx).mkdirs();
        String ts = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        File log = new File(Paths.logs(), "game-" + ts + ".log");

        ProcessBuilder pb = new ProcessBuilder("/system/bin/sh", new File(home(), "launch.sh").getAbsolutePath());
        pb.directory(home());
        pb.redirectErrorStream(true);
        pb.redirectOutput(log);
        Map<String, String> env = pb.environment();
        String res = Settings.RESOLUTIONS[s.resolution()];
        env.put("S1_RUNTIME", home().getAbsolutePath());
        env.put("S1_GAME_DIR", Paths.game().getAbsolutePath());
        env.put("S1_EXE", GameVerifier.EXE);
        env.put("S1_SAVES", Paths.saves().getAbsolutePath());
        env.put("S1_LOGS", Paths.logs().getAbsolutePath());
        env.put("S1_CACHE", Paths.cache(ctx).getAbsolutePath());
        env.put("S1_RESOLUTION", res);
        env.put("S1_BOX64_PRESET", Settings.BOX64_KEYS[s.box64Preset()]);
        env.put("S1_GAME_LANG", LangPack.active());
        if (!"en".equals(LangPack.active())) env.put("WINEDLLOVERRIDES_EXTRA", "winhttp=n,b");
        env.put("S1_STEAM_MODE", s.steamMode() == 0 ? "client" : "direct");
        env.put("S1_DISPLAY_APP", s.displayApp());
        env.put("S1_TMP", ctx.getCacheDir().getAbsolutePath());
        env.put("HOME", ctx.getFilesDir().getAbsolutePath());
        env.put("USER", "steamuser");
        env.put("WINEPREFIX", Paths.prefix(ctx).getAbsolutePath());
        env.put("WINEDEBUG", "-all,err+all");
        env.put("DXVK_LOG_PATH", Paths.logs().getAbsolutePath());
        env.put("DXVK_STATE_CACHE_PATH", Paths.cache(ctx).getAbsolutePath());
        env.put("DXVK_HUD", s.dxvkHud() ? "fps,frametimes,gpuload,memory" : "0");
        env.put("BOX64_LOG", "1");

        Log.i("Launching " + GameVerifier.EXE + " res=" + res + " preset=" + env.get("S1_BOX64_PRESET")
            + " steam=" + env.get("S1_STEAM_MODE") + " log=" + log.getName());
        proc = pb.start();
        final Process p = proc;
        new Thread(() -> {
            int code = -1;
            try { code = p.waitFor(); } catch (InterruptedException ignored) {}
            Log.i("Game process exited with code " + code);
            exit.on(code);
        }, "s1-wait").start();
    }

    static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        try { // do not follow symlinks (Saves!)
            if (android.system.OsConstants.S_ISLNK(android.system.Os.lstat(f.getAbsolutePath()).st_mode)) { f.delete(); return; }
        } catch (Exception ignored) {}
        File[] fs = f.listFiles();
        if (fs != null) for (File c : fs) deleteTree(c);
        f.delete();
    }

    static void copy(File a, File b) throws Exception {
        try (InputStream in = new FileInputStream(a); OutputStream out = new FileOutputStream(b)) {
            byte[] buf = new byte[1 << 16]; int r; while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        }
    }
}
