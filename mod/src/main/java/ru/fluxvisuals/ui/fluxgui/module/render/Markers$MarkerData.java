package ru.fluxvisuals.ui.fluxgui.module.render;

import com.google.gson.annotations.SerializedName;

/** Данные одной метки мира для GUI FluxVisuals. */
public final class Markers$MarkerData {
    @SerializedName("name") private final String name;
    @SerializedName("x") private final double x;
    @SerializedName("y") private final double y;
    @SerializedName("z") private final double z;
    @SerializedName("iconChar") private final char iconChar;
    @SerializedName("iconBackgroundColor") private final int iconBackgroundColor;
    @SerializedName("textColor") private final int textColor;
    @SerializedName("iconColor") private final int iconColor;
    @SerializedName("iconAlpha") private final int iconAlpha;
    @SerializedName("background") private final int background;

    public Markers$MarkerData(String name, double x, double y, double z, char iconChar,
                              int iconBackgroundColor, int textColor, int iconColor,
                              int iconAlpha, float size, int background) {
        this.name = name;
        this.x = x;
        this.y = y;
        this.z = z;
        this.iconChar = iconChar;
        this.iconBackgroundColor = iconBackgroundColor;
        this.textColor = textColor;
        this.iconColor = iconColor;
        this.iconAlpha = iconAlpha;
        this.background = background;
    }

    public String getName() { return name; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public char getIconChar() { return iconChar; }
    public int getIconColor() { return iconColor; }
    public int getTextColor() { return textColor; }
    public int getIconBackgroundColor() { return iconBackgroundColor; }
}
