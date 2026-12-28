package com.mmwtl.atlasdim;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

import java.lang.reflect.Method;
import java.util.EnumSet;

/** Только чтение. Контракт ICarFunction и GInputBridge из AtlasLauncher TelemetryHub. */
final class DriveModeSource {
    private static final String GET = CarSensors.PACKAGE + ".GET_INT_PROPERTY";
    private static final String LISTEN = CarSensors.PACKAGE + ".LISTEN_PROPERTY_CHANGES";
    private static final String RESULT = CarSensors.PACKAGE + ".PROPERTY_INT_RESULT";
    private static final String CHANGED = CarSensors.PACKAGE + ".PROPERTY_INT_CHANGED";
    private static final String API = "com.ecarx.xui.adaptapi.car.";
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable stale = () -> report(null, null);
    final boolean direct;
    final String vehicle = Vehicle.current();
    private HandlerThread thread;
    private Handler worker;
    private Object functions;
    private Method get;
    private boolean registered;
    private volatile boolean stopped;
    private int polls;
    private boolean gotSupported;

    DriveModeSource(Context context, boolean direct) {
        this.context = context.getApplicationContext();
        this.direct = direct;
    }

    void start() {
        if (!direct) {
            bridge();
            return;
        }
        thread = new HandlerThread("atlasdim-drive-mode");
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(this::read);
    }

    void stop() {
        stopped = true;
        main.removeCallbacksAndMessages(null);
        if (thread != null) thread.quit();
        if (registered) context.unregisterReceiver(receiver);
    }

    private void read() {
        try {
            if (functions == null) {
                Object car = Class.forName(API + "Car").getMethod("create", Context.class).invoke(null, context);
                if (car != null) functions = Class.forName(API + "ICar").getMethod("getICarFunction").invoke(car);
                get = Class.forName(API + "base.ICarFunction").getMethod("getFunctionValue", int.class, int.class);
                polls = 0;
                gotSupported = false;
            }
            if (functions != null) {
                int value = (int) get.invoke(functions, DriveMode.PROPERTY, DriveMode.AREA);
                int[] supported = polls % (gotSupported ? 30 : 5) == 0 ? supported() : null;
                if (supported != null && supported.length > 0) gotSupported = true;
                polls++;
                main.post(() -> report(DriveMode.decode(value), supported));
            }
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
            main.post(this::bridge);
            return;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (e.getCause() instanceof UnsupportedOperationException) {
                main.post(this::bridge);
                return;
            }
            functions = null;
        }
        if (!stopped) worker.postDelayed(this::read, 1000);
    }

    private int[] supported() {
        try {
            return (int[]) get.getDeclaringClass().getMethod("getSupportedFunctionValue", int.class, int.class)
                    .invoke(functions, DriveMode.PROPERTY, DriveMode.AREA);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void bridge() {
        if (stopped) return;
        if (thread != null) thread.quit();
        polls = 0;
        IntentFilter filter = new IntentFilter(RESULT);
        filter.addAction(CHANGED);
        try {
            context.registerReceiver(receiver, filter);
            registered = true;
            request();
        } catch (RuntimeException ignored) {
            report(null, null);
        }
    }

    private void request() {
        try {
            if (polls++ % 6 == 0) send(LISTEN);
            send(GET);
        } catch (RuntimeException ignored) {
            // Следующая попытка после запуска моста.
        }
        main.postDelayed(this::request, 5000);
    }

    private void send(String action) {
        context.sendBroadcast(new Intent(action).setPackage(CarSensors.PACKAGE)
                .putExtra("id", DriveMode.PROPERTY).putExtra("area", DriveMode.AREA));
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!registered || (!RESULT.equals(intent.getAction()) && !CHANGED.equals(intent.getAction()))) return;
            int value;
            try {
                android.os.Bundle extras = intent.getExtras();
                if (extras == null || Integer.parseInt(String.valueOf(extras.get("id"))) != DriveMode.PROPERTY) return;
                if (extras.containsKey("area")) {
                    int area = Integer.parseInt(String.valueOf(extras.get("area")));
                    if (area != DriveMode.AREA && area != 0) return;
                }
                value = Integer.parseInt(String.valueOf(extras.get("value")));
            } catch (RuntimeException ignored) {
                return;
            }
            report(DriveMode.decode(value), null);
        }
    };

    private void report(DriveMode mode, int[] supported) {
        if (stopped || !vehicle.equals(Vehicle.current())) return;
        main.removeCallbacks(stale);
        if (mode != null) main.postDelayed(stale, registered ? 12000 : 3500);
        EnumSet<DriveMode> known = EnumSet.noneOf(DriveMode.class);
        if (supported != null) {
            for (int value : supported) {
                DriveMode item = DriveMode.decode(value);
                if (item != null) known.add(item);
            }
        }
        DriveProfiles.sample(context, mode, known);
    }
}
