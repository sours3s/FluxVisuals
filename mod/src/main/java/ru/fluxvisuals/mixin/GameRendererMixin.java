package ru.fluxvisuals.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.ProjectionMatrix3;
import net.minecraft.client.render.RenderTickCounter;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.fluxvisuals.module.impl.visuals.AspectRation;
import ru.fluxvisuals.module.impl.visuals.CustomFov;
import ru.fluxvisuals.module.impl.visuals.HandGlow;
import ru.fluxvisuals.module.impl.visuals.Zoom;
import ru.fluxvisuals.module.impl.visuals.killeffect.KillEffectCameraState;
import ru.fluxvisuals.render.handglow.HandGlowRenderer;
import ru.fluxvisuals.render.motionblur.MotionBlurManager;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
   @Shadow
   public abstract float getFarPlaneDistance();

   @Shadow
   private float getFov(Camera camera, float tickDelta, boolean changingFov) {
      return 0.0F;
   }

   @Unique
   private Matrix4f prevModelView = new Matrix4f();

   @Unique
   private Matrix4f prevProjection = new Matrix4f();

   @Unique
   private Vector3f prevCameraPos = new Vector3f();

   /** FOV без кастомной подстановки — используется только для проекции рук. */
   @Unique
   private float handFov = Float.NaN;

   /** Защита от рекурсии при вычислении ванильного FOV для рук. */
   @Unique
   private boolean computingHandFov;

   /** Донорский захват матриц камеры для Motion Blur. */
   @Inject(require = 0, method = "renderWorld", at = @At("HEAD"))
   private void fluxvisuals$motionBlurCapture(RenderTickCounter tickCounter, CallbackInfo ci) {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.player == null || mc.world == null || mc.gameRenderer == null || mc.gameRenderer.getCamera() == null) {
         return;
      }
      Camera camera = mc.gameRenderer.getCamera();
      float tickDelta = tickCounter.getTickProgress(true);
      float fov = this.getFov(camera, tickDelta, true);
      float aspect = (float) mc.getWindow().getFramebufferWidth() / (float) mc.getWindow().getFramebufferHeight();
      Matrix4f projection = new Matrix4f().perspective(
            fov * ((float) Math.PI / 180.0F),
            aspect,
            0.05F,
            this.getFarPlaneDistance()
      );
      Matrix4f modelView = new Matrix4f().rotation(camera.getRotation().conjugate(new Quaternionf()));
      Vector3f cameraPos = new Vector3f(
            (float) (camera.getCameraPos().x % 30000.0),
            (float) (camera.getCameraPos().y % 30000.0),
            (float) (camera.getCameraPos().z % 30000.0)
      );
      MotionBlurManager.INSTANCE.setFrameMotionBlur(
            modelView,
            this.prevModelView,
            projection,
            this.prevProjection,
            cameraPos,
            this.prevCameraPos
      );
      this.prevModelView.set(modelView);
      this.prevProjection.set(projection);
      this.prevCameraPos.set(cameraPos);
   }

   /** Донорское применение постобработки до рендера рук. */
   @Inject(require = 0, method = "renderHand", at = @At("HEAD"))
   private void fluxvisuals$motionBlurApply(float tickDelta, boolean hand, Matrix4f projection, CallbackInfo ci) {
      MotionBlurManager.INSTANCE.applyMotionBlurBeforeHands();
   }

   /** Shader hand glow: snapshot -> vanilla hands -> mask -> gradient. */
   @WrapOperation(
         require = 0,
         method = "renderWorld",
         at = @At(value = "INVOKE",
               target = "Lnet/minecraft/client/render/GameRenderer;renderHand(FZLorg/joml/Matrix4f;)V")
   )
   private void fluxvisuals$handGlow(GameRenderer instance, float tickDelta, boolean hand, Matrix4f projection,
         Operation<Void> original) {
      if (!HandGlow.isActive()) {
         original.call(instance, tickDelta, hand, projection);
         return;
      }
      HandGlowRenderer.getInstance().render(() -> original.call(instance, tickDelta, hand, projection));
   }

   @Inject(method = "tick", at = @At("HEAD"))
   private void onTick(CallbackInfo ci) {
      // Логика обновления каждый тик
   }

   /**
    * Подменяем FOV только для проекции мира. Vanilla-значение отдельно запоминается
    * и отдаётся рукам, чтобы Custom FOV не менял их размер и положение.
    * Возврат на HEAD отсекает ванильный множитель от эффекта скорости,
    * поэтому Custom FOV сохраняет выбранное значение даже при Speed 5.
    */
   @Inject(method = "getFov(Lnet/minecraft/client/render/Camera;FZ)F", at = @At("HEAD"), cancellable = true)
   private void fluxvisuals$customFov(Camera camera, float tickDelta, boolean changingFov,
         CallbackInfoReturnable<Float> cir) {
      if (computingHandFov) {
         return;
      }
      MinecraftClient client = MinecraftClient.getInstance();
      if (client == null || client.world == null || client.player == null) {
         handFov = Float.NaN;
         return;
      }
      float custom = CustomFov.getCustomFov();
      if (Float.isNaN(custom)) {
         handFov = Float.NaN;
         return;
      }
      // Получаем ванильный FOV тем же вызовом, но с отключёнными нашими модификаторами.
      computingHandFov = true;
      try {
         handFov = this.getFov(camera, tickDelta, changingFov);
      } finally {
         computingHandFov = false;
      }
      cir.setReturnValue(custom);
   }

   /** Кратковременный зум Kill Effect и удерживаемый Zoom применяются к FOV мира. */
   @ModifyReturnValue(method = "getFov(Lnet/minecraft/client/render/Camera;FZ)F", at = @At("RETURN"))
   private float fluxvisuals$cameraFov(float original) {
      if (computingHandFov) {
         return original;
      }
      float fov = original;
      float scale = KillEffectCameraState.fovScale();
      if (scale != 1.0F) {
         fov *= scale;
      }
      Zoom zoom = Zoom.getInstance();
      if (zoom != null) {
         fov *= zoom.getCurrentFov();
      }
      return fov;
   }

   /** Поворот камеры по Z — эталонная тряска Scan. */
   @ModifyReturnValue(method = "getBasicProjectionMatrix", at = @At("RETURN"))
   private Matrix4f fluxvisuals$killEffectShake(Matrix4f original) {
      float degrees = KillEffectCameraState.shakeDegrees();
      if (original == null || degrees == 0.0F) {
         return original;
      }
      return new Matrix4f(original).rotateZ((float) Math.toRadians(degrees));
   }

   /**
    * Подменяем базовую проекцию, чтобы модуль Aspect Ratio влиял и на мир, и на руки.
    * Vanilla: new Matrix4f().perspective(fov * 0.017453292F, width / height, 0.05F, far).
    */
   @Inject(method = "getBasicProjectionMatrix", at = @At("HEAD"), cancellable = true)
   private void fluxvisuals$aspectRatio(float fovDegrees, CallbackInfoReturnable<Matrix4f> cir) {
      float delta = AspectRation.getAspectRation();
      if (delta == 0.0F || MinecraftClient.getInstance() == null) {
         return;
      }
      var window = MinecraftClient.getInstance().getWindow();
      if (window == null || window.getFramebufferHeight() <= 0) {
         return;
      }
      float aspect = (float) window.getFramebufferWidth() / (float) window.getFramebufferHeight() + delta;
      if (!Float.isFinite(aspect) || aspect <= 0.0F) {
         return;
      }
      cir.setReturnValue(new Matrix4f().perspective(
            fovDegrees * ((float) Math.PI / 180.0F), aspect, 0.05F, this.getFarPlaneDistance()));
   }

   /** Руки/предметы используют отдельную проекцию — отдаём им ванильный FOV и Aspect Ratio. */
   @WrapOperation(
         method = "renderWorld",
         at = @At(value = "INVOKE",
               target = "Lnet/minecraft/client/render/ProjectionMatrix3;set(IIF)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;")
   )
   private GpuBufferSlice fluxvisuals$aspectRatioHands(ProjectionMatrix3 instance, int width, int height,
         float fov, Operation<GpuBufferSlice> original) {
      if (Float.isFinite(handFov)) {
         fov = handFov;
      }
      float target = AspectRation.getTargetAspect();
      if (target > 0.0F && height > 0) {
         width = Math.max(1, Math.round(height * target));
      }
      return original.call(instance, width, height, fov);
   }
}
