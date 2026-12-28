package com.mmwtl.atlasdim;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Comparator;
import java.util.EnumMap;

/** Настройки одной композиции. При запуске сессия получает отдельную копию. */
final class SceneConfig {
    static final int WIDTH = 1920;
    static final int HEIGHT = 532;
    /** z штатного слоя приборов cluster-hmi на dpy-1: фон всегда ниже. */
    static final int CLUSTER_Z = 3;
    /** Модель ГУ ({@link Vehicle}): раскладка слоёв и шрифты приборки. */
    final String vehicle;
    // Штатные для наших машин; пароль приходит из local.properties при сборке.
    String host = BuildConfig.QNX_HOST;
    String password = BuildConfig.QNX_PASSWORD;
    final Layer clock;
    final Layer fuel;
    final Layer temp;
    final Layer background;
    final Layer information;
    private final EnumMap<Kind, Layer> layers = new EnumMap<>(Kind.class);
    boolean separateInformation;
    static final boolean DEFAULT_DIRECT_CAR = true;
    /** Датчики напрямую через ECarX API, без GInputBridge. */
    boolean directCar = DEFAULT_DIRECT_CAR;
    /** Без проверок под модель (лампы, слои приборки): только для экспериментов. */
    boolean unrestricted;
    boolean seconds;
    boolean plate = true;
    /** Шрифт цифр: системный или штатной приборки ({@link ClusterFont}), отдельно для часов и топлива. */
    int clockFont = ClusterFont.SYSTEM;
    int fuelFont = ClusterFont.SYSTEM;
    /** Имя импортированного файла для {@link ClusterFont#USER}. */
    String clockFontFile = "";
    String fuelFontFile = "";
    /** Окно фона открыто только для эффектов или шкал, картинка и сетка отключены. */
    boolean effectsOnly;
    boolean grid = true;
    // 0 — обычный вывод, 1…8 — режимы open_masks() в background_screen.h.
    static final int SINGLE = 1, FOUR = 2, TUNED = 3, STRAIGHT = 4, PREMULTIPLIED = 5, SOURCE_CENTER = 6, EIGHT = 7,
            SIXTEEN = 8;
    // 9…14 — статические маски по форме ClusterGauge, без сплошной подложки.
    static final int LOCAL_GAUGES = 9;
    static final int GAUGE_MASKS = 16;
    int maskCount = GAUGE_MASKS;
    static final int MASK_WIDE = 0, MASK_COMPACT = 1, MASK_SLIM = 2, MASK_EXACT = 3;
    int maskShape;
    boolean masksBelow;
    int androidMask;
    boolean rpmGauge;
    boolean urbanScale;
    boolean gaugeTrail, gaugeWelcome;
    boolean switchingProfile; // Только текущий переход, не сохраняется в JSON.
    final GaugeLayout rpmLayout, speedLayout;
    int gaugeStyle;
    int gaugeTheme;
    int color = 0xff10243a;
    int alpha = 255;
    int edgeShade;
    int shadeWidth = 45;
    // Порядок также задаёт раскладку пакета EFFECTS.
    enum ParticleKind {
        RAIN("rain"), LEAVES("leaves"), STARS("stars"), SPARKS("sparks"),
        SAKURA("sakura"), LIGHTNING("lightning"), CYBER("cyber");

        final String key;

        ParticleKind(String key) {
            this.key = key;
        }
    }

    static final class Particles {
        int density;
        int size = 100;
        int speed = 100;
    }

    final Particles[] particles = new Particles[ParticleKind.values().length];
    int cyberColor;
    int cyberLength = 100;
    int fog;
    int fogSpeed = 100;
    int snow;
    int fireflies;
    int fireflySize = 100;
    int fireflySpeed = 100;
    boolean shadeLeft = true;
    boolean shadeRight = true;
    boolean shadeTop = true;
    boolean shadeBottom = true;
    int snowSize = 100;
    int snowSpeed = 100;
    /** Заливка фона: id пресета из {@link Backgrounds} или "file:" + путь к картинке. */
    String fill = Backgrounds.COLOR;
    /** Топливо: показывать залитые и свободные литры, подложка, формула датчика. */
    boolean fuelLiters = true;
    boolean fuelFree = true;
    boolean fuelPlate = true;
    double fuelMultiplier = Fuel.MULTIPLIER;
    double fuelOffset = Fuel.OFFSET;
    /** Свои подписи показателей (пусто — без подписи), друг над другом, разбежка в px. */
    String fuelLabelLiters = FUEL_LABEL_LITERS;
    String fuelLabelFree = FUEL_LABEL_FREE;
    /** «л» после числа и знаков после запятой в показаниях. */
    boolean fuelUnits = true;
    int fuelDigits;
    boolean fuelStacked;
    int fuelGapH = FUEL_GAP_H;
    int fuelGapV = FUEL_GAP_V;
    static final int FUEL_GAP_H = 10;
    static final int FUEL_GAP_V = 4;
    static final int FUEL_GAP_MAX = 500;
    static final String FUEL_LABEL_LITERS = "залито";
    static final String FUEL_LABEL_FREE = "своб.";
    static final int FUEL_LABEL_MAX = 20;
    /** Температура: в салоне, за бортом, иконки салона и улицы, подложка, шрифт. */
    boolean tempCabin = true;
    boolean tempOutside;
    boolean tempIcons = true;
    boolean tempPlate = true;
    int tempFont = ClusterFont.SYSTEM;
    String tempFontFile = "";

