package com.mmwtl.atlasdim;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;

import java.nio.ByteBuffer;

/** Зеркальные шкалы между карточками и дорогой приборок Atlas и Cityray 1920×532. */
final class ClusterGauge {
    static final int ARC = 0, TAPERED = 1, VERTICAL = 2, CHRONO = 3, CHEVRON = 4, MATRIX = 5;
    static final int THEME_BLUE = 0, THEME_SPORT = 1, THEME_ECO = 2, THEME_TITANIUM = 3, THEME_NEON = 4;
    static final int THEME_COBALT = 5, THEME_CARMINE = 6, THEME_GRAPHITE = 7;
    static final int[] SWATCHES = {0xff4ce4ff, 0xffff8e3c, 0xff34f2a6, 0xffd4e8ff, 0xffe068ff,
            0xff124fc8, 0xffa01463, 0xff38414d, 0xff00755b, 0xffa45300};
    static final int THEME_COUNT = SWATCHES.length;
    private static final int HEIGHT = 320;
    private static final int V_MIN = 8, V_DELTA = 52;
    private static final float SWEEP = 47.5f;
    private static final float GAP_PX = 3f;
    private static final float GAP_DEG = 0.42f;
    private static final String[] RPM = {"0", "1", "2", "3", "4", "5", "6", "7"};
    private static final String[] URBAN_SPEED = {"0", "20", "40", "60", "80", "120", "160", "200", "240"};
    private static final String[] SPEED = {"0", "30", "60", "90", "120", "150", "180", "210", "240"};

    private static final class Palette {
        private final int[] colors;
        private final boolean speed;
        private boolean urban;
        SweepGradient arcBand;
        LinearGradient verticalBand;
        final LinearGradient trail, welcome;
        final RadialGradient glow;
        final RadialGradient ambient;
        final int trackGlass;
        final int railGlass;
        final int rim;
        final int accent;
        final int peakRgb;
        final int digitGlow;
        final int tickPassed;
        final int tickIdle;
        final int tickMidIdle;
        final int digitPassed;
        final int digitIdle;
        final int unit;

        Palette(boolean speed, int[] colors, int trackGlass, int railGlass, int rim, int accent,
                int peakRgb, int digitGlow, int glowCenter, int ambientCenter,
                int tickPassed, int tickIdle, int tickMidIdle, int digitPassed, int digitIdle, int unit) {
            this.colors = colors;
            this.speed = speed;
            setScale(false);
            int clear = accent & 0xffffff;
            trail = new LinearGradient(0, 0, 0, -1, 0xba000000 | clear, clear, Shader.TileMode.CLAMP);
            welcome = new LinearGradient(0, 0, 0, -1,
                    new int[] {clear, accent, 0xfff0ffff, accent, clear},
                    new float[] {0, .38f, .5f, .62f, 1}, Shader.TileMode.CLAMP);
            this.glow = new RadialGradient(0, 0, 34, glowCenter, 0x00000000, Shader.TileMode.CLAMP);
            this.ambient = new RadialGradient(0, 0, 54, ambientCenter, 0x00000000, Shader.TileMode.CLAMP);
            this.trackGlass = trackGlass;
            this.railGlass = railGlass;
            this.rim = rim;
            this.accent = accent;
            this.peakRgb = peakRgb;
            this.digitGlow = digitGlow;
            this.tickPassed = tickPassed;
            this.tickIdle = tickIdle;
            this.tickMidIdle = tickMidIdle;
            this.digitPassed = digitPassed;
            this.digitIdle = digitIdle;
            this.unit = unit;
        }

        void setScale(boolean urban) {
            if (arcBand != null && this.urban == urban) return;
            this.urban = urban;
            arcBand = new SweepGradient(0, 0, colors,
                    speed ? new float[] {0.5f, urban ? .582f : .573f, 0.632f}
                            : urban ? new float[] {.5f, .573f, .606f, .615f, .620f}
                            : new float[] {0.5f, 0.555f, 0.598f, 0.61f, 0.616f});
            verticalBand = new LinearGradient(0, 0, 0, -HEIGHT, colors,
                    speed ? new float[] {0f, urban ? .62f : .55f, 1f}
                            : urban ? new float[] {0f, .55f, .80f, .87f, .91f}
                            : new float[] {0f, 0.42f, 0.74f, 0.83f, 0.88f}, Shader.TileMode.CLAMP);
        }
    }

