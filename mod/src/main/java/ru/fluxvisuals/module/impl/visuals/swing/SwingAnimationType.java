package ru.fluxvisuals.module.impl.visuals.swing;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Typed swing animation modes. Every mode operates on the shared first-person
 * matrix stack, so no per-frame state or wall-clock timing is needed.
 */
public enum SwingAnimationType {
   OFF("Off"),
   CHOP("Chop"),
   TWIST("Twist"),
   SMOOTH_2("Smooth 2"),
   DEFAULT("Default"),
   JELLY("Jelly"),
   FORWARD("Forward"),
   TOUCH("Touch"),
   PANDER("Pander"),
   BLOCK_HIT("BlockHit"),
   SELF("Self"),
   SELF_2("Self 2"),
   CURT("Curt"),
   BONK("Bonk"),
   CUSTOM("Custom");

   public record SwingContext(float progress, float equipProgress, float strength, int side) {
   }

   private final String configName;

   SwingAnimationType(String configName) {
      this.configName = configName;
   }

   public String configName() {
      return this.configName;
   }

   public boolean isOff() {
      return this == OFF;
   }

   public static String[] configNames() {
      SwingAnimationType[] values = values();
      String[] names = new String[values.length];
      for (int i = 0; i < values.length; i++) {
         names[i] = values[i].configName;
      }
      return names;
   }

   public static SwingAnimationType fromConfig(String name) {
      if (name == null) {
         return OFF;
      }
      for (SwingAnimationType type : values()) {
         if (type.configName.equalsIgnoreCase(name)) {
            return type;
         }
      }
      return OFF;
   }

   public void apply(MatrixStack matrices, SwingContext c) {
      float p = c.progress();
      float s = c.strength();
      int i = c.side();
      float sin1 = MathHelper.sin(p * p * (float) Math.PI);
      float sin2 = MathHelper.sin(MathHelper.sqrt(p) * (float) Math.PI);
      float anim = MathHelper.sin(p * (float) Math.PI);

      switch (this) {
         case OFF -> {
         }
         case CHOP -> {
            matrices.translate(0.56F * i, -0.44F, -0.72F);
            matrices.translate(0.0F, -0.198F, 0.0F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F * i));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * -20.0F * i * s));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * s));
            matrices.translate(0.4F, 0.2F, 0.2F);
            matrices.translate(-0.5F, 0.08F, 0.0F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
         }
         case TWIST -> {
            matrices.translate(i * 0.56F, -0.36F, -0.72F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(80.0F * i));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -90.0F * s));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((sin1 - sin2) * 60.0F * i * s));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30.0F));
            matrices.translate(0.0F, -0.1F, 0.05F);
         }
         case SMOOTH_2 -> {
            matrices.translate(i * 0.56F, -0.42F, -0.72F);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * s));
            matrices.translate(0.0F, -0.1F, 0.0F);
         }
         case DEFAULT -> {
            matrices.translate(i * 0.56F, -0.52F - sin2 * 0.5F * s, -0.72F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F * i));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-45.0F * i));
         }
         case JELLY -> {
            float jellyWave = MathHelper.sin(p * (float) Math.PI);
            matrices.translate(i * (0.56F + jellyWave * 0.08F), -0.34F - sin2 * 0.1F, -0.72F + sin1 * 0.08F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(i * (66.0F + sin2 * 28.0F * s)));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(i * ((sin1 - sin2) * 52.0F * s + jellyWave * 12.0F)));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-72.0F - sin2 * 64.0F * s));
            matrices.translate(0.0F, -0.12F * jellyWave, 0.0F);
         }
         case FORWARD -> {
            matrices.translate(i * 0.56F, -0.52F, -0.72F);
            matrices.translate(0.0F, 0.0F, -0.3F * sin2);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -35.0F));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * 35.0F));
         }
         case TOUCH -> {
            matrices.translate(i * 0.56F, -0.52F, -0.72F);
            matrices.scale(1.0F, 1.0F, 1.0F + anim * s / 4.0F);
            matrices.translate(0.0F, 0.0F, -0.265F);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-100.0F));
         }
         case PANDER -> {
            matrices.translate(i * 0.56F, -0.52F, -0.72F);
            matrices.scale(0.8F, 0.8F, 0.8F);
            float equipInv = 1.0F - c.equipProgress();
            matrices.translate(0.3F - anim * 0.15F, 0.2F - equipInv * 0.12F, -0.15F - anim * 0.13F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(76.0F - 10.0F * anim));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-16.0F - 8.0F * anim));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-83.0F - 26.0F * anim));
         }
         case BLOCK_HIT -> {
            matrices.translate(i * 0.56F, -0.52F, -0.72F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin1 * -20.0F));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * -20.0F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F));
            matrices.translate(0.4F, 0.2F, 0.2F);
            matrices.translate(-0.5F, 0.08F, 0.0F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
         }
         case SELF -> {
            matrices.translate(i * 0.56F, -0.52F, -0.72F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-60.0F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F - s * 10.0F * anim));
         }
         case SELF_2 -> {
            matrices.translate(i * 0.56F, -0.52F, -0.72F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-30.0F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F - s * 10.0F * anim));
         }
         case CURT -> {
            matrices.translate(i * 0.56F, -0.52F, -0.72F);
            matrices.translate(0.4F - sin2 * 0.2F, -0.2F + sin2 * 0.3F, -0.5F - anim * 0.2F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(91.0F));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-40.0F + sin2 * -100.0F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-60.0F));
         }
         case BONK -> {
            matrices.translate(i * 0.56F, -0.52F, -0.72F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(15.0F * i));
            matrices.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(95.0F * easeOutElastic(p * p)));
         }
         case CUSTOM -> CustomSwingPose.fromSettings().apply(matrices, i, p);
      }
   }

   private static float easeOutElastic(float value) {
      if (value == 0.0F || value == 1.0F) {
         return value;
      }
      return (float) (Math.pow(2.0, -10.0F * value) * Math.sin(((double) (value * 10.0F) - 0.75) * 2.0943951023931953) + 1.0);
   }
}
