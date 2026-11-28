package ru.fluxvisuals.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.fluxvisuals.client.FluxVisualsClient;
import ru.fluxvisuals.module.impl.visuals.ItemPhysics;

/**
 * Убирает только покачивание и вращение вокруг Y. Ориентацию «лежит на земле»
 * и высоту задаёт ванильный ground-трансформ модели: лишний подъём по Y и
 * поворот на 90° заставляли предмет стоять и парить над землёй.
 */
@Environment(EnvType.CLIENT)
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererPhysicsMixin {
   private static ItemPhysics fluxvisuals$itemPhysics() {
      return FluxVisualsClient.get != null && FluxVisualsClient.get.manager != null
         ? FluxVisualsClient.get.manager.get(ItemPhysics.class)
         : null;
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
