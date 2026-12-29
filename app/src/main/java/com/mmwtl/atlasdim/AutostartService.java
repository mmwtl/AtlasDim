package com.mmwtl.atlasdim;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;

/**
 * Резервный автозапуск через спецвозможности (идея — AutoApplyAccessibilityService
 * AtlasCodecFix): на Ситирее (G426_J1) BOOT_COMPLETED до приложения доходит не всегда,
 * а включённый сервис спецвозможностей система поднимает сама после загрузки и держит.
 * Окна не читает и жестов не делает — только возвращает применённую композицию, если
 * её сервис не идёт: при подключении, при включении экрана и при смене окон.
 */
public final class AutostartService extends AccessibilityService {
    /** Проверка дешёвая, но смена окон бывает часто — не чаще раза в 10 с. */
    private static final long CHECK_MS = 10_000;
    private static final String KEY_WAS_ENABLED = "autostart_was_enabled";

    private long checkedAt;
    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            ensureScene();
        }
    };

    /** Включён ли сервис пользователем в спецвозможностях. */
    static boolean enabled(Context context) {
        String list = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (list == null) {
            return false;
        }
        ComponentName self = new ComponentName(context, AutostartService.class);
        TextUtils.SimpleStringSplitter split = new TextUtils.SimpleStringSplitter(':');
        split.setString(list);
        for (String item : split) {
            if (self.equals(ComponentName.unflattenFromString(item))) {
                SceneService.prefs(context).edit().putBoolean(KEY_WAS_ENABLED, true).apply();
                return true;
            }
        }
        return false;
    }

    /** Подключена ли служба прямо сейчас (после force-stop / pm disable-user галка может остаться, но служба отвязана). */
    static boolean isActive(Context context) {
        AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
        if (manager == null) {
            return false;
        }
        String id = new ComponentName(context, AutostartService.class).flattenToShortString();
        for (AccessibilityServiceInfo info : manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (id.equals(info.getId())) {
                SceneService.prefs(context).edit().putBoolean(KEY_WAS_ENABLED, true).apply();
                return true;
            }
        }
        return false;
    }

    /** Включал ли пользователь надёжный автозапуск ранее (до сброса системой/сервисным режимом). */
    static boolean wasEnabled(Context context) {
        return SceneService.prefs(context).getBoolean(KEY_WAS_ENABLED, false);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        BinaryBootJob.schedule(this);
        SceneService.prefs(this).edit().putBoolean(KEY_WAS_ENABLED, true).apply();
        registerReceiver(screenOn, new IntentFilter(Intent.ACTION_SCREEN_ON));
        ensureScene();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        if (SystemClock.elapsedRealtime() - checkedAt >= CHECK_MS) {
            ensureScene();
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        try {
            unregisterReceiver(screenOn);
        } catch (IllegalArgumentException ignored) {
            // Сервис не успел подключиться.
        }
        super.onDestroy();
    }

    /** Как BootReceiver: композиция включена, возврат после загрузки не выключен, сервис не идёт. */
    private void ensureScene() {
        checkedAt = SystemClock.elapsedRealtime();
        if (SceneService.isActive(this) && !SceneService.isRunning()
                && SceneService.prefs(this).getBoolean(SceneService.KEY_BOOT, true)) {
            SceneService.start(this);
        }
    }
}