    private final boolean speed;
    private final int segments;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface fallbackTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Palette[] palettes;
    private final RadialGradient arcSheen = new RadialGradient(0, 0, 434,
            new int[] {0x48ffffff, 0x20ffffff, 0x00ffffff},
            new float[] {390f / 434f, 405f / 434f, 1f}, Shader.TileMode.CLAMP);
    private final LinearGradient verticalSheen = new LinearGradient(-424, 0, -424 + V_MIN + V_DELTA, 0,
            new int[] {0x00ffffff, 0x24ffffff, 0x4cffffff},
            new float[] {0f, 0.65f, 1f}, Shader.TileMode.CLAMP);
    private final RadialGradient glowRed = new RadialGradient(0, 0, 34,
            0xc0ff6674, 0x00000000, Shader.TileMode.CLAMP);
    private final RadialGradient ambientRed = new RadialGradient(0, 0, 54,
            0x50ff3548, 0x00000000, Shader.TileMode.CLAMP);
    private final Path chevrons = new Path();
    private final Path matrix = new Path();
    private final Path needle = new Path();
    private final Path dayMarker = new Path();
    private final Path verticalSegments = new Path();
    private final Path verticalRail = new Path();
    private final Path straightSegments = new Path();
    private final Path straightRail = new Path();
    private final Path taperedSegments = new Path();
    private final Path taperedRail = new Path();
    private final RectF arcBounds = new RectF();
    private float redStart;
    private final Matrix bandMatrix = new Matrix();
    private float trail = -1;
    private float filtered = -1;
    private float shown = -1;
    private long riseStart = -1;
    private float peak = -1;
    private long peakHoldUntil;
    private long lastFrame;

