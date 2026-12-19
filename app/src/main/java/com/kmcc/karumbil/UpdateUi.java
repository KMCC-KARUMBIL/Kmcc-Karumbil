package com.kmcc.karumbil;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** KMCC themed (green + gold) dialogs for update status messages. */
public final class UpdateUi {
    private static final int GREEN = Color.parseColor("#064635");
    private static final int GREEN_DK = Color.parseColor("#03281E");
    private static final int GOLD = Color.parseColor("#D4A62A");
    private static final int TEXT_LT = Color.parseColor("#E6F2EC");
    private static final int TEXT_MUT = Color.parseColor("#9FC2B2");

    private UpdateUi() {}

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    private static GradientDrawable box(int fill, int radius, int strokeW, int stroke, Activity a) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(a, radius));
        if (strokeW > 0) g.setStroke(dp(a, strokeW), stroke);
        return g;
    }

    private static TextView tv(Activity a, String t, int sp, int color, boolean bold) {
        TextView v = new TextView(a);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private static TextView button(Activity a, String label, boolean primary, View.OnClickListener l) {
        TextView b = tv(a, label, 15, primary ? GREEN_DK : GOLD, true);
        b.setPadding(dp(a, 16), dp(a, 12), dp(a, 16), dp(a, 12));
        b.setBackground(primary ? box(GOLD, 14, 0, 0, a) : box(Color.TRANSPARENT, 14, 1, GOLD, a));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(a, 5), 0, dp(a, 5), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    /**
     * @param icon      emoji shown in the gold circle
     * @param chip      small version line (e.g. "v3.15  ->  v3.16"), may be null
     * @param spinner   show an indeterminate progress bar
     * @param primary   primary button label (null = no buttons)
     * @param secondary secondary button label (null = none)
     */
    public static Dialog show(final Activity a, String icon, String title, String message, String chip,
                              boolean spinner, String primary, final Runnable onPrimary,
                              String secondary, final Runnable onSecondary) {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(a, 22), dp(a, 26), dp(a, 22), dp(a, 20));
        card.setBackground(box(GREEN, 24, 2, GOLD, a));

        TextView ic = tv(a, icon, 30, Color.WHITE, false);
        ic.setBackground(box(GREEN_DK, 40, 2, GOLD, a));
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(a, 72), dp(a, 72));
        icLp.bottomMargin = dp(a, 14);
        ic.setLayoutParams(icLp);
        card.addView(ic);

        card.addView(tv(a, title, 20, Color.WHITE, true));

        if (chip != null) {
            TextView c = tv(a, chip, 14, GOLD, true);
            c.setPadding(dp(a, 14), dp(a, 6), dp(a, 14), dp(a, 6));
            c.setBackground(box(GREEN_DK, 20, 1, GOLD, a));
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.topMargin = dp(a, 12);
            c.setLayoutParams(cLp);
            card.addView(c);
        }

        if (message != null) {
            TextView m = tv(a, message, 14, TEXT_LT, false);
            m.setLineSpacing(0f, 1.2f);
            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mLp.topMargin = dp(a, 12);
            m.setLayoutParams(mLp);
            card.addView(m);
        }

        if (spinner) {
            ProgressBar pb = new ProgressBar(a);
            pb.setIndeterminate(true);
            pb.getIndeterminateDrawable().setColorFilter(GOLD, android.graphics.PorterDuff.Mode.SRC_IN);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(a, 36), dp(a, 36));
            pLp.topMargin = dp(a, 16);
            pb.setLayoutParams(pLp);
            card.addView(pb);
        }

        if (primary != null) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.topMargin = dp(a, 20);
            row.setLayoutParams(rLp);
            if (secondary != null) {
                row.addView(button(a, secondary, false, v -> { d.dismiss(); if (onSecondary != null) onSecondary.run(); }));
            }
            row.addView(button(a, primary, true, v -> { d.dismiss(); if (onPrimary != null) onPrimary.run(); }));
            card.addView(row);
        }

        d.setContentView(card);
        d.setCancelable(!spinner);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.88f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        if (!a.isFinishing() && !a.isDestroyed()) d.show();
        return d;
    }
}
