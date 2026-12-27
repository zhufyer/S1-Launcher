package com.winlator.s1;

import android.content.Context;
import android.content.Intent;
import com.winlator.XServerDisplayActivity;
import com.winlator.container.Container;
import com.winlator.container.ContainerManager;
import com.winlator.core.Callback;
import com.winlator.core.EnvVars;
import com.winlator.core.FileUtils;
import com.winlator.core.StringUtils;
import org.json.JSONObject;
import java.io.File;

/** Creates and keeps the "Schedule I" Wine container configured for the device. */
public final class S1Setup {
    private S1Setup() {}

    public static final String CONTAINER_NAME = "Schedule I";
    private static final String WINE_DIR = "D:\\";

    public static Container find(Context c) {
        S1Settings s = new S1Settings(c);
        ContainerManager cm = new ContainerManager(c);
        Container ct = s.containerId() > 0 ? cm.getContainerById(s.containerId()) : null;
        if (ct == null) for (Container x : cm.getContainers()) if (CONTAINER_NAME.equals(x.getName())) { ct = x; s.put("container_id", x.id); }
        return ct;
    }

    public static void ensure(Context c, Callback<Container> done) {
        Container existing = find(c);
        checkLastRun(c);
        if (existing != null) { configure(c, existing); done.call(existing); return; }
        try {
            JSONObject data = new JSONObject();
            data.put("name", CONTAINER_NAME);
            data.put("screenSize", new S1Settings(c).resolution());
            data.put("envVars", Container.DEFAULT_ENV_VARS);
            data.put("cpuList", Container.getFallbackCPUList());
            data.put("cpuListWoW64", Container.getFallbackCPUList());
            data.put("graphicsDriver", "vortek,gladio");
            data.put("dxwrapper", "dxvk");
            data.put("audioDriver", "alsa");
            data.put("wincomponents", Container.DEFAULT_WINCOMPONENTS);
            data.put("drives", drives());
            data.put("box64Preset", "INTERMEDIATE");
            data.put("desktopTheme", com.winlator.core.WineThemeManager.DEFAULT_DESKTOP_THEME);
            new ContainerManager(c).createContainerAsync(data, ct -> {
                if (ct != null) {
                    new S1Settings(c).put("container_id", ct.id);
                    S1Log.i("Container created id=" + ct.id);
                    configure(c, ct);
                } else S1Log.i("Container creation failed");
                done.call(ct);
            });
        } catch (Exception e) { S1Log.e("ensure container", e); done.call(null); }
    }

    static String drives() {
        return "D:" + S1Paths.game().getAbsolutePath() + "E:" + S1Paths.root().getAbsolutePath();
    }

