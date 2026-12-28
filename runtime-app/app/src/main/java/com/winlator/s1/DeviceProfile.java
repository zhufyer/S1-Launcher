package com.winlator.s1;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import com.winlator.core.FileUtils;
import com.winlator.core.GPUHelper;
import java.io.File;
import java.util.Locale;

/**
 * Picks default settings per chipset. MediaTek Dimensity + Mali/Immortalis is the primary target
 * (tuned on POCO X6 Pro: Dimensity 8300-Ultra / MT6897, Mali-G615 MC6, 12 GB).
 * Snapdragon + Adreno uses Turnip.
 */
public final class DeviceProfile {
    public enum Vendor { MEDIATEK, QUALCOMM, OTHER }
    public enum Gpu { MALI, ADRENO, OTHER }

    public final Vendor vendor;
    public final Gpu gpu;
    public final String socModel, gpuName;
    public final long ramMb;
    public final String bigCores;
    public final String profileName;
    public final String vulkanDriver;   // "vortek" | "turnip"
    public final String screenSize;
    public final String box64Preset;    // STABILITY | CONSERVATIVE | INTERMEDIATE | PERFORMANCE

    private DeviceProfile(Context c) {
        String socMan = Build.VERSION.SDK_INT >= 31 ? Build.SOC_MANUFACTURER : "";
        socModel = Build.VERSION.SDK_INT >= 31 ? Build.SOC_MODEL : Build.HARDWARE;
        String hw = (socMan + " " + socModel + " " + Build.HARDWARE + " " + Build.BOARD).toLowerCase(Locale.ROOT);
        if (hw.contains("mediatek") || hw.contains(" mt6") || hw.startsWith("mt") || hw.contains("mt68") || hw.contains("mt69")) vendor = Vendor.MEDIATEK;
        else if (hw.contains("qcom") || hw.contains("qualcomm") || hw.contains("sm8") || hw.contains("sm7") || hw.contains("kona") || hw.contains("taro") || hw.contains("kalama") || hw.contains("pineapple")) vendor = Vendor.QUALCOMM;
        else vendor = Vendor.OTHER;

        String renderer = "";
        try { renderer = GPUHelper.glGetRenderer(c); } catch (Throwable ignored) {}
        gpuName = renderer == null ? "" : renderer;
        String g = gpuName.toLowerCase(Locale.ROOT);
        if (g.contains("adreno") || GPUHelper.getAdrenoModelId(c) > 0) gpu = Gpu.ADRENO;
        else if (g.contains("mali") || g.contains("immortalis")) gpu = Gpu.MALI;
        else gpu = vendor == Vendor.MEDIATEK ? Gpu.MALI : Gpu.OTHER;

        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mi);
        ramMb = mi.totalMem / (1024 * 1024);
        bigCores = detectBigCores();

        vulkanDriver = gpu == Gpu.ADRENO ? "turnip" : "vortek";
        boolean x6pro = socModel != null && socModel.toUpperCase(Locale.ROOT).contains("MT6897");
        if (x6pro) {
            profileName = "POCO X6 Pro · Dimensity 8300 · Mali-G615";
            screenSize = "640x360";   // measured: 960x540 ~4 FPS, 1280x720 ~0.5-1 FPS (GPU-bound on PanVK)
            box64Preset = "INTERMEDIATE";
        } else if (vendor == Vendor.MEDIATEK) {
            profileName = "MediaTek Dimensity · " + (gpu == Gpu.MALI ? "Mali/Immortalis" : gpuName);
            screenSize = gpu == Gpu.MALI ? "640x360" : ramMb >= 11000 ? "1280x720" : "960x540";
            box64Preset = "INTERMEDIATE";
        } else if (gpu == Gpu.ADRENO) {
            profileName = "Snapdragon · " + gpuName;
            screenSize = ramMb >= 11000 ? "1280x720" : "960x540";
            box64Preset = "PERFORMANCE";
        } else {
            profileName = "Generic ARM64 · " + gpuName;
            screenSize = "960x540";
            box64Preset = "CONSERVATIVE";
        }
    }

    private static DeviceProfile cached;
    public static synchronized DeviceProfile get(Context c) {
        if (cached == null) cached = new DeviceProfile(c.getApplicationContext());
        return cached;
    }

    /** Cores whose max frequency is >= 75% of the fastest core (Dimensity 8300: cpu4-7). */
    static String detectBigCores() {
        int n = Runtime.getRuntime().availableProcessors();
        long[] f = new long[n];
        long max = 0;
        for (int i = 0; i < n; i++) {
            try {
                f[i] = Long.parseLong(FileUtils.readString(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq")).trim());
            } catch (Exception e) { f[i] = 0; }
            max = Math.max(max, f[i]);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) if (max == 0 || f[i] >= max * 3 / 4) sb.append(sb.length() > 0 ? "," : "").append(i);
        if (sb.length() == 0 || sb.toString().split(",").length < 2) { // fallback: top half
            sb.setLength(0);
            for (int i = n / 2; i < n; i++) sb.append(sb.length() > 0 ? "," : "").append(i);
        }
        return sb.toString();
    }

    public String summary() {
        return profileName + " · " + (ramMb + 512) / 1024 + " GB";
    }
}
