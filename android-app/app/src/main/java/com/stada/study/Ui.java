package com.stada.study;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = 0xFF09111E;
    static final int SURFACE = 0xFF101B2A;
    static final int SURFACE_2 = 0xFF142235;
    static final int BORDER = 0xFF26364A;
    static final int TEXT = 0xFFF1F5F9;
    static final int MUTED = 0xFF94A3B8;
    static final int GREEN = 0xFF00D4AA;
    static final int CYAN = 0xFF38BDF8;
    static final int PURPLE = 0xFFA78BFA;
    static final int RED = 0xFFF87171;
    static final int ORANGE = 0xFFFB923C;

    private Ui() {}

    static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static LinearLayout column(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return v;
    }

    static LinearLayout row(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return v;
    }

    static TextView text(Context c, String value, float size, int color, boolean bold) {
        TextView v = new TextView(c);
        v.setText(value == null ? "" : value);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        else v.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        v.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        v.setIncludeFontPadding(false);
        return v;
    }

    static TextView centerText(Context c, String value, float size, int color, boolean bold) {
        TextView v = text(c, value, size, color, bold);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    static TextView button(Context c, String value, int background, int foreground, Runnable click) {
        TextView v = text(c, value, 13, foreground, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        v.setBackground(shape(background, background == SURFACE_2 ? BORDER : background, 13));
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(view -> { if (click != null) click.run(); });
        return v;
    }

    static TextView outlinedButton(Context c, String value, int foreground, Runnable click) {
        TextView v = text(c, value, 12, foreground, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        v.setBackground(shape(SURFACE, BORDER, 12));
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(view -> { if (click != null) click.run(); });
        return v;
    }

    static EditText input(Context c, String hint, int inputType, boolean multiline) {
        EditText e = new EditText(c);
        e.setTextSize(14);
        e.setTextColor(TEXT);
        e.setHintTextColor(0xFF64748B);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setSingleLine(!multiline);
        e.setMinHeight(dp(c, multiline ? 94 : 48));
        e.setPadding(dp(c, 13), dp(c, multiline ? 11 : 8), dp(c, 13), dp(c, multiline ? 11 : 8));
        e.setBackground(shape(SURFACE_2, BORDER, 12));
        e.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        e.setGravity(Gravity.RIGHT | (multiline ? Gravity.TOP : Gravity.CENTER_VERTICAL));
        if (multiline) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    static GradientDrawable shape(int fill, int stroke, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radiusDp);
        if (stroke != fill) d.setStroke(1, stroke);
        return d;
    }

    static LinearLayout card(Context c) {
        LinearLayout v = column(c);
        v.setPadding(dp(c, 16), dp(c, 15), dp(c, 16), dp(c, 15));
        v.setBackground(shape(SURFACE, BORDER, 18));
        return v;
    }

    static LinearLayout.LayoutParams lp(Context c, int width, int height) {
        return new LinearLayout.LayoutParams(width < 0 ? width : dp(c, width), height < 0 ? height : dp(c, height));
    }

    static LinearLayout.LayoutParams weight(Context c, float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
    }

    static void margin(Context c, View view, int start, int top, int end, int bottom) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) raw;
            p.setMargins(dp(c, start), dp(c, top), dp(c, end), dp(c, bottom));
            view.setLayoutParams(p);
        }
    }

    static TextView label(Context c, String value) {
        TextView v = text(c, value, 12, MUTED, true);
        v.setPadding(0, dp(c, 10), 0, dp(c, 7));
        return v;
    }
}