    /** Applies the device profile + user settings to the container and writes the game shortcut. */
    public static void configure(Context c, Container ct) {
        S1Settings s = new S1Settings(c);
        DeviceProfile dev = DeviceProfile.get(c);
        String drv = s.resolvedDriver();
        String vk, cfg = "";
        if (drv.startsWith("custom:")) { vk = "custom"; cfg = "name=" + drv.substring(7) + "|"; }
        else vk = drv;
        int compat = s.compat();
        String res = compat >= 2 && s.resolution().equals(dev.screenSize) ? "960x540" : s.resolution();
        boolean wined3d = compat >= 3;
        if (vk.equals("vortek")) {
            // Mali/Vortek: cap GPU memory the game sees, bigger BCn image cache, async pipelines
            cfg = "vkMaxVersion=1.3,maxDeviceMemory=" + (compat >= 1 ? "2048" : "4096")
                + ",imageCacheSize=" + (compat >= 1 ? "256" : "512")
                + ",resourceMemoryType=0,asyncPipelineCreation=1,exposedDeviceExtensions=all|";
        }
        ct.setScreenSize(res);
        ct.setGraphicsDriver(vk + "," + (compat == 3 ? "zink" : "gladio"));
        ct.setGraphicsDriverConfig(cfg);
        if (wined3d) {
            // levels 3/4: WineD3D instead of DXVK (OpenGL through Gladio, or WineD3D's own Vulkan renderer)
            ct.setDXWrapper("wined3d");
            ct.setDXWrapperConfig("renderer=" + (compat == 4 ? "vulkan" : "gl") + ",csmt=3,VideoMemorySize=2048,strict_shader_math=1,OffscreenRenderingMode=fbo");
        } else {
            ct.setDXWrapper("dxvk");
            ct.setDXWrapperConfig("version=" + (compat >= 1 ? "1.10.3" : "2.4.1") + ",framerate=0");
        }
        ct.setBox64Preset(s.box64());
        ct.setDrives(drives());
        if (s.bigCoresOnly()) { ct.setCPUList(dev.bigCores); ct.setCPUListWoW64(dev.bigCores); }
        else { ct.setCPUList(Container.getFallbackCPUList()); ct.setCPUListWoW64(Container.getFallbackCPUList()); }

        EnvVars env = new EnvVars(Container.DEFAULT_ENV_VARS);
        env.put("WINEESYNC", "1");
        env.put("DXVK_HUD", "0");                       // our own HUD (works for every renderer)
        ct.setHUDMode((byte) s.hudMode());
        if (!"0".equals(s.fpsLimit())) env.put("DXVK_FRAME_RATE", s.fpsLimit());
        env.put("DXVK_STATE_CACHE", "1");
        env.put("DXVK_LOG_LEVEL", "warn");
        env.put("DXVK_LOG_PATH", "E:\\logs");
        env.put("DXVK_CONFIG", "dxgi.maxFrameLatency=1;d3d11.samplerAnisotropy=0;d3d11.relaxedBarriers=True;dxvk.numCompilerThreads=3");
        if (!"en".equals(LangPack.active())) env.put("WINEDLLOVERRIDES", "winhttp=n,b");
        ct.setEnvVars(env.toString());
        ct.saveData();

        try { linkSaves(ct); } catch (Exception e) { S1Log.e("Saves link", e); }
        writeShortcut(ct, s);
        S1Log.i("Configured: " + dev.summary() + " driver=" + drv + " compat=" + compat + " dx=" + (wined3d ? (compat == 3 ? "wined3d-gl-zink" : compat == 4 ? "wined3d-vulkan" : "wined3d-gl-gladio-fl10") : compat >= 1 ? "dxvk-1.10.3" : "dxvk-2.4.1") + " vk=" + cfg + " res=" + res + " box64=" + s.box64() + " cpus=" + ct.getCPUList());
    }

    /** Before each start: if the previous DXVK log shows a lost GPU device, step up the compatibility level once. */
    public static void checkLastRun(Context c) {
        S1Settings s = new S1Settings(c);
        File[] logs = S1Paths.logs().listFiles((d, n) -> n.endsWith("_d3d11.log") || n.endsWith("_dxgi.log"));
        boolean lost = false;
        if (logs != null) for (File f : logs) {
            try { if (FileUtils.readString(f).contains("VK_ERROR_DEVICE_LOST")) lost = true; } catch (Exception ignored) {}
            File old = new File(S1Paths.logs(), "prev-" + f.getName());
            old.delete();
            f.renameTo(old);
        }
        boolean badExit = c.getSharedPreferences("s1", Context.MODE_PRIVATE).getBoolean("last_exit_bad", false);
        c.getSharedPreferences("s1", Context.MODE_PRIVATE).edit().remove("last_exit_bad").apply();
        if (badExit) S1Log.i("Previous run ended with a native crash / freeze");
        // With a user-added Vulkan driver (PanVK) a bad exit is usually memory, not the renderer: only a lost GPU steps up.
        boolean customDrv = s.driver().startsWith("custom:");
        if (lost || (badExit && s.compat() >= 2 && !customDrv)) {
            if (lost) S1Log.i("Previous run: VK_ERROR_DEVICE_LOST");
            if (s.compatAuto() && s.compat() < S1Settings.MAX_COMPAT) {
                s.put("compat", s.compat() + 1);
                S1Log.i("Compatibility level raised to " + s.compat());
            }
        }
    }

