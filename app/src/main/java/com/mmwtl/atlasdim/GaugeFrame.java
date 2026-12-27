package com.mmwtl.atlasdim;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Arrays;

/** Две полосы прозрачного окна QNX. В каждой строке передаём только изменившийся участок. */
final class GaugeFrame {
    // Раскладка GAUGES в background.c. Для обеих шкал переиспользуем один bitmap.
    private static final int X = 500, Y = 60, WIDTH = 300, HEIGHT = 384;
    private final Bitmap image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
    private final Canvas canvas = new Canvas(image);
    private final ClusterGauge rpm = new ClusterGauge(false);
    private final ClusterGauge speed = new ClusterGauge(true);
    private final int[] pixels = new int[WIDTH * HEIGHT];
    private final int[] previous = new int[WIDTH * HEIGHT * 2];
    private final ByteBuffer packet = ByteBuffer.allocate(Gcp.HEADER_SIZE + (WIDTH + 1) * HEIGHT * 8)
            .order(ByteOrder.LITTLE_ENDIAN);
    private final IntBuffer rows = packet.asIntBuffer();
    private float lastRpm = -1, lastSpeed = -1;

    /** Полный кадр при открытии и смене настроек, затем разницы в порядке TCP. */
    int render(SceneConfig config, float value, float kmh, long now, boolean changed, int sequence) {
        boolean movingPeak = rpm.animating();
        float r = rpm.advance(value, now);
        float s = speed.advance(kmh, now);
        boolean left = changed || r != lastRpm || movingPeak;
        boolean right = changed || s != lastSpeed;
        if (!left && !right && !config.animatedBackground()) return 0;
        lastRpm = r;
        lastSpeed = s;
        rows.position(Gcp.HEADER_SIZE / 4);
        if (left || right) {
            if (changed) Arrays.fill(previous, 0);
            encode(rpm, r, config, X, 0, left);
            encode(speed, s, config, SceneConfig.WIDTH - X - WIDTH, pixels.length, right);
        }
        // Пустая DELTA просит перерисовать эффекты со статичными шкалами.
        int bytes = rows.position() * 4 - Gcp.HEADER_SIZE;
        packet.rewind();
        Gcp.putHeader(packet, changed ? Gcp.T_GAUGES : Gcp.T_GAUGE_DELTA, 0, sequence,
                bytes, Gcp.crc(data(), Gcp.HEADER_SIZE, bytes));
        return Gcp.HEADER_SIZE + bytes;
    }

    private void encode(ClusterGauge gauge, float value, SceneConfig config, int x, int offset, boolean dirty) {
        if (!dirty) {
            for (int y = 0; y < HEIGHT; y++) rows.put(0);
            return;
        }
        image.eraseColor(Color.TRANSPARENT);
        canvas.save();
        canvas.translate(-x, -Y);
        gauge.draw(canvas, value, config);
        canvas.restore();
        image.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
        for (int start = 0; start < pixels.length; start += WIDTH) {
            int left = start, end = start + WIDTH;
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
