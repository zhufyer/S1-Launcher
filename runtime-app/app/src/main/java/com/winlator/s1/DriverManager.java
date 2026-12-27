package com.winlator.s1;

import com.winlator.core.FileUtils;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * User-added Vulkan drivers. A driver package is a .zip in game/schedule_I/drivers containing:
 *   - one or more lib*.so (built for the arm64 glibc rootfs), e.g. libvulkan_panfrost.so (PanVK),
 *     libvulkan_freedreno.so (Turnip), or a vendor/custom build
 *   - an ICD json (optional; generated if missing: {"ICD":{"api_version":"1.3.0","library_path":"<so>"}})
 * Adreno-tools packages (meta.json + libvulkan_freedreno.so) also work.
 * Selecting one installs it into the rootfs (usr/lib + usr/share/vulkan/icd.d) at game start.
 */
public final class DriverManager {
    private DriverManager() {}

    public static List<String> list() {
        List<String> out = new ArrayList<>();
        File[] fs = S1Paths.drivers().listFiles();
        if (fs != null) for (File f : fs) {
            String n = f.getName();
            if (n.toLowerCase(Locale.ROOT).endsWith(".zip")) out.add(n.substring(0, n.length() - 4));
        }
        return out;
    }

    /** Installs custom driver <name> into rootDir; returns the ICD json path inside the rootfs. */
    public static String install(String name, File rootDir) throws Exception {
        File zip = new File(S1Paths.drivers(), name + ".zip");
        File libDir = new File(rootDir, "usr/lib");
        File icdDir = new File(rootDir, "usr/share/vulkan/icd.d");
        icdDir.mkdirs();
        String so = null, icd = null;
        try (ZipInputStream zin = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry e;
            byte[] buf = new byte[1 << 16];
            while ((e = zin.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String base = new File(e.getName()).getName();
                File out;
                if (base.endsWith(".so") || base.contains(".so.")) { out = new File(libDir, base); if (so == null || base.startsWith("libvulkan")) so = base; }
                else continue;   // ICD json is always generated with the real rootfs path below
                try (OutputStream os = new FileOutputStream(out)) { int r; while ((r = zin.read(buf)) > 0) os.write(buf, 0, r); }
                FileUtils.chmod(out, 0771);
            }
        }
        if (so == null) throw new IllegalStateException("driver package has no .so");
        icd = "s1_custom_icd.json";
        FileUtils.writeString(new File(icdDir, icd),
            "{\"file_format_version\":\"1.0.1\",\"ICD\":{\"library_path\":\"" + new File(libDir, so).getAbsolutePath() + "\",\"api_version\":\"1.3.0\",\"library_arch\":\"64\"}}");
        S1Log.i("Custom driver installed: " + name + " (" + so + ")");
        return new File(icdDir, icd).getAbsolutePath();
    }

    public static final String BUILTIN_PANVK = "PanVK-Mali-r11";

    /** Copies the drivers shipped in the APK (assets/s1/*.zip) into game/schedule_I/drivers once. */
    public static void installBundled(android.content.Context c) {
        try {
            S1Paths.drivers().mkdirs();
            File dst = new File(S1Paths.drivers(), BUILTIN_PANVK + ".zip");
            if (dst.isFile()) return;
            try (InputStream in = c.getAssets().open("s1/" + BUILTIN_PANVK + ".zip")) { copyIn(in, dst.getName()); }
            S1Log.i("Bundled driver ready: " + BUILTIN_PANVK);
        } catch (Exception e) { S1Log.e("bundled driver", e); }
    }

    public static boolean isPanVK(String name) { return name != null && name.toLowerCase(Locale.ROOT).contains("panvk"); }

    public static void copyIn(InputStream in, String fileName) throws Exception {
        S1Paths.drivers().mkdirs();
        try (OutputStream os = new FileOutputStream(new File(S1Paths.drivers(), fileName))) {
            byte[] buf = new byte[1 << 16]; int r; while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
        }
    }
}
