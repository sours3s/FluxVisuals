package ru.fluxvisuals.render.handglow;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryStack;
import ru.fluxvisuals.module.impl.visuals.HandGlow;

/** Blade hand shader stack with the SystemDLC two-colour gradient composite. */
public final class HandGlowRenderer {
   private static final HandGlowRenderer INSTANCE = new HandGlowRenderer();
   private static final int MAX_BLUR_LEVELS = 4;
   private static final BlendFunction REPLACE = new BlendFunction(
         com.mojang.blaze3d.platform.SourceFactor.ONE, com.mojang.blaze3d.platform.DestFactor.ZERO,
         com.mojang.blaze3d.platform.SourceFactor.ONE, com.mojang.blaze3d.platform.DestFactor.ZERO);

   private static final int MASK_SIZE = new Std140SizeCalculator().putVec2().putVec2().get();
   private static final int FILL_SIZE = new Std140SizeCalculator().putVec4().putVec4().get();
   private static final int GLASS_SIZE = new Std140SizeCalculator().putVec4().putFloat().get();
   private static final int OUTLINE_SIZE = new Std140SizeCalculator().putVec4().putFloat().get();
   private static final int HALO_SIZE = new Std140SizeCalculator().putVec4().putFloat().get();
   private static final int TRAIL_SIZE = new Std140SizeCalculator().putVec4().putVec4().get();
   private static final int GLOW_SIZE = new Std140SizeCalculator().putVec4().putVec4().putVec4().putVec4().putVec4().get();

   private static final RenderPipeline MASK_PIPELINE = pipeline(
         "handglow_mask", "post/hand_mask", REPLACE, "HandMaskUniforms",
         "BeforeTexture", "AfterTexture", "BeforeDepth", "AfterDepth");
   private static final RenderPipeline MASK_SMOOTH_PIPELINE = pipeline(
         "handglow_mask_smooth", "post/hand_mask_smooth", REPLACE, "HandMaskUniforms", "RawMask");
   private static final RenderPipeline BLUR_DOWN_PIPELINE = pipeline(
         "handglow_blur_down", "post/hand_blur_down", REPLACE, "HandBlurUniforms", "CurrentInput");
   private static final RenderPipeline BLUR_UP_PIPELINE = pipeline(
         "handglow_blur_up", "post/hand_blur_up", REPLACE, "HandBlurUniforms", "CurrentInput");
   private static final RenderPipeline FILL_PIPELINE = pipeline(
         "handglow_fill", "post/hand_fill", BlendFunction.TRANSLUCENT, "HandFillUniforms", "MaskSampler");
   private static final RenderPipeline PLASMA_PIPELINE = pipeline(
         "handglow_plasma", "post/hand_plasma", BlendFunction.TRANSLUCENT, "HandFillUniforms", "MaskSampler");
   private static final RenderPipeline GLASS_PIPELINE = pipeline(
         "handglow_glass", "post/hand_glass", BlendFunction.TRANSLUCENT, "HandGlassUniforms",
         "SceneSampler", "MaskSampler");
   private static final RenderPipeline OUTLINE_PIPELINE = pipeline(
         "handglow_outline", "post/hand_outline", BlendFunction.TRANSLUCENT, "HandOutlineUniforms", "MaskSampler");
   private static final RenderPipeline HALO_PIPELINE = pipeline(
         "handglow_halo", "post/hand_halo", BlendFunction.LIGHTNING, "HandHaloUniforms",
         "BlurredSampler", "MaskSampler");
   private static final RenderPipeline TRAIL_PIPELINE = pipeline(
         "handglow_trail", "post/hand_trail", REPLACE, "HandTrailUniforms",
         "PrevSampler", "InjectSampler");
   private static final RenderPipeline GLOW_PIPELINE = pipeline(
         "handglow_glow", "post/hand_glow", BlendFunction.LIGHTNING, "HandGlowUniforms",
         "BlurSampler", "MaskSampler");

