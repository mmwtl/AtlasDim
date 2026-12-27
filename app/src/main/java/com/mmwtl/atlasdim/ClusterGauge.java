package com.mmwtl.atlasdim;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;

/** Зеркальные шкалы между карточками и дорогой штатной приборки Atlas 1920×532. */
final class ClusterGauge {
    static final int ARC = 0, TAPERED = 1, VERTICAL = 2;
    private static final int HEIGHT = 320;
    private static final float SWEEP = 47.5f;
    private static final String[] RPM = {"0", "1", "2", "3", "4", "5", "6", "7"};
    private static final String[] SPEED = {"0", "30", "60", "90", "120", "150", "180", "210", "240"};
    private final boolean speed;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SweepGradient band;
    private final LinearGradient verticalBand;
    private final Path verticalTrack = new Path();
    private final RadialGradient glow = new RadialGradient(-400, 0, 36,
            0xb0bfffff, 0x00a0eaff, Shader.TileMode.CLAMP);
    private final Path needle = new Path();
    private final Path taperedBand = new Path();
    private final Path straightBand = new Path();
    private float shown = -1;
    private long lastFrame;

    ClusterGauge(boolean speed) {
        this.speed = speed;
        band = speed ? new SweepGradient(0, 0, new int[] {0xff377aff, 0xff20dcff, 0xff92faff},
                new float[] {0.5f, 0.57f, 0.632f})
                : new SweepGradient(0, 0,
                new int[] {0xff377aff, 0xff20dcff, 0xff92faff, 0xffffb14d, 0xffff394e},
                new float[] {0.5f, 0.552f, 0.598f, 0.61f, 0.615f});
        verticalBand = new LinearGradient(0, 0, 0, -HEIGHT,
                speed ? new int[] {0xff377aff, 0xff20dcff, 0xff92faff}
                        : new int[] {0xff377aff, 0xff20dcff, 0xff92faff, 0xffffb14d, 0xffff394e},
                speed ? null : new float[] {0, 0.4f, 0.74f, 0.83f, 0.87f}, Shader.TileMode.CLAMP);
        verticalTrack.moveTo(-415, 0);
        verticalTrack.lineTo(-424, 0);
        verticalTrack.lineTo(-424, -HEIGHT);
        verticalTrack.lineTo(-390, -HEIGHT);
        verticalTrack.close();
        verticalTrack.addRect(-431, -HEIGHT, -428, 0, Path.Direction.CW);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextAlign(Paint.Align.CENTER);
        needle.moveTo(-424, -4);
        needle.lineTo(-359, 0);
        needle.lineTo(-424, 4);
        needle.close();
        Path edge = new Path();
        // Внутренний край неподвижен, наружный отходит от него на 9…34 px.
        for (int i = 0; i <= 120; i++) {
            float t = i / 120f;
            double angle = Math.toRadians(SWEEP * t);
            float x = -(float) Math.cos(angle), y = -(float) Math.sin(angle);
            float outer = 399 + 25 * t;
            if (i == 0) {
                taperedBand.moveTo(-outer, 0);
                edge.moveTo(-outer - 5, 0);
            } else {
                taperedBand.lineTo(x * outer, y * outer);
                edge.lineTo(x * (outer + 5), y * (outer + 5));
            }
        }
        taperedBand.arcTo(-390, -390, 390, 390, 180 + SWEEP, -SWEEP, false);
        taperedBand.close();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        Path outline = new Path();
        paint.getFillPath(edge, outline);
        taperedBand.addPath(outline);
        straightBand.addCircle(0, 0, 410.5f, Path.Direction.CW);
        straightBand.addCircle(0, 0, 389.5f, Path.Direction.CCW);
        straightBand.addCircle(0, 0, 417.5f, Path.Direction.CW);
        straightBand.addCircle(0, 0, 414.5f, Path.Direction.CCW);
    }

    float advance(float value, long now) {
        long dt = now - lastFrame;
        lastFrame = now;
        if (value < 0 || shown < 0 || dt > 350) {
            shown = value;
        } else {
            shown += (value - shown) * (float) -Math.expm1(-dt / 52.0);
            if (Math.abs(shown - value) < (speed ? 0.02f : 1)) shown = value;
        }
        return shown;
    }

