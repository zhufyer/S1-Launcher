package com.winlator.s1;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.winlator.R;
import com.winlator.container.Container;
import com.winlator.core.AppUtils;
import com.winlator.xenvironment.RootFSInstaller;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Schedule I home screen: one-tap play, game import, settings, logs, fa/en. */
public class S1HomeActivity extends AppCompatActivity {
    private static final int REQ_PERM = 1, REQ_GAME = 2, REQ_DRIVER = 3;
    private static final String STEAM_SETUP_URL = "https://cdn.akamai.steamstatic.com/client/installer/SteamSetup.exe";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private S1Settings settings;
    private DeviceProfile dev;
    private Button play;
    private TextView playHint, device;
    private LinearLayout status, status2, settingsList;
    private TextView msg;
    private View settingsOverlay;
    private ProgressBar progress;
    private volatile boolean busy;
    private String lastMsg;

    @Override protected void attachBaseContext(Context base) {
        String lang = base.getSharedPreferences("s1", MODE_PRIVATE).getString("ui_lang", "");
        if (lang.isEmpty()) { super.attachBaseContext(base); return; }
        Locale l = new Locale(lang);
        Locale.setDefault(l);
        Configuration c = new Configuration(base.getResources().getConfiguration());
        c.setLocale(l);
        c.setLayoutDirection(l);
        super.attachBaseContext(base.createConfigurationContext(c));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        DriverManager.installBundled(this);
        android.content.SharedPreferences sp = getSharedPreferences("s1", MODE_PRIVATE);
        if (!sp.getBoolean("mig_081", false)) {   // PanVK runs best on standard DXVK; undo the old crash-based step-up once
            if (DriverManager.isPanVK(sp.getString("driver", ""))) sp.edit().remove("compat").apply();
            sp.edit().putBoolean("mig_081", true).apply();
        }
        setContentView(R.layout.s1_home);
        settings = new S1Settings(this);
        dev = DeviceProfile.get(this);
        play = findViewById(R.id.S1Play);
        playHint = findViewById(R.id.S1PlayHint);
        device = findViewById(R.id.S1Device);
        status = findViewById(R.id.S1Status);
        status2 = findViewById(R.id.S1Status2);
        msg = findViewById(R.id.S1Msg);
        settingsList = findViewById(R.id.S1SettingsList);
        settingsOverlay = findViewById(R.id.S1SettingsOverlay);
        progress = findViewById(R.id.S1Progress);

        play.setOnClickListener(v -> onPlay());
        findViewById(R.id.S1Import).setOnClickListener(v -> pickGame());
        findViewById(R.id.S1Settings).setOnClickListener(v -> openSettings());
        findViewById(R.id.S1Logs).setOnClickListener(v -> showLogs());
        findViewById(R.id.S1Lang).setOnClickListener(v -> chooseUiLang());
        findViewById(R.id.S1SettingsClose).setOnClickListener(v -> settingsOverlay.setVisibility(View.GONE));
        settingsOverlay.setOnClickListener(v -> settingsOverlay.setVisibility(View.GONE));

        View content = findViewById(R.id.S1Content);
        int pad = content.getPaddingStart(), padV = content.getPaddingTop();
        content.setOnApplyWindowInsetsListener((v, ins) -> {
            android.view.DisplayCutout c = ins.getDisplayCutout();
            int l = c == null ? 0 : c.getSafeInsetLeft(), r = c == null ? 0 : c.getSafeInsetRight();
            v.setPadding(pad + l, padV, pad + r, padV);
            return ins;
        });
        AppUtils.hideSystemUI(this);
        if (!hasStorage()) askStorage();
        else {
            File exit = S1Report.collectExitReasons(this);
            File crash = S1Report.pendingCrash(this);
            if (crash == null) crash = exit;
            if (crash != null) S1Dialogs.confirm(this, getString(R.string.s1_crash_title), getString(R.string.s1_crash_msg, crash.getName()),
                getString(R.string.s1_share_logs), () -> S1Report.share(this));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        AppUtils.hideSystemUI(this);
        if (hasStorage()) { S1Paths.ensure(); refresh(); }
    }

    @Override public void onBackPressed() {
        if (settingsOverlay.getVisibility() == View.VISIBLE) settingsOverlay.setVisibility(View.GONE);
        else super.onBackPressed();
    }

    // ---------------------------------------------------------------- permission
    private boolean hasStorage() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void askStorage() {
        S1Dialogs.confirm(this, getString(R.string.s1_perm_title), getString(R.string.s1_perm_msg), getString(R.string.s1_allow), () ->
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_PERM));
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        if (hasStorage()) { S1Paths.ensure(); S1Log.i("Launcher start: " + dev.summary() + " soc=" + dev.socModel + " gpu=" + dev.gpuName + " big=" + dev.bigCores); refresh(); }
    }

