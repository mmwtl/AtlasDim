package com.mmwtl.atlasdim;

import android.content.SharedPreferences;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/** Коды ECarX IDriveMode и компактные PA-коды моста, как в AtlasLauncher TelemetryHub. */
enum DriveMode {
    ECO("Эко", 1, 16), COMFORT("Комфорт", 2), SPORT("Спорт", 3),
    INDIVIDUAL("Индивидуальный", 64), OFFROAD("Внедорожный", 19),
    SMART("Интеллектуальный", 22), SPORT_PLUS("Спорт+", 21), ELECTRIC("Электро", 6),
    HYBRID("Гибрид", 7), POWER("Мощность", 8), SNOW("Снег", 9),
    SAND("Песок", 13), MUD("Грязь", 10), ROCK("Камни", 11),
    XC("XC", 4), DESCENT("Спуск", 5), PHEV("PHEV", 12), AWD("AWD", 14),
    ECONOMY("Экономия", 15), NORMAL("Обычный", 17), EAWD("eAWD", 18), ECO_PLUS("Эко+", 20);

    static final int PROPERTY = 0x22010100;
    /** Глобальная зона ECarX AdaptAPI и GInputBridge (как AREA_GLOBAL в AtlasLauncher TelemetryHub). */
    static final int AREA = Integer.MIN_VALUE;
    private static final DriveMode[] PA = {ECO, COMFORT, SPORT, INDIVIDUAL, OFFROAD, SMART, SPORT_PLUS,
            ELECTRIC, HYBRID, POWER, SNOW, SAND, MUD, ROCK};
    final String label;
    private final int[] codes;

    DriveMode(String label, int... codes) {
        this.label = label;
        this.codes = codes;
    }

    static DriveMode decode(int raw) {
        if (raw >= 1 && raw <= PA.length) return PA[raw - 1];
        for (DriveMode mode : values()) {
            for (int code : mode.codes) if (raw == PROPERTY + code) return mode;
        }
        return null;
    }

    static String key(String suffix) {
        return AppearanceProfile.PREFIX + Vehicle.current() + "." + suffix;
    }

    void received(SharedPreferences prefs) {
        String last = prefs.getString(key("last"), "");
        // Повтор кода, в том числе после пропажи сигнала, не отменяет ручной выбор.
        if (name().equals(last)) return;
        SharedPreferences.Editor edit = prefs.edit().putString(key("last"), name());
        if (!last.isEmpty()) edit.remove(key("manual"));
        edit.apply();
    }

    AppearanceProfile assigned(SharedPreferences prefs) {
        String fallback = switch (this) {
            case ECO, COMFORT -> AppearanceProfile.CITY.name();
            case SPORT, SPORT_PLUS -> AppearanceProfile.SPORT.name();
            default -> "";
        };
        return AppearanceProfile.find(prefs.getString(key(name()), fallback));
    }

    static EnumSet<DriveMode> known(SharedPreferences prefs) {
        Set<String> names = prefs.getStringSet(key("known"), java.util.Collections.emptySet());
        EnumSet<DriveMode> result = EnumSet.noneOf(DriveMode.class);
        for (DriveMode mode : values()) if (names.contains(mode.name())) result.add(mode);
        return result;
    }

    static void remember(SharedPreferences prefs, EnumSet<DriveMode> modes) {
        Set<String> names = new HashSet<>();
        for (DriveMode mode : modes) names.add(mode.name());
        prefs.edit().putStringSet(key("known"), names).apply();
    }
}
