package com.winlator.s1;

import android.os.Environment;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** /storage/emulated/0/game/schedule_I/{Game,Saves,logs,drivers,lang} */
public final class S1Paths {
    private S1Paths() {}
    public static File root()    { return new File(Environment.getExternalStorageDirectory(), "game/schedule_I"); }
    public static File game()    { return new File(root(), "Game"); }
    public static File saves()   { return new File(root(), "Saves"); }
    public static File logs()    { return new File(root(), "logs"); }
    public static File drivers() { return new File(root(), "drivers"); }
    public static File exe()     { return new File(game(), GameVerifier.EXE); }

    public static void ensure() {
        for (File f : new File[]{root(), game(), saves(), logs(), drivers(), new File(root(), "mods")}) if (!f.exists()) f.mkdirs();
        try { new File(root(), ".nomedia").createNewFile(); } catch (Exception ignored) {}
    }

    static void copy(File a, File b) throws Exception {
        try (InputStream in = new FileInputStream(a); OutputStream out = new FileOutputStream(b)) {
            byte[] buf = new byte[1 << 16]; int r; while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        }
    }
}
