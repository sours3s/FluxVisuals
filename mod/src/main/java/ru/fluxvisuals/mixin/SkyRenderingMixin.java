package ru.fluxvisuals.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.fluxvisuals.module.impl.visuals.Ambient;

@Mixin(SkyRendering.class)
public abstract class SkyRenderingMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/client/world/ClientWorld;FLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/state/SkyRenderState;)V", at = @At("TAIL"))
    private void fluxvisuals$applyConfiguredSkyColor(ClientWorld world, float tickProgress, Camera camera,
                                                     SkyRenderState state, CallbackInfo callback) {
        if (Ambient.isEnabled5()) {
            state.skyColor = Ambient.getIntType();
        }
    }
}
