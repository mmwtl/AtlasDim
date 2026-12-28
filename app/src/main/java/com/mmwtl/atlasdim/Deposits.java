package com.mmwtl.atlasdim;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.Arrays;
import java.util.Random;

/** Осадки вдоль кромки приборки. Геометрия и начальные состояния Random из qnx/src/background.c. */
final class Deposits {
    private static final int TOP = 420;
    private static final int SECONDS = 600;
    private static final int[] BANKS = {48, 147, 518, 616, 730, 805, 1130, 1220, 1320, 1450, 1560, 1660, 1770, 1870};
    private static final int[] RIM = {474, 473, 472, 469, 466, 461, 457, 452, 448, 445, 442, 440, 439, 438, 437};
    private final long[] start = new long[5];
    private final int[] age = new int[5];
    private final int[] depth = new int[SceneConfig.WIDTH / 10];
    private final Random random = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bank = new Path();
    private Bitmap strip;
    private Canvas cache;
    private int mask, color;
    private boolean flat, dirty;

    void update(SceneConfig config, long now) {
        int next = config.background.enabled ? config.depositMask() & 31 : 0;
        boolean city = Vehicle.cityray(config.vehicle);
        if (city != flat) mask = 0;
        if (next != mask || color != config.cyberColor) dirty = true;
        for (int i = 0; i < start.length; i++) {
            if ((next & ~mask & (1 << i)) != 0) start[i] = now;
        }
        mask = next;
        flat = city;
        color = config.cyberColor;
    }

    void draw(Canvas canvas, SceneConfig.Layer layer, long now) {
        if (mask == 0 || layer.y + layer.h <= TOP) return;
        // За секунду высота сугроба меняется максимум на 0,02 px.
        for (int i = 0; i < age.length; i++) {
            int value = (mask & (1 << i)) == 0 ? 0
                    : (int) Math.min(SECONDS, Math.max(0, now - start[i]) / 1000);
            if (value != age[i]) dirty = true;
            age[i] = value;
        }
        if (dirty) {
            if (strip == null) {
                strip = Bitmap.createBitmap(SceneConfig.WIDTH, SceneConfig.HEIGHT - TOP, Bitmap.Config.ARGB_8888);
                cache = new Canvas(strip);
                cache.translate(0, -TOP);
            }
            strip.eraseColor(0);
            cache.save();
            if (flat) cache.clipOutRect(1815, 440, 1890, 532);
            int count = flat ? 24 : BANKS.length;
            if (age[1] > 0) puddles(age[1] / (float) SECONDS);
            if (age[0] > 0) snow(count, age[0] / (float) SECONDS);
            codes(count, count * 10 * age[4] / SECONDS);
            int items = flat ? 260 : 195;
            scatter(items * age[3] / SECONDS, true);
            scatter(items * age[2] / SECONDS, false);
            cache.restore();
            dirty = false;
        }
        canvas.save();
        canvas.clipRect(layer.x, layer.y, layer.x + layer.w, layer.y + layer.h);
        canvas.drawBitmap(strip, 0, TOP, null);
        canvas.restore();
    }

    private float rim(float x) {
        if (flat) return SceneConfig.HEIGHT;
        float t = (Math.min(x, SceneConfig.WIDTH - x) - 560) / 10;
        if (t <= 0) return RIM[0];
        if (t >= 14) return RIM[14];
        int i = (int) t;
        return RIM[i] + (RIM[i + 1] - RIM[i]) * (t - i);
    }

    private float landing() {
        double u = random.nextDouble();
        if (flat) return (float) (u * SceneConfig.WIDTH);
        double x = u * 1430;
        if (x >= 195) x += 270;
        if (x >= 850) x += 220;
        return (float) x;
    }

