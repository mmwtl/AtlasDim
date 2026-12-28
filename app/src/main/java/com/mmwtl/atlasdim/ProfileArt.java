package com.mmwtl.atlasdim;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

/** Декор RemoteViews. Размеры в dp, надписи и области нажатия остаются нативными. */
final class ProfileArt {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final int accent;

    ProfileArt(int accent) {
        this.accent = accent;
    }

    private static Bitmap bitmap(int w, int h) {
        return Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ARGB_8888);
    }

    private Canvas canvas(Bitmap image) {
        Canvas c = new Canvas(image);
        c.scale(2, 2);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setShader(null);
        return c;
    }

    private void stroke(int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
    }

    Bitmap gauge(int text) {
        Bitmap image = bitmap(25, 25);
        Canvas c = canvas(image);
        stroke(text, 2);
        c.drawArc(2, 3, 23, 24, 150, 195, false, paint);
        stroke(accent, 2.5f);
        c.drawArc(2, 3, 23, 24, 5, 25, false, paint);
        c.drawLine(12.5f, 14, 17.5f, 9, paint);
        paint.setStyle(Paint.Style.FILL);
        c.drawCircle(12.5f, 14, 2.1f, paint);
        return image;
    }

    Bitmap automatic(boolean enabled, int raised, int text) {
        Bitmap image = bitmap(82, 30);
        Canvas c = canvas(image);
        paint.setColor(enabled ? accent : raised);
        c.drawRoundRect(0, 0, 82, 30, 15, 15, paint);
        stroke(text, 1.65f);
        for (int i = 0; i < 2; i++) {
            c.drawArc(13, 8.5f, 26, 21.5f, 203, 121, false, paint);
            c.drawLine(25, 8.2f, 25, 12, paint);
            c.drawLine(21.3f, 12, 25, 12, paint);
            c.rotate(180, 19.5f, 15);
        }
        return image;
    }

    Bitmap scene(AppearanceProfile profile, String fill, int w, int h, boolean selected, boolean compact) {
        Bitmap image = bitmap(w, h);
        Canvas c = canvas(image);
        float radius = compact ? 14 : 11;
        Path clip = new Path();
        clip.addRoundRect(0, 0, w, h, radius, radius, Path.Direction.CW);
        c.clipPath(clip);
        int tint = switch (profile) {
            case PERSONAL -> 0xff28626a;
            case CITY -> 0xff295a97;
            case HIGHWAY -> 0xff95542e;
            case SPORT -> 0xffb82d25;
            case NIGHT -> 0xff5d4f9e;
        };
        c.drawColor(tint);
        if (Backgrounds.isImage(fill)) {
            Bitmap photo = Backgrounds.thumbnail(fill, Math.min(800, Math.max(w * 2, h * 5)));
            if (photo != null) {
                paint.setColor(0xc8ffffff);
                c.drawBitmap(photo, Backgrounds.cover(photo.getWidth(), photo.getHeight(), w, h),
                        new RectF(0, 0, w, h), paint);
            }
        }
        paint.setColor(Color.WHITE);
        paint.setShader(new LinearGradient(0, 0, 0, h, new int[] {0x80050d18,
                compact ? 0x61050a14 : 0x00050a14, 0xed060a12}, new float[] {0, .47f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        stroke(selected && !compact ? accent : 0x30ffffff, selected && !compact ? 2 : 1);
        float inset = paint.getStrokeWidth() / 2;
        c.drawRoundRect(inset, inset, w - inset, h - inset, radius - inset, radius - inset, paint);
        if (compact) {
            navigation(c, profile, w, h, selected);
        } else {
            float size = Math.min(26, Math.min(w * .32f, h * .37f));
            float pad = Math.min(11, w * .12f);
            if (selected) {
                float x = w - pad - 6, y = pad + 6;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(accent);
                c.drawCircle(x, y, 8, paint);
                stroke(contrast(accent), 1.8f);
                c.drawLine(x - 3.2f, y, x - .8f, y + 2.4f, paint);
                c.drawLine(x - .8f, y + 2.4f, x + 3.5f, y - 2.3f, paint);
            }
            c.translate(pad, pad);
            c.scale(size / 24, size / 24);
            icon(c, profile);
        }
        return image;
    }

    static int contrast(int color) {
        return Color.luminance(color) > .18 ? 0xff07131c : Color.WHITE;
    }

    private void navigation(Canvas c, AppearanceProfile profile, int w, int h, boolean active) {
        float mid = h / 2f;
        for (int i = 0; i < 2; i++) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x35ffffff);
            c.drawCircle(20, mid, 14, paint);
            stroke(Color.WHITE, 2.1f);
            c.drawLine(22, mid - 5, 17, mid, paint);
            c.drawLine(17, mid, 22, mid + 5, paint);
            c.scale(-1, 1, w / 2f, mid);
        }
        paint.setStyle(Paint.Style.FILL);
        AppearanceProfile[] profiles = AppearanceProfile.values();
        float x = w / 2f - (profiles.length * 4 + 2);
        for (AppearanceProfile p : profiles) {
            float width = p == profile ? 12 : 4;
            int marker = active && Color.luminance(accent) > .3 ? accent : Color.WHITE;
            paint.setColor(p == profile ? marker : 0x80ffffff);
            c.drawRoundRect(x, mid + 13, x + width, mid + 17, 2, 2, paint);
            x += width + 4;
        }
    }

    private void icon(Canvas c, AppearanceProfile profile) {
        stroke(Color.WHITE, 1.8f);
        Path path = new Path();
        switch (profile) {
            case PERSONAL -> {
                path.moveTo(3, 10); path.lineTo(12, 2.6f); path.lineTo(21, 10);
                path.lineTo(21, 21); path.lineTo(15, 21); path.lineTo(15, 14);
                path.lineTo(9, 14); path.lineTo(9, 21); path.lineTo(3, 21); path.close();
            }
            case CITY -> {
                path.moveTo(3, 21); path.lineTo(3, 9); path.lineTo(9, 9);
                path.moveTo(9, 21); path.lineTo(9, 3); path.lineTo(17, 3); path.lineTo(17, 21);
                path.moveTo(17, 12); path.lineTo(21, 12); path.lineTo(21, 21);
                path.moveTo(2, 21); path.lineTo(22, 21);
                for (int y = 7; y <= 16; y += 4) {
                    path.moveTo(12.5f, y); path.lineTo(13.5f, y);
                }
            }
            case HIGHWAY -> {
                path.moveTo(3, 21); path.lineTo(8.5f, 3);
                path.moveTo(21, 21); path.lineTo(15.5f, 3);
                for (int y = 4; y <= 18; y += 7) {
                    path.moveTo(12, y); path.lineTo(12, y + 3);
                }
            }
            case SPORT -> {
                c.drawLine(3, 3, 3, 22, paint);
                c.drawRect(3, 3, 21, 15, paint);
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 3; i++) {
                    int y = i == 1 ? 9 : 3;
                    c.drawRect(3 + 6 * i, y, 9 + 6 * i, y + 6, paint);
                }
            }
            case NIGHT -> {
                path.moveTo(11, 3);
                path.cubicTo(-1, 4, .5f, 22, 13, 21);
                path.quadTo(19, 20, 21, 14);
                path.cubicTo(14, 17, 8, 10, 11, 3);
                path.moveTo(18, 3); path.lineTo(18, 9);
                path.moveTo(15, 6); path.lineTo(21, 6);
            }
        }
        c.drawPath(path, paint);
    }
}
