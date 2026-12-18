package com.amy.app.ui.kit;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The soft gradient "photos" of the mockups (.mood--salon, .mood--linen…), drawn exactly like the
 * website's CSS: one linear gradient + one soft elliptic light on top. Shown while a photo loads,
 * or when there is no photo yet.
 */
public class Mood extends Drawable {
    private static class Spec {
        final float rx, ry, cx, cy;
        final int light;
        final float angle;
        final float[] stops;
        final int[] colors;

        Spec(float rx, float ry, float cx, float cy, int light, float angle, float[] stops, int[] colors) {
            this.rx = rx; this.ry = ry; this.cx = cx; this.cy = cy; this.light = light; this.angle = angle; this.stops = stops; this.colors = colors;
        }
    }

    private static final Map<String, Spec> MOODS = new HashMap<>();

    static {
        MOODS.put("salon", new Spec(.42f, .60f, .74f, .28f, Color.argb(140, 255, 224, 178), 180f,
                new float[]{0f, .6f, 1f}, new int[]{0xFF2E2822, 0xFF1B1814, 0xFF0E0D0C}));
        MOODS.put("stone", new Spec(.60f, .50f, .30f, .30f, Color.argb(230, 236, 226, 208), 160f,
                new float[]{0f, .7f, 1f}, new int[]{0xFFCFC4B2, 0xFF8D8170, 0xFF5E554A}));
        MOODS.put("walnut", new Spec(.50f, .45f, .65f, .35f, Color.argb(115, 214, 170, 120), 200f,
                new float[]{0f, .75f, 1f}, new int[]{0xFF4A3528, 0xFF22180F, 0xFF22180F}));
        MOODS.put("linen", new Spec(.55f, .50f, .50f, .30f, Color.argb(242, 255, 250, 240), 180f,
                new float[]{0f, 1f}, new int[]{0xFFE2DBCF, 0xFFB9AE9C}));
        MOODS.put("moss", new Spec(.50f, .40f, .40f, .30f, Color.argb(115, 214, 206, 170), 170f,
                new float[]{0f, .8f, 1f}, new int[]{0xFF3D4033, 0xFF1D1F18, 0xFF1D1F18}));
        MOODS.put("dusk", new Spec(.40f, .50f, .20f, .25f, Color.argb(128, 240, 196, 150), 190f,
                new float[]{0f, .7f, 1f}, new int[]{0xFF5A4A3D, 0xFF2A221C, 0xFF14110E}));
    }

    private final Spec spec;
    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);

    public Mood(String name) {
        Spec s = MOODS.get(name);
        spec = s != null ? s : MOODS.get("linen");
    }

    @Override
    protected void onBoundsChange(Rect b) {
        float w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return;
        // CSS linear-gradient(angle): 0deg points up, 90deg points right.
        double rad = Math.toRadians(spec.angle);
        float dx = (float) Math.sin(rad);
        float dy = (float) -Math.cos(rad);
        float half = (Math.abs(w * dx) + Math.abs(h * dy)) / 2;
        float cx = b.left + w / 2, cy = b.top + h / 2;
        base.setShader(new LinearGradient(cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half, spec.colors, spec.stops, Shader.TileMode.CLAMP));
        // The soft light: a radial gradient (drawn squashed into an ellipse in draw()), fading out at 70 %.
        float rx = spec.rx * w;
        int clear = spec.light & 0x00FFFFFF;
        glow.setShader(new RadialGradient(b.left + spec.cx * w, b.top + spec.cy * h, Math.max(1f, rx),
                new int[]{spec.light, clear, clear}, new float[]{0f, .7f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        canvas.drawRect(b, base);
        float w = b.width(), h = b.height();
        float rx = spec.rx * w, ry = spec.ry * h;
        float px = b.left + spec.cx * w, py = b.top + spec.cy * h;
        canvas.save();
        canvas.clipRect(b);
        canvas.scale(1f, ry / Math.max(1f, rx), px, py);
        canvas.drawCircle(px, py, rx, glow);
        canvas.restore();
    }

    @Override public void setAlpha(int alpha) { base.setAlpha(alpha); glow.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter colorFilter) { base.setColorFilter(colorFilter); }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }

    public static boolean isDark(String name) {
        return Arrays.asList("walnut", "moss", "dusk", "salon").contains(name);
    }

    private static final List<String> ALL = Arrays.asList("linen", "stone", "walnut", "dusk", "moss");

    /** Until a piece has a real photo, it gets the gradient matching its colour (same rule as the website's moodFor()). */
    public static String moodFor(String id, String color) {
        if (color != null) {
            switch (color.toLowerCase(Locale.ROOT)) {
                case "bone": return "linen";
                case "sand": return "stone";
                case "walnut": return "walnut";
                case "moss": return "moss";
                case "clay": return "dusk";
                case "ink": return "salon";
                default: break;
            }
        }
        int sum = 0;
        for (char c : (id == null ? "" : id).toCharArray()) sum += c;
        return ALL.get(sum % ALL.size());
    }

    public static String moodFor(String id) {
        return moodFor(id, null);
    }
}