    private void puddles(float rain) {
        random.setSeed(0x51b93a ^ 0x5deece66dL);
        for (int i = 0; i < 53; i++) {
            float x = landing();
            float delay = i == 0 ? 0 : (float) random.nextDouble() * .72f;
            float amount = Math.max(0, (rain - delay) / (1 - delay));
            float r = (float) ((5 + 59 * random.nextDouble()) * Math.sqrt(amount));
            float height = (float) (1.3 + 2.7 * random.nextDouble()) * amount;
            double phase = random.nextDouble() * 6.28;
            if (r <= 0) continue;
            for (int u = (int) (x - r); u < x + r; u++) {
                float dx = (u + .5f - x) / r;
                float h = height * (1 - dx * dx) * (float) (.82 + .18 * Math.sin(u * .25 + phase));
                if (h <= 0) continue;
                float y = (float) Math.ceil(rim(u + .5f));
                paint.setColor(0xc3508dbe);
                cache.drawRect(u, y - h, u + 1, y, paint);
                if (Math.sin(u * .47 + phase) > .3) {
                    paint.setColor(0xc3bef0ff);
                    cache.drawRect(u, y - h, u + 1, Math.min(y, y - h + 1), paint);
                }
            }
        }
    }

    private int center(int i) {
        return flat ? 40 + i * 80 : BANKS[i];
    }

    private void snow(int count, float snow) {
        paint.setColor(0xede2f3ff);
        for (int i = 0; i < count; i++) {
            float r = (48 + i * 13 % 22) * (.35f + .65f * snow);
            float height = snow * (7 + i * 5 % 6);
            int x = center(i);
            bank.rewind();
            bank.moveTo(x - r, rim(x - r));
            for (float dx = -r; dx < r; dx++) {
                float u = dx / r;
                float h = height * (1 - u * u) * (float) (.84 + .16 * Math.cos(7 * u + i));
                bank.lineTo(x + dx, rim(x + dx) - h);
            }
            for (float dx = r; dx > -r; dx--) bank.lineTo(x + dx, rim(x + dx));
            bank.close();
            cache.drawPath(bank, paint);
        }
    }

    private void codes(int count, int codes) {
        paint.setColor(SceneRenderer.NEON[color]);
        for (int i = 0; i < codes; i++) {
            int b = i % count;
            int x = center(b) + (i / count * 7 + b * 3) % 10 * 9 - 43;
            cache.save();
            cache.translate(x, (int) rim(x + 2) - 6 - i * 11 % 4);
            paint.setAlpha(220);
            cache.drawPath(SceneRenderer.GLYPHS[i * 5 % 8], paint);
            cache.restore();
            paint.setAlpha(135);
            cache.drawRect(x - 1, rim(x) - 1, x + 4, rim(x), paint);
        }
    }

    private void scatter(int count, boolean petals) {
        if (count == 0) return;
        random.setSeed((petals ? 0x63ac18 : 0xc13e73) ^ 0x5deece66dL);
        Arrays.fill(depth, 0);
        for (int i = 0; i < count; i++) {
            int x = (int) landing();
            double angle = (random.nextDouble() - .5) * (flat ? 1.9 : 1.15);
            if (random.nextBoolean()) angle += Math.PI;
            float tilt = (float) Math.abs(Math.sin(angle));
            float slope = (rim(x + 5) - rim(x - 5)) * .1f;
            int pile = Math.min(4, depth[x / 10]++);
            float y = flat ? SceneConfig.HEIGHT - 2 - 2.5f * tilt - pile * .85f
                    : rim(x) - 3 - 3 * tilt - pile * .55f - Math.abs(slope);
            cache.save();
            cache.translate(x, y);
            cache.rotate((float) Math.toDegrees(angle + slope));
            if (petals) {
                cache.scale(5.7f, 2.8f);
                paint.setColor(SceneRenderer.PINK[i % 4]);
                paint.setAlpha(245);
                cache.drawPath(SceneRenderer.PETAL, paint);
            } else {
                paint.setColor(SceneRenderer.LEAF_COLORS[i % 4]);
                cache.drawOval(-6, -2.4f, 6, 2.4f, paint);
                paint.setColor(0x99ffdf80);
                paint.setStrokeWidth(.8f);
                cache.drawLine(-6, 0, 4, 0, paint);
            }
            cache.restore();
        }
    }
}
