package com.stada.study;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

public final class TimerDialView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int remainingSeconds = 25 * 60;
    private int totalSeconds = 25 * 60;
    private int accent = Ui.GREEN;
    private String caption = "مطالعه";

    public TimerDialView(Context context) { super(context); }

    public void update(int remaining, int total, int color, String label) {
        remainingSeconds = Math.max(0, remaining);
        totalSeconds = Math.max(1, total);
        accent = color;
        caption = label;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float side = Math.min(getWidth(), getHeight());
        if (side <= 0) return;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = side * 0.39f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(side * 0.045f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xFF26364A);
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setColor(accent);
        float progress = Math.max(0f, Math.min(1f, (float) remainingSeconds / totalSeconds));
        RectF oval = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);
        canvas.drawArc(oval, -90, 360 * progress, false, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.TEXT);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(side * 0.155f);
        canvas.drawText(PersianDates.clock(remainingSeconds), cx, cy + side * 0.04f, paint);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setTextSize(side * 0.052f);
        paint.setColor(Ui.MUTED);
        canvas.drawText(caption, cx, cy + side * 0.17f, paint);
    }
}
