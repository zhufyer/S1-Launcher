package com.winlator.s1;

import android.content.Context;
import android.content.SharedPreferences;

public final class S1Settings {
    public static final String[] RESOLUTIONS = {"480x270", "640x360", "800x450", "960x540", "1280x720", "1600x900", "1920x1080"};
    public static final String[] BOX64 = {"STABILITY", "CONSERVATIVE", "INTERMEDIATE", "PERFORMANCE"};
    public static final String[] UI_LANGS = {"", "en", "fa"};
    public static final String[] GAME_LANGS = {"en", "fa"};
    public static final String[] GAME_LANG_NAMES = {"English", "فارسی"};
    public static final String[] FPS_LIMITS = {"0", "30", "45", "60"};

    private final SharedPreferences p;
    private final DeviceProfile dev;
    public S1Settings(Context c) { p = c.getSharedPreferences("s1", Context.MODE_PRIVATE); dev = DeviceProfile.get(c); }

    public int containerId()      { return p.getInt("container_id", 0); }
    public String resolution()    { return p.getString("res", dev.screenSize); }
    public String box64()         { return p.getString("box64", dev.box64Preset); }
    /** "auto" | "vortek" | "turnip" | "custom:<name>" */
    public String driver()        { return p.getString("driver", "auto"); }
    public String resolvedDriver(){
        String d = driver();
        if (d.equals("auto") || driverBad(d)) return dev.vulkanDriver;
        return d;
    }
    /** A custom driver that failed DXVK init is skipped (falls back to Auto) until the user picks it again. */
    public boolean driverBad(String d) { return d.startsWith("custom:") && p.getBoolean("bad:" + d, false); }
    public void markDriverBad(String d) { if (d.startsWith("custom:")) p.edit().putBoolean("bad:" + d, true).commit(); }
    /** Picking a driver clears its "incompatible" mark and restarts from the standard graphics level. */
    public void setDriver(String d)     { p.edit().putString("driver", d).remove("bad:" + d).remove("compat").commit(); }
    /** 0 = standard (DXVK 2.4.1), 1 = compatibility (DXVK 1.10.3 + tighter GPU memory), 2 = safe (also 960x540). */
    public static final int MAX_COMPAT = 5;
    public int compat()           { return p.getInt("compat", 0); }
    public boolean compatAuto()   { return p.getBoolean("compat_auto", true); }
    /** 0 off, 1 FPS, 2 full (FPS, GPU, RAM, CPU). Old boolean "hud" maps to FPS. */
    public int hudMode()          { return p.contains("hud_mode") ? p.getInt("hud_mode", 0) : (p.getBoolean("hud", false) ? 1 : 0); }
    public boolean hud()          { return hudMode() > 0; }
    public boolean steamFirst()   { return p.getBoolean("steam_first", true); }
    public String fpsLimit()      { return p.getString("fps", "60"); }
    public String uiLang()        { return p.getString("ui_lang", ""); }
    public int gameLang()         { return p.getInt("game_lang", 0); }
    /** One tap "recommended for this phone": balanced CPU, big cores, 30 FPS cap, standard DXVK; Mali gets PanVK. */
    public void applyRecommended() {
        android.content.SharedPreferences.Editor e = p.edit()
            .putString("res", dev.screenSize).putString("box64", "INTERMEDIATE").putBoolean("big_cores", true)
            .putString("fps", "30").remove("compat").putBoolean("compat_auto", true);
        if ("vortek".equals(dev.vulkanDriver)) e.putString("driver", "custom:" + DriverManager.BUILTIN_PANVK).remove("bad:custom:" + DriverManager.BUILTIN_PANVK);
        e.commit();
    }

    public boolean bigCoresOnly() { return p.getBoolean("big_cores", true); }

    public void put(String k, String v)  { p.edit().putString(k, v).commit(); }
    public void put(String k, int v)     { p.edit().putInt(k, v).commit(); }
    public void put(String k, boolean v) { p.edit().putBoolean(k, v).commit(); }
}
