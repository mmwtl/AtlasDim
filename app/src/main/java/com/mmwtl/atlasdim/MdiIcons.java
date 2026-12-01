package com.mmwtl.atlasdim;

import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Значки из Material Design Icons (Pictogrammers, https://pictogrammers.com,
 * пакет @mdi/svg 7.4.47, Apache License 2.0). Контуры на сетке 24×24 переведены
 * в абсолютные M/L/C/Z, чтобы собрать {@link Path} без парсера SVG.
 */
final class MdiIcons {
    /** mdi car-seat — салон. */
    private static final String CAR_SEAT = "M 7 18 C 7 18 4 10 4 6 C 4 2 6 2 6 2 L 7 2"
            + " C 7 2 8 2 8 3 C 8 4 7 4 7 6 C 7 8 10 10 10 13 C 10 16 7 18 7 18 Z"
            + " M 12 17 C 11 17 8 19.5 8 19.5 C 7.7 19.7 7.8 20 8 20.3 C 8 20.3 9 22.1 11 22.1"
            + " L 17 22.1 C 18.1 22.1 19 21.2 19 20.1 L 19 19.1 C 19 18 18.1 17.1 17 17.1"
            + " L 12 17.1 Z";

    /** mdi weather-partly-cloudy — улица. */
    private static final String PARTLY_CLOUDY = "M 12.74 5.47 C 15.1 6.5 16.35 9.03 15.92 11.46"
            + " C 17.19 12.56 18 14.19 18 16 L 18 16.17 C 18.31 16.06 18.65 16 19 16"
            + " C 20.657 16 22 17.343 22 19 C 22 20.657 20.657 22 19 22 L 6 22"
            + " C 3.791 22 2 20.209 2 18 C 2 15.791 3.791 14 6 14 L 6.27 14"
            + " C 5 12.45 4.6 10.24 5.5 8.26 C 6.72 5.5 9.97 4.24 12.74 5.47 Z"
            + " M 11.93 7.3 C 10.16 6.5 8.09 7.31 7.31 9.07 C 6.85 10.09 6.93 11.22 7.41 12.13"
            + " C 8.5 10.83 10.16 10 12 10 C 12.7 10 13.38 10.12 14 10.34"
            + " C 13.94 9.06 13.18 7.86 11.93 7.3 Z"
            + " M 13.55 3.64 C 13 3.4 12.45 3.23 11.88 3.12 L 14.37 1.82 L 15.27 4.71"
            + " C 14.76 4.29 14.19 3.93 13.55 3.64 Z"
            + " M 6.09 4.44 C 5.6 4.79 5.17 5.19 4.8 5.63 L 4.91 2.82 L 7.87 3.5"
            + " C 7.25 3.71 6.65 4.03 6.09 4.44 Z"
            + " M 18 9.71 C 17.91 9.12 17.78 8.55 17.59 8 L 19.97 9.5 L 17.92 11.73"
            + " C 18.03 11.08 18.05 10.4 18 9.71 Z"
            + " M 3.04 11.3 C 3.11 11.9 3.24 12.47 3.43 13 L 1.06 11.5 L 3.1 9.28"
            + " C 3 9.93 2.97 10.61 3.04 11.3 Z"
            + " M 19 18 L 16 18 L 16 16 C 16 13.791 14.209 12 12 12 C 9.791 12 8 13.791 8 16"
            + " L 6 16 C 4.895 16 4 16.895 4 18 C 4 19.105 4.895 20 6 20 L 19 20"
            + " C 19.552 20 20 19.552 20 19 C 20 18.448 19.552 18 19 18 Z";

    /** mdi car-shift-pattern. */
    private static final String SHIFT_PATTERN = "M 8 5 L 4 5 L 4 2 L 8 2 L 8 5 Z M 4 22 L 8 22 L 8 19 L 4 19 L 4 22 Z M 14 2 L 10"
            + " 2 L 10 5 L 14 5 L 14 2 Z M 10 22 L 14 22 L 14 19 L 10 19 L 10 22 Z M 16 2 L 16 5"
            + " L 20 5 L 20 2 L 16 2 Z M 17 11 L 13 11 L 13 7 L 11 7 L 11 11 L 7 11 L 7 7 L 5 7"
            + " L 5 17 L 7 17 L 7 13 L 11 13 L 11 17 L 13 17 L 13 13 L 19 13 L 19 7 L 17 7 L 17"
            + " 11 Z";

