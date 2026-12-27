package ir.zhufan.s1launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Arrays;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_GAME = 11;

    private TextView status;
    private Button play, importGame, importRuntime, settingsBtn, logsBtn;
    private ProgressBar progress;
    private ImageView bg;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private RuntimeManager runtime;
    private ir.zhufan.s1launcher.Settings settings;
    private volatile boolean busy;

    @Override protected void attachBaseContext(Context base) {
        String lang = new ir.zhufan.s1launcher.Settings(base).uiLang();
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
        setContentView(R.layout.activity_main);
        status = findViewById(R.id.status);
        play = findViewById(R.id.play);
        importGame = findViewById(R.id.importGame);
        importRuntime = findViewById(R.id.importRuntime);
        settingsBtn = findViewById(R.id.settings);
        logsBtn = findViewById(R.id.logs);
        progress = findViewById(R.id.progress);
        bg = findViewById(R.id.bg);
        runtime = new RuntimeManager(this);
        settings = new ir.zhufan.s1launcher.Settings(this);

        play.setOnClickListener(v -> onPlay());
        importGame.setOnClickListener(v -> pickGameFolder());
        importRuntime.setOnClickListener(v -> installRuntime());
        settingsBtn.setOnClickListener(v -> showSettings());
        logsBtn.setOnClickListener(v -> showLogs());
        ((Button) findViewById(R.id.language)).setOnClickListener(v -> chooseUiLang());
        applyBackground(getResources().getConfiguration());
        immersive();
        final View content = findViewById(R.id.content);
        final int pad = content.getPaddingStart(), padV = content.getPaddingTop();
        content.setOnApplyWindowInsetsListener((v, ins) -> {
            android.view.DisplayCutout c = ins.getDisplayCutout();
            int l = c == null ? 0 : c.getSafeInsetLeft(), r = c == null ? 0 : c.getSafeInsetRight();
            v.setPadding(pad + l, padV, pad + r, padV);
            return ins;
        });
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!hasStorage()) { askStorage(); return; }
        Paths.ensure();
        refresh();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        applyBackground(c);
    }

    private void applyBackground(Configuration c) {
        bg.setImageResource(c.orientation == Configuration.ORIENTATION_PORTRAIT ? R.drawable.bg_portrait : R.drawable.bg_landscape);
    }

    private void immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    // ---- storage permission -------------------------------------------------------------------
    private boolean hasStorage() {
        return Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
    }

    private void askStorage() {
        status.setText(R.string.st_need_storage);
        new AlertDialog.Builder(this)
            .setTitle(R.string.dlg_storage_title)
            .setMessage(R.string.dlg_storage_msg)
            .setCancelable(false)
            .setPositiveButton(R.string.allow, (d, w) -> {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
                try { startActivity(i); }
                catch (Exception e) { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
            }).show();
    }

    // ---- state ----------------------------------------------------------------------------------
    private void refresh() {
        GameVerifier.Result r = GameVerifier.check(Paths.game());
        StringBuilder sb = new StringBuilder();
        if (r.ok()) sb.append(getString(R.string.st_game_ok));
        else if (!r.blocked.isEmpty()) sb.append(getString(R.string.st_game_blocked, r.blocked.toString()));
        else sb.append(getString(R.string.st_game_missing, r.missing.size()));
        String rt = runtime.describe();
        sb.append('\n').append(getString(R.string.st_runtime, rt == null ? getString(R.string.st_runtime_none) : rt));
        File[] saves = Paths.saves().listFiles();
        sb.append('\n').append(getString(R.string.st_saves, saves == null ? 0 : saves.length));
        String gl = LangPack.active();
        sb.append('\n').append(getString(R.string.st_game_lang, "fa".equals(gl) ? "فارسی" : "English"));
        sb.append('\n').append(getString(R.string.st_path, "\u2066" + Paths.root().getPath() + "\u2069"));
        if (lastMsg != null) sb.append('\n').append(lastMsg);
        status.setText(sb.toString());

        boolean canPlay = r.ok() && runtime.installed() && !busy;
        play.setEnabled(canPlay || runtime.running());
        play.setText(runtime.running() ? R.string.stop : R.string.play);
        importGame.setEnabled(!busy && !runtime.running());
        importRuntime.setEnabled(!busy && !runtime.running());
    }

    private String lastMsg;

    private void onPlay() {
        if (runtime.running()) { runtime.stop(); refresh(); return; }
        GameVerifier.Result r = GameVerifier.check(Paths.game());
        if (!r.ok()) { refresh(); return; }
        try {
            runtime.launch(settings, code -> ui.post(() -> {
                lastMsg = getString(R.string.st_exit, code);
                refresh();
            }));
            openDisplayApp();
        } catch (Exception e) {
            Log.e("Launch failed", e);
            lastMsg = getString(R.string.st_launch_failed, String.valueOf(e.getMessage()));
        }
        refresh();
    }

    private void openDisplayApp() {
        Intent i = getPackageManager().getLaunchIntentForPackage(settings.displayApp());
        if (i != null) ui.postDelayed(() -> startActivity(i), 1500);
        else Log.i("Display app " + settings.displayApp() + " not installed; runtime must provide its own surface");
    }

    // ---- import game --------------------------------------------------------------------------------
    private void pickGameFolder() {
        new AlertDialog.Builder(this)
            .setTitle(R.string.dlg_import_title)
            .setMessage(R.string.dlg_import_msg)
            .setPositiveButton(R.string.pick_folder, (d, w) -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                startActivityForResult(i, REQ_GAME);
            })
            .setNegativeButton(R.string.cancel, null).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_GAME || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri tree = data.getData();
        busy = true; refresh();
        progress.setVisibility(View.VISIBLE);
        new Thread(() -> {
            String msg;
            try {
                int skipped = new Importer(this).importTree(tree, Paths.game(), (done, total, name) -> ui.post(() -> {
                    progress.setProgress(total == 0 ? 0 : (int) (done * 1000 / total));
                    status.setText(getString(R.string.st_importing, name, (int) (done / 1048576), (int) (total / 1048576)));
                }));
                msg = skipped > 0 ? getString(R.string.st_imported_skipped, skipped) : getString(R.string.st_imported);
            } catch (Exception e) {
                Log.e("Import failed", e);
                msg = getString(R.string.st_import_failed, String.valueOf(e.getMessage()));
            }
            final String m = msg;
            ui.post(() -> { busy = false; progress.setVisibility(View.GONE); lastMsg = m; refresh(); });
        }, "s1-import").start();
    }

    // ---- runtime ------------------------------------------------------------------------------------
    private void installRuntime() {
        File pkg = runtime.findPackage();
        if (pkg == null) {
            new AlertDialog.Builder(this).setTitle(R.string.dlg_runtime_title)
                .setMessage(getString(R.string.dlg_runtime_msg, Paths.runtimeDrop().getPath()))
                .setPositiveButton(R.string.ok, null).show();
            return;
        }
        busy = true; refresh();
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        new Thread(() -> {
            String msg;
            try {
                runtime.install(pkg, (bytes, name) -> ui.post(() -> status.setText(getString(R.string.st_unpacking, name))));
                msg = getString(R.string.st_runtime_ok);
            } catch (Exception e) {
                Log.e("Runtime install failed", e);
                msg = getString(R.string.st_runtime_failed, String.valueOf(e.getMessage()));
            }
            final String m = msg;
            ui.post(() -> { busy = false; progress.setIndeterminate(false); progress.setVisibility(View.GONE); lastMsg = m; refresh(); });
        }, "s1-runtime").start();
    }

    // ---- settings -----------------------------------------------------------------------------------
    private String[] presetNames() {
        return new String[]{getString(R.string.preset_stability), getString(R.string.preset_balanced), getString(R.string.preset_performance)};
    }
    private String[] steamNames() { return new String[]{getString(R.string.steam_client), getString(R.string.steam_direct)}; }

    private void showSettings() {
        String[] items = {
            getString(R.string.set_game_lang, ir.zhufan.s1launcher.Settings.GAME_LANG_NAMES[settings.gameLang()]),
            getString(R.string.set_res, ir.zhufan.s1launcher.Settings.RESOLUTIONS[settings.resolution()]),
            getString(R.string.set_box64, presetNames()[settings.box64Preset()]),
            getString(R.string.set_steam, steamNames()[settings.steamMode()]),
            getString(R.string.set_hud, getString(settings.dxvkHud() ? R.string.on : R.string.off)),
            getString(R.string.set_display, settings.displayApp()),
        };
        new AlertDialog.Builder(this).setTitle(R.string.set_title).setItems(items, (d, w) -> {
            switch (w) {
                case 0: chooseGameLang(); break;
                case 1: choose(getString(R.string.set_title), ir.zhufan.s1launcher.Settings.RESOLUTIONS, "res"); break;
                case 2: choose(getString(R.string.set_title), presetNames(), "box64"); break;
                case 3: choose(getString(R.string.set_title), steamNames(), "steam"); break;
                case 4: settings.set("hud", !settings.dxvkHud()); showSettings(); break;
                case 5: editDisplay(); break;
            }
        }).setNegativeButton(R.string.close, null).show();
    }

    private void choose(String title, String[] opts, String key) {
        new AlertDialog.Builder(this).setTitle(title).setItems(opts, (d, w) -> { settings.set(key, w); showSettings(); }).show();
    }

    private void chooseGameLang() {
        new AlertDialog.Builder(this).setTitle(R.string.game_lang_title)
            .setItems(ir.zhufan.s1launcher.Settings.GAME_LANG_NAMES, (d, w) -> {
                settings.set("game_lang", w);
                String lang = ir.zhufan.s1launcher.Settings.GAME_LANGS[w];
                try {
                    if (!LangPack.apply(lang)) {
                        new AlertDialog.Builder(this).setMessage(getString(R.string.game_lang_fa_missing,
                            LangPack.dir(lang).getPath())).setPositiveButton(R.string.ok, null).show();
                    }
                } catch (Exception e) { Log.e("Language pack", e); }
                refresh();
            }).show();
    }

    private void chooseUiLang() {
        String[] names = {getString(R.string.lang_system), "English", "فارسی"};
        new AlertDialog.Builder(this).setTitle(R.string.lang_title).setItems(names, (d, w) -> {
            settings.set("ui_lang", ir.zhufan.s1launcher.Settings.UI_LANGS[w]);
            recreate();
        }).show();
    }

    private void editDisplay() {
        final android.widget.EditText et = new android.widget.EditText(this);
        et.setText(settings.displayApp());
        new AlertDialog.Builder(this).setTitle(getString(R.string.set_display, "")).setView(et)
            .setPositiveButton(R.string.save, (d, w) -> { settings.set("display", et.getText().toString().trim()); showSettings(); })
            .setNegativeButton(R.string.cancel, null).show();
    }

    // ---- logs ---------------------------------------------------------------------------------------
    private void showLogs() {
        File[] fs = Paths.logs().listFiles();
        if (fs == null || fs.length == 0) {
            new AlertDialog.Builder(this).setMessage(getString(R.string.no_logs, Paths.logs().getPath())).setPositiveButton(R.string.ok, null).show();
            return;
        }
        Arrays.sort(fs, (a, c) -> Long.compare(c.lastModified(), a.lastModified()));
        String[] names = new String[Math.min(fs.length, 20)];
        for (int i = 0; i < names.length; i++) names[i] = fs[i].getName();
        new AlertDialog.Builder(this).setTitle(Paths.logs().getPath())
            .setItems(names, (d, w) -> showTail(fs[w])).setNegativeButton(R.string.close, null).show();
    }

    private void showTail(File f) {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            java.util.ArrayDeque<String> last = new java.util.ArrayDeque<>();
            String line;
            while ((line = r.readLine()) != null) { last.add(line); if (last.size() > 200) last.poll(); }
            for (String l : last) sb.append(l).append('\n');
        } catch (Exception e) { sb.append(e); }
        TextView tv = new TextView(this);
        tv.setText(sb); tv.setTextSize(10); tv.setTextIsSelectable(true); tv.setPadding(24, 24, 24, 24);
        android.widget.ScrollView sv = new android.widget.ScrollView(this); sv.addView(tv);
        new AlertDialog.Builder(this).setTitle(f.getName()).setView(sv).setPositiveButton(R.string.close, null).show();
    }
}
