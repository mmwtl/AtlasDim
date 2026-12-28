package com.mmwtl.atlasdim;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.util.Log;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/** Окна фона, общей информации и отдельно вынесенных полей. */
final class SceneSession {
    private static final String TAG = "AtlasDim";
    private static final Object SESSION_LOCK = new Object();
    static final long FRAME_NS = 1_000_000_000L / 60;
    private static final int READ_TIMEOUT_MS = 15000;
    private final Context context;
    /** Заменяется целиком в {@link #update}; окна читают его заново на каждом такте. */
    private volatile SceneConfig config;
    private final Listener listener;
    private final CopyOnWriteArrayList<Link> links = new CopyOnWriteArrayList<>();
    private volatile boolean running;
    /** Все окна открыты, композиция работает. */
    private volatile boolean live;
    private final GaugeSweep welcome = new GaugeSweep();
    private volatile long connectedAt = -1;
    private volatile String lostReason;
    private volatile QnxShell shell;
    private volatile QnxTelemetry telemetry;
    /**
     * «Убрать всё» или смена QNX: после окон остановить и демоны. Иначе (обрыв,
     * замена сессии) демоны остаются и без клиента не показывают окна.
     */
    private volatile boolean removeDaemons;
    /** Новый набор окон для живой сессии; применяет поток сессии ({@link #reconfigure}). */
    private volatile SceneConfig pending;
    private Thread worker;

    interface Listener {
        void onState(String state);

        /** Сессия завершилась (остановка, отказ или потеря связи), демоны уже приведены в порядок. */
        default void onEnd() {
        }
    }

    SceneSession(Context context, SceneConfig config, Listener listener) {
        this.context = context.getApplicationContext();
        Backgrounds.init(context);
        ClusterFont.init(context);
        UserFonts.init(context);
        this.config = new SceneConfig(config);
        this.listener = listener;
    }

    void start() {
        running = true;
        worker = new Thread(() -> {
            state("Жду завершения прежней сессии…");
            synchronized (SESSION_LOCK) {
                if (running) {
                    session();
                } else {
                    state("Остановлено");
                    listener.onEnd();
                }
            }
        }, "atlasdim-scene");
        worker.start();
    }

    /**
     * Меняет только рисунок в уже открытых окнах, без telnet и переподключения.
     * Возвращает false, если изменилось то, что требует нового запуска: хост,
     * набор окон, дисплей, z (параметры процесса демона), геометрия (HELLO) или нужен
     * ещё не забранный шрифт приборки.
     */
    boolean update(SceneConfig next) {
        SceneConfig current = config;
        if (!running || !live || pending != null || !next.host.equals(current.host)
                || !next.password.equals(current.password) || !sameMasks(next, current)
                || next.nativeBackground() != current.nativeBackground()
                || ClusterFont.missing(next)) {
            return false;
        }
        for (SceneConfig.Kind kind : SceneConfig.Kind.values()) {
            if (!sameWindow(next.window(kind), current.window(kind))) {
                return false;
            }
        }
        // Окна заметят новый объект на ближайшем такте (≤ 500 мс) и пришлют кадр.
        config = new SceneConfig(next);
        return true;
    }

    /**
     * Меняет набор окон в живой сессии: неизменные окна продолжают показываться,
     * изменённые и выключенные закрываются, новые открываются после запуска их
     * демонов по telnet. Возвращает false, если нужен полный перезапуск.
     */
    boolean reconfigure(SceneConfig next) {
        SceneConfig current = config;
        if (!running || !live || current.password.isEmpty() || !sameQnx(next)) {
            return false;
        }
        pending = new SceneConfig(next);
        return true;
    }

    /** Тот же QNX и пароль: новая сессия сама сверит демоны, гасить их заранее не нужно. */
    boolean sameQnx(SceneConfig next) {
        SceneConfig current = config;
        return !next.password.isEmpty() && next.host.equals(current.host)
                && next.password.equals(current.password);
    }

    void skipWelcome() {
        welcome.finish();
    }

    float sweep(long now, float kmh) {
        return config.gaugeWelcome ? welcome.frame(connectedAt, now, kmh) : -1;
    }

