package com.mmwtl.atlasdim;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Редактор наших окон. Снимок штатной приборки выбранной модели служит ориентиром для размещения.
 * С {@link EditListener} окна можно выбирать, перетаскивать и тянуть за угол.
 */
final class ScenePreview extends View {
    static final int CLOCK_COLOR = 0xfff5b84a;
    static final int BACKGROUND_COLOR = 0xff38bdf8;
    static final int FUEL_COLOR = 0xffa78bfa;
    static final int TEMP_COLOR = 0xff4ade80;
    private static final int SNAP = 4;
    private static final int EDGE = 16;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Deposits deposits = new Deposits();
    private final ClusterGauge tachometer = new ClusterGauge(false);
    private final ClusterGauge speedometer = new ClusterGauge(true);
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap clusterReference;
    private Bitmap clusterBackground;
    private SceneConfig config = new SceneConfig();
    private boolean valid = true;
    private EditListener listener;
    private SceneConfig.Kind selected = SceneConfig.Kind.CLOCK;
    private SceneConfig.Layer dragging;
    private long sweepStart = -GaugeSweep.DURATION;
    private boolean resizing;
    private boolean editingGauges, draggingGauge, linkedGauges, speedSelected;
    private final RectF gaugeRect = new RectF();
    private float downX;
    private float downY;
    private final int[] start = new int[4];

    interface EditListener {
        void onSelect(SceneConfig.Kind kind);
        void onGauge(boolean speed, GaugeLayout layout, boolean done);

        /** Геометрия слоя изменена пальцем; done — палец отпущен. */
        void onMoved(SceneConfig.Layer layer, boolean done);
    }

    ScenePreview(Context context) {
        super(context);
        setContentDescription("Предпросмотр приборки 1920 на 532");
    }

