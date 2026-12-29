package com.mmwtl.atlasdim;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;

/** Открытый профиль редактируется обычными полями. Снимок нужен только при уходе из него. */
enum AppearanceProfile {
    PERSONAL(R.string.profile_personal, null, 0, 0),
    CITY(R.string.profile_city, "launcher-teal-glass", ClusterGauge.MATRIX, ClusterGauge.THEME_ECO),
    HIGHWAY(R.string.profile_highway, "v03-mountain-pass", ClusterGauge.TAPERED, ClusterGauge.THEME_BLUE),
    SPORT(R.string.profile_sport, "launcher-red-carbon", ClusterGauge.CHEVRON, ClusterGauge.THEME_SPORT),
    NIGHT(R.string.profile_night, "g02-mountains", ClusterGauge.CHRONO, ClusterGauge.THEME_NEON);

    static final String PREFIX = "appearance.";
    private static final String SELECTED = PREFIX + "selected";
    final int title;
    private final String wallpaper;
    private final int style, theme;

    AppearanceProfile(int title, String wallpaper, int style, int theme) {
        this.title = title;
        this.wallpaper = wallpaper;
        this.style = style;
        this.theme = theme;
    }

    static AppearanceProfile current(SharedPreferences prefs) {
        AppearanceProfile profile = find(prefs.getString(SELECTED, ""));
        return profile == null ? PERSONAL : profile;
    }

    static AppearanceProfile find(String name) {
        for (AppearanceProfile profile : values()) if (profile.name().equals(name)) return profile;
        return null;
    }

    String label(Context context) {
        return SceneService.prefs(context).getString(PREFIX + "name." + name(), context.getString(title));
    }

    void rename(SharedPreferences prefs, String text) {
        prefs.edit().putString(PREFIX + "name." + name(), text).apply();
    }

    String image(SharedPreferences prefs) {
        if (current(prefs) == this) return prefs.getString("fill", Backgrounds.COLOR);
        String saved = prefs.getString(PREFIX + name(), null);
        SettingsBackup backup = saved == null ? null : SettingsBackup.parse(saved);
        if (backup != null) return backup.settings.optString("fill", Backgrounds.COLOR);
        return wallpaper == null ? Backgrounds.COLOR : Backgrounds.ASSET + wallpaper + ".webp";
    }

    private String sceneKey() {
        return PREFIX + "scene." + name();
    }

    void initialize(SharedPreferences prefs, SceneConfig config) {
        if (!prefs.contains(sceneKey())) save(prefs, config, false);
    }

    // Снимок для быстрого применения отделён от черновика и не содержит реквизитов ГУ.
    void save(SharedPreferences prefs, SceneConfig config, boolean copy) {
        SceneConfig saved = new SceneConfig(config);
        saved.host = saved.password = "";
        SharedPreferences.Editor edit = prefs.edit().putString(sceneKey(), saved.toJson());
        if (copy && this != current(prefs)) {
            edit.putString(PREFIX + name(), SettingsBackup.snapshot(prefs, "", true));
        }
        edit.apply();
    }

    SceneConfig resolve(SharedPreferences prefs, SceneConfig applied) throws JSONException {
        String json = prefs.getString(sceneKey(), null);
        SceneConfig next;
        if (json == null) {
            String stored = prefs.getString(PREFIX + name(), null);
            if (stored != null) {
                SettingsBackup backup = SettingsBackup.parse(stored);
                if (backup == null) return null;
                next = backup.legacyProfile();
            } else {
                if (this == PERSONAL) return null;
                next = defaults(applied);
            }
        } else {
            next = SceneConfig.fromJson(json);
        }
        if (!next.vehicle.equals(applied.vehicle) || !next.vehicle.equals(Vehicle.current())) return null;
        next.host = applied.host;
        next.password = applied.password;
        next.directCar = applied.directCar;
        next.unrestricted = applied.unrestricted;
        next.fuelMultiplier = applied.fuelMultiplier;
        next.fuelOffset = applied.fuelOffset;
        if (!applied.fuel.enabled
                && applied.fuelMultiplier == Fuel.MULTIPLIER
                && applied.fuelOffset == Fuel.OFFSET) {
            double multiplier = Fuel.parse(prefs.getString("fuel.multiplier", null), next.fuelMultiplier);
            double offset = Fuel.parse(prefs.getString("fuel.offset", null), next.fuelOffset);
            if (Fuel.isValid(multiplier, offset)) {
                next.fuelMultiplier = multiplier;
                next.fuelOffset = offset;
            }
        }
        int savedZ = next.background.z;
        if (!SceneConfig.singleLayer(next.vehicle)
                && applied.androidMask == SceneConfig.ANDROID_BACKGROUND
                && next.androidMask == SceneConfig.ANDROID_BACKGROUND
                && applied.background.display == 2 && next.background.display == 2
                && applied.background.x == next.background.x && applied.background.y == next.background.y
                && applied.background.w == next.background.w && applied.background.h == next.background.h) {
            next.background.z = applied.background.z;
            try {
                next.validate();
                return next.anyEnabled() ? next : null;
            } catch (IllegalArgumentException ignored) {
                next.background.z = savedZ;
            }
        }
        next.validate();
        return next.anyEnabled() ? next : null;
    }

