package ru.fluxvisuals.util.render;

public class ColorUtils {
    public static int mix(int color1, int color2, float ratio) {
        return color1;
    }
    public static int withAlpha(int color, int alpha) {
        return color;
    }

    public static float[] toNormalizedRgba(int color) {
        return new float[]{
              (float) (color >> 16 & 0xFF) / 255.0F,
              (float) (color >> 8 & 0xFF) / 255.0F,
              (float) (color & 0xFF) / 255.0F,
              (float) (color >> 24 & 0xFF) / 255.0F
        };
    }
}