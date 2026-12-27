package com.mmwtl.atlasdim;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import java.io.IOException;
import java.util.Locale;

/** Собственный процесс чтения на QNX живёт, пока нужны данные автомобиля. */
final class QnxTelemetry implements AutoCloseable {
    private static final String TAG = "AtlasDim";
    private static final long STALE_MS = 2500;
    final boolean rpmEnabled;
    private final Thread worker;
    private volatile QnxShell shell;
    private volatile boolean closed;
    private volatile Sample latest;

    QnxTelemetry(Context context, String host, String password, boolean rpmEnabled) {
        this.rpmEnabled = rpmEnabled;
        worker = new Thread(() -> run(context, host, password), "atlasdim-qnx-telemetry");
        worker.start();
    }

    private void run(Context context, String host, String password) {
        while (!closed) {
            try (QnxShell qnx = QnxShell.open(host, "root", password)) {
                shell = qnx;
                if (closed) {
                    return;
                }
                DimDaemon.installTelemetry(context, qnx);
                qnx.startTelemetry(rpmEnabled);
                while (!closed) {
                    long requested = SystemClock.elapsedRealtime();
                    String line = qnx.readTelemetry();
                    latest = Sample.parse(line, rpmEnabled ? requested : SystemClock.elapsedRealtime());
                    Thread.sleep(rpmEnabled ? 50 : 500);
                }
            } catch (IOException e) {
                if (!closed) {
                    Log.w(TAG, "телеметрия QNX: " + e.getMessage());
                }
            } catch (InterruptedException e) {
                return;
            } finally {
                latest = null;
                shell = null;
            }
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    Sample sample() {
        Sample value = latest;
        return !closed && value != null && SystemClock.elapsedRealtime() - value.when <= STALE_MS
                ? value : Sample.EMPTY;
    }

    @Override
    public void close() {
        closed = true;
        QnxShell qnx = shell;
        if (qnx != null) {
            qnx.close();
        }
        worker.interrupt();
    }

    static final class Sample {
        private static final String SELECTOR = "PRND";
        static final Sample EMPTY = new Sample(-1, -1, null, null, null, null, 0);
        private final int selector;
        private final int gear;
        private final Integer coolant;
        private final Integer oil;
        private final Integer battery;
        private final Integer rawRpm;
        private final long when;

        private Sample(int selector, int gear, Integer coolant, Integer oil, Integer battery,
                Integer rawRpm, long when) {
            this.selector = selector;
            this.gear = gear;
            this.coolant = coolant;
            this.oil = oil;
            this.battery = battery;
            this.rawRpm = rawRpm;
            this.when = when;
        }

        static Sample parse(String line, long when) throws IOException {
            String[] fields = line.split(" ", -1);
            if (fields.length != 5 && fields.length != 6) {
                throw new IOException("неверный ответ телеметрии QNX");
            }
            try {
                Integer selector = value(fields[0], 0, 3);
                Integer gear = value(fields[1], 1, 8);
                return new Sample(selector == null ? -1 : selector, gear == null ? -1 : gear,
                        value(fields[2], -40, 250), value(fields[3], -40, 250),
                        value(fields[4], 30, 300),
                        fields.length == 6 ? value(fields[5], 0, 16000) : null, when);
            } catch (NumberFormatException e) {
                throw new IOException("неверное число в телеметрии QNX", e);
            }
        }

        private static Integer value(String field, int min, int max) {
            if ("-".equals(field)) {
                return null;
            }
            int number = Integer.parseInt(field);
            return number >= min && number <= max ? number : null;
        }

        float rpm(long now) {
            return rawRpm == null || now - when > 350 ? -1 : rawRpm * 0.5f;
        }

        String value(SceneConfig.Layer layer) {
            switch (layer.kind) {
                case GEAR:
                    return transmission(layer.driveGearOnly);
                case COOLANT:
                    return degrees(coolant);
                case OIL:
                    return degrees(oil);
                case BATTERY:
                    return battery == null ? "—"
                            : String.format(Locale.ROOT, "%d,%d В", battery / 10, battery % 10);
                default:
                    throw new IllegalArgumentException(layer.id());
            }
        }

        private String transmission(boolean driveGearOnly) {
            if (driveGearOnly) {
                return selector == 3 && gear > 0 ? Integer.toString(gear) : "";
            }
            String transmission = selector < 0 ? "—" : String.valueOf(SELECTOR.charAt(selector));
            if (selector == 3 && gear > 0) {
                transmission += gear;
            }
            return transmission;
        }

        private static String degrees(Integer value) {
            return value == null ? "—" : value + " °C";
        }
    }
}
