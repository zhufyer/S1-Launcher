package ir.zhufan.s1launcher;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Checks that Game/ holds an unmodified Steam build of Schedule I.
 * Third-party loaders/patches that bypass Steam (e.g. OnlineFix) are refused: the launcher only runs
 * the official build bought on Steam.
 */
public final class GameVerifier {
    private GameVerifier() {}

    public static final String EXE = "Schedule I.exe";

    static final String[] REQUIRED = {
        EXE,
        "GameAssembly.dll",
        "UnityPlayer.dll",
        "baselib.dll",
        "Schedule I_Data/globalgamemanagers",
        "Schedule I_Data/il2cpp_data/Metadata/global-metadata.dat",
        "Schedule I_Data/Plugins/x86_64/steam_api64.dll",
    };

    /** Files that are not part of the Steam depot. Skipped on import, and block launching if present. */
    static final List<String> BLOCKED = Arrays.asList(
        "onlinefix64.dll", "onlinefix.dll", "onlinefix.ini", "onlinefix.url",
        "custom.dll", "winmm.dll", "steam_emu.ini", "steam_api64.cdx", "steam_interfaces.txt",
        "cream_api.ini", "smartsteamemu.ini", "codex.ini", "cpy.ini", "goldberg_emulator"
    );

    public static boolean isBlocked(String name) {
        return BLOCKED.contains(name.toLowerCase(Locale.ROOT));
    }

    public static final class Result {
        public final List<String> missing = new ArrayList<>();
        public final List<String> blocked = new ArrayList<>();
        public String unityVersion = "?";
        public boolean ok() { return missing.isEmpty() && blocked.isEmpty(); }
    }

    public static Result check(File gameDir) {
        Result r = new Result();
        for (String rel : REQUIRED) {
            if (!new File(gameDir, rel).isFile()) r.missing.add(rel);
        }
        File[] top = gameDir.listFiles();
        if (top != null) for (File f : top) if (isBlocked(f.getName())) r.blocked.add(f.getName());
        File appInfo = new File(gameDir, "Schedule I_Data/app.info");
        if (appInfo.isFile()) r.unityVersion = "TVGS / Schedule I";
        return r;
    }
}
