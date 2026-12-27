package com.winlator.s1;

import android.content.Context;
import android.content.SharedPreferences;

public final class S1Settings {
    public static final String[] RESOLUTIONS = {"960x540", "1280x720", "1600x900", "1920x1080"};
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
    public String resolvedDriver(){ String d = driver(); return d.equals("auto") ? dev.vulkanDriver : d; }
    public boolean hud()          { return p.getBoolean("hud", false); }
    public boolean steamFirst()   { return p.getBoolean("steam_first", true); }
    public String fpsLimit()      { return p.getString("fps", "60"); }
    public String uiLang()        { return p.getString("ui_lang", ""); }
    public int gameLang()         { return p.getInt("game_lang", 0); }
    public boolean bigCoresOnly() { return p.getBoolean("big_cores", true); }

    public void put(String k, String v)  { p.edit().putString(k, v).commit(); }
    public void put(String k, int v)     { p.edit().putInt(k, v).commit(); }
    public void put(String k, boolean v) { p.edit().putBoolean(k, v).commit(); }
}
