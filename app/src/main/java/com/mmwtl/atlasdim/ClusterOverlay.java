package com.mmwtl.atlasdim;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.RenderNode;
import android.graphics.PorterDuff;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;

/** Шкалы и фон на Android display 4. Окно принадлежит сервису, все операции на главном потоке. */
final class ClusterOverlay extends View {
    private static final int DISPLAY_ID = 4;
    private final Deposits deposits = new Deposits();
    private final ClusterGauge tachometer = new ClusterGauge(false);
    private final ClusterGauge speedometer = new ClusterGauge(true);
    private final GaugeCache rpmCache = new GaugeCache();
    private final GaugeCache speedCache = new GaugeCache();
    private final Runnable checkReadings = this::checkReadings;
    private final Paint marker = new Paint();
    private final WindowManager manager;
    private SceneConfig config, previous;
    private Bitmap oldBackground;
    private RenderNode backdrop;
    private final Paint effects = new Paint();
    private long fadeStart;
    private Runnable onLost;

    static Display display(Context context) {
        Display display = context.getSystemService(DisplayManager.class).getDisplay(DISPLAY_ID);
        if (display == null || !display.isValid()) return null;
        Point size = new Point();
        display.getRealSize(size);
        return size.x == SceneConfig.WIDTH && size.y == SceneConfig.HEIGHT ? display : null;
    }

    static ClusterOverlay open(Context context, SceneConfig config, Runnable onLost) {
        if (!Settings.canDrawOverlays(context)) {
            throw new IllegalStateException(context.getString(R.string.android_permission));
        }
        Display display = display(context);
        if (display == null) throw new IllegalStateException(context.getString(R.string.android_no_display));
        Context target = context.createDisplayContext(display);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            target = target.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        ClusterOverlay view = new ClusterOverlay(target);
        view.update(config);
        view.onLost = onLost;
        view.attach();
        return view;
    }

    private ClusterOverlay(Context context) {
        super(context);
        Backgrounds.init(context);
        ClusterFont.init(context);
        manager = context.getSystemService(WindowManager.class);
    }

    private void attach() {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.preferredRefreshRate = 60f;
        params.setTitle("AtlasDim cluster background");
        manager.addView(this, params);
    }

    void update(SceneConfig next) {
        previous = null;
        oldBackground = null;
        // Прозрачные окна зависят от геометрии масок QNX. Не рисуем за их пределами.
        if (next.switchingProfile && config != null && config.androidMask == next.androidMask
                && (next.androidMask < SceneConfig.LOCAL_GAUGES
                || config.rpmLayout.same(next.rpmLayout) && config.speedLayout.same(next.speedLayout))) {
            previous = config;
            if (next.androidMask < SceneConfig.LOCAL_GAUGES) {
                oldBackground = Bitmap.createBitmap(SceneConfig.WIDTH, SceneConfig.HEIGHT, Bitmap.Config.ARGB_8888);
                Canvas old = new Canvas(oldBackground);
                old.drawColor(Color.BLACK);
                SceneRenderer.drawAt(old, config, config.background, "", 0, 0);
            }
            fadeStart = -1;
        }
        removeCallbacks(checkReadings);
        rpmCache.reset();
        speedCache.reset();
        backdrop = null;
        config = next;
        deposits.update(next, SystemClock.uptimeMillis());
        invalidate();
    }