    enum Kind {
        BACKGROUND("background", "Фон", 50211),
        INFORMATION("information", "Информация", 50218),
        CLOCK("clock", "Часы", 50210),
        FUEL("fuel", "Топливо", 50212),
        TEMP("temp", "Температура", 50213),
        GEAR("gear", "Передача", 50214),
        COOLANT("coolant", "ОЖ", 50215),
        OIL("oil", "Масло", 50216),
        BATTERY("battery", "АКБ", 50217);

        final String id;
        final String label;
        final int port;

        Kind(String id, String label, int port) {
            this.id = id;
            this.label = label;
            this.port = port;
        }

        boolean telemetry() {
            return ordinal() >= GEAR.ordinal();
        }

        boolean visible() {
            return this != COOLANT && this != OIL;
        }

        String defaultCaption() {
            return this == GEAR ? "КПП" : label;
        }
    }

    static final Kind[] TELEMETRY = {Kind.GEAR, Kind.BATTERY};
    static final Kind[] LEGACY_TELEMETRY = {Kind.GEAR, Kind.COOLANT, Kind.OIL, Kind.BATTERY};
    static final String OLD_TELEMETRY = "telemetry";
    static final int CAPTION_MAX = 32;

    enum CaptionMode {
        TEXT, ICON, NONE;

        static CaptionMode read(int value, boolean legacyCaption) {
            CaptionMode[] modes = values();
            return value >= 0 && value < modes.length ? modes[value] : legacyCaption ? TEXT : NONE;
        }
    }

    enum CaptionSide {
        LEFT, RIGHT, ABOVE, BELOW;

        static CaptionSide read(int value) {
            CaptionSide[] sides = values();
            return value >= 0 && value < sides.length ? sides[value] : LEFT;
        }
    }

