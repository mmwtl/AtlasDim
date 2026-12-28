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
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.widget.RemoteViews;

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
        if (command == null || !SceneService.isActive(context)) {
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
        int width = Math.max(100, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, compact ? 200 : 420));
        int height = Math.max(80, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 130));
        int radius = options.getInt(THEME + "card_radius_dp", 20);
        RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.profile_widget);
        Bitmap panel = Bitmap.createBitmap(Math.min(800, width), Math.min(400, height), Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(surface);
        paint.setAlpha(Math.max(0, Math.min(100, opacity)) * 255 / 100);
        new Canvas(panel).drawRoundRect(0, 0, panel.getWidth(), panel.getHeight(), radius, radius, paint);
        view.setImageViewBitmap(R.id.panel, panel);
        String title = current == null ? "Atlas Dim" : (compact ? "" : "Atlas Dim · ") + current.label(context);
        view.setTextViewText(R.id.active_profile, title);
        view.setTextColor(R.id.active_profile, options.getInt(THEME + "color_text_primary", Ui.TEXT));
        view.setOnClickPendingIntent(R.id.open_dim, click(context, null));
        boolean auto = DriveProfiles.enabled(prefs), manual = auto && DriveProfiles.manual(prefs);
        DriveMode mode = DriveProfiles.current();
        String hint = !active ? "Открыть Atlas Dim" : manual ? "До смены режима"
                : !auto ? "Вручную" : mode == null ? "Ждём режим" : mode.label;
        view.setTextViewText(R.id.mode_hint, hint);
        view.setTextColor(R.id.mode_hint, options.getInt(THEME + "color_text_secondary", Ui.TEXT_SECONDARY));
        String resume = compact ? "↻ Авто" : "↻ Вернуть авто";
        view.setTextViewText(R.id.automatic, manual ? resume : auto ? "✓ Авто" : "Авто");
        view.setTextColor(R.id.automatic, auto && !manual ? accent
                : options.getInt(THEME + "color_text_primary", Ui.TEXT));
        view.setOnClickPendingIntent(R.id.automatic, click(context, "auto"));
        view.removeAllViews(R.id.profile_buttons);
        if (compact) {
            int color = options.getInt(THEME + "color_surface_raised", Ui.SURFACE_RAISED);
            int text = options.getInt(THEME + "color_text_primary", Ui.TEXT);
            tile(context, view, "‹", "prev", null, false, color, text);
            tile(context, view, "›", "next", null, false, color, text);
        } else {
            for (AppearanceProfile profile : AppearanceProfile.values()) {
                tile(context, view, profile.label(context), profile.name(), profile.image(prefs),
                        profile == current, accent, Color.WHITE);
            }
        }
        return view;
    }

    private static void tile(Context context, RemoteViews parent, String label, String action,
            String fill, boolean selected, int color, int text) {
        RemoteViews tile = new RemoteViews(context.getPackageName(), R.layout.profile_tile);
        Bitmap bitmap = Bitmap.createBitmap(200, 124, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setColor(fill == null ? color : 0xff14253a);
        canvas.drawRoundRect(0, 0, 200, 124, 19, 19, paint);
        if (fill == null) {
            tile.setTextViewTextSize(R.id.name, android.util.TypedValue.COMPLEX_UNIT_SP, 28);
            tile.setContentDescription(R.id.tile, action.equals("prev") ? "Предыдущий профиль" : "Следующий профиль");
        } else {
            if (Backgrounds.isImage(fill)) {
                Bitmap image = Backgrounds.thumbnail(fill, 200);
                if (image != null) {
                    paint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN));
                    canvas.drawBitmap(image, Backgrounds.cover(image.getWidth(), image.getHeight(), 200, 124),
                            new Rect(0, 0, 200, 124), paint);
                    paint.setXfermode(null);
                }
            }
            paint.setColor(0x60000000);
            canvas.drawRoundRect(0, 0, 200, 124, 19, 19, paint);
            if (selected) {
                paint.setColor(color);
                paint.setStrokeWidth(6);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawRoundRect(3, 3, 197, 121, 17, 17, paint);
            }
        }
        tile.setImageViewBitmap(R.id.wallpaper, bitmap);
        tile.setTextViewText(R.id.name, label);
        tile.setTextColor(R.id.name, text);
        tile.setOnClickPendingIntent(R.id.tile, click(context, action));
        parent.addView(R.id.profile_buttons, tile);
    }
}
