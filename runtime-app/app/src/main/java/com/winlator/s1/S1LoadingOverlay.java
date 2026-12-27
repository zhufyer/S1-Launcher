package com.winlator.s1;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import com.winlator.R;
import java.util.Locale;

/** Full-screen Schedule I loading screen shown over the X server until the game window appears. */
public class S1LoadingOverlay {
    private final Activity activity;
    private final View root;
    private final ProgressBar bar;
    private final TextView stage, percent, detail;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int target = 120, cap = 150, progress = 0;
    private volatile boolean done, failed;
    private boolean gfxError;
    private final long startedAt = System.currentTimeMillis();
    private boolean slowShown;

    public S1LoadingOverlay(Activity a, Runnable onExit) {
        activity = a;
        root = LayoutInflater.from(a).inflate(R.layout.s1_loading, null);
        a.addContentView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bar = root.findViewById(R.id.S1LoadBar);
        stage = root.findViewById(R.id.S1LoadStage);
        percent = root.findViewById(R.id.S1LoadPercent);
        detail = root.findViewById(R.id.S1LoadDetail);
        root.findViewById(R.id.S1LoadShare).setOnClickListener(v -> S1Report.share(a));
        root.findViewById(R.id.S1LoadExit).setOnClickListener(v -> onExit.run());
        setStage(R.string.s1_load_runtime, 150, 220);
        ui.post(tick);
        startDxvkWatch();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (done) return;
            if (!failed && !slowShown && System.currentTimeMillis() - startedAt > 150_000) {
                slowShown = true;   // still loading after 2.5 min: offer logs/exit without stopping
                root.findViewById(R.id.S1LoadError).setVisibility(View.VISIBLE);
                S1Log.i("Loading takes longer than 150 s");
            }
            if (!failed) {
                if (progress < target) progress += Math.max(1, (target - progress) / 12);
                else if (progress < cap) progress += 1;     // slow creep so it never looks frozen
                bar.setProgress(progress);
                percent.setText(String.format(Locale.US, "%d%%", progress / 10));
            }
            ui.postDelayed(this, 120);
        }
    };

    private void setStage(int textRes, int newTarget, int newCap) {
        ui.post(() -> {
            if (failed || done) return;
            stage.setText(textRes);
            target = Math.max(target, newTarget);
            cap = Math.max(cap, newCap);
        });
    }

    public boolean isShowing() { return !done || failed; }

    /** DXVK writes to logs/*_d3d11.log, not to stdout: watch it for a lost GPU device (black screen + freeze). */
    private void startDxvkWatch() {
        Thread t = new Thread(() -> {
            long until = System.currentTimeMillis() + 10 * 60_000L;
            while (!failed && System.currentTimeMillis() < until) {
                try { Thread.sleep(1500); } catch (InterruptedException e) { return; }
                checkMemory();
                java.io.File[] fs = S1Paths.logs().listFiles((d, n) -> !n.startsWith("prev-") && (n.endsWith("_d3d11.log") || n.endsWith("_dxgi.log")));
                if (fs == null) continue;
                for (java.io.File f : fs) {
                    try {
                        if (com.winlator.core.FileUtils.readString(f).contains("VK_ERROR_DEVICE_LOST")) {
                            deviceLost = true;
                            S1Log.i("DXVK: VK_ERROR_DEVICE_LOST detected");
                            fail();
                            return;
                        }
                    } catch (Exception ignored) {}
                }
            }
        }, "s1-dxvk-watch");
        t.setDaemon(true);
        t.start();
    }

    private volatile boolean deviceLost;
    private boolean lowMemShown;
    private long lastMemLog;

    /** Android memory pressure (PSI) + MemAvailable: logged every 20 s, warns once when the phone starts thrashing. */
    private void checkMemory() {
        try {
            String psi = com.winlator.core.FileUtils.readString(new java.io.File("/proc/pressure/memory"));
            float full = 0;
            for (String ln : psi.split("\n")) if (ln.startsWith("full")) {
                int i = ln.indexOf("avg10=");
                if (i >= 0) full = Float.parseFloat(ln.substring(i + 6).split(" ")[0]);
            }
            long availMb = 0;
            for (String ln : com.winlator.core.FileUtils.readString(new java.io.File("/proc/meminfo")).split("\n"))
                if (ln.startsWith("MemAvailable:")) availMb = Long.parseLong(ln.replaceAll("[^0-9]", "")) / 1024;
            long now = System.currentTimeMillis();
            if (now - lastMemLog > 20_000) { lastMemLog = now; S1Log.i(String.format(Locale.US, "Memory: available %d MB, pressure full %.1f%%", availMb, full)); }
            if (!lowMemShown && (full > 10f || (availMb > 0 && availMb < 600))) {
                lowMemShown = true;
                S1Log.i("Low memory warning shown");
                ui.post(() -> { if (!failed) { stage.setText(R.string.s1_load_low_memory); stage.setTextColor(0xFFE0B050); } });
            }
        } catch (Exception ignored) {}
    }

    /** Every Wine/Box64 output line passes through here. */
    public void onLog(String line) {
        if (line == null || failed) return;
        String l = line.toLowerCase(Locale.ROOT);
        ui.post(() -> { if (!failed) detail.setText(line.trim()); });
        if (l.contains("esync") || l.contains("wineserver") || l.contains("wine: ")) setStage(R.string.s1_load_wine, 300, 380);
        if (l.contains("steam")) setStage(R.string.s1_load_steam, 380, 450);
        if (l.contains("dxvk") || l.contains("dxgi") || l.contains("d3d11")) setStage(R.string.s1_load_graphics, 500, 620);
        if (l.contains("unity") || l.contains("il2cpp") || l.contains("gameassembly") || l.contains("schedule")) setStage(R.string.s1_load_game, 700, 950);
        if (l.contains("required instance extensions not supported") || l.contains("vkcreateinstance failed") || l.contains("no vulkan devices")) gfxError = true;
        if (l.contains("unhandled page fault") || l.contains("unhandled exception") || l.contains("starting debugger") || l.contains("winedbg detected")) fail();
    }

    public void fail() {
        if (failed) return;
        failed = true;
        S1Log.i("Loading failed (gfxError=" + gfxError + ")");
        if (gfxError) {
            S1Settings st = new S1Settings(activity);
            String d = st.driver();
            if (d.startsWith("custom:")) { st.markDriverBad(d); S1Log.i("Driver marked incompatible, next start uses Auto: " + d); }
        }
        ui.post(() -> {
            if (done) {                       // game window was already shown: bring the screen back
                done = false;
                root.animate().cancel();
                root.setAlpha(1f);
                if (root.getParent() == null) activity.addContentView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
            if (deviceLost) {
                S1Settings st = new S1Settings(activity);
                int next = Math.min(st.compat() + 1, S1Settings.MAX_COMPAT);
                String[] names = activity.getResources().getStringArray(R.array.s1_compat_levels);
                stage.setText(activity.getString(R.string.s1_load_device_lost, names[next]));
            } else stage.setText(gfxError ? R.string.s1_load_gfx_failed : R.string.s1_load_failed);
            stage.setTextColor(0xFFE0B050);
            root.findViewById(R.id.S1LoadError).setVisibility(View.VISIBLE);
        });
    }

    /** Called when a window of the game is mapped. */
    private boolean windowSeen;

    public void onGameWindow() {
        if (done || failed || windowSeen) return;
        windowSeen = true;
        setStage(R.string.s1_load_game, 900, 980);
        ui.postDelayed(this::reveal, 3000);
    }

    private void reveal() {
        if (done || failed) return;
        done = true;
        S1Log.i("Game window shown");
        ui.post(() -> {
            bar.setProgress(1000);
            percent.setText("100%");
            root.animate().alpha(0f).setStartDelay(400).setDuration(450).withEndAction(() -> {
                ViewGroup p = (ViewGroup) root.getParent();
                if (p != null) p.removeView(root);
            }).start();
        });
    }
}