    void close() {
        onLost = null;
        manager.removeViewImmediate(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(checkReadings);
        super.onDetachedFromWindow();
        if (onLost != null) onLost.run();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        SceneConfig.Layer layer = config.background;
        if (config.androidMask >= SceneConfig.LOCAL_GAUGES) {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        } else {
            canvas.drawColor(Color.BLACK);
            if (Build.VERSION.SDK_INT >= 29 && canvas.isHardwareAccelerated()) {
                drawBackground(canvas, layer);
            } else {
                SceneRenderer.drawAt(canvas, config, layer, "", 0, 0);
            }
            deposits.draw(canvas, layer, SystemClock.uptimeMillis());
        }
        long time = SystemClock.uptimeMillis();
        if (fadeStart < 0) fadeStart = time;
        int alpha = previous == null ? 255 : ClusterGauge.blend(time - fadeStart);
        if (alpha == 255) {
            previous = null;
            oldBackground = null;
        } else if (oldBackground != null) {
            marker.setAlpha(255 - alpha);
            canvas.drawBitmap(oldBackground, 0, 0, marker);
            marker.setAlpha(255);
        }
        if (config.grid) {
            canvas.save();
            canvas.translate(layer.x, layer.y);
            canvas.clipRect(0, 0, layer.w, layer.h);
            float x = SystemClock.uptimeMillis() % 4000 * layer.w / 4000f;
            marker.setColor(Color.MAGENTA);
            canvas.drawRect(x - 6, 0, x + 6, layer.h, marker);
            marker.setColor(Color.WHITE);
            marker.setTextSize(24);
            canvas.drawText("Android 4 · маска " + config.androidMask, 16, 70, marker);
            canvas.restore();
        }
        if (config.rpmGauge || previous != null && previous.rpmGauge) {
            long now = SystemClock.elapsedRealtime();
            float rpm = SceneService.telemetry(config.host).rpm(now);
            float speed = CarSensors.speedKmh(now);
            float shownRpm = tachometer.advance(rpm, now);
            float shownSpeed = speedometer.advance(speed, now);
            float sweep = SceneService.sweep(now, speed);
            canvas.save();
            if (Vehicle.cityray(config.vehicle)) canvas.clipOutRect(1815, 440, 1890, 532);
            drawGauge(canvas, tachometer, rpmCache, config.rpmLayout, shownRpm, sweep, alpha);
            drawGauge(canvas, speedometer, speedCache, config.speedLayout, shownSpeed, sweep, alpha);
            canvas.restore();
        }
        if (previous != null || config.grid
                || (config.androidMask < SceneConfig.LOCAL_GAUGES && config.animatedBackground())) {
            postInvalidateOnAnimation();
        } else if (config.rpmGauge) {
            removeCallbacks(checkReadings);
            postOnAnimation(checkReadings);
        }
    }

    @android.annotation.TargetApi(29)
    private void drawBackground(Canvas canvas, SceneConfig.Layer layer) {
        if (backdrop == null || !backdrop.hasDisplayList()) {
            backdrop = new RenderNode("AtlasDim backdrop");
            backdrop.setPosition(layer.x, layer.y, layer.x + layer.w, layer.y + layer.h);
            // Для простых обоев повторно используем команды без дополнительной текстуры.
            backdrop.setUseCompositingLayer(config.alpha != 255 || config.edgeShade > 0 || config.grid, null);
            Canvas recording = backdrop.beginRecording();
            try {
                SceneRenderer.drawBackdrop(recording, config, layer, new Paint(Paint.ANTI_ALIAS_FLAG));
            } finally {
                backdrop.endRecording();
            }
        }
        canvas.drawRenderNode(backdrop);
        if (config.animatedBackground()) {
            canvas.save();
            canvas.translate(layer.x, layer.y);
            canvas.clipRect(0, 0, layer.w, layer.h);
            effects.reset();
            effects.setAntiAlias(true);
            effects.setColor(Color.WHITE);
            SceneRenderer.drawEffects(canvas, config, layer.w, layer.h, effects, SystemClock.uptimeMillis());
            canvas.restore();
        }
    }

    // Опрос на каждом VSync, даже если на экране остаётся предыдущий кадр.
    private void checkReadings() {
        long now = SystemClock.elapsedRealtime();
        float rpm = SceneService.telemetry(config.host).rpm(now);
        float speed = CarSensors.speedKmh(now);
        if (rpm != rpmCache.value || speed != speedCache.value || SceneService.sweep(now, speed) >= 0) {
            invalidate();
            return;
        }
        // Не даём паузе в отрисовке сбросить сглаживание при следующем изменении.
        tachometer.advance(rpm, now);
        speedometer.advance(speed, now);
        postOnAnimation(checkReadings);
    }

    private void drawGauge(Canvas canvas, ClusterGauge gauge, GaugeCache cache, GaugeLayout layout,
            float value, float sweep, int alpha) {
        if (Build.VERSION.SDK_INT >= 29 && canvas.isHardwareAccelerated() && previous == null
                && sweep < 0 && !gauge.animating() && !(config.gaugeTrail && gauge.trailing())) {
            if (cache.value == value) {
                cache.draw(canvas, gauge, layout, config);
                return;
            }
            cache.value = value;
            cache.valid = false;
        } else {
            cache.value = Float.NaN;
        }
        gauge.transition(canvas, value, config, sweep, previous, alpha);
    }

    /** Записываем только устоявшееся показание. Движущаяся шкала рисуется напрямую. */
    private static final class GaugeCache {
        private RenderNode node;
        private float value = Float.NaN;
        private boolean valid;

        void reset() {
            node = null;
            value = Float.NaN;
            valid = false;
        }

        @android.annotation.TargetApi(29)
        void draw(Canvas canvas, ClusterGauge gauge, GaugeLayout layout, SceneConfig config) {
            if (node == null) {
                node = new RenderNode("AtlasDim gauge");
                node.setUseCompositingLayer(true, null);
            }
            if (!valid || !node.hasDisplayList()) {
                int x = layout.center(layout == config.speedLayout);
                int w = layout.halfWidth() + 48, h = layout.halfHeight() + 48;
                node.setPosition(x - w, layout.y - h, x + w, layout.y + h);
                Canvas layer = node.beginRecording();
                try {
                    layer.translate(w - x, h - layout.y);
                    gauge.draw(layer, value, config);
                } finally {
                    node.endRecording();
                }
                valid = true;
            }
            canvas.drawRenderNode(node);
        }
    }
}
