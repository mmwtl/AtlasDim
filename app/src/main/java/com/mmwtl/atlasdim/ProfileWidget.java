package com.mmwtl.atlasdim;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;

/** Два размера стандартного AppWidget. Цвета из AppWidgetOptions AtlasLauncher ThemeProvider. */
public class ProfileWidget extends AppWidgetProvider {
    public static final class Compact extends ProfileWidget { }

    private static final String ACTION = "com.mmwtl.atlasdim.PROFILE.";
    private static final String THEME = "atlas_theme_";
    private static boolean queued;

    static void refresh(Context context) {
        if (queued) return;
        queued = true;
        Context app = context.getApplicationContext();
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            queued = false;
            refreshAll(app);
        });
    }

    private static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        for (Class<?> type : new Class<?>[] {ProfileWidget.class, Compact.class}) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, type));
            for (int id : ids) {
                manager.updateAppWidget(id, views(context, manager.getAppWidgetOptions(id), type == Compact.class));
            }
        }
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        Vehicle.init(context);
        for (int id : ids) {
            manager.updateAppWidget(id, views(context, manager.getAppWidgetOptions(id), this instanceof Compact));
        }
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        Vehicle.init(context);
        manager.updateAppWidget(id, views(context, options, this instanceof Compact));
    }

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null || !action.startsWith(ACTION)) {
            super.onReceive(context, intent);
            return;
        }
        Vehicle.init(context);
        if (!SceneService.isActive(context)) {
            Toast.makeText(context, R.string.widget_off, Toast.LENGTH_SHORT).show();
            refresh(context);
            return;
        }
        SharedPreferences prefs = SceneService.prefs(context);
        String command = action.substring(ACTION.length());
        if ("auto".equals(command)) {
            DriveProfiles.automatic(context, !DriveProfiles.enabled(prefs) || DriveProfiles.manual(prefs));
            return;
        }
        AppearanceProfile target = AppearanceProfile.find(command);
        if ("prev".equals(command) || "next".equals(command)) {
            AppearanceProfile current = DriveProfiles.applied(prefs);
            if (current == null) current = AppearanceProfile.current(prefs);
            AppearanceProfile[] all = AppearanceProfile.values();
            int step = "prev".equals(command) ? -1 : 1;
            target = all[(current.ordinal() + step + all.length) % all.length];
        }
        if (target != null) DriveProfiles.activate(context, target, true);
    }

    private static PendingIntent click(Context context, String command) {
        // Даже если лаунчер ещё показывает выключенный виджет, команды не открывают Activity.
        if (command == null) {
            return PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE);
        }
        return PendingIntent.getBroadcast(context, 0,
                new Intent(context, ProfileWidget.class).setAction(ACTION + command), PendingIntent.FLAG_IMMUTABLE);
    }

    static RemoteViews views(Context context, Bundle options, boolean compact) {
        Backgrounds.init(context);
        SharedPreferences prefs = SceneService.prefs(context);
        boolean active = SceneService.isActive(context);
        AppearanceProfile current = active ? DriveProfiles.applied(prefs) : null;
        int accent = options.getInt(THEME + "color_accent", 0xff9adbea);
        int surface = options.getInt(THEME + "color_surface", 0xff1a2028);
        int opacity = options.getInt(THEME + "effective_opacity", 96);
        int width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
        int height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        if (width <= 0) width = compact ? 200 : 420;
        if (height <= 0) height = 130;
        int radius = options.getInt(THEME + "card_radius_dp", 20);
        RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.profile_widget);
        Bitmap panel = Bitmap.createBitmap(Math.min(800, width), Math.min(400, height), Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(surface);
        paint.setAlpha(Math.max(0, Math.min(100, opacity)) * 255 / 100);
        new Canvas(panel).drawRoundRect(0, 0, panel.getWidth(), panel.getHeight(), radius, radius, paint);
        view.setImageViewBitmap(R.id.panel, panel);
        ProfileArt art = new ProfileArt(accent);
        int primary = options.getInt(THEME + "color_text_primary", Ui.TEXT);
        int secondary = options.getInt(THEME + "color_text_secondary", Ui.TEXT_SECONDARY);
        int raised = options.getInt(THEME + "color_surface_raised", Ui.SURFACE_RAISED);
        boolean auto = DriveProfiles.enabled(prefs);
        boolean manual = auto && DriveProfiles.manual(prefs);
        DriveMode mode = DriveProfiles.current();
        String appName = context.getString(R.string.app_name);
        String hint = !active ? "Выключено" : manual ? "До смены режима"
                : !auto ? "Вручную" : mode == null ? "Ждём режим" : mode.label;
        String title = current == null ? appName : current.label(context);
        if (compact) {
            title = !active || title.equals(hint) ? appName : manual ? "Вручную" : hint;
        } else if (title.equals(hint)) {
            title = appName;
        }
        view.setImageViewBitmap(R.id.gauge, art.gauge(primary));
        view.setViewVisibility(R.id.gauge, compact && width < 220 ? View.GONE : View.VISIBLE);
        view.setTextViewText(R.id.active_profile, title);
        view.setTextViewTextSize(R.id.active_profile, TypedValue.COMPLEX_UNIT_SP, compact ? 14 : 18);
        view.setTextColor(R.id.active_profile, primary);
        view.setTextViewText(R.id.mode_hint, !compact && (width >= 420 || title.length() < 13) ? "   ·   " + hint : "");
        view.setTextColor(R.id.mode_hint, secondary);
        view.setOnClickPendingIntent(R.id.open_dim, click(context, null));
        boolean following = active && auto && !manual;
        int content = following ? ProfileArt.contrast(accent) : primary;
        view.setImageViewBitmap(R.id.auto_chip, art.automatic(following, raised, content));
        view.setTextColor(R.id.auto_label, content);
        String action = manual ? "Вернуть авто"
                : auto ? "Отключить автопереключение" : "Включить автопереключение";
        view.setContentDescription(R.id.automatic, active ? action : context.getString(R.string.widget_off));
        view.setOnClickPendingIntent(R.id.automatic, click(context, "auto"));
        view.removeAllViews(R.id.profile_buttons);
        int h = Math.max(50, Math.min(180, height - 62));
        if (compact) {
            AppearanceProfile shown = current == null ? AppearanceProfile.current(prefs) : current;
            int w = Math.max(135, Math.min(420, width - 18));
            view.setViewVisibility(R.id.panorama, View.VISIBLE);
            view.setImageViewBitmap(R.id.panorama, art.scene(shown, shown.image(prefs), w, h, active, true));
            view.setViewVisibility(R.id.compact_title, View.VISIBLE);
            view.setTextViewText(R.id.compact_title, shown.label(context));
            view.setTextViewTextSize(R.id.compact_title, TypedValue.COMPLEX_UNIT_SP, w < 185 ? 17 : 20);
            arrow(context, view, "prev", R.string.widget_prev);
            arrow(context, view, "next", R.string.widget_next);
        } else {
            int w = Math.max(48, Math.min(180, (width - 18) / AppearanceProfile.values().length - 6));
            for (AppearanceProfile profile : AppearanceProfile.values()) {
                boolean selected = profile == current;
                RemoteViews tile = new RemoteViews(context.getPackageName(), R.layout.profile_tile);
                tile.setImageViewBitmap(R.id.wallpaper, art.scene(profile, profile.image(prefs), w, h, selected, false));
                String label = profile.label(context);
                tile.setTextViewText(R.id.name, label);
                tile.setTextViewTextSize(R.id.name, TypedValue.COMPLEX_UNIT_SP, w < 70 ? 12 : w < 90 ? 14 : 16);
                int pad = Ui.dp(context, w < 70 ? 6 : w < 90 ? 8 : 10);
                tile.setViewPadding(R.id.name, pad, 0, pad / 2, pad);
                tile.setContentDescription(R.id.tile, context.getString(selected
                        ? R.string.widget_selected : R.string.widget_select, label));
                tile.setOnClickPendingIntent(R.id.tile, click(context, profile.name()));
                view.addView(R.id.profile_buttons, tile);
            }
        }
        return view;
    }

    private static void arrow(Context context, RemoteViews parent, String action, int description) {
        RemoteViews arrow = new RemoteViews(context.getPackageName(), R.layout.profile_arrow);
        arrow.setContentDescription(R.id.arrow, context.getString(description));
        arrow.setOnClickPendingIntent(R.id.arrow, click(context, action));
        parent.addView(R.id.profile_buttons, arrow);
    }
}
