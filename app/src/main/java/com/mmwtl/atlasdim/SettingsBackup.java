package com.mmwtl.atlasdim;

import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Все настройки экрана одним JSON. Обёртка (format, schemaVersion, appVersion) — как у
 * AtlasClimateWidget и AtlasAppWidget; внутри — черновик из prefs как есть, с типами JSON.
 * Не переносятся: применённая композиция и её состояние, пароль QNX, модель ГУ и снятие
 * ограничений — они относятся к конкретной машине.
 */
final class SettingsBackup {
    static final String FORMAT = "atlas-dim-settings";
    static final int SCHEMA_VERSION = 1;
    static final String MIME = "application/json";
    static final String PREFIX = "atlasdim-settings-";
    static final int MAX_BYTES = 256 * 1024;
    private static final Set<String> LOCAL = new HashSet<>(Arrays.asList(
            SceneService.KEY_SCENE, SceneService.KEY_ACTIVE, DimDaemon.KEY_LAUNCHED,
            "gaugeTrail", "gaugeWelcome", "maskCount",
            "password", Vehicle.KEY, "unrestricted", "tab", "mainTab", "infoField"));
    private static final String[] LAYER_KEYS = {"enabled", "display", "z", "x", "y", "w", "h"};

    /** Модель ГУ, с которой сделан файл: раскладка слоёв переносится только на такую же. */
    final String vehicle;
    final JSONObject settings;

    private SettingsBackup(String vehicle, JSONObject settings) {
        this.vehicle = vehicle;
        this.settings = settings;
    }

    private static boolean included(String key, boolean profile) {
        if (LOCAL.contains(key) || key.startsWith(AppearanceProfile.PREFIX)) return false;
        if (!profile) return true;
        return !key.equals("host") && !key.equals(SceneService.KEY_BOOT) && !key.equals("directCar")
                && !key.equals(ScaledActivity.KEY_UI_SCALE_TENTHS) && !key.equals("autostart_was_enabled")
                && !key.equals("fuel.multiplier") && !key.equals("fuel.offset");
    }

    static String export(SharedPreferences prefs, String appVersion) {
        return snapshot(prefs, appVersion, false);
    }

    static String snapshot(SharedPreferences prefs, String appVersion, boolean profile) {
        try {
            JSONObject settings = new JSONObject();
            for (Map.Entry<String, ?> entry : new TreeMap<>(prefs.getAll()).entrySet()) {
                Object value = entry.getValue();
                if (included(entry.getKey(), profile) && (value instanceof Boolean
                        || value instanceof Integer || value instanceof String)) {
                    settings.put(entry.getKey(), value);
                }
            }
            return new JSONObject().put("format", FORMAT).put("schemaVersion", SCHEMA_VERSION)
                    .put("appVersion", appVersion).put("vehicle", Vehicle.current())
                    .put("settings", settings).toString(2);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Файл настроек или null, если это не наш JSON. */
    static SettingsBackup parse(String text) {
        try {
            JSONObject json = new JSONObject(text.trim());
            JSONObject settings = json.optJSONObject("settings");
            if (!FORMAT.equals(json.optString("format")) || settings == null) {
                return null;
            }
            return new SettingsBackup(Vehicle.valid(json.optString("vehicle")), settings);
        } catch (JSONException e) {
            return null;
        }
    }

    /** В первой версии профилей сохранён только черновик. Переводим его в формат SceneConfig. */
    SceneConfig legacyProfile() throws JSONException {
        JSONObject json = new JSONObject(settings.toString());
        json.put("vehicle", vehicle);
        String shapeKey = Vehicle.cityray(vehicle) ? "cityMaskShape" : "atlasMaskShape";
        if (settings.has(shapeKey)) json.put("maskStyle", settings.getInt(shapeKey));
        for (SceneConfig.Kind kind : SceneConfig.Kind.values()) {
            JSONObject layer = new JSONObject();
            String prefix = kind.id + ".";
            Iterator<String> keys = settings.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (!key.startsWith(prefix)) continue;
                String field = key.substring(prefix.length());
                layer.put(field, settings.get(key));
                // Общие параметры топлива и температуры в сцене записаны как fuelLiters, tempCabin и т.д.
                if ((kind == SceneConfig.Kind.FUEL || kind == SceneConfig.Kind.TEMP) && !field.isEmpty()) {
                    json.put(kind.id + Character.toUpperCase(field.charAt(0)) + field.substring(1), settings.get(key));
                }
            }
            json.put(kind.id, layer);
        }
        for (SceneConfig.ParticleKind kind : SceneConfig.ParticleKind.values()) {
            if (!settings.optBoolean(kind.key + "Enabled")) json.put(kind.key, 0);
        }
        for (String key : new String[] {"snow", "fireflies", "fog"}) {
            if (!settings.optBoolean(key + "Enabled")) json.put(key, 0);
        }
        if (!settings.optBoolean("shadeEnabled")) json.put("edgeShade", 0);
        SceneConfig c = SceneConfig.fromJson(json.toString());
        if (!c.background.enabled) c.androidMask = 0;
        else if (c.rpmGauge) c.androidMask = SceneConfig.ANDROID_BACKGROUND;
        c.prepareBackground();
        return c;
    }

    int size() {
        return settings.length();
    }

    /** Экран и z слоёв другой модели ГУ здесь недопустимы — тогда по умолчанию этой модели. */
    boolean layoutKept() {
        return vehicle.equals(Vehicle.current());
    }

    /** Заменяет переносимые настройки; локальные ключи файла и неизвестные типы пропускаются. */
    void apply(SharedPreferences prefs) {
        SharedPreferences.Editor edit = prefs.edit();
        restore(prefs, edit, false);
        edit.commit();
    }

    void restore(SharedPreferences prefs, SharedPreferences.Editor edit, boolean profile) {
        for (String key : prefs.getAll().keySet()) {
            if (included(key, profile)) {
                edit.remove(key);
            }
        }
        Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = settings.opt(key);
            if (!included(key, profile) || !layoutKept() && placement(key)) {
                continue;
            }
            if (value instanceof Boolean) {
                edit.putBoolean(key, (Boolean) value);
            } else if (value instanceof Integer) {
                edit.putInt(key, (Integer) value);
            } else if (value instanceof String) {
                edit.putString(key, (String) value);
            }
        }
    }

