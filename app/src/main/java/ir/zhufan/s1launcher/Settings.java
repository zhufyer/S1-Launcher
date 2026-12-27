package ir.zhufan.s1launcher;

import android.content.Context;
import android.content.SharedPreferences;

public final class Settings {
    public static final String[] RESOLUTIONS = {"1280x720", "1600x900", "1920x1080", "960x540"};
    public static final String[] BOX64_KEYS = {"stability", "balanced", "performance"};
    /** Launcher UI language: "" = system, "en", "fa". */
    public static final String[] UI_LANGS = {"", "en", "fa"};
    /** Game text language. */
    public static final String[] GAME_LANGS = {"en", "fa"};
    public static final String[] GAME_LANG_NAMES = {"English", "فارسی"};

    private final SharedPreferences p;
    public Settings(Context c) { p = c.getSharedPreferences("s1", Context.MODE_PRIVATE); }

    public int resolution()   { return p.getInt("res", 0); }
    public int box64Preset()  { return p.getInt("box64", 1); }
    public int steamMode()    { return p.getInt("steam", 0); }
    public boolean dxvkHud()  { return p.getBoolean("hud", false); }
    public String displayApp(){ return p.getString("display", "com.termux.x11"); }
    public String uiLang()    { return p.getString("ui_lang", ""); }
    public int gameLang()     { return p.getInt("game_lang", 0); }

    public void set(String k, int v)     { p.edit().putInt(k, v).apply(); }
    public void set(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    public void set(String k, String v)  { p.edit().putString(k, v).commit(); }
}
