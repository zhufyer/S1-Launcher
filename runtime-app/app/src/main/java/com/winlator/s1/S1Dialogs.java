package com.winlator.s1;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.winlator.R;

/** Game-styled dialogs (replace the stock gray AlertDialog). */
public final class S1Dialogs {
    private S1Dialogs() {}

    public interface OnPick { void on(int index); }

    static int dp(Activity a, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, a.getResources().getDisplayMetrics());
    }

    private static Dialog base(Activity a, CharSequence title) {
        Dialog d = new Dialog(a, R.style.S1Dialog);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.s1_dialog);
        ((TextView) d.findViewById(R.id.S1DlgTitle)).setText(title);
        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(Math.min(dp(a, 460), a.getResources().getDisplayMetrics().widthPixels - dp(a, 32)), ViewGroup.LayoutParams.WRAP_CONTENT);
            w.getDecorView().setSystemUiVisibility(a.getWindow().getDecorView().getSystemUiVisibility());
        }
        d.setOnShowListener(x -> {
            View sv = d.findViewById(R.id.S1DlgScroll);
            int max = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.55f);
            if (sv.getHeight() > max) { ViewGroup.LayoutParams lp = sv.getLayoutParams(); lp.height = max; sv.setLayoutParams(lp); }
        });
        return d;
    }

    static TextView button(Activity a, CharSequence text, boolean primary, View.OnClickListener l) {
        TextView b = new TextView(a);
        b.setText(text);
        b.setTextSize(14);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(primary ? Color.parseColor("#14200E") : Color.parseColor("#E8E4C9"));
        b.setBackgroundResource(primary ? R.drawable.s1_btn_primary : R.drawable.s1_btn_tile);
        b.setPadding(dp(a, 18), 0, dp(a, 18), 0);
        b.setMinWidth(dp(a, 96));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(a, 42));
        lp.setMarginStart(dp(a, 8));
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    public static Dialog message(Activity a, CharSequence title, CharSequence msg) {
        return confirm(a, title, msg, a.getString(R.string.s1_ok), null);
    }

    public static Dialog confirm(Activity a, CharSequence title, CharSequence msg, CharSequence okText, Runnable onOk) {
        Dialog d = base(a, title);
        TextView tv = new TextView(a);
        tv.setText(msg);
        tv.setTextColor(Color.parseColor("#E8E4C9"));
        tv.setTextSize(14);
        tv.setLineSpacing(0, 1.2f);
        ((LinearLayout) d.findViewById(R.id.S1DlgBody)).addView(tv);
        LinearLayout btns = d.findViewById(R.id.S1DlgButtons);
        if (onOk != null) btns.addView(button(a, a.getString(R.string.s1_cancel), false, v -> d.dismiss()));
        btns.addView(button(a, okText, true, v -> { d.dismiss(); if (onOk != null) onOk.run(); }));
        d.show();
        return d;
    }

    /** Menu with an icon per row (in-game pause menu). */
    public static Dialog menu(Activity a, CharSequence title, CharSequence[] items, int[] icons, OnPick pick) {
        Dialog d = choose(a, title, items, -1, pick);
        LinearLayout body = d.findViewById(R.id.S1DlgBody);
        for (int i = 0; i < body.getChildCount() && i < icons.length; i++)
            ((TextView) body.getChildAt(i)).setCompoundDrawablesRelativeWithIntrinsicBounds(icons[i], 0, 0, 0);
        return d;
    }

    public static Dialog choose(Activity a, CharSequence title, CharSequence[] items, int selected, OnPick pick) {
        Dialog d = base(a, title);
        LinearLayout body = d.findViewById(R.id.S1DlgBody);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView row = new TextView(a);
            row.setText(items[i]);
            row.setCompoundDrawablesRelativeWithIntrinsicBounds(i == selected ? R.drawable.s1_ic_radio_on : R.drawable.s1_ic_radio_off, 0, 0, 0);
            row.setCompoundDrawablePadding(dp(a, 12));
            row.setTextColor(Color.parseColor(i == selected ? "#F1EDD2" : "#D8D4BA"));
            row.setTextSize(15);
            row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            row.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            row.setBackgroundResource(i == selected ? R.drawable.s1_row_selected : R.drawable.s1_row);
            row.setPadding(dp(a, 14), 0, dp(a, 14), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 46));
            lp.bottomMargin = dp(a, 6);
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> { d.dismiss(); pick.on(idx); });
            body.addView(row);
        }
        ((LinearLayout) d.findViewById(R.id.S1DlgButtons)).addView(button(a, a.getString(R.string.s1_close), false, v -> d.dismiss()));
        d.show();
        return d;
    }

    /** List with an optional leading action row that has its own icon (e.g. share). */
    public static Dialog chooseWithAction(Activity a, CharSequence title, CharSequence actionText, int actionIcon, Runnable action, CharSequence[] items, OnPick pick) {
        Dialog d = choose(a, title, items, -1, pick);
        LinearLayout body = d.findViewById(R.id.S1DlgBody);
        for (int i = 0; i < body.getChildCount(); i++) ((TextView) body.getChildAt(i)).setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.s1_ic_logs, 0, 0, 0);
        TextView row = new TextView(a);
        row.setText(actionText);
        row.setTextColor(Color.parseColor("#F1EDD2"));
        row.setTextSize(15);
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setBackgroundResource(R.drawable.s1_row_selected);
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(actionIcon, 0, 0, 0);
        row.setCompoundDrawablePadding(dp(a, 12));
        row.setPadding(dp(a, 14), 0, dp(a, 14), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 46));
        lp.bottomMargin = dp(a, 6);
        row.setLayoutParams(lp);
        row.setOnClickListener(v -> { d.dismiss(); action.run(); });
        body.addView(row, 0);
        return d;
    }

    public static Dialog text(Activity a, CharSequence title, CharSequence content) {
        Dialog d = base(a, title);
        TextView tv = new TextView(a);
        tv.setText(content);
        tv.setTextColor(Color.parseColor("#D8D4BA"));
        tv.setTextSize(10);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setTextDirection(View.TEXT_DIRECTION_LTR);
        ((LinearLayout) d.findViewById(R.id.S1DlgBody)).addView(tv);
        ((LinearLayout) d.findViewById(R.id.S1DlgButtons)).addView(button(a, a.getString(R.string.s1_close), true, v -> d.dismiss()));
        d.show();
        return d;
    }
}
