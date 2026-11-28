package ru.fluxvisuals.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.fluxvisuals.event.EventManager;
import ru.fluxvisuals.event.player.EventRotation;
import ru.fluxvisuals.event.render.CameraPositionEvent;

@Environment(EnvType.CLIENT)
@Mixin({Camera.class})
public abstract class CameraMixin {
   @Unique
   private EventRotation fluxvisuals$rotationEvent;
   @Unique
   private float fluxvisuals$originalYaw;
   @Unique
   private float fluxvisuals$originalPitch;

   @Shadow
   protected abstract void setRotation(float var1, float var2);

   @Shadow
   public abstract Vec3d getCameraPos();

   @Inject(
      method = {"update"},
      at = {@At("HEAD")}
   )
   private void onUpdateHead(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
      if (focusedEntity != null) {
         this.fluxvisuals$originalYaw = focusedEntity.getYaw(tickProgress);
         this.fluxvisuals$originalPitch = focusedEntity.getPitch(tickProgress);
         this.fluxvisuals$rotationEvent = new EventRotation(this.fluxvisuals$originalYaw, this.fluxvisuals$originalPitch, tickProgress);
         EventManager.call(this.fluxvisuals$rotationEvent);
      } else {
         this.fluxvisuals$rotationEvent = null;
      }
   }

   @Redirect(
      method = {"update"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"
      )
   )
   private void redirectSetRotation(Camera instance, float yaw, float pitch) {
      if (this.fluxvisuals$rotationEvent == null
         || this.fluxvisuals$rotationEvent.getYaw() == this.fluxvisuals$originalYaw
         && this.fluxvisuals$rotationEvent.getPitch() == this.fluxvisuals$originalPitch) {
         this.setRotation(yaw, pitch);
      } else {
         this.setRotation(this.fluxvisuals$rotationEvent.getYaw(), this.fluxvisuals$rotationEvent.getPitch());
      }
   }

   @Inject(
      method = {"update"},
      at = {@At("RETURN")}
   )
   private void onUpdateReturn(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
      CameraPositionEvent positionEvent = new CameraPositionEvent(this.getCameraPos(), tickProgress);
      EventManager.call(positionEvent);
      Vec3d position = positionEvent.getPosition();
      if (position != null) {
         ((CameraAccessor)this).invokeSetPos(position.x, position.y, position.z);
      }
      this.fluxvisuals$rotationEvent = null;
   }
}
