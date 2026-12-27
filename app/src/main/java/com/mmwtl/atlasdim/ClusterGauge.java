package com.mmwtl.atlasdim;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;

/** Зеркальные шкалы между карточками и дорогой штатной приборки Atlas 1920×532. */
final class ClusterGauge {
    static final int ARC = 0, TAPERED = 1, VERTICAL = 2;
    private static final int HEIGHT = 320;
    private static final int V_MIN = 8, V_DELTA = 52;
    private static final float SWEEP = 47.5f;
    private static final float GAP_PX = 3f;
    private static final float GAP_DEG = 0.42f;
    private static final String[] RPM = {"0", "1", "2", "3", "4", "5", "6", "7"};
    private static final String[] SPEED = {"0", "30", "60", "90", "120", "150", "180", "210", "240"};

    private final boolean speed;
    private final int segments;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface fallbackTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final SweepGradient arcBand;
    private final RadialGradient arcSheen;
    private final LinearGradient verticalBand;
    private final LinearGradient verticalSheen;
    private final RadialGradient glowCyan = new RadialGradient(0, 0, 34,
            0xb8a8f4ff, 0x00000000, Shader.TileMode.CLAMP);
    private final RadialGradient glowRed = new RadialGradient(0, 0, 34,
            0xc0ff6674, 0x00000000, Shader.TileMode.CLAMP);
    private final RadialGradient ambientCyan = new RadialGradient(0, 0, 54,
            0x4520c8ff, 0x00000000, Shader.TileMode.CLAMP);
    private final RadialGradient ambientRed = new RadialGradient(0, 0, 54,
            0x50ff3548, 0x00000000, Shader.TileMode.CLAMP);
    private final Path verticalSegments = new Path();
    private final Path verticalRail = new Path();
    private final Path straightSegments = new Path();
    private final Path straightRail = new Path();
    private final Path taperedSegments = new Path();
    private final Path taperedRail = new Path();
    private final RectF arcBounds = new RectF();
    private float shown = -1;
    private float peak = -1;
    private long peakHoldUntil;
    private long lastFrame;

