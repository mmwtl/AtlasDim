package com.mmwtl.atlasdim;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;

/** Дуга в просвете между левой карточкой и дорогой штатной приборки Atlas 1920×532. */
final class RpmGauge {
    private static final float STEP = 8.5f; // градусов на 1000 об/мин
    private static final int RADIUS = 400;
    private static final String DIGITS = "01234567";
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SweepGradient band = new SweepGradient(0, 0,
            new int[] {0xff377aff, 0xff20dcff, 0xff92faff, 0xffffb14d, 0xffff394e},
            new float[] {0.5f, 0.565f, 0.623f, 0.638f, 0.645f});
    private final RadialGradient glow = new RadialGradient(-RADIUS, 0, 42,
            0xb0bfffff, 0x00a0eaff, Shader.TileMode.CLAMP);
    private final Path needle = new Path();
    private float shown = -1;
    private long lastFrame;

    RpmGauge() {
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextAlign(Paint.Align.CENTER);
        needle.moveTo(-424, -4);
        needle.lineTo(-359, 0);
        needle.lineTo(-424, 4);
        needle.close();
    }

    // Не выдаём потерю связи за остановку двигателя. После разрыва сразу показываем новое значение.
    float advance(float rpm, long now) {
        long dt = now - lastFrame;
        lastFrame = now;
        if (rpm < 0 || shown < 0 || dt > 350) {
            shown = rpm;
        } else {
            shown += (rpm - shown) * (float) -Math.expm1(-dt / 52.0);
            if (Math.abs(shown - rpm) < 1) shown = rpm;
        }
        return shown;
    }

    void draw(Canvas canvas, float rpm) {
        float level = Math.min(7, rpm / 1000f);
        canvas.save();
        canvas.translate(1000, 400);
        paint.setStyle(Paint.Style.STROKE);
        arc(canvas, 378, -0.3f, 7.6f, 94, 0xb803101c);
        arc(canvas, 400, 0, 7, 21, 0xe225394c);
        arc(canvas, 400, 6, 1, 21, 0xff632131);
        arc(canvas, 416, 6, 1, 3, 0xffff4153);
        if (level > 0) {
            paint.setShader(band);
            arc(canvas, 400, 0, level, 21, 0xffffffff);
            arc(canvas, 416, 0, level, 3, 0xffffffff);
            paint.setShader(null);
        }
        canvas.save();
        for (int i = 0; i <= 70; i++) {
            boolean major = i % 10 == 0;
            paint.setStrokeWidth(major ? 3 : 1.5f);
            paint.setColor(i >= 60 ? 0xffff5965 : major ? 0xffe6f4ff : 0xbaacccde);
            canvas.drawLine(-385, 0, major ? -365 : i % 5 == 0 ? -372 : -379, 0, paint);
            if (i > 0 && i < 70) {
                paint.setColor(0x99030f1b);
                canvas.drawLine(-411, 0, -389, 0, paint);
            }
            if (major) {
                canvas.save();
                canvas.rotate(-i * STEP / 10, -346, 0);
                paint.setStyle(Paint.Style.FILL);
                paint.setTextSize(25);
                paint.setColor(i >= 60 ? 0xffff6972 : 0xffeff8ff);
                canvas.drawText(DIGITS, i / 10, i / 10 + 1, -346, 9, paint);
                paint.setStyle(Paint.Style.STROKE);
                canvas.restore();
            }
            canvas.rotate(STEP / 10);
        }
        canvas.restore();
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(16);
        paint.setColor(0xa003101c);
        canvas.drawRoundRect(-296, -26, -194, 2, 6, 6, paint);
        paint.setColor(0xffdae7f3);
        canvas.drawText("×1000 RPM", -245, -6, paint);
        if (level >= 0) {
            canvas.rotate(level * STEP);
            paint.setShader(glow);
            canvas.drawCircle(-RADIUS, 0, 42, paint);
            paint.setShader(null);
            paint.setColor(0xffffffff);
            canvas.drawPath(needle, paint);
        }
        canvas.restore();
    }

    private void arc(Canvas canvas, int radius, float from, float length, int width, int color) {
        paint.setStrokeWidth(width);
        paint.setColor(color);
        canvas.drawArc(-radius, -radius, radius, radius, 180 + from * STEP, length * STEP, false, paint);
    }
}