    /** mdi coolant-temperature. */
    private static final String COOLANT_TEMPERATURE = "M 11.5 1 C 10.6716 1 10 1.6716 10 2.5 L 10 14.5 C 9.37 14.97 9 15.71 9 16.5 C 9"
            + " 17.8807 10.1193 19 11.5 19 C 12.8807 19 14 17.8807 14 16.5 C 14 15.71 13.63 15"
            + " 13 14.5 L 13 13 L 17 13 L 17 11 L 13 11 L 13 9 L 17 9 L 17 7 L 13 7 L 13 5 L 17"
            + " 5 L 17 3 L 13 3 L 13 2.5 C 13 1.6716 12.3284 1 11.5 1 Z M 0 15 L 0 17 C 0.67 17"
            + " 0.79 17.21 1.29 17.71 C 1.79 18.21 2.67 19 4 19 C 5.33 19 6.21 18.21 6.71 17.71"
            + " C 6.82 17.59 6.91 17.5 7 17.41 L 7 15.16 C 6.21 15.42 5.65 15.93 5.29 16.29 C"
            + " 4.79 16.79 4.67 17 4 17 C 3.33 17 3.21 16.79 2.71 16.29 C 2.21 15.79 1.33 15 0"
            + " 15 Z M 16 15 L 16 17 C 16.67 17 16.79 17.21 17.29 17.71 C 17.79 18.21 18.67 19"
            + " 20 19 C 21.33 19 22.21 18.21 22.71 17.71 C 23.21 17.21 23.33 17 24 17 L 24 15 C"
            + " 22.67 15 21.79 15.79 21.29 16.29 C 20.79 16.79 20.67 17 20 17 C 19.33 17 19.21"
            + " 16.79 18.71 16.29 C 18.21 15.79 17.33 15 16 15 Z M 8 20 C 6.67 20 5.79 20.79"
            + " 5.29 21.29 C 4.79 21.79 4.67 22 4 22 C 3.33 22 3.21 21.79 2.71 21.29 C 2.35"
            + " 20.93 1.79 20.42 1 20.16 L 1 22.41 C 1.09 22.5 1.18 22.59 1.29 22.71 C 1.79"
            + " 23.21 2.67 24 4 24 C 5.33 24 6.21 23.21 6.71 22.71 C 7.21 22.21 7.33 22 8 22 C"
            + " 8.67 22 8.79 22.21 9.29 22.71 C 9.73 23.14 10.44 23.8 11.5 23.96 C 11.66 24"
            + " 11.83 24 12 24 C 13.33 24 14.21 23.21 14.71 22.71 C 15.21 22.21 15.33 22 16 22 C"
            + " 16.67 22 16.79 22.21 17.29 22.71 C 17.79 23.21 18.67 24 20 24 C 21.33 24 22.21"
            + " 23.21 22.71 22.71 C 22.82 22.59 22.91 22.5 23 22.41 L 23 20.16 C 22.21 20.42"
            + " 21.65 20.93 21.29 21.29 C 20.79 21.79 20.67 22 20 22 C 19.33 22 19.21 21.79"
            + " 18.71 21.29 C 18.21 20.79 17.33 20 16 20 C 14.67 20 13.79 20.79 13.29 21.29 C"
            + " 12.79 21.79 12.67 22 12 22 C 11.78 22 11.63 21.97 11.5 21.92 C 11.22 21.82 11.05"
            + " 21.63 10.71 21.29 C 10.21 20.79 9.33 20 8 20 Z";

