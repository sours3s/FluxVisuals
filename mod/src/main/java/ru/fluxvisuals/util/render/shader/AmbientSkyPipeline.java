package ru.fluxvisuals.util.render.shader;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import java.awt.Color;
import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

/**
 * Рендер шейдерного неба Ambient через его собственные ассеты
 * {@code ambient_sky.vert/frag} и {@code ambient_sky_composite.frag}.
 *
 * Дорогая процедурная часть рисуется в офскрин 1/3 разрешения, затем одним
 * дешёвым blit переносится в кадр. Итоговый blit использует EQUAL_DEPTH_TEST и
 * z = 1.0, поэтому рисует только там, гдеdepth кадра ещё не записан (небо).
 */
public final class AmbientSkyPipeline {
   private static final Identifier SKY_SHADER = Identifier.of("fluxvisuals", "shaders/ambient/ambient_sky");
   private static final Identifier SKY_COMPOSITE = Identifier.of("fluxvisuals", "shaders/ambient/ambient_sky_opaque");
   private static final int BUFFER_SIZE = 7 * 4 * Float.BYTES;
   private static final BlendFunction OPAQUE_BLEND = new BlendFunction(SourceFactor.ONE, DestFactor.ZERO);

   private static final RenderPipeline SKY_PIPELINE = RenderPipeline.builder()
         .withLocation(Identifier.of("fluxvisuals", "pipeline/ambient_sky"))
         .withVertexShader(SKY_SHADER)
         .withFragmentShader(SKY_SHADER)
         .withUniform("AmbientSkyData", UniformType.UNIFORM_BUFFER)
         .withSampler("DepthSampler")
         .withVertexFormat(VertexFormats.EMPTY, DrawMode.TRIANGLES)
         .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
         .withDepthWrite(false)
         .withCull(false)
         .build();

   private static final RenderPipeline BLIT_PIPELINE = RenderPipeline.builder()
         .withLocation(Identifier.of("fluxvisuals", "pipeline/ambient_sky_blit"))
         .withVertexShader(ResourceProvider.getShaderIdentifier("shader_fog_blit"))
         .withFragmentShader(SKY_COMPOSITE)
         .withSampler("SkySampler")
         .withBlend(OPAQUE_BLEND)
         .withDepthTestFunction(DepthTestFunction.EQUAL_DEPTH_TEST)
         .withDepthWrite(false)
         .withCull(false)
         .withVertexFormat(VertexFormats.EMPTY, DrawMode.TRIANGLES)
         .build();

   private GpuBuffer uniformBuffer;
   private GpuBuffer dummyVertexBuffer;
   private ByteBuffer dataBuffer;
   private GpuTexture skyTexture;
   private GpuTextureView skyTextureView;
   private int skyWidth;
   private int skyHeight;
   private boolean initialized;

   public void render(GpuTextureView target, GpuTextureView depthTarget, Quaternionfc cameraRotation,
                      int w, int h, float time, int mode, Color color, float intensity, float fov) {
      if (target == null || w <= 0 || h <= 0 || cameraRotation == null) {
         return;
      }
      int renderW = ShaderFogQuality.internalSize(w);
      int renderH = ShaderFogQuality.internalSize(h);

      ensureInitialized();
      ensureSkyTarget(renderW, renderH);
      prepareUniformData(renderW, renderH, cameraRotation, time, mode, color, intensity, fov);

      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
      uploadUniform(encoder);

      GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
      try (RenderPass renderPass = encoder.createRenderPass(
            () -> "fluxvisuals:ambient_sky", skyTextureView, OptionalInt.empty())) {
         renderPass.setPipeline(SKY_PIPELINE);
         renderPass.setVertexBuffer(0, dummyVertexBuffer);
         renderPass.setUniform("AmbientSkyData", uniformBuffer);
         if (depthTarget != null) {
            renderPass.bindTexture("DepthSampler", depthTarget, sampler);
         }
         renderPass.draw(0, 6);
      }

      GpuSampler linear = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
      try (RenderPass blitPass = encoder.createRenderPass(
            () -> "fluxvisuals:ambient_sky_blit", target, OptionalInt.empty(), depthTarget, OptionalDouble.empty())) {
         blitPass.setPipeline(BLIT_PIPELINE);
         blitPass.setVertexBuffer(0, dummyVertexBuffer);
         blitPass.bindTexture("SkySampler", skyTextureView, linear);
         blitPass.draw(0, 6);
      }
   }

