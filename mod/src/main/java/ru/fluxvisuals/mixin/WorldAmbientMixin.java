package ru.fluxvisuals.mixin;

import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.fluxvisuals.module.impl.visuals.Ambient;

@Mixin(World.class)
public abstract class WorldAmbientMixin {
    @Inject(method = "getTimeOfDay", at = @At("HEAD"), cancellable = true)
    private void fluxvisuals$useConfiguredTime(CallbackInfoReturnable<Long> callback) {
        if (Ambient.isEnabled2()) {
            callback.setReturnValue(Ambient.getLongType());
        }
    }
}
