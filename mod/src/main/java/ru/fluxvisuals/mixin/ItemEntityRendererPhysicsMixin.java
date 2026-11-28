package ru.fluxvisuals.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.fluxvisuals.client.FluxVisualsClient;
import ru.fluxvisuals.module.impl.visuals.ItemPhysics;

/**
 * Убирает ванильное вращение и покачивание предмета и кладёт его плоско на землю,
 * пока включён Item Physics. Плоское положение задаётся один раз за рендер сущности,
 * до того как 1.21.11 начнёт собирать грани предмета через ItemRenderState.render.
 */
@Environment(EnvType.CLIENT)
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererPhysicsMixin {
   private static ItemPhysics fluxvisuals$itemPhysics() {
      return FluxVisualsClient.get != null && FluxVisualsClient.get.manager != null
         ? FluxVisualsClient.get.manager.get(ItemPhysics.class)
         : null;
   }

   @Inject(
      require = 0,
      method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;translate(FFF)V", ordinal = 0)
   )
   private void fluxvisuals$itemPhysicsGroundTransform(
      ItemEntityRenderState state,
      MatrixStack matrices,
      OrderedRenderCommandQueue queue,
      CameraRenderState cameraState,
      CallbackInfo ci
   ) {
      ItemPhysics module = fluxvisuals$itemPhysics();
      if (module != null && module.enable) {
         matrices.translate(0.0F, 0.47F, 0.0F);
         matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F));
      }
   }

   @Redirect(
      require = 0,
      method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/MathHelper;sin(D)F")
   )
   private float fluxvisuals$itemPhysicsNoBob(double value) {
      ItemPhysics module = fluxvisuals$itemPhysics();
      return module != null && module.enable ? -1.0F : MathHelper.sin(value);
   }

   @Redirect(
      require = 0,
      method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;multiply(Lorg/joml/Quaternionfc;)V")
   )
   private void fluxvisuals$itemPhysicsRotation(MatrixStack instance, Quaternionfc quaternion) {
      ItemPhysics module = fluxvisuals$itemPhysics();
      if (module == null || !module.enable) {
         instance.multiply(quaternion);
      }
   }
}