    void draw(Canvas canvas, float value, int style) {
        boolean vertical = style == VERTICAL;
        boolean tapered = style == TAPERED;
        float level = Math.min(1, value / (speed ? 240 : 7000));
        canvas.save();
        canvas.translate(960 + (speed ? -1 : 1) * (vertical ? 80 : 40), 400);
        if (speed) canvas.scale(-1, 1);
        canvas.save();
        if (vertical) {
            paint.setStyle(Paint.Style.FILL);
            canvas.clipPath(verticalTrack);
            paint.setColor(0xe225394c);
            canvas.drawRect(-432, -HEIGHT, -390, 0, paint);
            if (!speed) {
                paint.setColor(0xff632131);
                canvas.drawRect(-432, -HEIGHT, -390, -HEIGHT * 6f / 7, paint);
                paint.setColor(0xffff4153);
                canvas.drawRect(-432, -HEIGHT, -425, -HEIGHT * 6f / 7, paint);
            }
            if (level > 0) {
                paint.setShader(verticalBand);
                canvas.drawRect(-432, -HEIGHT * level, -390, 0, paint);
                paint.setShader(null);
            }
            paint.setStyle(Paint.Style.STROKE);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            canvas.clipPath(tapered ? taperedBand : straightBand);
            int width = 64;
            arc(canvas, 400, 0, 1, width, 0xe225394c);
            if (!speed) arc(canvas, 400, 6f / 7, 1f / 7, width, 0xff632131);
            if (!speed) arc(canvas, 427, 6f / 7, 1f / 7, tapered ? 7 : 24, 0xffff4153);
            if (level > 0) {
                paint.setShader(band);
                arc(canvas, 400, 0, level, width, 0xffffffff);
                paint.setShader(null);
            }
        }
        String[] labels = speed ? SPEED : RPM;
        int perLabel = speed ? 6 : 10;
        int ticks = (labels.length - 1) * perLabel;
        paint.setColor(0x99030f1b);
        paint.setStrokeWidth(1.5f);
        for (int i = 1; i < ticks; i++) {
            if (vertical) canvas.translate(0, -HEIGHT / (float) ticks);
            else canvas.rotate(SWEEP / ticks);
            float start = vertical ? -424 : tapered ? -399 - 25f * i / ticks : -411;
            canvas.drawLine(start, 0, -389, 0, paint);
        }
        canvas.restore();
        canvas.save();
        paint.setShadowLayer(3, 0, 1, 0xff000916);
        if (vertical) canvas.translate(-25, 0);
        for (int i = 0; i <= ticks; i++) {
            boolean major = i % perLabel == 0;
            boolean red = !speed && i >= 60;
            paint.setStrokeWidth(major ? 3 : 1.5f);
            paint.setColor(red ? 0xffff5965 : major ? 0xffe6f4ff : 0xbaacccde);
            canvas.drawLine(-385, 0, major ? -365 : i % (perLabel / 2) == 0 ? -372 : -379, 0, paint);
            if (major) {
                canvas.save();
                canvas.translate(speed ? -338 : -346, 0);
                if (!vertical) canvas.rotate(-i * SWEEP / ticks);
                if (speed) canvas.scale(-1, 1);
                paint.setStyle(Paint.Style.FILL);
                paint.setTextSize(speed ? 21 : 25);
                paint.setColor(red ? 0xffff6972 : 0xffeff8ff);
                canvas.drawText(labels[i / perLabel], 0, 8, paint);
                paint.setStyle(Paint.Style.STROKE);
                canvas.restore();
            }
            if (vertical) canvas.translate(25f / ticks, -HEIGHT / (float) ticks);
            else canvas.rotate(SWEEP / ticks);
        }
        canvas.restore();
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(16);
        paint.setColor(0xffdae7f3);
        canvas.save();
        canvas.translate(-245, -6);
        if (speed) canvas.scale(-1, 1);
        canvas.drawText(speed ? "км/ч" : "×1000 RPM", 0, 0, paint);
        canvas.restore();
        paint.clearShadowLayer();
        if (level >= 0) {
            if (vertical) canvas.translate(-7, -level * HEIGHT);
            else canvas.rotate(level * SWEEP);
            paint.setShader(glow);
            if (vertical) {
                canvas.save();
                canvas.translate(-12.5f * (1 - level), 0);
                canvas.drawCircle(-400, 0, 36, paint);
                canvas.restore();
            } else {
                canvas.drawCircle(-400, 0, 36, paint);
            }
            paint.setShader(null);
            paint.setColor(0xffffffff);
            if (vertical) canvas.scale((47 + 25 * level) / 65, 1, -424, 0);
            if (tapered) canvas.scale((46 + 25 * level) / 65, 1, -359, 0);
            canvas.drawPath(needle, paint);
        }
        canvas.restore();
    }

    private void arc(Canvas canvas, int radius, float from, float length, int width, int color) {
        paint.setStrokeWidth(width);
        paint.setColor(color);
        canvas.drawArc(-radius, -radius, radius, radius, 180 + from * SWEEP, length * SWEEP, false, paint);
    }
}
