package com.mmwtl.atlasdim;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONException;

import java.util.EnumSet;

/** Общие для сервиса, диалога и виджета правила. Все изменения — на главном потоке. */
final class DriveProfiles {
    static final String APPLIED = AppearanceProfile.PREFIX + "applied";
    private static DriveModeSource source;
    private static DriveMode mode;
    private static Runnable dialog;
    private static boolean running;
    private static boolean direct;

    private DriveProfiles() { }

    static DriveMode current() {
        return mode;
    }

    static AppearanceProfile applied(SharedPreferences prefs) {
        return AppearanceProfile.find(prefs.getString(APPLIED, null));
    }

    static boolean enabled(SharedPreferences prefs) {
        return prefs.getBoolean(DriveMode.key("auto"), false);
    }

    static boolean manual(SharedPreferences prefs) {
        return prefs.getBoolean(DriveMode.key("manual"), false);
    }

    static void service(Context context, SceneConfig config) {
        running = config != null;
        if (running) direct = config.directCar;
        observe(context);
        changed(context);
    }

    static void dialog(Context context, Runnable listener) {
        dialog = listener;
        observe(context);
    }

    private static void observe(Context context) {
        SharedPreferences prefs = SceneService.prefs(context);
        boolean needed = dialog != null || running && enabled(prefs);
        boolean useDirect = running ? direct : prefs.getBoolean("directCar", SceneConfig.DEFAULT_DIRECT_CAR);
        if (source != null && (!needed || source.direct != useDirect || !source.vehicle.equals(Vehicle.current()))) {
            source.stop();
            source = null;
            mode = null;
        }
        if (needed && source == null) {
            source = new DriveModeSource(context, useDirect);
            source.start();
        }
    }

    static void automatic(Context context, boolean enable) {
        SceneService.prefs(context).edit().putBoolean(DriveMode.key("auto"), enable)
                .remove(DriveMode.key("manual")).apply();
        observe(context);
        follow(context, true);
        changed(context);
    }

    static void assign(Context context, DriveMode target, AppearanceProfile profile) {
        SceneService.prefs(context).edit().putString(DriveMode.key(target.name()),
                profile == null ? "" : profile.name()).apply();
        if (target == mode) follow(context, true);
        changed(context);
    }

    static void sample(Context context, DriveMode next, EnumSet<DriveMode> supported) {
        SharedPreferences prefs = SceneService.prefs(context);
        EnumSet<DriveMode> old = DriveMode.known(prefs);
        if (supported.isEmpty()) supported.addAll(old);
        if (next != null) supported.add(next);
        boolean listChanged = !old.equals(supported);
        if (listChanged) DriveMode.remember(prefs, supported);
        if (mode == next && !listChanged) {
            if (next != null && follow(context, false)) changed(context);
            return;
        }
        mode = next;
        if (next != null) {
            next.received(prefs);
            follow(context, true);
        }
        changed(context);
    }

    private static boolean follow(Context context, boolean notify) {
        SharedPreferences prefs = SceneService.prefs(context);
        if (!running || mode == null || !enabled(prefs) || manual(prefs)) return false;
        AppearanceProfile target = mode.assigned(prefs);
        return target != null && target != applied(prefs) && activate(context, target, false, notify);
    }

    static void activate(Context context, AppearanceProfile profile, boolean user) {
        activate(context, profile, user, true);
    }

    private static boolean activate(Context context, AppearanceProfile profile, boolean user, boolean notify) {
        SharedPreferences prefs = SceneService.prefs(context);
        if (!SceneService.isActive(context)) return false;
        SceneConfig base = null;
        SceneConfig next = null;
        try {
            base = SceneConfig.fromJson(prefs.getString(SceneService.KEY_SCENE, "{}"));
            next = profile.resolve(prefs, base);
        } catch (JSONException | IllegalArgumentException ignored) {
            // Не заменяем работающую композицию при несовместимых настройках.
        }
        if (next == null) {
            if (notify) {
                Toast.makeText(context, "Откройте и сохраните профиль «" + profile.label(context)
                        + "» в Atlas Dim", Toast.LENGTH_LONG).show();
            }
            return false;
        }
        if (next.androidMask != 0 && (ClusterOverlay.display(context) == null || !Settings.canDrawOverlays(context))) {
            if (notify) {
                Toast.makeText(context, Settings.canDrawOverlays(context) ? R.string.android_no_display
                        : R.string.android_permission, Toast.LENGTH_SHORT).show();
            }
            return false;
        }
        AppearanceProfile previous = applied(prefs);
        if (previous != null && base != null) previous.initialize(prefs, base);
        profile.initialize(prefs, next);
        SharedPreferences.Editor edit = prefs.edit().putString(APPLIED, profile.name())
                .putString(SceneService.KEY_SCENE, next.toJson());
        if (user && enabled(prefs)) edit.putBoolean(DriveMode.key("manual"), true);
        edit.apply();
        SceneService.switchProfile(context);
        return true;
    }

    static void changed(Context context) {
        if (dialog != null) dialog.run();
        ProfileWidget.refresh(context);
    }
}
