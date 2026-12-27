package com.winlator.s1;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * Game text language. English is the game's own text. Persian comes from an optional translation pack
 * (game/schedule_I/lang/fa/...), e.g. BepInEx-IL2CPP + XUnity.AutoTranslator + a Persian font + translation
 * files. The pack is overlaid onto Game/ when Persian is selected and removed again for English, so the
 * Steam files themselves are never overwritten.
 */
public final class LangPack {
    private LangPack() {}

    public static File dir(String lang) { return new File(S1Paths.root(), "lang/" + lang); }
    private static File manifest() { return new File(S1Paths.game(), ".s1_langpack"); }

    public static boolean available(String lang) {
        if ("en".equals(lang)) return true;
        String[] l = dir(lang).list();
        return l != null && l.length > 0;
    }

    /** @return true if the requested language is active after the call. */
    public static boolean apply(String lang) throws Exception {
        remove();
        if ("en".equals(lang)) return true;
        File src = dir(lang);
        if (!available(lang)) return false;
        List<String> written = new ArrayList<>();
        overlay(src, S1Paths.game(), "", written);
        try (FileWriter w = new FileWriter(manifest())) {
            w.write("lang=" + lang + "\n");
            for (String s : written) w.write(s + "\n");
        }
        S1Log.i("Language pack '" + lang + "' applied: " + written.size() + " files");
        return true;
    }

    private static void overlay(File src, File dst, String rel, List<String> out) throws Exception {
        File[] fs = src.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String r = rel.isEmpty() ? f.getName() : rel + "/" + f.getName();
            File t = new File(dst, f.getName());
            if (f.isDirectory()) { t.mkdirs(); overlay(f, t, r, out); continue; }
            if (GameVerifier.isBlocked(f.getName())) { S1Log.i("Lang pack: refused " + r); continue; }
            if (t.exists() && !out.contains(r)) { S1Log.i("Lang pack: will not overwrite Steam file " + r); continue; }
            S1Paths.copy(f, t);
            out.add(r);
        }
    }

    public static void remove() throws Exception {
        File m = manifest();
        if (!m.isFile()) return;
        try (BufferedReader r = new BufferedReader(new FileReader(m))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("lang=")) continue;
                new File(S1Paths.game(), line).delete();
            }
        }
        m.delete();
        S1Log.i("Language pack removed");
    }

    public static String active() {
        File m = manifest();
        if (!m.isFile()) return "en";
        try (BufferedReader r = new BufferedReader(new FileReader(m))) {
            String l = r.readLine();
            return l != null && l.startsWith("lang=") ? l.substring(5) : "en";
        } catch (Exception e) { return "en"; }
    }
}
