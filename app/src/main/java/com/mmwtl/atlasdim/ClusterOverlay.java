package com.mmwtl.atlasdim;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.PorterDuff;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;

/** Фон G636 под QNX dpy-2. Окно принадлежит сервису, все операции на главном потоке. */
final class ClusterOverlay extends View {
    private static final int DISPLAY_ID = 4;
    private final Deposits deposits = new Deposits();
    private final ClusterGauge tachometer = new ClusterGauge(false);
    private final ClusterGauge speedometer = new ClusterGauge(true);
    private final Paint marker = new Paint();
    private final WindowManager manager;
    private SceneConfig config;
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
            SceneRenderer.drawAt(canvas, config, layer, "", 0, 0);
            deposits.draw(canvas, layer, SystemClock.uptimeMillis());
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
        if (config.rpmGauge) {
            long now = SystemClock.elapsedRealtime();
            float rpm = SceneService.telemetry(config.host).rpm(now);
            float speed = CarSensors.speedKmh(now);
            float shownRpm = tachometer.advance(rpm, now);
            float shownSpeed = speedometer.advance(speed, now);
            float sweep = SceneService.sweep(now, speed);
            tachometer.draw(canvas, shownRpm, config, sweep);
            speedometer.draw(canvas, shownSpeed, config, sweep);
        }
        if (config.rpmGauge || config.grid || config.animatedBackground()) postInvalidateOnAnimation();
    }
}