    private static boolean placement(String key) {
        if (key.equals(SceneConfig.OLD_TELEMETRY + ".display")
                || key.equals(SceneConfig.OLD_TELEMETRY + ".z")) {
            return true;
        }
        for (SceneConfig.Kind kind : SceneConfig.Kind.values()) {
            if (key.equals(kind.id + ".display") || key.equals(kind.id + ".z")) {
                return true;
            }
        }
        return false;
    }

    /** Старый черновик или импорт со сводным окном «Авто». */
    static void migrateTelemetry(SharedPreferences prefs) {
        String oldKey = SceneConfig.OLD_TELEMETRY + ".";
        Map<String, ?> entries = prefs.getAll();
        if (!entries.containsKey(oldKey + "enabled")) {
            return;
        }
        JSONObject old = new JSONObject();
        try {
            for (String field : LAYER_KEYS) {
                old.put(field, entries.get(oldKey + field));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        SceneConfig config = new SceneConfig();
        config.splitTelemetry(old);
        SharedPreferences.Editor edit = prefs.edit();
        for (SceneConfig.Kind kind : SceneConfig.LEGACY_TELEMETRY) {
            String key = kind.id + ".";
            if (!prefs.contains(key + "enabled")) {
                SceneConfig.Layer layer = config.layer(kind);
                edit.putBoolean(key + "enabled", layer.enabled)
                        .putString(key + "display", String.valueOf(layer.display))
                        .putString(key + "z", String.valueOf(layer.z))
                        .putString(key + "x", String.valueOf(layer.x))
                        .putString(key + "y", String.valueOf(layer.y))
                        .putString(key + "w", String.valueOf(layer.w))
                        .putString(key + "h", String.valueOf(layer.h));
            }
        }
        for (String field : LAYER_KEYS) {
            edit.remove(oldKey + field);
        }
        edit.apply();
    }

    static void migrateInformation(SharedPreferences prefs) {
        String key = SceneConfig.Kind.INFORMATION.id + ".";
        if (prefs.contains(key + "display")) {
            return;
        }
        JSONObject entries = new JSONObject(prefs.getAll());
        SceneConfig config = new SceneConfig();
        for (SceneConfig.Layer layer : config.layers()) {
            String prefix = layer.id() + ".";
            layer.enabled = entries.optBoolean(prefix + "enabled", layer.enabled);
            layer.display = entries.optInt(prefix + "display", layer.display);
            layer.z = entries.optInt(prefix + "z", layer.z);
        }
        config.inheritInformationPlacement();
        prefs.edit().putString(key + "display", String.valueOf(config.information.display))
                .putString(key + "z", String.valueOf(config.information.z)).apply();
    }
}
