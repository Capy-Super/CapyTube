/*
 * CapyTube: the selected button of a glass bar.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.shared.ui.glass;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import app.morphe.extension.shared.ui.Dim;

/**
 * The selected button of a glass bar: a round orange rim with an orange glow spreading inside it, so the
 * selection stands out on the glass in both themes.
 */
final class CapyIndicator {

    /**
     * CapyTube's tangerine, a little brighter in the dark theme.
     */
    private static final int ORANGE_LIGHT = 0xFFE07A2E;
    private static final int ORANGE_DARK = 0xFFF7A35C;

    private static final float RIM_WIDTH = Dim.dp(3) / 2f;
    private static final float GLOW_WIDTH = Dim.dp(6);

    private static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF inset = new RectF();

    static {
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(GLOW_WIDTH);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(RIM_WIDTH);
    }

    private CapyIndicator() {
    }

    static void draw(Canvas canvas, RectF bounds, float radius, boolean dark) {
        final int orange = dark ? ORANGE_DARK : ORANGE_LIGHT;

        // The glow, strongest in the middle and fading toward the rim.
        fill.setShader(new RadialGradient(bounds.centerX(), bounds.centerY(),
                Math.max(1, Math.max(bounds.width(), bounds.height()) * 0.6f),
                new int[]{withAlpha(orange, dark ? 0.30f : 0.24f), withAlpha(orange, dark ? 0.12f : 0.08f)},
                null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, fill);

        // A soft band of orange just inside the rim.
        final int saveCount = canvas.save();
        canvas.clipRect(bounds);
        inset.set(bounds);
        inset.inset(GLOW_WIDTH / 2, GLOW_WIDTH / 2);
        final float insetRadius = Math.max(0, radius - GLOW_WIDTH / 2);
        glow.setColor(withAlpha(orange, dark ? 0.22f : 0.16f));
        canvas.drawRoundRect(inset, insetRadius, insetRadius, glow);
        canvas.restoreToCount(saveCount);

        inset.set(bounds);
        inset.inset(RIM_WIDTH / 2, RIM_WIDTH / 2);
        rim.setColor(withAlpha(orange, 0.90f));
        canvas.drawRoundRect(inset, radius - RIM_WIDTH / 2, radius - RIM_WIDTH / 2, rim);
    }

    /**
     * Eases out with a small overshoot, for x from 0 to 1 (clamped): the selection settles with a little bounce.
     */
    static float ease(float x) {
        x = Math.max(0, Math.min(1, x));
        final float c1 = 1.4f, c3 = c1 + 1, t = x - 1;
        return 1 + c3 * t * t * t + c1 * t * t;
    }

    private static int withAlpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | (Math.round(alpha * 255) << 24);
    }
}
