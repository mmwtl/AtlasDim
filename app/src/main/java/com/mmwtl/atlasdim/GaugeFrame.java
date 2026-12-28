package com.mmwtl.atlasdim;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Arrays;

/** Две полосы прозрачного окна QNX. В каждой строке передаём только изменившийся участок. */
final class GaugeFrame {
    // Раскладка GAUGES в background.c. Для обеих шкал переиспользуем один bitmap.
    private static final int WIDTH = 450, HEIGHT = SceneConfig.HEIGHT;
    private final Rect leftStrip = new Rect(), rightStrip = new Rect();
    private final Bitmap image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
    private final Canvas canvas = new Canvas(image);
    private final ClusterGauge rpm = new ClusterGauge(false);
    private final ClusterGauge speed = new ClusterGauge(true);
    private final int[] pixels = new int[WIDTH * HEIGHT];
    private final int[] previous = new int[WIDTH * HEIGHT * 2];
    private final ByteBuffer packet = ByteBuffer.allocate(Gcp.HEADER_SIZE + 32 + (WIDTH + 1) * HEIGHT * 8)
            .order(ByteOrder.LITTLE_ENDIAN);
    private final IntBuffer rows = packet.asIntBuffer();
    private SceneConfig lastConfig, fading;
    private long fadeStart;
    private int alpha;
    private float lastRpm = -1, lastSpeed = -1, lastSweep = -1;

    /** Полный кадр при открытии и смене настроек, затем разницы в порядке TCP. */
    int render(SceneConfig config, float value, float kmh, long now, boolean changed, int sequence, float sweep) {
        if (changed) {
            fading = config.switchingProfile && lastConfig != null && config.rpmLayout.same(lastConfig.rpmLayout)
                    && config.speedLayout.same(lastConfig.speedLayout)
                    && (config.gaugeStyle != lastConfig.gaugeStyle || config.gaugeTheme != lastConfig.gaugeTheme
                    || config.urbanScale != lastConfig.urbanScale) ? lastConfig : null;
            lastConfig = config;
            fadeStart = now;
        }
        boolean both = changed || sweep != lastSweep || fading != null;
        alpha = fading == null ? 255 : ClusterGauge.blend(now - fadeStart);
        if (alpha == 255) fading = null;
        lastSweep = sweep;
        boolean left = both || rpm.animating() || (config.gaugeTrail && rpm.trailing());
        boolean right = both || (config.gaugeTrail && speed.trailing());
        float r = rpm.advance(value, now);
        float s = speed.advance(kmh, now);
        left |= r != lastRpm;
        right |= s != lastSpeed;
        if (!left && !right && !config.animatedBackground()) return 0;
        lastRpm = r;
        lastSpeed = s;
        rows.position(Gcp.HEADER_SIZE / 4);
        if (left || right) {
            if (changed) {
                Arrays.fill(previous, 0);
                strip(leftStrip, config.rpmLayout, false);
                strip(rightStrip, config.speedLayout, true);
            }
            encode(rpm, r, config, leftStrip, 0, left);
            encode(speed, s, config, rightStrip, pixels.length, right);
        }
        // Пустая DELTA просит перерисовать эффекты со статичными шкалами.
        int bytes = rows.position() * 4 - Gcp.HEADER_SIZE;
        packet.rewind();
        Gcp.putHeader(packet, changed ? Gcp.T_GAUGES : Gcp.T_GAUGE_DELTA, 0, sequence,
                bytes, Gcp.crc(data(), Gcp.HEADER_SIZE, bytes));
        return Gcp.HEADER_SIZE + bytes;
    }

    // Только полный кадр задаёт области для последующих изменений строк.
    private void strip(Rect rect, GaugeLayout layout, boolean speed) {
        int x = layout.center(speed), y = layout.y;
        int w = 150 * layout.percent / 100;
        int h = (layout.horizontal ? 68 : 192) * layout.percent / 100;
        rect.set(Math.max(0, x - w), Math.max(0, y - h),
                Math.min(SceneConfig.WIDTH, x + w), Math.min(SceneConfig.HEIGHT, y + h));
        rows.put(rect.left).put(rect.top).put(rect.width()).put(rect.height());
    }

    private void encode(ClusterGauge gauge, float value, SceneConfig config, Rect rect, int offset, boolean dirty) {
        int width = rect.width(), height = rect.height();
        if (!dirty) {
            for (int y = 0; y < height; y++) rows.put(0);
            return;
        }
        image.eraseColor(Color.TRANSPARENT);
        canvas.save();
        canvas.translate(-rect.left, -rect.top);
        gauge.transition(canvas, value, config, lastSweep, fading, alpha);
        canvas.restore();
        image.getPixels(pixels, 0, width, 0, 0, width, height);
        for (int start = 0; start < width * height; start += width) {
            int left = start, end = start + width;
            while (left < end && pixels[left] == previous[offset + left]) left++;
            while (end > left && pixels[end - 1] == previous[offset + end - 1]) end--;
            rows.put((left - start) | ((end - left) << 16));
            if (left < end) {
                rows.put(pixels, left, end - left);
                System.arraycopy(pixels, left, previous, offset + left, end - left);
            }
        }
    }

    byte[] data() {
        return packet.array();
    }
}
