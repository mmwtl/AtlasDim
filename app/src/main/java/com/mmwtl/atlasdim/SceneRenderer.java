package com.mmwtl.atlasdim;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.graphics.Typeface;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Один и тот же рисунок используется в предпросмотре и в кадрах для QNX. */
final class SceneRenderer {
    /** Разделитель показателей в тексте окна. */
    static final char PARTS = '\n';
    private static final String DOT = "·";

    private SceneRenderer() {
    }

    static String time(SceneConfig config) {
        return new SimpleDateFormat(config.seconds ? "HH:mm:ss" : "HH:mm", Locale.US)
                .format(new Date());
    }

    /**
     * Литры по датчику ГИБ, как строка датчиков AtlasClimateWidget; без показания — «—».
     * Показатели разделены {@link #PARTS}: раскладку и разбежку задаёт {@link #draw}.
     */
    static String fuel(SceneConfig config, Double sensor) {
        Fuel fuel = Fuel.of(sensor, config.fuelMultiplier, config.fuelOffset, config.fuelDigits);
        String liters = config.fuelLiters ? labeled(config, config.fuelLabelLiters,
                fuel == null ? "—" : fuel.litersText()) : null;
        String free = config.fuelFree ? labeled(config, config.fuelLabelFree,
                fuel == null ? "—" : fuel.freeText()) : null;
        // Друг над другом свободный объём сверху, в строку — залитый первым.
        String first = config.fuelStacked ? free : liters;
        String second = config.fuelStacked ? liters : free;
        if (first == null || second == null) {
            return first != null ? first : second != null ? second : "";
        }
        return first + PARTS + second;
    }

    private static String labeled(SceneConfig config, String label, String value) {
        return (label.isEmpty() ? "" : label + " ") + value + (config.fuelUnits ? " л" : "");
    }

    /**
     * Температуры ГИБ целыми градусами: салон, затем улица (что включено), через
     * {@link #PARTS}; без показания — «—». Иконки к ним добавляет {@link #draw}.
     */
    static String temperature(SceneConfig config, Double cabin, Double outside) {
        String first = config.tempCabin ? degrees(cabin) : null;
        String second = config.tempOutside ? degrees(outside) : null;
        if (first == null || second == null) {
            return first != null ? first : second != null ? second : "";
        }
        return first + PARTS + second;
    }

    private static String degrees(Double value) {
        if (value == null || !Double.isFinite(value)) {
            return "—°";
        }
        long whole = Math.round(value);
        return (whole == 0 ? 0 : whole) + "°"; // Без «-0».
    }

    /** Текст окна на этот момент; фон текста не имеет. */
    static String text(SceneConfig config, SceneConfig.Layer layer) {
        switch (layer.kind) {
            case CLOCK:
                return time(config);
            case FUEL:
                return fuel(config, CarSensors.value(CarSensors.SENSOR_FUEL_PERCENTAGE));
            case TEMP:
                return temperature(config, CarSensors.value(CarSensors.SENSOR_TEMPERATURE_INDOOR),
                        CarSensors.value(CarSensors.SENSOR_TEMPERATURE_AMBIENT));
            case GEAR:
            case COOLANT:
            case OIL:
            case BATTERY:
                return SceneService.telemetry(config.host).value(layer);
            default:
                return "";
        }
    }