    QnxTelemetry.Sample telemetry(String host) {
        QnxTelemetry current = telemetry;
        return current != null && config.host.equals(host)
                ? current.sample() : QnxTelemetry.Sample.EMPTY;
    }

    private void updateTelemetry(boolean managed) {
        SceneConfig current = config;
        boolean needed = managed && (current.telemetryEnabled() || current.rpmGauge);
        if (telemetry != null && (!needed || telemetry.rpmEnabled != current.rpmGauge)) {
            telemetry.close();
            telemetry = null;
        }
        if (needed && telemetry == null) {
            telemetry = new QnxTelemetry(context, current.host, current.password, current.rpmGauge);
        }
    }

    private static boolean sameWindow(SceneConfig.Layer a, SceneConfig.Layer b) {
        if (a == null || !a.enabled) {
            return b == null || !b.enabled;
        }
        return b != null && b.enabled && a.vehicle.equals(b.vehicle) && a.display == b.display && a.z == b.z
                && a.x == b.x && a.y == b.y && a.w == b.w && a.h == b.h;
    }

    /** Закрывает окна; демоны на QNX остаются для следующей сессии. */
    void stop() {
        stop(false);
    }

    /**
     * Подключение прерывается сразу закрытием сокетов. Открытые окна закрывает
     * поток сессии: прозрачный кадр, затем сокет (поток в это время только спит).
     */
    void stop(boolean removeDaemons) {
        if (removeDaemons) {
            this.removeDaemons = true;
        }
        running = false;
        if (!live) {
            for (Link link : links) {
                link.close();
            }
        }
        live = false;
        QnxShell current = shell;
        if (current != null) {
            current.close();
        }
        if (worker != null) {
            worker.interrupt();
        }
    }

    private void checkRunning() throws InterruptedException {
        if (!running) {
            throw new InterruptedException();
        }
    }

    private void session() {
        String why = "Остановлено";
        // Без пароля (только тесты с имитаторами) — окна к уже слушающим портам, без telnet.
        boolean managed = !config.password.isEmpty();
        try {
            config.validate();
            boolean opened = false;
            // Демоны с теми же display/z уже запускались: сначала окна без telnet.
            if (managed && DimDaemon.launched(context, config) && !ClusterFont.missing(config)) {
                try {
                    openLinks(true);
                    opened = true;
                } catch (IOException e) {
                    checkRunning();
                    Log.w(TAG, "прежние демоны не приняли окна: " + e.getMessage());
                    closeLinks();
                }
            }
            if (!opened) {
                if (managed) {
                    state("Подключение к QNX по telnet…");
                    DimDaemon.forget(context);
                    try (QnxShell qnx = QnxShell.open(config.host, "root", config.password)) {
                        shell = qnx;
                        checkRunning();
                        DimDaemon.prepare(context, qnx, config, this::state);
                        fetchFont(qnx);
                    } finally {
                        shell = null;
                    }
                    DimDaemon.remember(context, config);
                }
                openLinks(false);
            }
            connectedAt = android.os.SystemClock.elapsedRealtime();
            live = true;
            while (running) {
                SceneConfig next = pending;
                if (next != null) {
                    pending = null;
                    apply(next);
                }
                updateTelemetry(managed);
                StringBuilder text = new StringBuilder("Отправлено: ");
                for (Link link : links) {
                    if (text.length() > 12) {
                        text.append(" · ");
                    }
                    text.append(link.layer.label()).append(" dpy-")
                            .append(link.layer.display).append(" z=").append(link.layer.z);
                    if (link.androidMask != 0) {
                        text.append(" (Android 4, маска ").append(link.androidMask).append(")");
                    } else {
                        text.append(link.nativeBackground ? " (анимация QNX, фонов " : " (кадров ")
                                .append(link.frames).append(")");
                    }
                }
                state(text.toString());
                Thread.sleep(500);
            }
        } catch (InterruptedException e) {
            why = "Остановлено";
        } catch (IOException | RuntimeException e) {
            if (running) {
                why = "Ошибка: " + e.getMessage();
                Log.e(TAG, why, e);
            }
        } finally {
            running = false;
            live = false;
            updateTelemetry(false);
            // Закрытие окон и очистка демонов не отменяются interrupt от stop().
            Thread.interrupted();
            closeLinks();
            if (lostReason != null) {
                why = lostReason;
            }
            if (removeDaemons && managed) {
                state("Окна отключены; останавливаю наши демоны…");
                DimDaemon.forget(context);
                try (QnxShell qnx = QnxShell.open(config.host, "root", config.password)) {
                    DimDaemon.stop(qnx);
                    why += " · демоны остановлены";
                } catch (IOException e) {
                    why += " · остановка демонов не подтверждена: " + e.getMessage();
                    Log.w(TAG, why);
                }
            }
            state(why);
            listener.onEnd();
        }
    }