   private GpuBuffer maskUniforms;
   private GpuBuffer fillUniforms;
   private GpuBuffer glassUniforms;
   private GpuBuffer outlineUniforms;
   private GpuBuffer haloUniforms;
   private GpuBuffer trailUniforms;
   private GpuBuffer glowUniforms;
   private GpuBuffer blurUniforms;
   private GpuBuffer dummyVertexBuffer;

   private Target beforeColor;
   private Target beforeDepth;
   private Target afterColor;
   private Target afterDepth;
   private Target maskRaw;
   private Target mask;
   private Target trailA;
   private Target trailB;
   private final List<Target> blurMips = new ArrayList<>();
   private boolean trailUsesA;
   private boolean flameHistoryActive;
   private boolean initialized;

   private HandGlowRenderer() {
   }

   public static HandGlowRenderer getInstance() {
      return INSTANCE;
   }

   private static RenderPipeline pipeline(String name, String fragment, BlendFunction blend,
         String uniform, String... samplers) {
      RenderPipeline.Builder builder = RenderPipeline.builder()
            .withLocation(Identifier.of("fluxvisuals", "pipeline/" + name))
            .withVertexShader(Identifier.of("fluxvisuals", "core/framebuffer_blit"))
            .withFragmentShader(Identifier.of("fluxvisuals", fragment))
            .withVertexFormat(VertexFormats.EMPTY, DrawMode.TRIANGLES)
            .withBlend(blend)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false);
      if (uniform != null) {
         builder.withUniform(uniform, UniformType.UNIFORM_BUFFER);
      }
      for (String sampler : samplers) {
         builder.withSampler(sampler);
      }
      return builder.build();
   }

   private void ensureInitialized() {
      if (initialized) {
         return;
      }

      dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
            () -> "fluxvisuals:handglow_dummy_vertex", GpuBuffer.USAGE_VERTEX, 4);
      maskUniforms = createUbo("mask", MASK_SIZE);
      fillUniforms = createUbo("fill", FILL_SIZE);
      glassUniforms = createUbo("glass", GLASS_SIZE);
      outlineUniforms = createUbo("outline", OUTLINE_SIZE);
      haloUniforms = createUbo("halo", HALO_SIZE);
      trailUniforms = createUbo("trail", TRAIL_SIZE);
      glowUniforms = createUbo("glow", GLOW_SIZE);
      blurUniforms = createUbo("blur", 16);
      initialized = true;
   }

   private static GpuBuffer createUbo(String name, int size) {
      return RenderSystem.getDevice().createBuffer(
            () -> "fluxvisuals:handglow_" + name,
            GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
            size);
   }

   /** Capture, draw the vanilla hands, then composite the donor effects. */
   public void render(Runnable handDraw) {
      HandGlow feature = HandGlow.getInstance();
      MinecraftClient mc = MinecraftClient.getInstance();
      Framebuffer fb = mc.getFramebuffer();
      if (feature == null || !valid(fb)) {
         handDraw.run();
         return;
      }

      ensureInitialized();
      int width = fb.textureWidth;
      int height = fb.textureHeight;
      ensureTargets(width, height, fb);
      if (!resourcesReady()) {
         handDraw.run();
         return;
      }

      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
      encoder.copyTextureToTexture(fb.getColorAttachment(), beforeColor.texture,
            0, 0, 0, 0, 0, width, height);
      if (fb.getDepthAttachment() != null) {
         encoder.copyTextureToTexture(fb.getDepthAttachment(), beforeDepth.texture,
               0, 0, 0, 0, 0, width, height);
      }

      handDraw.run();

      encoder = RenderSystem.getDevice().createCommandEncoder();
      encoder.copyTextureToTexture(fb.getColorAttachment(), afterColor.texture,
            0, 0, 0, 0, 0, width, height);
      if (fb.getDepthAttachment() != null) {
         encoder.copyTextureToTexture(fb.getDepthAttachment(), afterDepth.texture,
               0, 0, 0, 0, 0, width, height);
      }

      GpuSampler sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
      GpuSampler depthSampler = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);

      writeUniform(maskUniforms, MASK_SIZE, builder -> {
         boolean[] sides = HandGlow.glowSides();
         builder.putVec2(1.0F / width, 1.0F / height)
               .putVec2(sides[0] ? 1.0F : 0.0F, sides[1] ? 1.0F : 0.0F);
      });

      runPass("fluxvisuals:handglow_mask", MASK_PIPELINE, maskRaw.view, OptionalInt.of(0), pass -> {
         pass.bindTexture("BeforeTexture", beforeColor.view, sampler);
         pass.bindTexture("AfterTexture", afterColor.view, sampler);
         pass.bindTexture("BeforeDepth", beforeDepth.view, depthSampler);
         pass.bindTexture("AfterDepth", afterDepth.view, depthSampler);
         pass.setUniform("HandMaskUniforms", maskUniforms);
      });
      runPass("fluxvisuals:handglow_mask_smooth", MASK_SMOOTH_PIPELINE, mask.view, OptionalInt.of(0), pass -> {
         pass.bindTexture("RawMask", maskRaw.view, sampler);
         pass.setUniform("HandMaskUniforms", maskUniforms);
      });

      if (feature.hasFill()) {
         if (feature.hasGlass()) {
            GpuTextureView scene = beforeColor.view;
            float glassRadius = feature.glassBlur.get();
            if (glassRadius > 0.001F) {
               scene = blurTexture(beforeColor.view, width, height, glassRadius, 1.0F, 1.0F, sampler);
            }
            writeUniform(glassUniforms, GLASS_SIZE, builder -> {
               int color = feature.resolvedColor();
               builder.putVec4(channel(color, 16), channel(color, 8), channel(color, 0), feature.fillOpacity.get())
                     .putFloat(feature.mirror.get() ? 1.0F : 0.0F);
            });
            GpuTextureView finalScene = scene;
            runPass("fluxvisuals:handglow_glass", GLASS_PIPELINE, fb.getColorAttachmentView(),
                  OptionalInt.empty(), pass -> {
                     pass.bindTexture("SceneSampler", finalScene, sampler);
                     pass.bindTexture("MaskSampler", mask.view, sampler);
                     pass.setUniform("HandGlassUniforms", glassUniforms);
                  });
         } else {
            writeUniform(fillUniforms, FILL_SIZE, builder -> {
               int color = feature.resolvedColor();
               builder.putVec4(channel(color, 16), channel(color, 8), channel(color, 0), feature.fillOpacity.get())
                     .putVec4(time() * feature.plasmaSpeed.get(), 0.0F, 0.0F, 0.0F);
            });
            runPass("fluxvisuals:handglow_fill",
                  feature.hasPlasma() ? PLASMA_PIPELINE : FILL_PIPELINE,
                  fb.getColorAttachmentView(), OptionalInt.empty(), pass -> {
                     pass.bindTexture("MaskSampler", mask.view, sampler);
                     pass.setUniform("HandFillUniforms", fillUniforms);
                  });
         }
      }

      if (feature.hasOutline()) {
         writeUniform(outlineUniforms, OUTLINE_SIZE, builder -> {
            int color = feature.resolvedColor();
            builder.putVec4(channel(color, 16), channel(color, 8), channel(color, 0), 1.0F)
                  .putFloat(feature.outlineThickness.get());
         });
         runPass("fluxvisuals:handglow_outline", OUTLINE_PIPELINE, fb.getColorAttachmentView(),
               OptionalInt.empty(), pass -> {
                  pass.bindTexture("MaskSampler", mask.view, sampler);
                  pass.setUniform("HandOutlineUniforms", outlineUniforms);
               });
      }

      if (feature.hasGlow()) {
         GpuTextureView blurred = blurTexture(mask.view, width, height,
               feature.glowRadius.get(), 1.12F, 1.04F, sampler);

         if (feature.hasFlame()) {
            GpuTextureView flame = renderTrail(blurred, sampler);
            writeGlowUniforms(feature, true);
            runPass("fluxvisuals:handglow_glow", GLOW_PIPELINE, fb.getColorAttachmentView(),
                  OptionalInt.empty(), pass -> {
                     pass.bindTexture("BlurSampler", flame, sampler);
                     pass.bindTexture("MaskSampler", mask.view, sampler);
                     pass.setUniform("HandGlowUniforms", glowUniforms);
                  });
            flameHistoryActive = true;
         } else if (feature.gradient.get()) {
            writeGlowUniforms(feature, false);
            runPass("fluxvisuals:handglow_glow", GLOW_PIPELINE, fb.getColorAttachmentView(),
                  OptionalInt.empty(), pass -> {
                     pass.bindTexture("BlurSampler", blurred, sampler);
                     pass.bindTexture("MaskSampler", mask.view, sampler);
                     pass.setUniform("HandGlowUniforms", glowUniforms);
                  });
            clearFlameHistoryIfNeeded();
         } else {
            writeUniform(haloUniforms, HALO_SIZE, builder -> {
               int color = feature.resolvedColor();
               builder.putVec4(channel(color, 16), channel(color, 8), channel(color, 0),
                     feature.glowStrength.get())
                     .putFloat(feature.glowRadius.get() / 12.0F);
            });
            runPass("fluxvisuals:handglow_halo", HALO_PIPELINE, fb.getColorAttachmentView(),
                  OptionalInt.empty(), pass -> {
                     pass.bindTexture("BlurredSampler", blurred, sampler);
                     pass.bindTexture("MaskSampler", mask.view, sampler);
                     pass.setUniform("HandHaloUniforms", haloUniforms);
                  });
            clearFlameHistoryIfNeeded();
         }
      } else {
         clearFlameHistoryIfNeeded();
      }
   }

   private void writeGlowUniforms(HandGlow feature, boolean flame) {
      int first = feature.resolvedColor();
      int second = feature.gradient.get() ? feature.secondColor.getRGB() : first;
      writeUniform(glowUniforms, GLOW_SIZE, builder -> builder
            .putVec4(channel(first, 16), channel(first, 8), channel(first, 0), 1.0F)
            .putVec4(channel(second, 16), channel(second, 8), channel(second, 0),
                  feature.gradient.get() ? 1.0F : 0.0F)
            .putVec4(channel(first, 16), channel(first, 8), channel(first, 0), 1.0F)
            .putVec4(feature.glowStrength.get(), feature.fillOpacity.get(), time(), flame ? 1.0F : 0.0F)
            .putVec4(feature.gradient.get() ? feature.gradientSpeed.get() : 0.0F,
                  feature.glowRadius.get() / 12.0F, 0.0F, 0.0F));
   }

   private GpuTextureView blurTexture(GpuTextureView source, int width, int height,
         float radius, float downAlpha, float upAlpha, GpuSampler sampler) {
      int levels = Math.clamp((int) Math.ceil(radius / 16.0F), 1, MAX_BLUR_LEVELS);
      float offset = Math.max(0.5F, radius / 18.0F);
      ensureMips(width, height, levels);

      GpuTextureView input = source;
      int inputWidth = width;
      int inputHeight = height;
      for (int index = 0; index < levels; index++) {
         Target destination = blurMips.get(index);
         writeBlurUniforms(inputWidth, inputHeight, offset, downAlpha);
         GpuTextureView passInput = input;
         runPass("fluxvisuals:handglow_blur_down", BLUR_DOWN_PIPELINE, destination.view,
               OptionalInt.of(0), pass -> {
                  pass.bindTexture("CurrentInput", passInput, sampler);
                  pass.setUniform("HandBlurUniforms", blurUniforms);
               });
         input = destination.view;
         inputWidth = destination.width;
         inputHeight = destination.height;
      }

      for (int index = levels - 1; index > 0; index--) {
         Target sourceMip = blurMips.get(index);
         Target destination = blurMips.get(index - 1);
         writeBlurUniforms(sourceMip.width, sourceMip.height, offset, upAlpha);
         runPass("fluxvisuals:handglow_blur_up", BLUR_UP_PIPELINE, destination.view,
               OptionalInt.of(0), pass -> {
                  pass.bindTexture("CurrentInput", sourceMip.view, sampler);
                  pass.setUniform("HandBlurUniforms", blurUniforms);
               });
      }
      return blurMips.get(0).view;
   }

   private void writeBlurUniforms(int width, int height, float offset, float alpha) {
      writeUniform(blurUniforms, 16, builder -> builder
            .putVec2(1.0F / Math.max(1, width), 1.0F / Math.max(1, height))
            .putFloat(offset)
            .putFloat(alpha));
   }

   private GpuTextureView renderTrail(GpuTextureView inject, GpuSampler sampler) {
      HandGlow feature = HandGlow.getInstance();
      Target source = trailUsesA ? trailA : trailB;
      Target destination = trailUsesA ? trailB : trailA;
      float trail = feature != null ? feature.flameTrail.get() : 1.0F;
      float speed = feature != null ? feature.flameSpeed.get() : 1.0F;

      writeUniform(trailUniforms, TRAIL_SIZE, builder -> builder
            .putVec4(1.0F / destination.width, 1.0F / destination.height, trail, speed)
            .putVec4(time(), 0.0F, 0.0F, 0.0F));
      runPass("fluxvisuals:handglow_trail", TRAIL_PIPELINE, destination.view, OptionalInt.of(0), pass -> {
         pass.bindTexture("PrevSampler", source.view, sampler);
         pass.bindTexture("InjectSampler", inject, sampler);
         pass.setUniform("HandTrailUniforms", trailUniforms);
      });

      trailUsesA = !trailUsesA;
      return destination.view;
   }

   private static void writeUniform(GpuBuffer buffer, int size, Consumer<Std140Builder> writer) {
      try (MemoryStack stack = MemoryStack.stackPush()) {
         Std140Builder builder = Std140Builder.onStack(stack, size);
         writer.accept(builder);
         RenderSystem.getDevice().createCommandEncoder()
               .writeToBuffer(buffer.slice(), builder.get());
      }
   }

   private void runPass(String label, RenderPipeline pipeline, GpuTextureView target,
         OptionalInt clearColor, Consumer<RenderPass> binder) {
      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
      try (RenderPass pass = encoder.createRenderPass(() -> label, target, clearColor)) {
         pass.setPipeline(pipeline);
         pass.setVertexBuffer(0, dummyVertexBuffer);
         RenderSystem.bindDefaultUniforms(pass);
         binder.accept(pass);
         pass.draw(0, 6);
      }
   }

   private void ensureTargets(int width, int height, Framebuffer fb) {
      if (beforeColor != null && beforeColor.width == width && beforeColor.height == height) {
         return;
      }
      cleanupTargets();

      TextureFormat depthFormat = fb.getDepthAttachment() != null
            ? fb.getDepthAttachment().getFormat()
            : TextureFormat.DEPTH32;
      beforeColor = createTarget("before_color", width, height, TextureFormat.RGBA8);
      beforeDepth = createTarget("before_depth", width, height, depthFormat);
      afterColor = createTarget("after_color", width, height, TextureFormat.RGBA8);
      afterDepth = createTarget("after_depth", width, height, depthFormat);
      maskRaw = createTarget("mask_raw", width, height, TextureFormat.RGBA8);
      mask = createTarget("mask", width, height, TextureFormat.RGBA8);
      trailA = createTarget("trail_a", width, height, TextureFormat.RGBA8);
      trailB = createTarget("trail_b", width, height, TextureFormat.RGBA8);
      clearTarget(trailA);
      clearTarget(trailB);
      trailUsesA = false;
      flameHistoryActive = false;
   }

   private void ensureMips(int width, int height, int levels) {
      int mipWidth = width;
      int mipHeight = height;
      for (int index = 0; index < levels; index++) {
         mipWidth = Math.max(1, mipWidth / 2);
         mipHeight = Math.max(1, mipHeight / 2);
         while (blurMips.size() <= index) {
            blurMips.add(null);
         }
         Target current = blurMips.get(index);
         if (current == null || current.width != mipWidth || current.height != mipHeight) {
            closeTarget(current);
            blurMips.set(index, createTarget("blur_mip_" + index, mipWidth, mipHeight, TextureFormat.RGBA8));
         }
      }
   }

   private static Target createTarget(String name, int width, int height, TextureFormat format) {
      GpuTexture texture = RenderSystem.getDevice().createTexture(
            () -> "fluxvisuals:handglow_" + name,
            GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
            format, width, height, 1, 1);
      return new Target(texture, RenderSystem.getDevice().createTextureView(texture), width, height);
   }

   private void clearTarget(Target target) {
      if (target == null) {
         return;
      }
      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
      try (RenderPass ignored = encoder.createRenderPass(
            () -> "fluxvisuals:handglow_clear", target.view, OptionalInt.of(0))) {
      }
   }

   private void clearFlameHistoryIfNeeded() {
      if (flameHistoryActive) {
         clearHistory();
      }
   }

   public void clearHistory() {
      flameHistoryActive = false;
      trailUsesA = false;
      clearTarget(trailA);
      clearTarget(trailB);
   }

   /** Drop mid-frame state; GPU resources stay alive for a quick re-enable. */
   public void reset() {
      clearHistory();
   }

   private boolean resourcesReady() {
      return ready(beforeColor) && ready(beforeDepth) && ready(afterColor) && ready(afterDepth)
            && ready(maskRaw) && ready(mask) && ready(trailA) && ready(trailB);
   }

   private static boolean ready(Target target) {
      return target != null && target.texture != null && target.view != null;
   }

   private static boolean valid(Framebuffer fb) {
      return fb != null && fb.getColorAttachment() != null && fb.getColorAttachmentView() != null
            && fb.textureWidth > 0 && fb.textureHeight > 0;
   }

   private static float channel(int color, int shift) {
      return ((color >> shift) & 0xFF) / 255.0F;
   }

   private static float time() {
      return (System.nanoTime() / 1_000_000L % 100_000L) / 1000.0F;
   }

   private void cleanupTargets() {
      closeTarget(beforeColor);
      closeTarget(beforeDepth);
      closeTarget(afterColor);
      closeTarget(afterDepth);
      closeTarget(maskRaw);
      closeTarget(mask);
      closeTarget(trailA);
      closeTarget(trailB);
      beforeColor = null;
      beforeDepth = null;
      afterColor = null;
      afterDepth = null;
      maskRaw = null;
      mask = null;
      trailA = null;
      trailB = null;
      for (Target mip : blurMips) {
         closeTarget(mip);
      }
      blurMips.clear();
      flameHistoryActive = false;
   }

   private static void closeTarget(Target target) {
      if (target == null) {
         return;
      }
      if (target.view != null) {
         target.view.close();
      }
      if (target.texture != null) {
         target.texture.close();
      }
   }

   public void close() {
      cleanupTargets();
      if (maskUniforms != null) maskUniforms.close();
      if (fillUniforms != null) fillUniforms.close();
      if (glassUniforms != null) glassUniforms.close();
      if (outlineUniforms != null) outlineUniforms.close();
      if (haloUniforms != null) haloUniforms.close();
      if (trailUniforms != null) trailUniforms.close();
      if (glowUniforms != null) glowUniforms.close();
      if (blurUniforms != null) blurUniforms.close();
      if (dummyVertexBuffer != null) dummyVertexBuffer.close();
      maskUniforms = null;
      fillUniforms = null;
      glassUniforms = null;
      outlineUniforms = null;
      haloUniforms = null;
      trailUniforms = null;
      glowUniforms = null;
      blurUniforms = null;
      dummyVertexBuffer = null;
      initialized = false;
   }

   private static final class Target {
      private final GpuTexture texture;
      private final GpuTextureView view;
      private final int width;
      private final int height;

      private Target(GpuTexture texture, GpuTextureView view, int width, int height) {
         this.texture = texture;
         this.view = view;
         this.width = width;
         this.height = height;
      }
   }
}
