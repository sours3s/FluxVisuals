package ru.fluxvisuals.module.impl.visuals.esp;

import net.minecraft.util.math.MathHelper;

/** Палитра плашек. Цвета сразу переводятся в premultiplied ARGB, как ожидает Renderer2D. */
public final class EspPalette {
   private static final int GOOD = 0x30D158;
   private static final int WARN = 0xFF9F0A;
   private static final int BAD = 0xFF453A;
   private static final int WHITE = 0xFFFFFF;
   private static final int BLACK = 0x000000;
   private static final int SURFACE = 0x1C232D;
   private static final int SURFACE_VARIANT = 0x293440;
   private static final int ACCENT = 0x91B9EC;

   private EspPalette() {
   }

   public static int withAlpha(int rgb, int alpha) {
      int a = MathHelper.clamp(alpha, 0, 255);
      int r = (rgb >> 16) & 255;
      int g = (rgb >> 8) & 255;
      int b = rgb & 255;
      return a << 24 | r * a / 255 << 16 | g * a / 255 << 8 | b * a / 255;
   }

   public static int withAlpha(int rgb, float alpha) {
      return withAlpha(rgb, Math.round(alpha * 255.0F));
   }

   public static int text(int alpha) {
      return withAlpha(WHITE, Math.round(alpha * 0.95F));
   }

   public static int textDim(int alpha) {
      return withAlpha(WHITE, Math.round(alpha * 0.74F));
   }

   public static int textGhost(int alpha) {
      return withAlpha(WHITE, Math.round(alpha * 0.44F));
   }

   public static int line(int alpha) {
      return withAlpha(WHITE, Math.round(alpha * 0.14F));
   }

   public static int shade(int alpha) {
      return withAlpha(BLACK, alpha);
   }

   public static int sheen(int alpha) {
      return withAlpha(WHITE, alpha);
   }

   public static int bg(int alpha) {
      return withAlpha(SURFACE, alpha);
   }

   public static int inset(int alpha) {
      return withAlpha(mix(SURFACE, BLACK, 0.14F), alpha);
   }

   public static int raised(int alpha) {
      return withAlpha(SURFACE_VARIANT, alpha);
   }

   public static int accent(int alpha) {
      return withAlpha(ACCENT, alpha);
   }

   public static int good(int alpha) {
      return withAlpha(GOOD, alpha);
   }

   public static int warn(int alpha) {
      return withAlpha(WARN, alpha);
   }

   public static int bad(int alpha) {
      return withAlpha(BAD, alpha);
   }

   public static int mix(int from, int to, float delta) {
      float t = MathHelper.clamp(delta, 0.0F, 1.0F);
      int r = Math.round(MathHelper.lerp(t, (from >> 16) & 255, (to >> 16) & 255));
      int g = Math.round(MathHelper.lerp(t, (from >> 8) & 255, (to >> 8) & 255));
      int b = Math.round(MathHelper.lerp(t, from & 255, to & 255));
      return r << 16 | g << 8 | b;
   }

   public static int health(int health, int max, int alpha) {
      float ratio = MathHelper.clamp(health / Math.max(1.0F, max), 0.0F, 1.0F);
      return withAlpha(ratio < 0.5F ? mix(BAD, WARN, ratio * 2.0F) : mix(WARN, GOOD, (ratio - 0.5F) * 2.0F), alpha);
   }
}