   private void ensureInitialized() {
      if (initialized) {
         return;
      }
      dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);
      ByteBuffer dummyData = MemoryUtil.memAlloc(4);
      try {
         dummyData.putInt(0).flip();
         dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
               () -> "fluxvisuals:ambient_sky_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummyData);
      } finally {
         MemoryUtil.memFree(dummyData);
      }
      initialized = true;
   }

   private void ensureSkyTarget(int width, int height) {
      if (skyTexture != null && skyWidth == width && skyHeight == height) {
         return;
      }
      closeSkyTarget();
      skyTexture = RenderSystem.getDevice().createTexture(
            () -> "fluxvisuals:ambient_sky_texture",
            GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
            TextureFormat.RGBA8, width, height, 1, 1
      );
      skyTextureView = RenderSystem.getDevice().createTextureView(skyTexture);
      skyWidth = width;
      skyHeight = height;
   }

   private void prepareUniformData(int w, int h, Quaternionfc rotation, float time, int mode,
                                   Color color, float intensity, float fov) {
      Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F).rotate(rotation);
      Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(rotation);
      Vector3f forward = new Vector3f(0.0F, 0.0F, -1.0F).rotate(rotation);

      dataBuffer.clear();
      dataBuffer.putFloat(w).putFloat(h).putFloat(time).putFloat(mode);
      dataBuffer.putFloat(color.getRed() / 255.0F).putFloat(color.getGreen() / 255.0F)
            .putFloat(color.getBlue() / 255.0F).putFloat(1.0F);
      dataBuffer.putFloat(color.getRed() / 255.0F).putFloat(color.getGreen() / 255.0F)
            .putFloat(color.getBlue() / 255.0F).putFloat(1.0F);
      dataBuffer.putFloat(0.0F).putFloat(intensity)
            .putFloat((float) Math.tan(Math.toRadians(fov) * 0.5)).putFloat(0.0F);
      putVector(dataBuffer, right);
      putVector(dataBuffer, up);
      putVector(dataBuffer, forward);
      dataBuffer.flip();
   }

   private static void putVector(ByteBuffer buffer, Vector3f vector) {
      buffer.putFloat(vector.x).putFloat(vector.y).putFloat(vector.z).putFloat(0.0F);
   }

   private void uploadUniform(CommandEncoder encoder) {
      int size = dataBuffer.remaining();
      if (uniformBuffer == null || uniformBuffer.size() < size) {
         if (uniformBuffer != null) {
            uniformBuffer.close();
         }
         uniformBuffer = RenderSystem.getDevice().createBuffer(
               () -> "fluxvisuals:ambient_sky_uniform", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, size);
      }
      encoder.writeToBuffer(uniformBuffer.slice(), dataBuffer);
   }

   private void closeSkyTarget() {
      if (skyTextureView != null) {
         skyTextureView.close();
         skyTextureView = null;
      }
      if (skyTexture != null) {
         skyTexture.close();
         skyTexture = null;
      }
      skyWidth = 0;
      skyHeight = 0;
   }

   public void close() {
      closeSkyTarget();
      if (uniformBuffer != null) {
         uniformBuffer.close();
         uniformBuffer = null;
      }
      if (dummyVertexBuffer != null) {
         dummyVertexBuffer.close();
         dummyVertexBuffer = null;
      }
      if (dataBuffer != null) {
         MemoryUtil.memFree(dataBuffer);
         dataBuffer = null;
      }
      initialized = false;
   }
}