    /** Без шрифта приборки окна рисуются системным: сессия из-за него не падает. */
    private void fetchFont(QnxShell qnx) {
        if (!ClusterFont.missing(config)) {
            return;
        }
        state("Забираю шрифт приборки с QNX…");
        try {
            ClusterFont.fetch(qnx, config);
        } catch (IOException e) {
            Log.w(TAG, "шрифт приборки: " + e.getMessage());
            state("Шрифт приборки не получен: " + e.getMessage());
        }
    }

    private static boolean sameMasks(SceneConfig a, SceneConfig b) {
        return a.androidMask == b.androidMask && (a.androidMask < SceneConfig.LOCAL_GAUGES
                || (a.rpmLayout.same(b.rpmLayout) && a.speedLayout.same(b.speedLayout)));
    }

    /** Поток сессии: telnet только ради новых окон, неизменные окна не закрываются. */
    private void apply(SceneConfig next) throws IOException, InterruptedException {
        boolean reuseDaemons = next.androidMask != 0 && config.androidMask != 0
                && DimDaemon.signature(config).equals(DimDaemon.signature(next)) && !ClusterFont.missing(next);
        for (Link link : links) {
            if (!sameWindow(next.window(link.layer.kind), link.layer)
                    || (link.layer.background && (link.nativeBackground != next.nativeBackground()
                    || !sameMasks(next, config)))) {
                links.remove(link);
                link.finish();
            }
        }
        config = next;
        List<SceneConfig.Layer> added = new ArrayList<>();
        for (SceneConfig.Layer layer : config.windows()) {
            if (layer.enabled && !hasLink(layer.kind)) {
                added.add(layer);
            }
        }
        if (!reuseDaemons) {
            state("Подключение к QNX по telnet…");
            DimDaemon.forget(context);
            try (QnxShell qnx = QnxShell.open(config.host, "root", config.password)) {
                shell = qnx;
                checkRunning();
                // Демоны открытых окон совпадают по командной строке и остаются работать.
                DimDaemon.prepare(context, qnx, config, this::state);
                fetchFont(qnx);
            } finally {
                shell = null;
            }
            DimDaemon.remember(context, config);
        }
        for (SceneConfig.Layer layer : added) {
            Link link = new Link(layer);
            links.add(link);
            checkRunning();
            link.open(false);
        }
    }

    private boolean hasLink(SceneConfig.Kind kind) {
        for (Link link : links) {
            if (link.layer.kind == kind) {
                return true;
            }
        }
        return false;
    }

    /** reusing — демоны могли пропасть (перезагрузка QNX): отказ в подключении не ждём. */
    private void openLinks(boolean reusing) throws IOException, InterruptedException {
        for (SceneConfig.Layer layer : config.windows()) {
            if (layer.enabled) {
                Link link = new Link(layer);
                links.add(link);
                checkRunning();
                link.open(reusing);
            }
        }
    }

    private void closeLinks() {
        for (Link link : links) {
            try {
                link.finish();
            } catch (InterruptedException e) {
                link.close();
            }
        }
        links.clear();
    }

    private void state(String text) {
        listener.onState(text);
    }

