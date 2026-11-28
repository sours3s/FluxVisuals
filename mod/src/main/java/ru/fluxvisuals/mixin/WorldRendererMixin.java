package ru.fluxvisuals.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.FrameGraphBuilder;
import net.minecraft.client.render.FramePass;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.fluxvisuals.client.FluxVisualsClient;
import ru.fluxvisuals.event.EventManager;
import ru.fluxvisuals.event.render.EventRender3D;
import ru.fluxvisuals.event.render.WorldRenderEvent;
import ru.fluxvisuals.module.impl.visuals.Ambient;
import ru.fluxvisuals.module.impl.visuals.killeffect.KillEffectScanRenderer;
import ru.fluxvisuals.util.render.backends.gl.GlState;
import ru.fluxvisuals.util.render.capture.EntityFramebufferCaptureManager;

@Environment(EnvType.CLIENT)
@Mixin({ WorldRenderer.class })
public class WorldRendererMixin {
   @Shadow @Final private DefaultFramebufferSet framebufferSet;

   @Inject(method = { "render" }, at = { @At("HEAD") })
   private void beginEntityCapture(
         ObjectAllocator allocator,
         RenderTickCounter tickCounter,
         boolean renderBlockOutline,
         Camera camera,
         Matrix4f positionMatrix,
         Matrix4f basicProjectionMatrix,
         Matrix4f projectionMatrix,
         GpuBufferSlice fog,
         Vector4f fogColor,
         boolean shouldRenderSky,
         CallbackInfo ci) {
      EntityFramebufferCaptureManager.getInstance().beginFrame((WorldRenderer) (Object) this, tickCounter, camera);
   }

   @Inject(method = { "render" }, at = { @At("RETURN") })
   private void publishWorldRenderEvent(
         ObjectAllocator allocator,
         RenderTickCounter tickCounter,
         boolean renderBlockOutline,
         Camera camera,
         Matrix4f positionMatrix,
         Matrix4f basicProjectionMatrix,
         Matrix4f projectionMatrix,
         GpuBufferSlice fog,
         Vector4f fogColor,
         boolean shouldRenderSky,
         CallbackInfo ci) {
      MatrixStack stack = new MatrixStack();
      Matrix4f basePositionMatrix = new Matrix4f(positionMatrix);
      stack.multiplyPositionMatrix(new Matrix4f(basePositionMatrix));
      EventManager.call(new EventRender3D(stack, tickCounter.getTickProgress(true)));
      EntityFramebufferCaptureManager.getInstance().endFrame();
      MinecraftClient client = MinecraftClient.getInstance();
      if (client != null) {
         GameRenderer gameRenderer = client.gameRenderer;
         if (gameRenderer != null && camera != null) {
            GlState.Snapshot snapshot = GlState.push();
            ru.fluxvisuals.util.render.world.WorldRenderer worldRenderer = null;

            try {
               worldRenderer = ru.fluxvisuals.util.render.world.WorldRenderer.begin(client, tickCounter, camera,
                     positionMatrix, projectionMatrix);
               float frameDepth = worldRenderer.tickDelta();

               try {
                  EventManager.call(new WorldRenderEvent(client, gameRenderer, worldRenderer, frameDepth));
               } finally {
                  if (worldRenderer != null) {
                     try {
                        worldRenderer.flush();
                     } finally {
                        worldRenderer.close();
                     }
                  }
               }
            } finally {
               GlState.pop(snapshot);
            }
            KillEffectScanRenderer.renderDistortion(client.getFramebuffer(), positionMatrix, projectionMatrix, camera);
         }
      }
   }

   @Unique
   private static Ambient getAmbient() {
      if (FluxVisualsClient.get == null || FluxVisualsClient.get.manager == null) {
         return null;
      }
      return FluxVisualsClient.get.manager.get(Ambient.class);
   }

   @Unique
   private void fluxvisuals$renderAmbientSky(FrameGraphBuilder frameGraphBuilder, GpuBufferSlice fogBuffer,
                                             String passName, Ambient ambient) {
      FramePass framePass = frameGraphBuilder.createPass(passName);
      this.framebufferSet.mainFramebuffer = framePass.transfer(this.framebufferSet.mainFramebuffer);
      framePass.setRenderer(() -> {
         RenderSystem.setShaderFog(fogBuffer);
         ambient.renderShader();
      });
   }

   @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
   private void fluxvisuals$onRenderSky(FrameGraphBuilder frameGraphBuilder, Camera camera, GpuBufferSlice fogBuffer, CallbackInfo ci) {
      Ambient ambient = getAmbient();
      if (ambient == null || !ambient.isShaderMode()) {
         return;
      }
      String passName = ambient.shaderFogSelected() ? "ambient_shader_fog_sky" : "ambient_sky";
      fluxvisuals$renderAmbientSky(frameGraphBuilder, fogBuffer, passName, ambient);
      ci.cancel();
   }

   @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
   private void fluxvisuals$onRenderClouds(FrameGraphBuilder frameGraphBuilder, CloudRenderMode mode, Vec3d cameraPos, long l, float f, int i, float g, CallbackInfo ci) {
      Ambient ambient = getAmbient();
      if (ambient != null && ambient.isShaderMode()) {
         ci.cancel();
      }
   }
}
