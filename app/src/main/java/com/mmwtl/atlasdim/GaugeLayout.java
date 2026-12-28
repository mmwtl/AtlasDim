package com.mmwtl.atlasdim;

import android.graphics.Canvas;
import android.graphics.RectF;

/** Центр от внешнего края экрана. Одинаковые координаты дают зеркальную пару. */
final class GaugeLayout {
    final int homeX, homeY;
    final float density;
    int x, y, percent;

    GaugeLayout(boolean city) {
        homeX = city ? 606 : 676;
        homeY = city ? 285 : 254;
        density = city ? .9f : 1f;
        reset();
    }

    void reset() {
        set(homeX, homeY, 100);
    }

    int halfWidth() { return Math.round(132 * density * percent / 100); }
    int halfHeight() { return Math.round(176 * density * percent / 100); }
    int maxX() { return SceneConfig.WIDTH / 2 - halfWidth(); }
    int maxY() { return SceneConfig.HEIGHT - halfHeight(); }
    int center(boolean speed) { return speed ? SceneConfig.WIDTH - x : x; }

    void set(int x, int y, int percent) {
        this.percent = Math.max(50, Math.min(150, percent));
        this.x = Math.max(halfWidth(), Math.min(maxX(), x));
        this.y = Math.max(halfHeight(), Math.min(maxY(), y));
    }

    void copyFrom(GaugeLayout other) {
        set(other.x, other.y, other.percent);
    }

    boolean same(GaugeLayout other) {
        return x == other.x && y == other.y && percent == other.percent;
    }

    void bounds(RectF rect, boolean speed) {
        int cx = center(speed);
        rect.set(cx - halfWidth(), y - halfHeight(), cx + halfWidth(), y + halfHeight());
    }

    void transform(Canvas canvas, boolean speed) {
        canvas.translate(speed ? homeX - x : x - homeX, y - homeY);
        if (percent != 100) {
            float scale = percent / 100f;
            canvas.scale(scale, scale, speed ? SceneConfig.WIDTH - homeX : homeX, homeY);
        }
    }
}