    ClusterGauge(boolean speed) {
        this.speed = speed;
        this.segments = speed ? 24 : 28;
        int[] colors = speed
                ? new int[] {0xff1f6bff, 0xff16c8ff, 0xff7ef4ff}
                : new int[] {0xff1f6bff, 0xff16c8ff, 0xff7ef4ff, 0xffffa73b, 0xffff2f49};
        arcBand = new SweepGradient(0, 0, colors,
                speed ? new float[] {0.5f, 0.573f, 0.632f}
                        : new float[] {0.5f, 0.555f, 0.598f, 0.61f, 0.616f});
        arcSheen = new RadialGradient(0, 0, 434,
                new int[] {0x48ffffff, 0x20ffffff, 0x00ffffff},
                new float[] {390f / 434f, 405f / 434f, 1f}, Shader.TileMode.CLAMP);
        verticalBand = new LinearGradient(0, 0, 0, -HEIGHT, colors,
                speed ? new float[] {0f, 0.55f, 1f}
                        : new float[] {0f, 0.42f, 0.74f, 0.83f, 0.88f}, Shader.TileMode.CLAMP);
        verticalSheen = new LinearGradient(-424, 0, -424 + V_MIN + V_DELTA, 0,
                new int[] {0x00ffffff, 0x24ffffff, 0x4cffffff},
                new float[] {0f, 0.65f, 1f}, Shader.TileMode.CLAMP);

        // Вертикальные LED-сегменты: внешний край строго вертикален, расширение к центру (8…60 px).
        float stepY = HEIGHT / (float) segments;
        for (int i = 0; i < segments; i++) {
            float yBottom = -i * stepY;
            float yTop = -(i + 1) * stepY + GAP_PX;
            float rightBottom = -424 + V_MIN + V_DELTA * (-yBottom / HEIGHT);
            float rightTop = -424 + V_MIN + V_DELTA * (-yTop / HEIGHT);
            verticalSegments.moveTo(-424, yBottom);
            verticalSegments.lineTo(-424, yTop);
            verticalSegments.lineTo(rightTop, yTop);
            verticalSegments.lineTo(rightBottom, yBottom);
            verticalSegments.close();
        }
        verticalRail.addRoundRect(-431, -HEIGHT, -428, 0, 1.5f, 1.5f, Path.Direction.CW);

        // Дуги (равномерная и расширяющаяся 8…40 px): дискретные LED-сегменты с прозрачными зазорами.
        float stepDeg = SWEEP / segments;
        for (int i = 0; i < segments; i++) {
            float a0 = i * stepDeg;
            float a1 = (i + 1) * stepDeg - GAP_DEG;
            addArcSector(straightSegments, 389.5f, 410.5f, 410.5f, a0, a1);
            addArcSector(taperedSegments, 390f, taperedOuter(a0 / SWEEP), taperedOuter(a1 / SWEEP), a0, a1);
        }
        addArcSector(straightRail, 414.5f, 417.5f, 417.5f, 0, SWEEP);
        Path railCenter = new Path();
        for (int i = 0; i <= 120; i++) {
            float t = i / 120f;
            double rad = Math.toRadians(SWEEP * t);
            float r = taperedOuter(t) + 5.5f;
            float x = -(float) Math.cos(rad) * r;
            float y = -(float) Math.sin(rad) * r;
            if (i == 0) railCenter.moveTo(x, y);
            else railCenter.lineTo(x, y);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.getFillPath(railCenter, taperedRail);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    private static float taperedOuter(float t) {
        return 398f + 32f * t;
    }

    private void addArcSector(Path path, float rIn, float rOut0, float rOut1, float a0, float a1) {
        double rad0 = Math.toRadians(a0);
        double rad1 = Math.toRadians(a1);
        path.moveTo(-(float) Math.cos(rad0) * rIn, -(float) Math.sin(rad0) * rIn);
        path.lineTo(-(float) Math.cos(rad0) * rOut0, -(float) Math.sin(rad0) * rOut0);
        if (Math.abs(rOut0 - rOut1) < 0.01f) {
            arcBounds.set(-rOut0, -rOut0, rOut0, rOut0);
            path.arcTo(arcBounds, 180f + a0, a1 - a0, false);
        } else {
            int sub = 4;
            for (int k = 1; k <= sub; k++) {
                float f = k / (float) sub;
                double rad = Math.toRadians(a0 + (a1 - a0) * f);
                float r = rOut0 + (rOut1 - rOut0) * f;
                path.lineTo(-(float) Math.cos(rad) * r, -(float) Math.sin(rad) * r);
            }
        }
        path.lineTo(-(float) Math.cos(rad1) * rIn, -(float) Math.sin(rad1) * rIn);
        arcBounds.set(-rIn, -rIn, rIn, rIn);
        path.arcTo(arcBounds, 180f + a1, a0 - a1, false);
        path.close();
    }

    float advance(float value, long now) {
        long dt = now - lastFrame;
        lastFrame = now;
        if (value < 0 || shown < 0 || dt > 350) {
            shown = value;
            peak = value;
        } else {
            shown += (value - shown) * (float) -Math.expm1(-dt / 52.0);
            if (Math.abs(shown - value) < (speed ? 0.02f : 1)) shown = value;
            if (!speed) {
                if (shown >= peak) {
                    peak = shown;
                    peakHoldUntil = now + 480;
                } else if (now > peakHoldUntil) {
                    peak = Math.max(shown, peak - dt * 2.8f);
                }
            }
        }
        return shown;
    }

    boolean animating() {
        return !speed && peak > shown + 1;
    }

    void draw(Canvas canvas, float value, int style) {
        boolean vertical = style == VERTICAL;
        boolean tapered = style == TAPERED;
        float max = speed ? 240f : 7000f;
        float level = value < 0 ? -1f : Math.min(1f, value / max);
        float peakLevel = (!speed && level >= 0 && peak > value + 150) ? Math.min(1f, peak / max) : -1f;
        boolean inRed = !speed && level >= 6f / 7f;
        int accentColor = inRed ? 0xffff4558 : 0xff4ce4ff;
        Typeface digits = ClusterFont.typeface(ClusterFont.MEDIUM, Vehicle.G636);
        if (digits == null) digits = fallbackTypeface;

        canvas.save();
        canvas.translate(960 + (speed ? -1 : 1) * (vertical ? 56 : 40), 400);
        if (speed) canvas.scale(-1, 1);

        // 1. Мягкая подсветка за активной кромкой шкалы.
        if (level > 0.02f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(inRed ? ambientRed : ambientCyan);
            canvas.save();
            if (vertical) {
                float cx = -424 + (V_MIN + V_DELTA * level) * 0.55f;
                canvas.translate(cx, -HEIGHT * level);
            } else {
                canvas.rotate(level * SWEEP);
                float r = tapered ? (390f + taperedOuter(level)) * 0.5f : 400f;
                canvas.translate(-r, 0);
            }
            canvas.drawCircle(0, 0, 54, paint);
            canvas.restore();
            paint.setShader(null);
        }

        // 2. Внешняя тонкая направляющая + LED-сегменты (стекло, заливка, блик, удержание пика).
        if (vertical) {
            drawVerticalTrack(canvas, level, peakLevel);
        } else {
            drawArcTrack(canvas, tapered, level, peakLevel);
        }

        // 3. Чистые риски (основные + половинные) и реактивная подсветка цифр.
        String[] labels = speed ? SPEED : RPM;
        int steps = (labels.length - 1) * 2;
        paint.setTypeface(digits);
        for (int i = 0; i <= steps; i++) {
            float frac = i / (float) steps;
            boolean major = (i % 2) == 0;
            boolean red = !speed && frac >= 6f / 7f - 0.001f;
            float proximity = level < 0 ? 0f : Math.max(0f, 1f - Math.abs(frac - level) * 6.5f);
            boolean passed = level >= 0 && frac <= level + 0.01f;

            canvas.save();
            float innerEdge;
            if (vertical) {
                innerEdge = -424 + V_MIN + V_DELTA * frac;
                canvas.translate(0, -HEIGHT * frac);
            } else {
                innerEdge = -390f;
                canvas.rotate(frac * SWEEP);
            }

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(major ? 2.6f : 1.4f);
            paint.setShadowLayer(4, 0, 1, 0xd0000916);
            int tickColor;
            if (red) tickColor = passed ? 0xffff6672 : 0xb8ff4d5c;
            else if (proximity > 0.35f) tickColor = 0xffffffff;
            else tickColor = passed ? 0xdce6f5ff : (major ? 0x8cb8d4ea : 0x589cb8cf);
            paint.setColor(tickColor);
            float tickStart = innerEdge + 6f;
            canvas.drawLine(tickStart, 0, tickStart + (major ? 14f : 7f), 0, paint);

            if (major) {
                canvas.save();
                canvas.translate(innerEdge + (speed ? 42f : 34f), 0);
                if (!vertical) canvas.rotate(-frac * SWEEP);
                if (speed) canvas.scale(-1, 1);
                paint.setStyle(Paint.Style.FILL);
                paint.setTextSize((speed ? 20f : 24f) + proximity * 2.5f);
                if (proximity > 0.2f) {
                    paint.setShadowLayer(8 * proximity + 2, 0, 0, red ? 0xffff384c : 0xff38d8ff);
                    paint.setColor(red ? 0xffff7a84 : 0xffffffff);
                } else {
                    paint.setShadowLayer(4, 0, 1, 0xd0000916);
                    if (red) paint.setColor(passed ? 0xffff6874 : 0xb8ff5463);
                    else paint.setColor(passed ? 0xe0ebf6ff : 0x84c4dcf0);
                }
                canvas.drawText(labels[i / 2], 0, 7.5f, paint);
                canvas.restore();
            }
            canvas.restore();
        }
        paint.setStrokeCap(Paint.Cap.BUTT);

        // 4. Компактная подпись единиц аккуратно под нулём.
        paint.setTypeface(fallbackTypeface);
        paint.setStyle(Paint.Style.FILL);
        paint.setShadowLayer(3, 0, 1, 0xd0000916);
        paint.setTextSize(13f);
        paint.setColor(0x9ac8ddf0);
        paint.setLetterSpacing(0.08f);
        canvas.save();
        canvas.translate(vertical ? -424 + V_MIN + 26 : -368, 22);
        if (speed) canvas.scale(-1, 1);
        canvas.drawText(speed ? "KM/H" : "×1000 RPM", 0, 0, paint);
        canvas.restore();
        paint.setLetterSpacing(0f);
        paint.clearShadowLayer();

        // 5. Лазерная кромка и вытянутый световой ореол на текущем уровне.
        if (level >= 0) {
            canvas.save();
            float barLeft;
            float barRight;
            if (vertical) {
                canvas.translate(0, -HEIGHT * level);
                barLeft = -431f;
                barRight = -424f + V_MIN + V_DELTA * level;
            } else {
                canvas.rotate(level * SWEEP);
                barLeft = tapered ? -(taperedOuter(level) + 7f) : -417.5f;
                barRight = -390f;
            }
            canvas.save();
            canvas.translate((barLeft + barRight) * 0.5f, 0);
            canvas.scale(1.6f, 0.55f);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(inRed ? glowRed : glowCyan);
            canvas.drawCircle(0, 0, 34, paint);
            paint.setShader(null);
            canvas.restore();

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(accentColor);
            canvas.drawRoundRect(barLeft, -2.6f, barRight + 10f, 2.6f, 2.6f, 2.6f, paint);
            paint.setColor(0xffffffff);
            canvas.drawRoundRect(barLeft, -1.4f, barRight + 13f, 1.4f, 1.4f, 1.4f, paint);
            canvas.restore();
        }
        canvas.restore();
    }

    private void drawVerticalTrack(Canvas canvas, float level, float peakLevel) {
        int right = -424 + V_MIN + V_DELTA;
        paint.setStyle(Paint.Style.FILL);
        canvas.save();
        canvas.clipPath(verticalRail);
        paint.setColor(0x6640607a);
        canvas.drawRect(-432, -HEIGHT, -427, 0, paint);
        if (!speed) {
            paint.setColor(0xd8ff3b4d);
            canvas.drawRect(-432, -HEIGHT, -427, -HEIGHT * 6f / 7f, paint);
        }
        if (level > 0) {
            paint.setShader(verticalBand);
            canvas.drawRect(-432, -HEIGHT * level, -427, 0, paint);
            paint.setShader(null);
        }
        canvas.restore();

        canvas.save();
        canvas.clipPath(verticalSegments);
        paint.setColor(0x661d3247);
        canvas.drawRect(-424, -HEIGHT, right, 0, paint);
        if (!speed) {
            paint.setColor(0x88611c2b);
            canvas.drawRect(-424, -HEIGHT, right, -HEIGHT * 6f / 7f, paint);
        }
        if (level > 0) {
            paint.setShader(verticalBand);
            canvas.drawRect(-424, -HEIGHT * level, right, 0, paint);
            paint.setShader(verticalSheen);
            canvas.drawRect(-424, -HEIGHT * level, right, 0, paint);
            paint.setShader(null);
        }
        if (peakLevel > 0) {
            float step = HEIGHT / (float) segments;
            int seg = Math.min(segments - 1, (int) (peakLevel * segments));
            float fade = Math.min(1f, (peakLevel - level) * 8f);
            int alpha = Math.round(230 * fade);
            paint.setColor((alpha << 24) | (peakLevel >= 6f / 7f ? 0xff4d5c : 0xaef6ff));
            canvas.drawRect(-424, -(seg + 1) * step + GAP_PX, right, -seg * step, paint);
        }
        canvas.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(0x28a8d8ff);
        canvas.drawLine(-424 + V_MIN, 0, right, -HEIGHT, paint);
    }

    private void drawArcTrack(Canvas canvas, boolean tapered, float level, float peakLevel) {
        paint.setStyle(Paint.Style.STROKE);
        canvas.save();
        canvas.clipPath(tapered ? taperedRail : straightRail);
        arc(canvas, 420, 0, 1, 44, 0x6640607a);
        if (!speed) arc(canvas, 420, 6f / 7f, 1f / 7f, 44, 0xd8ff3b4d);
        if (level > 0) {
            paint.setShader(arcBand);
            arc(canvas, 420, 0, level, 44, 0xffffffff);
            paint.setShader(null);
        }
        canvas.restore();

        canvas.save();
        canvas.clipPath(tapered ? taperedSegments : straightSegments);
        arc(canvas, 410, 0, 1, 68, 0x661d3247);
        if (!speed) arc(canvas, 410, 6f / 7f, 1f / 7f, 68, 0x88611c2b);
        if (level > 0) {
            paint.setShader(arcBand);
            arc(canvas, 410, 0, level, 68, 0xffffffff);
            paint.setShader(arcSheen);
            arc(canvas, 410, 0, level, 68, 0xffffffff);
            paint.setShader(null);
        }
        if (peakLevel > 0) {
            int seg = Math.min(segments - 1, (int) (peakLevel * segments));
            float fade = Math.min(1f, (peakLevel - level) * 8f);
            int alpha = Math.round(230 * fade);
            arc(canvas, 410, seg / (float) segments, 1f / segments, 68,
                    (alpha << 24) | (peakLevel >= 6f / 7f ? 0xff4d5c : 0xaef6ff));
        }
        canvas.restore();

        paint.setStrokeWidth(1f);
        paint.setColor(0x28a8d8ff);
        arcBounds.set(-390, -390, 390, 390);
        canvas.drawArc(arcBounds, 180f, SWEEP, false, paint);
    }

    private void arc(Canvas canvas, int radius, float from, float length, int width, int color) {
        paint.setStrokeWidth(width);
        paint.setColor(color);
        arcBounds.set(-radius, -radius, radius, radius);
        canvas.drawArc(arcBounds, 180f + from * SWEEP, length * SWEEP, false, paint);
    }
}
