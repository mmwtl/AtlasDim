package com.mmwtl.atlasdim;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Редактор композиции в оформлении Atlas: под заголовком закреплены вкладки «Фон / Шкалы / Эффекты /
 * Информация / Система» и предпросмотр с перетаскиванием, внизу — кнопки применения. На приборку
 * композицию выводит {@link SceneService}; Activity можно закрыть.
 */
public final class MainActivity extends ScaledActivity {
    /** Оранжевый акцент иконок Atlas: несохранённые на приборке правки. */
    private static final int PENDING = 0xFFE8793B;
    private static final int NUMBER = InputType.TYPE_CLASS_NUMBER;
    private static final int TEXT = InputType.TYPE_CLASS_TEXT;
    private static final int DECIMAL = InputType.TYPE_CLASS_NUMBER
            | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED;
    private int binarySlot;
    private TextView binaryFile;
    private View sceneActions;
    private TextView binaryStatus;
    private Switch binaryBoot;
    private final TextView[] slotButtons = new TextView[CustomBinary.SLOTS];
    private boolean binaryBusy;
    private BinaryLog binaryLog;
    private boolean started;
    private static final int PICK_IMAGE = 1;
    private static final int READ_IMAGES = 2;
    private static final int PICK_FONT = 3;
    private static final int READ_FONTS = 4;
    private static final int PICK_SETTINGS = 5;
    private static final int PICK_BINARY = 10;
    private static final int TAB_BACKGROUND = 0;
    private static final int TAB_INFO = 1;
    private static final int TAB_SYSTEM = 2;
    private static final int TAB_EFFECTS = 3;
    private static final int TAB_GAUGES = 4;
    private static final int TAB_QNX = 5;
    private static final int KEEP_REPORTS = 20;
    private static final String KEY_UNRESTRICTED = "unrestricted";
    private static final String KEY_DIRECT_CAR = "directCar";
    private static final String KEY_SEPARATE_INFORMATION = "separateInformation";
    private static final String STATE_DIRTY = "dirty";
    private static final int[] TAB_LABELS = {R.string.tab_background, R.string.tab_info, R.string.tab_system,
            R.string.background_effect, R.string.tab_gauges, R.string.tab_qnx};
    private boolean ready;
    private boolean syncing;
    private boolean dirty;
    private TextView profile;
    private ProfileDialog profileDialog;
    private SceneConfig previewConfig;
    private ScrollView scroll;
    private View stage;
    private ScenePreview preview;
    private TextView previewStatus;
    private String previewError;
    private TextView status;
    private TextView pill;
    private EditText host;
    private EditText password;
    private Switch boot;
    private TextView autostart;
    private Switch unrestricted;
    private Switch useGib;
    private TextView sensorSource;
    private Button diagButton;
    private TextView diagStatus;
    private LayerEditor background;
    private View commonInformationControls;
    private QnxPlacement informationPlacement;
    private Switch separateInformation;
    private final EnumMap<SceneConfig.Kind, LayerEditor> editors = new EnumMap<>(SceneConfig.Kind.class);
    private final EnumMap<SceneConfig.Kind, LinearLayout> infoPanels = new EnumMap<>(SceneConfig.Kind.class);
    private final EnumMap<SceneConfig.Kind, TextView> infoSelectors = new EnumMap<>(SceneConfig.Kind.class);
    private SceneConfig.Kind selectedField = SceneConfig.Kind.CLOCK;
    private final List<TextView> tabs = new ArrayList<>();
    private final List<View> panels = new ArrayList<>();
    private Switch seconds;
    private Switch plate;
    private FontPicker clockFont;
    private Switch grid;
    private int androidMask;
    private Button backgroundOutput;
    private Switch rpmGauge;
    private int maskShape;
    private Switch urbanScale;
    private GaugeEditor gaugeEditor;
    private int gaugeStyle;
    private int gaugeTheme;
    private SeekBar alpha;
    private Switch shadeEnabled;
    private SeekBar edgeShade;
    private SeekBar shadeWidth;
    private Switch snowfall;
    private Switch fireflyEffect;
    private final Switch[] particleSwitch = new Switch[SceneConfig.ParticleKind.values().length];
    private final SeekBar[] particleDensity = new SeekBar[particleSwitch.length];
    private final SeekBar[] particleSize = new SeekBar[particleSwitch.length];
    private final SeekBar[] particleSpeed = new SeekBar[particleSwitch.length];
    private int cyberColor;
    private SeekBar cyberLength;
    private Switch fogEnabled;
    private SeekBar fog;
    private SeekBar fogSpeed;
    private SeekBar fireflies;
    private SeekBar fireflySize;
    private SeekBar fireflySpeed;
    private SeekBar snow;
    private Switch shadeLeft;
    private Switch shadeRight;
    private Switch shadeTop;
    private Switch shadeBottom;
    private SeekBar snowSize;
    private SeekBar snowSpeed;
    private LinearLayout fills;
    private String fill;
    private Switch fuelLiters;
    private Switch fuelFree;
    private Switch fuelPlate;
    private FontPicker fuelFont;
    private EditText fuelLabelLiters;
    private EditText fuelLabelFree;
    private Switch fuelUnits;
    private EditText fuelDigits;
    private Switch fuelStacked;
    private EditText fuelGapH;
    private EditText fuelGapV;
    private EditText fuelMultiplier;
    private EditText fuelOffset;
    private Switch tempCabin;
    private Switch tempOutside;
    private Switch tempIcons;
    private Switch tempPlate;
    private FontPicker tempFont;
    private CarSensors sensors;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Vehicle.init(this); // До первой композиции: от модели зависят раскладка и шрифты.
        Backgrounds.init(this);
        ClusterFont.init(this);
        UserFonts.init(this);
        SharedPreferences prefs = prefs();
        SettingsBackup.migrateTelemetry(prefs);
        SettingsBackup.migrateInformation(prefs);
        boolean initialDirty = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_DIRTY, false)
                && SceneService.isActive(this);
        buildUi(initialDirty);
        Log.i("AtlasDim", "AtlasDim v" + version() + " started");
    }

    private void buildUi(boolean dirtyState) {
        ready = false;
        syncing = false;
        profileDialog = null;
        editors.clear();
        infoPanels.clear();
        infoSelectors.clear();
        tabs.clear();
        panels.clear();
        background = null;
        backgroundOutput = null;
        previewConfig = new SceneConfig();
        SharedPreferences prefs = prefs();
        fill = prefs.getString("fill", Backgrounds.ASSET + "c02-neon-horizon.webp");

        LinearLayout root = column();
        root.setBackgroundColor(Ui.BACKGROUND);
        root.addView(buildHeader());

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = column();
        content.setPadding(dp(24), dp(8), dp(24), dp(24));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        buildBackgroundTab(page(content));
        buildInfoTab(page(content));
        buildSystemTab(page(content));
        buildEffects(page(content), prefs);
        buildGauges(page(content), prefs);
        buildBinaryTab(page(content));
        sceneActions = buildActions();
        root.addView(sceneActions);
        setContentView(root);
        Ui.applySystemBarInsets(root);

        ready = true;
        rebuildFills();
        int legacyTab = prefs.getInt("tab", 0);
        SceneConfig.Kind initialField = legacyTab == 1 ? SceneConfig.Kind.FUEL
                : legacyTab == 2 ? SceneConfig.Kind.TEMP
                : legacyTab == 5 ? SceneConfig.Kind.GEAR : SceneConfig.Kind.CLOCK;
        String savedField = prefs.getString("infoField", initialField.id);
        for (SceneConfig.Kind kind : infoPanels.keySet()) {
            if (kind.id.equals(savedField)) {
                selectedField = kind;
                break;
            }
        }
        paintInfoSelection();
        showTab(prefs.getInt("mainTab", legacyTab == 3 ? TAB_BACKGROUND
                : legacyTab == 4 ? TAB_SYSTEM : TAB_INFO));
        refreshPreview();
        if (previewError == null) AppearanceProfile.current(prefs).initialize(prefs, previewConfig);
        dirty = dirtyState;
        setPill(getString(dirty ? R.string.pill_dirty : R.string.pill_idle),
                dirty ? PENDING : Ui.TEXT_SECONDARY);
    }

    private void paintAutostart() {
        if (AutostartService.isActive(this)) {
            autostart.setText(R.string.autostart_on);
        } else if (AutostartService.enabled(this) || AutostartService.wasEnabled(this)) {
            autostart.setText(R.string.autostart_lost);
        } else {
            autostart.setText(R.string.autostart_hint);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_DIRTY, dirty);
    }

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        watchLog();
        // Окна живут в сервисе; Activity только показывает его состояние.
        SceneService.setListener(this::onSceneState);
        // Пользователь мог только что вернуться из спецвозможностей или сервисного режима.
        paintAutostart();
        if (SceneService.isActive(this) && !SceneService.isRunning()
                && SceneService.prefs(this).getBoolean(SceneService.KEY_BOOT, true)) {
            SceneService.start(this);
        }
        startSensors();
    }

    /** Датчики для предпросмотра — в режиме, выбранном переключателем. */
    private void startSensors() {
        if (sensors != null) {
            sensors.stop();
        }
        sensors = new CarSensors(this, !useGib.isChecked());
        sensors.start();
        paintSensorSource();
    }

    private void paintSensorSource() {
        CarSensors.Source source = CarSensors.source();
        sensorSource.setText(source == CarSensors.Source.DIRECT ? R.string.direct_car_on
                : source == CarSensors.Source.DIRECT_MISSING ? R.string.direct_car_missing
                : R.string.direct_car_bridge);
    }

    @Override
    protected void onStop() {
        SceneService.setListener(null);
        sensors.stop();
        if (profileDialog != null) {
            profileDialog.dismiss();
            profileDialog = null;
        }
        started = false;
        watchLog();
        super.onStop();
    }

    // ---- Разметка ----

    /** Заголовок, вкладки и предпросмотр — закреплены над прокручиваемыми настройками. */
    private View buildHeader() {
        LinearLayout header = column();
        header.setPadding(dp(24), dp(16), dp(24), dp(12));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setBaselineAligned(false);
        titleRow.addView(Ui.heading(this, R.string.app_name, 24));
        TextView versionView = Ui.text(this, version() + " (" + BuildConfig.VERSION_CODE + ")", 12,
                Ui.TEXT_SECONDARY);
        versionView.setSingleLine();
        versionView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        versionView.setPadding(dp(8), dp(6), dp(8), 0);
        titleRow.addView(versionView, new LinearLayout.LayoutParams(0, -2, 1));
        profile = Ui.segment(this, "");
        profile.setPadding(dp(12), dp(10), dp(12), dp(10));
        profile.setMaxWidth(dp(240));
        profile.setEllipsize(android.text.TextUtils.TruncateAt.END);
        android.graphics.drawable.GradientDrawable profileBg = Ui.rounded(Ui.SURFACE_RAISED, dp(8));
        profileBg.setStroke(dp(1), 0x667893A0);
        profile.setBackground(profileBg);
        updateProfileLabel();
        profile.setOnClickListener(v -> chooseProfile());
        LinearLayout.LayoutParams profileParams = new LinearLayout.LayoutParams(-2, -2);
        profileParams.rightMargin = dp(10);
        titleRow.addView(profile, profileParams);
        pill = Ui.text(this, "", 13, Ui.TEXT);
        pill.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        pill.setPadding(dp(12), dp(6), dp(12), dp(6));
        titleRow.addView(pill);
        ImageView donate = new ImageView(this);
        donate.setImageResource(R.drawable.ic_heart);
        donate.setColorFilter(Ui.ACCENT);
        donate.setPadding(dp(8), dp(8), dp(8), dp(8));
        donate.setBackground(Ui.rounded(Ui.SURFACE, dp(8)));
        donate.setContentDescription(getString(R.string.donate_title));
        donate.setOnClickListener(v -> DonateDialog.show(this));
        LinearLayout.LayoutParams heart = new LinearLayout.LayoutParams(dp(40), dp(40));
        heart.leftMargin = dp(12);
        titleRow.addView(donate, heart);
        header.addView(titleRow);

        LinearLayout tabBar = new LinearLayout(this);
        for (int i = 0; i < TAB_LABELS.length; i++) {
            int index = i;
            TextView tab = Ui.segment(this, TAB_LABELS[i]);
            tab.setTextSize(15);
            tab.setOnClickListener(v -> showTab(index));
            if (index == TAB_BACKGROUND && (SceneConfig.singleLayer(Vehicle.current())
                    || Vehicle.cityray(Vehicle.detect()))) {
                tab.setEnabled(false);
                tab.setAlpha(0.45f);
            }
            tabs.add(tab);
        }
        // Сохраняем прежние номера вкладок в mainTab.
        for (int index : new int[] {TAB_BACKGROUND, TAB_GAUGES, TAB_EFFECTS, TAB_INFO, TAB_SYSTEM, TAB_QNX}) {
            Ui.addSegment(tabBar, tabs.get(index));
        }
        Ui.topMargin(tabBar, 12);
        header.addView(tabBar);
        header.addView(buildStage());
        return header;
    }

    /** Предпросмотр: окна выбираются и двигаются пальцем, угол — размер. */
    void updateProfileLabel() {
        String prefix = getString(R.string.profile_button) + " ";
        String name = AppearanceProfile.current(prefs()).label(this);
        android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder(prefix)
                .append(name).append("  ▾");
        text.setSpan(new android.text.style.ForegroundColorSpan(0xFF9EB3BE), 0, prefix.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), prefix.length(),
                prefix.length() + name.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new android.text.style.ForegroundColorSpan(0xFF9EB3BE),
                prefix.length() + name.length(), text.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        profile.setText(text);
        profile.setContentDescription(getString(R.string.profile_title) + " · " + name);
    }

    void profileChanged() {
        binaryLog.watch(false, "", "");
        buildUi(SceneService.isActive(this));
        SceneService.setListener(this::onSceneState);
        paintAutostart();
        paintSensorSource();
        Toast.makeText(this, R.string.profile_hint, Toast.LENGTH_SHORT).show();
    }

    private void chooseProfile() {
        if (previewError != null) {
            Toast.makeText(this, previewError, Toast.LENGTH_LONG).show();
            return;
        }
        saveConfig();
        profileDialog = new ProfileDialog(this, previewConfig);
        profileDialog.show();
    }

    private View buildStage() {
        LinearLayout box = column();
        Ui.topMargin(box, 12);
        box.addView(Ui.text(this, R.string.preview_title, 13, Ui.TEXT_SECONDARY));
        preview = new ScenePreview(this);
        box.addView(rounded(preview), margin(8));
        previewStatus = Ui.text(this, "", 13, Ui.TEXT_SECONDARY);
        previewStatus.setLineSpacing(0, 1.1f);
        box.addView(previewStatus, margin(6));
        preview.setEditListener(new ScenePreview.EditListener() {
            @Override public void onSelect(SceneConfig.Kind kind) {
                if (kind == SceneConfig.Kind.BACKGROUND) {
                    if (!tabs.get(TAB_EFFECTS).isSelected()) showTab(TAB_BACKGROUND);
                } else {
                    selectField(kind);
                    showTab(TAB_INFO);
                }
            }

            @Override public void onGauge(boolean speed, GaugeLayout layout, boolean done) {
                gaugeEditor.change(speed, layout, done);
            }

            @Override public void onMoved(SceneConfig.Layer layer, boolean done) {
                editors.get(layer.kind).setGeometry(layer);
            }
        });
        stage = box;
        return box;
    }

    private void buildInfoTab(LinearLayout page) {
        LinearLayout fields = card(page, R.string.info_fields);
        addFieldSelectors(fields, SceneConfig.Kind.CLOCK, SceneConfig.Kind.FUEL, SceneConfig.Kind.TEMP);
        addFieldSelectors(fields, SceneConfig.TELEMETRY);
        buildClockTab(infoPanel(page, SceneConfig.Kind.CLOCK));
        buildFuelTab(infoPanel(page, SceneConfig.Kind.FUEL));
        buildTempTab(infoPanel(page, SceneConfig.Kind.TEMP));
        for (SceneConfig.Kind kind : SceneConfig.TELEMETRY) {
            new LayerEditor(infoPanel(page, kind), previewConfig.layer(kind));
        }
    }

    private void addFieldSelectors(LinearLayout parent, SceneConfig.Kind... kinds) {
        LinearLayout row = new LinearLayout(this);
        for (SceneConfig.Kind kind : kinds) {
            TextView selector = Ui.segment(this, kind.label);
            selector.setOnClickListener(v -> selectField(kind));
            Ui.addSegment(row, selector);
            infoSelectors.put(kind, selector);
        }
        parent.addView(row, margin(8));
    }

    private LinearLayout infoPanel(LinearLayout page, SceneConfig.Kind kind) {
        LinearLayout panel = column();
        page.addView(panel);
        infoPanels.put(kind, panel);
        return panel;
    }

    private void buildClockTab(LinearLayout page) {
        SharedPreferences prefs = prefs();
        new LayerEditor(page, previewConfig.clock);
        LinearLayout look = card(page, R.string.clock_look_title);
        seconds = toggle(look, R.string.clock_seconds, prefs.getBoolean("seconds", false));
        plate = toggle(look, R.string.digits_plate, prefs.getBoolean("plate", false));
        clockFont = new FontPicker(look, prefs.getInt("clockFont", ClusterFont.SYSTEM),
                prefs.getString("clockFontFile", ""));
    }

    private void buildFuelTab(LinearLayout page) {
        SharedPreferences prefs = prefs();
        new LayerEditor(page, previewConfig.fuel);
        LinearLayout shown = card(page, R.string.fuel_shown_title);
        fuelLiters = toggle(shown, R.string.fuel_liters, prefs.getBoolean("fuel.liters", true));
        fuelFree = toggle(shown, R.string.fuel_free, prefs.getBoolean("fuel.free", true));
        fuelStacked = toggle(shown, R.string.fuel_stacked, prefs.getBoolean("fuel.stacked", false));
        fuelUnits = toggle(shown, R.string.fuel_units, prefs.getBoolean("fuel.units", true));
        fuelPlate = toggle(shown, R.string.digits_plate, prefs.getBoolean("fuel.plate", false));
        fuelFont = new FontPicker(shown, prefs.getInt("fuel.font", ClusterFont.SYSTEM),
                prefs.getString("fuel.fontFile", ""));
        LinearLayout digitsRow = new LinearLayout(this);
        fuelDigits = formulaCell(digitsRow, R.string.fuel_digits,
                prefs.getString("fuel.digits", "0"), NUMBER);
        shown.addView(digitsRow, margin(10));

        shown.addView(label(R.string.fuel_labels));
        LinearLayout labels = new LinearLayout(this);
        fuelLabelLiters = formulaCell(labels, R.string.fuel_liters,
                prefs.getString("fuel.labelLiters", SceneConfig.FUEL_LABEL_LITERS), TEXT);
        fuelLabelFree = formulaCell(labels, R.string.fuel_free,
                prefs.getString("fuel.labelFree", SceneConfig.FUEL_LABEL_FREE), TEXT);
        shown.addView(labels, margin(6));
        shown.addView(hint(R.string.fuel_labels_hint));

        // Разбежка только для выбранной раскладки: в строку или друг над другом.
        shown.addView(label(R.string.fuel_gap));
        LinearLayout gapRow = new LinearLayout(this);
        fuelGapH = formulaCell(gapRow, R.string.fuel_gap_h,
                prefs.getString("fuel.gapH", String.valueOf(SceneConfig.FUEL_GAP_H)), NUMBER);
        shown.addView(gapRow, margin(6));
        LinearLayout gapColumn = new LinearLayout(this);
        fuelGapV = formulaCell(gapColumn, R.string.fuel_gap_v,
                prefs.getString("fuel.gapV", String.valueOf(SceneConfig.FUEL_GAP_V)), NUMBER);
        shown.addView(gapColumn, margin(6));
        TextView gapHint = hint("");
        shown.addView(gapHint);
        Runnable layout = () -> {
            boolean stacked = fuelStacked.isChecked();
            gapRow.setVisibility(stacked ? View.GONE : View.VISIBLE);
            gapColumn.setVisibility(stacked ? View.VISIBLE : View.GONE);
            gapHint.setText(stacked ? R.string.fuel_gap_v_hint : R.string.fuel_gap_h_hint);
        };
        layout.run();
        fuelStacked.setOnCheckedChangeListener((v, value) -> {
            layout.run();
            refreshPreview();
        });

        LinearLayout formula = card(page, R.string.fuel_formula_title);
        formula.addView(hint(R.string.fuel_formula_summary));
        LinearLayout cells = new LinearLayout(this);
        fuelMultiplier = formulaCell(cells, R.string.fuel_multiplier,
                prefs.getString("fuel.multiplier", Fuel.format(Fuel.MULTIPLIER)), DECIMAL);
        fuelOffset = formulaCell(cells, R.string.fuel_offset,
                prefs.getString("fuel.offset", Fuel.format(Fuel.OFFSET)), DECIMAL);
        formula.addView(cells, margin(10));
        formula.addView(hint(R.string.fuel_formula_hint));
    }

    private void buildTempTab(LinearLayout page) {
        SharedPreferences prefs = prefs();
        new LayerEditor(page, previewConfig.temp);
        LinearLayout shown = card(page, R.string.fuel_shown_title);
        tempCabin = toggle(shown, R.string.temp_cabin, prefs.getBoolean("temp.cabin", true));
        tempOutside = toggle(shown, R.string.temp_outside, prefs.getBoolean("temp.outside", false));
        tempIcons = toggle(shown, R.string.temp_icons, prefs.getBoolean("temp.icons", true));
        tempPlate = toggle(shown, R.string.temp_plate, prefs.getBoolean("temp.plate", true));
        tempFont = new FontPicker(shown, prefs.getInt("temp.font", ClusterFont.SYSTEM),
                prefs.getString("temp.fontFile", ""));
        shown.addView(hint(R.string.temp_hint));
    }

    private void buildBackgroundTab(LinearLayout page) {
        SharedPreferences prefs = prefs();
        background = new LayerEditor(page, previewConfig.background);
        if (!tabs.get(TAB_BACKGROUND).isEnabled()) {
            background.enabled.setChecked(false);
        }
        LinearLayout picture = card(page, R.string.background_picture_title);
        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        fills = new LinearLayout(this);
        strip.addView(fills);
        picture.addView(strip, margin(10));

        alpha = backgroundSlider(picture, R.string.background_opacity, 0, 255,
                parse(prefs.getString("alpha", "255"), 255));
        int strength = prefs.getInt("edgeShade", 0);
        shadeEnabled = toggle(picture, R.string.background_shade, prefs.getBoolean("shadeEnabled", strength > 0));
        LinearLayout shadeSettings = column();
        picture.addView(shadeSettings);
        shadeSettings.setVisibility(shadeEnabled.isChecked() ? View.VISIBLE : View.GONE);
        shadeEnabled.setOnCheckedChangeListener((v, checked) -> {
            shadeSettings.setVisibility(checked ? View.VISIBLE : View.GONE);
            refreshPreview();
        });
        edgeShade = backgroundSlider(shadeSettings, R.string.shade_strength, 1, 300,
                strength > 0 ? strength : 100);
        shadeWidth = backgroundSlider(shadeSettings, R.string.background_width, 0, 100,
                prefs.getInt("shadeWidth", previewConfig.shadeWidth));
        LinearLayout horizontal = new LinearLayout(this);
        LinearLayout vertical = new LinearLayout(this);
        shadeSettings.addView(horizontal);
        shadeSettings.addView(vertical);
        shadeLeft = toggle(horizontal, R.string.shade_left, prefs.getBoolean("shadeLeft", true));
        shadeLeft.setPadding(0, dp(10), dp(16), dp(4));
        shadeRight = toggle(horizontal, R.string.shade_right, prefs.getBoolean("shadeRight", true));
        shadeTop = toggle(vertical, R.string.shade_top, prefs.getBoolean("shadeTop", true));
        shadeTop.setPadding(0, dp(10), dp(16), dp(4));
        shadeBottom = toggle(vertical, R.string.shade_bottom, prefs.getBoolean("shadeBottom", true));
        grid = toggle(picture, R.string.background_grid, prefs.getBoolean("grid", false));
        if (tabs.get(TAB_BACKGROUND).isEnabled()) {
            picture.addView(hint(R.string.background_hint));
            LinearLayout output = card(page, R.string.android_output);
            String[] modes = getResources().getStringArray(R.array.background_outputs);
            androidMask = prefs.getInt("androidMask", 0);
            androidMask = androidMask > 0 ? SceneConfig.ANDROID_BACKGROUND : 0;
            Button select = Ui.button(this, R.string.android_output);
            backgroundOutput = select;
            select.setOnClickListener(v -> sized(new AlertDialog.Builder(this,
                    android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(R.string.android_output)
                    .setSingleChoiceItems(modes, androidMask == 0 ? 0 : 1, (dialog, index) -> {
                        androidMask = index == 0 ? 0 : SceneConfig.ANDROID_BACKGROUND;
                        select.setText(modes[index]);
                        dialog.dismiss();
                        refreshPreview();
                    }).show()));
            output.addView(select, margin(8));
            output.addView(hint(R.string.android_hint));
        }
    }

    private void buildGauges(LinearLayout page, SharedPreferences prefs) {
        LinearLayout box = card(page, 0);
        rpmGauge = toggle(box, R.string.rpm_gauge, prefs.getBoolean("rpmGauge", false));
        rpmGauge.setTextSize(20);
        rpmGauge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        rpmGauge.setPadding(0, 0, 0, 0);
        LinearLayout settings = column();
        page.addView(settings);
        LinearLayout choices = card(settings, R.string.gauge_style);
        String[] styles = getResources().getStringArray(R.array.gauge_styles);
        String[] themes = getResources().getStringArray(R.array.gauge_themes);
        gaugeStyle = prefs.getInt("gaugeStyle", ClusterGauge.ARC);
        gaugeTheme = prefs.getInt("gaugeTheme", ClusterGauge.THEME_BLUE);
        if (gaugeStyle < 0 || gaugeStyle >= styles.length) gaugeStyle = ClusterGauge.ARC;
        if (gaugeTheme < 0 || gaugeTheme >= themes.length) gaugeTheme = ClusterGauge.THEME_BLUE;
        TextView[] forms = new TextView[styles.length];
        TextView[] colors = new TextView[themes.length];
        Runnable select = () -> {
            for (int i = 0; i < forms.length; i++) Ui.setSegmentSelected(this, forms[i], i == gaugeStyle);
            for (int i = 0; i < colors.length; i++) Ui.setSegmentSelected(this, colors[i], i == gaugeTheme);
        };
        LinearLayout row = null;
        for (int i = 0; i < forms.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                choices.addView(row, margin(8));
            }
            int index = i;
            forms[i] = Ui.segment(this, styles[i]);
            forms[i].setOnClickListener(v -> {
                gaugeStyle = index;
                select.run();
                refreshPreview();
            });
            Ui.addSegment(row, forms[i]);
        }
        for (int i = 0; i < colors.length; i++) {
            if (i == 0 || i == ClusterGauge.THEME_COBALT) {
                choices.addView(label(i == 0 ? R.string.gauge_dark : R.string.gauge_light));
                row = new LinearLayout(this);
                choices.addView(row, margin(8));
            }
            int index = i;
            colors[i] = Ui.segment(this, themes[i]);
            colors[i].setCompoundDrawables(dot(ClusterGauge.SWATCHES[i]), null, null, null);
            colors[i].setCompoundDrawablePadding(dp(4));
            colors[i].setOnClickListener(v -> {
                gaugeTheme = index;
                select.run();
                refreshPreview();
            });
            Ui.addSegment(row, colors[i]);
        }
        select.run();

        boolean city = SceneConfig.singleLayer(Vehicle.current());
        String[] shapes = getResources().getStringArray(R.array.gauge_mask_shapes);
        int defaultShape = SceneConfig.defaultMaskShape(Vehicle.current());
        maskShape = prefs.getInt(city ? "cityMaskShape" : "atlasMaskShape", defaultShape);
        if (maskShape < SceneConfig.MASK_WIDE || maskShape > SceneConfig.MASK_EXACT) maskShape = defaultShape;
        choices.addView(label(R.string.gauge_mask_shape));
        LinearLayout shapeRow = new LinearLayout(this);
        choices.addView(shapeRow, margin(8));
        // Порядок в интерфейсе обратный сохранённым идентификаторам.
        for (int i = 0; i < shapes.length; i++) {
            int index = SceneConfig.MASK_EXACT - i;
            TextView segment = Ui.segment(this, shapes[i]);
            Ui.setSegmentSelected(this, segment, index == maskShape);
            segment.setOnClickListener(v -> {
                maskShape = index;
                for (int j = 0; j < shapeRow.getChildCount(); j++) {
                    Ui.setSegmentSelected(this, (TextView) shapeRow.getChildAt(j), SceneConfig.MASK_EXACT - j == index);
                }
                refreshPreview();
            });
            Ui.addSegment(shapeRow, segment);
        }
        choices.addView(hint(R.string.gauge_band_hint));
        choices.addView(hint(R.string.gauge_mask_precise));
        urbanScale = toggle(choices, R.string.urban_scale, prefs.getBoolean("urbanScale", false));
        choices.addView(hint(R.string.urban_scale_hint));
        Button replay = Ui.button(this, R.string.gauge_replay);
        replay.setOnClickListener(v -> preview.playSweep());
        choices.addView(replay, margin(6));
        LinearLayout position = card(settings, R.string.gauge_position);
        gaugeEditor = new GaugeEditor(position, prefs);
        settings.addView(hint(city ? R.string.gauge_cityray : R.string.rpm_gauge_hint));
        String[] modes = getResources().getStringArray(R.array.background_outputs);
        Runnable update = () -> {
            boolean on = rpmGauge.isChecked();
            settings.setVisibility(on ? View.VISIBLE : View.GONE);
            if (backgroundOutput != null) {
                backgroundOutput.setEnabled(!on);
                backgroundOutput.setText(on ? getString(R.string.gauge_android) : modes[androidMask == 0 ? 0 : 1]);
            }
            refreshPreview();
        };
        rpmGauge.setOnCheckedChangeListener((v, checked) -> update.run());
        update.run();
    }

    private final class GaugeEditor {
        final GaugeLayout rpm = new GaugeLayout(Vehicle.cityray(Vehicle.current()));
        final GaugeLayout speed = new GaugeLayout(Vehicle.cityray(Vehicle.current()));
        final Switch linked, landscape, flip, marks;
        boolean syncing;
        final TextView left, right;
        final SeekBar size, horizontal, vertical;
        private TextView horizontalLabel;
        final TextView[] values = new TextView[3];
        boolean speedSelected;

        GaugeEditor(LinearLayout parent, SharedPreferences prefs) {
            rpm.horizontal = prefs.getBoolean("rpmHorizontal", false);
            rpm.hideMarks = prefs.getBoolean("rpmHideMarks", false);
            rpm.flipped = prefs.getBoolean("rpmFlipped", false);
            rpm.set(prefs.getInt("rpmX", rpm.homeX), prefs.getInt("rpmY", rpm.homeY), prefs.getInt("rpmSize", 100));
            speed.horizontal = prefs.getBoolean("speedHorizontal", false);
            speed.hideMarks = prefs.getBoolean("speedHideMarks", false);
            speed.flipped = prefs.getBoolean("speedFlipped", false);
            speed.set(prefs.getInt("speedX", speed.homeX), prefs.getInt("speedY", speed.homeY),
                    prefs.getInt("speedSize", 100));
            LinearLayout sides = new LinearLayout(MainActivity.this);
            parent.addView(sides, margin(8));
            left = Ui.segment(MainActivity.this, R.string.gauge_left);
            right = Ui.segment(MainActivity.this, R.string.gauge_right);
            Ui.addSegment(sides, left);
            Ui.addSegment(sides, right);
            linked = toggle(parent, R.string.gauge_link,
                    rpm.horizontal == speed.horizontal && prefs.getBoolean("gaugeLinked", false));
            parent.addView(hint(R.string.gauge_drag));
            landscape = toggle(parent, R.string.gauge_landscape, false);
            flip = toggle(parent, R.string.gauge_flip, false);
            marks = toggle(parent, R.string.gauge_marks, true);
            marks.setOnCheckedChangeListener((v, checked) -> {
                if (syncing) return;
                current().hideMarks = !checked;
                refreshPreview();
            });
            landscape.setOnCheckedChangeListener((v, checked) -> {
                if (syncing) return;
                GaugeLayout g = current();
                int percent = g.percent;
                g.horizontal = checked;
                g.reset(speedSelected);
                g.set(g.x, g.y, percent);
                if (linked.isChecked()) linked.setChecked(false);
                else change(speedSelected, g, true);
            });
            flip.setOnCheckedChangeListener((v, checked) -> {
                if (syncing) return;
                current().flipped = checked;
                refreshPreview();
            });
            size = slider(parent, 0, R.string.gauge_size);
            horizontal = slider(parent, 1, R.string.gauge_horizontal);
            vertical = slider(parent, 2, R.string.gauge_vertical);
            Button reset = Ui.button(MainActivity.this, R.string.gauge_reset);
            parent.addView(reset, margin(6));
            reset.setOnClickListener(v -> {
                rpm.reset(false);
                speed.reset(true);
                if (linked.isChecked()) speed.set(rpm.x, rpm.y, rpm.percent);
                sync();
                refreshPreview();
            });
            left.setOnClickListener(v -> select(false));
            right.setOnClickListener(v -> select(true));
            linked.setOnCheckedChangeListener((v, checked) -> change(speedSelected, current(), true));
            if (linked.isChecked()) speed.set(rpm.x, rpm.y, rpm.percent);
            sync();
        }

        private SeekBar slider(LinearLayout parent, int index, int title) {
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = Ui.text(MainActivity.this, title, 14, Ui.TEXT_SECONDARY);
            if (index == 1) horizontalLabel = label;
            row.addView(label, new LinearLayout.LayoutParams(dp(130), -2));
            SeekBar bar = new SeekBar(MainActivity.this);
            bar.setContentDescription(getString(title));
            row.addView(bar, new LinearLayout.LayoutParams(0, dp(44), 1));
            values[index] = Ui.text(MainActivity.this, "", 14, Ui.TEXT);
            values[index].setGravity(Gravity.END);
            row.addView(values[index], new LinearLayout.LayoutParams(dp(68), -2));
            parent.addView(row);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                    if (!user) return;
                    GaugeLayout g = current();
                    int x = g.x;
                    if (bar == horizontal) {
                        if (linked.isChecked()) {
                            int direction = g.x > SceneConfig.WIDTH / 2 ? 1 : -1;
                            x = (SceneConfig.WIDTH + direction * value) / 2;
                        } else {
                            x = speedSelected ? SceneConfig.WIDTH - value : value;
                        }
                    }
                    g.set(x, bar == vertical ? value : g.y, bar == size ? value : g.percent);
                    change(speedSelected, g, true);
                }
                @Override public void onStartTrackingTouch(SeekBar bar) { }
                @Override public void onStopTrackingTouch(SeekBar bar) { }
            });
            return bar;
        }

        private GaugeLayout current() { return speedSelected ? speed : rpm; }

        private void select(boolean isSpeed) {
            speedSelected = isSpeed;
            sync();
        }

        void change(boolean isSpeed, GaugeLayout layout, boolean done) {
            speedSelected = isSpeed;
            current().copyFrom(layout);
            if (linked.isChecked()) (isSpeed ? rpm : speed).set(layout.x, layout.y, layout.percent);
            sync();
            if (done) refreshPreview();
        }

        private void sync() {
            boolean pair = linked.isChecked();
            linked.setEnabled(rpm.horizontal == speed.horizontal);
            syncing = true;
            landscape.setChecked(current().horizontal);
            flip.setChecked(current().flipped);
            marks.setChecked(!current().hideMarks);
            syncing = false;
            Ui.setSegmentSelected(MainActivity.this, left, !speedSelected);
            Ui.setSegmentSelected(MainActivity.this, right, speedSelected);
            preview.gaugeSelection(pair, speedSelected);
            GaugeLayout g = current();
            range(size, 50, 150, g.percent);
            range(vertical, g.halfHeight(), g.maxY(), g.y);
            int min = g.halfWidth(), max = g.maxX();
            int width = SceneConfig.WIDTH;
            int title = pair ? R.string.gauge_distance : R.string.gauge_horizontal;
            horizontalLabel.setText(title);
            horizontal.setContentDescription(getString(title));
            if (pair) range(horizontal, 0, width - 2 * min, Math.abs(width - 2 * g.x));
            else range(horizontal, min, max, g.center(speedSelected));
            values[0].setText(getString(R.string.gauge_percent, g.percent));
            values[1].setText(getString(R.string.gauge_pixels, horizontal.getProgress()));
            values[2].setText(getString(R.string.gauge_pixels, g.y));
        }

        private void range(SeekBar bar, int min, int max, int value) {
            if (bar.getMin() > max) bar.setMin(min);
            bar.setMax(max);
            bar.setMin(min);
            bar.setProgress(value);
        }

        void save(SharedPreferences.Editor edit) {
            edit.putBoolean("gaugeLinked", linked.isChecked())
                    .putBoolean("rpmHideMarks", rpm.hideMarks)
                    .putBoolean("rpmHorizontal", rpm.horizontal).putBoolean("rpmFlipped", rpm.flipped)
                    .putInt("rpmX", rpm.x).putInt("rpmY", rpm.y).putInt("rpmSize", rpm.percent)
                    .putBoolean("speedHideMarks", speed.hideMarks)
                    .putBoolean("speedHorizontal", speed.horizontal).putBoolean("speedFlipped", speed.flipped)
                    .putInt("speedX", speed.x).putInt("speedY", speed.y).putInt("speedSize", speed.percent);
        }
    }

    private void buildEffects(LinearLayout page, SharedPreferences prefs) {
        LinearLayout effectsCard = card(page, R.string.background_effect);
        effectsCard.addView(hint(SceneConfig.singleLayer(Vehicle.current())
                ? R.string.effects_cityray : R.string.effects_independent));
        int width = getResources().getConfiguration().screenWidthDp;
        int columns = width >= 800 ? 5 : width >= 620 ? 4 : 2;
        int density = prefs.getInt("snow", 0);
        int[] titles = {R.string.background_snowfall, R.string.background_fireflies,
                R.string.background_fog,
                R.string.background_rain, R.string.background_leaves,
                R.string.background_stars, R.string.background_sparks,
                R.string.background_sakura, R.string.background_lightning, R.string.background_cyber};
        LinearLayout[] rows = new LinearLayout[(titles.length + columns - 1) / columns];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = new LinearLayout(this);
            effectsCard.addView(rows[i], margin(8));
        }
        int[] colors = {0xff69d6ff, 0xffffce54, 0xff92e4bf,
                0xff799cff, 0xffed9749, 0xffc7e9ff, 0xffff6542, 0xffff96ba, 0xff9fafff, 0xff43f8d5};
        boolean[] enabled = {prefs.getBoolean("snowEnabled", density > 0),
                prefs.getBoolean("firefliesEnabled", false), prefs.getBoolean("fogEnabled", false),
                prefs.getBoolean("rainEnabled", false), prefs.getBoolean("leavesEnabled", false),
                prefs.getBoolean("starsEnabled", false), prefs.getBoolean("sparksEnabled", false),
                prefs.getBoolean("sakuraEnabled", false), prefs.getBoolean("lightningEnabled", false),
                prefs.getBoolean("cyberEnabled", false)};
        TextView[] selectors = new TextView[titles.length];
        LinearLayout[] panels = new LinearLayout[titles.length];
        LinearLayout[] settings = new LinearLayout[titles.length];
        Switch[] switches = new Switch[titles.length];
        // В старой раскладке позицию 3 занимало затемнение.
        int selected = prefs.getInt("backgroundEffectTab", -1);
        if (selected == 3) selected = -1;
        else if (selected > 3) selected--;
        for (int i = 0; i < titles.length; i++) {
            if (selected < 0 && enabled[i]) selected = i;
            TextView selector = Ui.segment(this, titles[i]);
            selectors[i] = selector;
            Ui.addSegment(rows[i / columns], selector);
            panels[i] = column();
            effectsCard.addView(panels[i]);
            switches[i] = toggle(panels[i], titles[i], enabled[i]);
            LinearLayout body = column();
            settings[i] = body;
            panels[i].addView(body);
            body.setVisibility(enabled[i] ? View.VISIBLE : View.GONE);
            int color = colors[i];
            paintIndicator(selector, enabled[i], color);
            switches[i].setOnCheckedChangeListener((v, checked) -> {
                body.setVisibility(checked ? View.VISIBLE : View.GONE);
                paintIndicator(selector, checked, color);
                refreshPreview();
            });
            int index = i;
            selector.setOnClickListener(v -> {
                for (int j = 0; j < selectors.length; j++) {
                    Ui.setSegmentSelected(this, selectors[j], j == index);
                    panels[j].setVisibility(j == index ? View.VISIBLE : View.GONE);
                }
                prefs.edit().putInt("backgroundEffectTab", index < 3 ? index : index + 1).apply();
            });
        }
        selectors[selected >= 0 && selected < titles.length ? selected : 0].callOnClick();

        snowfall = switches[0];
        LinearLayout snowSettings = settings[0];
        snow = backgroundSlider(snowSettings, R.string.background_snow, 1, 100, density > 0 ? density : 50);
        snowSize = backgroundSlider(snowSettings, R.string.snow_size, 25, 300, prefs.getInt("snowSize", 100));
        snowSpeed = backgroundSlider(snowSettings, R.string.snow_speed, 25, 300, prefs.getInt("snowSpeed", 100));
        fireflyEffect = switches[1];
        LinearLayout lights = settings[1];
        fireflies = backgroundSlider(lights, R.string.firefly_count, 1, 100, prefs.getInt("fireflies", 18));
        fireflySize = backgroundSlider(lights, R.string.firefly_size, 25, 300, prefs.getInt("fireflySize", 100));
        fireflySpeed = backgroundSlider(lights, R.string.firefly_speed, 25, 300, prefs.getInt("fireflySpeed", 100));
        fogEnabled = switches[2];
        LinearLayout mist = settings[2];
        fog = backgroundSlider(mist, R.string.fog_density, 1, 100, prefs.getInt("fog", 45));
        fogSpeed = backgroundSlider(mist, R.string.fog_speed, 25, 300, prefs.getInt("fogSpeed", 100));

        for (SceneConfig.ParticleKind kind : SceneConfig.ParticleKind.values()) {
            int i = kind.ordinal();
            particleSwitch[i] = switches[3 + i];
            LinearLayout body = settings[3 + i];
            boolean storm = kind == SceneConfig.ParticleKind.LIGHTNING;
            particleDensity[i] = backgroundSlider(body, storm ? R.string.lightning_power : R.string.effect_density,
                    1, 100, prefs.getInt(kind.key, 40));
            particleSize[i] = backgroundSlider(body, storm ? R.string.lightning_size : R.string.effect_size,
                    25, 300, prefs.getInt(kind.key + "Size", 100));
            particleSpeed[i] = backgroundSlider(body, storm ? R.string.lightning_rate : R.string.effect_speed,
                    25, 300, prefs.getInt(kind.key + "Speed", 100));
        }
        LinearLayout cyber = settings[3 + SceneConfig.ParticleKind.CYBER.ordinal()];
        cyberLength = backgroundSlider(cyber, R.string.cyber_length, 25, 200, prefs.getInt("cyberLength", 100));
        cyberColor = prefs.getInt("cyberColor", 0);
        LinearLayout palette = new LinearLayout(this);
        cyber.addView(palette, margin(8));
        int[] names = {R.string.cyber_teal, R.string.cyber_pink, R.string.cyber_green};
        for (int i = 0; i < names.length; i++) {
            int index = i;
            TextView choice = Ui.segment(this, names[i]);
            Ui.addSegment(palette, choice);
            Ui.setSegmentSelected(this, choice, i == cyberColor);
            choice.setOnClickListener(v -> {
                cyberColor = index;
                for (int k = 0; k < palette.getChildCount(); k++) {
                    Ui.setSegmentSelected(this, (TextView) palette.getChildAt(k), k == index);
                }
                refreshPreview();
            });
        }
    }

    private void paintIndicator(TextView selector, boolean enabled, int color) {
        selector.setCompoundDrawablePadding(dp(6));
        selector.setCompoundDrawablesRelative(dot(enabled ? color : Ui.TEXT_SECONDARY), null, null, null);
        selector.setContentDescription(getString(enabled ? R.string.info_enabled : R.string.info_disabled,
                selector.getText()));
    }

    private SeekBar backgroundSlider(LinearLayout picture, int title, int min, int max, int initial) {
        picture.addView(label(title));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setMin(min);
        bar.setContentDescription(getString(title));
        TextView valueLabel = Ui.text(this, "", 14, Ui.TEXT_SECONDARY);
        valueLabel.setGravity(Gravity.END);
        bar.setProgress(initial);
        valueLabel.setText(backgroundValue(bar, title));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                valueLabel.setText(backgroundValue(bar, title));
                refreshPreview();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(valueLabel, new LinearLayout.LayoutParams(dp(56), -2));
        picture.addView(row);
        return bar;
    }

    private static String backgroundValue(SeekBar bar, int title) {
        int value = bar.getProgress();
        if (title == R.string.firefly_count) return String.valueOf(value);
        return (bar.getMax() == 255 ? Math.round(value * 100f / 255) : value) + "%";
    }

    private void buildBinaryTab(LinearLayout page) {
        LinearLayout box = card(page, R.string.binary_title);
        box.addView(hint("Только доверенные файлы. Запуск от root без аргументов. "
                + "Используйте на стоянке. Закрытие приложения не останавливает процесс."));
        Button environment = Ui.button(this, "");
        updateEnvironmentLabel(environment);
        environment.setOnClickListener(v -> editEnvironment(environment));
        box.addView(environment);
        LinearLayout slots = new LinearLayout(this);
        for (int i = 0; i < slotButtons.length; i++) {
            int index = i;
            slotButtons[i] = Ui.segment(this, String.valueOf(i + 1));
            slotButtons[i].setOnClickListener(v -> {
                if (!binaryBusy) selectBinary(index);
            });
            Ui.addSegment(slots, slotButtons[i]);
        }
        box.addView(slots);
        binaryFile = hint("");
        box.addView(binaryFile);
        binaryStatus = hint("");
        box.addView(binaryStatus);
        binaryBoot = toggle(box, "Автозапуск при загрузке ГУ", false);
        binaryLog = new BinaryLog(this);
        selectBinary(getPreferences(MODE_PRIVATE).getInt("slot", 0));
        Button pick = Ui.button(this, "Выбрать файл и скопировать в /shared");
        pick.setOnClickListener(v -> {
            if (binaryBusy) return;
            try {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_BINARY + binarySlot);
            } catch (android.content.ActivityNotFoundException e) {
                binaryStatus.setText("Нет системного выбора файлов");
            }
        });
        box.addView(pick);
        LinearLayout actions = new LinearLayout(this);
        box.addView(actions);
        binaryAction(actions, "Статус", CustomBinary.Action.STATUS);
        binaryAction(actions, "Запуск", CustomBinary.Action.START);
        binaryAction(actions, "Стоп", CustomBinary.Action.STOP);
        binaryAction(actions, "Удалить", CustomBinary.Action.DELETE);
        Ui.topMargin(binaryLog, 16);
        box.addView(binaryLog);
    }

    private void updateEnvironmentLabel(Button button) {
        boolean empty = CustomBinary.environment(this).getString("script", CustomBinary.DEFAULT_SCRIPT).trim().isEmpty();
        button.setText(empty ? "Общий скрипт окружения · не задан" : "Общий скрипт окружения · включён");
    }

    private void editEnvironment(Button button) {
        SharedPreferences settings = CustomBinary.environment(this);
        LinearLayout body = column();
        body.setPadding(dp(20), dp(8), dp(20), 0);
        body.addView(hint("Выполняется от root перед каждым запуском всех пяти слотов, включая "
                + "автозапуск. Используйте export. Ошибки попадут в лог слота. "
                + "Для отключения сохраните пустое поле."));
        EditText script = new EditText(this);
        script.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        script.setTypeface(Typeface.MONOSPACE);
        script.setTextSize(15);
        script.setGravity(Gravity.TOP | Gravity.START);
        script.setMinLines(4);
        script.setMaxLines(10);
        script.setHint("export PATH=\"/tmp/bin:$PATH\"\n"
                + "export LD_LIBRARY_PATH=\"/tmp/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}\"");
        script.setText(settings.getString("script", CustomBinary.DEFAULT_SCRIPT));
        body.addView(script, margin(12));
        sized(new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Окружение QNX · все слоты")
                .setView(body)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Сохранить", (dialog, which) -> {
                    settings.edit().putString("script", script.getText().toString()).apply();
                    updateEnvironmentLabel(button);
                }).show());
    }

    private void watchLog() {
        String typed = password.getText().toString();
        binaryLog.watch(started && tabs.get(TAB_QNX).isSelected(), host.getText().toString().trim(),
                typed.isEmpty() ? BuildConfig.QNX_PASSWORD : typed);
    }

    private void selectBinary(int index) {
        binarySlot = index;
        binaryLog.select(index + 1);
        getPreferences(MODE_PRIVATE).edit().putInt("slot", index).apply();
        for (int i = 0; i < slotButtons.length; i++) {
            Ui.setSegmentSelected(this, slotButtons[i], i == index);
        }
        showBinary(new CustomBinary(this, index + 1));
        binaryStatus.setText("Статус не проверен");
    }

    private void showBinary(CustomBinary binary) {
        binaryFile.setText(binary.description());
        binaryBoot.setOnCheckedChangeListener(null);
        binaryBoot.setChecked(binary.autoStart());
        binaryBoot.setEnabled(!binaryBusy && binary.installed());
        binaryBoot.setOnCheckedChangeListener((v, enabled) -> binary.setAutoStart(enabled));
    }

    private void binaryAction(LinearLayout row, String label, CustomBinary.Action action) {
        Button button = Ui.button(this, label);
        row.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        button.setOnClickListener(v -> {
            if (binaryBusy) return;
            if (action == CustomBinary.Action.DELETE || action == CustomBinary.Action.START) {
                String question = action == CustomBinary.Action.DELETE
                        ? "Удалить копии из /shared и /tmp вместе с логом?"
                        : "Запустить файл от root на QNX?";
                sized(new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(question).setMessage(binaryFile.getText())
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(label, (d, which) -> runBinary(action, null)).show());
            } else {
                runBinary(action, null);
            }
        });
    }

    private void runBinary(CustomBinary.Action action, Uri uri) {
        binaryBusy = true;
        binaryBoot.setEnabled(false);
        binaryStatus.setText("Выполняется…");
        CustomBinary binary = new CustomBinary(this, binarySlot + 1);
        String address = host.getText().toString().trim();
        String typed = password.getText().toString();
        new Thread(() -> {
            String result;
            try {
                result = binary.perform(getApplicationContext(), address,
                        typed.isEmpty() ? BuildConfig.QNX_PASSWORD : typed, action, uri);
            } catch (Exception e) {
                result = "Ошибка — " + e.getMessage();
            }
            String message = result;
            runOnUiThread(() -> {
                binaryBusy = false;
                showBinary(binary);
                binaryStatus.setText(message);
            });
        }, "QnxBinary").start();
    }

    private void buildSystemTab(LinearLayout page) {
        SharedPreferences prefs = prefs();
        LinearLayout link = card(page, R.string.link_title);
        boolean built = !BuildConfig.QNX_PASSWORD.isEmpty();
        link.addView(built ? hint(getString(R.string.link_hint_built, BuildConfig.QNX_HOST))
                : hint(R.string.link_hint_missing));
        boot = toggle(link, R.string.link_boot, prefs.getBoolean(SceneService.KEY_BOOT, true));
        boot.setContentDescription("Автозапуск после загрузки");
        link.addView(hint(R.string.link_background_hint));
        autostart = hint("");
        link.addView(autostart);
        Button accessibility = Ui.button(this, R.string.autostart_open);
        Ui.topMargin(accessibility, 10);
        accessibility.setOnClickListener(v -> openAccessibility());
        link.addView(accessibility);
        // Хост и пароль под катом: обычно хватает значений из сборки.
        TextView manualHead = label(R.string.link_manual);
        manualHead.setClickable(true);
        manualHead.setPadding(0, dp(8), 0, dp(8));
        link.addView(manualHead);
        LinearLayout manual = column();
        link.addView(manual);
        host = field(manual, R.string.link_host, prefs.getString("host", BuildConfig.QNX_HOST),
                InputType.TYPE_CLASS_TEXT);
        password = field(manual, R.string.link_password, prefs.getString("password", ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setHint(built ? R.string.link_password_built : R.string.link_password_missing);
        manual.addView(hint(R.string.link_ports_hint));
        setExpanded(manualHead, manual, getString(R.string.link_manual), !built);
        manualHead.setOnClickListener(v ->
                setExpanded(manualHead, manual, getString(R.string.link_manual),
                        manual.getVisibility() != View.VISIBLE));

        LinearLayout vehicle = card(page, R.string.vehicle_title);
        vehicle.addView(hint(R.string.vehicle_hint));
        LinearLayout models = new LinearLayout(this);
        for (String model : Vehicle.ALL) {
            TextView segment = Ui.segment(this, Vehicle.label(model));
            Ui.setSegmentSelected(this, segment, model.equals(Vehicle.current()));
            segment.setOnClickListener(v -> chooseVehicle(model));
            Ui.addSegment(models, segment);
        }
        vehicle.addView(models, margin(10));
        String detected = Vehicle.detect();
        vehicle.addView(hint(detected.equals(Vehicle.current())
                ? getString(R.string.vehicle_detected, Build.MODEL)
                : getString(R.string.vehicle_mismatch, Build.MODEL, Vehicle.label(detected))));

        LinearLayout information = card(page, R.string.info_windows_title);
        separateInformation = toggle(information, R.string.info_separate_windows,
                prefs.getBoolean(KEY_SEPARATE_INFORMATION, false));
        information.addView(hint(R.string.info_separate_windows_hint));
        LinearLayout commonWindow = column();
        information.addView(commonWindow, margin(8));
        commonWindow.addView(label(R.string.info_common_window));
        commonInformationControls = commonWindow;
        informationPlacement = new QnxPlacement(commonWindow, previewConfig.information);
        updateInformationControls(separateInformation.isChecked());
        separateInformation.setOnCheckedChangeListener((v, separate) -> {
            prefs.edit().putBoolean(KEY_SEPARATE_INFORMATION, separate).apply();
            updateInformationControls(separate);
            refreshPreview();
        });
        unrestricted = toggle(information, R.string.limits_off, prefs.getBoolean(KEY_UNRESTRICTED, false));
        Ui.topMargin(unrestricted, 6);
        updateBackgroundWindowControls(unrestricted.isChecked(), false);
        unrestricted.setOnCheckedChangeListener((v, value) -> {
            updateBackgroundWindowControls(value, true);
            refreshPreview();
        });
        information.addView(hint(R.string.limits_hint));

        useGib = toggle(information, R.string.use_gib,
                !prefs.getBoolean(KEY_DIRECT_CAR, SceneConfig.DEFAULT_DIRECT_CAR));
        Ui.topMargin(useGib, 6);
        useGib.setOnCheckedChangeListener((v, value) -> {
            startSensors();
            refreshPreview();
        });
        information.addView(hint(R.string.use_gib_hint));
        sensorSource = hint("");
        information.addView(sensorSource);

        LinearLayout diag = card(page, R.string.diag_title);
        diag.addView(hint(R.string.diag_hint));
        diagButton = Ui.button(this, R.string.diag_button);
        Ui.topMargin(diagButton, 12);
        diagButton.setOnClickListener(v -> runDiagnostics());
        diag.addView(diagButton);
        diagStatus = hint("");
        diagStatus.setVisibility(View.GONE);
        diag.addView(diagStatus);

        LinearLayout backup = card(page, R.string.backup_title);
        backup.addView(hint(R.string.backup_hint));
        Button export = Ui.button(this, R.string.backup_export);
        Ui.topMargin(export, 12);
        export.setOnClickListener(v -> exportSettings());
        backup.addView(export);
        Button importButton = Ui.button(this, R.string.backup_import);
        Ui.topMargin(importButton, 10);
        importButton.setOnClickListener(v -> chooseSettings());
        backup.addView(importButton);

        LinearLayout ui = card(page, R.string.interface_title);
        ui.addView(hint(R.string.interface_hint));
        LinearLayout scaleHead = new LinearLayout(this);
        scaleHead.addView(Ui.text(this, R.string.interface_scale, 14, Ui.TEXT),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView scaleValue = Ui.text(this, "", 14, Ui.TEXT_SECONDARY);
        scaleHead.addView(scaleValue);
        ui.addView(scaleHead, margin(14));
        SeekBar scale = new SeekBar(this);
        scale.setMin(MIN_SCALE_TENTHS);
        scale.setMax(MAX_SCALE_TENTHS);
        scale.setContentDescription(getString(R.string.interface_scale));
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                scaleValue.setText(scaleText(value));
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (bar.getProgress() != configuredScaleTenths(MainActivity.this)) {
                    setScaleTenths(MainActivity.this, bar.getProgress());
                    recreate();
                }
            }
        });
        scale.setProgress(configuredScaleTenths(this));
        scaleValue.setText(scaleText(scale.getProgress()));
        ui.addView(scale, margin(4));

        LinearLayout gstore = card(page, R.string.gstore_title);
        gstore.addView(hint(R.string.gstore_hint));
        Button gstoreButton = Ui.button(this, R.string.gstore_button);
        Ui.topMargin(gstoreButton, 12);
        gstoreButton.setOnClickListener(v -> GStoreDialog.show(this));
        gstore.addView(gstoreButton);

        LinearLayout support = card(page, R.string.donate_title);
        support.addView(hint(R.string.donate_hint));
        Button donate = Ui.button(this, R.string.donate_button);
        Ui.topMargin(donate, 12);
        donate.setOnClickListener(v -> DonateDialog.show(this));
        support.addView(donate);
    }

    /**
     * Другая модель ГУ: черновик сохраняется, экран и z слоёв сбрасываются на проверенные
     * для неё значения, экран строится заново. На приборку уходит по «Показать / применить».
     */
    private void chooseVehicle(String model) {
        if (model.equals(Vehicle.current())) {
            return;
        }
        saveConfig();
        SharedPreferences.Editor edit = prefs().edit();
        for (SceneConfig.Kind kind : SceneConfig.Kind.values()) {
            String key = kind.id + ".";
            edit.remove(key + "display").remove(key + "z");
        }
        edit.commit();
        Vehicle.set(this, model);
        dirty = SceneService.isActive(this);
        Toast.makeText(this, getString(R.string.vehicle_changed, Vehicle.label(model)),
                Toast.LENGTH_LONG).show();
        recreate();
    }

    // ---- Импорт и экспорт настроек (как в AtlasClimateWidget) ----

    /** Файл в Android/data/…/files/diagnostics рядом с отчётами, через «Поделиться». */
    private void exportSettings() {
        saveConfig();
        File dir = ReportProvider.dir(this);
        File file = new File(dir, SettingsBackup.PREFIX + new SimpleDateFormat(
                "yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".json");
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new IOException("нет папки " + dir);
            }
            File[] old = dir.listFiles((d, name) -> name.startsWith(SettingsBackup.PREFIX));
            if (old != null) {
                for (File item : old) {
                    //noinspection ResultOfMethodCallIgnored
                    item.delete();
                }
            }
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(SettingsBackup.export(prefs(), version())
                        .getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException | RuntimeException e) {
            Log.w("AtlasDim", "export settings", e);
            Toast.makeText(this, R.string.backup_export_failed, Toast.LENGTH_LONG).show();
            return;
        }
        Uri uri = ReportProvider.uri(file);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(SettingsBackup.MIME)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, file.getName())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(file.getName(), uri));
        try {
            startActivity(Intent.createChooser(send, getString(R.string.backup_export)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.diag_share_none, Toast.LENGTH_LONG).show();
        }
    }

    /** Системный выбор файла, любой тип: JSON из мессенджеров часто приходит без него. */
    private void chooseSettings() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {SettingsBackup.MIME,
                        "application/octet-stream", "text/plain", "*/*"});
        try {
            startActivityForResult(picker, PICK_SETTINGS);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.backup_no_picker, Toast.LENGTH_LONG).show();
        }
    }

    private void readSettings(Uri uri) {
        String text;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new IOException("не открывается " + uri);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() > SettingsBackup.MAX_BYTES) {
                    throw new IOException("файл больше 256 КБ");
                }
            }
            text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            Log.w("AtlasDim", "import settings " + uri, e);
            Toast.makeText(this, R.string.backup_import_failed, Toast.LENGTH_LONG).show();
            return;
        }
        SettingsBackup backup = SettingsBackup.parse(text);
        if (backup == null) {
            Toast.makeText(this, R.string.backup_import_invalid, Toast.LENGTH_LONG).show();
            return;
        }
        String message = getString(R.string.backup_import_summary, backup.size(),
                Vehicle.label(backup.vehicle));
        if (!backup.layoutKept()) {
            message += getString(R.string.backup_import_other_vehicle,
                    Vehicle.label(Vehicle.current()));
        }
        sized(new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(R.string.backup_import_title)
                .setMessage(message)
                .setPositiveButton(R.string.backup_import_confirm, (d, w) -> {
                    backup.apply(prefs());
                    dirty = SceneService.isActive(this);
                    Toast.makeText(this, R.string.backup_import_done, Toast.LENGTH_LONG).show();
                    recreate();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    private void setExpanded(TextView head, View body, String title, boolean expanded) {
        head.setText(getString(R.string.link_manual_toggle, expanded ? "▾" : "▸", title));
        body.setVisibility(expanded ? View.VISIBLE : View.GONE);
    }

    /** Диагностика в фоне: связь с QNX и состояние приборки, только чтение. */
    private void runDiagnostics() {
        Diagnostics.Input input = new Diagnostics.Input();
        input.version = version();
        input.host = host.getText().toString().trim();
        if (input.host.isEmpty()) {
            input.host = BuildConfig.QNX_HOST;
        }
        String typed = password.getText().toString();
        input.password = typed.isEmpty() ? BuildConfig.QNX_PASSWORD : typed;
        input.active = SceneService.isActive(this);
        input.serviceRunning = SceneService.isRunning();
        input.state = status.getText().toString();
        try {
            input.config = readConfig();
        } catch (IllegalArgumentException e) {
            input.config = null; // Черновик с ошибкой — слои в отчёт не попадут.
        }
        diagButton.setEnabled(false);
        diagStatus.setVisibility(View.VISIBLE);
        diagStatus.setText(R.string.diag_running);
        new Thread(() -> {
            String report = Diagnostics.run(input,
                    text -> runOnUiThread(() -> diagStatus.setText(text)));
            Log.i("AtlasDim", report);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                diagButton.setEnabled(true);
                File file = saveReport(report);
                String summary = Diagnostics.summary(report);
                diagStatus.setText(file == null ? summary
                        : summary + getString(R.string.diag_saved, file.getPath()));
                showReport(report, file);
            });
        }, "AtlasDim-diag").start();
    }

    private void showReport(String report, File file) {
        TextView text = Ui.text(this, report, 12, Ui.TEXT);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextIsSelectable(true);
        text.setGravity(Gravity.START | Gravity.TOP);
        text.setPadding(dp(20), dp(8), dp(20), dp(8));
        HorizontalScrollView wide = new HorizontalScrollView(this);
        wide.addView(text);
        ScrollView body = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                // Leave room for the dialog title and action buttons even for very long reports.
                int maxHeight = MainActivity.this.findViewById(android.R.id.content).getHeight() / 2;
                if (maxHeight > 0) {
                    if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                        maxHeight = Math.min(maxHeight, MeasureSpec.getSize(heightMeasureSpec));
                    }
                    heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
                }
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        };
        body.addView(wide);
        AlertDialog.Builder builder = new AlertDialog.Builder(this,
                android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(R.string.diag_title)
                .setView(body)
                .setNeutralButton(R.string.diag_copy, (d, w) -> {
                    ClipboardManager clipboard = getSystemService(ClipboardManager.class);
                    clipboard.setPrimaryClip(ClipData.newPlainText("Atlas Dim", report));
                    Toast.makeText(this, R.string.diag_copied, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.donate_close, null);
        if (file != null) {
            builder.setPositiveButton(R.string.diag_share, (d, w) -> shareReport(file));
        }
        sized(builder.show());
    }

    /** Файл в Android/data/…/files/diagnostics; хранятся последние {@link #KEEP_REPORTS}. */
    private File saveReport(String report) {
        File dir = ReportProvider.dir(this);
        File file = new File(dir, "atlasdim-diag-" + new SimpleDateFormat("yyyyMMdd-HHmmss",
                Locale.US).format(new Date()) + ".txt");
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new IOException("нет папки " + dir);
            }
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(report.getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            return null;
        }
        File[] old = dir.listFiles((d, name) -> name.startsWith("atlasdim-diag-"));
        if (old != null && old.length > KEEP_REPORTS) {
            Arrays.sort(old); // Время в имени: по алфавиту — от старых к новым.
            for (int i = 0; i < old.length - KEEP_REPORTS; i++) {
                //noinspection ResultOfMethodCallIgnored
                old[i].delete();
            }
        }
        return file;
    }

    private void shareReport(File file) {
        Uri uri = ReportProvider.uri(file);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, file.getName())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // Через ClipData разрешение на чтение получает и системное окно выбора (предпросмотр).
        send.setClipData(ClipData.newRawUri(file.getName(), uri));
        try {
            startActivity(Intent.createChooser(send, getString(R.string.diag_share)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.diag_share_none, Toast.LENGTH_LONG).show();
        }
    }

    private static String scaleText(int tenths) {
        return (tenths / 10) + "." + (tenths % 10) + "×";
    }

    /** Кнопки применения и строка состояния — закреплены под настройками. */
    private View buildActions() {
        LinearLayout bar = column();
        bar.setPadding(dp(24), dp(10), dp(24), dp(14));
        bar.setBackgroundColor(Ui.BACKGROUND);
        LinearLayout buttons = new LinearLayout(this);
        Button hide = Ui.button(this, R.string.action_hide);
        hide.setTextSize(15);
        hide.setOnClickListener(v -> stopScene());
        Button show = Ui.primaryButton(this, R.string.action_show);
        show.setTextSize(15);
        show.setOnClickListener(v -> showScene());
        buttons.addView(hide, new LinearLayout.LayoutParams(0, dp(52), 1));
        LinearLayout.LayoutParams showSize = new LinearLayout.LayoutParams(0, dp(52), 2);
        showSize.leftMargin = dp(10);
        buttons.addView(show, showSize);
        bar.addView(buttons);
        status = Ui.text(this, R.string.status_idle, 13, Ui.TEXT_SECONDARY);
        status.setMinLines(2);
        bar.addView(status, margin(8));
        return bar;
    }

    private LinearLayout page(LinearLayout content) {
        LinearLayout page = column();
        content.addView(page, new LinearLayout.LayoutParams(-1, -2));
        panels.add(page);
        return page;
    }

    // ---- Состояние ----

    private void selectField(SceneConfig.Kind kind) {
        selectedField = kind;
        paintInfoSelection();
        preview.select(kind);
        prefs().edit().putString("infoField", kind.id).apply();
    }

    private void paintInfoSelection() {
        for (SceneConfig.Kind kind : infoPanels.keySet()) {
            boolean selected = kind == selectedField;
            infoPanels.get(kind).setVisibility(selected ? View.VISIBLE : View.GONE);
            Ui.setSegmentSelected(this, infoSelectors.get(kind), selected);
        }
        paintInfoIndicators();
    }

    private void paintInfoIndicators() {
        for (SceneConfig.Kind kind : infoSelectors.keySet()) {
            paintIndicator(infoSelectors.get(kind), editors.get(kind).enabled.isChecked(), ScenePreview.color(kind));
        }
    }

    private void showTab(int index) {
        index = Math.max(0, Math.min(tabs.size() - 1, index));
        if (!tabs.get(index).isEnabled()) {
            index = TAB_INFO;
        }
        for (int i = 0; i < tabs.size(); i++) {
            Ui.setSegmentSelected(this, tabs.get(i), i == index);
            panels.get(i).setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        preview.editGauges(index == TAB_GAUGES);
        updatePreviewStatus();
        watchLog();
        sceneActions.setVisibility(index == TAB_QNX ? View.GONE : View.VISIBLE);
        stage.setVisibility(index == TAB_SYSTEM || index == TAB_QNX ? View.GONE : View.VISIBLE);
        if (index != TAB_SYSTEM && index != TAB_QNX) {
            preview.select(index == TAB_INFO ? selectedField : SceneConfig.Kind.BACKGROUND);
        }
        scroll.scrollTo(0, 0);
        prefs().edit().putInt("mainTab", index).apply();
    }

    private void openAccessibility() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.autostart_missing, Toast.LENGTH_LONG).show();
        }
    }

    private SceneConfig readConfig() {
        SceneConfig config = new SceneConfig();
        config.unrestricted = unrestricted.isChecked();
        config.directCar = !useGib.isChecked();
        config.separateInformation = separateInformation.isChecked();
        config.host = host.getText().toString().trim();
        String typed = password.getText().toString();
        config.password = typed.isEmpty() ? BuildConfig.QNX_PASSWORD : typed;
        informationPlacement.read(config.information);
        for (SceneConfig.Layer layer : config.layers()) {
            editors.get(layer.kind).read(layer);
        }
        config.tempCabin = tempCabin.isChecked();
        config.tempOutside = tempOutside.isChecked();
        config.tempIcons = tempIcons.isChecked();
        config.tempPlate = tempPlate.isChecked();
        config.tempFont = tempFont.font;
        config.tempFontFile = tempFont.file;
        config.fuelLiters = fuelLiters.isChecked();
        config.fuelFree = fuelFree.isChecked();
        config.fuelPlate = fuelPlate.isChecked();
        config.fuelFont = fuelFont.font;
        config.fuelFontFile = fuelFont.file;
        config.fuelLabelLiters = fuelLabelLiters.getText().toString().trim();
        config.fuelLabelFree = fuelLabelFree.getText().toString().trim();
        config.fuelUnits = fuelUnits.isChecked();
        config.fuelStacked = fuelStacked.isChecked();
        if (config.fuel.enabled) {
            config.fuelMultiplier = decimal(fuelMultiplier, "Топливо: множитель");
            config.fuelOffset = decimal(fuelOffset, "Топливо: смещение");
            config.fuelDigits = number(fuelDigits, "Топливо: знаков после запятой");
            config.fuelGapH = number(fuelGapH, "Топливо: разбежка в строку");
            config.fuelGapV = number(fuelGapV, "Топливо: разбежка в столбик");
        } else {
            double multiplier = Fuel.parse(fuelMultiplier.getText().toString(), config.fuelMultiplier);
            double offset = Fuel.parse(fuelOffset.getText().toString(), config.fuelOffset);
            if (Fuel.isValid(multiplier, offset)) {
                config.fuelMultiplier = multiplier;
                config.fuelOffset = offset;
            }
        }
        config.seconds = seconds.isChecked();
        config.plate = plate.isChecked();
        config.clockFont = clockFont.font;
        config.clockFontFile = clockFont.file;
        config.grid = grid.isChecked();
        config.rpmGauge = rpmGauge.isChecked();
        config.urbanScale = urbanScale.isChecked();
        config.rpmLayout.copyFrom(gaugeEditor.rpm);
        config.speedLayout.copyFrom(gaugeEditor.speed);
        config.gaugeStyle = gaugeStyle;
        config.maskShape = maskShape;
        config.gaugeTheme = gaugeTheme;
        if (config.background.enabled) {
            config.androidMask = config.rpmGauge ? SceneConfig.ANDROID_BACKGROUND : androidMask;
        }
        config.fill = fill;
        config.alpha = alpha.getProgress();
        config.edgeShade = shadeEnabled.isChecked() ? edgeShade.getProgress() : 0;
        config.shadeWidth = shadeWidth.getProgress();
        config.fog = fogEnabled.isChecked() ? fog.getProgress() : 0;
        config.fogSpeed = fogSpeed.getProgress();
        config.cyberColor = cyberColor;
        config.cyberLength = cyberLength.getProgress();
        for (SceneConfig.ParticleKind kind : SceneConfig.ParticleKind.values()) {
            int i = kind.ordinal();
            SceneConfig.Particles p = config.particles[i];
            p.density = particleSwitch[i].isChecked() ? particleDensity[i].getProgress() : 0;
            p.size = particleSize[i].getProgress();
            p.speed = particleSpeed[i].getProgress();
        }
        config.fireflies = fireflyEffect.isChecked() ? fireflies.getProgress() : 0;
        config.fireflySize = fireflySize.getProgress();
        config.fireflySpeed = fireflySpeed.getProgress();
        config.snow = snowfall.isChecked() ? snow.getProgress() : 0;
        config.shadeLeft = shadeLeft.isChecked();
        config.shadeRight = shadeRight.isChecked();
        config.shadeTop = shadeTop.isChecked();
        config.shadeBottom = shadeBottom.isChecked();
        config.snowSize = snowSize.getProgress();
        config.snowSpeed = snowSpeed.getProgress();
        config.prepareBackground();
        if (config.effectsOnly && !config.rpmGauge && !SceneConfig.singleLayer(config.vehicle)) {
            background.readGeometry(config.background);
        }
        config.validate();
        return config;
    }

    private void updateInformationControls(boolean separate) {
        commonInformationControls.setVisibility(separate ? View.GONE : View.VISIBLE);
        for (LayerEditor editor : editors.values()) {
            editor.updateWindowControls(separate);
        }
    }

    private void updateBackgroundWindowControls(boolean allowCustom, boolean fromUser) {
        if (background != null) {
            background.updateBackgroundControls(allowCustom, fromUser);
        }
    }

    private void updatePreviewStatus() {
        if (previewError != null) {
            previewStatus.setText(previewError);
            previewStatus.setTextColor(Ui.ERROR);
        } else {
            previewStatus.setText(previewConfig.rpmGauge ? R.string.rpm_demo
                    : tabs.get(TAB_GAUGES).isSelected() ? R.string.gauges_off : R.string.preview_hint);
            previewStatus.setTextColor(Ui.TEXT_SECONDARY);
        }
    }

    private void refreshPreview() {
        if (!ready || syncing) {
            return;
        }
        try {
            previewConfig = readConfig();
            saveConfig(); // Корректный черновик (позиция после перетаскивания) не теряется.
            previewError = null;
        } catch (IllegalArgumentException e) {
            previewError = getString(R.string.preview_invalid, e.getMessage());
        }
        updatePreviewStatus();
        preview.update(previewConfig, previewError == null);
        paintInfoIndicators();
        paintFonts();
        if (SceneService.isActive(this) && !dirty) {
            dirty = true;
            setPill(getString(R.string.pill_dirty), PENDING);
        }
    }

    private void showScene() {
        final SceneConfig config;
        try {
            config = readConfig();
            if (config.host.isEmpty()) {
                throw new IllegalArgumentException(getString(R.string.error_host));
            }
            // /tmp на QNX чистится при загрузке — без telnet демонов не будет.
            if (config.password.isEmpty()) {
                throw new IllegalArgumentException(getString(R.string.error_password));
            }
        } catch (IllegalArgumentException e) {
            status.setText(getString(R.string.status_not_applied, e.getMessage()));
            status.setTextColor(Ui.ERROR);
            return;
        }
        saveConfig();
        if (!config.anyEnabled()) {
            stopScene();
            return;
        }
        if (config.androidMask != 0 && ClusterOverlay.display(this) == null) {
            Toast.makeText(this, R.string.android_no_display, Toast.LENGTH_LONG).show();
            status.setText(R.string.android_no_display);
            status.setTextColor(Ui.ERROR);
            return;
        }
        if (config.androidMask != 0 && !Settings.canDrawOverlays(this)) {
            status.setText(R.string.android_permission);
            status.setTextColor(Ui.ERROR);
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(this, R.string.android_permission, Toast.LENGTH_LONG).show();
            }
            return;
        }
        dirty = false;
        setPill(getString(R.string.pill_starting), Ui.ACCENT);
        SceneService.apply(this, config);
    }

    private void stopScene() {
        dirty = false;
        SceneService.stop(this);
        status.setText(SceneService.isRunning() ? R.string.status_stopping : R.string.pill_idle);
        status.setTextColor(Ui.TEXT_SECONDARY);
        setPill(getString(R.string.pill_idle), Ui.TEXT_SECONDARY);
    }

    /** Состояние сервиса — на главном потоке. */
    private void onSceneState(String state) {
        AppearanceProfile applied = DriveProfiles.applied(prefs());
        if (SceneService.isActive(this) && applied != null && applied != AppearanceProfile.current(prefs())) {
            state = state + " · На приборке «" + applied.label(this) + "»";
        }
        status.setText(state);
        // Шрифт приборки мог только что загрузиться с QNX.
        paintFonts();
        boolean failed = state.startsWith("Ошибка") || state.contains("потеряна");
        status.setTextColor(failed ? Ui.ERROR : Ui.TEXT_SECONDARY);
        if (dirty) {
            return;
        }
        if (state.startsWith("Отправлено") || state.startsWith("Рисунок обновлён")) {
            setPill(getString(R.string.pill_shown), Ui.OK);
        } else if (failed) {
            setPill(getString(state.contains("повтор") ? R.string.pill_error_retry
                    : R.string.pill_error), Ui.ERROR);
        } else if (state.startsWith("Остановлено") || state.startsWith("Не подключено")) {
            setPill(getString(R.string.pill_idle), Ui.TEXT_SECONDARY);
        } else {
            setPill(getString(R.string.pill_starting), Ui.ACCENT);
        }
    }

    private void setPill(String text, int color) {
        pill.setText(text);
        pill.setTextColor(color);
        GradientDrawable d = Ui.rounded((color & 0x00ffffff) | 0x22000000, dp(16));
        d.setStroke(dp(1), (color & 0x00ffffff) | 0x66000000);
        pill.setBackground(d);
    }

    private void saveConfig() {
        SharedPreferences.Editor edit = prefs().edit();
        edit.putString("host", host.getText().toString().trim());
        edit.putString("password", password.getText().toString());
        edit.putBoolean(SceneService.KEY_BOOT, boot.isChecked());
        edit.putBoolean(KEY_UNRESTRICTED, unrestricted.isChecked());
        edit.putInt(SceneConfig.singleLayer(Vehicle.current()) ? "cityMaskShape" : "atlasMaskShape", maskShape);
        edit.putBoolean(KEY_DIRECT_CAR, !useGib.isChecked());
        informationPlacement.save(edit);
        gaugeEditor.save(edit);
        for (LayerEditor editor : editors.values()) {
            editor.save(edit);
        }
        edit.putBoolean("temp.cabin", tempCabin.isChecked())
                .putBoolean("temp.outside", tempOutside.isChecked())
                .putBoolean("temp.icons", tempIcons.isChecked())
                .putBoolean("temp.plate", tempPlate.isChecked())
                .putInt("temp.font", tempFont.font)
                .putString("temp.fontFile", tempFont.file);
        edit.putBoolean("fuel.liters", fuelLiters.isChecked())
                .putBoolean("fuel.free", fuelFree.isChecked())
                .putBoolean("fuel.plate", fuelPlate.isChecked())
                .putInt("fuel.font", fuelFont.font)
                .putString("fuel.fontFile", fuelFont.file)
                .putString("fuel.labelLiters", fuelLabelLiters.getText().toString())
                .putString("fuel.labelFree", fuelLabelFree.getText().toString())
                .putBoolean("fuel.units", fuelUnits.isChecked())
                .putString("fuel.digits", fuelDigits.getText().toString())
                .putBoolean("fuel.stacked", fuelStacked.isChecked())
                .putString("fuel.gapH", fuelGapH.getText().toString())
                .putString("fuel.gapV", fuelGapV.getText().toString())
                .putString("fuel.multiplier", fuelMultiplier.getText().toString())
                .putString("fuel.offset", fuelOffset.getText().toString());
        for (SceneConfig.ParticleKind kind : SceneConfig.ParticleKind.values()) {
            int i = kind.ordinal();
            edit.putBoolean(kind.key + "Enabled", particleSwitch[i].isChecked())
                    .putInt(kind.key, particleDensity[i].getProgress())
                    .putInt(kind.key + "Size", particleSize[i].getProgress())
                    .putInt(kind.key + "Speed", particleSpeed[i].getProgress());
        }
        edit.putBoolean("seconds", seconds.isChecked()).putBoolean("plate", plate.isChecked())
                .putInt("clockFont", clockFont.font)
                .putString("clockFontFile", clockFont.file)
                .putBoolean("grid", grid.isChecked()).putInt("androidMask", androidMask)
                .putBoolean("rpmGauge", rpmGauge.isChecked())
                .putBoolean("urbanScale", urbanScale.isChecked())
                .putInt("gaugeStyle", gaugeStyle)
                .putInt("gaugeTheme", gaugeTheme)
                .putBoolean("shadeEnabled", shadeEnabled.isChecked())
                .putInt("cyberColor", cyberColor).putInt("cyberLength", cyberLength.getProgress())
                .putBoolean("fogEnabled", fogEnabled.isChecked())
                .putInt("fog", fog.getProgress()).putInt("fogSpeed", fogSpeed.getProgress())
                .putBoolean("snowEnabled", snowfall.isChecked())
                .putBoolean("firefliesEnabled", fireflyEffect.isChecked())
                .putInt("fireflies", fireflies.getProgress())
                .putInt("fireflySize", fireflySize.getProgress()).putInt("fireflySpeed", fireflySpeed.getProgress())
                .putInt("edgeShade", edgeShade.getProgress()).putInt("shadeWidth", shadeWidth.getProgress())
                .putInt("snow", snow.getProgress())
                .putInt("snowSize", snowSize.getProgress()).putInt("snowSpeed", snowSpeed.getProgress())
                .putBoolean("shadeLeft", shadeLeft.isChecked()).putBoolean("shadeRight", shadeRight.isChecked())
                .putBoolean("shadeTop", shadeTop.isChecked()).putBoolean("shadeBottom", shadeBottom.isChecked())
                .putString("alpha", String.valueOf(alpha.getProgress())).putString("fill", fill).apply();
    }

    // ---- Фоновые картинки ----

    private void rebuildFills() {
        fills.removeAllViews();
        for (int i = 0; i < Backgrounds.PRESETS.length; i++) {
            String id = Backgrounds.PRESETS[i];
            Bitmap image = Backgrounds.isImage(id) ? Backgrounds.thumbnail(id, dp(150)) : preset(id);
            fills.addView(fillTile(id, Backgrounds.LABELS[i], image, null));
        }
        for (File file : Backgrounds.userImages(this)) {
            String id = Backgrounds.FILE + file.getAbsolutePath();
            fills.addView(fillTile(id, null, Backgrounds.thumbnail(id, dp(150)), file));
        }
        TextView add = Ui.text(this, R.string.background_add, 14, Ui.TEXT);
        add.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        add.setGravity(Gravity.CENTER);
        GradientDrawable d = Ui.rounded(Ui.SURFACE_RAISED, dp(8));
        d.setStroke(dp(1), 0x55ffffff, dp(6), dp(4));
        add.setBackground(d);
        add.setContentDescription(getString(R.string.background_add_description));
        add.setOnClickListener(v -> openGallery());
        fills.addView(add, new LinearLayout.LayoutParams(dp(120), dp(64)));
        if (!Backgrounds.isImage(fill) || (fill.startsWith(Backgrounds.FILE)
                && !new File(fill.substring(Backgrounds.FILE.length())).exists())) {
            fill = Backgrounds.GRADIENT;
        }
        markFill();
    }

    private Bitmap preset(String id) {
        Bitmap bitmap = Bitmap.createBitmap(dp(120), dp(64), Bitmap.Config.ARGB_8888);
        Backgrounds.draw(new Canvas(bitmap), id, 0, bitmap.getWidth(), bitmap.getHeight());
        return bitmap;
    }

    private View fillTile(String id, String title, Bitmap image, File file) {
        FrameLayout tile = new FrameLayout(this);
        tile.setTag(id);
        tile.setPadding(dp(3), dp(3), dp(3), dp(3));
        ImageView picture = new ImageView(this);
        picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
        picture.setImageBitmap(image);
        picture.setClipToOutline(true);
        picture.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(6)));
        tile.addView(picture, new FrameLayout.LayoutParams(-1, -1));
        if (title != null) {
            TextView caption = Ui.text(this, title, 12, Ui.TEXT);
            caption.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            caption.setShadowLayer(4, 0, 1, Color.BLACK);
            caption.setPadding(dp(8), 0, 0, dp(5));
            tile.addView(caption, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START));
        }
        tile.setContentDescription(title != null ? getString(R.string.background_preset, title)
                : getString(R.string.background_own));
        tile.setOnClickListener(v -> {
            fill = id;
            markFill();
            refreshPreview();
        });
        if (file != null) {
            tile.setOnLongClickListener(v -> {
                sized(new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setMessage(R.string.background_delete)
                        .setPositiveButton(R.string.background_delete_confirm, (d, w) -> {
                            if (!file.delete()) {
                                status.setText(getString(R.string.background_delete_failed,
                                        file.getName()));
                            }
                            rebuildFills();
                            refreshPreview();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show());
                return true;
            });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(120), dp(64));
        lp.rightMargin = dp(8);
        tile.setLayoutParams(lp);
        return tile;
    }

    private void markFill() {
        for (int i = 0; i < fills.getChildCount(); i++) {
            View tile = fills.getChildAt(i);
            boolean on = fill.equals(tile.getTag());
            if (tile instanceof FrameLayout) {
                GradientDrawable d = Ui.rounded(Color.TRANSPARENT, dp(9));
                d.setStroke(dp(on ? 3 : 1), on ? Ui.ACCENT : 0x22ffffff);
                tile.setForeground(d);
            }
        }
    }

    private void openGallery() {
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.READ_EXTERNAL_STORAGE}, READ_IMAGES);
            return;
        }
        ImageGallery.show(this, this::openSystemPicker, this::importImage);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (code == READ_FONTS && fontTarget != null) {
            // Без разрешения «Загрузки» не видны, но импортированные и выбор файлов остаются.
            showFonts(fontTarget);
            return;
        }
        if (code != READ_IMAGES) {
            return;
        }
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            ImageGallery.show(this, this::openSystemPicker, this::importImage);
        } else {
            openSystemPicker();
        }
    }

    private void openSystemPicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(intent,
                    getString(R.string.background_chooser)), PICK_IMAGE);
        } catch (ActivityNotFoundException e) {
            status.setText(getString(R.string.background_no_picker,
                    getExternalFilesDir("backgrounds")));
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code >= PICK_BINARY && code < PICK_BINARY + slotButtons.length
                && result == RESULT_OK && data != null && data.getData() != null) {
            selectBinary(code - PICK_BINARY);
            runBinary(CustomBinary.Action.IMPORT, data.getData());
        }
        if (code == PICK_IMAGE && result == RESULT_OK && data != null && data.getData() != null) {
            importImage(data.getData());
        }
        if (code == PICK_FONT && result == RESULT_OK && data != null && data.getData() != null
                && fontTarget != null) {
            Uri uri = data.getData();
            importFont(fontTarget, () -> UserFonts.importUri(this, uri));
        }
        if (code == PICK_SETTINGS && result == RESULT_OK && data != null && data.getData() != null) {
            readSettings(data.getData());
        }
    }

    private void importImage(Uri uri) {
        status.setText(R.string.background_loading);
        new Thread(() -> {
            try {
                File file = Backgrounds.importImage(this, uri);
                runOnUiThread(() -> {
                    fill = Backgrounds.FILE + file.getAbsolutePath();
                    rebuildFills();
                    refreshPreview();
                    status.setText(R.string.background_added);
                });
            } catch (Exception e) {
                Log.w("AtlasDim", "import " + uri, e);
                runOnUiThread(() -> status.setText(getString(R.string.background_failed,
                        e.getMessage())));
            }
        }, "atlasdim-import").start();
    }

    // ---- Шрифт цифр ----

    /** Пикер, для которого открыт выбор своего шрифта (результат приходит в Activity). */
    private FontPicker fontTarget;

    private void paintFonts() {
        clockFont.paint();
        fuelFont.paint();
        tempFont.paint();
        for (SceneConfig.Kind kind : SceneConfig.TELEMETRY) {
            editors.get(kind).font.paint();
        }
    }

    private interface FontImport {
        String run() throws IOException;
    }

    private void openFonts(FontPicker picker) {
        fontTarget = picker;
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.READ_EXTERNAL_STORAGE}, READ_FONTS);
            return;
        }
        showFonts(picker);
    }

    private void showFonts(FontPicker picker) {
        sized(UserFonts.show(this, picker.file, picker::choose,
                found -> importFont(picker, () -> UserFonts.importFile(found)),
                name -> sized(new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setMessage(getString(R.string.font_user_delete, name))
                        .setPositiveButton(R.string.background_delete_confirm, (d, w) -> {
                            if (!UserFonts.delete(name)) {
                                status.setText(getString(R.string.background_delete_failed, name));
                            }
                            paintFonts();
                            refreshPreview();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show()),
                this::allowDownloads, this::openFontPicker));
    }

    /** Экран «Доступ ко всем файлам» для AtlasDim; без него — общий список приложений. */
    private void allowDownloads() {
        Intent app = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + getPackageName()));
        Intent all = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
        for (Intent intent : new Intent[] {app, all}) {
            try {
                startActivity(intent);
                status.setText(R.string.font_user_allow_back);
                return;
            } catch (ActivityNotFoundException e) {
                // Следующий вариант.
            }
        }
        status.setText(getString(R.string.font_user_allow_adb, getPackageName()));
    }

    private void openFontPicker() {
        // MIME у шрифтов разный (font/ttf, application/x-font-ttf, octet-stream) — берём любой файл.
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(intent,
                    getString(R.string.font_user_title)), PICK_FONT);
        } catch (ActivityNotFoundException e) {
            status.setText(getString(R.string.font_user_no_picker, getExternalFilesDir("fonts")));
        }
    }

    private void importFont(FontPicker picker, FontImport task) {
        status.setText(R.string.font_user_loading);
        new Thread(() -> {
            try {
                String name = task.run();
                runOnUiThread(() -> {
                    picker.choose(name);
                    // Тот же файл мог быть выбран и в другом пикере: перерисовать все.
                    paintFonts();
                    status.setText(R.string.font_user_added);
                });
            } catch (Exception e) {
                Log.w("AtlasDim", "import font", e);
                runOnUiThread(() -> status.setText(getString(R.string.font_user_failed,
                        e.getMessage())));
            }
        }, "atlasdim-font").start();
    }

    /**
     * Системный, одно из начертаний GeelyBCTF штатной приборки или свой файл;
     * под выбором — загружен ли он.
     */
    private final class FontPicker {
        private final int[] names = {R.string.font_system, R.string.font_regular,
                R.string.font_medium, R.string.font_bold, R.string.font_user};
        private final TextView[] segments = new TextView[names.length];
        private final TextView hint;
        int font;
        String file;

        FontPicker(LinearLayout parent, int initial, String initialFile) {
            font = initial >= 0 && initial < names.length ? initial : ClusterFont.SYSTEM;
            file = initialFile == null ? "" : initialFile;
            parent.addView(label(R.string.font_title));
            LinearLayout row = new LinearLayout(MainActivity.this);
            for (int i = 0; i < names.length; i++) {
                int value = i;
                segments[i] = Ui.segment(MainActivity.this, names[i]);
                segments[i].setOnClickListener(v -> {
                    if (value == ClusterFont.USER) {
                        // Повторное нажатие тоже открывает список: так меняют файл.
                        openFonts(this);
                        return;
                    }
                    font = value;
                    paint();
                    refreshPreview();
                });
                Ui.addSegment(row, segments[i]);
            }
            parent.addView(row, margin(6));
            hint = hint("");
            parent.addView(hint);
            paint();
        }

        void choose(String name) {
            font = ClusterFont.USER;
            file = name;
            paint();
            refreshPreview();
        }

        void paint() {
            boolean cityray = Vehicle.cityray(Vehicle.current());
            if (!ClusterFont.allowed(font, Vehicle.current())) {
                font = ClusterFont.SYSTEM;
                file = "";
            }
            segments[ClusterFont.REGULAR].setText(cityray
                    ? R.string.font_cityray_panel : R.string.font_regular);
            for (int i = 0; i < segments.length; i++) {
                segments[i].setVisibility(!cityray || ClusterFont.allowed(i, Vehicle.current())
                        ? View.VISIBLE : View.GONE);
                Ui.setSegmentSelected(MainActivity.this, segments[i], i == font);
            }
            if (font == ClusterFont.USER) {
                hint.setText(UserFonts.exists(file) ? getString(R.string.font_user_hint, file)
                        : getString(R.string.font_user_missing_hint));
            } else if (cityray && font == ClusterFont.REGULAR) {
                hint.setText(ClusterFont.saved(font, Vehicle.current())
                        ? R.string.font_cityray_saved_hint : R.string.font_cityray_missing_hint);
            } else {
                hint.setText(font == ClusterFont.SYSTEM ? R.string.font_system_hint
                        : ClusterFont.saved(font, Vehicle.current()) ? R.string.font_saved_hint : R.string.font_missing_hint);
            }
        }
    }

    // ---- Редактор слоя ----

    private final class CaptionEditor {
        private final LinearLayout controls;
        private final EditText text;
        private final LinearLayout textRow;
        private final LinearLayout position;
        private final TextView[] modes = new TextView[SceneConfig.CaptionMode.values().length];
        private final TextView[] sides = new TextView[SceneConfig.CaptionSide.values().length];
        private SceneConfig.CaptionMode mode;
        private SceneConfig.CaptionSide side;

        CaptionEditor(LinearLayout parent, SharedPreferences prefs, String key, SceneConfig.Layer defaults) {
            mode = SceneConfig.CaptionMode.read(prefs.getInt(key + "captionMode", -1),
                    prefs.getBoolean(key + "caption", true));
            side = SceneConfig.CaptionSide.read(prefs.getInt(key + "captionSide", defaults.captionSide.ordinal()));
            controls = column();
            parent.addView(controls);
            controls.addView(label(R.string.telemetry_caption));
            LinearLayout modeRow = new LinearLayout(MainActivity.this);
            int[] modeLabels = {R.string.telemetry_caption_text, R.string.telemetry_caption_icon,
                    R.string.telemetry_caption_none};
            for (SceneConfig.CaptionMode item : SceneConfig.CaptionMode.values()) {
                int index = item.ordinal();
                modes[index] = Ui.segment(MainActivity.this, modeLabels[index]);
                modes[index].setOnClickListener(v -> {
                    mode = item;
                    paint();
                    refreshPreview();
                });
                Ui.addSegment(modeRow, modes[index]);
            }
            controls.addView(modeRow, margin(6));

            textRow = column();
            controls.addView(textRow);
            String saved = SceneConfig.captionText(prefs.getString(key + "captionText", defaults.captionText));
            text = field(textRow, R.string.telemetry_caption_label, saved, InputType.TYPE_CLASS_TEXT);
            text.setFilters(new InputFilter[] {new InputFilter.LengthFilter(SceneConfig.CAPTION_MAX)});

            position = column();
            controls.addView(position);
            position.addView(label(R.string.telemetry_caption_side));
            LinearLayout sideRow = new LinearLayout(MainActivity.this);
            int[] sideLabels = {R.string.telemetry_caption_left, R.string.telemetry_caption_right,
                    R.string.telemetry_caption_above, R.string.telemetry_caption_below};
            for (SceneConfig.CaptionSide item : SceneConfig.CaptionSide.values()) {
                int index = item.ordinal();
                sides[index] = Ui.segment(MainActivity.this, sideLabels[index]);
                sides[index].setOnClickListener(v -> {
                    side = item;
                    paint();
                    refreshPreview();
                });
                Ui.addSegment(sideRow, sides[index]);
            }
            position.addView(sideRow, margin(6));
            paint();
        }

        void setEnabled(boolean enabled) {
            controls.setAlpha(enabled ? 1f : 0.45f);
            text.setEnabled(enabled);
            for (TextView item : modes) {
                item.setEnabled(enabled);
            }
            for (TextView item : sides) {
                item.setEnabled(enabled);
            }
        }

        private void paint() {
            for (int i = 0; i < modes.length; i++) {
                Ui.setSegmentSelected(MainActivity.this, modes[i], i == mode.ordinal());
            }
            for (int i = 0; i < sides.length; i++) {
                Ui.setSegmentSelected(MainActivity.this, sides[i], i == side.ordinal());
            }
            textRow.setVisibility(mode == SceneConfig.CaptionMode.TEXT ? View.VISIBLE : View.GONE);
            position.setVisibility(mode == SceneConfig.CaptionMode.NONE ? View.GONE : View.VISIBLE);
        }

        void read(SceneConfig.Layer layer) {
            layer.captionMode = mode;
            layer.captionSide = side;
            layer.captionText = SceneConfig.captionText(text.getText().toString());
        }

        void save(SharedPreferences.Editor edit, String key) {
            edit.remove(key + "caption").putInt(key + "captionMode", mode.ordinal())
                    .putInt(key + "captionSide", side.ordinal()).putString(key + "captionText", text.getText().toString());
        }
    }

    private Button stepper(String description, String text, Runnable change) {
        Button button = Ui.button(this, text);
        button.setTextSize(20);
        button.setPadding(0, 0, 0, 0);
        button.setContentDescription(description);
        button.setOnClickListener(v -> change.run());
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(44)));
        return button;
    }

    private final class QnxPlacement {
        private final SceneConfig.Layer defaults;
        private final String key;
        private final TextView[] displays = new TextView[2];
        private final TextView zValue;
        private final TextView zHint;
        private final TextView placementHead;
        private final LinearLayout placement;
        private int display;
        private int z;

        QnxPlacement(LinearLayout parent, SceneConfig.Layer defaults) {
            this.defaults = defaults;
            key = defaults.id() + ".";
            SharedPreferences prefs = prefs();
            SceneConfig.Layer saved = new SceneConfig.Layer(defaults.kind);
            saved.display = parse(prefs.getString(key + "display", null), defaults.display);
            saved.z = parse(prefs.getString(key + "z", null), defaults.z);
            if (saved.display < 1 || saved.display > 2 || !prefs.getBoolean(KEY_UNRESTRICTED, false)) {
                SceneConfig.allowPlacement(saved); // Черновик с dpy-3 или прежней раскладкой модели.
            }
            display = saved.display;
            z = saved.z;

            // Экран и z под катом: значения по умолчанию проверены на машине.
            placementHead = label(R.string.layer_display);
            placementHead.setClickable(true);
            placementHead.setPadding(0, dp(8), 0, dp(8));
            parent.addView(placementHead);
            placement = column();
            parent.addView(placement);
            placementHead.setOnClickListener(v -> paintPlacement(placement.getVisibility() != View.VISIBLE));
            LinearLayout segments = new LinearLayout(MainActivity.this);
            int[] names = {R.string.layer_display_1, R.string.layer_display_2};
            for (int i = 0; i < names.length; i++) {
                int value = i + 1;
                TextView segment = Ui.segment(MainActivity.this, names[i]);
                segment.setContentDescription(defaults.label() + ": дисплей " + value);
                segment.setOnClickListener(v -> {
                    display = value;
                    paintSegments();
                    refreshPreview();
                });
                Ui.addSegment(segments, segment);
                displays[i] = segment;
            }
            placement.addView(segments, margin(6));

            LinearLayout zRow = new LinearLayout(MainActivity.this);
            zRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView zTitle = label(R.string.layer_z);
            zTitle.setLayoutParams(new LinearLayout.LayoutParams(dp(90), -2));
            Ui.topMargin(zTitle, 0);
            zRow.addView(zTitle);
            zValue = Ui.heading(MainActivity.this, "", 18);
            zValue.setGravity(Gravity.CENTER);
            zRow.addView(placementStepper("−", -1));
            zRow.addView(zValue, new LinearLayout.LayoutParams(dp(64), -2));
            zRow.addView(placementStepper("+", 1));
            zHint = Ui.text(MainActivity.this, "", 13, Ui.TEXT_SECONDARY);
            zHint.setPadding(dp(12), 0, 0, 0);
            zRow.addView(zHint, new LinearLayout.LayoutParams(0, -2, 1));
            placement.addView(zRow, margin(14));
            placement.addView(hint(getString(R.string.layer_port, defaults.port())));
            zValue.setText(String.valueOf(z));
            paintSegments();
            paintPlacement(defaults.kind != SceneConfig.Kind.INFORMATION
                    && (display != defaults.display || z != defaults.z));
        }

        /** Заголовок ката показывает текущие экран и z и в свёрнутом виде. */
        private void paintPlacement(boolean expanded) {
            setExpanded(placementHead, placement, getString(R.string.layer_placement, display, z), expanded);
        }

        /** Сегменты экрана и подсказка о штатных z именно на выбранном экране. */
        private void paintSegments() {
            for (int i = 0; i < displays.length; i++) {
                Ui.setSegmentSelected(MainActivity.this, displays[i], display == i + 1);
            }
            paintPlacement(placement.getVisibility() == View.VISIBLE);
            boolean single = SceneConfig.singleLayer(Vehicle.current());
            zHint.setText(display == 2 ? single ? R.string.layer_z_hint_dpy2_single
                            : R.string.layer_z_hint_dpy2
                    : defaults.background ? R.string.layer_z_hint_dpy1_background
                    : single ? R.string.layer_z_hint_dpy1_single
                    : R.string.layer_z_hint_dpy1);
        }

        private Button placementStepper(String text, int delta) {
            return stepper(defaults.label() + ": z " + text, text, () -> {
                z = Math.max(-100, Math.min(100, z + delta));
                zValue.setText(String.valueOf(z));
                paintPlacement(true);
                refreshPreview();
            });
        }

        void reset() {
            display = defaults.display;
            z = defaults.z;
            paintSegments();
            zValue.setText(String.valueOf(z));
        }

        void read(SceneConfig.Layer layer) {
            layer.display = display;
            layer.z = z;
        }

        void save(SharedPreferences.Editor edit) {
            edit.putString(key + "display", String.valueOf(display));
            edit.putString(key + "z", String.valueOf(z));
        }
    }

    private final class LayerEditor {
        final String key;
        final Switch enabled;
        final QnxPlacement qnx;
        final View individualPlacement;
        final View backgroundControls;
        final LinearLayout orderRow;
        final TextView orderValue;
        final EditText x;
        final EditText y;
        final EditText w;
        final EditText h;
        final Switch plate;
        final Switch driveGearOnly;
        final CaptionEditor caption;
        final FontPicker font;
        final SceneConfig.Layer defaults;
        int order;

        LayerEditor(LinearLayout parent, SceneConfig.Layer defaults) {
            this.defaults = defaults;
            editors.put(defaults.kind, this);
            key = defaults.id() + ".";
            SharedPreferences prefs = prefs();
            boolean allowBackgroundWindow = prefs.getBoolean(KEY_UNRESTRICTED, false);
            LinearLayout card = card(parent, 0);
            enabled = toggle(card, defaults.label(), prefs.getBoolean(key + "enabled", defaults.enabled));
            enabled.setTextSize(20);
            enabled.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            enabled.setPadding(0, 0, 0, 0);
            enabled.setContentDescription(defaults.label() + ": включить");
            LinearLayout geometryParent;
            if (defaults.background) {
                individualPlacement = null;
                orderRow = null;
                orderValue = null;
                LinearLayout advanced = column();
                backgroundControls = advanced;
                card.addView(advanced);
                qnx = new QnxPlacement(advanced, defaults);
                TextView geometryHead = label(R.string.layer_geometry);
                geometryHead.setClickable(true);
                geometryHead.setPadding(0, dp(8), 0, dp(8));
                advanced.addView(geometryHead);
                LinearLayout geometryBody = column();
                advanced.addView(geometryBody);
                geometryHead.setOnClickListener(v -> setExpanded(geometryHead, geometryBody,
                        getString(R.string.layer_geometry), geometryBody.getVisibility() != View.VISIBLE));
                geometryParent = geometryBody;
                boolean customRect = parse(prefs.getString(key + "x", null), defaults.x) != 0
                        || parse(prefs.getString(key + "y", null), defaults.y) != 0
                        || parse(prefs.getString(key + "w", null), defaults.w) != SceneConfig.WIDTH
                        || parse(prefs.getString(key + "h", null), defaults.h) != SceneConfig.HEIGHT;
                setExpanded(geometryHead, geometryBody, getString(R.string.layer_geometry), customRect);
                advanced.setVisibility(allowBackgroundWindow ? View.VISIBLE : View.GONE);
            } else {
                backgroundControls = null;
                LinearLayout window = column();
                individualPlacement = window;
                card.addView(window);
                qnx = new QnxPlacement(window, defaults);
                order = parse(prefs.getString(key + "order", null),
                        parse(prefs.getString(key + "z", null), defaults.order));
                orderRow = new LinearLayout(MainActivity.this);
                orderRow.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout orderLabel = column();
                orderLabel.addView(Ui.text(MainActivity.this, R.string.info_order, 14, Ui.TEXT));
                orderLabel.addView(hint(R.string.info_order_hint));
                orderRow.addView(orderLabel, new LinearLayout.LayoutParams(0, -2, 1));
                orderValue = Ui.heading(MainActivity.this, String.valueOf(order), 18);
                orderValue.setGravity(Gravity.CENTER);
                orderRow.addView(orderStepper("−", -1));
                orderRow.addView(orderValue, new LinearLayout.LayoutParams(dp(64), -2));
                orderRow.addView(orderStepper("+", 1));
                card.addView(orderRow, margin(6));
                card.addView(label(R.string.layer_geometry));
                geometryParent = card;
            }

            boolean compact = getResources().getConfiguration().screenWidthDp < 480;
            LinearLayout row1 = new LinearLayout(MainActivity.this);
            x = cell(row1, "x", "X", "x", defaults.x);
            LinearLayout yRow = compact && !defaults.background ? new LinearLayout(MainActivity.this) : row1;
            y = cell(yRow, "y", "Y", "y", defaults.y);
            LinearLayout widthRow = new LinearLayout(MainActivity.this);
            LinearLayout heightRow = compact ? new LinearLayout(MainActivity.this) : widthRow;
            String widthLabel = getString(R.string.layer_width);
            String heightLabel = getString(R.string.layer_height);
            w = cell(widthRow, widthLabel, widthLabel, "w", defaults.w);
            h = cell(heightRow, heightLabel, heightLabel, "h", defaults.h);
            geometryParent.addView(row1, margin(6));
            if (yRow != row1) {
                geometryParent.addView(yRow, margin(10));
            }
            geometryParent.addView(widthRow, margin(10));
            if (heightRow != widthRow) {
                geometryParent.addView(heightRow, margin(10));
            }

            LinearLayout quick = new LinearLayout(MainActivity.this);
            if (defaults.background) {
                Ui.addSegment(quick, chip(R.string.place_full,
                        () -> place(0, 0, SceneConfig.WIDTH, SceneConfig.HEIGHT)));
            } else {
                Ui.addSegment(quick, chip(R.string.place_bottom_left,
                        () -> place(40, SceneConfig.HEIGHT - num(h) - 20, -1, -1)));
                Ui.addSegment(quick, chip(R.string.place_center, () -> place((SceneConfig.WIDTH - num(w)) / 2,
                        (SceneConfig.HEIGHT - num(h)) / 2, -1, -1)));
                Ui.addSegment(quick, chip(R.string.place_top_right,
                        () -> place(SceneConfig.WIDTH - num(w) - 40, 20, -1, -1)));
            }
            Ui.addSegment(quick, chip(R.string.place_reset, this::reset));
            geometryParent.addView(quick, margin(10));
            geometryParent.addView(hint(R.string.layer_nudge_step));
            if (defaults.kind.telemetry()) {
                LinearLayout appearance = card(parent, R.string.telemetry_style);
                driveGearOnly = defaults.kind == SceneConfig.Kind.GEAR
                        ? toggle(appearance, R.string.gear_drive_only,
                                prefs.getBoolean(key + "driveGearOnly", false))
                        : null;
                caption = new CaptionEditor(appearance, prefs, key, defaults);
                if (driveGearOnly != null) {
                    caption.setEnabled(!driveGearOnly.isChecked());
                    driveGearOnly.setOnCheckedChangeListener((v, onlyNumber) -> {
                        caption.setEnabled(!onlyNumber);
                        refreshPreview();
                    });
                }
                plate = toggle(appearance, R.string.digits_plate, prefs.getBoolean(key + "plate", false));
                font = new FontPicker(appearance, prefs.getInt(key + "font", ClusterFont.SYSTEM),
                        prefs.getString(key + "fontFile", ""));
            } else {
                caption = null;
                plate = null;
                font = null;
                driveGearOnly = null;
            }
        }

        private ImageButton nudgeButton(int dx, int dy) {
            ImageButton button = new ImageButton(MainActivity.this);
            button.setImageResource(R.drawable.ic_position_arrow);
            button.setColorFilter(Ui.TEXT);
            button.setScaleType(ImageView.ScaleType.CENTER);
            button.setRotation(dx < 0 ? 180 : dy < 0 ? 270 : dy > 0 ? 90 : 0);
            button.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(8)));
            button.setPadding(0, 0, 0, 0);
            button.setContentDescription(defaults.label() + ": сдвиг "
                    + (dx < 0 ? "влево" : dx > 0 ? "вправо"
                    : dy < 0 ? "вверх" : "вниз") + " на 1 пиксель");
            button.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            button.setOnClickListener(v -> nudge(dx, dy));
            return button;
        }

        private Button orderStepper(String text, int delta) {
            return stepper(defaults.label() + ": " + getString(R.string.info_order) + " " + text, text, () -> {
                order = Math.max(-100, Math.min(100, order + delta));
                orderValue.setText(String.valueOf(order));
                refreshPreview();
            });
        }

        private Button dimensionStepper(EditText field, boolean horizontal, int delta) {
            String description = defaults.label() + ": " + (delta < 0 ? "уменьшить " : "увеличить ")
                    + (horizontal ? "ширину" : "высоту") + " на 1 пиксель";
            return stepper(description, delta < 0 ? "−" : "+", () -> {
                int edge = horizontal ? SceneConfig.WIDTH : SceneConfig.HEIGHT;
                int limit = edge - Math.max(0, num(horizontal ? x : y));
                if (limit < 1) {
                    return;
                }
                int current = num(field);
                int next = (int) Math.max(1, Math.min(limit, (long) current + delta));
                if (next != current) {
                    field.setText(String.valueOf(next));
                }
            });
        }

        private void updateWindowControls(boolean separate) {
            if (individualPlacement != null) {
                individualPlacement.setVisibility(separate ? View.VISIBLE : View.GONE);
                orderRow.setVisibility(separate ? View.GONE : View.VISIBLE);
            }
        }

        private void updateBackgroundControls(boolean allowCustom, boolean resetIfHidden) {
            if (backgroundControls != null) {
                backgroundControls.setVisibility(allowCustom ? View.VISIBLE : View.GONE);
                if (!allowCustom && resetIfHidden) {
                    qnx.reset();
                    setGeometry(new SceneConfig.Layer(defaults.kind));
                }
            }
        }

        private void nudge(int dx, int dy) {
            int maxX = Math.max(0, SceneConfig.WIDTH - Math.max(1, num(w)));
            int maxY = Math.max(0, SceneConfig.HEIGHT - Math.max(1, num(h)));
            int nextX = Math.max(0, Math.min(maxX, num(x) + dx));
            int nextY = Math.max(0, Math.min(maxY, num(y) + dy));
            if (nextX == num(x) && nextY == num(y)) {
                return;
            }
            syncing = true;
            x.setText(String.valueOf(nextX));
            y.setText(String.valueOf(nextY));
            syncing = false;
            refreshPreview();
        }

        /** Экран, z и геометрия — как при установке; включённость не меняется. */
        private void reset() {
            SceneConfig.Layer initial = new SceneConfig.Layer(defaults.kind);
            qnx.reset();
            order = initial.order;
            if (orderValue != null) {
                orderValue.setText(String.valueOf(order));
            }
            setGeometry(initial);
        }


        private int num(EditText field) {
            return parse(field.getText().toString(), 0);
        }

        private void place(int px, int py, int pw, int ph) {
            syncing = true;
            if (pw > 0) {
                w.setText(String.valueOf(pw));
                h.setText(String.valueOf(ph));
            }
            x.setText(String.valueOf(Math.max(0, px)));
            y.setText(String.valueOf(Math.max(0, py)));
            syncing = false;
            refreshPreview();
        }

        void setGeometry(SceneConfig.Layer layer) {
            syncing = true;
            x.setText(String.valueOf(layer.x));
            y.setText(String.valueOf(layer.y));
            w.setText(String.valueOf(layer.w));
            h.setText(String.valueOf(layer.h));
            syncing = false;
            refreshPreview();
        }

        private EditText cell(LinearLayout row, String description, String title, String name, int value) {
            LinearLayout box = column();
            box.addView(Ui.text(MainActivity.this, title, 12, Ui.TEXT_SECONDARY));
            EditText edit = new EditText(MainActivity.this);
            styleField(edit, description, prefs().getString(key + name, String.valueOf(value)), NUMBER);
            boolean position = "x".equals(name) || "y".equals(name);
            boolean horizontal = "x".equals(name) || "w".equals(name);
            if (!position || !defaults.background) {
                LinearLayout controls = new LinearLayout(MainActivity.this);
                controls.setGravity(Gravity.CENTER_VERTICAL);
                controls.addView(position ? nudgeButton(horizontal ? -1 : 0, horizontal ? 0 : -1)
                        : dimensionStepper(edit, horizontal, -1));
                LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(0, -2, 1);
                fieldParams.setMargins(dp(4), 0, dp(4), 0);
                edit.setGravity(Gravity.CENTER);
                controls.addView(edit, fieldParams);
                controls.addView(position ? nudgeButton(horizontal ? 1 : 0, horizontal ? 0 : 1)
                        : dimensionStepper(edit, horizontal, 1));
                box.addView(controls, margin(4));
            } else {
                box.addView(edit, margin(4));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (row.getChildCount() > 0) {
                lp.leftMargin = dp(8);
            }
            row.addView(box, lp);
            return edit;
        }

        void read(SceneConfig.Layer layer) {
            layer.enabled = enabled.isChecked();
            qnx.read(layer);
            if (orderValue != null) {
                layer.order = order;
            }
            if (font != null) {
                caption.read(layer);
                layer.plate = plate.isChecked();
                layer.font = font.font;
                layer.fontFile = font.file;
            }
            if (driveGearOnly != null) {
                layer.driveGearOnly = driveGearOnly.isChecked();
            }
            if (layer.enabled) readGeometry(layer);
        }

        void readGeometry(SceneConfig.Layer layer) {
            layer.x = number(x, layer.label() + ": x");
            layer.y = number(y, layer.label() + ": y");
            layer.w = number(w, layer.label() + ": ширина");
            layer.h = number(h, layer.label() + ": высота");
        }

        void save(SharedPreferences.Editor edit) {
            edit.putBoolean(key + "enabled", enabled.isChecked());
            qnx.save(edit);
            if (orderValue != null) {
                edit.putString(key + "order", String.valueOf(order));
            }
            edit.putString(key + "x", x.getText().toString());
            edit.putString(key + "y", y.getText().toString());
            edit.putString(key + "w", w.getText().toString());
            edit.putString(key + "h", h.getText().toString());
            if (font != null) {
                caption.save(edit, key);
                edit.putBoolean(key + "plate", plate.isChecked());
                edit.putInt(key + "font", font.font);
                edit.putString(key + "fontFile", font.file);
            }
            if (driveGearOnly != null) {
                edit.putBoolean(key + "driveGearOnly", driveGearOnly.isChecked());
            }
        }
    }

    // ---- Общие элементы ----

    private EditText formulaCell(LinearLayout row, int title, String value, int type) {
        LinearLayout box = column();
        box.addView(Ui.text(this, title, 12, Ui.TEXT_SECONDARY));
        EditText edit = new EditText(this);
        styleField(edit, "Топливо: " + getString(title).toLowerCase(Locale.ROOT), value, type);
        box.addView(edit, margin(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) {
            lp.leftMargin = dp(8);
        }
        row.addView(box, lp);
        return edit;
    }

    private double decimal(EditText field, String label) {
        String text = field.getText().toString().trim().replace(',', '.');
        int dot = text.indexOf('.');
        if (dot >= 0 && text.length() - dot - 1 > Fuel.DECIMALS) {
            throw new IllegalArgumentException(label + ": не больше " + Fuel.DECIMALS
                    + " знаков после запятой");
        }
        try {
            double value = Double.parseDouble(text);
            if (Double.isFinite(value)) {
                return value;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException(label + ": введите число, например 0.5");
    }

    private int number(EditText field, String label) {
        try {
            return Integer.parseInt(field.getText().toString().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + ": введите целое число");
        }
    }

    private static int parse(String text, int fallback) {
        try {
            return text == null ? fallback : Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private SharedPreferences prefs() {
        return SceneService.prefs(this);
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    /** Карточка Atlas с заголовком; {@code title} 0 — без заголовка. */
    private LinearLayout card(LinearLayout parent, int title) {
        LinearLayout card = Ui.card(this);
        if (title != 0) {
            card.addView(Ui.heading(this, title, 20));
        }
        parent.addView(card);
        return card;
    }

    /** Скругляет углы предпросмотра. */
    private View rounded(View view) {
        view.setBackground(Ui.rounded(Color.BLACK, dp(8)));
        view.setClipToOutline(true);
        return view;
    }

    /** Цветная метка слоя — тот же цвет, что у его рамки в предпросмотре. */
    private GradientDrawable dot(int color) {
        GradientDrawable d = Ui.rounded(color, dp(3));
        d.setBounds(0, 0, dp(10), dp(10));
        return d;
    }

    private TextView label(int text) {
        TextView view = Ui.text(this, text, 14, Ui.TEXT_SECONDARY);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        Ui.topMargin(view, 14);
        return view;
    }

    private TextView hint(int text) {
        return hint(getString(text));
    }

    private TextView hint(String text) {
        TextView view = Ui.text(this, text, 13, Ui.TEXT_SECONDARY);
        view.setLineSpacing(0, 1.15f);
        Ui.topMargin(view, 6);
        return view;
    }

    private void styleField(EditText edit, String description, String value, int type) {
        edit.setInputType(type);
        edit.setTypeface(Typeface.DEFAULT); // Пароль иначе получает моноширинный шрифт.
        edit.setText(value);
        edit.setTextColor(Ui.TEXT);
        edit.setHintTextColor(Ui.TEXT_SECONDARY);
        edit.setTextSize(16);
        edit.setSingleLine(true);
        edit.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(8)));
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        edit.setContentDescription(description);
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                refreshPreview();
            }
            @Override public void afterTextChanged(Editable s) { }
        });
    }

    private EditText field(LinearLayout parent, int title, String value, int type) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.text(this, title, 14, Ui.TEXT), new LinearLayout.LayoutParams(dp(130), -2));
        EditText edit = new EditText(this);
        styleField(edit, getString(title), value, type);
        row.addView(edit, new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(row, margin(8));
        return edit;
    }

    private Switch toggle(LinearLayout parent, int text, boolean checked) {
        return toggle(parent, getString(text), checked);
    }

    private Switch toggle(LinearLayout parent, String text, boolean checked) {
        Switch view = new Switch(this);
        view.setText(text);
        view.setTextColor(Ui.TEXT);
        view.setTextSize(15);
        view.setChecked(checked);
        view.setPadding(0, dp(10), 0, dp(4));
        view.setOnCheckedChangeListener((v, value) -> refreshPreview());
        if (parent.getOrientation() == LinearLayout.HORIZONTAL) {
            Ui.addSegment(parent, view);
        } else {
            parent.addView(view, new LinearLayout.LayoutParams(-1, -2));
        }
        return view;
    }

    /** Быстрое действие; в строку добавляется {@link Ui#addSegment} равной долей. */
    private Button chip(int text, Runnable action) {
        Button view = Ui.button(this, text);
        view.setTextSize(13);
        view.setPadding(dp(6), dp(8), dp(6), dp(8));
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private LinearLayout.LayoutParams margin(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        return lp;
    }

    /** Масштаб Activity расширяет диалоги за край экрана. */
    void sized(AlertDialog dialog) {
        int screen = getResources().getDisplayMetrics().widthPixels;
        dialog.getWindow().setLayout(Math.min(screen - dp(48), dp(640)),
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
