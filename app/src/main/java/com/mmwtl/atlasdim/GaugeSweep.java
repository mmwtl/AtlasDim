package com.mmwtl.atlasdim;

/** Один световой проход при открытии приборки. Показания и пиковые значения не меняются. */
final class GaugeSweep {
    static final int DURATION = 1500;
    private long started = -1;
    private volatile boolean finished;

    void finish() {
        finished = true;
    }

    float frame(long connected, long now, float kmh) {
        if (finished || connected < 0) return -1;
        if (started < 0 && kmh < 0 && now - connected < 3000) return -1;
        if (kmh != 0 || (started < 0 && now - connected >= 3000)) {
            finished = true;
            return -1;
        }
        if (started < 0) started = now;
        float position = position(now - started);
        if (position < 0) finished = true;
        return position;
    }

    static float position(long elapsed) {
        if (elapsed < 0 || elapsed >= DURATION) return -1;
        return (float) (.5 - .5 * Math.cos(2 * Math.PI * elapsed / DURATION));
    }
}