    ClusterGauge(boolean speed) {
        this.speed = speed;
        this.segments = speed ? 24 : 28;
        palettes = new Palette[] {
                new Palette(speed,
                        speed ? new int[] {0xff1f6bff, 0xff16c8ff, 0xff7ef4ff}
                                : new int[] {0xff1f6bff, 0xff16c8ff, 0xff7ef4ff, 0xffffa73b, 0xffff2f49},
                        0x661d3247, 0x6640607a, 0x28a8d8ff, 0xff4ce4ff, 0xaef6ff, 0xff38d8ff,
                        0xb8a8f4ff, 0x4520c8ff,
                        0xdce6f5ff, 0x8cb8d4ea, 0x589cb8cf, 0xe0ebf6ff, 0x84c4dcf0, 0x9ac8ddf0),
                new Palette(speed,
                        speed ? new int[] {0xffb8320c, 0xffff661a, 0xffffc03d}
                                : new int[] {0xffb8320c, 0xffff661a, 0xffffbe3b, 0xffff3042, 0xffff0a32},
                        0x663e2116, 0x66784434, 0x28ffb482, 0xffff8e3c, 0xffd28a, 0xffff6c2e,
                        0xb8ffc08a, 0x48ff5a1c,
                        0xdcfff0e2, 0x8cdab69e, 0x58b89480, 0xe0fff3e8, 0x88e0bca4, 0x9adcbca6),
                new Palette(speed,
                        speed ? new int[] {0xff0e9468, 0xff18dc92, 0xff94ffd0}
                                : new int[] {0xff0e9468, 0xff18dc92, 0xff94ffd0, 0xffffa73b, 0xffff2f49},
                        0x66163a2e, 0x6636705d, 0x2898ffd4, 0xff34f2a6, 0xa6ffdb, 0xff28e89a,
                        0xb89effda, 0x4518d888,
                        0xdce4fff4, 0x8cb0dccb, 0x588ebaa8, 0xe0eafff6, 0x88b8e2d2, 0x9ab8e0d0),
                new Palette(speed,
                        speed ? new int[] {0xff687c92, 0xffc6d6e6, 0xffffffff}
                                : new int[] {0xff687c92, 0xffc6d6e6, 0xffffffff, 0xffff9e3b, 0xffff2f49},
                        0x60262e38, 0x66687686, 0x30dce8f4, 0xffd4e8ff, 0xffffff, 0xffcce4ff,
                        0xb0e6f2ff, 0x38a4c0dc,
                        0xe0f4f8fc, 0x8cc2ceda, 0x589aa8b8, 0xe8f6fbff, 0x8ac8d4e0, 0x9ac6d4e2),
                new Palette(speed,
                        speed ? new int[] {0xff5e2cff, 0xffb83aff, 0xffff6cd0}
                                : new int[] {0xff5e2cff, 0xffb83aff, 0xffff6cd0, 0xffff4a78, 0xffff1c46},
                        0x662d1c47, 0x66604282, 0x28e2a8ff, 0xffe068ff, 0xf6b8ff, 0xffd858ff,
                        0xb8f4b2ff, 0x48b638ff,
                        0xdcf8eaff, 0x8cd2b6e6, 0x58b094c8, 0xe0faeeff, 0x8ad8bce8, 0x9ad6bce6),
                daylight(speed, 0xff102f86, 0xff124fc8, 0xff0078d2),
                daylight(speed, 0xff591446, 0xffa01463, 0xffc32671),
                daylight(speed, 0xff11151b, 0xff38414d, 0xff596675),
                daylight(speed, 0xff003e35, 0xff00755b, 0xff009b85),
                daylight(speed, 0xff653100, 0xffa45300, 0xffdf8b00)
        };

        needle.moveTo(-428, -5);
        needle.lineTo(-381, 0);
        needle.lineTo(-428, 5);
        needle.close();
        // Три шеврона или пять рядов светодиодов на одно подписанное деление.
        int intervals = (speed ? SPEED : RPM).length - 1;
        float pitch = HEIGHT / (intervals * 3f);
        for (int i = 0; i < intervals * 3; i++) {
            float y = -i * pitch;
            float x = columnLeft(CHEVRON, -y / HEIGHT);
            float h = pitch - 5;
            chevrons.moveTo(x, y);
            chevrons.lineTo(x + 21, y - 7);
            chevrons.lineTo(x + 42, y);
            chevrons.lineTo(x + 44, y - h);
            chevrons.lineTo(x + 23, y - h - 7);
            chevrons.lineTo(x + 2, y - h);
            chevrons.close();
        }
        pitch = HEIGHT / (intervals * 5f);
        for (int i = 0; i < intervals * 5; i++) {
            for (int col = 0; col < 5; col++) {
                matrix.addCircle(-420 + col * 8, -(i + 0.5f) * pitch, 3.1f, Path.Direction.CW);
            }
        }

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

    private static boolean isDay(int theme) {
        return theme >= THEME_COBALT && theme < THEME_COUNT;
    }

    private static Palette daylight(boolean speed, int dark, int accent, int bright) {
        return new Palette(speed, speed ? new int[] {dark, accent, bright}
                        : new int[] {dark, accent, bright, 0xffef4125, 0xffcc141b},
                0xed98a8bb, 0xf075869c, 0x402c3f56, accent, accent & 0xffffff, dark,
                0, 0,
                dark, 0xff253347, 0xff485970, 0xff101c2c, 0xff1a2739, 0xff28384c);
    }

    private static float columnLeft(int style, float t) {
        return style == CHEVRON ? -424 + 44 * t : -424;
    }

    private static float columnRight(int style, float t) {
        if (style == VERTICAL) return -424 + V_MIN + V_DELTA * t;
        return columnLeft(style, t) + (style == MATRIX ? 40 : 42);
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
        if (!speed && filtered < 0 && value > 0) {
            riseStart = now;
            filtered = value;
            shown = trail = peak = 0;
        } else if (value < 0 || filtered < 0 || dt > 350) {
            riseStart = -1;
            filtered = shown = trail = peak = value;
        } else {
            filtered += (value - filtered) * (float) -Math.expm1(-dt / 52.0);
            if (Math.abs(filtered - value) < (speed ? 0.02f : 1)) filtered = value;
            shown = filtered;
            if (riseStart >= 0) {
                float t = (now - riseStart) / (float) TRANSITION_MS;
                if (t >= 1) riseStart = -1;
                else shown *= (float) (.5 - .5 * Math.cos(Math.PI * t));
            }
            trail = shown + Math.max(0, trail - shown) * (float) Math.exp(-dt / 260.0);
            if (!trailing()) trail = shown;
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

    boolean trailing() {
        return shown >= 0 && trail - shown > (speed ? .4f : 12f);
    }

    boolean animating() {
        return riseStart >= 0 || !speed && peak > shown + 1;
    }

    void draw(Canvas canvas, float value, int style) {
        draw(canvas, value, style, THEME_BLUE);
    }

    void draw(Canvas canvas, float value, SceneConfig config) {
        draw(canvas, value, config, -1);
    }

    static final int TRANSITION_MS = 350;

    static int blend(long elapsed) {
        float t = Math.max(0, Math.min(1, elapsed / (float) TRANSITION_MS));
        return Math.round(255 * t * t * (3 - 2 * t));
    }

    void transition(Canvas canvas, float value, SceneConfig config, float sweep, SceneConfig previous, int alpha) {
        if (previous != null && previous.rpmGauge && alpha < 255) {
            faded(canvas, value, previous, -1, 255 - alpha);
        }
        if (config.rpmGauge) faded(canvas, value, config, sweep, alpha);
    }

    private void faded(Canvas canvas, float value, SceneConfig config, float sweep, int alpha) {
        if (alpha <= 0) return;
        if (alpha < 255) {
            GaugeLayout layout = speed ? config.speedLayout : config.rpmLayout;
            int x = layout.center(speed), w = layout.halfWidth() + 24, h = layout.halfHeight() + 24;
            canvas.saveLayerAlpha(x - w, layout.y - h, x + w, layout.y + h, alpha);
        }
        draw(canvas, value, config, sweep);
        if (alpha < 255) canvas.restore();
    }

    /** Один бит на пиксель при открытии DIRECT. Без маркера, теней и анимации. */
    static void writeContour(SceneConfig config, ByteBuffer out) {
        int w = SceneConfig.WIDTH, h = SceneConfig.HEIGHT;
        Bitmap image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(image);
            if (Vehicle.cityray(config.vehicle)) canvas.clipOutRect(1815, 440, 1890, 532);
            for (int i = 0; i < 2; i++) {
                new ClusterGauge(i == 1).drawContour(canvas, config);
            }
            int[] row = new int[w];
            for (int y = 0; y < h; y++) {
                image.getPixels(row, 0, w, 0, y, w, 1);
                for (int x = 0; x < w; x += 8) {
                    int bits = 0;
                    for (int bit = 0; bit < 8; bit++) {
                        if ((row[x + bit] >>> 24) >= 12) bits |= 1 << bit;
                    }
                    out.put((byte) bits);
                }
            }
        } finally {
            image.recycle();
        }
    }

    private boolean contour, compact, slim, wide;

    private void drawContour(Canvas canvas, SceneConfig config) {
        contour = true;
        wide = config.maskShape == SceneConfig.MASK_WIDE;
        slim = config.maskShape == SceneConfig.MASK_SLIM;
        compact = slim || config.maskShape == SceneConfig.MASK_COMPACT;
        draw(canvas, -1, config);
    }

    // В общей композиции подложка статична. Храним только альфу в границах одной шкалы.
    private Bitmap backing;
    private final Paint tint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private int backingStyle, backingShape, backingTheme;
    private boolean backingUrban;
    private final GaugeLayout backingLayout = new GaugeLayout(false);

    private void drawBacking(Canvas canvas, SceneConfig config, GaugeLayout layout) {
        int w = layout.halfWidth() + 48, h = layout.halfHeight() + 48;
        int left = layout.center(speed) - w, top = layout.y - h;
        if (backing == null || backingStyle != config.gaugeStyle || backingShape != config.maskShape
                || backingTheme != config.gaugeTheme || backingUrban != config.urbanScale
                || backingLayout.percent != layout.percent || backingLayout.horizontal != layout.horizontal
                || backingLayout.flipped != layout.flipped || backingLayout.hideMarks != layout.hideMarks) {
            backingStyle = config.gaugeStyle;
            backingShape = config.maskShape;
            backingTheme = config.gaugeTheme;
            backingUrban = config.urbanScale;
            backingLayout.copyFrom(layout);
            backing = Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ALPHA_8);
            Canvas mask = new Canvas(backing);
            mask.translate(-left, -top);
            new ClusterGauge(speed).drawContour(mask, config);
            tint.setColor(isDay(backingTheme) ? 0x99f4f8ff : 0x99030b18);
        }
        canvas.drawBitmap(backing, left, top, tint);
    }

    void draw(Canvas canvas, float value, SceneConfig config, float sweep) {
        canvas.save();
        GaugeLayout layout = speed ? config.speedLayout : config.rpmLayout;
        if (!contour && config.androidMask == SceneConfig.ANDROID_BACKGROUND
                && config.maskShape != SceneConfig.MASK_EXACT) {
            drawBacking(canvas, config, layout);
        }
        layout.transform(canvas, speed);
        draw(canvas, value, config.gaugeStyle, config.gaugeTheme, Vehicle.cityray(config.vehicle),
                config.urbanScale, sweep, layout,
                config.maskShape == SceneConfig.MASK_EXACT && config.androidMask >= SceneConfig.LOCAL_GAUGES);
        canvas.restore();
    }

    void draw(Canvas canvas, float value, int style, int theme) {
        draw(canvas, value, style, theme, false, false, -1, null, false);
    }

    // Одинаковое преобразование для показания, удержанного пика и всех рисок.
    float position(float value, boolean urban) {
        if (value < 0) return -1;
        float max = speed ? 240f : 7000f;
        if (value >= max) return 1;
        if (!urban) return value / max;
        float split = speed ? 80f : 2000f;
        float lower = speed ? .52f : .45f;
        return value <= split ? lower * value / split
                : lower + (1 - lower) * (value - split) / (max - split);
    }

    private void draw(Canvas canvas, float value, int style, int theme, boolean city, boolean urban,
            float sweep, GaugeLayout layout, boolean fixedDigits) {
        boolean horizontal = layout != null && layout.horizontal;
        boolean flipped = layout != null && layout.flipped;
        Palette pal = palettes[theme >= 0 && theme < palettes.length ? theme : THEME_BLUE];
        boolean day = isDay(theme);
        boolean chrono = style == CHRONO;
        boolean vertical = style == VERTICAL || style == MATRIX || style == CHEVRON;
        boolean tapered = style == TAPERED;
        pal.setScale(urban);
        float level = position(value, urban);
        float peakLevel = !speed && level >= 0 && peak > value + 150 ? position(peak, urban) : -1f;
        redStart = speed ? Float.POSITIVE_INFINITY : position(6000, urban);
        boolean inRed = !speed && value >= 6000;
        int accentColor = inRed ? 0xffff4558 : pal.accent;
        Typeface digits = city ? ClusterFont.typeface(ClusterFont.REGULAR, Vehicle.CITYRAY)
                : ClusterFont.typeface(ClusterFont.MEDIUM, Vehicle.G636);
        if (digits == null) digits = fallbackTypeface;

        canvas.save();
        if (horizontal) {
            // Центрируем хорду дуги или прямую колонку. Обе шкалы растут вправо.
            // У шевронов дальний край смещён на 44 px. Оставляем место для последней цифры.
            canvas.translate(style == CHEVRON ? 360 : 371, vertical ? HEIGHT / 2f : 0);
            if (!vertical) canvas.rotate(-SWEEP / 2);
        } else {
            if (city) {
                // Отступ от верхних индикаторов, штатных полос и значка дистанции слева.
                canvas.translate(speed ? 1382 : 538, 416);
                canvas.scale(0.9f, 0.9f);
                canvas.translate(speed ? -1320 : -600, -400);
            }
            canvas.translate(960 + (speed ? -1 : 1) * (vertical ? 56 : 40), 400);
            if (speed) canvas.scale(-1, 1);
        }

        // Широкую маску без обоев строит QNX. Здесь она нужна только поверх обоев Android.
        if (wide) {
            paint.setColor(0xffffffff);
            paint.setMaskFilter(new BlurMaskFilter(7, BlurMaskFilter.Blur.NORMAL));
            if (vertical) {
                if (style == CHEVRON) canvas.skew(-44f / HEIGHT, 0);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawRoundRect(-446, -HEIGHT - 28, -304, 38, 22, 22, paint);
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(134);
                canvas.drawArc(-380, -380, 380, 380, 175, SWEEP + 10, false, paint);
            }
            canvas.restore();
            return;
        }

        // Только при создании маски. Соседние штрихи перекрываются по всей траектории маркера.
        if (compact) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(slim ? 7 : 18);
            paint.setColor(0xffffffff);
            for (int i = 0; i <= 80; i++) {
                float t = i / 80f;
                if (vertical) {
                    canvas.drawLine(columnLeft(style, t) - 7, -HEIGHT * t,
                            columnRight(style, t) + 13, -HEIGHT * t, paint);
                } else {
                    canvas.save();
                    canvas.rotate(t * SWEEP);
                    float left = chrono ? -430 : tapered ? -taperedOuter(t) - 7 : -418;
                    canvas.drawLine(left, 0, -377, 0, paint);
                    canvas.restore();
                }
            }
            paint.setStrokeCap(Paint.Cap.BUTT);
        }

        // 1. Мягкая подсветка за активной кромкой шкалы.
        if (!day && level > 0.02f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(inRed ? ambientRed : pal.ambient);
            canvas.save();
            if (vertical) {
                float cx = (columnLeft(style, level) + columnRight(style, level)) * 0.5f;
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
        if (chrono) {
            drawChrono(canvas, pal, level, peakLevel, day);
        } else if (style == CHEVRON || style == MATRIX) {
            drawColumn(canvas, pal, style, level, peakLevel, day);
        } else if (vertical) {
            drawVerticalTrack(canvas, pal, level, peakLevel, day);
        } else {
            drawArcTrack(canvas, pal, tapered, level, peakLevel, day);
        }

        if (level >= 0 && trailing()) {
            float end = position(trail, urban);
            if (end > level) drawBand(canvas, pal.trail, style, vertical, level, end);
        }
        if (sweep >= 0) {
            float center = sweep * 1.28f - .14f;
            drawBand(canvas, pal.welcome, style, vertical, center - .14f, center + .14f);
        }

        // 3. Чистые риски (основные + половинные) и реактивная подсветка цифр.
        String[] labels = speed ? (urban ? URBAN_SPEED : SPEED) : RPM;
        int divisions = chrono ? 5 : 2;
        boolean marks = layout == null || !layout.hideMarks;
        int steps = (labels.length - 1) * divisions;
        paint.setTypeface(digits);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (day && !contour) paint.setShadowLayer(2.5f, 0, 0, 0xffffffff);
        boolean tickShadow = false;
        for (int i = 0; marks && i <= steps; i++) {
            float tick = i / (float) divisions;
            float reading = !speed ? tick * 1000 : !urban ? tick * 30
                    : tick <= 4 ? tick * 20 : 80 + (tick - 4) * 40;
            float frac = position(reading, urban);
            boolean major = i % divisions == 0;
            boolean red = !speed && reading >= 6000;
            float proximity = level < 0 ? 0f : Math.max(0f, 1f - Math.abs(frac - level) * 6.5f);
            boolean passed = level >= 0 && frac <= level + 0.01f;

            canvas.save();
            float innerEdge;
            if (vertical) {
                innerEdge = columnRight(style, frac);
                canvas.translate(0, -HEIGHT * frac);
            } else {
                innerEdge = chrono ? -402f : -390f;
                canvas.rotate(frac * SWEEP);
            }

            paint.setStyle(Paint.Style.STROKE);
            float width = major ? (chrono ? 3.5f : 2.6f) : 1.4f;
            float tickStart = innerEdge + (chrono ? -5 : 6);
            float tickEnd = tickStart + (major ? (chrono ? 24 : 14) : 7);
            if (day && contour) {
                paint.setStrokeWidth(width + 2.5f);
                paint.setColor(0xddffffff);
                canvas.drawLine(tickStart, 0, tickEnd, 0, paint);
            } else if (!day && !contour && !tickShadow) {
                paint.setShadowLayer(4, 0, 1, 0xd0000916);
                tickShadow = true;
            }
            paint.setStrokeWidth(compact ? width + (slim ? 5 : 10) : width);
            int tickColor;
            if (red) tickColor = day ? 0xffbf2116 : passed ? 0xffff6672 : 0xb8ff4d5c;
            else if (proximity > 0.35f) tickColor = day ? pal.accent : 0xffffffff;
            else tickColor = passed ? pal.tickPassed : (major ? pal.tickIdle : pal.tickMidIdle);
            paint.setColor(tickColor);
            canvas.drawLine(tickStart, 0, tickEnd, 0, paint);

            if (major) {
                float labelOffset = speed ? 42f : 34f;
                if (horizontal && style == CHEVRON) labelOffset = 36f;
                canvas.translate(innerEdge + labelOffset, 0);
                if (!vertical) canvas.rotate(-frac * SWEEP);
                if (horizontal) {
                    if (!vertical) canvas.rotate(SWEEP / 2);
                    canvas.rotate(-90);
                    canvas.scale(1, (flipped ? -1 : 1) * GaugeLayout.HORIZONTAL_X / GaugeLayout.HORIZONTAL_Y);
                } else if (speed != flipped) canvas.scale(-1, 1);
                paint.setStyle(Paint.Style.FILL);
                paint.setTextSize(horizontal ? (speed ? 15f : 18f) : (speed ? 20f : 24f) + (fixedDigits ? 0 : proximity * 2.5f));
                if (day) {
                    paint.setColor(red ? 0xffb41b12 : theme == THEME_GRAPHITE ? 0xff101214
                            : proximity > 0.2f ? pal.accent : passed ? pal.digitPassed : pal.digitIdle);
                } else if (proximity > 0.2f) {
                    tickShadow = false;
                    paint.setShadowLayer(8 * proximity + 2, 0, 0, red ? 0xffff384c : pal.digitGlow);
                    paint.setColor(red ? 0xffff7a84 : 0xffffffff);
                } else {
                    if (red) paint.setColor(passed ? 0xffff6874 : 0xb8ff5463);
                    else paint.setColor(passed ? pal.digitPassed : pal.digitIdle);
                }
                drawLabel(canvas, labels[i / divisions], horizontal ? 5f : 7.5f, day);
            }
            canvas.restore();
        }
        paint.setStrokeCap(Paint.Cap.BUTT);

        if (marks && !horizontal) {
            // 4. Компактная подпись единиц аккуратно под нулём.
            paint.setTypeface(fallbackTypeface);
            paint.setStyle(Paint.Style.FILL);
            if (!day && !contour) paint.setShadowLayer(3, 0, 1, 0xd0000916);
            paint.setTextSize(13f);
            paint.setColor(pal.unit);
            paint.setLetterSpacing(0.08f);
            canvas.save();
            canvas.translate(vertical ? columnRight(style, 0) + 26 : -368, 22);
            if (speed != flipped) canvas.scale(-1, 1);
            drawLabel(canvas, speed ? "KM/H" : "×1000 RPM", 0, day);
            canvas.restore();
            paint.setLetterSpacing(0f);
        }
        paint.clearShadowLayer();

        // 5. Указатель текущего значения. Свечение только в ночных темах.
        if (level >= 0) {
            canvas.save();
            float barLeft;
            float barRight;
            if (vertical) {
                canvas.translate(0, -HEIGHT * level);
                barLeft = columnLeft(style, level) - 7;
                barRight = columnRight(style, level);
            } else {
                canvas.rotate(level * SWEEP);
                barLeft = tapered ? -(taperedOuter(level) + 7f) : -417.5f;
                barRight = -390f;
            }
            if (!day) {
                canvas.save();
                canvas.translate((barLeft + barRight) * 0.5f, 0);
                canvas.scale(1.6f, 0.55f);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(inRed ? glowRed : pal.glow);
                canvas.drawCircle(0, 0, 34, paint);
                paint.setShader(null);
                canvas.restore();
            }
            paint.setStyle(Paint.Style.FILL);
            int markerColor = theme == THEME_GRAPHITE ? 0xffe62719 : chrono ? accentColor : 0xff101d31;
            if (day && !chrono) {
                // Стрелка с тонким светлым краем читается и поверх заливки.
                dayMarker.rewind();
                dayMarker.moveTo(barLeft, -4);
                dayMarker.lineTo(barRight + 4, -4);
                dayMarker.lineTo(barRight + 13, 0);
                dayMarker.lineTo(barRight + 4, 4);
                dayMarker.lineTo(barLeft, 4);
                dayMarker.close();
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(2.5f);
                paint.setStyle(Paint.Style.FILL_AND_STROKE);
                paint.setColor(0xfff8fbff);
                canvas.drawPath(dayMarker, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(markerColor);
                canvas.drawPath(dayMarker, paint);
            } else if (chrono) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(3);
                paint.setColor(day ? 0xffffffff : 0xff091326);
                canvas.drawPath(needle, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(markerColor);
                canvas.drawPath(needle, paint);
                paint.setColor(0xffffffff);
                canvas.drawCircle(-422, 0, 2.7f, paint);
            } else {
                paint.setColor(accentColor);
                canvas.drawRoundRect(barLeft, -3, barRight + 13, 3, 3, 3, paint);
                paint.setColor(0xffffffff);
                canvas.drawRoundRect(barLeft, -1.5f, barRight + 13, 1.5f, 1.5f, 1.5f, paint);
            }
            canvas.restore();
        }
        canvas.restore();
    }

    private void drawLabel(Canvas canvas, String label, float baseline, boolean day) {
        if (compact) {
            paint.setStyle(Paint.Style.FILL_AND_STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(slim ? 5 : 12);
        } else if (day) {
            int color = paint.getColor();
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(contour ? 3.2f : 1.2f);
            paint.setColor(contour ? 0xf0ffffff : 0x9affffff);
            canvas.drawText(label, 0, baseline, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
        }
        canvas.drawText(label, 0, baseline, paint);
    }

    /** Подсветка ограничена исходной формой шкалы, включая зазоры между сегментами. */
    private void drawBand(Canvas canvas, LinearGradient gradient, int style, boolean vertical, float from, float to) {
        canvas.save();
        if (style != CHRONO) {
            Path path = switch (style) {
                case MATRIX -> matrix;
                case CHEVRON -> chevrons;
                case VERTICAL -> verticalSegments;
                case TAPERED -> taperedSegments;
                default -> straightSegments;
            };
            canvas.clipPath(path);
        }
        paint.setColor(0xffffffff);
        if (vertical) {
            bandMatrix.setScale(1, HEIGHT * (to - from));
            bandMatrix.postTranslate(0, -HEIGHT * from);
        } else {
            // Градиент вдоль хорды между текущей отметкой и концом следа.
            float radius = style == CHRONO ? 416 : 400;
            double start = Math.toRadians(from * SWEEP);
            double angle = Math.toRadians((to - from) * SWEEP);
            bandMatrix.setScale(1, 2 * radius * (float) Math.sin(angle / 2));
            bandMatrix.postRotate((from + to) * SWEEP / 2);
            bandMatrix.postTranslate(-radius * (float) Math.cos(start), -radius * (float) Math.sin(start));
        }
        gradient.setLocalMatrix(bandMatrix);
        paint.setShader(gradient);
        if (vertical) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRect(-435, -HEIGHT * to, -290, -HEIGHT * from, paint);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            boolean chrono = style == CHRONO;
            float start = Math.max(0, from);
            arc(canvas, chrono ? 416 : 410, start, Math.min(1, to) - start, chrono ? 7 : 68, 0xffffffff);
        }
        paint.setShader(null);
        canvas.restore();
    }

    private void drawChrono(Canvas canvas, Palette pal, float level, float peakLevel, boolean day) {
        paint.setStyle(Paint.Style.STROKE);
        arc(canvas, 416, 0, 1, 10, day ? 0xb3ffffff : 0x99051522);
        arc(canvas, 416, 0, 1, 7, pal.railGlass);
        if (!speed) arc(canvas, 416, redStart, 1f - redStart, 7, 0xe6ec2544);
        if (level > 0) {
            paint.setShader(pal.arcBand);
            arc(canvas, 416, 0, level, 7, 0xffffffff);
            paint.setShader(null);
        }
        if (peakLevel > 0) {
            arc(canvas, 416, peakLevel - 0.008f, 0.016f, 11,
                    peakLevel >= redStart ? 0xffff4d5c : 0xff000000 | pal.peakRgb);
        }
    }

    private void drawColumn(Canvas canvas, Palette pal, int style, float level, float peakLevel, boolean day) {
        Path path = style == MATRIX ? matrix : chevrons;
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setColor(day ? 0xb3ffffff : 0x88051424);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(pal.railGlass);
        canvas.drawPath(path, paint);
        canvas.save();
        canvas.clipPath(path);
        if (!speed) {
            paint.setColor(day ? 0xffdf6759 : 0x99ce203a);
            canvas.drawRect(-424, -HEIGHT - 3, -290, -HEIGHT * redStart, paint);
        }
        if (level > 0) {
            paint.setColor(0xffffffff);
            paint.setShader(pal.verticalBand);
            canvas.drawRect(-424, -HEIGHT * level - (level == 1 ? 3 : 0), -290, 0, paint);
            paint.setShader(null);
        }
        if (peakLevel > 0) {
            paint.setColor(peakLevel >= redStart ? 0xffff4d5c : 0xff000000 | pal.peakRgb);
            canvas.drawRect(-424, -HEIGHT * peakLevel - 4, -290, -HEIGHT * peakLevel + 4, paint);
        }
        canvas.restore();
    }

    private void drawVerticalTrack(Canvas canvas, Palette pal, float level, float peakLevel, boolean day) {
        int right = -424 + V_MIN + V_DELTA;
        paint.setStyle(Paint.Style.FILL);
        canvas.save();
        canvas.clipPath(verticalRail);
        paint.setColor(pal.railGlass);
        canvas.drawRect(-432, -HEIGHT, -427, 0, paint);
        if (!speed) {
            paint.setColor(day ? 0xffcf271b : 0xd8ff3b4d);
            canvas.drawRect(-432, -HEIGHT, -427, -HEIGHT * redStart, paint);
        }
        if (level > 0) {
            paint.setColor(0xffffffff);
            paint.setShader(pal.verticalBand);
            canvas.drawRect(-432, -HEIGHT * level, -427, 0, paint);
            paint.setShader(null);
        }
        canvas.restore();

        canvas.save();
        canvas.clipPath(verticalSegments);
        paint.setColor(pal.trackGlass);
        canvas.drawRect(-424, -HEIGHT, right, 0, paint);
        if (!speed) {
            paint.setColor(day ? 0xffdf6759 : 0x88611c2b);
            canvas.drawRect(-424, -HEIGHT, right, -HEIGHT * redStart, paint);
        }
        if (level > 0) {
            paint.setColor(0xffffffff);
            paint.setShader(pal.verticalBand);
            canvas.drawRect(-424, -HEIGHT * level, right, 0, paint);
            if (!day) {
                paint.setShader(verticalSheen);
                canvas.drawRect(-424, -HEIGHT * level, right, 0, paint);
            }
            paint.setShader(null);
        }
        if (peakLevel > 0) {
            float step = HEIGHT / (float) segments;
            int seg = Math.min(segments - 1, (int) (peakLevel * segments));
            float fade = Math.min(1f, (peakLevel - level) * 8f);
            int alpha = Math.round(230 * fade);
            paint.setColor((alpha << 24) | (peakLevel >= redStart ? 0xff4d5c : pal.peakRgb));
            canvas.drawRect(-424, -(seg + 1) * step + GAP_PX, right, -seg * step, paint);
        }
        canvas.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(pal.rim);
        canvas.drawLine(-424 + V_MIN, 0, right, -HEIGHT, paint);
    }

    private void drawArcTrack(Canvas canvas, Palette pal, boolean tapered, float level, float peakLevel, boolean day) {
        paint.setStyle(Paint.Style.STROKE);
        canvas.save();
        canvas.clipPath(tapered ? taperedRail : straightRail);
        arc(canvas, 420, 0, 1, 44, pal.railGlass);
        if (!speed) arc(canvas, 420, redStart, 1f - redStart, 44, day ? 0xffcf271b : 0xd8ff3b4d);
        if (level > 0) {
            paint.setShader(pal.arcBand);
            arc(canvas, 420, 0, level, 44, 0xffffffff);
            paint.setShader(null);
        }
        canvas.restore();

        canvas.save();
        canvas.clipPath(tapered ? taperedSegments : straightSegments);
        arc(canvas, 410, 0, 1, 68, pal.trackGlass);
        if (!speed) arc(canvas, 410, redStart, 1f - redStart, 68, day ? 0xffdf6759 : 0x88611c2b);
        if (level > 0) {
            paint.setShader(pal.arcBand);
            arc(canvas, 410, 0, level, 68, 0xffffffff);
            if (!day) {
                paint.setShader(arcSheen);
                arc(canvas, 410, 0, level, 68, 0xffffffff);
            }
            paint.setShader(null);
        }
        if (peakLevel > 0) {
            int seg = Math.min(segments - 1, (int) (peakLevel * segments));
            float fade = Math.min(1f, (peakLevel - level) * 8f);
            int alpha = Math.round(230 * fade);
            arc(canvas, 410, seg / (float) segments, 1f / segments, 68,
                    (alpha << 24) | (peakLevel >= redStart ? 0xff4d5c : pal.peakRgb));
        }
        canvas.restore();

        paint.setStrokeWidth(1f);
        paint.setColor(pal.rim);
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
