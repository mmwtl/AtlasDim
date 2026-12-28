package com.mmwtl.atlasdim;

import android.content.SharedPreferences;

/** Открытый профиль редактируется обычными полями. Снимок нужен только при уходе из него. */
enum AppearanceProfile {
    PERSONAL(R.string.profile_personal, null, 0, 0),
    CITY(R.string.profile_city, "launcher-night-city", ClusterGauge.ARC, ClusterGauge.THEME_BLUE),
    HIGHWAY(R.string.profile_highway, "launcher-mountain-road-bend", ClusterGauge.TAPERED, ClusterGauge.THEME_TITANIUM),
    SPORT(R.string.profile_sport, "launcher-red-carbon", ClusterGauge.CHEVRON, ClusterGauge.THEME_SPORT),
    NIGHT(R.string.profile_night, "launcher-graphite", ClusterGauge.CHRONO, ClusterGauge.THEME_ECO);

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
        String name = prefs.getString(SELECTED, "");
        for (AppearanceProfile profile : values()) if (profile.name().equals(name)) return profile;
        return PERSONAL;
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
            // Сохраняем раскладку полей и положение шкал при первом выборе.
            edit.putBoolean("rpmGauge", true).putBoolean("urbanScale", this == CITY)
                    .putBoolean("gaugeTrail", this != NIGHT).putBoolean("gaugeWelcome", this != NIGHT)
                    .putInt("gaugeStyle", style).putInt("gaugeTheme", theme)
                    .putBoolean("grid", false).putString("alpha", "255")
                    .putBoolean("shadeEnabled", false).putBoolean("fogEnabled", false)
                    .putBoolean("snowEnabled", false).putBoolean("firefliesEnabled", false);
            for (SceneConfig.ParticleKind kind : SceneConfig.ParticleKind.values()) {
                edit.putBoolean(kind.key + "Enabled", false);
            }
            if (this == NIGHT) edit.putBoolean("starsEnabled", true).putInt("stars", 12);
            if (!Vehicle.cityray(Vehicle.current()) && !Vehicle.cityray(Vehicle.detect())) {
                edit.putString("fill", Backgrounds.ASSET + wallpaper + ".webp")
                        .putBoolean("background.enabled", true).putString("background.display", "2")
                        .putString("background.z", "0").putString("background.x", "0")
                        .putString("background.y", "0").putString("background.w", "1920")
                        .putString("background.h", "532");
            }
        }
        edit.remove(PREFIX + name()).putString(SELECTED, name()).apply();
        return true;
    }
}