    /** <prefix>/users/xuser/AppData/LocalLow/TVGS/Schedule I -> /storage/emulated/0/game/schedule_I/Saves */
    static void linkSaves(Container ct) throws Exception {
        S1Paths.saves().mkdirs();
        File parent = new File(ct.getUserDir(), "AppData/LocalLow/TVGS");
        parent.mkdirs();
        File link = new File(parent, "Schedule I");
        String target = S1Paths.saves().getAbsolutePath();
        try { if (target.equals(android.system.Os.readlink(link.getPath()))) return; } catch (Exception ignored) {}
        if (link.isDirectory()) {
            File[] fs = link.listFiles();
            if (fs != null) for (File f : fs) f.renameTo(new File(S1Paths.saves(), f.getName()));
            FileUtils.delete(link);
        } else link.delete();
        FileUtils.symlink(target, link.getPath());
        S1Log.i("Saves linked -> " + target);
    }

    public static File shortcutFile(Container ct) {
        return new File(ct.getStartMenuDir(), "Schedule I.desktop");
    }

    static void writeShortcut(Container ct, S1Settings s) {
        String[] wh = ct.getScreenSize().split("x");
        String args = "-screen-fullscreen 1 -screen-width " + wh[0] + " -screen-height " + wh[1] + " -force-d3d11";
        if (s.compat() == 5) args += " -force-feature-level-10-0";
        String target;
        if (s.steamFirst()) {
            // Steam must be running for Steamworks; start it silently, then the game.
            String bat = "@echo off\r\n"
                + "set STEAM=C:\\Program Files (x86)\\Steam\\steam.exe\r\n"
                + "if exist \"%STEAM%\" (\r\n"
                + "  tasklist | find /i \"steam.exe\" >nul || start \"\" \"%STEAM%\" -silent -no-browser -nofriendsui -noverifyfiles\r\n"
                + "  timeout /t 20 /nobreak >nul\r\n"
                + ")\r\n"
                + "cd /d D:\\\r\n"
                + "start \"\" /wait \"D:\\" + GameVerifier.EXE + "\" " + args + "\r\n";
            FileUtils.writeString(new File(S1Paths.root(), "s1_start.bat"), bat);
            target = desktopPath("E:\\s1_start.bat");
            args = "";
        } else {
            target = desktopPath(WINE_DIR + GameVerifier.EXE);
        }
        File f = shortcutFile(ct);
        f.getParentFile().mkdirs();
        String content = "[Desktop Entry]\n"
            + "Name=Schedule I\n"
            + "Exec=env WINEPREFIX=\"/home/xuser/.wine\" wine " + target + "\n"
            + "Type=Application\n"
            + "StartupNotify=true\n"
            + "Icon=schedule_i\n"
            + "StartupWMClass=schedule i.exe\n"
            + "\n[Extra Data]\n"
            + (args.isEmpty() ? "" : "execArgs=" + args + "\n")
            + "screenSize=" + ct.getScreenSize() + "\n";
        FileUtils.writeString(f, content);
    }

    /** Path as winemenubuilder writes it in .desktop Exec (separator = 4 backslashes, space = "\\ "),
     *  so Shortcut/StringUtils.unescapeDOSPath gives back the exact DOS path. */
    static String desktopPath(String dos) {
        return dos.replace("\\", "\\\\\\\\").replace(" ", "\\ ");
    }

    public static Intent playIntent(Context c, Container ct) {
        Intent i = new Intent(c, XServerDisplayActivity.class);
        i.putExtra("container_id", ct.id);
        i.putExtra("shortcut_path", shortcutFile(ct).getPath());
        i.putExtra("s1", true);
        return i;
    }

    /** Runs any Windows program in the container (e.g. SteamSetup.exe placed in game/schedule_I). */
    public static Intent execIntent(Context c, Container ct, File exe) {
        Intent i = new Intent(c, XServerDisplayActivity.class);
        i.putExtra("container_id", ct.id);
        i.putExtra("exec_path", exe.getAbsolutePath());
        i.putExtra("s1", true);
        return i;
    }
}