    private Bitmap loadClusterReference(boolean single) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inMutable = true;
        int resource = single ? R.drawable.cluster_reference_cityray : R.drawable.cluster_reference_g636;
        Bitmap bitmap = BitmapFactory.decodeResource(getResources(), resource, options);
        // Только у Atlas чистый чёрный пропускает отдельный фон. У Cityray снимок цельный.
        bitmap.setHasAlpha(!single);
        // Осветляем средние тона только в редакторе.
        int[] brighter = new int[256];
        for (int channel = 0; channel < brighter.length; channel++) {
            brighter[channel] = (int) Math.round(255 * Math.pow(channel / 255.0, 0.7));
        }
        int width = bitmap.getWidth();
        int[] row = new int[width];
        for (int y = 0; y < bitmap.getHeight(); y++) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int pixel = row[x];
                row[x] = !single && pixel == Color.BLACK ? Color.TRANSPARENT
                        : Color.rgb(brighter[Color.red(pixel)], brighter[Color.green(pixel)],
                                brighter[Color.blue(pixel)]);
            }
            bitmap.setPixels(row, 0, width, 0, y, width, 1);
        }
        return bitmap;
    }

    void setEditListener(EditListener listener) {
        this.listener = listener;
    }

    void select(SceneConfig.Kind kind) {
        selected = kind;
        invalidate();
    }

    static int color(SceneConfig.Kind kind) {
        switch (kind) {
            case CLOCK: return CLOCK_COLOR;
            case FUEL: return FUEL_COLOR;
            case TEMP: return TEMP_COLOR;
            case GEAR: return 0xfff472b6;
            case COOLANT: return 0xff2dd4bf;
            case OIL: return 0xfffb923c;
            case BATTERY: return 0xffa3e635;
            default: return BACKGROUND_COLOR;
        }
    }

    void update(SceneConfig config, boolean valid) {
        if (dragging != null || draggingGauge) {
            return; // Во время жеста геометрию ведёт палец, а не поля ввода.
        }
        if (!this.config.vehicle.equals(config.vehicle)) {
            clusterReference = null;
            clusterBackground = null;
        }
        this.config = new SceneConfig(config);
        deposits.update(config, SystemClock.uptimeMillis());
        this.valid = valid;
        invalidate();
    }

    private float scale() {
        return getWidth() / (float) SceneConfig.WIDTH;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(width, Math.round(width * (float) SceneConfig.HEIGHT / SceneConfig.WIDTH));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        canvas.scale(scale(), getHeight() / (float) SceneConfig.HEIGHT);
        int width = SceneConfig.WIDTH;
        int height = SceneConfig.HEIGHT;
        paint.setStyle(Paint.Style.FILL);
        paint.setPathEffect(null);
        boolean single = SceneConfig.singleLayer(config.vehicle);
        if (clusterReference == null) {
            clusterReference = loadClusterReference(single);
        }
        if (single || (config.background.enabled && !config.effectsOnly)) {
            canvas.drawColor(Color.BLACK);
        } else {
            if (clusterBackground == null) {
                clusterBackground = BitmapFactory.decodeResource(getResources(),
                        R.drawable.cluster_background_g636);
            }
            canvas.drawBitmap(clusterBackground, 0, 0, bitmapPaint);
        }
        boolean referencePending = true;
        int clusterDisplay = single ? 2 : 1;
        for (SceneConfig.Layer layer : order()) {
            SceneConfig.Layer window = config.placementFor(layer);
            if (referencePending && (rank(window.display) > rank(clusterDisplay)
                    || (window.display == clusterDisplay && window.z >= SceneConfig.CLUSTER_Z))) {
                canvas.drawBitmap(clusterReference, 0, 0, bitmapPaint);
                referencePending = false;
            }
            drawLayer(canvas, layer);
        }
        if (referencePending) {
            canvas.drawBitmap(clusterReference, 0, 0, bitmapPaint);
        }
        if (editingGauges && config.rpmGauge) {
            gaugeFrame(canvas, !speedSelected);
            gaugeFrame(canvas, speedSelected);
        } else if (!editingGauges && listener != null && isEnabled()) {
            // Рамки поверх всего: окно, закрытое другим слоем, всё равно можно схватить.
            for (SceneConfig.Layer layer : config.layers()) {
                if (layer.kind != selected) {
                    drawFrame(canvas, layer, false);
                }
            }
            drawFrame(canvas, config.layer(selected), true);
        }
        if (!valid) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x99aa2020);
            canvas.drawRect(0, 0, width, height, paint);
        }
        canvas.restore();
        if (isShown()) {
            if (config.rpmGauge || config.animatedBackground()) {
                postInvalidateOnAnimation();
            } else {
                postInvalidateDelayed(1000);
            }
        }
    }

    /** Порядок снизу вверх: z сравнивается только внутри дисплея; dpy-1 физически поверх dpy-2. */
    private SceneConfig.Layer[] order() {
        SceneConfig.Layer[] order = config.layers();
        Arrays.sort(order, Comparator
                .comparingInt((SceneConfig.Layer layer) -> rank(config.placementFor(layer).display))
                .thenComparingInt(layer -> config.placementFor(layer).z)
                .thenComparingInt(layer -> config.placementFor(layer).kind.ordinal())
                .thenComparingInt(layer -> layer.order));
        return order;
    }

    private static int rank(int display) {
        return display == 2 ? 0 : 1;
    }

    private boolean editable(SceneConfig.Layer layer) {
        return layer.enabled && !(layer.background
                && (!config.unrestricted || SceneConfig.singleLayer(config.vehicle) || config.rpmGauge));
    }

    private void drawLayer(Canvas canvas, SceneConfig.Layer layer) {
        if (!layer.enabled) {
            return;
        }
        SceneRenderer.drawAt(canvas, config, layer, SceneRenderer.previewText(config, layer), 0, 0);
        if (layer.background) deposits.draw(canvas, layer, SystemClock.uptimeMillis());
        if (layer.background && config.rpmGauge) {
            long now = getDrawingTime();
            long demoTime = Math.max(0, now - sweepStart - GaugeSweep.DURATION);
            double phase = demoTime % 6000 * Math.PI / 3000;
            float demoRpm = tachometer.advance((float) (3700 - 2900 * Math.cos(phase)), now);
            float demoSpeed = speedometer.advance((float) (90 - 90 * Math.cos(phase)), now);
            canvas.save();
            if (Vehicle.cityray(config.vehicle)) canvas.clipOutRect(1815, 440, 1890, 532);
            float sweep = GaugeSweep.position(now - sweepStart);
            tachometer.draw(canvas, demoRpm, config, sweep);
            speedometer.draw(canvas, demoSpeed, config, sweep);
            canvas.restore();
        }
    }

    private void drawFrame(Canvas canvas, SceneConfig.Layer layer, boolean selected) {
        if (!editable(layer)) {
            return;
        }
        float px = 1 / scale();
        int color = color(layer.kind);
        float inset = px * (selected ? 1.5f : 1);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(color);
        paint.setAlpha(selected ? 255 : 120);
        paint.setStrokeWidth(px * (selected ? 3 : 2));
        paint.setPathEffect(selected ? null : new DashPathEffect(new float[] {10 * px, 6 * px}, 0));
        canvas.drawRect(layer.x + inset, layer.y + inset, layer.x + layer.w - inset,
                layer.y + layer.h - inset, paint);
        paint.setPathEffect(null);
        if (!selected) {
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        float r = 9 * px;
        canvas.drawCircle(layer.x + layer.w - r * 0.6f, layer.y + layer.h - r * 0.6f, r, paint);
        String title = layer.background && config.effectsOnly
                ? getResources().getString(R.string.background_effect) : layer.label();
        String text = title + " · " + layer.w + "×" + layer.h + " @" + layer.x + "," + layer.y;
        paint.setTextSize(12 * px);
        float tw = paint.measureText(text) + 12 * px;
        float th = 20 * px;
        float ty = layer.y >= th ? layer.y - th : layer.y + layer.h;
        if (ty + th > SceneConfig.HEIGHT) {
            ty = layer.y;
        }
        float tx = Math.min(layer.x, SceneConfig.WIDTH - tw);
        canvas.drawRoundRect(new RectF(tx, ty, tx + tw, ty + th), 4 * px, 4 * px, paint);
        paint.setColor(Ui.BACKGROUND);
        canvas.drawText(text, tx + 6 * px, ty + 14.5f * px, paint);
    }

    void playSweep() {
        sweepStart = SystemClock.uptimeMillis();
        // Запуск на холостом ходу без следа от предыдущего цикла демонстрации.
        tachometer.advance(-1, sweepStart);
        speedometer.advance(-1, sweepStart);
        invalidate();
    }

    void editGauges(boolean enabled) {
        editingGauges = enabled;
        invalidate();
    }

    void gaugeSelection(boolean linked, boolean speed) {
        linkedGauges = linked;
        speedSelected = speed;
        invalidate();
    }

    private float gaugeHandleX(GaugeLayout layout, float px) {
        if (!layout.horizontal) return gaugeRect.right - 7 * px;
        // Не перекрываем последнюю подпись.
        return Math.min(gaugeRect.right + 8 * px, SceneConfig.WIDTH - 8 * px);
    }

    private void gaugeFrame(Canvas canvas, boolean speed) {
        GaugeLayout layout = speed ? config.speedLayout : config.rpmLayout;
        layout.bounds(gaugeRect, speed);
        float px = 1 / scale();
        boolean active = linkedGauges || speedSelected == speed;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth((active ? 2 : 1) * px);
        paint.setColor(active ? 0xff8adcef : 0x99ffffff);
        canvas.drawRoundRect(gaugeRect, 8 * px, 8 * px, paint);
        paint.setStyle(Paint.Style.FILL);
        float handleX = gaugeHandleX(layout, px);
        canvas.drawCircle(handleX, gaugeRect.bottom - 7 * px, 8 * px, paint);
        paint.setColor(Ui.BACKGROUND);
        canvas.drawCircle(handleX, gaugeRect.bottom - 7 * px, 3 * px, paint);
    }

    // Прямое попадание в рамку или маркер важнее допуска для пальца.
    private int gaugeHit(boolean speed, float x, float y, float px) {
        GaugeLayout g = speed ? config.speedLayout : config.rpmLayout;
        g.bounds(gaugeRect, speed);
        float dx = Math.abs(x - gaugeHandleX(g, px));
        float dy = Math.abs(y - gaugeRect.bottom + 7 * px);
        if (gaugeRect.contains(x, y) || (dx <= 8 * px && dy <= 8 * px)) return 2;
        gaugeRect.inset(-20 * px, -20 * px);
        return gaugeRect.contains(x, y) || (dx <= 20 * px && dy <= 20 * px) ? 1 : 0;
    }

    private boolean gaugeTouch(int action, float x, float y, float s) {
        if (!config.rpmGauge) return false;
        if (action == MotionEvent.ACTION_DOWN) {
            int rpm = gaugeHit(false, x, y, 1 / s);
            int speed = gaugeHit(true, x, y, 1 / s);
            if (rpm == 0 && speed == 0) return false;
            if (rpm != speed) speedSelected = speed > rpm;
            GaugeLayout g = speedSelected ? config.speedLayout : config.rpmLayout;
            g.bounds(gaugeRect, speedSelected);
            resizing = Math.abs(x - gaugeHandleX(g, 1 / s)) <= 20 / s
                    && Math.abs(y - gaugeRect.bottom + 7 / s) <= 20 / s;
            draggingGauge = true;
            downX = x;
            downY = y;
            start[0] = g.x;
            start[1] = g.y;
            start[2] = g.percent;
            getParent().requestDisallowInterceptTouchEvent(true);
            listener.onGauge(speedSelected, g, false);
            invalidate();
            return true;
        }
        if (!draggingGauge) return false;
        GaugeLayout g = speedSelected ? config.speedLayout : config.rpmLayout;
        boolean done = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL;
        if (action == MotionEvent.ACTION_CANCEL) {
            g.set(start[0], start[1], start[2]);
        } else if (action == MotionEvent.ACTION_MOVE || done) {
            float dx = x - downX, dy = y - downY;
            if (resizing) {
                // Проекция жеста на диагональ. Пропорции шкалы сохраняются.
                float w = g.widthStep(), h = g.heightStep();
                int delta = Math.round((dx * w + dy * h) / (2 * (w * w + h * h)));
                delta = Math.max(50, Math.min(150, start[2] + delta)) - start[2];
                int shift = Math.round(w * delta);
                g.set(start[0] + (speedSelected ? -shift : shift),
                        start[1] + Math.round(h * delta), start[2] + delta);
            } else {
                g.set(start[0] + Math.round(speedSelected ? -dx : dx), start[1] + Math.round(dy), start[2]);
            }
        }
        if (linkedGauges) (speedSelected ? config.rpmLayout : config.speedLayout).set(g.x, g.y, g.percent);
        if (done) {
            draggingGauge = false;
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        listener.onGauge(speedSelected, g, done);
        invalidate();
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (listener == null || !isEnabled()) {
            return false;
        }
        float s = scale();
        float x = event.getX() / s;
        float y = event.getY() / s;
        if (editingGauges) return gaugeTouch(event.getActionMasked(), x, y, s);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = hit(x, y, 24 / s);
                if (dragging == null) {
                    return false;
                }
                SceneConfig.Layer l = dragging;
                resizing = Math.abs(x - l.x - l.w) < 36 / s && Math.abs(y - l.y - l.h) < 36 / s;
                selected = l.kind;
                listener.onSelect(l.kind);
                downX = x;
                downY = y;
                start[0] = l.x;
                start[1] = l.y;
                start[2] = l.w;
                start[3] = l.h;
                getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging != null) {
                    drag(Math.round(x - downX), Math.round(y - downY));
                    listener.onMoved(dragging, false);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging != null) {
                    SceneConfig.Layer done = dragging;
                    dragging = null;
                    listener.onMoved(done, true);
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            default:
                return true;
        }
    }

    /** Угол выбранного слоя — ресайз; иначе меньшее окно под пальцем (часы поверх фона). */
    private SceneConfig.Layer hit(float x, float y, float slop) {
        SceneConfig.Layer current = config.layer(selected);
        if (editable(current) && Math.abs(x - current.x - current.w) < slop * 1.5f
                && Math.abs(y - current.y - current.h) < slop * 1.5f) {
            return current;
        }
        SceneConfig.Layer best = null;
        for (SceneConfig.Layer layer : config.layers()) {
            if (editable(layer) && x >= layer.x - slop && x <= layer.x + layer.w + slop
                    && y >= layer.y - slop && y <= layer.y + layer.h + slop
                    && (best == null || (long) layer.w * layer.h < (long) best.w * best.h)) {
                best = layer;
            }
        }
        return best;
    }

    private void drag(int dx, int dy) {
        SceneConfig.Layer l = dragging;
        int maxW = SceneConfig.WIDTH;
        int maxH = SceneConfig.HEIGHT;
        if (resizing) {
            l.w = snap(clamp(start[2] + dx, 40, maxW - l.x), maxW - l.x);
            l.h = snap(clamp(start[3] + dy, 24, maxH - l.y), maxH - l.y);
        } else {
            l.x = snap(clamp(start[0] + dx, 0, maxW - l.w), maxW - l.w);
            l.y = snap(clamp(start[1] + dy, 0, maxH - l.h), maxH - l.h);
        }
    }

    /** Шаг 4 px и прилипание к краям экрана. */
    private static int snap(int value, int max) {
        if (value < EDGE) {
            return 0;
        }
        if (value > max - EDGE) {
            return max;
        }
        return Math.min(max, Math.round(value / (float) SNAP) * SNAP);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
