package com.winlator.s1;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Data mods for the user's own game copy. A mod is a zip in game/schedule_I/mods whose entries are paths
 * under the game folder (e.g. "Schedule I_Data/sharedassets1.assets"). Turning it on moves each original
 * into mods/backup/<mod>/ (same storage, instant) and unpacks the mod; turning it off moves them back.
 * Nothing is uploaded or shared; the originals never leave the phone.
 */
public final class ModManager {
    private ModManager() {}
    public static final String TEXTURE_MOD = "S1-LowMemoryTextures";

    public static File dir()               { return new File(S1Paths.root(), "mods"); }
    public static File zip(String mod)     { return new File(dir(), mod + ".zip"); }
    private static File backup(String mod) { return new File(dir(), "backup/" + mod); }
    private static File marker(String mod) { return new File(backup(mod), ".active"); }

    /** One zip (mod.zip) or numbered parts mod-1.zip .. mod-N.zip, all present. */
    public static List<File> parts(String mod) {
        List<File> out = new ArrayList<>();
        if (zip(mod).isFile()) { out.add(zip(mod)); return out; }
        for (int i = 1; i <= PARTS; i++) {
            File f = new File(dir(), mod + "-" + i + ".zip");
            if (!f.isFile()) return new ArrayList<>();
            out.add(f);
        }
        return out;
    }
    public static final int PARTS = 4;
    public static boolean available(String mod) { return !parts(mod).isEmpty(); }
    public static boolean active(String mod)    { return marker(mod).isFile(); }

    public static void enable(String mod) throws Exception {
        if (active(mod)) return;
        File game = S1Paths.game(), bak = backup(mod);
        bak.mkdirs();
        List<String> done = new ArrayList<>();
        try { for (File part : parts(mod)) try (ZipFile z = new ZipFile(part)) {
            java.util.Enumeration<? extends ZipEntry> en = z.entries();
            byte[] buf = new byte[1 << 20];
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory() || e.getName().contains("..") || e.getName().endsWith(".txt")) continue;
                File target = new File(game, e.getName());
                File saved = new File(bak, e.getName());
                saved.getParentFile().mkdirs();
                if (target.isFile() && !saved.exists() && !target.renameTo(saved)) throw new IllegalStateException("cannot back up " + e.getName());
                File tmp = new File(target.getPath() + ".s1tmp");
                try (InputStream in = z.getInputStream(e); OutputStream os = new FileOutputStream(tmp)) { int r; while ((r = in.read(buf)) > 0) os.write(buf, 0, r); }
                if (!tmp.renameTo(target)) throw new IllegalStateException("cannot write " + e.getName());
                done.add(e.getName());
            }
        } } catch (Exception ex) {
            restore(mod);   // never leave the game half-modded
            throw ex;
        }
        com.winlator.core.FileUtils.writeString(marker(mod), String.join("\n", done));
        S1Log.i("Mod on: " + mod + " (" + done.size() + " files)");
    }

    public static void disable(String mod) {
        restore(mod);
        S1Log.i("Mod off: " + mod);
    }

    private static void restore(String mod) {
        File game = S1Paths.game(), bak = backup(mod);
        restoreTree(bak, bak, game);
        marker(mod).delete();
    }

    private static void restoreTree(File base, File cur, File game) {
        File[] fs = cur.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) { restoreTree(base, f, game); continue; }
            if (f.getName().equals(".active")) continue;
            String rel = base.toURI().relativize(f.toURI()).getPath();
            File target = new File(game, rel);
            target.delete();
            f.renameTo(target);
        }
    }
}