    private final class Link {
        private final SceneConfig.Layer layer;
        private volatile Socket socket;
        private OutputStream out;
        private Bitmap bitmap;
        private GaugeFrame gauges;
        private long lastGaugeSend;
        private byte[] rgba;
        private final boolean nativeBackground;
        private final int androidMask;
        private SceneConfig.Layer[] fields;
        private String[] shown;
        private SceneConfig drawn;
        private int sequence;
        private volatile int acknowledged;
        private volatile int frames;
        private volatile Thread ticker;
        private volatile Thread reader;
        /** Закрыто нами: обрыв этого сокета — не потеря связи. */
        private volatile boolean closed;

        Link(SceneConfig.Layer layer) {
            this.layer = layer;
            androidMask = layer.background ? config.androidMask : 0;
            nativeBackground = layer.background && config.nativeBackground();
        }

        /**
         * Подключение и HELLO с повтором: демон ещё не слушает или ещё держит
         * прежнюю сессию (ERR_BUSY, пока не заметит закрытие сокета или watchdog).
         */
        void open(boolean reusing) throws IOException, InterruptedException {
            long deadline = android.os.SystemClock.elapsedRealtime() + 10000;
            byte[][] payload = new byte[1][];
            DataInputStream in;
            while (true) {
                checkRunning();
                state(layer.label() + ": подключение " + config.host + ":" + layer.port() + "…");
                Socket s = new Socket();
                socket = s;
                IOException failure;
                boolean retry = true;
                try {
                    checkRunning();
                    s.connect(new InetSocketAddress(config.host, layer.port()), 3000);
                    s.setTcpNoDelay(true);
                    s.setSoTimeout(5000);
                    out = s.getOutputStream();
                    in = new DataInputStream(s.getInputStream());
                    if (nativeBackground) {
                        send(androidMask == 0 ? Gcp.T_OPEN : Gcp.T_DIRECT, 0, Gcp.backgroundBounds(config));
                    } else {
                        send(Gcp.T_HELLO, 0, Gcp.hello("AtlasDim " + layer.id(),
                                layer.x, layer.y, layer.w, layer.h, 2));
                    }
                    int type = read(in, payload).type;
                    if (type == (nativeBackground ? Gcp.T_READY : Gcp.T_HELLO_ACK)) {
                        acknowledged = sequence;
                        break;
                    }
                    failure = new IOException(type == Gcp.T_ERROR
                            ? Gcp.describeError(payload[0]) : "нет HELLO_ACK");
                    // Отказ, кроме «занято», повтором не исправить.
                    retry = type == Gcp.T_ERROR && Gcp.errorCode(payload[0]) == Gcp.ERR_BUSY;
                } catch (IOException e) {
                    failure = e;
                    retry = !reusing;
                }
                try {
                    s.close();
                } catch (IOException ignored) {
                }
                if (!retry || !running || android.os.SystemClock.elapsedRealtime() >= deadline) {
                    throw new IOException(layer.label() + ": " + failure.getMessage(), failure);
                }
                Thread.sleep(500);
            }
            checkRunning();
            DataInputStream replies = in;
            // Ответ на PING раз в 500 мс; молчание дольше — связь потеряна, а не задержка QNX.
            socket.setSoTimeout(READ_TIMEOUT_MS);
            Log.i(TAG, layer.id() + (nativeBackground ? ": atlasdim-background READY dpy=" : ": HELLO_ACK dpy=") + layer.display + " z=" + layer.z
                    + " " + layer.w + "x" + layer.h + " @" + layer.x + "," + layer.y);
            reader = new Thread(() -> {
                try {
                    while (running && !closed) {
                        Gcp.Header reply = read(replies, payload);
                        acknowledged = reply.sequence;
                        if (reply.type == Gcp.T_ERROR || reply.type == Gcp.T_BYE) {
                            throw new IOException(reply.type == Gcp.T_ERROR
                                    ? Gcp.describeError(payload[0]) : "демон закрыл окно");
                        }
                    }
                } catch (IOException | IllegalArgumentException e) {
                    if (running && !closed) {
                        lostReason = layer.label() + ": связь потеряна — " + e.getMessage();
                        stop();
                    }
                }
            }, "atlasdim-" + layer.id() + "-read");
            reader.start();
            if (!nativeBackground) {
                bitmap = Bitmap.createBitmap(layer.w, layer.h, Bitmap.Config.ARGB_8888);
                rgba = new byte[bitmap.getByteCount()];
            }

            // Каждое окно посылает heartbeat уже во время подключения следующего.
            ticker = new Thread(() -> {
                long nextFrame = System.nanoTime();
                try {
                    while (running && !closed) {
                        SceneConfig current = config;
                        if (androidMask >= SceneConfig.LOCAL_GAUGES) {
                            updateBackground(current);
                        } else if (androidMask != 0) {
                            send(Gcp.T_PING, 0, new byte[0]);
                        } else if (nativeBackground) {
                            if (current.rpmGauge) {
                                if (gauges == null) nextFrame = System.nanoTime();
                                // При медленном Screen пропускаем отсчёт до рисования, не копим старые кадры.
                                if (sequence - acknowledged < 3) {
                                    boolean changed = drawn != current;
                                    if (changed) updateBackground(current);
                                    updateGauges(current, changed);
                                }
                                long now = System.nanoTime();
                                nextFrame = nextFrameTime(nextFrame, now);
                                TimeUnit.NANOSECONDS.sleep(nextFrame - now);
                                continue;
                            }
                            updateBackground(current);
                            if (gauges != null) {
                                send(Gcp.T_GAUGES, 0, new byte[0]);
                                gauges = null;
                            }
                        } else {
                            tick(current);
                        }
                        Thread.sleep(500);
                    }
                } catch (InterruptedException ignored) {
                } catch (IOException | RuntimeException e) {
                    if (running && !closed) {
                        lostReason = layer.label() + ": ошибка отправки — " + e.getMessage();
                        stop();
                    }
                } finally {
                    if (bitmap != null) bitmap.recycle();
                }
            }, "atlasdim-" + layer.id() + "-send");
            ticker.start();
        }