    static String previewText(SceneConfig config, SceneConfig.Layer layer) {
        if (!layer.driveGearOnly) {
            return text(config, layer);
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(typeface(config, layer.font, layer.fontFile));
        paint.setTextSize(layer.h * 0.7f);
        String digits = "87654321";
        int widest = 0;
        float maxWidth = 0;
        for (int i = 0; i < digits.length(); i++) {
            float width = paint.measureText(digits, i, i + 1);
            if (width > maxWidth) {
                widest = i;
                maxWidth = width;
            }
        }
        return digits.substring(widest, widest + 1);
    }

    // Траектории и цвета повторяются в qnx/src/background.c. За основу взят ранний ForestAnimation.
    private static final RadialGradient FIREFLY = new RadialGradient(0, 0, 1,
                new int[] {0xfffffac2, 0xe6fff7a4, 0x4cd5e85c, 0x00b3d263},
                new float[] {0, 0.12f, 0.35f, 1}, Shader.TileMode.CLAMP);

    private static final RadialGradient FLASH = new RadialGradient(0, 0, 1, 0xcfb5cfff, 0x00b5cfff, Shader.TileMode.CLAMP);

    private static void drawFireflies(Canvas canvas, SceneConfig config, int w, int h, Paint paint, long timeMs) {
        double seconds = timeMs / 1000.0;
        double t = seconds * config.fireflySpeed / 100.0;
        paint.setShader(FIREFLY);
        for (int i = 0; i < config.fireflies; i++) {
            double phase = 0.5 + 0.5 * Math.sin(seconds * (0.72 + i % 5 * 0.09) + i * 2.17);
            float x = (float) (w * (0.08 + (i * 317 + 99) % 840 / 1000.0)
                    + 28 * Math.sin(t * (0.19 + i % 3 * 0.04) + i * 3.2));
            float y = (float) (h * (0.27 + (i * 173 + 65) % 560 / 1000.0)
                    + 16 * Math.sin(t * 0.31 + i) + 5 * Math.sin(t * 0.63 + i * 1.7));
            float radius = (14 + i * 7 % 11) * config.fireflySize / 100f;
            paint.setAlpha((int) (255 * (0.04 + 0.96 * phase * phase * phase)));
            canvas.save();
            canvas.translate(x, y);
            canvas.scale(radius, radius);
            canvas.drawCircle(0, 0, 1, paint);
            canvas.restore();
        }
        paint.setShader(null);
        paint.setAlpha(255);
    }

    /** Бесшовная полоса дымки. Тот же генератор и смещения в qnx/src/background.c. */
    private static final class Fog {
        static final Bitmap TILE = createTile(0xb5c9da);
        static final Bitmap CLOUD = createTile(0x465784);

        private static Bitmap createTile(int color) {
            int[] pixels = new int[512 * 96];
            java.util.Random random = new java.util.Random(532);
            for (int i = 0; i < 180; i++) {
                int cx = random.nextInt(512);
                int cy = 32 + random.nextInt(32);
                int rx = 16 + random.nextInt(64);
                int ry = 8 + random.nextInt(32) * 3 / 4;
                int amount = 8 + random.nextInt(32);
                for (int y = -ry; y <= ry; y++) {
                    for (int x = -rx; x <= rx; x++) {
                        float d = 1 - (float) (x*x) / (rx*rx) - (float) (y*y) / (ry*ry);
                        if (d <= 0) continue;
                        int index = (cy + y) * 512 + ((cx + x) & 511);
                        int a = Math.min(255, (pixels[index] >>> 24) + (int) (amount * d * d));
                        pixels[index] = (a << 24) | color;
                    }
                }
            }
            return Bitmap.createBitmap(pixels, 512, 96, Bitmap.Config.ARGB_8888);
        }

        static void draw(Canvas canvas, SceneConfig config, int w, int h, Paint paint, long timeMs) {
            double t = timeMs / 1000.0 * config.fogSpeed / 100;
            paint.setFilterBitmap(true);
            canvas.save();
            canvas.scale(w / 512f, h / 192f);
            for (int i = 0; i < 3; i++) {
                double offset = i * 173 + t * (i == 1 ? -3 : 2 + i * 2);
                float x = (float) (offset - 512 * Math.floor(offset / 512));
                int y = 24 + i * 34;
                paint.setAlpha(config.fog * (100 - i * 15) / 50);
                canvas.drawBitmap(TILE, x - 512, y, paint);
                canvas.drawBitmap(TILE, x, y, paint);
            }
            canvas.restore();
            paint.setAlpha(255);
            paint.setFilterBitmap(false);
        }
    }

    static final int[] LEAF_COLORS = {0xffe56930, 0xffffbf46, 0xffc6442a, 0xffd69235};

    static final int[] PINK = {0xffffccda, 0xffff89af, 0xffffeee9, 0xfff46d9d};
    static final int[] NEON = {0xff40f7df, 0xffff58c9, 0xff55fa80};
    static final Path PETAL = new Path();
    static final Path[] GLYPHS = new Path[8];
    static {
        PETAL.moveTo(-1, 0);
        PETAL.cubicTo(-.5f, -1.3f, .65f, -1.45f, .95f, -.41f);
        PETAL.lineTo(.54f, 0);
        PETAL.lineTo(.95f, .41f);
        PETAL.cubicTo(.65f, 1.45f, -.5f, 1.3f, -1, 0);
        PETAL.close();
        // По три бита на строку, как в QNX.
        int[] font = {075557, 026227, 075557, 026227, 025752, 002720, 075557, 052525};
        for (int i = 0; i < font.length; i++) {
            Path glyph = GLYPHS[i] = new Path();
            for (int bit = 0; bit < 15; bit++) {
                if ((font[i] & (1 << (14 - bit))) == 0) continue;
                int x = bit % 3, y = bit / 3;
                glyph.addRect(x, y, x + 1, y + 1, Path.Direction.CW);
            }
        }
    }

    private static void cyber(Canvas canvas, SceneConfig config, int w, int h, Paint paint, long timeMs) {
        SceneConfig.Particles p = config.particles[SceneConfig.ParticleKind.CYBER.ordinal()];
        double t = timeMs / 1000.0 * p.speed / 100;
        int color = NEON[config.cyberColor];
        for (int i = 0; i < p.density; i++) {
            int x = (int) ((i * 37 % 100 + .5) * w / 100);
            int unit = 1 + (2 + i % 3) * p.size / 100;
            int n = (8 + i % 8) * config.cyberLength / 100;
            int head = (int) ((i * 137 + t * (53 + i * 29 % 80)) % (h + 6 * unit * n));
            int code = i * 13 + (int) (long) (t * (2 + i % 3));
            for (int j = 0; j < n; j++) {
                int y = head - (6 * j + 5) * unit;
                if (y + 5 * unit <= 0) break;
                if (y >= h) continue;
                if (j == 0) {
                    paint.setColor(color);
                    paint.setAlpha(38);
                    canvas.drawCircle(x, y + 2 * unit, 3.4f * unit, paint);
                }
                paint.setColor(j == 0 ? 0xffecffff : color);
                paint.setAlpha(j == 0 ? 243 : 190 * (n - j) * (n - j) / (n * n));
                canvas.save();
                canvas.translate(x - 3 * unit / 2, y);
                canvas.scale(unit, unit);
                canvas.drawPath(GLYPHS[(code + j * 3) & 7], paint);
                canvas.restore();
            }
        }
        paint.setColor(Color.WHITE);
    }

    private static final float[] BOLT = {0,0,12,37, 12,37,-5,49, -5,49,33,80, 33,80,21,87,
            21,87,56,122, 56,122,49,129, 49,129,66,158, 33,80,71,79, 71,79,92,93,
            92,93,144,105, -5,49,-7,72, -7,72,-46,86, -46,86,-49,106};

    private static void lightning(Canvas canvas, SceneConfig.Particles p, int w, int h, Paint paint, double t) {
        double period = 3 + 500.0 / p.speed;
        double phase = t % period;
        float pulse = phase < 1.6 ? (float) Math.sin(phase * Math.PI / 1.6) : 0;
        float power = pulse * pulse * p.density / 100;
        float cx = w * ((long) (t / period) % 2 == 0 ? .34f : .65f);
        float scale = .5f + p.size / 200f;
        canvas.save();
        canvas.scale(w / 512f, h / 192f);
        canvas.translate((float) (t * 8 % 512), -24);
        paint.setFilterBitmap(true);
        paint.setAlpha(255 * p.density / 220);
        canvas.drawBitmap(Fog.CLOUD, -512, 0, paint);
        canvas.drawBitmap(Fog.CLOUD, 0, 0, paint);
        paint.setFilterBitmap(false);
        canvas.restore();
        paint.setColor(Color.WHITE);
        if (power <= 0) return;
        canvas.save();
        canvas.translate(cx, h * .15f);
        canvas.scale(w * .23f * scale, h * .26f * scale);
        paint.setShader(FLASH);
        paint.setAlpha((int) (255 * power));
        canvas.drawCircle(0, 0, 1, paint);
        paint.setShader(null);
        canvas.restore();
        canvas.save();
        canvas.translate(cx, 0);
        float s = h / 532f * (.8f + .2f * scale);
        canvas.scale(s, s);
        paint.setColor(0xffe4eeff);
        paint.setAlpha((int) (210 * power));
        paint.setStrokeWidth(2.6f);
        canvas.drawLines(BOLT, 0, 28, paint);
        paint.setStrokeWidth(1.5f);
        canvas.drawLines(BOLT, 28, BOLT.length - 28, paint);
        canvas.restore();
        paint.setStrokeWidth(0);
        paint.setColor(Color.WHITE);
    }

    // Исходные параметры зависят только от вида частицы и её номера.
    // 100% густоты — максимум 300 частиц. Порядок генерации совпадает с QNX.
    private static final class Seeds {
        static final Seeds SNOW = new Seeds(636);
        static final Seeds[] KINDS = new Seeds[SceneConfig.ParticleKind.values().length];
        static {
            for (int i = 0; i < KINDS.length; i++) KINDS[i] = new Seeds(812 + i);
        }

        final float[] depth = new float[300];
        final double[] x = new double[300], phase = new double[300];

        Seeds(int seed) {
            java.util.Random random = new java.util.Random(seed);
            for (int i = 0; i < depth.length; i++) {
                depth[i] = random.nextFloat();
                x[i] = random.nextDouble();
                phase[i] = random.nextDouble();
            }
        }
    }

    private static void particles(Canvas canvas, SceneConfig config, SceneConfig.ParticleKind kind,
            int w, int h, Paint paint, long timeMs) {
        SceneConfig.Particles p = config.particles[kind.ordinal()];
        if (p.density == 0) return;
        double t = timeMs / 1000.0 * p.speed / 100;
        float size = p.size / 100f;
        Seeds seeds = Seeds.KINDS[kind.ordinal()];
        double drift = 0;
        if (kind == SceneConfig.ParticleKind.SAKURA) {
            double cycle = t % 11;
            double gust = cycle < 3 ? 60 * (cycle - Math.sin(cycle * 2.0943951) / 2.0943951) : 180;
            drift = 180 * (long) (t / 11) + gust;
        }
        int count = p.density * (kind == SceneConfig.ParticleKind.RAIN ? 3 : kind == SceneConfig.ParticleKind.LEAVES ? 1 : 2);
        for (int i = 0; i < count; i++) {
            float d = seeds.depth[i];
            float x = (float) (seeds.x[i] * w);
            double phase = seeds.phase[i];
            float r = size * (0.5f + d);
            switch (kind) {
                case RAIN: {
                    float length = 20 * r;
                    float y = (float) ((phase * (h + length) + t * (180 + 260 * d)) % (h + length));
                    x = (x + (h - y) * .18f + w + length) % (w + length) - length * .5f;
                    paint.setColor(0xffacd6ff);
                    paint.setAlpha(55 + (int) (110 * d));
                    paint.setStrokeWidth(.55f + r * .65f);
                    canvas.drawLine(x, y, x + length * .18f, y - length, paint);
                    break;
                }
                case SAKURA: {
                    double angle = t * (.8 + d) + i;
                    float a = 10 * r, b = a * (.4f + .25f * (float) Math.sin(angle * 1.43));
                    float y = (float) ((phase * (h + 2*a) + t * (23 + 44*d)) % (h + 2*a)) - a;
                    x = (float) ((x + 32 + a + 30*Math.sin(angle) + t*(12 + 18*d)
                            + drift*(.5 + d)) % (w + 2*a)) - a;
                    canvas.save();
                    canvas.translate(x, y);
                    canvas.rotate((float) Math.toDegrees(angle + .45 * Math.sin(angle * 1.7) + .5));
                    canvas.scale(a, b);
                    paint.setColor(PINK[i % 4]);
                    paint.setAlpha(150 + (int) (105 * d));
                    canvas.drawPath(PETAL, paint);
                    canvas.restore();
                    break;
                }
                case LEAVES: {
                    float a = 8 * r;
                    double angle = t * (1 + d) + i;
                    float b = a * (.32f + .19f * (float) Math.sin(angle * 1.7));
                    float y = (float) ((phase * (h + 2 * a) + t * (20 + 27 * d)) % (h + 2 * a)) - a;
                    x += 24 * Math.sin(angle * .8);
                    canvas.save();
                    canvas.translate(x, y);
                    canvas.rotate((float) Math.toDegrees(angle));
                    paint.setColor(LEAF_COLORS[i % 4]);
                    canvas.drawOval(-a, -b, a, b, paint);
                    paint.setColor(0x99ffdf80);
                    paint.setStrokeWidth(.7f * size);
                    canvas.drawLine(-a * 1.25f, 0, a * .65f, 0, paint);
                    canvas.restore();
                    break;
                }
                case STARS: {
                    float y = (float) (phase * h * .65);
                    paint.setColor(0xffdeeeff);
                    paint.setAlpha((int) (140 + 98 * Math.sin(t * (1 + d) + i)));
                    canvas.drawCircle(x, y, r, paint);
                    if (d > .94f) {
                        paint.setStrokeWidth(.65f * size);
                        canvas.drawLine(x - 3*r, y, x + 3*r, y, paint);
                        canvas.drawLine(x, y - 3*r, x, y + 3*r, paint);
                    }
                    break;
                }
                case SPARKS: {
                    float life = (float) ((phase + t * (.16 + .22 * d)) % 1);
                    float y = h * (1 - life * (.45f + .55f * d));
                    x += 15 * Math.sin(t * 2 + i) + 32 * life;
                    paint.setColor(i % 3 == 0 ? 0xffff6426 : 0xffffbc50);
                    paint.setAlpha((int) (255 * (1 - life * life)));
                    paint.setStrokeWidth(1.6f * r);
                    canvas.drawLine(x, y, x - r, y + 4*r, paint);
                    break;
                }
            }
        }
        if (kind == SceneConfig.ParticleKind.STARS) {
            double period = 8 - p.density * .05;
            double f = t % period / 1.25;
            if (f < 1) {
                float x = (float) (w * (.32 + ((long) (t / period) * 37 % 65) * .01 - .28 * f));
                float y = (float) (h * (.06 + .45 * f));
                paint.setColor(0xffdeeeff);
                paint.setStrokeWidth(1.6f * size);
                for (int i = 0; i < 16; i++) {
                    paint.setAlpha((int) ((16 - i) * 15 * Math.sin(f * Math.PI)));
                    canvas.drawLine(x, y, x + 6*size, y - 3*size, paint);
                    x += 6*size;
                    y -= 3*size;
                }
            }
        }
        paint.setColor(Color.WHITE);
        paint.setStrokeWidth(0);
    }

    static void drawEffects(Canvas canvas, SceneConfig config, int w, int h, Paint paint, long timeMs) {
        particles(canvas, config, SceneConfig.ParticleKind.STARS, w, h, paint, timeMs);
        SceneConfig.Particles storm = config.particles[SceneConfig.ParticleKind.LIGHTNING.ordinal()];
        if (storm.density > 0) lightning(canvas, storm, w, h, paint, timeMs / 1000.0);
        if (config.particles[SceneConfig.ParticleKind.CYBER.ordinal()].density > 0) {
            cyber(canvas, config, w, h, paint, timeMs);
        }
        if (config.fog > 0) Fog.draw(canvas, config, w, h, paint, timeMs);
        if (config.fireflies > 0) {
            drawFireflies(canvas, config, w, h, paint, timeMs);
        }
        if (config.snow > 0) {
            double seconds = timeMs / 1000.0;
            float size = config.snowSize / 100f;
            float margin = Math.max(4, 3.1f * size);
            double fallTime = seconds * config.snowSpeed / 100.0;
            Seeds seeds = Seeds.SNOW;
            paint.setColor(Color.WHITE);
            for (int i = 0; i < config.snow * 3; i++) {
                float depth = seeds.depth[i];
                double x = seeds.x[i] * w;
                double y = seeds.phase[i] * (h + 2 * margin);
                x += 13 * Math.sin(seconds * (0.4 + depth * 0.3) + i);
                y = (y + fallTime * (12 + depth * 28)) % (h + 2 * margin) - margin;
                paint.setAlpha(70 + (int) (150 * depth));
                canvas.drawCircle((float) x, (float) y, (0.9f + depth * 2.2f) * size, paint);
            }
            paint.setAlpha(255);
        }
        particles(canvas, config, SceneConfig.ParticleKind.RAIN, w, h, paint, timeMs);
        particles(canvas, config, SceneConfig.ParticleKind.LEAVES, w, h, paint, timeMs);
        particles(canvas, config, SceneConfig.ParticleKind.SPARKS, w, h, paint, timeMs);
        particles(canvas, config, SceneConfig.ParticleKind.SAKURA, w, h, paint, timeMs);
    }

    private static void drawShade(Canvas canvas, SceneConfig config, int w, int h, Paint paint) {
        if (config.edgeShade > 0 && config.shadeWidth > 0) {
            canvas.save();
            canvas.scale(w / 2f, h / 2f);
            float width = config.shadeWidth / 100f;
            // После 100% градиент достигает чёрного раньше, его внутренняя граница остаётся на месте.
            float fade = width * 100 / Math.max(100, config.edgeShade);
            float solid = width - fade;
            int shade = Color.argb(Math.min(255, Math.round(config.edgeShade * 2.55f)), 0, 0, 0);
            if (config.shadeLeft && config.shadeRight && config.shadeTop && config.shadeBottom) {
                paint.setShader(new RadialGradient(1, 1, 1 - solid,
                        new int[] {0, 0, shade}, new float[] {0, (1 - width) / (1 - solid), 1}, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, 2, 2, paint);
            } else {
                if (config.shadeLeft) shadeEdge(canvas, paint, shade, solid, 0, width, 0);
                if (config.shadeRight) shadeEdge(canvas, paint, shade, 2 - solid, 0, 2 - width, 0);
                if (config.shadeTop) shadeEdge(canvas, paint, shade, 0, solid, 0, width);
                if (config.shadeBottom) shadeEdge(canvas, paint, shade, 0, 2 - solid, 0, 2 - width);
            }
            paint.setShader(null);
            canvas.restore();
        }
    }

    private static void shadeEdge(Canvas canvas, Paint paint, int shade, float x, float y,
            float endX, float endY) {
        paint.setShader(new LinearGradient(x, y, endX, endY, shade, 0, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, 2, 2, paint);
    }

    static void drawBackdrop(Canvas canvas, SceneConfig config, SceneConfig.Layer layer, Paint paint) {
        // Прозрачность всего слоя: и для цвета, и для градиентов, и для картинки.
        if (config.alpha == 255) canvas.save();
        else canvas.saveLayerAlpha(0, 0, layer.w, layer.h, config.alpha);
        if (!config.effectsOnly) {
            Backgrounds.draw(canvas, config.fill, config.color, layer.w, layer.h);
        }
        if (config.grid) {
            paint.setColor(Color.WHITE);
            paint.setAlpha(85);
            paint.setStrokeWidth(2);
            for (int x = 0; x < layer.w; x += 100) {
                canvas.drawLine(x, 0, x, layer.h, paint);
            }
            for (int y = 0; y < layer.h; y += 100) {
                canvas.drawLine(0, y, layer.w, y, paint);
            }
            paint.setTextSize(24);
            canvas.drawText("AtlasDim · " + layer.w + "×" + layer.h + " · сетка 100 px",
                    16, 34, paint);
        }
        paint.setColor(Color.WHITE);
        drawShade(canvas, config, layer.w, layer.h, paint);
        canvas.restore();
    }

    static void drawAt(Canvas canvas, SceneConfig config, SceneConfig.Layer layer, String text,
            int originX, int originY) {
        canvas.save();
        canvas.translate(layer.x - originX, layer.y - originY);
        canvas.clipRect(0, 0, layer.w, layer.h);
        draw(canvas, config, layer, text);
        canvas.restore();
    }

    static void draw(Canvas canvas, SceneConfig config, SceneConfig.Layer layer, String text) {
        if (layer.driveGearOnly && text.isEmpty()) {
            return;
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (layer.background) {
            drawBackdrop(canvas, config, layer, paint);
            // Отдельное прозрачное окно QNX над фоном, вне его альфы и затемнения.
            if (config.animatedBackground()) {
                drawEffects(canvas, config, layer.w, layer.h, paint, SystemClock.uptimeMillis());
            }
            return;
        }
        boolean isFuel = layer.kind == SceneConfig.Kind.FUEL;
        boolean isTemp = layer.kind == SceneConfig.Kind.TEMP;
        boolean telemetry = layer.kind.telemetry();
        if (telemetry ? layer.plate : isFuel ? config.fuelPlate : isTemp ? config.tempPlate : config.plate) {
            // Температура ставится поверх штатной — подложка её полностью закрывает.
            paint.setColor(Color.argb(isTemp ? 255 : 150, 0, 0, 0));
            float radius = layer.h * 0.2f;
            canvas.drawRoundRect(0, 0, layer.w, layer.h, radius, radius, paint);
        }
        paint.setColor(Color.WHITE);
        int font = telemetry ? layer.font : isFuel ? config.fuelFont : isTemp ? config.tempFont : config.clockFont;
        String fontFile = telemetry ? layer.fontFile : isFuel ? config.fuelFontFile
                : isTemp ? config.tempFontFile : config.clockFontFile;
        paint.setTypeface(typeface(config, font, fontFile));
        if (telemetry) {
            drawTelemetry(canvas, paint, layer, text);
            return;
        }
        String[] parts = text.split(String.valueOf(PARTS));
        if (isTemp) {
            if (config.tempIcons) {
                drawWithIcons(canvas, paint, layer, parts, icons(config, parts.length));
            } else {
                drawRow(canvas, paint, layer, parts, TEMP_GAP);
            }
        } else if (parts.length > 1 && config.fuelStacked) {
            drawStacked(canvas, paint, layer, parts, config.fuelGapV);
        } else if (parts.length > 1) {
            drawRow(canvas, paint, layer, parts, config.fuelGapH);
        } else {
            drawRow(canvas, paint, layer, parts, 0);
        }
    }

    private static Typeface typeface(SceneConfig config, int font, String fontFile) {
        if (!ClusterFont.allowed(font, config.vehicle)) {
            font = ClusterFont.SYSTEM;
        }
        Typeface cluster = font == ClusterFont.USER ? UserFonts.typeface(fontFile)
                : ClusterFont.typeface(font, config.vehicle);
        return cluster != null ? cluster : Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    /** Центрирует значение и подпись или значок как одну группу. */
    private static void drawTelemetry(Canvas canvas, Paint paint, SceneConfig.Layer layer, String value) {
        if (layer.driveGearOnly) {
            drawRow(canvas, paint, layer, new String[] {value}, 0);
            return;
        }
        Path icon = layer.captionMode == SceneConfig.CaptionMode.ICON ? MdiIcons.forTelemetry(layer.kind) : null;
        String label = layer.captionMode == SceneConfig.CaptionMode.TEXT ? layer.captionText : "";
        if (icon == null && label.isEmpty()) {
            drawRow(canvas, paint, layer, new String[] {value}, 0);
            return;
        }

        boolean vertical = layer.captionSide == SceneConfig.CaptionSide.ABOVE
                || layer.captionSide == SceneConfig.CaptionSide.BELOW;
        boolean captionFirst = layer.captionSide == SceneConfig.CaptionSide.LEFT
                || layer.captionSide == SceneConfig.CaptionSide.ABOVE;
        float size = layer.h * 0.7f;
        paint.setTextSize(size);
        Paint.FontMetrics metrics = paint.getFontMetrics();
        float valueHeight = metrics.descent - metrics.ascent;
        float valueWidth = paint.measureText(value);
        float labelHeight = icon == null ? valueHeight : size * 0.9f;
        float labelWidth = icon == null ? paint.measureText(label) : iconWidth(icon) * labelHeight;
        float gap = vertical ? size * 0.12f : paint.measureText(" ");
        float width = vertical ? Math.max(valueWidth, labelWidth) : valueWidth + gap + labelWidth;
        float height = vertical ? valueHeight + gap + labelHeight : Math.max(valueHeight, labelHeight);
        float scale = Math.min(1, Math.min(layer.w * 0.9f / width, layer.h * 0.9f / height));

        float valueX = vertical ? (width - valueWidth) / 2f : captionFirst ? labelWidth + gap : 0;
        float valueY = vertical ? captionFirst ? labelHeight + gap : 0 : (height - valueHeight) / 2f;
        float labelX = vertical ? (width - labelWidth) / 2f : captionFirst ? 0 : valueWidth + gap;
        float labelY = vertical ? captionFirst ? 0 : valueHeight + gap : (height - labelHeight) / 2f;
        canvas.save();
        canvas.translate((layer.w - width * scale) / 2f, (layer.h - height * scale) / 2f);
        canvas.scale(scale, scale);
        canvas.drawText(value, valueX, valueY - metrics.ascent, paint);
        if (icon == null) {
            canvas.drawText(label, labelX, labelY - metrics.ascent, paint);
        } else {
            canvas.translate(labelX, labelY);
            canvas.scale(labelHeight, labelHeight);
            canvas.drawPath(icon, paint);
        }
        canvas.restore();
    }

    /** Иконки к частям {@link #temperature}: салон — сиденье, улица — облако с солнцем (MDI). */
    private static Path[] icons(SceneConfig config, int count) {
        Path[] icons = new Path[count];
        int i = 0;
        if (config.tempCabin && i < count) {
            icons[i++] = MdiIcons.cabin();
        }
        if (config.tempOutside && i < count) {
            icons[i] = MdiIcons.outside();
        }
        return icons;
    }

    /**
     * В строку: иконка, число; между показателями — пустое место. Иконка чуть выше цифры
     * и по центру её высоты; всё вместе уменьшается, если не влезает в 90% ширины окна.
     */
    private static void drawWithIcons(Canvas canvas, Paint paint, SceneConfig.Layer layer,
            String[] parts, Path[] icons) {
        float size = layer.h * 0.7f;
        paint.setTextSize(size);
        Rect digit = new Rect();
        paint.getTextBounds("0", 0, 1, digit);
        float unit = digit.height();
        float total = 0;
        float[] widths = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            widths[i] = (icons[i] == null ? 0 : iconWidth(icons[i]) * unit * ICON_SIZE + unit * ICON_GAP)
                    + paint.measureText(parts[i]);
            total += widths[i] + (i > 0 ? unit * GROUP_GAP : 0);
        }
        float scale = total > layer.w * 0.9f && total > 0 ? layer.w * 0.9f / total : 1;
        paint.setTextSize(size * scale);
        unit *= scale;
        total *= scale;
        Paint.FontMetrics fm = paint.getFontMetrics();
        float y = (layer.h - fm.ascent - fm.descent) / 2f;
        float x = (layer.w - total) / 2f;
        Matrix matrix = new Matrix();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                x += unit * GROUP_GAP;
            }
            if (icons[i] != null) {
                Path icon = new Path();
                float side = unit * ICON_SIZE;
                matrix.setScale(side, side);
                matrix.postTranslate(x, y - unit / 2 - side / 2);
                icons[i].transform(matrix, icon);
                canvas.drawPath(icon, paint);
                x += iconWidth(icons[i]) * side + unit * ICON_GAP;
            }
            canvas.drawText(parts[i], x, y, paint);
            x += paint.measureText(parts[i]);
        }
    }

    /** Разбежка вокруг «·» без иконок, px; с иконками — {@link #GROUP_GAP} высот цифры. */
    private static final int TEMP_GAP = 10;
    /** Высота иконки в высотах цифры. */
    private static final float ICON_SIZE = 1.25f;
    private static final float ICON_GAP = 0.3f;
    private static final float GROUP_GAP = 0.9f;

    private static float iconWidth(Path icon) {
        android.graphics.RectF bounds = new android.graphics.RectF();
        icon.computeBounds(bounds, true);
        return bounds.right;
    }

    /** В строку: показатели через «·», разбежка gap px по обе стороны точки. */
    private static void drawRow(Canvas canvas, Paint paint, SceneConfig.Layer layer,
            String[] parts, int gap) {
        paint.setTextSize(layer.h * 0.7f);
        float text = 0;
        for (int i = 0; i < parts.length; i++) {
            text += paint.measureText(parts[i]) + (i > 0 ? paint.measureText(DOT) : 0);
        }
        float gaps = 2f * gap * (parts.length - 1);
        float maxWidth = layer.w * 0.9f - gaps;
        if (text > maxWidth && maxWidth > 0) {
            paint.setTextSize(paint.getTextSize() * maxWidth / text);
            text = maxWidth;
        }
        Paint.FontMetrics fm = paint.getFontMetrics();
        float y = (layer.h - fm.ascent - fm.descent) / 2f;
        float x = (layer.w - text - gaps) / 2f;
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                x += gap;
                canvas.drawText(DOT, x, y, paint);
                x += paint.measureText(DOT) + gap;
            }
            canvas.drawText(parts[i], x, y, paint);
            x += paint.measureText(parts[i]);
        }
    }

    /** Друг над другом по центру, gap px между строками. */
    private static void drawStacked(Canvas canvas, Paint paint, SceneConfig.Layer layer,
            String[] parts, int gap) {
        int n = parts.length;
        float lineHeight = Math.max(1, (layer.h * 0.9f - gap * (n - 1)) / n);
        paint.setTextSize(lineHeight * 0.85f);
        float widest = 0;
        for (String part : parts) {
            widest = Math.max(widest, paint.measureText(part));
        }
        float maxWidth = layer.w * 0.9f;
        if (widest > maxWidth) {
            paint.setTextSize(paint.getTextSize() * maxWidth / widest);
        }
        Paint.FontMetrics fm = paint.getFontMetrics();
        float line = fm.descent - fm.ascent;
        float y = (layer.h - line * n - gap * (n - 1)) / 2f - fm.ascent;
        for (String part : parts) {
            canvas.drawText(part, (layer.w - paint.measureText(part)) / 2f, y, paint);
            y += line + gap;
        }
    }
}
