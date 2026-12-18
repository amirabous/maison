package com.amy.app.ui.kit;

import android.content.Context;
import android.graphics.Typeface;

/**
 * The two fonts of AMY, the same as the website:
 * Bodoni Moda (the elegant serif for titles and prices) and Jost (the light sans-serif for everything else).
 * They are "variable" fonts: one file holds every weight, chosen with the 'wght' setting.
 */
public final class Fonts {
    private Fonts() {}

    private static Typeface bodoni;
    private static Typeface bodoniItalic;
    private static Typeface jostLight;
    private static Typeface jostRegular;
    private static Typeface jostMedium;

    public static void load(Context context) {
        // "opsz" 72 = the high-contrast display cut the website shows at title sizes.
        bodoni = make(context, "fonts/bodoni_moda.ttf", "'wght' 400, 'opsz' 72");
        bodoniItalic = make(context, "fonts/bodoni_moda_italic.ttf", "'wght' 400, 'opsz' 72");
        jostLight = make(context, "fonts/jost.ttf", "'wght' 300");
        jostRegular = make(context, "fonts/jost.ttf", "'wght' 400");
        jostMedium = make(context, "fonts/jost.ttf", "'wght' 500");
    }

    private static Typeface make(Context context, String file, String variation) {
        try {
            return new Typeface.Builder(context.getAssets(), file).setFontVariationSettings(variation).build();
        } catch (Exception e) {
            return Typeface.DEFAULT;
        }
    }

    public static Typeface bodoni() { return bodoni; }
    public static Typeface bodoniItalic() { return bodoniItalic; }
    /** Body text: Jost light (300). */
    public static Typeface jost() { return jostLight; }
    /** Labels and buttons: Jost regular (400). */
    public static Typeface jostRegular() { return jostRegular; }
    public static Typeface jostMedium() { return jostMedium; }
}
