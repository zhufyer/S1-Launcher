package ir.zhufan.s1launcher;

import android.content.Context;
import android.os.Environment;
import java.io.File;

/** Storage layout. Shared, user-visible data lives in /storage/emulated/0/game/schedule_I. */
public final class Paths {
    private Paths() {}

    public static File root() {
        return new File(Environment.getExternalStorageDirectory(), "game/schedule_I");
    }
    /** The user's own Steam install of Schedule I (copied from PC). */
    public static File game()  { return new File(root(), "Game"); }
    /** Save games. The Wine prefix's LocalLow/TVGS/Schedule I folder points here. */
    public static File saves() { return new File(root(), "Saves"); }
    /** Launcher, Wine, Box64 and DXVK logs. */
    public static File logs()  { return new File(root(), "logs"); }
    /** Where the user drops runtime packages (runtime.tar / runtime.tar.gz). */
    public static File runtimeDrop() { return new File(root(), "runtime"); }

    /** Executables cannot run from shared storage (noexec), so the runtime is unpacked privately. */
    public static File runtimeHome(Context c) { return new File(c.getFilesDir(), "runtime"); }
    public static File prefix(Context c)      { return new File(c.getFilesDir(), "prefix"); }
    public static File cache(Context c)       { return new File(c.getCacheDir(), "shader"); }

    public static void ensure() {
        for (File f : new File[]{root(), game(), saves(), logs(), runtimeDrop()}) {
            if (!f.exists()) f.mkdirs();
        }
        File nomedia = new File(root(), ".nomedia");
        try { if (!nomedia.exists()) nomedia.createNewFile(); } catch (Exception ignored) {}
    }
}
