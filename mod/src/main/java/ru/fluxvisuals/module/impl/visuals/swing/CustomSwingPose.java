package ru.fluxvisuals.module.impl.visuals.swing;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ru.fluxvisuals.module.impl.visuals.SwingAnimation;

/**
 * Editable pose for the {@code Custom} swing mode. Values live in ordinary
 * module settings so they are saved and loaded with the rest of the config.
 */
public record CustomSwingPose(
      float offsetX, float offsetY, float offsetZ,
      float rotationX, float rotationY, float rotationZ,
      float scale, float speed) {

   public static CustomSwingPose defaults() {
      return new CustomSwingPose(0.56F, -0.52F, -0.72F, -180.0F, 0.0F, 0.0F, 6.0F, 1.0F);
   }

   public static CustomSwingPose fromSettings() {
      return new CustomSwingPose(
            SwingAnimation.customOffsetX.get(),
            SwingAnimation.customOffsetY.get(),
            SwingAnimation.customOffsetZ.get(),
            SwingAnimation.customRotationX.get(),
            SwingAnimation.customRotationY.get(),
            SwingAnimation.customRotationZ.get(),
            SwingAnimation.animgsize.get(),
            SwingAnimation.animSpeed.get());
   }

   public void writeToSettings() {
      SwingAnimation.customOffsetX.set(this.offsetX);
      SwingAnimation.customOffsetY.set(this.offsetY);
      SwingAnimation.customOffsetZ.set(this.offsetZ);
      SwingAnimation.customRotationX.set(this.rotationX);
      SwingAnimation.customRotationY.set(this.rotationY);
      SwingAnimation.customRotationZ.set(this.rotationZ);
      SwingAnimation.animgsize.set(this.scale);
      SwingAnimation.animSpeed.set(this.speed);
   }

   public void apply(MatrixStack matrices, int side, float progress) {
      float sinSmooth = MathHelper.sin(progress * (float) Math.PI) * 0.5F;
      float amplitude = this.scale * sinSmooth;
      matrices.translate(this.offsetX * side, this.offsetY, this.offsetZ);
      matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(this.rotationX + amplitude));
      matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(this.rotationY + side * amplitude * 0.5F));
      matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(this.rotationZ + side * amplitude * 0.5F));
   }
}
