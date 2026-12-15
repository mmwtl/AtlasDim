package com.mmwtl.atlasdim;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Заливки фонового окна: встроенные пресеты, картинки из assets и картинки пользователя. */
final class Backgrounds {
    static final String GRADIENT = "night";
    static final String COLOR = "color";
    static final String FILE = "file:";
    static final String ASSET = "asset:";
    // Картинки 1920×532 из output/background-concepts-sides (узкие чёрные полосы по бокам), пережатые в WebP.
    // g01–g03 — geegeek-wallpaper-sources: обрезка по центру до 1920:532 и WebP q80.
    static final String[] PRESETS = {GRADIENT,
            ASSET + "v01-graphite-road.webp", ASSET + "v02-blue-grid.webp",
            ASSET + "v03-mountain-pass.webp", ASSET + "v04-light-tunnel.webp",
            ASSET + "v05-copper-dawn.webp", ASSET + "c01-night-highway.webp",
            ASSET + "c02-neon-horizon.webp", ASSET + "c03-warp.webp",
            ASSET + "c04-aurora.webp", ASSET + "c05-dusk-forest.webp",
            ASSET + "g01-night-road.webp", ASSET + "g02-mountains.webp",
            ASSET + "g03-space.webp",
            // AtlasLauncher: индивидуальное кадрирование, экспорт в 1920×532 (WebP q86).
            ASSET + "launcher-blue-trails.webp", ASSET + "launcher-orange-trails.webp",
            ASSET + "launcher-teal-glass.webp", ASSET + "launcher-graphite.webp",
            ASSET + "launcher-red-carbon.webp", ASSET + "launcher-dark-marble.webp",
            ASSET + "launcher-purple-sky.webp", ASSET + "launcher-mountain-road.webp",
            ASSET + "launcher-mountain-sunset.webp", ASSET + "launcher-night-city.webp",
            ASSET + "launcher-day-alpine-lake.webp", ASSET + "launcher-day-forest-lake.webp",
            ASSET + "launcher-day-mountain-road.webp", ASSET + "launcher-day-coast.webp",
            ASSET + "launcher-day-beach.webp", ASSET + "launcher-day-hills.webp",
            ASSET + "launcher-day-dunes.webp", ASSET + "launcher-day-lavender.webp",
            ASSET + "launcher-day-glass.webp",
            // Два варианта кадрирования горных дорог от @tsar1911 (PR #5).
            ASSET + "launcher-mountain-road-bend.webp", ASSET + "launcher-day-mountain-road-bend.webp"};
    static final String[] LABELS = {"Градиент",
            "Графит", "Сетка", "Перевал", "Тоннель", "Медь",
            "Трасса", "Неон", "Варп", "Сияние", "Лес",
            "Серпантин", "Горы", "Космос",
            "Синий поток", "Огни дороги", "Бирюза", "Грани", "Красный карбон",
            "Мрамор", "Звёздная ночь", "Сумерки", "Горный закат", "Ночной город",
            "Альпы", "Лесное озеро", "Долина", "Побережье", "Прибой",
            "Холмы", "Дюны", "Лаванда", "Стекло",
            "Ночной поворот", "Горная дорога"};
    private static AssetManager assets;
    private static String cachedPath;
    private static Bitmap cached;

    private Backgrounds() {
    }

    /** Без этого картинки из assets не рисуются (остаётся цвет). */
    static synchronized void init(Context context) {
        assets = context.getApplicationContext().getAssets();
    }

    static boolean isImage(String fill) {
        return fill != null && (fill.startsWith(FILE) || fill.startsWith(ASSET));
    }

    static String label(String fill) {
        int i = Arrays.asList(PRESETS).indexOf(fill);
        return i >= 0 ? LABELS[i] : fill.startsWith(FILE) ? "Картинка" : fill;
    }

