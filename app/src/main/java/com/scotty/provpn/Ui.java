package com.scotty.provpn;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

/** Helpers for building rows and text in code. */
final class Ui {
    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int color(Context c, int res) { return ContextCompat.getColor(c, res); }

    static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }

    static Drawable selectable(Context c) {
        TypedArray ta = c.obtainStyledAttributes(new int[]{android.R.attr.selectableItemBackground});
        Drawable d = ta.getDrawable(0);
        ta.recycle();
        return d;
    }

    /** "42.7 Mbps" with a smaller unit. */
    static CharSequence speed(double mbps) {
        String v = String.format(java.util.Locale.US, "%.1f", mbps);
        SpannableString s = new SpannableString(v + " Mbps");
        s.setSpan(new RelativeSizeSpan(0.58f), v.length(), s.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    /** Title text where the last word gets the accent colour: "Scotty Pro" + "VPN". */
    static CharSequence accentTitle(Context c, String head, String tail) {
        SpannableString s = new SpannableString(head + " " + tail);
        s.setSpan(new ForegroundColorSpan(color(c, R.color.accent_cyan)), head.length() + 1, s.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(color(c, R.color.divider));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f)));
        lp.setMargins(dp(c, 14), 0, dp(c, 14), 0);
        v.setLayoutParams(lp);
        return v;
    }

    static TextView sectionHeader(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(color(c, R.color.accent_cyan));
        t.setTextSize(13);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(dp(c, 6), dp(c, 18), dp(c, 6), dp(c, 6));
        return t;
    }

    /**
     * A tappable row: icon, title, optional subtitle, optional trailing view.
     * Returns the row; the subtitle TextView is tagged so callers can update it via {@link #setSub}.
     */
    static LinearLayout row(Context c, String icon, int iconColor, String title, String sub, View trailing, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        row.setMinimumHeight(dp(c, 52));
        if (click != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setForeground(selectable(c));
            row.setOnClickListener(click);
        }

        IconView iv = new IconView(c);
        iv.setIcon(icon);
        iv.setTint(iconColor);
        row.addView(iv, new LinearLayout.LayoutParams(dp(c, 26), dp(c, 26)));

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.setMargins(dp(c, 14), 0, dp(c, 8), 0);
        row.addView(texts, tl);

        TextView tt = new TextView(c);
        tt.setText(title);
        tt.setTextColor(color(c, R.color.text));
        tt.setTextSize(15);
        texts.addView(tt);

        if (sub != null) {
            TextView st = new TextView(c);
            st.setText(sub);
            st.setTextColor(color(c, R.color.text2));
            st.setTextSize(11.5f);
            st.setTag("sub");
            texts.addView(st);
        }
        if (trailing != null) row.addView(trailing);
        return row;
    }

    static void setSub(LinearLayout row, String text) {
        View texts = row.getChildAt(1);
        if (texts instanceof LinearLayout) {
            View st = ((LinearLayout) texts).findViewWithTag("sub");
            if (st instanceof TextView) ((TextView) st).setText(text);
        }
    }

    static IconView chevron(Context c) {
        IconView v = new IconView(c);
        v.setIcon("chevron");
        v.setTint(color(c, R.color.text2));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 24), dp(c, 24)));
        return v;
    }
}
