package com.mmwtl.atlasdim;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Без внешних тестовых зависимостей: реальные сокеты и Android Canvas на эмуляторе. */
public final class SceneTestRunner extends Instrumentation {
    private final StringBuilder report = new StringBuilder();

    private boolean backgrounds;
    private boolean effectsOnly;
    private boolean hostBackground;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        backgrounds = arguments != null && "true".equals(arguments.getString("backgrounds"));
        hostBackground = arguments != null && "true".equals(arguments.getString("hostBackground"));
        effectsOnly = arguments != null && "true".equals(arguments.getString("effects"));
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            if (backgrounds) {
                backgroundCatalog();
                renderAndCodec();
                previewOrder();
                result.putString("stream", "\n" + report);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (hostBackground) {
                hostBackgroundSession();
                result.putString("stream", "\n" + report);
                finish(Activity.RESULT_OK, result);
                return;
            }
            profiles();
            profileWidgets();
            binaryTab();
            rpmGauge();
            transparentGauges();
            directBackground();
            backgroundEffects();
            if (effectsOnly) {
                backgroundOnly();
                liveUpdate();
                result.putString("stream", "\n" + report);
                finish(Activity.RESULT_OK, result);
                return;
            }
            validationAndOwnership();
            fuelData();
            renderAndCodec();
            previewOrder();
            twoLayersAndSnapshot();
            delayedSecondWindow();
            refusedSecondWindow();
            backgroundOnly();
            liveUpdate();
            repeatSessions();
            launchedDaemons();
            fuelWindow();
            activityLifecycle();
            bootAndRetry();
            result.putString("stream", "\n" + report + "ALL CHECKS PASSED\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            result.putString("stream", "\n" + report + android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void validationAndOwnership() throws Exception {
        SceneConfig config = new SceneConfig(Vehicle.G636);
        config.validate();
        config.clock.x = Integer.MAX_VALUE;
        invalid(config, "overflow coordinates");
        config = new SceneConfig(Vehicle.G636);
        config.fuel.enabled = true;
        config.clock.z = config.fuel.z = 10;
        config.information.z = 9;
        config.validate();
        check(config.window(SceneConfig.Kind.INFORMATION).z == 9
                && config.window(SceneConfig.Kind.CLOCK) == null
                && config.window(SceneConfig.Kind.FUEL) == null, "shared window owns field placement");
        config.information.z = 10;
        invalid(config, "information over the lamps on dpy-1");
        config = new SceneConfig(Vehicle.G636);
        config.separateInformation = true;
        config.clock.z = 9;
        config.validate();
        config.clock.z = 10;
        invalid(config, "clock over the lamps on dpy-1");
        config = new SceneConfig(Vehicle.G636);
        config.fuel.enabled = true;
        config.separateInformation = true;
        config.fuel.z = 10;
        invalid(config, "fuel over the lamps on dpy-1");
        config = new SceneConfig(Vehicle.G636);
        config.background.enabled = true;
        config.background.display = 1;
        config.background.z = 3;
        invalid(config, "background over the cluster on dpy-1");
        config.background.z = 2;
        config.validate();
        config = new SceneConfig(Vehicle.G636);
        config.background.enabled = true;
        config.separateInformation = true;
        config.clock.display = 2;
        config.clock.z = config.background.z;
        invalid(config, "same z on one display");
        config = new SceneConfig(Vehicle.G636);
        config.fuel.enabled = true;
        config.separateInformation = true;
        config.fuel.z = config.clock.z;
        invalid(config, "clock and fuel with the same z");
        config.fuel.display = 2;
        config.validate();
        config = new SceneConfig(Vehicle.G636);
        config.fuel.enabled = true;
        config.background.enabled = true;
        config.separateInformation = true;
        int[][] zs = {{-98, -99, -100}, {9, 8, 2}, {2, 1, 0}, {100, 50, 10}};
        for (int display = 1; display <= 2; display++) {
            config.clock.display = config.fuel.display = config.background.display = display;
            for (int[] z : zs) {
                config.clock.z = z[0];
                config.fuel.z = z[1];
                config.background.z = z[2];
                if (display == 1 && z[0] >= 10) {
                    invalid(config, "upper layers on dpy-1");
                    continue;
                }
                config.validate();
                check(DimDaemon.command(config.background).endsWith(" --z " + z[2])
                        && DimDaemon.command(config.fuel).equals("/tmp/ghudbridgelited-dim-fuel"
                                + display + " --port 50212 --z " + z[1]),
                        "chosen z reaches daemon command");
            }
        }
        config.clock.display = 3;
        invalid(config, "unsupported display 3");
        config.clock.display = 2;
        config.clock.z = 101;
        invalid(config, "daemon upper z limit");
        config.clock.z = -101;
        invalid(config, "daemon lower z limit");
        config = new SceneConfig(Vehicle.G636);
        config.fuel.enabled = true;
        config.fuelLiters = config.fuelFree = false;
        invalid(config, "fuel without parts");
        check(DimDaemon.runningNames("123 /tmp/ghudbridgelited-dim-clock1 --port 50210\n"
                + "124 /tmp/ghudbridgelited-dim-background2 --port 50211\n"
                + "125 /tmp/ghudbridgelited-dim1\n126 /apps/ghudbridgelited-dim1\n"
                + "127 /tmp/ghudbridgelited\n128 /tmp/ghudbridgelited-dim-clock1\n"
                + "129 /tmp/ghudbridgelited-dim-background2-other\n"
                + "130 /tmp/ghudbridgelited-dim-fuel1 --port 50212\n").equals(Arrays.asList(
                        "ghudbridgelited-dim-clock1", "ghudbridgelited-dim-background2",
                        "ghudbridgelited-dim1", "ghudbridgelited-dim-fuel1")), "process ownership");
        List<String[]> processes = DimDaemon.processes(
                "  123 /tmp/ghudbridgelited-dim-clock1  --port 50210 --z 7 \n");
        check(processes.size() == 1 && processes.get(0)[0].equals("123")
                && processes.get(0)[1].equals(DimDaemon.command(new SceneConfig(Vehicle.G636).clock)),
                "running daemon matches its command line");
        byte[] bin;
        try (java.io.InputStream in = getTargetContext().getAssets().open(DimDaemon.NAME)) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = in.read(chunk)) >= 0) {
                bytes.write(chunk, 0, n);
            }
            bin = bytes.toByteArray();
        }
        byte[] patched = DimDaemon.withDisplay(bin.clone(), 2);
        int differences = 0;
        for (int i = 0; i < bin.length; i++) {
            if (bin[i] != patched[i]) {
                differences++;
                check(i >= 0x4964 && i < 0x4968 || i >= 0x5090 && i < 0x5094,
                        "patch escaped display instructions");
            }
        }
        check(differences > 0, "display patch");
        pass("layer limits restored, display patch and only owned process names");
    }

    private void fuelData() throws Exception {
        Fuel fuel = Fuel.of(50d, Fuel.MULTIPLIER, Fuel.OFFSET, 0);
        check(fuel.liters == 29 && fuel.freeLiters == 25 && fuel.capacityLiters == 54, "default formula");
        check(Fuel.of(0d, Fuel.MULTIPLIER, Fuel.OFFSET, 0).litersText().equals("<4")
                && Fuel.of(0d, Fuel.MULTIPLIER, Fuel.OFFSET, 0).freeText().equals(">50"), "floor bounds");
        check(Fuel.of(null, Fuel.MULTIPLIER, Fuel.OFFSET, 0) == null, "no reading");
        check(Fuel.of(100d, 0.6f, 0, 0).liters == 60, "custom formula");
        SceneConfig config = new SceneConfig();
        check(SceneRenderer.fuel(config, 50d).equals("залито 29 л\nсвоб. 25 л"), "fuel text");
        check(SceneRenderer.fuel(config, null).equals("залито — л\nсвоб. — л"), "fuel text without data");
        config.fuelFree = false;
        check(SceneRenderer.fuel(config, 50d).equals("залито 29 л"), "liters only");
        // Ответ моста: неявный broadcast со строковыми extras, другой датчик игнорируется.
        android.content.Intent other = new android.content.Intent(CarSensors.SENSOR_FLOAT_CHANGED)
                .putExtra("id", "123").putExtra("value", "7");
        android.content.Intent result = new android.content.Intent(CarSensors.SENSOR_FLOAT_RESULT)
                .putExtra("id", String.valueOf(CarSensors.SENSOR_FUEL_PERCENTAGE))
                .putExtra("value", "75.0");
        CarSensors.accept(result);
        CarSensors.accept(other);
        check(Double.valueOf(75).equals(CarSensors.value(CarSensors.SENSOR_FUEL_PERCENTAGE)), "sensor value from bridge");
        CarSensors sensor = new CarSensors(getTargetContext(), false);
        runOnMainSync(sensor::start);
        try {
            // Если на устройстве стоит ГИБ, он ответит на запрос при start(); ждём этот ответ.
            Thread.sleep(1500);
            getTargetContext().sendBroadcast(new android.content.Intent(CarSensors.SENSOR_FLOAT_CHANGED)
                    .putExtra("id", CarSensors.SENSOR_FUEL_PERCENTAGE).putExtra("value", 40f));
            await(() -> Double.valueOf(40).equals(CarSensors.value(CarSensors.SENSOR_FUEL_PERCENTAGE)), 3000, "registered receiver");
        } finally {
            runOnMainSync(sensor::stop);
        }
        config = new SceneConfig();
        config.fuel.enabled = true;
        config.fuel.z = 4;
        config.fuelOffset = 2.5f;
        config.fill = Backgrounds.ASSET + "c01-night-highway.webp";
        SceneConfig copy = SceneConfig.fromJson(config.toJson());
        check(copy.toJson().equals(config.toJson()) && copy.fuel.enabled && copy.fuel.z == 4
                && copy.fuelOffset == 2.5f && copy.password.equals(config.password), "JSON round trip");
        pass("fuel formula, text, GInputBridge sensor and saved scene JSON");
    }

    private void backgroundCatalog() throws IOException {
        Backgrounds.init(getTargetContext());
        check(Backgrounds.PRESETS.length == Backgrounds.LABELS.length, "background labels");
        SceneConfig config = new SceneConfig(Vehicle.G636);
        config.background.enabled = true;
        config.clock.enabled = config.grid = false;
        Bitmap frame = Bitmap.createBitmap(1920, 532, Bitmap.Config.ARGB_8888);
        int rows = (Backgrounds.PRESETS.length + 4) / 5;
        Bitmap sheet = Bitmap.createBitmap(5 * 480, rows * 133, Bitmap.Config.ARGB_8888);
        Canvas overview = new Canvas(sheet);
        android.graphics.Paint filter = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        ScenePreview preview = new ScenePreview(getTargetContext());
        preview.layout(0, 0, 1920, 532);
        int i = 0;
        for (String id : Backgrounds.PRESETS) {
            config.fill = id;
            if (Backgrounds.isImage(id)) {
                Bitmap full = Backgrounds.image(id);
                check(full != null && full.getWidth() == 1920 && full.getHeight() == 532, id);
                Bitmap tile = Backgrounds.thumbnail(id, 150);
                check(tile != null, "thumbnail " + id);
                tile.recycle();
            } else {
                check(Backgrounds.GRADIENT.equals(id), "only test gradient");
            }
            preview.update(config, true);
            preview.draw(new Canvas(frame));
            int x = i % 5 * 480;
            int y = i / 5 * 133;
            overview.drawBitmap(frame, null, new android.graphics.Rect(x, y, x + 480, y + 133), filter);
            i++;
        }
        try (java.io.FileOutputStream out = getTargetContext().openFileOutput("catalog.png", 0)) {
            sheet.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        frame.recycle();
        sheet.recycle();
        pass("preview and thumbnails for " + i + " backgrounds");
    }

    private void renderAndCodec() {
        SceneConfig config = new SceneConfig();
        config.grid = false;
        config.fill = Backgrounds.COLOR;
        Bitmap bitmap = Bitmap.createBitmap(1920, 532, Bitmap.Config.ARGB_8888);
        SceneRenderer.draw(new Canvas(bitmap), config, config.background, "12:34");
        check(bitmap.getPixel(1000, 300) == config.color, "background color");
        byte[] pixels = new byte[1920 * 532 * 4];
        bitmap.copyPixelsToBuffer(ByteBuffer.wrap(pixels));
        byte[] frame = Gcp.frame(pixels, 1920, 532);
        check(Arrays.equals(pixels, decodeFrame(frame)), "full-size RLE round trip");
        check(frame.length < 50000, "solid background compression");
        bitmap.recycle();
        bitmap = Bitmap.createBitmap(300, 100, Bitmap.Config.ARGB_8888);
        config.plate = false;
        SceneRenderer.draw(new Canvas(bitmap), config, config.clock, "12:34");
        check(bitmap.getPixel(0, 0) == 0, "clock transparent corner");
        bitmap.recycle();
        config.alpha = 128;
        bitmap = Bitmap.createBitmap(1920, 532, Bitmap.Config.ARGB_8888);
        SceneRenderer.draw(new Canvas(bitmap), config, config.background, "12:34");
        check((bitmap.getPixel(1000, 300) >>> 24) == 128, "background opacity");
        bitmap.recycle();
        // Картинка-фон: center-crop на всё окно, кадр без потерь и в пределах max_payload демона.
        java.io.File file = new java.io.File(getTargetContext().getCacheDir(), "test-bg.png");
        Bitmap source = Bitmap.createBitmap(400, 100, Bitmap.Config.ARGB_8888);
        new Canvas(source).drawColor(0xffff0000);
        new Canvas(source).drawRect(200, 0, 400, 100, new android.graphics.Paint());
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
            source.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        source.recycle();
        config.alpha = 255;
        config.fill = Backgrounds.FILE + file.getAbsolutePath();
        bitmap = Bitmap.createBitmap(1920, 532, Bitmap.Config.ARGB_8888);
        SceneRenderer.draw(new Canvas(bitmap), config, config.background, "12:34");
        check(bitmap.getPixel(300, 266) == 0xffff0000 && bitmap.getPixel(1700, 266) == 0xff000000,
                "image background cover");
        bitmap.copyPixelsToBuffer(ByteBuffer.wrap(pixels));
        frame = Gcp.frame(pixels, 1920, 532);
        check(Arrays.equals(pixels, decodeFrame(frame)), "image frame round trip");
        check(frame.length <= 1920 * 532 * 4 + (1920 * 532 >> 7) + 0x58, "daemon max_payload");
        bitmap.recycle();
        check(file.delete(), "test image cleanup");
        pass("Canvas color, transparency, image fill and full 1920x532 frame codec");
    }

    private void twoLayersAndSnapshot() throws Exception {
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false);
                FakeDaemon clock = new FakeDaemon(50210, 0, false)) {
            SceneConfig config = local();
            config.seconds = true;
            config.grid = false;
            SceneSession session = new SceneSession(getTargetContext(), config, s -> { });
            int x = config.clock.x;
            config.clock.x = 900; // Сессия обязана сохранить исходную геометрию.
            session.start();
            try {
                await(() -> bg.frames >= 1 && clock.frames >= 3, 7000, "both layers sending");
                check(bg.frames == 1 && bg.pings > 0, "static background sent only once");
                check(intAt(clock.hello, 4) == x, "immutable session coordinates");
                check(intAt(bg.hello, 12) == 1920 && intAt(bg.hello, 16) == 532,
                        "full-size background HELLO");
                check(decodeFrame(bg.frame).length == 1920 * 532 * 4, "received background");
                clock.disconnect();
                check(bg.closed.await(3, TimeUnit.SECONDS), "one failure closes other layer");
            } finally {
                session.stop();
            }
            bg.assertHealthy();
            clock.assertHealthy();
        }
        pass("two ports, frozen config, static background and disconnect rollback");
    }

    private void previewOrder() {
        runOnMainSync(() -> {
            SceneConfig config = new SceneConfig(Vehicle.G636);
            config.separateInformation = true;
            config.grid = false;
            config.fill = Backgrounds.COLOR;
            config.background.enabled = true;
            config.background.z = 1;
            config.clock.display = 2;
            config.clock.z = 0;
            int[] hidden = previewPixels(config);
            config.clock.enabled = false;
            check(Arrays.equals(hidden, previewPixels(config)), "higher z hides clock on same display");
            config.clock.enabled = true;
            config.clock.z = 2;
            check(!Arrays.equals(hidden, previewPixels(config)), "higher clock z becomes visible");
            config.background.display = 1;
            config.background.z = -100;
            config.clock.z = 100;
            check(Arrays.equals(hidden, previewPixels(config)), "display order takes priority over z");
            config.clock.enabled = false;
            config.background.display = 3;
            invalid(config, "central display excluded from DIM");
        });
        pass("preview respects z, physical display order and central-screen isolation");
    }

    private int[] previewPixels(SceneConfig config) {
        ScenePreview preview = new ScenePreview(getTargetContext());
        preview.update(config, true);
        preview.layout(0, 0, 1920, 532);
        Bitmap bitmap = Bitmap.createBitmap(1920, 532, Bitmap.Config.ARGB_8888);
        preview.draw(new Canvas(bitmap));
        int[] pixels = new int[1920 * 532];
        bitmap.getPixels(pixels, 0, 1920, 0, 0, 1920, 532);
        bitmap.recycle();
        return pixels;
    }

    private void delayedSecondWindow() throws Exception {
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false);
                FakeDaemon clock = new FakeDaemon(50210, 2800, false)) {
            SceneSession session = new SceneSession(getTargetContext(), local(), s -> { });
            session.start();
            try {
                await(() -> clock.frames > 0, 5000, "delayed second HELLO_ACK");
                check(bg.pings >= 4, "heartbeat while second window opens");
                check(!bg.watchdogExpired, "background watchdog");
            } finally {
                session.stop();
            }
        }
        pass("background stays alive during delayed second handshake");
    }

    private void refusedSecondWindow() throws Exception {
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false);
                FakeDaemon clock = new FakeDaemon(50210, 0, true)) {
            SceneSession session = new SceneSession(getTargetContext(), local(), s -> { });
            session.start();
            try {
                check(bg.closed.await(5, TimeUnit.SECONDS), "refused window rolls back first");
            } finally {
                session.stop();
            }
        }
        pass("second-window refusal closes the first window");
    }

    void checkDeposits() {
        Bitmap image = Bitmap.createBitmap(1920, 532, Bitmap.Config.ARGB_8888);
        SceneConfig atlas = new SceneConfig(Vehicle.G636);
        SceneConfig city = new SceneConfig(Vehicle.CITYRAY);
        check(atlas.depositMask() == 0, "no deposits without precipitation on Atlas");
        check(city.depositMask() == 32, "Cityray flag active for PRND cutout without precipitation");
        atlas.background.enabled = city.background.enabled = true;
        for (int mask = 1; mask <= 31; mask++) {
            atlas.snow = city.snow = (mask & 1) != 0 ? 50 : 0;
            atlas.particles[0].density = city.particles[0].density = (mask & 2) != 0 ? 50 : 0;
            atlas.particles[1].density = city.particles[1].density = (mask & 4) != 0 ? 50 : 0;
            atlas.particles[4].density = city.particles[4].density = (mask & 8) != 0 ? 50 : 0;
            atlas.particles[6].density = city.particles[6].density = (mask & 16) != 0 ? 50 : 0;
            check(intAt(Gcp.effects(atlas), 132) == mask, "Atlas deposit flags");
            check(intAt(Gcp.effects(city), 132) == (mask | 32), "Cityray screen bottom");
            check(effectPixels(image, atlas, 60000) > 0, "precipitation visible");
            if (Integer.bitCount(mask) != 1 && mask != 31) continue;
            for (SceneConfig config : new SceneConfig[] {atlas, city}) {
                Deposits deposits = new Deposits();
                deposits.update(config, 0);
                check(depositPixels(image, deposits, config, 0) == 0, "empty at start");
                int half = depositPixels(image, deposits, config, 300000);
                check(half > 0, "halfway " + mask);
                deposits.update(config, 300000);
                check(depositPixels(image, deposits, config, 600000) > half, "growth " + mask);
                Bitmap full = image.copy(image.getConfig(), false);
                depositPixels(image, deposits, config, 900000);
                check(full.sameAs(image), "settled cache " + mask);
                if (mask == 16) {
                    config.cyberColor = 1;
                    config.particles[6].density = 80;
                    deposits.update(config, 900000);
                    check(depositPixels(image, deposits, config, 900000) > 0 && !full.sameAs(image),
                            "recolor settled glyphs without restarting");
                }
                full.recycle();
            }
        }
        Deposits deposits = new Deposits();
        deposits.update(atlas, 0);
        atlas.snow = 0;
        deposits.update(atlas, 600000);
        int others = depositPixels(image, deposits, atlas, 600000);
        atlas.snow = 60;
        deposits.update(atlas, 600000);
        check(others > 0 && depositPixels(image, deposits, atlas, 600000) == others, "only snow restarts");
        check(depositPixels(image, deposits, atlas, 1200000) > others, "snow returns");
        image.recycle();
        pass("Android deposits, ten-minute growth, independent restart, Atlas contour and Cityray PRND");
    }

    private static int depositPixels(Bitmap image, Deposits deposits, SceneConfig config, long now) {
        image.eraseColor(0);
        deposits.draw(new Canvas(image), config.background, now);
        int[] row = new int[image.getWidth()];
        int count = 0;
        boolean city = Vehicle.cityray(config.vehicle);
        for (int y = 420; y < image.getHeight(); y++) {
            image.getPixels(row, 0, row.length, 0, y, row.length, 1);
            for (int x = 0; x < row.length; x++) {
                if (row[x] == 0) continue;
                if (city) check(y >= 510 && (x < 1815 || x >= 1890), "Cityray PRND");
                else check(y < 480 && (x < 900 || x > 1000), "Atlas centre");
                count++;
            }
        }
        return count;
    }

    private void backgroundEffects() throws Exception {
        SceneConfig city = new SceneConfig(Vehicle.CITYRAY);
        city.background.enabled = city.grid = true;
        city.edgeShade = 100;
        city.background.w = 200;
        city.prepareBackground();
        check(!city.background.enabled, "Cityray ignores wallpaper and shade");
        city.snow = 50;
        city.prepareBackground();
        city.validate();
        city = SceneConfig.fromJson(city.toJson());
        city.validate();
        check(city.effectsOnly && city.animatedBackground() && !city.grid && city.edgeShade == 0
                && city.background.display == 2 && city.background.z == 4
                && city.background.w == 1920 && city.background.h == 532,
                "Cityray effects restored on dpy-2 z=4");
        city.information.z = 4;
        invalid(city, "Cityray information conflicts with effects");
        city.clock.enabled = false;
        city.host = "127.0.0.1";
        city.password = "";
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false)) {
            SceneSession session = new SceneSession(getTargetContext(), city, s -> { });
            session.start();
            try {
                await(() -> bg.effects == 1, 4000, "Cityray effects start");
                check(bg.frame.length == 0, "Cityray empty BASE");
            } finally {
                session.stop();
            }
            check(bg.closed.await(3, TimeUnit.SECONDS), "Cityray window closes");
        }
        pass("Cityray transparent effects, layer conflict, restart and empty BASE");
        checkDeposits();
        SceneConfig split = local();
        split.snow = 100;
        split.snowSize = 300;
        split.background.display = 1;
        split.background.z = 2;
        invalid(split, "effects must stay below cluster");
        split.background.z = 1;
        split.validate();
        split.background.display = 2;
        split.background.z = 0;
        split.information.display = split.clock.display = 2;
        split.information.z = split.clock.z = 1;
        invalid(split, "effects must stay below information");
        split.information.z = split.clock.z = 2;
        split.validate();
        split.background.w = 400;
        split.background.h = 100;
        split.alpha = 0;
        split.edgeShade = 300;
        split.shadeWidth = 100;
        Bitmap frame = Bitmap.createBitmap(400, 100, Bitmap.Config.ARGB_8888);
        SceneRenderer.draw(new Canvas(frame), split, split.background, "");
        int bright = 0;
        for (int y = 0; y < 100; y++) {
            for (int x = 0; x < 60; x++) {
                int pixel = frame.getPixel(x, y);
                if ((pixel >>> 24) > 80 && (pixel & 255) > 240) bright++;
            }
        }
        check(bright > 0, "snow visible at fully shaded edge above transparent background");
        frame.recycle();
        pass("separate effects layer above shaded background and below instruments");
        SceneConfig config = local();
        config.clock.enabled = false;
        config.grid = false;
        config.color = 0xffffffff;
        config.edgeShade = 100;
        config.shadeWidth = 50;
        Bitmap image = Bitmap.createBitmap(400, 100, Bitmap.Config.ARGB_8888);
        config.background.w = 400;
        config.background.h = 100;
        SceneRenderer.draw(new Canvas(image), config, config.background, "");
        check(image.getPixel(200, 50) == config.color && image.getPixel(120, 50) == config.color
                && (image.getPixel(0, 50) & 255) < 10 && (image.getPixel(200, 0) & 255) < 10,
                "shade preserves centre and darkens both axes");
        for (int mask = 0; mask < 16; mask++) {
            config.shadeLeft = (mask & 1) != 0;
            config.shadeRight = (mask & 2) != 0;
            config.shadeTop = (mask & 4) != 0;
            config.shadeBottom = (mask & 8) != 0;
            SceneRenderer.draw(new Canvas(image), config, config.background, "");
            check(((image.getPixel(0, 50) & 255) < 10) == config.shadeLeft
                    && ((image.getPixel(399, 50) & 255) < 10) == config.shadeRight
                    && ((image.getPixel(200, 0) & 255) < 10) == config.shadeTop
                    && ((image.getPixel(200, 99) & 255) < 10) == config.shadeBottom
                    && image.getPixel(200, 50) == config.color, "shade sides " + mask);
        }
        for (boolean all : new boolean[] {true, false}) {
            config.shadeTop = config.shadeBottom = config.shadeRight = all;
            for (int strength : new int[] {100, 200, 300}) {
                config.edgeShade = strength;
                SceneRenderer.draw(new Canvas(image), config, config.background, "");
                int expected = Math.max(0, Math.round(255 * (1 - 0.495f * strength / 100)));
                check(Math.abs((image.getPixel(50, 50) & 255) - expected) < 4
                        && image.getPixel(105, 50) == config.color, "shade strength " + strength);
            }
        }
        config.shadeBottom = true;
        config.snow = 70;
        int normal = effectPixels(image, config, 1000);
        config.snowSize = 250;
        check(effectPixels(image, config, 1000) > normal * 2, "larger flakes");
        Bitmap normalSpeed = image.copy(image.getConfig(), false);
        config.snowSpeed = 50;
        effectPixels(image, config, 1000);
        check(!normalSpeed.sameAs(image), "fall speed changes flake positions");
        normalSpeed.recycle();
        SceneConfig test = new SceneConfig(config);
        test.edgeShade = 0;
        for (int mask = 0; mask < 1024; mask++) {
            test.snow = (mask & 1) == 0 ? 0 : 50;
            test.fireflies = (mask & 2) == 0 ? 0 : 18;
            for (int i = 0; i < test.particles.length; i++) {
                test.particles[i].density = (mask & (8 << i)) == 0 ? 0 : 55;
            }
            test.fog = (mask & 4) == 0 ? 0 : 60;
            test.validate();
            check(test.animatedBackground() == (mask != 0), "animated mode " + mask);
            check((effectPixels(image, test, 1000) > 0) == (mask != 0), "preview " + mask);
            if (Integer.bitCount(mask) == 1) {
                Bitmap still = image.copy(image.getConfig(), false);
                effectPixels(image, test, 4000);
                check(!still.sameAs(image), "effect moves " + mask);
                still.recycle();
            }
        }
        image.recycle();
        config.background.w = SceneConfig.WIDTH;
        config.background.h = SceneConfig.HEIGHT;
        config.color = 0xff10243a;
        SceneConfig copy = SceneConfig.fromJson(new SceneConfig(config).toJson());
        check(copy.snow == 70 && copy.edgeShade == 300 && copy.shadeWidth == 50
                && copy.snowSize == 250 && copy.snowSpeed == 50 && !copy.shadeTop && !copy.shadeRight
                && copy.shadeLeft && copy.shadeBottom, "effect persistence");
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false)) {
            SceneSession session = new SceneSession(getTargetContext(), copy, s -> { });
            session.start();
            try {
                await(() -> bg.effects == 1 && bg.pings >= 2, 5000, "native snow heartbeat");
                check(bg.frames == 1 && bg.frame.length == 1920 * 532 * 4
                        && intAt(bg.frame, 0) == 0xff3a2410, "one unshaded RGBA base");
                check(bg.params.length == 144 && intAt(bg.params, 0) == 70
                        && intAt(bg.params, 4) == 250 && intAt(bg.params, 8) == 50
                        && intAt(bg.params, 12) == 300 && intAt(bg.params, 16) == 50
                        && intAt(bg.params, 20) == 9 && intAt(bg.params, 24) == 255, "effect payload");
                config.snowSpeed = 200;
                config.alpha = 128;
                config.shadeLeft = false;
                check(session.update(config), "update native settings");
                await(() -> bg.effects == 2, 2000, "settings received");
                check(bg.frames == 1 && intAt(bg.params, 8) == 200 && intAt(bg.params, 20) == 8
                        && intAt(bg.params, 24) == 128, "no repeated base on effect change");
                config.fireflies = config.snow;
                config.snow = 0;
                config.fireflySize = config.snowSize;
                config.fireflySpeed = config.snowSpeed;
                SceneConfig lights = SceneConfig.fromJson(config.toJson());
                check(lights.fireflies == 70 && lights.fireflySize == 250 && lights.fireflySpeed == 200,
                        "firefly persistence");
                check(session.update(lights), "switch to fireflies");
                await(() -> bg.effects == 3, 2000, "fireflies received");
                check(bg.frames == 1 && intAt(bg.params, 28) == 70 && intAt(bg.params, 0) == 0, "switch without base");
                config.snow = config.fireflies;
                config.fireflies = 0;
                check(session.update(config), "switch back to snow");
                await(() -> bg.effects == 4, 2000, "snow received");
                check(bg.frames == 1 && intAt(bg.params, 28) == 0 && intAt(bg.params, 0) == 70, "snow without base");
                config.fog = 65;
                config.fogSpeed = 175;
                for (int i = 0; i < config.particles.length; i++) {
                    config.particles[i].density = 40 + i;
                    config.particles[i].size = 90 + i;
                    config.particles[i].speed = 130 + i;
                }
                config.fireflies = 18;
                config.cyberColor = 2;
                config.cyberLength = 175;
                SceneConfig combined = SceneConfig.fromJson(config.toJson());
                check(combined.snow == 70 && combined.fireflies == 18 && combined.fog == 65
                        && combined.fogSpeed == 175, "combined settings persistence");
                check(session.update(combined), "all effects together");
                await(() -> bg.effects == 5, 2000, "combined effects received");
                check(bg.frames == 1 && intAt(bg.params, 0) == 70 && intAt(bg.params, 28) == 18
                        && intAt(bg.params, 40) == 65 && intAt(bg.params, 44) == 175, "combined without base");
                check(intAt(bg.params, 136) == 2 && intAt(bg.params, 140) == 175, "cyber palette and length");
                config.color = 0xff224466;
                check(session.update(config), "replace base");
                await(() -> bg.effects == 6, 2000, "replacement received");
                check(bg.frames == 2 && intAt(bg.frame, 0) == 0xff664422, "one replacement base");
                for (int i = 0; i < config.particles.length; i++) {
                    int offset = 48 + i * 12;
                    check(intAt(bg.params, offset) == 40 + i && intAt(bg.params, offset + 4) == 90 + i
                            && intAt(bg.params, offset + 8) == 130 + i, "particle settings " + i);
                    config.particles[i].density = 0;
                }
                config.snow = config.fireflies = config.fog = 0;
                check(!session.update(config) && !DimDaemon.signature(copy).equals(DimDaemon.signature(config)),
                        "static mode requires the legacy daemon");
            } finally {
                session.stop();
            }
            check(bg.closed.await(3, TimeUnit.SECONDS), "background closes");
        }
        SceneConfig overlay = local();
        overlay.clock.enabled = overlay.background.enabled = false;
        overlay.alpha = 0;
        overlay.grid = true;
        overlay.prepareBackground();
        check(!overlay.anyEnabled(), "no empty background window");
        overlay.edgeShade = 100;
        overlay.prepareBackground();
        overlay.validate();
        check(overlay.anyEnabled() && overlay.effectsOnly && !overlay.animatedBackground()
                && overlay.alpha == 255 && !overlay.grid, "standalone edge shading");
        Bitmap shade = Bitmap.createBitmap(1920, 532, Bitmap.Config.ARGB_8888);
        SceneRenderer.draw(new Canvas(shade), overlay, overlay.background, "");
        check(shade.getPixel(960, 266) == 0 && (shade.getPixel(0, 266) >>> 24) > 240,
                "transparent centre, shaded edges");
        shade.recycle();
        overlay.snow = 50;
        SceneConfig restored = SceneConfig.fromJson(new SceneConfig(overlay).toJson());
        check(restored.effectsOnly && restored.animatedBackground(), "effects survive restart");
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false)) {
            SceneSession session = new SceneSession(getTargetContext(), restored, s -> { });
            session.start();
            try {
                await(() -> bg.effects == 1, 4000, "transparent start");
                check(bg.frame.length == 0, "no wallpaper pixels sent");
                restored.effectsOnly = false;
                check(session.update(restored), "enable wallpaper");
                await(() -> bg.effects == 2, 3000, "wallpaper loaded");
                check(bg.frame.length == 1920*532*4, "full base");
                restored.effectsOnly = true;
                check(session.update(restored), "disable wallpaper");
                await(() -> bg.effects == 3, 3000, "wallpaper cleared");
                check(bg.frame.length == 0, "reset to transparent");
            } finally {
                session.stop();
            }
            check(bg.closed.await(3, TimeUnit.SECONDS), "transparent window closes");
        }
        pass("independent effects, transparency, wallpaper on and off");
        check(DimDaemon.runningNames("123 /tmp/atlasdim-background 2 0 127 0 0 1\n"
                + "124 /tmp/atlasdim-background-extra").equals(Arrays.asList("atlasdim-background")),
                "only our exact daemon name");
        pass("native snow and fireflies, single base, 144-byte combined effects, base replacement and daemon selection");
    }

    /** Requires the host test server on the emulator's 10.0.2.2 loopback alias. */
    private void hostBackgroundSession() throws Exception {
        SceneConfig config = local();
        config.host = "10.0.2.2";
        config.clock.enabled = false;
        config.grid = false;
        config.snow = 60;
        for (SceneConfig.Particles p : config.particles) p.density = 45;
        config.fill = Backgrounds.ASSET + "c05-dusk-forest.webp";
        CountDownLatch sent = new CountDownLatch(1);
        CountDownLatch ended = new CountDownLatch(1);
        SceneSession session = new SceneSession(getTargetContext(), config, new SceneSession.Listener() {
            @Override public void onState(String text) {
                if (text.contains("анимация QNX, фонов 1")) sent.countDown();
            }
            @Override public void onEnd() { ended.countDown(); }
        });
        session.start();
        try {
            check(sent.await(6, TimeUnit.SECONDS), "host accepts base");
            config.effectsOnly = true;
            config.edgeShade = 220;
            config.snow = 0;
            config.fireflies = 18;
            config.fog = 60;
            config.fireflySize = 150;
            check(session.update(config), "host effects update");
            check(!ended.await(2, TimeUnit.SECONDS), "host session alive");
        } finally {
            session.stop();
        }
        check(ended.await(3, TimeUnit.SECONDS), "host session finished");
        pass("Android to native host session");
    }

    private static int effectPixels(Bitmap image, SceneConfig config, long timeMs) {
        image.eraseColor(0);
        SceneRenderer.drawEffects(new Canvas(image), config, image.getWidth(), image.getHeight(),
                new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), timeMs);
        int[] pixels = new int[image.getWidth() * image.getHeight()];
        image.getPixels(pixels, 0, image.getWidth(), 0, 0, image.getWidth(), image.getHeight());
        int count = 0;
        for (int pixel : pixels) {
            if ((pixel & 255) > 0) count++;
        }
        return count;
    }

    void profiles() throws Exception {
        Backgrounds.init(getTargetContext());
        android.content.SharedPreferences draft = getTargetContext().getSharedPreferences("profile-test", 0);
        draft.edit().clear().putString("fill", "my-wallpaper").putInt("rpmSize", 83)
                .putString("clock.x", "155").putString("host", "test-host")
                .putString("password", "test-only").putString(SceneService.KEY_SCENE, "active-scene").apply();
        check(AppearanceProfile.current(draft) == AppearanceProfile.PERSONAL, "existing draft is personal");
        draft.edit().putBoolean("rpmHorizontal", true).putBoolean("speedFlipped", true)
                .putBoolean("speedHideMarks", true).putInt("speedSize", 115).apply();
        String personal = SettingsBackup.snapshot(draft, "", true);
        AppearanceProfile.PERSONAL.resetPreset(draft);
        check(personal.equals(SettingsBackup.snapshot(draft, "", true)), "personal has no preset");
        for (String vehicle : Vehicle.ALL) {
            SceneConfig base = new SceneConfig(vehicle);
            base.rpmLayout.horizontal = base.speedLayout.flipped = true;
            base.speedLayout.hideMarks = true;
            base.clock.x = 155;
            base.cyberColor = 2;
            base.cyberLength = 180;
            base.particles[SceneConfig.ParticleKind.SAKURA.ordinal()].density = 50;
            java.util.Set<Integer> styles = new java.util.HashSet<>(), themes = new java.util.HashSet<>();
            for (AppearanceProfile profile : AppearanceProfile.values()) {
                if (profile == AppearanceProfile.PERSONAL) continue;
                SceneConfig preset = profile.defaults(base);
                preset.validate();
                SceneConfig.ParticleKind effect = switch (profile) {
                    case CITY -> SceneConfig.ParticleKind.CYBER;
                    case HIGHWAY -> SceneConfig.ParticleKind.RAIN;
                    case SPORT -> SceneConfig.ParticleKind.SPARKS;
                    case NIGHT -> SceneConfig.ParticleKind.STARS;
                    default -> throw new AssertionError(profile);
                };
                for (SceneConfig.ParticleKind kind : SceneConfig.ParticleKind.values()) {
                    check((preset.particles[kind.ordinal()].density > 0) == (kind == effect),
                            "independent preset effect " + vehicle + "/" + profile);
                }
                check(preset.rpmGauge && preset.rpmLayout.same(preset.speedLayout)
                        && !preset.rpmLayout.horizontal && !preset.rpmLayout.flipped && !preset.rpmLayout.hideMarks
                        && preset.clock.x == 155 && styles.add(preset.gaugeStyle) && themes.add(preset.gaugeTheme),
                        "distinct mirrored preset " + vehicle + "/" + profile);
                if (Vehicle.cityray(vehicle)) {
                    check(preset.effectsOnly && preset.androidMask == SceneConfig.LOCAL_GAUGES + preset.gaugeStyle,
                            "Cityray keeps stock wallpaper " + profile);
                } else if (!Vehicle.cityray(Vehicle.detect())) {
                    check(preset.androidMask == SceneConfig.ANDROID_BACKGROUND && Backgrounds.image(preset.fill) != null,
                            "Atlas wallpaper " + profile);
                }
            }
            check(base.rpmLayout.horizontal && base.speedLayout.flipped && base.speedLayout.hideMarks,
                    "presets leave the base layout intact");
        }
        check(AppearanceProfile.CITY.select(draft) && draft.getBoolean("urbanScale", false)
                && draft.getInt("rpmSize", 0) == 97 && !draft.getBoolean("rpmHorizontal", true)
                && !draft.getBoolean("speedFlipped", true), "city starts with its own layout");
        check(draft.getBoolean("cyberEnabled", false) && draft.getInt("cyberColor", -1) == 0
                && draft.getInt("cyberLength", 0) == 65, "city teal trails in editor");
        draft.edit().putString("clock.x", "234").putInt("rpmSize", 72).putBoolean("snowEnabled", true)
                .putString("host", "new-host").putString("fuel.offset", "2").apply();
        check(AppearanceProfile.SPORT.select(draft) && !draft.getBoolean("snowEnabled", true)
                && !draft.getBoolean("cyberEnabled", true) && draft.getBoolean("sparksEnabled", false)
                && draft.getInt("sparks", 0) == 10,
                "sport has independent effects");
        String exported = SettingsBackup.export(draft, "test");
        check(!exported.contains(AppearanceProfile.PREFIX) && !exported.contains("test-only"),
                "only selected profile is exported");
        SettingsBackup.parse(exported).apply(draft);
        check(AppearanceProfile.PERSONAL.select(draft) && "my-wallpaper".equals(draft.getString("fill", ""))
                && "155".equals(draft.getString("clock.x", "")) && draft.getInt("rpmSize", 0) == 83,
                "personal draft restored");
        check(personal.equals(SettingsBackup.snapshot(draft, "", true)), "exact personal settings restored");
        check(AppearanceProfile.CITY.select(draft) && draft.getBoolean("snowEnabled", false)
                && "234".equals(draft.getString("clock.x", "")) && draft.getInt("rpmSize", 0) == 72,
                "custom city restored");
        check("new-host".equals(draft.getString("host", "")) && "2".equals(draft.getString("fuel.offset", ""))
                && "active-scene".equals(draft.getString(SceneService.KEY_SCENE, "")), "shared settings unchanged");
        check(DriveMode.AREA == Integer.MIN_VALUE
                && DriveMode.decode(2) == DriveMode.COMFORT && DriveMode.decode(570491139) == DriveMode.SPORT
                && DriveMode.decode(570491145) == DriveMode.SNOW && DriveMode.decode(570491152) == DriveMode.ECO
                && DriveMode.decode(255) == null && DriveMode.decode(-1) == null, "drive mode codes");
        check(!DriveProfiles.enabled(draft) && DriveMode.COMFORT.assigned(draft) == AppearanceProfile.CITY
                && DriveMode.SNOW.assigned(draft) == null, "opt-in automatic profiles");
        DriveMode.COMFORT.received(draft);
        draft.edit().putBoolean(DriveMode.key("manual"), true)
                .putString(DriveMode.key("SPORT"), AppearanceProfile.HIGHWAY.name()).apply();
        DriveMode.COMFORT.received(draft);
        check(DriveProfiles.manual(draft), "same signal keeps manual profile");
        DriveMode.SPORT.received(draft);
        check(!DriveProfiles.manual(draft) && DriveMode.SPORT.assigned(draft) == AppearanceProfile.HIGHWAY,
                "mode change clears manual selection");
        draft.edit().putString(DriveMode.key("SPORT"), "").apply();
        check(DriveMode.SPORT.assigned(draft) == null, "explicit no change overrides default assignment");
        DriveMode.remember(draft, java.util.EnumSet.of(DriveMode.COMFORT, DriveMode.SPORT));
        check(DriveMode.known(draft).size() == 2, "detected modes");
        SceneConfig applied = new SceneConfig();
        applied.host = "active-host";
        applied.password = "active-password";
        applied.directCar = false;
        if (!Vehicle.cityray(Vehicle.current())) {
            applied.background.enabled = true;
            applied.background.display = 2;
            applied.background.z = 1;
            applied.androidMask = SceneConfig.ANDROID_BACKGROUND;
        }
        SceneConfig night = AppearanceProfile.NIGHT.resolve(draft, applied);
        check(night.rpmGauge && night.gaugeStyle == ClusterGauge.CHRONO
                && night.effectsOnly == Vehicle.cityray(Vehicle.current())
                && (Vehicle.cityray(Vehicle.current()) || night.background.z == 1),
                "fresh preset keeps active background z");
        SceneConfig old = AppearanceProfile.PERSONAL.resolve(draft, applied);
        check(old.clock.x == 155 && old.rpmLayout.percent == 83 && old.fill.equals("my-wallpaper"),
                "read profile from previous release");
        night.rpmLayout.set(505, 275, 84);
        AppearanceProfile.SPORT.save(draft, night, true);
        AppearanceProfile.SPORT.rename(draft, "Test");
        draft.edit().putString("fuel.multiplier", "0.6").putString("fuel.offset", "2").apply();
        SceneConfig mapped = AppearanceProfile.SPORT.resolve(draft, applied);
        check(mapped.rpmLayout.same(night.rpmLayout) && mapped.host.equals(applied.host) && !mapped.directCar
                && mapped.password.equals(applied.password) && !draft.getAll().toString().contains(applied.password)
                && Math.abs(mapped.fuelMultiplier - 0.6) < 0.001 && Math.abs(mapped.fuelOffset - 2) < 0.001,
                "copied profile uses active connection and fuel calibration");
        check(AppearanceProfile.current(draft) == AppearanceProfile.CITY
                && !SettingsBackup.export(draft, "test").contains(AppearanceProfile.PREFIX),
                "switching display does not replace editor or export private profiles");
        AppearanceProfile.CITY.resetPreset(draft);
        check(!draft.getBoolean("snowEnabled", true) && "234".equals(draft.getString("clock.x", ""))
                && draft.getInt("rpmSize", 0) == 97 && "active-scene".equals(draft.getString(SceneService.KEY_SCENE, "")),
                "reset only current preset visuals");
        check(AppearanceProfile.PERSONAL.select(draft) && personal.equals(SettingsBackup.snapshot(draft, "", true)),
                "reset preserves personal settings");
        pass("Independent appearance profiles, export and applied scene isolation");
    }

    void profileWidgets() {
        android.content.Context context = getTargetContext();
        runOnMainSync(() -> {
            for (boolean compact : new boolean[] {false, true}) {
                int width = compact ? 172 : 350;
                Bundle options = new Bundle();
                options.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width);
                options.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 124);
                android.widget.RemoteViews widget = ProfileWidget.views(context, options, compact);
                android.view.View view = widget.apply(context, new android.widget.FrameLayout(context));
                android.view.ViewGroup buttons = view.findViewById(R.id.profile_buttons);
                check(buttons.getChildCount() == (compact ? 2 : AppearanceProfile.values().length),
                        "profile widget controls");
                for (int i = 0; i < buttons.getChildCount(); i++) {
                    check(buttons.getChildAt(i).hasOnClickListeners(), "profile widget action " + i);
                }
                check(view.findViewById(R.id.automatic).hasOnClickListeners()
                        && view.findViewById(R.id.open_dim).hasOnClickListeners(), "widget header actions");
                int xml = compact ? R.xml.profiles_compact : R.xml.profiles_wide;
                try (android.content.res.XmlResourceParser parser = context.getResources().getXml(xml)) {
                    while (parser.next() != android.content.res.XmlResourceParser.START_TAG) {
                        check(parser.getEventType() != android.content.res.XmlResourceParser.END_DOCUMENT,
                                "missing widget metadata");
                    }
                    int image = parser.getAttributeResourceValue("http://schemas.android.com/apk/res/android",
                            "previewImage", 0);
                    check(image != 0 && context.getDrawable(image) != null, "widget picker preview");
                } catch (IOException | org.xmlpull.v1.XmlPullParserException e) {
                    throw new AssertionError(e);
                }
            }
        });
        pass("Both launcher widget layouts, actions and picker previews");
    }

    void rpmGauge() throws Exception {
        SceneConfig c = new SceneConfig(Vehicle.G636);
        check(!c.rpmGauge && !SceneConfig.fromJson("{}").rpmGauge, "gauge opt-in");
        c.background.enabled = true;
        c.rpmGauge = true;
        c.urbanScale = true;
        c.gaugeStyle = ClusterGauge.VERTICAL;
        c.gaugeTheme = ClusterGauge.THEME_SPORT;
        invalid(c, "gauge requires Android");
        c.androidMask = SceneConfig.ANDROID_BACKGROUND;
        SceneConfig copy = SceneConfig.fromJson(new SceneConfig(c).toJson());
        copy.validate();
        check(copy.rpmGauge && copy.urbanScale
                && !SceneConfig.fromJson("{}").urbanScale
                && copy.gaugeStyle == ClusterGauge.VERTICAL
                && copy.gaugeTheme == ClusterGauge.THEME_SPORT, "gauges saved");
        c.background.w--;
        invalid(c, "clipped gauge");
        SceneConfig city = new SceneConfig(Vehicle.CITYRAY);
        check(copy.maskShape == SceneConfig.MASK_EXACT && city.maskShape == SceneConfig.MASK_SLIM,
                "Atlas clean and Cityray slim defaults");
        SceneConfig cityClean = SceneConfig.fromJson(new org.json.JSONObject(city.toJson())
                .put("maskStyle", SceneConfig.MASK_EXACT).toString());
        cityClean.rpmGauge = true;
        cityClean.prepareBackground();
        cityClean.validate();
        check(cityClean.maskShape == SceneConfig.MASK_EXACT, "Cityray can select clean");
        city.background.enabled = city.rpmGauge = true;
        city.androidMask = SceneConfig.ANDROID_BACKGROUND;
        invalid(city, "direct gauge on Cityray");
        for (String vehicle : Vehicle.ALL) {
            SceneConfig overlay = new SceneConfig(vehicle);
            overlay.clock.enabled = false;
            overlay.rpmGauge = true;
            overlay.gaugeStyle = ClusterGauge.MATRIX;
            overlay.gaugeTheme = ClusterGauge.THEME_COBALT;
            overlay.prepareBackground();
            overlay.rpmLayout.horizontal = true;
            overlay.rpmLayout.hideMarks = true;
            overlay.speedLayout.flipped = true;
            overlay.rpmLayout.set(420, 200, 75);
            overlay.speedLayout.set(740, 266, 150);
            SceneConfig saved = SceneConfig.fromJson(new SceneConfig(overlay).toJson());
            check(saved.rpmLayout.same(overlay.rpmLayout) && saved.speedLayout.same(overlay.speedLayout),
                    "independent placements survive restart");
            GaugeLayout moved = overlay.rpmLayout;
            moved.set(-500, 999, 200);
            check(moved.percent == 150 && moved.x == moved.halfWidth() && moved.y == moved.maxY()
                    && saved.rpmLayout.x == 420, "placement clamped without altering copy");
            moved.set(SceneConfig.WIDTH + 1, -500, 10);
            check(moved.percent == 50 && moved.x == moved.maxX() && moved.y == moved.halfHeight(),
                    "minimum size within screen");
            overlay.rpmLayout.set(1500, 200, 100);
            overlay.speedLayout.set(1500, 266, 100);
            SceneConfig swapped = SceneConfig.fromJson(overlay.toJson());
            check(swapped.rpmLayout.center(false) == 1500 && swapped.speedLayout.center(true) == 420,
                    "gauges swap sides across restart");
            saved.validate();
            int mask = SceneConfig.LOCAL_GAUGES + ClusterGauge.MATRIX;
            check(saved.rpmGauge && saved.effectsOnly && saved.androidMask == mask && !saved.grid
                    && saved.nativeBackground() && saved.anyEnabled() && saved.background.display == 2
                    && saved.background.z == (Vehicle.cityray(vehicle) ? 4 : 0)
                    && saved.gaugeStyle == ClusterGauge.MATRIX && saved.gaugeTheme == ClusterGauge.THEME_COBALT,
                    "gauges without wallpaper " + vehicle);
        }

        String base = "3 4 - - 136";
        check(QnxTelemetry.Sample.parse(base, 0).rpm(0) < 0, "legacy telemetry");
        for (String raw : new String[] {"-", "-2", "65535"}) {
            check(QnxTelemetry.Sample.parse(base + " " + raw, 0).rpm(0) < 0, "invalid RPM " + raw);
        }
        check(QnxTelemetry.Sample.parse(base + " 0", 0).rpm(0) == 0, "engine stopped");
        QnxTelemetry.Sample idle = QnxTelemetry.Sample.parse(base + " 1813", 100);
        check(idle.rpm(100) == 906.5f && idle.rpm(451) < 0, "RPM scale and timeout");

        ClusterGauge gauge = new ClusterGauge(false);
        check(gauge.advance(800, 0) == 0 && gauge.animating(), "RPM starts at bottom");
        check(gauge.advance(800, 175) == 400 && gauge.advance(800, 350) == 800
                && !gauge.animating(), "RPM rolls up to first reading");
        float rising = gauge.advance(3000, 366);
        check(rising > 800 && rising < 3000 && gauge.advance(3000, 383) > rising, "interpolation");
        check(gauge.advance(-1, 400) < 0 && gauge.advance(1200, 900) == 0, "RPM recovery");
        check(gauge.advance(2000, 1075) > 600, "RPM tracks changes during rise");
        check(gauge.advance(-1, 1100) < 0 && !gauge.animating()
                && gauge.advance(0, 1116) == 0, "RPM lost during rise and recovered at zero");
        Bitmap image = Bitmap.createBitmap(1920, 532, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        gauge.draw(canvas, -1, ClusterGauge.ARC);
        int missing = image.getPixel(600, 400);
        gauge.draw(canvas, 0, ClusterGauge.ARC);
        check(image.getPixel(600, 400) != missing, "zero marker distinct from missing data");
        CarSensors.put(CarSensors.SPEED_IPK, 25);
        long now = android.os.SystemClock.elapsedRealtime();
        check(CarSensors.speedKmh(now) == 90 && CarSensors.speedKmh(now + 2001) < 0, "speed and timeout");
        CarSensors.put(CarSensors.SPEED_IPK, -1);
        check(CarSensors.speedKmh(now) < 0, "invalid speed");
        CarSensors.put(CarSensors.SPEED_IPK, 0);
        check(CarSensors.speedKmh(now) == 0, "stationary");
        ClusterGauge speed = new ClusterGauge(true);
        check(gauge.position(3500, false) == .5f && speed.position(120, false) == .5f, "linear scale");
        check(Math.abs(gauge.position(2000, true) - .45f) < .0001f
                && Math.abs(speed.position(80, true) - .52f) < .0001f
                && Math.abs(speed.position(100, true) - .58f) < .0001f
                && Math.abs(gauge.position(6000, true) - .89f) < .0001f, "urban graduations");
        for (ClusterGauge scale : new ClusterGauge[] {gauge, speed}) {
            int max = scale == gauge ? 7000 : 240;
            check(scale.position(-1, true) < 0 && scale.position(0, true) == 0
                    && scale.position(max, true) == 1 && scale.position(max + 1, true) == 1, "scale bounds");
            for (int i = 1; i <= max; i++) {
                check(scale.position(i, true) > scale.position(i - 1, true), "increasing scale");
            }
        }
        SceneConfig turned = new SceneConfig(copy);
        turned.urbanScale = false;
        turned.gaugeTheme = ClusterGauge.THEME_BLUE;
        turned.rpmLayout.horizontal = turned.speedLayout.horizontal = true;
        turned.speedLayout.flipped = true;
        turned.rpmLayout.reset(false);
        turned.speedLayout.reset(true);
        turned.effectsOnly = true;
        turned.androidMask = SceneConfig.LOCAL_GAUGES;
        byte[] bounds = Gcp.backgroundBounds(turned);
        check(bounds.length == 56 + 1920 * 532 / 8 && intAt(bounds, 52) == 36 && intAt(bounds, 32) == 1 && intAt(bounds, 48) == 3, "mask orientations");
        for (int style = ClusterGauge.ARC; style <= ClusterGauge.MATRIX; style++) {
            turned.gaugeStyle = style;
            image.eraseColor(0);
            gauge.draw(canvas, 3500, turned);
            speed.draw(canvas, 120, turned);
            int offset = switch (style) {
                case ClusterGauge.CHRONO -> 31;
                case ClusterGauge.CHEVRON -> 13;
                case ClusterGauge.MATRIX -> 20;
                case ClusterGauge.VERTICAL -> 23;
                default -> 17;
            };
            check((image.getPixel(696, 382 - offset) & 255) > 160
                    && (image.getPixel(1395, 45 + offset) & 255) > 160
                    && canvas.getSaveCount() == 1, "horizontal midpoint and reverse bend " + style);
        }
        turned.gaugeStyle = ClusterGauge.CHEVRON;
        turned.speedLayout.set(525, 240, 100);
        for (boolean flipped : new boolean[] {false, true}) {
            turned.speedLayout.flipped = flipped;
            image.eraseColor(0);
            speed.draw(canvas, 120, turned);
            int ink = 0;
            for (int x = 1520; x < 1558; x++) {
                for (int dy = 28; dy < 60; dy++) {
                    int alpha = image.getPixel(x, 240 + (flipped ? -dy : dy)) >>> 24;
                    if (alpha < 90) continue;
                    check(dy < turned.speedLayout.halfHeight(), "240 outside chevron frame");
                    ink++;
                }
            }
            check(ink > 20, "240 visible on horizontal chevrons");
        }
        turned.rpmLayout.horizontal = false;
        turned.rpmLayout.flipped = true;
        turned.rpmLayout.reset(false);
        turned.gaugeStyle = ClusterGauge.VERTICAL;
        image.eraseColor(0);
        gauge.draw(canvas, 3500, turned);
        check((image.getPixel(741, 240) & 255) > 180 && image.getPixel(610, 240) == 0,
                "reflected vertical marker");
        for (int style = ClusterGauge.ARC; style <= ClusterGauge.MATRIX; style++) {
            copy.gaugeStyle = style;
            image.eraseColor(0);
            gauge.draw(canvas, 2000, copy);
            speed.draw(canvas, 90, copy);
            // Центры белых маркеров и точек стрелки при 45% и 55% заполнения.
            int[] xy = switch (style) {
                case ClusterGauge.CHRONO -> new int[] {607, 247, 1299, 214};
                case ClusterGauge.CHEVRON -> new int[] {628, 256, 1292, 224};
                case ClusterGauge.MATRIX, ClusterGauge.VERTICAL -> new int[] {607, 256, 1312, 224};
                default -> new int[] {627, 254, 1279, 224};
            };
            check((image.getPixel(xy[0], xy[1]) & 255) > 180
                    && (image.getPixel(xy[2], xy[3]) & 255) > 180, "urban markers " + style);
        }
        for (int style = ClusterGauge.ARC; style <= ClusterGauge.VERTICAL; style++) {
            image.eraseColor(0);
            gauge.draw(canvas, 3500, style);
            speed.draw(canvas, 120, style);
            // Маркеры на половине шкалы зеркальны. Градиенты и частота рисок различаются.
            int left = image.getPixel(550, 223);
            int right = image.getPixel(1369, 223);
            check(left == 0 && right == 0, "clear outside gauges");
            int marker = style == ClusterGauge.VERTICAL ? 610 : 634;
            int markerY = style == ClusterGauge.VERTICAL ? 240 : 239;
            check((image.getPixel(marker, markerY) & 255) > 200
                    && (image.getPixel(1919 - marker, markerY) & 255) > 200, "mirrored markers");
            if (style == ClusterGauge.VERTICAL) {
                // Внешний край строго вертикален, расширение идёт к центру (8…60 px), подложки нет.
                check(image.getPixel(578, 100) == 0 && image.getPixel(1919 - 578, 100) == 0, "no backing");
                check(image.getPixel(586, 395) != 0 && image.getPixel(586, 87) != 0
                        && image.getPixel(618, 386) == 0 && image.getPixel(640, 87) != 0,
                        "vertical outer edge widening inward");
            }
            check(image.getPixel(960, 90) == 0 && image.getPixel(1168, 96) == 0, "stock speed clear");
            check(canvas.getSaveCount() == 1, "gauge transforms restored");
        }
        for (int style = ClusterGauge.CHRONO; style <= ClusterGauge.MATRIX; style++) {
            for (int theme = 0; theme < ClusterGauge.THEME_COUNT; theme++) {
                image.eraseColor(0);
                gauge.draw(canvas, 3500, style, theme);
                speed.draw(canvas, 120, style, theme);
                int x = style == ClusterGauge.CHRONO ? 620 : style == ClusterGauge.MATRIX ? 608 : 635;
                int y = style == ClusterGauge.CHRONO ? 233 : 240;
                int before = image.getPixel(x, y);
                check(before != 0 && image.getPixel(1919 - x, y) != 0 && image.getPixel(960, 90) == 0
                        && image.getPixel(1168, 90) == 0 && canvas.getSaveCount() == 1, "gauge bounds " + style);
                image.eraseColor(0);
                gauge.draw(canvas, -1, style, theme);
                check(before != image.getPixel(x, y), "marker disappears " + style + "/" + theme);
            }
        }
        // Peak-hold держит пик оборотов и плавно гаснет после паузы.
        GaugeSweep welcome = new GaugeSweep();
        check(welcome.frame(-1, 0, 0) < 0 && welcome.frame(0, 200, -1) < 0, "wait for speed");
        check(welcome.frame(0, 500, 0) == 0 && welcome.frame(0, 1250, 0) == 1
                && welcome.frame(0, 2000, 0) < 0 && welcome.frame(0, 2100, 0) < 0, "single sweep");
        for (float value : new float[] {1, -1}) {
            welcome = new GaugeSweep();
            check(welcome.frame(0, 0, 0) == 0 && welcome.frame(0, 200, value) < 0
                    && welcome.frame(0, 300, 0) < 0, "cancel on movement or signal loss");
        }
        welcome = new GaugeSweep();
        check(welcome.frame(0, 0, 10) < 0 && welcome.frame(0, 100, 0) < 0, "moving at launch");
        check(new GaugeSweep().frame(0, 3000, 0) < 0, "no delayed welcome");

        SceneConfig backed = new SceneConfig(copy);
        int[] pixels = new int[1920 * 532];
        for (int style = ClusterGauge.ARC; style <= ClusterGauge.MATRIX; style++) {
            backed.gaugeStyle = style;
            int lastArea = 0;
            for (int shape = SceneConfig.MASK_EXACT; shape >= SceneConfig.MASK_WIDE; shape--) {
                backed.maskShape = shape;
                image.eraseColor(0);
                gauge.draw(canvas, -1, backed);
                speed.draw(canvas, -1, backed);
                image.getPixels(pixels, 0, 1920, 0, 0, 1920, 532);
                int area = 0;
                for (int pixel : pixels) if ((pixel >>> 24) > 24) area++;
                check(area > lastArea && image.getPixel(960, 266) == 0,
                        "increasing backing area " + style + "/" + shape + ": " + area + " vs " + lastArea);
                lastArea = area;
            }
        }
        pass("Atlas wallpaper backing for all six styles and Cityray defaults");

        ClusterGauge falling = new ClusterGauge(true);
        falling.advance(160, 0);
        float reading = falling.advance(30, 75);
        check(falling.trailing(), "falling speed leaves trail");
        Bitmap plain = Bitmap.createBitmap(1920, 532, Bitmap.Config.ARGB_8888);
        Canvas reference = new Canvas(plain);
        for (int style = ClusterGauge.ARC; style <= ClusterGauge.MATRIX; style++) {
            copy.gaugeStyle = style;
            plain.eraseColor(0);
            image.eraseColor(0);
            speed.draw(reference, reading, copy);
            falling.draw(canvas, reading, copy);
            check(!image.sameAs(plain), "trail " + style);
            image.eraseColor(0);
            speed.draw(canvas, reading, copy, .75f);
            check(!image.sameAs(plain) && canvas.getSaveCount() == 1, "welcome " + style);
        }
        for (long t = 100; t <= 2000; t += 50) falling.advance(30, t);
        check(!falling.trailing(), "trail settles");
        falling.advance(110, 2050);
        check(!falling.trailing(), "rising speed has no trail");
        falling.advance(10, 2100);
        falling.advance(-1, 2150);
        check(!falling.trailing(), "missing sample clears trail");
        ClusterGauge peakTest = new ClusterGauge(false);
        peakTest.advance(6000, 0);
        peakTest.advance(6000, 350);
        peakTest.advance(3000, 450);
        check(peakTest.animating(), "peak hold active after RPM drop");
        for (long t = 550; t <= 2500; t += 100) peakTest.advance(3000, t);
        check(!peakTest.animating(), "peak hold settles");
        // Все цветовые темы дают разные цвета активной заливки и не затрагивают центр.
        String[] themes = getTargetContext().getResources().getStringArray(R.array.gauge_themes);
        check(themes.length == ClusterGauge.THEME_COUNT && themes.length == 2 * ClusterGauge.THEME_COBALT,
                "equal day and night theme groups");
        SceneConfig palette = new SceneConfig(Vehicle.G636);
        int[] samples = new int[ClusterGauge.THEME_COUNT];
        for (int theme = 0; theme < ClusterGauge.THEME_COUNT; theme++) {
            palette.gaugeTheme = theme;
            check(SceneConfig.fromJson(palette.toJson()).gaugeTheme == theme, "saved palette " + theme);
            image.eraseColor(0);
            gauge.draw(canvas, 3500, ClusterGauge.VERTICAL, theme);
            speed.draw(canvas, 120, ClusterGauge.VERTICAL, theme);
            samples[theme] = image.getPixel(604, 300);
            check(samples[theme] != 0 && image.getPixel(960, 90) == 0 && canvas.getSaveCount() == 1,
                    "theme " + theme);
            for (int prev = 0; prev < theme; prev++) {
                check(samples[theme] != samples[prev], "distinct theme " + theme + " vs " + prev);
            }
        }
        pass("RPM and speed configuration, samples, timeout, smoothing and mirrored gauges");
    }

    void transparentGauges() throws Exception {
        SceneConfig c = new SceneConfig(Vehicle.CITYRAY);
        c.host = "127.0.0.1";
        c.password = "";
        c.rpmGauge = true;
        c.prepareBackground();
        c.validate();
        check(c.effectsOnly && c.androidMask == SceneConfig.LOCAL_GAUGES, "Cityray direct without wallpaper");
        check(c.window(SceneConfig.Kind.INFORMATION).z == 41 && c.information.z == 5,
                "reserve masks without changing saved z");
        c.androidMask = 0;
        c = SceneConfig.fromJson(c.toJson());
        c.validate();
        check(c.androidMask == SceneConfig.LOCAL_GAUGES && c.window(SceneConfig.Kind.INFORMATION).z == 41,
                "upgrade Cityray saved scene once");
        SceneConfig atlas = new SceneConfig(Vehicle.G636);
        atlas.maskShape = SceneConfig.MASK_SLIM;
        String slim = atlas.toJson();
        check(SceneConfig.fromJson(slim.replace("maskStyle", "maskShape")).maskShape == SceneConfig.MASK_EXACT,
                "legacy Atlas contour");
        atlas.rpmGauge = true;
        atlas.background.enabled = false;
        atlas.prepareBackground();
        for (int shape = SceneConfig.MASK_WIDE; shape <= SceneConfig.MASK_EXACT; shape++) {
            atlas.maskShape = shape;
            SceneConfig restored = SceneConfig.fromJson(atlas.toJson());
            restored.validate();
            check(restored.maskShape == shape, "Atlas mask shape restored");
            check((Gcp.backgroundBounds(restored).length > 56) == (shape != SceneConfig.MASK_WIDE),
                    "Atlas mask packet");
        }
        for (SceneConfig scene : new SceneConfig[] {atlas, c}) {
            for (int legacy : new int[] {0, 4, 16}) {
                String saved = new org.json.JSONObject(scene.toJson()).put("maskCount", legacy).toString();
                SceneConfig restored = SceneConfig.fromJson(saved);
                restored.validate();
                check(intAt(Gcp.backgroundBounds(restored), 52) == 36
                        && !restored.toJson().contains("maskCount"), "ignore legacy mask count");
            }
        }
        c.maskShape = SceneConfig.MASK_SLIM;
        c.speedLayout.horizontal = true;
        c.speedLayout.set(153, 485, 100);
        c = SceneConfig.fromJson(c.toJson());
        check(c.maskShape == SceneConfig.MASK_SLIM, "mask controls restored");
        for (int style = ClusterGauge.ARC; style <= ClusterGauge.MATRIX; style++) {
            c.gaugeStyle = style;
            c.prepareBackground();
            byte[] bits = Gcp.backgroundBounds(c);
            check(bits.length == 56 + 1920 * 532 / 8 && intAt(bits, 52) == 36, "contour packet");
            int ink = 0;
            for (int i = 56; i < bits.length; i++) ink += Integer.bitCount(bits[i] & 255);
            check(ink > 500 && ink < 60000, "sparse contour " + style);
            SceneConfig compact = new SceneConfig(c);
            compact.maskShape = SceneConfig.MASK_COMPACT;
            compact = SceneConfig.fromJson(compact.toJson());
            check(compact.maskShape == SceneConfig.MASK_COMPACT, "compact mask restored");
            byte[] band = Gcp.backgroundBounds(compact);
            int area = 0;
            for (int i = 56; i < band.length; i++) {
                check((band[i] & bits[i]) == bits[i], "compact covers slim contour");
                area += Integer.bitCount(band[i] & 255);
            }
            check(area > ink && area < 70000, "compact area " + style + ": " + area);
            for (int y = 440; y < 532; y++) for (int x = 1815; x < 1890; x++) {
                check((band[56 + 240 * y + x / 8] & (1 << (x % 8))) == 0, "contour PRND");
            }
        }
        c.gaugeStyle = ClusterGauge.ARC;
        c.prepareBackground();
        c.clock.enabled = false;
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false)) {
            SceneSession session = new SceneSession(getTargetContext(), c, s -> { });
            session.start();
            try {
                await(() -> bg.pings >= 1, 3000, "Cityray direct heartbeat");
                check(bg.mask == SceneConfig.LOCAL_GAUGES && bg.frame.length == 0 && bg.effects == 1
                        && intAt(bg.params, 132) == 32, "Cityray transparent overlay with PRND protection");
                SceneConfig changed = new SceneConfig(c);
                changed.maskShape = SceneConfig.MASK_COMPACT;
                check(!session.update(changed), "reopen masks on contour change");
                c.snow = 25;
                check(session.update(c), "update Cityray snow");
                await(() -> bg.effects == 2, 3000, "Cityray effects update");
                c.rpmGauge = false;
                c.prepareBackground();
                c.validate();
                check(c.androidMask == 0 && !session.update(c), "remove masks before standalone effects");
            } finally {
                session.stop();
            }
            check(bg.closed.await(2, TimeUnit.SECONDS) && bg.frames == 1 && bg.bye && bg.failure == null,
                    "Cityray gauges send no pixels");
        }
        pass("Cityray direct gauges, scene migration, information layer and independent effects");
    }

    void directBackground() throws Exception {
        SceneConfig c = new SceneConfig(Vehicle.G636);
        c.host = "127.0.0.1";
        c.password = "";
        c.clock.enabled = false;
        c.background.enabled = true;
        check(!c.nativeBackground(), "regular output by default");
        for (int mode = 1; mode <= SceneConfig.ANDROID_BACKGROUND; ++mode) {
            c.androidMask = mode;
            SceneConfig copy = SceneConfig.fromJson(new SceneConfig(c).toJson());
            copy.validate();
            check(copy.androidMask == SceneConfig.ANDROID_BACKGROUND && copy.nativeBackground(), "direct mode saved");
            if (mode != SceneConfig.ANDROID_BACKGROUND) continue;
            try (FakeDaemon bg = new FakeDaemon(50211, 0, false)) {
                SceneSession session = new SceneSession(getTargetContext(), copy, s -> { });
                session.start();
                try {
                    await(() -> bg.pings >= 1, 3000, "direct heartbeat");
                    check(bg.mask == mode, "direct mode on wire");
                    copy.snow = 50;
                    copy.color = 0xff123456;
                    check(session.update(copy), "direct animation stays on Android");
                    await(() -> bg.pings >= 2, 2000, "direct update");
                    copy.androidMask = 0;
                    check(!session.update(copy), "switching back requires new OPEN");
                } finally {
                    session.stop();
                }
                check(bg.closed.await(2, TimeUnit.SECONDS) && bg.frames == 0 && bg.effects == 0
                        && bg.bye, "direct link must never send pixels or effects, even on stop");
            }
        }
        SceneConfig gauges = new SceneConfig(Vehicle.G636);
        gauges.host = "127.0.0.1";
        gauges.password = "";
        gauges.clock.enabled = false;
        gauges.rpmGauge = true;
        gauges.prepareBackground();
        gauges.validate();
        check(gauges.androidMask == SceneConfig.LOCAL_GAUGES && gauges.effectsOnly, "direct without wallpaper");
        SceneConfig legacy = new SceneConfig(gauges);
        legacy.androidMask = 0;
        check(SceneConfig.fromJson(legacy.toJson()).androidMask == SceneConfig.LOCAL_GAUGES, "upgrade old gauge scene");
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false)) {
            SceneSession session = new SceneSession(getTargetContext(), gauges, s -> { });
            session.start();
            try {
                await(() -> bg.pings >= 1, 3000, "direct gauges heartbeat");
                check(bg.mask == SceneConfig.LOCAL_GAUGES, "gauges on Android display 4");
                gauges.snow = 25;
                check(session.update(gauges), "update effects without reconnect");
                await(() -> bg.effects == 2, 2000, "direct gauges update");
                gauges.speedLayout.set(700, 290, 90);
                check(!session.update(gauges), "moving speedometer needs new local masks");
                byte[] request = Gcp.backgroundBounds(gauges);
                check(intAt(request, 36) == 700 && intAt(request, 40) == 290 && intAt(request, 44) == 90,
                        "Atlas mask placement");
                gauges.effectsOnly = false;
                gauges.androidMask = SceneConfig.ANDROID_BACKGROUND;
                check(!session.update(gauges), "wallpaper needs full masks");
            } finally {
                session.stop();
            }
            check(bg.closed.await(2, TimeUnit.SECONDS) && bg.frames == 1 && bg.frame.length == 0 && bg.effects == 2
                    && bg.failure == null && bg.bye, "Atlas gauges send no pixels");
        }
        c.androidMask = SceneConfig.ANDROID_BACKGROUND;
        c.background.z = 65;
        invalid(c, "36 mask stack overflow");
        c.background.z = 64;
        c.validate();
        c.androidMask = 3;
        invalid(c, "retired mode");
        c.androidMask = SceneConfig.ANDROID_BACKGROUND;
        c.background.z = 0;
        c.clock.enabled = true;
        c.information.display = 2;
        c.information.z = 4;
        invalid(c, "mask stack overlaps information");
        c.clock.enabled = false;
        c.unrestricted = true;
        c.background.display = 1;
        invalid(c, "direct on upper display");
        SceneConfig city = new SceneConfig(Vehicle.CITYRAY);
        city.snow = 10;
        city.prepareBackground();
        city.androidMask = SceneConfig.ANDROID_BACKGROUND;
        invalid(city, "direct on Cityray");
        pass("direct mode migration, no image transmission, placement limits");
    }

    private void backgroundOnly() throws Exception {
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false)) {
            SceneConfig config = local();
            config.clock.enabled = false;
            SceneSession session = new SceneSession(getTargetContext(), config, s -> { });
            session.start();
            try {
                await(() -> bg.frames == 1 && bg.pings >= 2, 4000, "background without clock daemon");
            } finally {
                session.stop();
            }
            check(bg.closed.await(2, TimeUnit.SECONDS), "explicit stop closes background");
            byte[] last = decodeFrame(bg.frame);
            check(bg.frames == 2 && last.length == 1920 * 532 * 4
                    && Arrays.equals(last, new byte[last.length]), "transparent frame before close");
        }
        pass("background-only mode and explicit stop with a transparent frame");
    }

    private void liveUpdate() throws Exception {
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false)) {
            SceneConfig config = local();
            config.clock.enabled = false;
            String daemons = DimDaemon.signature(config);
            SceneSession session = new SceneSession(getTargetContext(), config, s -> { });
            session.start();
            try {
                await(() -> bg.frames == 1, 4000, "first background frame");
                config.grid = !config.grid;
                config.alpha = 128;
                check(session.update(config), "picture change applied live");
                await(() -> bg.frames == 2, 2000, "new frame in the same connection");
                config.background.x = 10;
                config.background.w = 1900;
                check(!session.update(config), "geometry change needs a new HELLO");
                config = local();
                config.clock.enabled = false;
                config.background.z = 1;
                check(!session.update(config) && !DimDaemon.signature(config).equals(daemons),
                        "z change needs a daemon restart");
            } finally {
                session.stop();
            }
            check(bg.closed.await(2, TimeUnit.SECONDS), "live update keeps one connection");
        }
        pass("picture-only change goes into the open window without restart");
    }

    private void repeatSessions() throws Exception {
        for (int i = 0; i < 3; i++) {
            try (FakeDaemon clock = new FakeDaemon(50210, 0, false)) {
                SceneConfig config = local();
                config.background.enabled = false;
                SceneSession session = new SceneSession(getTargetContext(), config, s -> { });
                session.start();
                try {
                    await(() -> clock.frames > 0, 4000, "clock restart " + i);
                } finally {
                    session.stop();
                }
                check(clock.closed.await(2, TimeUnit.SECONDS), "clock closes before restart");
            }
        }
        pass("three repeated clock-only sessions");
    }

    private void launchedDaemons() throws Exception {
        android.content.SharedPreferences prefs = prefs();
        java.util.Map<String, ?> saved = prefs.getAll();
        SceneConfig config = local();
        config.background.enabled = false;
        // С паролем: telnet на 127.0.0.1:23 отказывает, окна возможны только без него.
        config.password = "test";
        List<String> states = new java.util.concurrent.CopyOnWriteArrayList<>();
        try {
            DimDaemon.remember(getTargetContext(), config);
            try (FakeDaemon clock = new FakeDaemon(50210, 0, false)) {
                SceneSession session = new SceneSession(getTargetContext(), config, states::add);
                session.start();
                try {
                    await(() -> clock.frames > 0, 4000, "launched daemon reused");
                } finally {
                    session.stop();
                }
                check(clock.closed.await(3, TimeUnit.SECONDS), "window closed, daemon kept");
            }
            check(DimDaemon.launched(getTargetContext(), config), "daemons stay remembered");
            check(states.stream().noneMatch(s -> s.contains("telnet") || s.contains("останавливаю")),
                    "no telnet when reusing and stopping");
            states.clear();
            long started = android.os.SystemClock.elapsedRealtime();
            SceneSession session = new SceneSession(getTargetContext(), config, states::add);
            session.start();
            await(() -> states.stream().anyMatch(s -> s.startsWith("Ошибка")), 6000,
                    "missing daemon falls back to telnet");
            session.stop();
            check(android.os.SystemClock.elapsedRealtime() - started < 4000
                    && states.stream().anyMatch(s -> s.contains("telnet")),
                    "no 10 s wait for a missing daemon");
            check(!DimDaemon.launched(getTargetContext(), config), "telnet attempt forgets daemons");
        } finally {
            restore(saved);
        }
        pass("remembered daemons take windows without telnet; missing ones fall back quickly");
    }

    private void fuelWindow() throws Exception {
        try (FakeDaemon fuel = new FakeDaemon(50212, 0, false)) {
            SceneConfig config = local();
            config.background.enabled = false;
            config.clock.enabled = false;
            config.fuel.enabled = true;
            CarSensors.accept(new android.content.Intent(CarSensors.SENSOR_FLOAT_CHANGED)
                    .putExtra("id", String.valueOf(CarSensors.SENSOR_FUEL_PERCENTAGE))
                    .putExtra("value", "50"));
            SceneSession session = new SceneSession(getTargetContext(), config, s -> { });
            session.start();
            try {
                await(() -> fuel.frames >= 1, 4000, "fuel frame");
                check(intAt(fuel.hello, 4) == config.fuel.x && intAt(fuel.hello, 12) == 300,
                        "fuel window geometry");
                int frames = fuel.frames;
                CarSensors.accept(new android.content.Intent(CarSensors.SENSOR_FLOAT_CHANGED)
                        .putExtra("id", String.valueOf(CarSensors.SENSOR_FUEL_PERCENTAGE))
                        .putExtra("value", "60"));
                await(() -> fuel.frames > frames, 2000, "new fuel level redraws");
                int pings = fuel.pings;
                await(() -> fuel.pings > pings + 1, 2000, "unchanged level sends heartbeat only");
                check(fuel.frames == frames + 1, "no redraw without change");
            } finally {
                session.stop();
            }
            check(fuel.closed.await(2, TimeUnit.SECONDS), "fuel window closes");
        }
        pass("fuel window on TCP 50212 redraws only on a new level");
    }

    private void binaryTab() throws Exception {
        String path = CustomBinary.path(1);
        check("42".equals(CustomBinary.pid("  11 " + path + "0\n  42 " + path + "\r\n", path)),
                "match only the selected QNX slot");
        check(CustomBinary.pid("  98 /tmp/atlasdim-telemetry\n", path) == null, "ignore telemetry");
        check(CustomBinary.wrapper(CustomBinary.DEFAULT_SCRIPT, path).endsWith("\nexec " + path + "\n"),
                "run slot in its own environment");
        android.content.SharedPreferences prefs = prefs();
        java.util.Map<String, ?> saved = prefs.getAll();
        prefs.edit().putString("host", "127.0.0.1").putInt("mainTab", 4).commit();
        MainActivity activity = (MainActivity) startActivitySync(new android.content.Intent(getTargetContext(),
                MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            runOnMainSync(() -> {
                android.view.View root = activity.getWindow().getDecorView();
                check(find(root, "Шкалы", false).isSelected(), "existing gauges tab retained");
                find(root, "QNX", false).performClick();
                check(!find(root, "Показать / применить", false).isShown(), "hide DIM actions on QNX");
                android.view.ViewGroup slots = (android.view.ViewGroup) find(root,
                        "Выбрать файл и скопировать в /shared", false).getParent();
                android.view.View fifth = find(slots, "5", false);
                fifth.performClick();
                find(root, "Пауза", false).performClick();
                check(find(root, "Лог 5 · пауза", false).isShown(), "pause selected slot");
                activity.profileChanged();
                check(find(root, "QNX", false).isSelected(), "QNX tab after profile change");
                find(root, "Шкалы", false).performClick();
                check(find(root, "Показать / применить", false).isShown(), "restore DIM actions");
            });
        } finally {
            runOnMainSync(activity::finish);
            waitForIdleSync();
            restore(saved);
        }
        pass("QNX slots, log pause, profile rebuild and gauges tab");
    }

    private void activityLifecycle() throws Exception {
        android.content.SharedPreferences prefs = prefs();
        java.util.Map<String, ?> saved = prefs.getAll();
        prefs.edit().clear().putString("information.display", "1").putString("information.z", "9").commit();
        // Имитаторы gcp/1 уже слушают порты: демоны «запущены» с теми же display/z, telnet не нужен.
        SceneConfig launched = new SceneConfig();
        launched.host = "127.0.0.1";
        launched.information.z = 9;
        launched.background.enabled = true;
        launched.background.display = 1;
        launched.background.z = 2;
        DimDaemon.remember(getTargetContext(), launched);
        Activity activity = startActivitySync(new android.content.Intent(getTargetContext(),
                MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        try (FakeDaemon bg = new FakeDaemon(50211, 0, false);
                FakeDaemon info = new FakeDaemon(50218, 0, false)) {
            runOnMainSync(() -> {
                android.view.View root = activity.getWindow().getDecorView();
                ((android.widget.EditText) find(root, "Хост QNX", true)).setText("127.0.0.1");
                ((android.widget.Switch) find(root, "Фон: включить", true)).setChecked(true);
                find(root, "Фон: дисплей 1", true).performClick();
                // Фон на dpy-1 z=3 закрыл бы приборы — не применяется.
                for (int i = 0; i < 3; i++) {
                    find(root, "Фон: z +", true).performClick();
                }
                find(root, "Показать / применить", false).performClick();
                check(!SceneService.isActive(activity), "background z=3 on dpy-1 refused");
                find(root, "Фон: z −", true).performClick();
                find(root, "Показать / применить", false).performClick();
            });
            await(() -> bg.frames > 0 && info.frames > 0, 5000, "UI shows both layers");
            check(prefs.getString("information.z", "").equals("9")
                    && prefs.getString("background.z", "").equals("2")
                    && prefs.getString("background.display", "").equals("1")
                    && SceneService.isActive(activity), "UI applies and saves allowed layers");
            runOnMainSync(() -> {
                android.view.View root = activity.getWindow().getDecorView();
                find(root, "Информация: z +", true).performClick(); // z=10 — уровень ламп.
                find(root, "Показать / применить", false).performClick();
                find(root, "Информация: z −", true).performClick();
                ((android.widget.EditText) find(root, "Ширина", true)).setText("2147483647");
                find(root, "Показать / применить", false).performClick();
            });
            int pings = info.pings;
            await(() -> info.pings > pings, 2000, "invalid draft preserves running scene");
            check(SceneConfig.fromJson(prefs.getString(SceneService.KEY_SCENE, "")).information.z == 9,
                    "refused draft is not saved as the applied scene");
            runOnMainSync(activity::finish);
            int afterExit = info.pings;
            await(() -> info.pings > afterExit + 2 && bg.pings > 2, 3000,
                    "windows stay after Activity exit");
            check(bg.closed.getCount() == 1 && info.closed.getCount() == 1, "sockets kept open");
            runOnMainSync(() -> SceneService.stop(getTargetContext()));
            check(bg.closed.await(2, TimeUnit.SECONDS) && info.closed.await(2, TimeUnit.SECONDS),
                    "Убрать всё closes both sockets");
            await(() -> !SceneService.isRunning(), 3000, "service ends after stop");
        } finally {
            runOnMainSync(activity::finish);
            runOnMainSync(() -> SceneService.stop(getTargetContext()));
            restore(saved);
        }
        pass("UI apply within limits, refused drafts, background work after exit, stop");
    }

    private void bootAndRetry() throws Exception {
        android.content.SharedPreferences prefs = prefs();
        java.util.Map<String, ?> saved = prefs.getAll();
        SceneConfig config = local();
        config.background.enabled = false;
        android.content.Intent boot = new android.content.Intent(
                android.content.Intent.ACTION_BOOT_COMPLETED);
        try {
            prefs.edit().clear().putString(SceneService.KEY_SCENE, config.toJson())
                    .putBoolean(SceneService.KEY_ACTIVE, false).commit();
            new BootReceiver().onReceive(getTargetContext(), boot);
            prefs.edit().putBoolean(SceneService.KEY_ACTIVE, true)
                    .putBoolean(SceneService.KEY_BOOT, false).commit();
            new BootReceiver().onReceive(getTargetContext(), boot);
            Thread.sleep(1000);
            check(!SceneService.isRunning(), "no boot start when removed or switched off");
            prefs.edit().putBoolean(SceneService.KEY_BOOT, true).commit();
            FakeDaemon clock = new FakeDaemon(50210, 0, false);
            try {
                new BootReceiver().onReceive(getTargetContext(), boot);
                await(() -> clock.frames > 0, 5000, "boot restores the applied scene");
            } finally {
                clock.close(); // Потеря связи: демон пропал.
            }
            try (FakeDaemon again = new FakeDaemon(50210, 0, false)) {
                await(() -> again.frames > 0, 12000, "service reconnects after a lost link");
                runOnMainSync(() -> SceneService.stop(getTargetContext()));
                check(again.closed.await(2, TimeUnit.SECONDS), "stop after retry");
                await(() -> !SceneService.isRunning(), 3000, "service ends");
            }
        } finally {
            runOnMainSync(() -> SceneService.stop(getTargetContext()));
            restore(saved);
        }
        pass("boot start only when active, reconnect after a lost link");
    }

    private android.content.SharedPreferences prefs() {
        return getTargetContext().getSharedPreferences(SceneService.PREFS, 0);
    }

    private void restore(java.util.Map<String, ?> saved) {
        android.content.SharedPreferences.Editor editor = prefs().edit().clear();
        for (java.util.Map.Entry<String, ?> entry : saved.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String) {
                editor.putString(entry.getKey(), (String) value);
            } else if (value instanceof Boolean) {
                editor.putBoolean(entry.getKey(), (Boolean) value);
            } else if (value instanceof Integer) {
                editor.putInt(entry.getKey(), (Integer) value);
            } else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> names = new java.util.HashSet<>();
                for (Object name : set) names.add((String) name);
                editor.putStringSet(entry.getKey(), names);
            }
        }
        editor.commit();
    }

    private static android.view.View find(android.view.View view, String text, boolean description) {
        if (description ? text.contentEquals(view.getContentDescription() == null ? ""
                : view.getContentDescription()) : view instanceof android.widget.TextView
                && text.contentEquals(((android.widget.TextView) view).getText())) {
            return view;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                android.view.View match = find(group.getChildAt(i), text, description);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    private static SceneConfig local() {
        SceneConfig config = new SceneConfig(Vehicle.G636);
        config.separateInformation = true;
        config.host = "127.0.0.1";
        config.password = ""; // Без telnet: имитаторы gcp/1 уже слушают порты.
        config.background.enabled = true; // При установке фон выключен.
        return config;
    }

    private void pass(String name) {
        report.append("PASS ").append(name).append('\n');
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void invalid(SceneConfig config, String name) {
        try {
            config.validate();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("accepted invalid " + name);
    }

    private static void await(BooleanSupplier condition, long timeout, String message)
            throws InterruptedException {
        long end = android.os.SystemClock.elapsedRealtime() + timeout;
        while (!condition.getAsBoolean() && android.os.SystemClock.elapsedRealtime() < end) {
            Thread.sleep(50);
        }
        check(condition.getAsBoolean(), message);
    }

    private static int intAt(byte[] bytes, int offset) {
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(offset);
    }

    private static byte[] decodeFrame(byte[] frame) {
        check(frame != null && frame.length >= 24, "frame header");
        int length = intAt(frame, 20);
        byte[] out = new byte[length];
        if (frame[0] == Gcp.ENC_RAW) {
            check(frame.length == 24 + length, "raw length");
            System.arraycopy(frame, 24, out, 0, length);
            return out;
        }
        check(frame[0] == Gcp.ENC_RLE32, "encoding");
        int write = 0;
        for (int read = 24; read < frame.length;) {
            int control = frame[read++] & 255;
            int count = (control & 127) + 1;
            for (int i = 0; i < count; i++) {
                System.arraycopy(frame, read + ((control & 128) == 0 ? i * 4 : 0), out, write, 4);
                write += 4;
            }
            read += (control & 128) == 0 ? count * 4 : 4;
        }
        check(write == length, "decoded size");
        return out;
    }

    private static final class FakeDaemon implements AutoCloseable {
        final ServerSocket server;
        final CountDownLatch closed = new CountDownLatch(1);
        volatile Socket socket;
        volatile byte[] hello;
        volatile byte[] frame;
        volatile int frames;
        volatile byte[] params;
        volatile int effects;
        volatile int pings;
        volatile int mask;
        volatile boolean bye;
        volatile boolean watchdogExpired;
        volatile Throwable failure;
        volatile boolean closing;
        final Thread thread;

        FakeDaemon(int port, int delay, boolean refuse) throws IOException {
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new java.net.InetSocketAddress("127.0.0.1", port));
            thread = new Thread(() -> {
                try (Socket accepted = server.accept()) {
                    socket = accepted;
                    socket.setSoTimeout(2000);
                    DataInputStream in = new DataInputStream(socket.getInputStream());
                    int seq = 0;
                    while (true) {
                        byte[] head = new byte[24];
                        in.readFully(head);
                        Gcp.Header header = new Gcp.Header(head);
                        byte[] body = new byte[header.length];
                        in.readFully(body);
                        check(Gcp.crc(body, 0, body.length) == intAt(head, 16), "wire CRC");
                        int reply;
                        if (header.type == Gcp.T_DIRECT) {
                            int length = intAt(body, 16) >= SceneConfig.LOCAL_GAUGES ? 56 : 20;
                            if (length == 56 && body.length > length) length += 1920 * 532 / 8;
                            check(body.length == length && intAt(body, 0) == 0 && intAt(body, 4) == 0
                                    && intAt(body, 8) == 1920 && intAt(body, 12) == 532, "mask bounds");
                            mask = intAt(body, 16);
                            reply = Gcp.T_READY;
                        } else if (header.type == Gcp.T_OPEN) {
                            check(body.length == 16 && intAt(body, 8) == 1920 && intAt(body, 12) == 532,
                                    "native window bounds");
                            reply = Gcp.T_READY;
                        } else if (header.type == Gcp.T_BASE) {
                            frame = body;
                            frames++;
                            reply = 0x11;
                        } else if (header.type == Gcp.T_EFFECTS) {
                            params = body;
                            effects++;
                            reply = 0x11;
                        } else if (header.type == Gcp.T_BYE) {
                            bye = true;
                            break;
                        } else if (header.type == Gcp.T_HELLO) {
                            hello = body;
                            Thread.sleep(delay);
                            reply = refuse ? Gcp.T_ERROR : Gcp.T_HELLO_ACK;
                        } else if (header.type == Gcp.T_FRAME) {
                            decodeFrame(body);
                            frame = body;
                            frames++;
                            reply = 0x11;
                        } else {
                            check(header.type == Gcp.T_PING, "unexpected wire type");
                            pings++;
                            reply = 0x04;
                        }
                        socket.getOutputStream().write(Gcp.message(reply, 0, ++seq, new byte[0]));
                    }
                } catch (java.io.EOFException | java.net.SocketException expected) {
                } catch (java.net.SocketTimeoutException e) {
                    watchdogExpired = true;
                    failure = e;
                } catch (Throwable e) {
                    if (!closing) {
                        failure = e;
                    }
                } finally {
                    closed.countDown();
                }
            }, "fake-gcp-" + port);
            thread.start();
        }

        void disconnect() throws IOException {
            if (socket != null) {
                socket.close();
            }
        }

        void assertHealthy() {
            check(failure == null, "fake daemon failed: " + failure);
        }

        @Override
        public void close() throws Exception {
            closing = true;
            disconnect();
            server.close();
            thread.interrupt();
            thread.join(2000);
            assertHealthy();
        }
    }
}
