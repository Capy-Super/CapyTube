/*
 * CapyTube: glass menus on Android 11.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.shared.patches.glassmenus;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;

import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;

/**
 * The app behind a glass menu, blurred, for Android 11: there is no blur effect before Android 12, so a picture of
 * the window of the activity is taken when the menu is shown, made small and blurred here. It is not taken again
 * while the menu is open, as the menu covers what is behind it and the rest of the screen is dimmed.
 * Videos are drawn in a surface of their own, and are dark in the picture.
 */
final class CapyBackdrop {

    /**
     * How much smaller the picture is than the window: it is blurred anyway, and blurring it small is fast.
     */
    private static final int SCALE = 8;

    private static final Map<View, Bitmap> pictures = new WeakHashMap<>();
    private static final Paint PAINT = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final RectF DESTINATION = new RectF();

    private CapyBackdrop() {
    }

    /**
     * Takes the picture of the window behind the menu, then draws the menu again.
     */
    static void capture(View menu, View app, float blurRadius) {
        try {
            Activity activity = Utils.findActivity(menu.getContext());
            if (activity == null || app.getWidth() == 0 || app.getHeight() == 0) return;

            Bitmap bitmap = Bitmap.createBitmap(Math.max(1, app.getWidth() / SCALE),
                    Math.max(1, app.getHeight() / SCALE), Bitmap.Config.ARGB_8888);
            PixelCopy.request(activity.getWindow(), bitmap, result -> {
                if (result != PixelCopy.SUCCESS || !menu.isAttachedToWindow()) return;
                blur(bitmap, Math.max(1, Math.round(blurRadius / SCALE)));
                pictures.put(menu, bitmap);
                menu.invalidate();
            }, new Handler(Looper.getMainLooper()));
        } catch (Exception ex) {
            // The window has no surface, the menu then has only its tint.
            Logger.printException(() -> "CapyBackdrop capture failure", ex);
        }
    }

    static void release(View menu) {
        pictures.remove(menu);
    }

    /**
     * Draws the picture, with its top left corner at (left, top) of the canvas of the menu.
     */
    static void draw(Canvas canvas, View menu, View app, int left, int top) {
        Bitmap bitmap = pictures.get(menu);
        if (bitmap == null) return;
        DESTINATION.set(left, top, left + app.getWidth(), top + app.getHeight());
        canvas.drawBitmap(bitmap, null, DESTINATION, PAINT);
    }

    /**
     * Three box blurs in a row, which look nearly like a Gaussian blur.
     */
    static void blur(Bitmap bitmap, int radius) {
        final int w = bitmap.getWidth(), h = bitmap.getHeight();
        int[] pixels = new int[w * h];
        int[] temp = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) {
            boxBlur(pixels, temp, w, h, radius, true);
            boxBlur(temp, pixels, w, h, radius, false);
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
    }

    private static void boxBlur(int[] src, int[] dst, int w, int h, int r, boolean horizontal) {
        final int lines = horizontal ? h : w, length = horizontal ? w : h, step = horizontal ? 1 : w;
        final int size = 2 * r + 1;
        for (int line = 0; line < lines; line++) {
            final int start = horizontal ? line * w : line;
            int a = 0, red = 0, green = 0, blue = 0;
            for (int i = -r; i <= r; i++) {
                final int c = src[start + clamp(i, length) * step];
                a += c >>> 24;
                red += (c >> 16) & 0xFF;
                green += (c >> 8) & 0xFF;
                blue += c & 0xFF;
            }
            for (int i = 0; i < length; i++) {
                dst[start + i * step] = (a / size) << 24 | (red / size) << 16 | (green / size) << 8 | blue / size;
                final int out = src[start + clamp(i - r, length) * step];
                final int in = src[start + clamp(i + r + 1, length) * step];
                a += (in >>> 24) - (out >>> 24);
                red += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                green += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                blue += (in & 0xFF) - (out & 0xFF);
            }
        }
    }

    private static int clamp(int i, int length) {
        return Math.min(length - 1, Math.max(0, i));
    }
}