    /** mdi oil-temperature. */
    private static final String OIL_TEMPERATURE = "M 10 5 L 13 5 L 13 3 L 10 3 L 10 2 C 10 1.4 9.6 1 9 1 C 8.4 1 8 1.4 8 2 L 8 15.3"
            + " C 7.4 15.6 7 16.3 7 17 C 7 18.1 7.9 19 9 19 C 10.1 19 11 18.1 11 17 C 11 16.3"
            + " 10.6 15.6 10 15.3 L 10 13 L 13 13 L 13 11 L 10 11 L 10 9 L 13 9 L 13 7 L 10 7 L"
            + " 10 5 Z M 22 17.5 C 22 17.5 24 19.7 24 21 C 24 22.1 23.1 23 22 23 C 20.9 23 20"
            + " 22.1 20 21 C 20 19.7 22 17.5 22 17.5 Z M 22.9 15.5 C 22.6 16 22 16.1 21.5 15.9 L"
            + " 19.4 14.7 L 15.8 21 C 15.5 21.6 14.8 22 14 22 L 5 22 C 3.9 22 3 21.1 3 20 L 3 17"
            + " C 3 15.9 3.9 15 5 15 L 5 20 L 14 20 L 16.1 16.4 L 13 18.2 L 13 15.8 L 19.2 12.2"
            + " L 22.5 14.1 C 23 14.4 23.1 15 22.9 15.5 Z M 3.5 13.9 L 1.8 15.6 C 1.4 16 0.8 16"
            + " 0.4 15.6 C 0 15.2 0 14.6 0.4 14.2 L 2.1 12.5 C 2.5 12.1 3.1 12.1 3.5 12.5 C 3.9"
            + " 12.9 3.9 13.5 3.5 13.9 Z";

    /** mdi car-battery. */
    private static final String CAR_BATTERY = "M 4 3 L 4 6 L 1 6 L 1 20 L 23 20 L 23 6 L 20 6 L 20 3 L 14 3 L 14 6 L 10 6 L 10"
            + " 3 L 4 3 Z M 3 8 L 21 8 L 21 18 L 3 18 L 3 8 Z M 15 10 L 15 12 L 13 12 L 13 14 L"
            + " 15 14 L 15 16 L 17 16 L 17 14 L 19 14 L 19 12 L 17 12 L 17 10 L 15 10 Z M 5 12 L"
            + " 5 14 L 11 14 L 11 12 L 5 12 Z";

    /** Готовые контуры; рисуются через {@link Path#transform(Matrix, Path)} и не меняются. */
    private static final Path CABIN = normalized(CAR_SEAT);
    private static final Path OUTSIDE = normalized(PARTLY_CLOUDY);

    private static final Path GEAR = normalized(SHIFT_PATTERN);
    private static final Path COOLANT = normalized(COOLANT_TEMPERATURE);
    private static final Path OIL = normalized(OIL_TEMPERATURE);
    private static final Path BATTERY = normalized(CAR_BATTERY);

    private MdiIcons() {
    }

    static Path cabin() {
        return CABIN;
    }

    static Path outside() {
        return OUTSIDE;
    }

    static Path forTelemetry(SceneConfig.Kind kind) {
        switch (kind) {
            case GEAR:
                return GEAR;
            case COOLANT:
                return COOLANT;
            case OIL:
                return OIL;
            case BATTERY:
                return BATTERY;
            default:
                throw new IllegalArgumentException(kind.id);
        }
    }

    /** Контур сдвинут в (0, 0) и масштабирован до высоты 1; ширина — {@code bounds.right}. */
    private static Path normalized(String data) {
        Path path = parse(data);
        RectF bounds = new RectF();
        path.computeBounds(bounds, true);
        float scale = 1 / bounds.height();
        Matrix matrix = new Matrix();
        matrix.setTranslate(-bounds.left, -bounds.top);
        matrix.postScale(scale, scale);
        path.transform(matrix);
        return path;
    }

    /** Только абсолютные M, L, C, Z через пробел — так записаны константы выше. */
    static Path parse(String data) {
        String[] t = data.trim().split("\\s+");
        Path path = new Path();
        int i = 0;
        while (i < t.length) {
            switch (t[i++]) {
                case "M":
                    path.moveTo(f(t[i++]), f(t[i++]));
                    break;
                case "L":
                    path.lineTo(f(t[i++]), f(t[i++]));
                    break;
                case "C":
                    path.cubicTo(f(t[i++]), f(t[i++]), f(t[i++]), f(t[i++]), f(t[i++]), f(t[i++]));
                    break;
                case "Z":
                    path.close();
                    break;
                default:
                    throw new IllegalArgumentException("команда пути: " + t[i - 1]);
            }
        }
        return path;
    }

    private static float f(String value) {
        return Float.parseFloat(value);
    }
}