        private void updateGauges(SceneConfig current, boolean changed) throws IOException {
            if (gauges == null) gauges = new GaugeFrame();
            long now = android.os.SystemClock.elapsedRealtime();
            float kmh = CarSensors.speedKmh(now);
            int length = gauges.render(current, telemetry(current.host).rpm(now), kmh,
                    now, changed, sequence + 1, sweep(now, kmh));
            if (length > 0) {
                out.write(gauges.data(), 0, length);
                out.flush();
                sequence++;
                frames++;
            } else if (now - lastGaugeSend >= 500) {
                send(Gcp.T_PING, 0, new byte[0]);
            } else {
                return;
            }
            lastGaugeSend = now;
        }

        /** Один исходный фон на картинку, 144 байта на эффекты. Кадры рисует QNX. */
        private void updateBackground(SceneConfig current) throws IOException {
            if (drawn == current) {
                send(Gcp.T_PING, 0, new byte[0]);
                return;
            }
            boolean baseChanged = drawn == null || current.effectsOnly != drawn.effectsOnly
                    || (!current.effectsOnly && (!current.fill.equals(drawn.fill)
                    || current.color != drawn.color || current.grid != drawn.grid));
            if (baseChanged && current.effectsOnly) {
                send(Gcp.T_BASE, 0, new byte[0]);
            } else if (baseChanged) {
                SceneConfig base = new SceneConfig(current);
                for (SceneConfig.Particles p : base.particles) p.density = 0;
                base.fog = base.snow = base.fireflies = base.edgeShade = 0;
                base.alpha = 255;
                Bitmap image = Bitmap.createBitmap(layer.w, layer.h, Bitmap.Config.ARGB_8888);
                try {
                    SceneRenderer.draw(new Canvas(image), base, base.background, "");
                    byte[] pixels = new byte[image.getByteCount()];
                    image.copyPixelsToBuffer(ByteBuffer.wrap(pixels));
                    send(Gcp.T_BASE, 0, pixels);
                    frames++;
                } finally {
                    image.recycle();
                }
            }
            byte[] effects = Gcp.effects(current);
            if (baseChanged || !Arrays.equals(effects, Gcp.effects(drawn))) {
                send(Gcp.T_EFFECTS, 0, effects);
            } else {
                send(Gcp.T_PING, 0, new byte[0]);
            }
            drawn = current;
        }