    // ---------------------------------------------------------------- status
    private int pillCount;

    private void pill(String label, String value, boolean good) {
        TextView t = new TextView(this);
        t.setText(label + ": " + value);
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(good ? R.drawable.s1_ic_check : R.drawable.s1_ic_warn, 0, 0, 0);
        t.setCompoundDrawablePadding(S1Dialogs.dp(this, 6));
        android.graphics.drawable.Drawable ic = t.getCompoundDrawablesRelative()[0];
        if (ic != null) { int sz = S1Dialogs.dp(this, 14); ic.setBounds(0, 0, sz, sz); t.setCompoundDrawablesRelative(ic, null, null, null); }
        t.setTextColor(Color.parseColor("#F1EDD2"));
        t.setTextSize(11);
        t.setSingleLine(true);
        t.setBackgroundResource(good ? R.drawable.s1_pill_ok : R.drawable.s1_pill_warn);
        t.setPadding(S1Dialogs.dp(this, 10), S1Dialogs.dp(this, 4), S1Dialogs.dp(this, 10), S1Dialogs.dp(this, 4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(S1Dialogs.dp(this, 6));
        t.setLayoutParams(lp);
        (pillCount++ < 3 ? status : status2).addView(t);
    }

    private void refresh() {
        GameVerifier.Result r = GameVerifier.check(S1Paths.game());
        device.setText("SCHEDULE I  ·  " + dev.summary());
        status.removeAllViews(); status2.removeAllViews(); pillCount = 0;
        pill(getString(R.string.s1_st_game), r.ok() ? getString(R.string.s1_game_ok) : !r.blocked.isEmpty() ? getString(R.string.s1_game_blocked) : getString(R.string.s1_game_missing), r.ok());
        boolean rt = !RootFSInstaller.isInstallNeeded(this);
        pill(getString(R.string.s1_st_runtime), rt ? getString(R.string.s1_runtime_ready) : getString(R.string.s1_runtime_first), rt);
        boolean bad = settings.driverBad(settings.driver());
        pill(getString(R.string.s1_st_driver), bad ? getString(R.string.s1_driver_fallback, driverLabel(settings.driver()), driverLabel("auto")) : driverLabel(settings.driver()), !bad);
        File[] saves = S1Paths.saves().listFiles();
        pill(getString(R.string.s1_st_saves), String.valueOf(saves == null ? 0 : saves.length), true);
        pill(getString(R.string.s1_st_lang), "fa".equals(LangPack.active()) ? "فارسی" : "English", true);
        msg.setVisibility(lastMsg == null ? View.GONE : View.VISIBLE);
        if (lastMsg != null) msg.setText(lastMsg);
        play.setEnabled(r.ok() && !busy);
        play.setAlpha(r.ok() ? 1f : 0.6f);
        playHint.setText(r.ok() ? getString(R.string.s1_hint_ready, dev.profileName) : !r.blocked.isEmpty() ? getString(R.string.s1_hint_blocked) : getString(R.string.s1_hint_import));
    }

    private String driverLabel(String d) {
        if (d.equals("auto")) return getString(R.string.s1_auto, dev.vulkanDriver.equals("turnip") ? "Turnip" : "Vortek");
        if (d.equals("vortek")) return getString(R.string.s1_driver_vortek);
        if (d.equals("turnip")) return getString(R.string.s1_driver_turnip);
        if (d.equals("custom:" + DriverManager.BUILTIN_PANVK)) return "PanVK Mali r11";
        if (d.startsWith("custom:")) return getString(R.string.s1_driver_custom, d.substring(7));
        return d;
    }

    private void setBusy(boolean b) { busy = b; progress.setVisibility(b ? View.VISIBLE : View.GONE); refresh(); }

    // ---------------------------------------------------------------- play
    private void onPlay() {
        if (!hasStorage()) { askStorage(); return; }
        if (!GameVerifier.check(S1Paths.game()).ok()) { refresh(); return; }
        setBusy(true);
        progress.setIndeterminate(true);
        playHint.setText(R.string.s1_preparing);
        Runnable next = () -> S1Setup.ensure(this, ct -> {
            setBusy(false);
            if (ct == null) { lastMsg = getString(R.string.s1_setup_failed); refresh(); return; }
            S1Report.writeLaunchInfo(this, ct);
            S1Log.i("PLAY container=" + ct.id);
            startActivity(S1Setup.playIntent(this, ct));
        });
        if (RootFSInstaller.isInstallNeeded(this)) RootFSInstaller.install(this, next);
        else next.run();
    }

    // ---------------------------------------------------------------- import
    private void pickGame() {
        if (!hasStorage()) { askStorage(); return; }
        S1Dialogs.confirm(this, getString(R.string.s1_import_title), getString(R.string.s1_import_msg), getString(R.string.s1_pick_folder),
            () -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_GAME));
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_GAME) importGame(uri);
        else if (req == REQ_DRIVER) importDriver(uri);
    }

