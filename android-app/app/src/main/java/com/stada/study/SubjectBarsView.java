package com.stada.study;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SubjectBarsView extends View {
    public static final class Bar {
        public String label;
        public int color;
        public long seconds;
        public Bar(String label, int color, long seconds) { this.label = label; this.color = color; this.seconds = seconds; }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<Bar> bars = new ArrayList<>();

    public SubjectBarsView(Context context) { super(context); }
    public void setBars(List<Bar> values) { bars = values == null ? new ArrayList<>() : values; requestLayout(); invalidate(); }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = Ui.dp(getContext(), 64) * Math.max(1, bars.size());
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bars.isEmpty()) return;
        float rowH = Ui.dp(getContext(), 64);
        long max = 1;
        for (Bar bar : bars) max = Math.max(max, bar.seconds);
        float right = getWidth() - Ui.dp(getContext(), 4);
        float left = Ui.dp(getContext(), 4);
        for (int i = 0; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            float top = i * rowH + Ui.dp(getContext(), 7);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            paint.setTextSize(Ui.dp(getContext(), 12));
            paint.setColor(Ui.TEXT);
            canvas.drawText(bar.label, right, top + Ui.dp(getContext(), 13), paint);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(Ui.dp(getContext(), 10));
            paint.setColor(Ui.MUTED);
            double hours = bar.seconds / 3600.0;
            canvas.drawText(PersianDates.toFa(String.format(Locale.US, "%.1f ساعت", hours)), left, top + Ui.dp(getContext(), 13), paint);
            RectF track = new RectF(left, top + Ui.dp(getContext(), 23), right, top + Ui.dp(getContext(), 34));
            paint.setColor(0xFF1F2D40);
            canvas.drawRoundRect(track, Ui.dp(getContext(), 6), Ui.dp(getContext(), 6), paint);
            float progressWidth = Math.max(Ui.dp(getContext(), 4), (right - left) * bar.seconds / (float) max);
            RectF fill = new RectF(right - progressWidth, track.top, right, track.bottom);
            paint.setColor(bar.color);
            canvas.drawRoundRect(fill, Ui.dp(getContext(), 6), Ui.dp(getContext(), 6), paint);
        }
    }
}