        void tick(SceneConfig config) throws IOException {
            boolean changed = config != drawn;
            if (changed) {
                fields = layer.kind == SceneConfig.Kind.INFORMATION ? config.commonFields()
                        : new SceneConfig.Layer[] {config.layer(layer.kind)};
            }
            QnxTelemetry.Sample sample = telemetry(config.host);
            String[] text = new String[fields.length];
            for (int i = 0; i < fields.length; i++) {
                SceneConfig.Layer field = fields[i];
                text[i] = field.kind.telemetry() ? sample.value(field) : SceneRenderer.text(config, field);
            }
            if (changed || !Arrays.equals(text, shown)) {
                bitmap.eraseColor(Color.TRANSPARENT);
                Canvas canvas = new Canvas(bitmap);
                for (int i = 0; i < fields.length; i++) {
                    SceneRenderer.drawAt(canvas, config, fields[i], text[i], layer.x, layer.y);
                }
                bitmap.copyPixelsToBuffer(ByteBuffer.wrap(rgba));
                send(Gcp.T_FRAME, Gcp.FRAME_LAST, Gcp.frame(rgba, layer.w, layer.h));
                shown = text;
                drawn = config;
                frames++;
            } else {
                send(Gcp.T_PING, 0, new byte[0]);
            }
        }

        void send(int type, int flags, byte[] payload) throws IOException {
            out.write(Gcp.message(type, flags, ++sequence, payload));
            out.flush();
        }

        /**
         * Прозрачный кадр (как в ANHUD: окно может сохранить последний кадр), затем
         * закрытие. Демон, увидев конец потока, убирает окно и ждёт следующего клиента.
         */
        void finish() throws InterruptedException {
            Thread sender = ticker;
            if (sender != null && !closed) {
                sender.interrupt();
                sender.join(1000);
                if (!sender.isAlive()) {
                    // Запись в мёртвую связь может зависнуть: закрытие сокета её прервёт.
                    Thread guard = new Thread(() -> {
                        try {
                            Thread.sleep(2000);
                            close();
                        } catch (InterruptedException ignored) {
                        }
                    }, "atlasdim-" + layer.id() + "-finish");
                    guard.start();
                    try {
                        // EOF после штатного закрытия окна не должен останавливать остальные окна.
                        closed = true;
                        if (nativeBackground) {
                            send(Gcp.T_BYE, 0, new byte[0]);
                        } else {
                            send(Gcp.T_FRAME, Gcp.FRAME_LAST,
                                    Gcp.frame(new byte[layer.w * layer.h * 4], layer.w, layer.h));
                        }
                        socket.shutdownOutput();
                        reader.join(500);
                    } catch (IOException e) {
                        Log.w(TAG, layer.id() + ": ошибка закрытия окна: " + e.getMessage());
                    } finally {
                        guard.interrupt();
                    }
                }
            }
            close();
        }

        void close() {
            closed = true;
            Socket s = socket;
            if (s != null) {
                try {
                    s.close();
                } catch (IOException ignored) {
                }
            }
            Thread sender = ticker;
            if (sender != null) {
                sender.interrupt();
            }
        }
    }

    // Монотонная сетка 60 Гц. Время рисования и отправки уже входит в период.
    static long nextFrameTime(long previous, long now) {
        long next = previous + FRAME_NS;
        return now - next >= FRAME_NS ? now : next;
    }

    private static Gcp.Header read(DataInputStream in, byte[][] payload) throws IOException {
        byte[] bytes = new byte[Gcp.HEADER_SIZE];
        in.readFully(bytes);
        Gcp.Header header = new Gcp.Header(bytes);
        // Ответы демона малы (ACK/PONG/ERROR); не выделяем память по произвольной длине.
        if (header.length < 0 || header.length > 4096) {
            throw new IOException("неверная длина ответа gcp/1: " + header.length);
        }
        payload[0] = new byte[header.length];
        in.readFully(payload[0]);
        if (Gcp.crc(payload[0], 0, header.length)
                != ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(16)) {
            throw new IOException("неверный CRC ответа gcp/1");
        }
        return header;
    }
}