    SceneConfig defaults(SceneConfig base) {
        SceneConfig c = new SceneConfig(base);
        c.rpmGauge = true;
        c.gaugeStyle = style;
        c.gaugeTheme = theme;
        c.maskShape = SceneConfig.defaultMaskShape(c.vehicle);
        c.urbanScale = this == CITY;
        c.grid = c.effectsOnly = false;
        c.alpha = 255;
        c.edgeShade = c.fog = c.snow = c.fireflies = 0;
        for (SceneConfig.Particles particles : c.particles) particles.density = 0;
        // Обе шкалы задаются от внешнего края. На Cityray оставляем место для ICA и пробега.
        boolean cityray = Vehicle.cityray(c.vehicle);
        GaugeLayout layout = c.rpmLayout;
        layout.horizontal = layout.flipped = layout.hideMarks = false;
        switch (this) {
            case CITY -> {
                layout.set(cityray ? 582 : 683, cityray ? 248 : 247, 97);
                SceneConfig.Particles cyber = c.particles[SceneConfig.ParticleKind.CYBER.ordinal()];
                cyber.density = 12;
                cyber.size = 75;
                cyber.speed = 70;
                c.cyberColor = 0;
                c.cyberLength = 65;
            }
            case HIGHWAY -> {
                layout.set(cityray ? 598 : 660, cityray ? 263 : 255, 97);
                SceneConfig.Particles rain = c.particles[SceneConfig.ParticleKind.RAIN.ordinal()];
                rain.density = 18;
                rain.size = 85;
                rain.speed = 90;
            }
            case SPORT -> {
                layout.set(cityray ? 589 : 672, cityray ? 248 : 254, 104);
                SceneConfig.Particles sparks = c.particles[SceneConfig.ParticleKind.SPARKS.ordinal()];
                sparks.density = 10;
                sparks.size = sparks.speed = 100;
            }
            case NIGHT -> {
                layout.set(cityray ? 592 : 656, cityray ? 260 : 253, 91);
                SceneConfig.Particles stars = c.particles[SceneConfig.ParticleKind.STARS.ordinal()];
                stars.density = 12;
                stars.size = 85;
                stars.speed = 50;
            }
            case PERSONAL -> throw new IllegalStateException("У личного профиля нет пресета");
        }
        c.speedLayout.copyFrom(layout);
        c.background.copyFrom(new SceneConfig.Layer(SceneConfig.Kind.BACKGROUND, c.vehicle));
        c.androidMask = 0;
        if (!cityray && !Vehicle.cityray(Vehicle.detect())) {
            c.background.enabled = true;
            if (base.androidMask == SceneConfig.ANDROID_BACKGROUND && base.background.display == 2) {
                c.background.z = base.background.z;
            }
            c.fill = Backgrounds.ASSET + wallpaper + ".webp";
            c.androidMask = SceneConfig.ANDROID_BACKGROUND;
        }
        c.prepareBackground();
        return c;
    }

    boolean select(SharedPreferences prefs) {
        AppearanceProfile previous = current(prefs);
        if (previous == this) return true;
        String saved = prefs.getString(PREFIX + name(), null);
        SettingsBackup target = saved == null ? null : SettingsBackup.parse(saved);
        if (saved != null && target == null) return false;
        SharedPreferences.Editor edit = prefs.edit();
        edit.putString(PREFIX + previous.name(), SettingsBackup.snapshot(prefs, "", true));
        if (target != null) {
            target.restore(prefs, edit, true);
        } else if (this != PERSONAL) {
            writePreset(prefs, edit);
        }
        edit.remove(PREFIX + name()).putString(SELECTED, name()).apply();
        return true;
    }

    void resetPreset(SharedPreferences prefs) {
        if (this == PERSONAL || current(prefs) != this) return;
        // При пересоздании редактора initialize() сохранит сцену с текущими полями информации.
        SharedPreferences.Editor edit = prefs.edit().remove(sceneKey());
        writePreset(prefs, edit);
        edit.apply();
    }

    private void writePreset(SharedPreferences prefs, SharedPreferences.Editor edit) {
        SceneConfig c = defaults(new SceneConfig());
        c.rpmLayout.save(edit, "rpm");
        c.speedLayout.save(edit, "speed");
        edit.putBoolean("rpmGauge", true).putBoolean("urbanScale", c.urbanScale)
                .putInt("gaugeStyle", style).putInt("gaugeTheme", theme)
                .putInt(Vehicle.cityray(c.vehicle) ? "cityMaskShape" : "atlasMaskShape", c.maskShape)
                .putBoolean("grid", false).putString("alpha", "255")
                .putBoolean("shadeEnabled", false).putBoolean("fogEnabled", false)
                .putBoolean("snowEnabled", false).putBoolean("firefliesEnabled", false);
        for (SceneConfig.ParticleKind kind : SceneConfig.ParticleKind.values()) {
            SceneConfig.Particles effect = c.particles[kind.ordinal()];
            edit.putBoolean(kind.key + "Enabled", effect.density > 0);
            if (effect.density > 0) {
                edit.putInt(kind.key, effect.density).putInt(kind.key + "Size", effect.size)
                        .putInt(kind.key + "Speed", effect.speed);
            }
        }
        if (this == CITY) edit.putInt("cyberColor", c.cyberColor).putInt("cyberLength", c.cyberLength);
        edit.putBoolean("background.enabled", !c.effectsOnly);
        if (!c.effectsOnly) {
            String z = "2".equals(prefs.getString("background.display", "2"))
                    ? prefs.getString("background.z", "0") : "0";
            edit.putString("fill", c.fill)
                    .putString("background.display", "2")
                    .putString("background.z", z).putString("background.x", "0")
                    .putString("background.y", "0").putString("background.w", "1920")
                    .putString("background.h", "532");
        }
    }
}
