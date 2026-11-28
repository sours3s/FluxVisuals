package ru.fluxvisuals.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.fluxvisuals.module.impl.visuals.Ambient;
import ru.fluxvisuals.util.render.ColorUtils;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @Inject(
          method = "getFogColor(Lnet/minecraft/client/render/Camera;FLnet/minecraft/client/world/ClientWorld;IF)Lorg/joml/Vector4f;",
          at = @At("RETURN"),
          cancellable = true
    )
    private void fluxvisuals$applyConfiguredFogColor(Camera camera, float tickProgress, ClientWorld world,
                                                     int viewDistance, float skyDarkness,
                                                     CallbackInfoReturnable<Vector4f> callback) {
        if (Ambient.isEnabled4()) {
            float[] color = ColorUtils.toNormalizedRgba(Ambient.getIntType2());
            callback.setReturnValue(new Vector4f(color[0], color[1], color[2], 1.0F));
        }
    }
}
