package ru.fluxvisuals.module.impl.visuals.esp;

import java.util.ArrayList;
import java.util.List;

/** Раскладка плашек вокруг целей: центральная зона и 30 свободных полос. */
public final class EspLabelLayout {
   private final List<Slot> placed = new ArrayList<>();
   private final Slot crosshair = new Slot();
   private float screenW, screenH, scale;

   public void begin(float width, float height, float scale) {
      this.placed.clear();
      this.screenW = width;
      this.screenH = height;
      this.scale = scale;
      this.crosshair.width = this.crosshair.height = 13.0F * scale;
      this.crosshair.x = (width - this.crosshair.width) * 0.5F;
      this.crosshair.y = (height - this.crosshair.height) * 0.5F;
      this.placed.add(this.crosshair);
   }

   public boolean place(Slot slot, float centerX, float headY, float feetY, float width, float height) {
      slot.visible = false;
      slot.width = width;
      slot.height = height;
      float pad = 2.0F * scale;
      if (!Float.isFinite(centerX + headY + feetY + width + height)) {
         return false;
      }
      if (width <= 0.0F || height <= 0.0F || width > screenW - pad * 2.0F || height > screenH - pad * 2.0F) {
         return false;
      }
      int previous = slot.lane;
      if (tryPlace(slot, centerX, headY, feetY, 0)) {
         return true;
      }
      if (previous > 0 && tryPlace(slot, centerX, headY, feetY, previous)) {
         return true;
      }
      for (int lane = 1; lane < 30; lane++) {
         if (lane != previous && tryPlace(slot, centerX, headY, feetY, lane)) {
            return true;
         }
      }
      return false;
   }

   public boolean anchor(Slot slot, float centerX, float headY, float width, float height) {
      slot.visible = false;
      slot.below = false;
      slot.width = width;
      slot.height = height;
      float pad = 2.0F * scale;
      if (!Float.isFinite(centerX + headY + width + height)) {
         return false;
      }
      if (width <= 0.0F || height <= 0.0F || width > screenW - pad * 2.0F || height > screenH - pad * 2.0F) {
         return false;
      }
      slot.x = Math.max(pad, Math.min(screenW - width - pad, centerX - width * 0.5F));
      slot.y = Math.max(pad, Math.min(screenH - height - pad, headY - pad - height));
      slot.visible = true;
      this.placed.add(slot);
      return true;
   }

   private boolean tryPlace(Slot slot, float centerX, float headY, float feetY, int lane) {
      float pad = 2.0F * scale;
      float gap = 1.4F * scale;
      int row = lane % 15 / 3;
      int side = lane % 3;
      float shift = Math.min(slot.width * 0.5F + gap, 24.0F * scale);
      float x = centerX - slot.width * 0.5F + (side == 1 ? -shift : side == 2 ? shift : 0.0F);
      float y = lane < 15 ? headY - pad - slot.height - row * (slot.height + gap)
            : feetY + pad + row * (slot.height + gap);
      x = Math.max(pad, Math.min(screenW - slot.width - pad, x));
      y = Math.max(pad, Math.min(screenH - slot.height - pad, y));
      for (Slot other : placed) {
         if (x < other.x + other.width + gap && x + slot.width + gap > other.x
               && y < other.y + other.height + gap && y + slot.height + gap > other.y) {
            return false;
         }
      }
      slot.x = x;
      slot.y = y;
      slot.lane = lane;
      slot.below = lane >= 15;
      slot.visible = true;
      this.placed.add(slot);
      return true;
   }

   public static final class Slot {
      public float x, y, width, height;
      public boolean visible, below;
      private int lane;
   }
}
