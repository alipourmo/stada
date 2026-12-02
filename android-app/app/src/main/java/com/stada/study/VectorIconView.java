package com.stada.study;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Small hand-drawn vector icon set; intentionally avoids emoji and icon libraries. */
public final class VectorIconView extends View {
    private final String name;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int tint;

    public VectorIconView(Context context, String name, int tint) {
        super(context);
        this.name = name == null ? "book" : name;
        this.tint = tint;
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setTint(int color) { tint = color; invalidate(); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        if (size <= 0) return;
        canvas.save();
        canvas.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
        canvas.scale(size / 24f, size / 24f);
        paint.setColor(tint);
        paint.setStrokeWidth(1.8f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        drawNamed(canvas);
        canvas.restore();
    }

    private void drawNamed(Canvas c) {
        switch (name) {
            case "home":
                poly(c, true, 3, 11, 12, 3, 21, 11);
                line(c, 5.5f, 9.5f, 5.5f, 21); line(c, 18.5f, 9.5f, 18.5f, 21);
                line(c, 5.5f, 21, 18.5f, 21); rect(c, 9.5f, 14, 14.5f, 21); break;
            case "log": case "edit": case "clipboard":
                roundedRect(c, 4, 4, 20, 22, 2);
                roundedRect(c, 9, 2.5f, 15, 7, 1);
                line(c, 8, 11, 16, 11); line(c, 8, 15, 16, 15); line(c, 8, 19, 13, 19); break;
            case "planner": case "calendar":
                roundedRect(c, 4, 5, 20, 21, 2);
                line(c, 8, 3, 8, 7); line(c, 16, 3, 16, 7); line(c, 4, 9, 20, 9);
                line(c, 8, 13, 9.5f, 13); line(c, 13, 13, 14.5f, 13); line(c, 8, 17, 9.5f, 17); break;
            case "pomo": case "timer":
                line(c, 9, 2, 15, 2); line(c, 12, 7, 12, 12); line(c, 12, 12, 15, 14);
                circle(c, 12, 13, 9); line(c, 18.7f, 6.5f, 20.5f, 4.7f); break;
            case "reports": case "chart":
                line(c, 4, 4, 4, 20); line(c, 4, 20, 21, 20);
                poly(c, false, 7, 16, 10.5f, 11.5f, 13.5f, 14, 19, 7); break;
            case "class": case "trophy":
                roundedRect(c, 8, 3, 16, 11, 2); line(c, 8, 5, 4, 5); line(c, 4, 5, 4, 8);
                line(c, 4, 8, 8, 11); line(c, 16, 5, 20, 5); line(c, 20, 5, 20, 8); line(c, 20, 8, 16, 11);
                line(c, 12, 11, 12, 17); line(c, 8, 20, 16, 20); line(c, 9, 17, 15, 17); break;
            case "menu":
                line(c, 4, 6, 20, 6); line(c, 4, 12, 20, 12); line(c, 4, 18, 20, 18); break;
            case "flame":
                poly(c, false, 12, 22, 6, 17, 6, 13, 8, 9, 9, 5, 12, 9, 14, 6, 17, 11, 19, 15, 17, 19, 12, 22);
                poly(c, false, 12, 21, 9.5f, 18, 10, 15.5f, 12, 13, 14, 16, 14.5f, 18.5f, 12, 21); break;
            case "target":
                circle(c, 12, 12, 9); circle(c, 12, 12, 5); circle(c, 12, 12, 1); break;
            case "plus":
                line(c, 12, 5, 12, 19); line(c, 5, 12, 19, 12); break;
            case "check":
                poly(c, false, 4, 12.5f, 9.5f, 18, 20, 6); break;
            case "delete": case "trash":
                line(c, 3, 6, 21, 6); line(c, 8, 6, 8, 4); line(c, 8, 4, 16, 4); line(c, 16, 4, 16, 6);
                poly(c, false, 5, 7, 6, 20, 18, 20, 19, 7); line(c, 10, 10, 10, 17); line(c, 14, 10, 14, 17); break;
            case "settings":
                circle(c, 12, 12, 3.2f); circle(c, 12, 12, 8.5f);
                line(c, 12, 1.8f, 12, 4); line(c, 12, 20, 12, 22.2f);
                line(c, 1.8f, 12, 4, 12); line(c, 20, 12, 22.2f, 12);
                line(c, 4.8f, 4.8f, 6.4f, 6.4f); line(c, 17.6f, 17.6f, 19.2f, 19.2f);
                line(c, 17.6f, 6.4f, 19.2f, 4.8f); line(c, 4.8f, 19.2f, 6.4f, 17.6f); break;
            case "logout":
                roundedRect(c, 3, 4, 13, 20, 2); line(c, 11, 12, 21, 12);
                line(c, 17, 8, 21, 12); line(c, 17, 16, 21, 12); break;
            case "user":
                circle(c, 12, 8, 4); arc(c, 4, 12, 20, 24, 180, 180); break;
            case "clock":
                circle(c, 12, 12, 9); line(c, 12, 7, 12, 12); line(c, 12, 12, 15.5f, 14); break;
            case "book": case "library": case "languages":
                poly(c, false, 4, 4, 16, 4, 20, 6, 20, 21, 6, 19, 4, 20, 4, 4);
                line(c, 4, 6, 6, 5); line(c, 8, 8, 16, 8); line(c, 8, 12, 16, 12); line(c, 8, 16, 14, 16); break;
            case "flask": case "microscope":
                line(c, 9, 3, 15, 3); line(c, 10, 3, 10, 9); line(c, 14, 3, 14, 9);
                poly(c, false, 10, 9, 5, 18, 5, 20, 19, 20, 19, 18, 14, 9);
                line(c, 7, 15, 17, 15); break;
            case "dna": case "brain":
                poly(c, false, 6, 3, 6, 8, 18, 12, 18, 16, 6, 21);
                poly(c, false, 18, 3, 18, 8, 6, 12, 6, 16, 18, 21);
                line(c, 8, 5, 16, 5); line(c, 7, 9, 17, 9); line(c, 7, 15, 17, 15); line(c, 8, 19, 16, 19); break;
            case "zap":
                poly(c, false, 13, 2, 5, 13, 11, 13, 10, 22, 19, 10, 13, 10, 13, 2); break;
            case "calculator":
                roundedRect(c, 5, 3, 19, 21, 2); rect(c, 8, 6, 16, 10);
                circle(c, 9, 14, 0.7f); circle(c, 14, 14, 0.7f); circle(c, 9, 18, 0.7f); circle(c, 14, 18, 0.7f); break;
            case "globe":
                circle(c, 12, 12, 9); line(c, 3, 12, 21, 12); arc(c, 6, 3, 18, 21, 90, 180); arc(c, 6, 3, 18, 21, -90, 180); break;
            case "laptop":
                roundedRect(c, 5, 4, 19, 16, 1); poly(c, false, 3, 19, 5, 16, 19, 16, 21, 19, 3, 19); break;
            case "palette":
                circle(c, 12, 12, 9); dot(c, 7.5f, 10, 0.8f); dot(c, 11, 7, 0.8f); dot(c, 15, 8, 0.8f); dot(c, 16, 13, 0.8f); break;
            case "scale":
                line(c, 12, 3, 12, 20); line(c, 5, 7, 19, 7); line(c, 7, 7, 3, 14); line(c, 7, 7, 11, 14); line(c, 3, 14, 11, 14);
                line(c, 17, 7, 13, 14); line(c, 17, 7, 21, 14); line(c, 13, 14, 21, 14); line(c, 7, 21, 17, 21); break;
            case "share":
                line(c, 12, 16, 12, 4); line(c, 7, 9, 12, 4); line(c, 17, 9, 12, 4);
                poly(c, false, 5, 14, 5, 20, 19, 20, 19, 14); break;
            case "refresh":
                poly(c, false, 20, 7, 20, 12, 15, 12); arc(c, 5, 5, 19, 19, 210, 220);
                poly(c, false, 4, 17, 4, 12, 9, 12); arc(c, 5, 5, 19, 19, 30, 220); break;
            case "chevron":
                poly(c, false, 9, 5, 16, 12, 9, 19); break;
            default:
                roundedRect(c, 4, 5, 20, 19, 2); line(c, 8, 9, 16, 9); line(c, 8, 13, 16, 13); line(c, 8, 17, 13, 17); break;
        }
    }

    private void line(Canvas c, float x1, float y1, float x2, float y2) { c.drawLine(x1, y1, x2, y2, paint); }
    private void circle(Canvas c, float x, float y, float r) { c.drawCircle(x, y, r, paint); }
    private void rect(Canvas c, float l, float t, float r, float b) { c.drawRect(l, t, r, b, paint); }
    private void roundedRect(Canvas c, float l, float t, float r, float b, float radius) { c.drawRoundRect(new RectF(l, t, r, b), radius, radius, paint); }
    private void arc(Canvas c, float l, float t, float r, float b, float start, float sweep) { c.drawArc(new RectF(l, t, r, b), start, sweep, false, paint); }
    private void dot(Canvas c, float x, float y, float r) {
        Paint.Style old = paint.getStyle(); paint.setStyle(Paint.Style.FILL); c.drawCircle(x, y, r, paint); paint.setStyle(old);
    }
    private void poly(Canvas c, boolean close, float... pts) {
        if (pts.length < 4) return;
        Path path = new Path(); path.moveTo(pts[0], pts[1]);
        for (int i = 2; i + 1 < pts.length; i += 2) path.lineTo(pts[i], pts[i + 1]);
        if (close) path.close();
        c.drawPath(path, paint);
    }
}
