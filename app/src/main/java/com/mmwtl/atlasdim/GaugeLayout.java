package com.mmwtl.atlasdim;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.RectF;

/** Центр от внешнего края экрана. Одинаковые координаты дают зеркальную пару. */
final class GaugeLayout {
    final int homeX, homeY;
    final float density;
    int x, y, percent;
    boolean horizontal, flipped, hideMarks;
    static final float HORIZONTAL_X = .9f, HORIZONTAL_Y = .60f;

    GaugeLayout(boolean city) {
        homeX = city ? 606 : 676;
        homeY = city ? 285 : 254;
        density = city ? .9f : 1f;
        reset(false);
    }

    void reset(boolean speed) {
        if (horizontal && density == 1f) set(speed ? 525 : 696, speed ? 45 : 382, 100);
        else set(homeX, homeY, 100);
    }

    float widthStep() { return (horizontal ? 1.70f : 1.32f) * density; }
    float heightStep() { return (horizontal ? .45f : 1.76f) * density; }
    int halfWidth() { return Math.round(widthStep() * percent); }
    int halfHeight() { return Math.round(heightStep() * percent); }
    int maxX() { return SceneConfig.WIDTH - halfWidth(); }
    int maxY() { return SceneConfig.HEIGHT - halfHeight(); }
    int center(boolean speed) { return speed ? SceneConfig.WIDTH - x : x; }

    void set(int x, int y, int percent) {
        this.percent = Math.max(50, Math.min(150, percent));
        this.x = Math.max(halfWidth(), Math.min(maxX(), x));
        this.y = Math.max(halfHeight(), Math.min(maxY(), y));
    }

    void copyFrom(GaugeLayout other) {
        hideMarks = other.hideMarks;
        flipped = other.flipped;
        horizontal = other.horizontal;
        set(other.x, other.y, other.percent);
    }

    void save(SharedPreferences.Editor edit, String key) {
        edit.putBoolean(key + "HideMarks", hideMarks).putBoolean(key + "Horizontal", horizontal)
                .putBoolean(key + "Flipped", flipped).putInt(key + "X", x)
                .putInt(key + "Y", y).putInt(key + "Size", percent);
    }

    boolean same(GaugeLayout other) {
        return hideMarks == other.hideMarks && horizontal == other.horizontal && flipped == other.flipped
                && x == other.x && y == other.y && percent == other.percent;
    }

    void bounds(RectF rect, boolean speed) {
        int cx = center(speed);
        rect.set(cx - halfWidth(), y - halfHeight(), cx + halfWidth(), y + halfHeight());
    }

    void transform(Canvas canvas, boolean speed) {
        if (horizontal) {
            canvas.translate(center(speed), y);
            float scale = density * percent / 100f;
            canvas.scale(HORIZONTAL_X * scale, (flipped ? -1 : 1) * HORIZONTAL_Y * scale);
            canvas.rotate(90);
            return;
        }
        if (flipped) canvas.scale(-1, 1, center(speed), y);
        canvas.translate(speed ? homeX - x : x - homeX, y - homeY);
        if (percent != 100) {
            float scale = percent / 100f;
            canvas.scale(scale, scale, speed ? SceneConfig.WIDTH - homeX : homeX, homeY);
        }
    }
}