    static String captionText(String value) {
        String text = value.replace('\n', ' ').replace('\r', ' ').trim();
        if (text.length() <= CAPTION_MAX) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(CAPTION_MAX - 1)) ? CAPTION_MAX - 1 : CAPTION_MAX;
        return text.substring(0, end);
    }

    /**
     * На Ситирее (G426_J1) приборы и фон — одно окно на dpy-2 с z=3, фон под приборами
     * невозможен; на dpy-1 второе окно ламп с z=9. RESEARCH.md п. 9.
     */
    static boolean singleLayer(String vehicle) {
        return Vehicle.cityray(vehicle);
    }

    /** z контрольных ламп EarlyTT на dpy-1: наши окна всегда ниже. */
    static int lampsZ(String vehicle) {
        return singleLayer(vehicle) ? 9 : 10;
    }

    static final class Layer {
        final Kind kind;
        final String vehicle;
        final boolean background;
        boolean enabled;
        int display;
        int z;
        int x;
        int y;
        int w;
        int h;
        int order;
        boolean plate;
        boolean driveGearOnly;
        CaptionMode captionMode = CaptionMode.TEXT;
        CaptionSide captionSide = CaptionSide.LEFT;
        String captionText;
        int font = ClusterFont.SYSTEM;
        String fontFile = "";

        // Умолчания при установке — раскладка, проверенная на ГУ: часы в левом нижнем углу
        // приборов, фон выключен. Место топлива на ГУ ещё не проверено — выключено.
        Layer(Kind kind) {
            this(kind, Vehicle.current());
        }

        Layer(Kind kind, String vehicle) {
            this.kind = kind;
            this.vehicle = vehicle;
            captionText = kind.defaultCaption();
            background = kind == Kind.BACKGROUND;
            enabled = kind == Kind.CLOCK;
            boolean single = singleLayer(vehicle);
            display = background || single ? 2 : 1;
            int top = single ? CLUSTER_Z + 3 : lampsZ(vehicle);
            // Часы на G636 — z=7, под топливом (8); температура — 6 на обеих моделях.
            int clockZ = single ? top - 1 : top - 3;
            int tempZ = single ? top : top - 4;
            z = background ? 0 : kind == Kind.CLOCK || kind == Kind.INFORMATION ? clockZ
                    : kind == Kind.TEMP ? tempZ : top - 2;
            x = kind == Kind.FUEL ? WIDTH - 300 : kind == Kind.TEMP ? 120 : 0;
            y = background ? 0 : 482;
            w = background ? WIDTH : kind == Kind.CLOCK ? 100 : kind == Kind.TEMP ? 200 : 300;
            h = background ? HEIGHT : 50;
            if (kind.telemetry()) {
                w = 140;
                x = (WIDTH - w * LEGACY_TELEMETRY.length) / 2
                        + w * (kind.ordinal() - Kind.GEAR.ordinal());
                z = single ? top + 1 : CLUSTER_Z + 2;
            }
            order = z;
        }

        // 4921x занят ANHUD (его демон слушает 49210) — берём 5021x.
        int port() {
            return kind.port;
        }

        String id() {
            return kind.id;
        }

        String label() {
            return kind.label;
        }

        void copyFrom(Layer other) {
            enabled = other.enabled;
            display = other.display;
            z = other.z;
            x = other.x;
            y = other.y;
            w = other.w;
            h = other.h;
            order = other.order;
            plate = other.plate;
            driveGearOnly = kind == Kind.GEAR && other.driveGearOnly;
            captionMode = other.captionMode;
            captionSide = other.captionSide;
            captionText = other.captionText;
            font = other.font;
            fontFile = other.fontFile;
        }

        boolean overlaps(Layer other) {
            return x < other.x + other.w && other.x < x + w
                    && y < other.y + other.h && other.y < y + h;
        }

        void validateGeometry() {
            if (!enabled) {
                return;
            }
            if (w <= 0 || w > WIDTH || h <= 0 || h > HEIGHT
                    || x < 0 || x > WIDTH - w || y < 0 || y > HEIGHT - h) {
                throw new IllegalArgumentException(label() + ": окно должно помещаться в 1920×532");
            }
        }

        void validateWindow(boolean unrestricted) {
            if (!enabled) {
                return;
            }
            String prefix = label() + ": ";
            boolean single = singleLayer(vehicle);
            int lamps = lampsZ(vehicle);
            String model = Vehicle.label(vehicle);
            if (display < 1 || display > 2 || z < -100 || z > 100) {
                throw new IllegalArgumentException(prefix + "дисплей 1…2, z −100…100");
            }
            if (unrestricted) {
                return;
            }
            if (single && display == 1) {
                throw new IllegalArgumentException(prefix + "на " + model
                        + " окно на dpy-1 делает приборку чёрной — только dpy-2");
            }
            if (display == 1 && z >= lamps) {
                throw new IllegalArgumentException(prefix + "на dpy-1 z должен быть ниже "
                        + lamps + " (лампы)");
            }
            if (single && z <= CLUSTER_Z) {
                throw new IllegalArgumentException(prefix + "на " + model
                        + " z > " + CLUSTER_Z + ", иначе окно под штатной приборкой");
            }
            if (background && display == 1 && z >= CLUSTER_Z) {
                throw new IllegalArgumentException("Фон на dpy-1: z < 3, чтобы не закрыть штатные приборы");
            }
        }

        JSONObject toJson() throws JSONException {
            JSONObject json = new JSONObject().put("enabled", enabled).put("display", display).put("z", z)
                    .put("x", x).put("y", y).put("w", w).put("h", h);
            if (!background) {
                json.put("order", order);
            }
            if (kind.telemetry()) {
                json.put("plate", plate).put("font", font).put("fontFile", fontFile)
                        .put("captionMode", captionMode.ordinal()).put("captionSide", captionSide.ordinal())
                        .put("captionText", captionText);
            }
            if (kind == Kind.GEAR) {
                json.put("driveGearOnly", driveGearOnly);
            }
            return json;
        }

        void fromJson(JSONObject json) {
            enabled = json.optBoolean("enabled", enabled);
            display = json.optInt("display", display);
            z = json.optInt("z", z);
            x = json.optInt("x", x);
            y = json.optInt("y", y);
            w = json.optInt("w", w);
            h = json.optInt("h", h);
            order = json.optInt("order", z);
            plate = json.optBoolean("plate", plate);
            driveGearOnly = kind == Kind.GEAR && json.optBoolean("driveGearOnly", false);
            captionMode = CaptionMode.read(json.optInt("captionMode", -1),
                    json.optBoolean("caption", captionMode != CaptionMode.NONE));
            captionSide = CaptionSide.read(json.optInt("captionSide", captionSide.ordinal()));
            captionText = SceneConfig.captionText(json.optString("captionText", captionText));
            font = json.optInt("font", font);
            fontFile = json.optString("fontFile", fontFile);
        }
    }

    SceneConfig() {
        this(Vehicle.current());
    }

    SceneConfig(String vehicle) {
        for (int i = 0; i < particles.length; i++) particles[i] = new Particles();
        this.vehicle = Vehicle.valid(vehicle);
        rpmLayout = new GaugeLayout(Vehicle.cityray(this.vehicle));
        speedLayout = new GaugeLayout(Vehicle.cityray(this.vehicle));
        for (Kind kind : Kind.values()) {
            if (kind != Kind.INFORMATION) {
                layers.put(kind, new Layer(kind, this.vehicle));
            }
        }
        clock = layer(Kind.CLOCK);
        fuel = layer(Kind.FUEL);
        temp = layer(Kind.TEMP);
        background = layer(Kind.BACKGROUND);
        information = new Layer(Kind.INFORMATION, this.vehicle);
    }

    SceneConfig(SceneConfig other) {
        this(other.vehicle);
        host = other.host;
        password = other.password;
        for (Layer layer : layers.values()) {
            layer.copyFrom(other.layer(layer.kind));
        }
        information.copyFrom(other.information);
        separateInformation = other.separateInformation;
        seconds = other.seconds;
        plate = other.plate;
        clockFont = other.clockFont;
        fuelFont = other.fuelFont;
        clockFontFile = other.clockFontFile;
        fuelFontFile = other.fuelFontFile;
        effectsOnly = other.effectsOnly;
        grid = other.grid;
        androidMask = other.androidMask;
        rpmGauge = other.rpmGauge;
        urbanScale = other.urbanScale;
        gaugeTrail = other.gaugeTrail;
        gaugeWelcome = other.gaugeWelcome;
        switchingProfile = other.switchingProfile;
        rpmLayout.copyFrom(other.rpmLayout);
        speedLayout.copyFrom(other.speedLayout);
        gaugeStyle = other.gaugeStyle;
        maskCount = other.maskCount;
        maskShape = other.maskShape;
        masksBelow = other.masksBelow;
        gaugeTheme = other.gaugeTheme;
        color = other.color;
        alpha = other.alpha;
        edgeShade = other.edgeShade;
        shadeWidth = other.shadeWidth;
        for (int i = 0; i < particles.length; i++) {
            particles[i].density = other.particles[i].density;
            particles[i].size = other.particles[i].size;
            particles[i].speed = other.particles[i].speed;
        }
        cyberColor = other.cyberColor;
        cyberLength = other.cyberLength;
        fog = other.fog;
        fogSpeed = other.fogSpeed;
        snow = other.snow;
        fireflies = other.fireflies;
        fireflySize = other.fireflySize;
        fireflySpeed = other.fireflySpeed;
        shadeLeft = other.shadeLeft;
        shadeRight = other.shadeRight;
        shadeTop = other.shadeTop;
        shadeBottom = other.shadeBottom;
        snowSize = other.snowSize;
        snowSpeed = other.snowSpeed;
        fill = other.fill;
        fuelLiters = other.fuelLiters;
        fuelFree = other.fuelFree;
        fuelPlate = other.fuelPlate;
        fuelMultiplier = other.fuelMultiplier;
        fuelOffset = other.fuelOffset;
        fuelLabelLiters = other.fuelLabelLiters;
        fuelLabelFree = other.fuelLabelFree;
        fuelUnits = other.fuelUnits;
        fuelDigits = other.fuelDigits;
        fuelStacked = other.fuelStacked;
        fuelGapH = other.fuelGapH;
        fuelGapV = other.fuelGapV;
        tempCabin = other.tempCabin;
        tempOutside = other.tempOutside;
        tempIcons = other.tempIcons;
        tempPlate = other.tempPlate;
        tempFont = other.tempFont;
        tempFontFile = other.tempFontFile;
        unrestricted = other.unrestricted;
        directCar = other.directCar;
    }

    Layer layer(Kind kind) {
        return layers.get(kind);
    }

    /** Редактируемые поля и фон. */
    Layer[] layers() {
        return layers.values().stream().filter(layer -> layer.kind.visible()).toArray(Layer[]::new);
    }

    Layer placementFor(Layer layer) {
        return layer.background || separateInformation ? layer : information;
    }

    Layer[] commonFields() {
        return layers.values().stream()
                .filter(layer -> layer.enabled && !layer.background && layer.kind.visible())
                .sorted(Comparator.comparingInt(layer -> layer.order))
                .toArray(Layer[]::new);
    }

    private Layer informationWindow() {
        Layer window = new Layer(Kind.INFORMATION, vehicle);
        window.display = information.display;
        window.z = information.z;
        int left = WIDTH;
        int top = HEIGHT;
        int right = 0;
        int bottom = 0;
        for (Layer layer : layers.values()) {
            if (layer.enabled && !layer.background && layer.kind.visible()) {
                window.enabled = true;
                left = Math.min(left, layer.x);
                top = Math.min(top, layer.y);
                right = Math.max(right, layer.x + layer.w);
                bottom = Math.max(bottom, layer.y + layer.h);
            }
        }
        if (window.enabled) {
            window.x = left;
            window.y = top;
            window.w = right - left;
            window.h = bottom - top;
        }
        return window;
    }

    /** Физические окна QNX. Прямоугольник общего окна охватывает только включённые поля. */
    Layer[] windows() {
        Layer[] result = separateInformation ? layers() : new Layer[] {background, informationWindow()};
        for (int i = 0; i < result.length; i++) result[i] = physicalWindow(result[i]);
        return result;
    }

    Layer window(Kind kind) {
        if (kind == Kind.INFORMATION) {
            return separateInformation ? null : physicalWindow(informationWindow());
        }
        return kind.visible() && (kind == Kind.BACKGROUND || separateInformation) ? physicalWindow(layer(kind)) : null;
    }

    // У Cityray между штатным окном и эффектами появляются 16 масок.
    // Сдвигаем только физические окна, сохраняя исходные z в профиле.
    private Layer physicalWindow(Layer source) {
        if (!singleLayer(vehicle) || androidMask < LOCAL_GAUGES || source.background
                || !source.enabled || source.display != 2 || source.z <= CLUSTER_Z + 1) return source;
        Layer window = new Layer(source.kind, vehicle);
        window.copyFrom(source);
        window.z += GAUGE_MASKS;
        return window;
    }

    /** Старый экран первого включённого поля и наибольший z полей на этом экране. */
    void inheritInformationPlacement() {
        boolean found = false;
        for (Layer layer : layers()) {
            if (!layer.enabled || layer.background) {
                continue;
            }
            if (!found) {
                information.display = layer.display;
                information.z = layer.z;
                found = true;
            } else if (information.display == layer.display) {
                information.z = Math.max(information.z, layer.z);
            }
        }
    }

    boolean anyEnabled() {
        return clock.enabled || fuel.enabled || temp.enabled || background.enabled || telemetryEnabled();
    }

    boolean telemetryEnabled() {
        for (Kind kind : TELEMETRY) {
            if (layer(kind).enabled) {
                return true;
            }
        }
        return false;
    }

    /** Перенос прямоугольника прежнего окна «Авто» в четыре непересекающихся поля. */
    void splitTelemetry(JSONObject old) {
        Layer legacy = new Layer(Kind.GEAR, vehicle);
        legacy.w *= LEGACY_TELEMETRY.length;
        legacy.fromJson(old);
        int slots = LEGACY_TELEMETRY.length;
        int width = Math.max(slots, Math.min(WIDTH, legacy.w));
        int left = Math.max(0, Math.min(WIDTH - width, legacy.x));
        for (int i = 0; i < slots; i++) {
            Layer field = layer(LEGACY_TELEMETRY[i]);
            field.copyFrom(legacy);
            field.captionText = field.kind.defaultCaption();
            field.x = left + width * i / slots;
            field.w = left + width * (i + 1) / slots - field.x;
        }
    }

    /** Эффекты используют геометрию фона даже без картинки. */
    void prepareBackground() {
        if (singleLayer(vehicle)) {
            // У Cityray нет отдельного фона. Настройки обоев Atlas здесь не применяются.
            background.copyFrom(new Layer(Kind.BACKGROUND, vehicle));
            background.z = CLUSTER_Z + 1;
            androidMask = 0;
            edgeShade = 0;
        }
        if (background.enabled) return;
        boolean shade = edgeShade > 0 && shadeWidth > 0 && (shadeLeft || shadeRight || shadeTop || shadeBottom);
        if (rpmGauge || hasAnimation() || shade) {
            if (rpmGauge) {
                if (!singleLayer(vehicle)) background.copyFrom(new Layer(Kind.BACKGROUND, vehicle));
                androidMask = LOCAL_GAUGES + gaugeStyle;
            }
            effectsOnly = true;
            background.enabled = true;
            grid = false;
            alpha = 255;
        }
    }

    int depositMask() {
        int mask = (snow > 0 ? 1 : 0) | (particles[ParticleKind.RAIN.ordinal()].density > 0 ? 2 : 0)
                | (particles[ParticleKind.LEAVES.ordinal()].density > 0 ? 4 : 0)
                | (particles[ParticleKind.SAKURA.ordinal()].density > 0 ? 8 : 0)
                | (particles[ParticleKind.CYBER.ordinal()].density > 0 ? 16 : 0);
        // Бит 5 — режим Cityray: нижний край для осадков и прозрачный вырез под зону PRND.
        return Vehicle.cityray(vehicle) ? mask | 32 : mask;
    }

    private boolean hasAnimation() {
        for (Particles p : particles) if (p.density > 0) return true;
        return snow > 0 || fireflies > 0 || fog > 0;
    }

    boolean animatedBackground() {
        return background.enabled && hasAnimation();
    }

    boolean nativeBackground() {
        return androidMask != 0 || rpmGauge || animatedBackground();
    }

    void validate() {
        boolean single = singleLayer(vehicle);
        if (background.enabled && !single && Vehicle.cityray(Vehicle.detect())) {
            throw new IllegalArgumentException("Для шкал и эффектов выберите профиль Cityray в разделе «Система»");
        }
        int topZ = single ? background.z : background.z + 1;
        if (rpmGauge && (!background.enabled || background.display != 2
                || androidMask != (effectsOnly ? LOCAL_GAUGES + gaugeStyle : SIXTEEN) || background.x != 0 || background.y != 0
                || background.w != WIDTH || background.h != HEIGHT)) {
            throw new IllegalArgumentException("Для шкал разверните фон на весь экран dpy-2 или выключите обои");
        }
        if (androidMask >= LOCAL_GAUGES) {
            if (!rpmGauge || !effectsOnly || gaugeStyle < 0 || gaugeStyle > ClusterGauge.MATRIX
                    || background.z != (single ? CLUSTER_Z + 1 : 0) || grid) {
                throw new IllegalArgumentException("Для локальных масок нужны шкалы без обоев на штатной позиции dpy-2");
            }
            if (maskShape < MASK_WIDE || maskShape > (single ? MASK_SLIM : MASK_EXACT)) {
                throw new IllegalArgumentException("Недоступная форма подложки");
            }
            if (maskCount < 0 || maskCount > GAUGE_MASKS) {
                throw new IllegalArgumentException("Число масок должно быть от 0 до 16");
            }
            topZ += GAUGE_MASKS;
        } else if (androidMask != 0) {
            if (androidMask < SINGLE || androidMask > SIXTEEN || single || !background.enabled
                    || effectsOnly || background.display != 2) {
                throw new IllegalArgumentException("Для вывода с Android включите фон Atlas на dpy-2");
            }
            if (androidMask == SOURCE_CENTER && (background.w < 2 || background.h < 2)) {
                throw new IllegalArgumentException("Для SOURCE нужен фон от 2 × 2 пикселей");
            }
            if (androidMask == FOUR || androidMask == TUNED) topZ = background.z + 4;
            if (androidMask == EIGHT) topZ = background.z + 8;
            if (androidMask == SIXTEEN) topZ = background.z + 16;
            if (androidMask == SOURCE_CENTER) topZ = background.z + 2;
        }
        if (single && background.enabled && (!effectsOnly || (!rpmGauge && !animatedBackground())
                || background.display != 2 || background.z != CLUSTER_Z + 1 || grid || edgeShade != 0)) {
            throw new IllegalArgumentException("Для Cityray доступны только эффекты и шкалы на dpy-2, z=4");
        }
        if (nativeBackground()) {
            if (topZ > 100 || (background.display == 1 && topZ >= CLUSTER_Z)) {
                throw new IllegalArgumentException(androidMask != 0 ? "Для масок нужен свободный z до 100"
                        : "Для эффектов нужен свободный слой над фоном под приборами");
            }
        }
        for (Layer layer : layers()) {
            layer.validateGeometry();
        }
        Layer[] windows = windows();
        for (Layer window : windows) {
            window.validateWindow(unrestricted);
            if (nativeBackground() && window.enabled && !window.background
                    && (window.display > background.display
                    || (window.display == background.display && window.z <= topZ))) {
                throw new IllegalArgumentException(window.label() + ": разместите выше фона и его слоёв (dpy-"
                        + background.display + ", z=" + topZ + ")");
            }
        }
        for (int i = 0; i < windows.length; i++) {
            for (int j = i + 1; j < windows.length; j++) {
                Layer a = windows[i];
                Layer b = windows[j];
                if (a.enabled && b.enabled && a.display == b.display && a.z == b.z
                        && (!a.kind.telemetry() || !b.kind.telemetry() || a.overlaps(b))) {
                    String hint = a.kind.telemetry() && b.kind.telemetry()
                            ? "выберите разные z или разведите поля по экрану"
                            : "у окон на одном дисплее должны различаться z";
                    throw new IllegalArgumentException(a.label() + " и " + b.label() + ": " + hint);
                }
            }
        }
        if (edgeShade < 0 || edgeShade > 300) {
            throw new IllegalArgumentException("Затемнение краёв: 0…300%");
        }
        if (shadeWidth < 0 || shadeWidth > 100
                || snow < 0 || snow > 100) {
            throw new IllegalArgumentException("Ширина затемнения и густота снега: 0…100%");
        }
        if (cyberColor < 0 || cyberColor > 2 || cyberLength < 25 || cyberLength > 200) {
            throw new IllegalArgumentException("Киберпанк: проверьте цвет и длину дорожек");
        }
        for (Particles p : particles) {
            if (p.density < 0 || p.density > 100 || p.size < 25 || p.size > 300
                    || p.speed < 25 || p.speed > 300) {
                throw new IllegalArgumentException("Частицы: плотность 0…100%, размер и скорость 25…300%");
            }
        }
        if (fog < 0 || fog > 100 || fogSpeed < 25 || fogSpeed > 300) {
            throw new IllegalArgumentException("Туман: плотность 0…100%, скорость 25…300%");
        }
        if (fireflies < 0 || fireflies > 100) {
            throw new IllegalArgumentException("Количество светлячков 0…100");
        }
        if (fireflySize < 25 || fireflySize > 300 || fireflySpeed < 25 || fireflySpeed > 300) {
            throw new IllegalArgumentException("Размер и скорость светлячков: 25…300%");
        }
        if (snowSize < 25 || snowSize > 300 || snowSpeed < 25 || snowSpeed > 300) {
            throw new IllegalArgumentException("Размер и скорость снежинок: 25…300%");
        }
        if (alpha < 0 || alpha > 255) {
            throw new IllegalArgumentException("Прозрачность фона: 0…255");
        }
        if (fuel.enabled && !fuelLiters && !fuelFree) {
            throw new IllegalArgumentException("Топливо: выберите залитые или свободные литры");
        }
        if (temp.enabled && !tempCabin && !tempOutside) {
            throw new IllegalArgumentException("Температура: выберите салон или улицу");
        }
        if (fuel.enabled && !Fuel.isValid(fuelMultiplier, fuelOffset)) {
            throw new IllegalArgumentException("Топливо: множитель до ±100, смещение до ±1000");
        }
        if (fuel.enabled && (fuelGapH < 0 || fuelGapH > FUEL_GAP_MAX
                || fuelGapV < 0 || fuelGapV > FUEL_GAP_MAX)) {
            throw new IllegalArgumentException("Топливо: разбежка 0…" + FUEL_GAP_MAX + " px");
        }
        if (fuel.enabled && (fuelLabelLiters.length() > FUEL_LABEL_MAX
                || fuelLabelFree.length() > FUEL_LABEL_MAX)) {
            throw new IllegalArgumentException("Топливо: подпись до " + FUEL_LABEL_MAX + " символов");
        }
        if (fuel.enabled && (fuelDigits < 0 || fuelDigits > Fuel.DECIMALS)) {
            throw new IllegalArgumentException("Топливо: знаков после запятой 0…" + Fuel.DECIMALS);
        }
    }

    /** Применённая композиция: её же поднимает сервис после загрузки ГУ. */
    String toJson() {
        try {
            JSONObject json = new JSONObject().put("vehicle", vehicle).put("host", host).put("password", password)
                    .put("seconds", seconds).put("plate", plate).put("grid", grid)
                    .put("clockFont", clockFont).put("fuelFont", fuelFont)
                    .put("clockFontFile", clockFontFile).put("fuelFontFile", fuelFontFile)
                    .put("edgeShade", edgeShade).put("shadeWidth", shadeWidth).put("snow", snow)
                    .put("shadeLeft", shadeLeft).put("shadeRight", shadeRight)
                    .put("shadeTop", shadeTop).put("shadeBottom", shadeBottom)
                    .put("fog", fog).put("fogSpeed", fogSpeed)
                    .put("fireflies", fireflies).put("fireflySize", fireflySize).put("fireflySpeed", fireflySpeed)
                    .put("snowSize", snowSize).put("snowSpeed", snowSpeed)
                    .put("androidMask", androidMask).put("rpmGauge", rpmGauge)
                    .put("urbanScale", urbanScale)
                    .put("gaugeTrail", gaugeTrail).put("gaugeWelcome", gaugeWelcome)
                    .put("rpmHideMarks", rpmLayout.hideMarks)
                    .put("rpmHorizontal", rpmLayout.horizontal).put("rpmFlipped", rpmLayout.flipped)
                    .put("rpmX", rpmLayout.x).put("rpmY", rpmLayout.y).put("rpmSize", rpmLayout.percent)
                    .put("speedHideMarks", speedLayout.hideMarks)
                    .put("speedHorizontal", speedLayout.horizontal).put("speedFlipped", speedLayout.flipped)
                    .put("speedX", speedLayout.x).put("speedY", speedLayout.y).put("speedSize", speedLayout.percent)
                    .put("maskCount", maskCount).put("maskStyle", maskShape)
                    .put("masksBelow", masksBelow)
                    .put("gaugeStyle", gaugeStyle).put("gaugeTheme", gaugeTheme)
                    .put("effectsOnly", effectsOnly)
                    .put("color", color).put("alpha", alpha).put("fill", fill)
                    .put("fuelLiters", fuelLiters).put("fuelFree", fuelFree)
                    .put("fuelPlate", fuelPlate).put("fuelMultiplier", fuelMultiplier)
                    .put("fuelOffset", fuelOffset).put("fuelLabelLiters", fuelLabelLiters)
                    .put("fuelLabelFree", fuelLabelFree).put("fuelUnits", fuelUnits)
                    .put("fuelDigits", fuelDigits)
                    .put("fuelStacked", fuelStacked).put("fuelGapH", fuelGapH)
                    .put("fuelGapV", fuelGapV).put("tempCabin", tempCabin)
                    .put("tempOutside", tempOutside).put("tempIcons", tempIcons)
                    .put("tempPlate", tempPlate).put("tempFont", tempFont)
                    .put("tempFontFile", tempFontFile).put("unrestricted", unrestricted).put("directCar", directCar);
            for (Layer layer : layers.values()) {
                json.put(layer.id(), layer.toJson());
            }
            for (ParticleKind kind : ParticleKind.values()) {
                Particles p = particles[kind.ordinal()];
                json.put(kind.key, p.density).put(kind.key + "Size", p.size).put(kind.key + "Speed", p.speed);
            }
            json.put("cyberColor", cyberColor).put("cyberLength", cyberLength);
            json.put(information.id(), new JSONObject().put("display", information.display).put("z", information.z));
            json.put("separateInformation", separateInformation);
            return json.toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Экран и z, недопустимые для этой модели (старый черновик), — по умолчанию. */
    static void allowPlacement(Layer layer) {
        boolean stale = layer.display < 1 || layer.display > 2
                || layer.display == 1 && layer.z >= lampsZ(layer.vehicle)
                || singleLayer(layer.vehicle) && (layer.display == 1 || layer.z <= CLUSTER_Z);
        if (stale) {
            Layer initial = new Layer(layer.kind, layer.vehicle);
            layer.display = initial.display;
            layer.z = initial.z;
        }
    }

    static SceneConfig fromJson(String text) throws JSONException {
        JSONObject json = new JSONObject(text);
        // Композиция до выбора модели — по модели, выбранной сейчас (по умолчанию — прошивки).
        SceneConfig config = new SceneConfig(json.optString("vehicle", Vehicle.current()));
        config.host = json.optString("host", config.host);
        config.password = json.optString("password", config.password);
        config.seconds = json.optBoolean("seconds", config.seconds);
        config.plate = json.optBoolean("plate", config.plate);
        config.clockFont = json.optInt("clockFont", config.clockFont);
        config.fuelFont = json.optInt("fuelFont", config.fuelFont);
        config.clockFontFile = json.optString("clockFontFile", config.clockFontFile);
        config.fuelFontFile = json.optString("fuelFontFile", config.fuelFontFile);
        config.effectsOnly = json.optBoolean("effectsOnly", false);
        config.androidMask = json.optInt("androidMask", 0);
        config.rpmGauge = json.optBoolean("rpmGauge", false);
        config.rpmLayout.horizontal = json.optBoolean("rpmHorizontal");
        config.rpmLayout.hideMarks = json.optBoolean("rpmHideMarks");
        config.rpmLayout.flipped = json.optBoolean("rpmFlipped");
        config.rpmLayout.set(json.optInt("rpmX", config.rpmLayout.homeX),
                json.optInt("rpmY", config.rpmLayout.homeY), json.optInt("rpmSize", 100));
        config.speedLayout.horizontal = json.optBoolean("speedHorizontal");
        config.speedLayout.hideMarks = json.optBoolean("speedHideMarks");
        config.speedLayout.flipped = json.optBoolean("speedFlipped");
        config.speedLayout.set(json.optInt("speedX", config.speedLayout.homeX),
                json.optInt("speedY", config.speedLayout.homeY), json.optInt("speedSize", 100));
        config.gaugeTrail = json.optBoolean("gaugeTrail", false);
        config.gaugeWelcome = json.optBoolean("gaugeWelcome", false);
        config.urbanScale = json.optBoolean("urbanScale", false);
        config.maskCount = json.optInt("maskCount", GAUGE_MASKS);
        // В старых профилях 2 означало точный контур на обеих моделях.
        int oldShape = json.optInt("maskShape", json.optBoolean("preciseMask") ? 2 : MASK_WIDE);
        config.maskShape = json.optInt("maskStyle",
                oldShape == 2 && !singleLayer(config.vehicle) ? MASK_EXACT : oldShape);
        config.masksBelow = singleLayer(config.vehicle) && json.optBoolean("masksBelow");
        config.gaugeStyle = json.optInt("gaugeStyle", ClusterGauge.ARC);
        // В прежних сценах без обоев шкалы могли передаваться по TCP.
        if (config.rpmGauge && config.effectsOnly && config.androidMask == 0) {
            config.androidMask = LOCAL_GAUGES + config.gaugeStyle;
        }
        config.gaugeTheme = json.optInt("gaugeTheme", ClusterGauge.THEME_BLUE);
        config.grid = json.optBoolean("grid", config.grid);
        config.color = json.optInt("color", config.color);
        config.edgeShade = json.optInt("edgeShade", config.edgeShade);
        config.shadeWidth = json.optInt("shadeWidth", config.shadeWidth);
        for (ParticleKind kind : ParticleKind.values()) {
            Particles p = config.particles[kind.ordinal()];
            p.density = json.optInt(kind.key, 0);
            p.size = json.optInt(kind.key + "Size", 100);
            p.speed = json.optInt(kind.key + "Speed", 100);
        }
        config.cyberColor = json.optInt("cyberColor", 0);
        config.cyberLength = json.optInt("cyberLength", 100);
        config.fog = json.optInt("fog", config.fog);
        config.fogSpeed = json.optInt("fogSpeed", config.fogSpeed);
        config.fireflies = json.optInt("fireflies", config.fireflies);
        config.fireflySize = json.optInt("fireflySize", config.fireflySize);
        config.fireflySpeed = json.optInt("fireflySpeed", config.fireflySpeed);
        config.snow = json.optInt("snow", config.snow);
        config.shadeLeft = json.optBoolean("shadeLeft", config.shadeLeft);
        config.shadeRight = json.optBoolean("shadeRight", config.shadeRight);
        config.shadeTop = json.optBoolean("shadeTop", config.shadeTop);
        config.shadeBottom = json.optBoolean("shadeBottom", config.shadeBottom);
        config.snowSize = json.optInt("snowSize", config.snowSize);
        config.snowSpeed = json.optInt("snowSpeed", config.snowSpeed);
        config.alpha = json.optInt("alpha", config.alpha);
        config.fill = json.optString("fill", config.fill);
        config.fuelLiters = json.optBoolean("fuelLiters", config.fuelLiters);
        config.fuelFree = json.optBoolean("fuelFree", config.fuelFree);
        config.fuelPlate = json.optBoolean("fuelPlate", config.fuelPlate);
        config.fuelMultiplier = json.optDouble("fuelMultiplier", config.fuelMultiplier);
        config.fuelOffset = json.optDouble("fuelOffset", config.fuelOffset);
        config.fuelLabelLiters = json.optString("fuelLabelLiters", config.fuelLabelLiters);
        config.fuelLabelFree = json.optString("fuelLabelFree", config.fuelLabelFree);
        config.fuelUnits = json.optBoolean("fuelUnits", config.fuelUnits);
        config.fuelDigits = json.optInt("fuelDigits", config.fuelDigits);
        config.fuelStacked = json.optBoolean("fuelStacked", config.fuelStacked);
        config.fuelGapH = json.optInt("fuelGapH", config.fuelGapH);
        config.fuelGapV = json.optInt("fuelGapV", config.fuelGapV);
        config.tempCabin = json.optBoolean("tempCabin", config.tempCabin);
        config.tempOutside = json.optBoolean("tempOutside", config.tempOutside);
        config.tempIcons = json.optBoolean("tempIcons", config.tempIcons);
        config.tempPlate = json.optBoolean("tempPlate", config.tempPlate);
        config.tempFont = json.optInt("tempFont", config.tempFont);
        config.tempFontFile = json.optString("tempFontFile", config.tempFontFile);
        config.unrestricted = json.optBoolean("unrestricted", config.unrestricted);
        config.directCar = json.optBoolean("directCar", config.directCar);
        config.separateInformation = json.optBoolean("separateInformation", false);
        JSONObject oldTelemetry = json.optJSONObject(OLD_TELEMETRY);
        if (oldTelemetry != null) {
            config.splitTelemetry(oldTelemetry);
        }
        for (Layer layer : config.layers.values()) {
            JSONObject item = json.optJSONObject(layer.id());
            if (item != null) {
                layer.fromJson(item);
            }
        }
        JSONObject information = json.optJSONObject(Kind.INFORMATION.id);
        if (information == null) {
            config.inheritInformationPlacement();
        } else {
            config.information.fromJson(information);
        }
        // Композиция, сохранённая до этих проверок, не должна ломать возврат после загрузки.
        if (singleLayer(config.vehicle)) {
            if (config.effectsOnly && config.background.enabled) {
                config.prepareBackground();
            } else {
                config.background.enabled = false;
            }
        }
        if (config.unrestricted) {
            return config;
        }
        allowPlacement(config.information);
        for (Layer layer : config.layers()) {
            if (!layer.background) {
                allowPlacement(layer);
            }
        }
        return config;
    }
}
