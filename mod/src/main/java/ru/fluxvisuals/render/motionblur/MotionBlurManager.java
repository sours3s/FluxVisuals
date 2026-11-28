package ru.fluxvisuals.render.motionblur;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ru.fluxvisuals.client.FluxVisualsClient;
import ru.fluxvisuals.module.impl.visuals.MotionBlur;

public class MotionBlurManager {
   public static final MotionBlurManager INSTANCE = new MotionBlurManager();
   private final PostEffectShader motionBlurShader;
   private final Matrix4f tempPrevModelView = new Matrix4f();
   private final Matrix4f tempPrevProjection = new Matrix4f();
   private final Matrix4f tempProjInverse = new Matrix4f();
   private final Matrix4f tempMvInverse = new Matrix4f();
   private boolean hasMotion;

   private MotionBlurManager() {
      this.motionBlurShader = new PostEffectShader(Identifier.of("pulse", "motion_blur"), shader -> {
         MotionBlur mod = module();
         float strength = mod != null ? mod.blurAmount.get() / 100.0F : 0.5F;
         shader.setBlendFactor(strength);
      });
   }

   private static MotionBlur module() {
      return FluxVisualsClient.get != null && FluxVisualsClient.get.manager != null
            ? FluxVisualsClient.get.manager.get(MotionBlur.class)
            : null;
   }

   public void setFrameMotionBlur(
         Matrix4f modelView,
         Matrix4f prevModelView,
         Matrix4f projection,
         Matrix4f prevProjection,
         Vector3f cameraPos,
         Vector3f prevCameraPos
   ) {
      this.hasMotion = hasMotion(modelView, prevModelView, projection, prevProjection, cameraPos, prevCameraPos);
      this.tempMvInverse.set(modelView).invert();
      this.tempProjInverse.set(projection).invert();
      this.motionBlurShader.setMvInverse(this.tempMvInverse);
      this.motionBlurShader.setProjInverse(this.tempProjInverse);
      this.motionBlurShader.setPrevModelView(prevModelView);
      this.motionBlurShader.setPrevProjection(prevProjection);
      this.motionBlurShader.setCameraPos(cameraPos.x, cameraPos.y, cameraPos.z);
      this.motionBlurShader.setPrevCameraPos(prevCameraPos.x, prevCameraPos.y, prevCameraPos.z);
   }

   public void applyMotionBlurBeforeHands() {
      MotionBlur mod = module();
      if (mod == null || !mod.enable || !this.hasMotion) {
         return;
      }
      MinecraftClient client = MinecraftClient.getInstance();
      if (client.getFramebuffer() != null) {
         float strength = Math.max(0.05F, mod.blurAmount.get() / 100.0F * 0.8F);
         int sampleAmount = 24;
         this.motionBlurShader.setBlendFactor(strength);
         this.motionBlurShader.setViewRes(client.getFramebuffer().textureWidth, client.getFramebuffer().textureHeight);
         this.motionBlurShader.setMotionBlurSamples(sampleAmount);
         this.motionBlurShader.setHalfSamples(sampleAmount / 2);
         this.motionBlurShader.setInverseSamples(1.0F / sampleAmount);
         this.motionBlurShader.setBlurAlgorithm(1);
         this.motionBlurShader.setHandDepthThreshold(0.56F);
         this.motionBlurShader.render(0.0F);
      }
   }

   private static boolean hasMotion(
         Matrix4f modelView,
         Matrix4f prevModelView,
         Matrix4f projection,
         Matrix4f prevProjection,
         Vector3f cameraPos,
         Vector3f prevCameraPos
   ) {
      double rotation = 0.0;
      for (int i = 0; i < 3; ++i) {
         for (int j = 0; j < 3; ++j) {
            double delta = modelView.get(i, j) - prevModelView.get(i, j);
            rotation += delta * delta;
         }
      }
      if (rotation > 1.0E-6) {
         return true;
      }
      double shift = 0.0;
      for (int i = 0; i < 3; ++i) {
         double delta = cameraPos.get(i) - prevCameraPos.get(i);
         shift += delta * delta;
      }
      if (shift > 4.0E-6) {
         return true;
      }
      double scale = projection.m00() - prevProjection.m00() + projection.m11() - prevProjection.m11();
      return Math.abs(scale) > 1.0E-4;
   }
}