    /** Рисует заливку w×h полностью непрозрачной; прозрачность слоя применяет вызывающий. */
    static void draw(Canvas canvas, String fill, int color, int w, int h) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (isImage(fill)) {
            Bitmap image = image(fill);
            if (image != null) {
                canvas.drawBitmap(image, cover(image.getWidth(), image.getHeight(), w, h),
                        new RectF(0, 0, w, h), paint);
                return;
            }
            fill = COLOR; // Файл удалён — остаётся цвет, а не пустое окно.
        }
        if (COLOR.equals(fill)) {
            // Совместимость с сохранёнными сценами с однотонной заливкой.
            canvas.drawColor(color | 0xff000000);
            return;
        }
        paint.setShader(new LinearGradient(0, 0, 0, h, 0xff0d2142, 0xff020610, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(new RadialGradient(w / 2f, h, Math.max(w, h) * 0.45f,
                0x553a7bd5, 0x003a7bd5, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
    }

    /** Часть картинки, заполняющая окно без искажения (center-crop). */
    static Rect cover(int iw, int ih, int w, int h) {
        if ((long) iw * h > (long) ih * w) {
            int cw = (int) ((long) ih * w / h);
            return new Rect((iw - cw) / 2, 0, (iw + cw) / 2, ih);
        }
        int ch = (int) ((long) iw * h / w);
        return new Rect(0, (ih - ch) / 2, iw, (ih + ch) / 2);
    }

    /** Одна закэшированная картинка (file:… или asset:…): ей пользуются и предпросмотр, и кадр для QNX. */
    static synchronized Bitmap image(String fill) {
        if (!fill.equals(cachedPath)) {
            // Картинки, положенные по adb, могут быть огромными — декодируем с уменьшением.
            cached = decode(fill, SceneConfig.WIDTH, SceneConfig.HEIGHT);
            cachedPath = fill;
        }
        return cached;
    }

    static Bitmap thumbnail(String fill, int maxWidth) {
        return decode(fill, maxWidth, 1);
    }

    private static Bitmap decode(String fill, int minW, int minH) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        decode(fill, options);
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            return null;
        }
        options.inSampleSize = sample(options.outWidth, options.outHeight, minW, minH);
        options.inJustDecodeBounds = false;
        // У v01–v05 и c01–c05 уже есть своя дорога или перспектива.
        boolean perspective = fill.startsWith(ASSET + "launcher-") || fill.startsWith(ASSET + "g0");
        options.inMutable = perspective;
        Bitmap bitmap = decode(fill, options);
        if (perspective && bitmap != null) {
            perspective(bitmap, fill);
        }
        return bitmap;
    }

    // Рисуем один раз при декодировании, до кэширования. Машину и разметку выводит сама приборка.
    private static void perspective(Bitmap bitmap, String fill) {
        int tint;
        switch (fill) {
            case ASSET + "launcher-red-carbon.webp":
                tint = 0xff5448;
                break;
            case ASSET + "launcher-orange-trails.webp":
            case ASSET + "launcher-mountain-sunset.webp":
            case ASSET + "launcher-mountain-road.webp":
            case ASSET + "launcher-mountain-road-bend.webp":
            case ASSET + "launcher-night-city.webp":
            case ASSET + "g01-night-road.webp":
                tint = 0xffa565;
                break;
            case ASSET + "launcher-purple-sky.webp":
            case ASSET + "launcher-day-lavender.webp":
            case ASSET + "g02-mountains.webp":
                tint = 0xd392ff;
                break;
            case ASSET + "launcher-teal-glass.webp":
            case ASSET + "launcher-day-beach.webp":
            case ASSET + "launcher-day-forest-lake.webp":
                tint = 0x61e5d8;
                break;
            default:
                tint = fill.startsWith(ASSET + "launcher-day-") ? 0xffdf9d : 0x4db6ff;
        }
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(bitmap.getWidth() / 1920f, bitmap.getHeight() / 532f);
        canvas.translate(960, 0);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        // На светлых обоях сохраняем контраст индикаторов по краям.
        if (fill.startsWith(ASSET + "launcher-day-")) {
            paint.setShader(new LinearGradient(-960, 0, 960, 0,
                    new int[] {0xcf030915, 0x00030915, 0x00030915, 0xcf030915},
                    new float[] {0, 0.26f, 0.74f, 1}, Shader.TileMode.CLAMP));
            canvas.drawPaint(paint);
        }
        // Мягкая тень за скоростью и у основания штатной полосы.
        canvas.save();
        canvas.scale(1, 0.45f);
        paint.setShader(new RadialGradient(0, 155, 290, 0x99030915, 0x00030915, Shader.TileMode.CLAMP));
        canvas.drawPaint(paint);
        paint.setShader(new RadialGradient(0, 1030, 760, 0xb0040913, 0x00040913, Shader.TileMode.CLAMP));
        canvas.drawPaint(paint);
        canvas.restore();

        // Края штатной полосы G636 сходятся в (960, 60). При y=500 блики на ±477 px (175% от 273 px).
        Path surface = new Path();
        surface.moveTo(0, 60);
        surface.lineTo(-525, 540);
        surface.lineTo(525, 540);
        surface.close();
        paint.setShader(new LinearGradient(0, 165, 0, 510,
                new int[] {0x001a2331, 0xac252938, 0xdf171c29, 0xe0080d19},
                new float[] {0, 0.24f, 0.65f, 1}, Shader.TileMode.CLAMP));
        paint.setMaskFilter(new BlurMaskFilter(28, BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(surface, paint);

        paint.setShader(new LinearGradient(0, 194, 0, 500,
                new int[] {tint, 0xff000000 | tint, tint}, null, Shader.TileMode.CLAMP));
        for (int side : new int[] {-1, 1}) {
            canvas.save();
            canvas.scale(side, 1);
            glow(canvas, paint, 82, 36, 73);
            glow(canvas, paint, 24, 15, 88);
            glow(canvas, paint, 5, 6, 105);
            canvas.restore();
        }
    }

    private static void glow(Canvas canvas, Paint paint, int width, int blur, int alpha) {
        Path beam = new Path();
        beam.moveTo(0, 60);
        beam.lineTo(477 - width, 500);
        beam.lineTo(477 + width, 500);
        beam.close();
        paint.setMaskFilter(new BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL));
        paint.setAlpha(alpha);
        canvas.drawPath(beam, paint);
    }

    private static Bitmap decode(String fill, BitmapFactory.Options options) {
        if (fill.startsWith(FILE)) {
            return BitmapFactory.decodeFile(fill.substring(FILE.length()), options);
        }
        if (!fill.startsWith(ASSET) || assets == null) {
            return null;
        }
        try (InputStream in = assets.open("backgrounds/" + fill.substring(ASSET.length()))) {
            return BitmapFactory.decodeStream(in, null, options);
        } catch (IOException e) {
            return null;
        }
    }

    static File dir(Context context) {
        File dir = new File(context.getFilesDir(), "backgrounds");
        dir.mkdirs();
        return dir;
    }

    /** Свои картинки: импортированные и положенные по adb в Android/data/…/files/backgrounds. */
    static List<File> userImages(Context context) {
        List<File> files = new ArrayList<>();
        for (File dir : new File[] {dir(context), context.getExternalFilesDir("backgrounds")}) {
            File[] list = dir == null ? null : dir.listFiles();
            if (list == null) {
                continue;
            }
            for (File file : list) {
                String name = file.getName().toLowerCase(java.util.Locale.US);
                if (file.isFile() && name.matches(".*\\.(jpe?g|png|webp)")) {
                    files.add(file);
                }
            }
        }
        files.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return files;
    }

    /**
     * Копирует картинку в приложение, уменьшив до размера, который ещё покрывает
     * окно 1920×532: сессии не нужны права на чужой Uri, а в памяти лежит ≤ ~8 МБ.
     */
    static File importImage(Context context, Uri uri) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            throw new IOException("не удалось прочитать картинку");
        }
        options.inSampleSize = sample(options.outWidth, options.outHeight,
                SceneConfig.WIDTH, SceneConfig.HEIGHT);
        options.inJustDecodeBounds = false;
        Bitmap bitmap;
        try (InputStream in = resolver.openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(in, null, options);
        }
        if (bitmap == null) {
            throw new IOException("не удалось декодировать картинку");
        }
        float scale = Math.max((float) SceneConfig.WIDTH / bitmap.getWidth(),
                (float) SceneConfig.HEIGHT / bitmap.getHeight());
        if (scale < 1) {
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
                    Math.round(bitmap.getWidth() * scale), Math.round(bitmap.getHeight() * scale), true);
            bitmap.recycle();
            bitmap = scaled;
        }
        boolean alpha = bitmap.hasAlpha();
        File file = new File(dir(context), "bg-" + System.currentTimeMillis() + (alpha ? ".png" : ".jpg"));
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(alpha ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 92, out);
        } finally {
            bitmap.recycle();
        }
        return file;
    }

    /** Наибольший inSampleSize, при котором картинка ещё не меньше minW×minH. */
    private static int sample(int w, int h, int minW, int minH) {
        int sample = 1;
        while (w / (sample * 2) >= minW && h / (sample * 2) >= minH) {
            sample *= 2;
        }
        return sample;
    }
}