    private void importGame(Uri tree) {
        setBusy(true);
        progress.setIndeterminate(false);
        new Thread(() -> {
            String msg;
            try {
                int skipped = new Importer(this).importTree(tree, S1Paths.game(), (done, total, name) -> ui.post(() -> {
                    progress.setProgress(total == 0 ? 0 : (int) (done * 1000 / total));
                    playHint.setText(getString(R.string.s1_importing, name, (int) (done >> 20), (int) (total >> 20)));
                }));
                msg = skipped > 0 ? getString(R.string.s1_imported_skipped, skipped) : getString(R.string.s1_imported);
            } catch (Exception e) {
                S1Log.e("Import failed", e);
                msg = getString(R.string.s1_import_failed, String.valueOf(e.getMessage()));
            }
            String m = msg;
            ui.post(() -> { lastMsg = m; setBusy(false); });
        }, "s1-import").start();
    }

    private void importDriver(Uri uri) {
        String name = "driver.zip";
        try (android.database.Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Exception ignored) {}
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) name += ".zip";
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            DriverManager.copyIn(in, name);
            String id = name.substring(0, name.length() - 4);
            settings.setDriver("custom:" + id);
            S1Dialogs.message(this, getString(R.string.s1_set_driver), getString(R.string.s1_driver_added, id));
        } catch (Exception e) {
            S1Log.e("Driver import", e);
            S1Dialogs.message(this, getString(R.string.s1_set_driver), String.valueOf(e.getMessage()));
        }
        openSettings();
    }

    // ---------------------------------------------------------------- settings panel
    private void section(String title) {
        TextView t = new TextView(this);
        t.setText(title.toUpperCase(Locale.getDefault()));
        t.setTextColor(Color.parseColor("#93C47D"));
        t.setTextSize(11);
        t.setLetterSpacing(0.08f);
        t.setPadding(S1Dialogs.dp(this, 4), S1Dialogs.dp(this, 12), 0, S1Dialogs.dp(this, 6));
        settingsList.addView(t);
    }

    private void row(String label, String value, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackgroundResource(R.drawable.s1_row);
        r.setPadding(S1Dialogs.dp(this, 14), 0, S1Dialogs.dp(this, 14), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, S1Dialogs.dp(this, 50));
        lp.bottomMargin = S1Dialogs.dp(this, 6);
        r.setLayoutParams(lp);
        TextView a = new TextView(this);
        a.setText(label);
        a.setTextColor(Color.parseColor("#F1EDD2"));
        a.setTextSize(14);
        a.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView v = new TextView(this);
        v.setText(value == null ? "" : value);
        v.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.s1_ic_chevron, 0);
        v.setCompoundDrawablePadding(S1Dialogs.dp(this, 4));
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setTextColor(Color.parseColor("#B8C9A8"));
        v.setTextSize(12);
        v.setMaxWidth(S1Dialogs.dp(this, 210));
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(a); r.addView(v);
        r.setOnClickListener(l);
        settingsList.addView(r);
    }

    private String onOff(boolean b) { return getString(b ? R.string.s1_on : R.string.s1_off); }

    private String[] presetNames() {
        return new String[]{getString(R.string.s1_preset_stability), getString(R.string.s1_preset_conservative),
            getString(R.string.s1_preset_intermediate), getString(R.string.s1_preset_performance)};
    }

    private void openSettings() {
        settingsList.removeAllViews();
        section(getString(R.string.s1_sec_game));
        row(getString(R.string.s1_set_game_lang), S1Settings.GAME_LANG_NAMES[settings.gameLang()], v -> chooseGameLang());
        row(getString(R.string.s1_set_res), settings.resolution(), v -> pick(getString(R.string.s1_set_res), S1Settings.RESOLUTIONS,
            Arrays.asList(S1Settings.RESOLUTIONS).indexOf(settings.resolution()), i -> settings.put("res", S1Settings.RESOLUTIONS[i])));

        section(getString(R.string.s1_sec_graphics));
        row(getString(R.string.s1_set_driver), driverLabel(settings.driver()), v -> chooseDriver());
        row(getString(R.string.s1_set_add_driver), null, v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_DRIVER);
        });
        int bi = Arrays.asList(S1Settings.BOX64).indexOf(settings.box64());
        row(getString(R.string.s1_set_box64), bi >= 0 ? presetNames()[bi] : settings.box64(), v -> pick(getString(R.string.s1_set_box64), presetNames(), bi,
            i -> settings.put("box64", S1Settings.BOX64[i])));
        String[] fpsNames = {getString(R.string.s1_unlimited), "30", "45", "60"};
        int fi = Arrays.asList(S1Settings.FPS_LIMITS).indexOf(settings.fpsLimit());
        row(getString(R.string.s1_set_fps), fi >= 0 ? fpsNames[fi] : settings.fpsLimit(), v -> pick(getString(R.string.s1_set_fps), fpsNames, fi,
            i -> settings.put("fps", S1Settings.FPS_LIMITS[i])));
        row(getString(R.string.s1_set_bigcores), onOff(settings.bigCoresOnly()) + " · cpu " + dev.bigCores, v -> { settings.put("big_cores", !settings.bigCoresOnly()); openSettings(); });
        String[] compatNames = getResources().getStringArray(R.array.s1_compat_levels);
        row(getString(R.string.s1_set_compat), compatNames[settings.compat()], v -> pick(getString(R.string.s1_set_compat), compatNames, settings.compat(),
            i -> settings.put("compat", i)));
        row(getString(R.string.s1_set_compat_auto), onOff(settings.compatAuto()), v -> { settings.put("compat_auto", !settings.compatAuto()); openSettings(); });
        row(getString(R.string.s1_set_recommended), getString(R.string.s1_set_recommended_sub), v -> {
            settings.applyRecommended(); DriverManager.installBundled(this);
            android.widget.Toast.makeText(this, R.string.s1_set_recommended_done, android.widget.Toast.LENGTH_SHORT).show(); openSettings(); });
        {
            boolean on = ModManager.active(ModManager.TEXTURE_MOD);
            boolean have = on || ModManager.available(ModManager.TEXTURE_MOD);
            row(getString(R.string.s1_mod_textures), getString(on ? R.string.s1_mod_on : have ? R.string.s1_mod_off : R.string.s1_mod_missing), v -> {
                if (!have) { new android.app.AlertDialog.Builder(this).setTitle(R.string.s1_mod_textures).setMessage(R.string.s1_mod_howto).setPositiveButton(android.R.string.ok, null).show(); return; }
                android.widget.Toast.makeText(this, R.string.s1_mod_working, android.widget.Toast.LENGTH_SHORT).show();
                new Thread(() -> {
                    String err = null;
                    try { if (on) ModManager.disable(ModManager.TEXTURE_MOD); else ModManager.enable(ModManager.TEXTURE_MOD); }
                    catch (Exception e) { S1Log.e("mod", e); err = e.getMessage(); }
                    final String fe = err;
                    runOnUiThread(() -> {
                        if (fe != null) android.widget.Toast.makeText(this, getString(R.string.s1_mod_failed, fe), android.widget.Toast.LENGTH_LONG).show();
                        openSettings();
                    });
                }).start();
            });
        }
        String[] hudNames = getResources().getStringArray(R.array.s1_hud_modes);
        row(getString(R.string.s1_set_hud), hudNames[settings.hudMode()], v -> pick(getString(R.string.s1_set_hud), hudNames, settings.hudMode(),
            i -> settings.put("hud_mode", i)));

        section(getString(R.string.s1_sec_steam));
        row(getString(R.string.s1_set_steam_first), onOff(settings.steamFirst()), v -> { settings.put("steam_first", !settings.steamFirst()); openSettings(); });
        row(getString(R.string.s1_set_install_steam), null, v -> installSteam());

        section(getString(R.string.s1_sec_app));
        row(getString(R.string.s1_set_ui_lang), uiLangName(), v -> chooseUiLang());
        row(getString(R.string.s1_set_profile), dev.profileName, v -> S1Dialogs.message(this, getString(R.string.s1_set_profile),
            dev.summary() + "\nSoC: " + dev.socModel + "\nGPU: " + dev.gpuName + "\nBig cores: " + dev.bigCores
                + "\nDriver: " + dev.vulkanDriver + " · " + dev.screenSize + " · Box64 " + dev.box64Preset));
        row(getString(R.string.s1_set_reset), null, v -> {
            for (String k : new String[]{"res", "box64", "driver", "fps", "hud", "hud_mode", "big_cores", "steam_first", "compat", "compat_auto"}) getSharedPreferences("s1", MODE_PRIVATE).edit().remove(k).commit();
            S1Dialogs.message(this, getString(R.string.s1_settings), getString(R.string.s1_reset_done));
            openSettings();
        });
        row(getString(R.string.s1_share_logs), null, v -> S1Report.share(this));
        row(getString(R.string.s1_set_licenses), null, v -> S1Dialogs.message(this, getString(R.string.s1_set_licenses), getString(R.string.s1_licenses_text)));
        settingsOverlay.setVisibility(View.VISIBLE);
        refresh();
    }

    private void pick(String title, String[] items, int sel, S1Dialogs.OnPick p) {
        S1Dialogs.choose(this, title, items, sel, i -> { p.on(i); openSettings(); });
    }

    private void chooseDriver() {
        List<String> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        ids.add("auto"); ids.add("vortek"); ids.add("turnip");
        DriverManager.installBundled(this);
        for (String d : DriverManager.list()) ids.add("custom:" + d);
        for (String id : ids) names.add(driverLabel(id));
        S1Dialogs.choose(this, getString(R.string.s1_set_driver), names.toArray(new String[0]),
            ids.indexOf(settings.driver()), i -> { settings.setDriver(ids.get(i)); openSettings(); });
    }

    private void chooseGameLang() {
        S1Dialogs.choose(this, getString(R.string.s1_set_game_lang), S1Settings.GAME_LANG_NAMES, settings.gameLang(), i -> {
            settings.put("game_lang", i);
            String lang = S1Settings.GAME_LANGS[i];
            try {
                if (!LangPack.apply(lang))
                    S1Dialogs.message(this, getString(R.string.s1_set_game_lang), getString(R.string.s1_lang_pack_missing, LangPack.dir(lang).getPath()));
            } catch (Exception e) { S1Log.e("Lang pack", e); }
            openSettings();
        });
    }

    private String uiLangName() {
        String l = settings.uiLang();
        return l.isEmpty() ? getString(R.string.s1_lang_system) : l.equals("fa") ? "فارسی" : "English";
    }

    private void chooseUiLang() {
        String[] names = {getString(R.string.s1_lang_system), "English", "فارسی"};
        S1Dialogs.choose(this, getString(R.string.s1_set_ui_lang), names, Arrays.asList(S1Settings.UI_LANGS).indexOf(settings.uiLang()), i -> {
            settings.put("ui_lang", S1Settings.UI_LANGS[i]);
            recreate();
        });
    }

    // ---------------------------------------------------------------- steam
    private void installSteam() {
        File setup = new File(S1Paths.root(), "SteamSetup.exe");
        Runnable run = () -> S1Setup.ensure(this, ct -> { if (ct != null) startActivity(S1Setup.execIntent(this, ct, setup)); });
        if (setup.isFile() && setup.length() > 1_000_000) { prepareThen(run); return; }
        setBusy(true);
        progress.setIndeterminate(true);
        playHint.setText(R.string.s1_steam_downloading);
        new Thread(() -> {
            String err = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(STEAM_SETUP_URL).openConnection();
                c.setInstanceFollowRedirects(true);
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(setup)) {
                    byte[] buf = new byte[1 << 16]; int r; while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                }
                S1Log.i("SteamSetup.exe downloaded " + setup.length());
            } catch (Exception e) { err = e.getMessage(); S1Log.e("Steam download", e); }
            String fe = err;
            ui.post(() -> {
                setBusy(false);
                if (fe != null) S1Dialogs.message(this, getString(R.string.s1_set_install_steam), getString(R.string.s1_steam_failed, fe));
                else prepareThen(run);
            });
        }, "s1-steam").start();
    }

    private void prepareThen(Runnable r) {
        if (RootFSInstaller.isInstallNeeded(this)) RootFSInstaller.install(this, r);
        else r.run();
    }

    // ---------------------------------------------------------------- logs
    private void showLogs() {
        File[] fs = S1Paths.logs().listFiles();
        if (fs == null || fs.length == 0) { S1Dialogs.message(this, getString(R.string.s1_tile_logs), getString(R.string.s1_no_logs)); return; }
        Arrays.sort(fs, (a, c) -> Long.compare(c.lastModified(), a.lastModified()));
        String[] names = new String[Math.min(fs.length, 25)];
        for (int i = 0; i < names.length; i++) names[i] = fs[i].getName();
        S1Dialogs.chooseWithAction(this, S1Paths.logs().getPath(), getString(R.string.s1_share_logs), R.drawable.s1_ic_share,
            () -> S1Report.share(this), names, i -> showTail(fs[i]));
    }

    private void showTail(File f) {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            ArrayDeque<String> last = new ArrayDeque<>();
            String line;
            while ((line = r.readLine()) != null) { last.add(line); if (last.size() > 300) last.poll(); }
            for (String l : last) sb.append(l).append('\n');
        } catch (Exception e) { sb.append(e); }
        S1Dialogs.text(this, f.getName(), sb);
    }
}
