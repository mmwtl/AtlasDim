package com.mmwtl.atlasdim;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

/** Две полосы прозрачного окна QNX. В каждой строке передаём только участок с рисунком. */
final class GaugeFrame {
    // Раскладка GAUGES в background.c. Полосы расположены в bitmap друг под другом.
    private static final int X = 500, Y = 60, WIDTH = 300, HEIGHT = 384;
    private final Bitmap image = Bitmap.createBitmap(WIDTH, HEIGHT * 2, Bitmap.Config.ARGB_8888);
    private final Canvas canvas = new Canvas(image);
    private final ClusterGauge rpm = new ClusterGauge(false);
    private final ClusterGauge speed = new ClusterGauge(true);
    private final int[] pixels = new int[WIDTH * HEIGHT * 2];
    private final ByteBuffer packet = ByteBuffer.allocate(Gcp.HEADER_SIZE + (WIDTH + 1) * HEIGHT * 8)
            .order(ByteOrder.LITTLE_ENDIAN);
    private final IntBuffer rows = packet.asIntBuffer();
    private float lastRpm = -1, lastSpeed = -1;

    /** Длина сообщения с заголовком или 0, если кадр остался прежним. */
    int render(SceneConfig config, float value, float kmh, long now, boolean changed, int sequence) {
        boolean movingPeak = rpm.animating();
        float r = rpm.advance(value, now);
        float s = speed.advance(kmh, now);
        if (!changed && r == lastRpm && s == lastSpeed && !movingPeak) return 0;
        lastRpm = r;
        lastSpeed = s;
        image.eraseColor(Color.TRANSPARENT);
        draw(rpm, r, config, X, 0);
        draw(speed, s, config, SceneConfig.WIDTH - X - WIDTH, HEIGHT);
        image.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT * 2);
        rows.position(Gcp.HEADER_SIZE / 4);
        for (int start = 0; start < pixels.length; start += WIDTH) {
            int left = start, end = start + WIDTH;
            while (left < end && pixels[left] == 0) left++;
            while (end > left && pixels[end - 1] == 0) end--;
            rows.put((left - start) | ((end - left) << 16));
            rows.put(pixels, left, end - left);
        }
        int bytes = rows.position() * 4 - Gcp.HEADER_SIZE;
        packet.rewind();
        Gcp.putHeader(packet, Gcp.T_GAUGES, 0, sequence, bytes, Gcp.crc(data(), Gcp.HEADER_SIZE, bytes));
        return Gcp.HEADER_SIZE + bytes;
    }

    private void draw(ClusterGauge gauge, float value, SceneConfig config, int x, int top) {
        canvas.save();
        canvas.clipRect(0, top, WIDTH, top + HEIGHT);
        canvas.translate(-x, top - Y);
        gauge.draw(canvas, value, config);
        canvas.restore();
    }

    byte[] data() {
        return packet.array();
    }
}
