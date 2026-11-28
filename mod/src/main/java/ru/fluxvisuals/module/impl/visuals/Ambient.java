package ru.fluxvisuals.module.impl.visuals;

import com.mojang.blaze3d.textures.GpuTextureView;
import java.awt.Color;
import java.util.Arrays;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.lifecycle.ClientTickEvent;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.Setting;
import ru.fluxvisuals.module.api.setting.impl.BooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.ColorSetting;
import ru.fluxvisuals.module.api.setting.impl.HueSetting;
import ru.fluxvisuals.module.api.setting.impl.ModeSetting;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;
import ru.fluxvisuals.util.render.shader.AmbientSkyPipeline;
import ru.fluxvisuals.util.render.shader.ClientPipelines;
import ru.fluxvisuals.util.render.shader.ShaderFogMode;
import ru.fluxvisuals.util.render.shader.ShaderFogPipeline;

@IModule(
      name = "Ambient",
      description = "Настройка окружения",
      category = Category.Visuals,
      bind = -1
)
@Environment(EnvType.CLIENT)
public final class Ambient extends Module {
    private static final String SHADER = "Shader";
    private static final String DEFAULT = "Default";
    private static final String COLOR = "Color";
    private static final String FOG_PREFIX = "Fog ";
    private static final double TIME_LERP = 0.15;
    private static final String[] SKY_SHADERS = {
          "Water", "Silk", "Aurora", "Nebula", "Milky Veil", "Plasma", "Frost", "Ember", "Pulse", "Sky Stripes",
          "Fog Caustic", "Fog Drain", "Fog Nebula", "Fog Plasma", "Fog Bloom"
    };
    private static final int[] SKY_COLORS = {
          -11108117, -1543135, -9279489, -46001, -13218, -10582785, -2732032
    };
    private static final int[] FOG_COLORS = {
          -4270357, -1543135, -9279489, -46001, -13218, -10582785, -2732032
    };

    private static volatile Ambient instance;

    public final ModeSetting skyMode = new ModeSetting("Sky mode", DEFAULT, DEFAULT, COLOR, SHADER);
    public final ColorSetting skyColor = new ColorSetting("Sky color", color(SKY_COLORS[0]),
          () -> !DEFAULT.equals(this.skyMode.get()));
    public final ModeSetting skyShader = new ModeSetting("Sky shader", SKY_SHADERS[0], SKY_SHADERS);
    public final SliderSetting skyIntensity = new SliderSetting("Sky intensity", 25.0F, 0.0F, 100.0F, 1.0F, false)
          .hidden(() -> !SHADER.equals(this.skyMode.get()));
    public final SliderSetting skySpeed = new SliderSetting("Sky speed", 1.0F, 1.0F, 10.0F, 1.0F, false)
          .hidden(() -> !SHADER.equals(this.skyMode.get()));

    // Шейдеры бывшего Shader Fog работают внутри Ambient и используют те же настройки.
    public final SliderSetting fogSpeed = new SliderSetting("Fog speed", 1.0F, 0.1F, 5.0F, 0.1F, false)
          .hidden(() -> !shaderFogSelected());
    public final SliderSetting fogScale = new SliderSetting("Fog scale", 5.0F, 1.0F, 20.0F, 0.5F, false)
          .hidden(() -> !shaderFogSelected());
    public final SliderSetting fogIntensity = new SliderSetting("Fog intensity", 0.01F, 0.001F, 0.05F, 0.001F, false)
          .hidden(() -> !shaderFogSelected());
    public final SliderSetting fogAlpha = new SliderSetting("Fog alpha", 1.0F, 0.3F, 1.0F, 0.05F, false)
          .hidden(() -> !shaderFogSelected());
    public final HueSetting fogTint = new HueSetting("Fog tint", 0.6F, 1.0F, 1.0F)
          .hidden(() -> !shaderFogSelected());

    public final BooleanSetting fog = new BooleanSetting("Change fog", false);
    public final ColorSetting fogColor = new ColorSetting("Fog color", color(FOG_COLORS[0]), () -> !this.fog.get());
    public final SliderSetting fogRadius = new SliderSetting("Fog radius", 4.0F, 1.0F, 12.0F, 1.0F, false)
          .hidden(() -> !this.fog.get());
    public final BooleanSetting changeTimeOfDay = new BooleanSetting("Change time of day", false);
    public final SliderSetting timeOfDay = new SliderSetting("Time of day", 6.0F, 0.0F, 23.0F, 1.0F, false)
          .hidden(this.changeTimeOfDay::get);

    private final AmbientSkyPipeline ambientSkyPipeline = new AmbientSkyPipeline();
    private final ShaderFogPipeline shaderFogPipeline = new ShaderFogPipeline();
    private double smoothedTime;
    private boolean timeInitialized;
    private long shaderStartMillis = -1;

    public Ambient() {
        instance = this;
        // Инициализация всех offscreen-пайплайнов Shader Fog при создании Ambient.
        ClientPipelines.SKY_CAUSTIC_OFFSCREEN_PIPELINE.toString();
        this.addSettings(new Setting[]{
              this.skyMode,
              this.skyColor,
              this.skyShader,
              this.skyIntensity,
              this.skySpeed,
              this.fogSpeed,
              this.fogScale,
              this.fogIntensity,
              this.fogAlpha,
              this.fogTint,
              this.fog,
              this.fogColor,
              this.fogRadius,
              this.changeTimeOfDay,
              this.timeOfDay
        });
    }

    @Override
    public void onDisable() {
        super.onDisable();
        this.shaderStartMillis = -1;
        this.ambientSkyPipeline.close();
        this.shaderFogPipeline.close();
    }

    @EventInit
    public void onClientTick(ClientTickEvent event) {
        if (!this.customTimeEnabled()) {
            this.timeInitialized = false;
            return;
        }
        double target = this.timeOfDay.get() * 1000.0;
        if (!this.timeInitialized) {
            this.smoothedTime = target;
            this.timeInitialized = true;
        } else {
            this.smoothedTime += (target - this.smoothedTime) * TIME_LERP;
        }
    }

    /** Ambient реально рисует шейдерное небо только в режиме Shader и в мире. */
    public boolean isShaderMode() {
        return this.enable && SHADER.equals(this.skyMode.get()) && mc.player != null && mc.world != null;
    }

    /** Режимы, перенесённые из Shader Fog, полностью заменяют ванильное небо и облака. */
    public boolean shaderFogSelected() {
        return isShaderFogShader(this.skyShader.get());
    }

    public void renderShader() {
        if (!this.isShaderMode()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (this.shaderStartMillis < 0) {
            this.shaderStartMillis = now;
        }
        float time = (now - this.shaderStartMillis) / 1000.0F;
        int fw = mc.getWindow().getFramebufferWidth();
        int fh = mc.getWindow().getFramebufferHeight();
        GpuTextureView screen = mc.getFramebuffer().getColorAttachmentView();
        GpuTextureView depth = mc.getFramebuffer().getDepthAttachmentView();
        if (screen == null || fw <= 0 || fh <= 0) {
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        int fov = mc.options.getFov().getValue().intValue();

        if (this.shaderFogSelected()) {
            this.shaderFogPipeline.render(
                  screen, depth, shaderFogMode(this.skyShader.get()), fw, fh,
                  (float) Math.toRadians(-camera.getYaw()), (float) Math.toRadians(camera.getPitch()),
                  this.fogTint.getColor(), time, this.fogAlpha.get(), this.fogSpeed.get(),
                  this.fogScale.get(), this.fogIntensity.get(), fov
            );
        } else {
            this.ambientSkyPipeline.render(
                  screen, depth, camera.getRotation(), fw, fh, time * this.skySpeed.get(),
                  shaderIndex(), this.skyColor.getColor(), (float) skyIntensity(), fov
            );
        }
    }

    public static int getIntType() {
        Ambient module = instance;
        return module == null ? -16777216 : module.skyColor.getRGB() | 0xFF000000;
    }

    public static int getIntType2() {
        Ambient module = instance;
        return module == null ? -1 : module.fogColor.getRGB();
    }

    public static boolean isEnabled() {
        Ambient module = instance;
        return module != null && module.enable && SHADER.equals(module.skyMode.get());
    }

    public static boolean isEnabled2() {
        Ambient module = instance;
        return module != null && module.customTimeEnabled();
    }

    public static double getDoubleType() {
        Ambient module = instance;
        return module == null ? 224.0 : module.fogRadius.get() * 16.0;
    }

    public static long getLongType() {
        Ambient module = instance;
        return module == null ? 0L : (long) (module.timeInitialized ? module.smoothedTime : module.timeOfDay.get() * 1000.0);
    }

    public static boolean isEnabled4() {
        Ambient module = instance;
        return module != null && module.enable && module.fog.get();
    }

    public static boolean isEnabled5() {
        Ambient module = instance;
        return module != null && module.enable
              && (COLOR.equals(module.skyMode.get()) || SHADER.equals(module.skyMode.get()));
    }

    public static double skyIntensity() {
        Ambient module = instance;
        return module == null ? 0.5 : module.skyIntensity.get() * 0.02;
    }

    public static double skySpeed() {
        Ambient module = instance;
        return module == null ? 1.0 : module.skySpeed.get();
    }

    public static String skyShader() {
        Ambient module = instance;
        return module == null ? SKY_SHADERS[0] : module.skyShader.get();
    }

    public static int shaderIndex() {
        String selected = skyShader();
        int index = Arrays.asList(SKY_SHADERS).indexOf(selected);
        return index < 0 ? 0 : index;
    }

    public static boolean isShaderFogShader(String shader) {
        return shader != null && shader.startsWith(FOG_PREFIX);
    }

    /** Ключ меню для старого режима Shader Fog — используется при миграции конфига. */
    public static String shaderFogShaderForMode(String mode) {
        return FOG_PREFIX + (mode == null ? "Caustic" : mode);
    }

    private static ShaderFogMode shaderFogMode(String shader) {
        if (shader == null) {
            return ShaderFogMode.CAUSTIC;
        }
        return switch (shader) {
            case "Fog Drain" -> ShaderFogMode.DRAIN;
            case "Fog Nebula" -> ShaderFogMode.NEBULA;
            case "Fog Plasma" -> ShaderFogMode.PLASMA;
            case "Fog Bloom" -> ShaderFogMode.BLOOM;
            default -> ShaderFogMode.CAUSTIC;
        };
    }

    private boolean customTimeEnabled() {
        return this.enable && this.changeTimeOfDay.get();
    }

    private static Color color(int argb) {
        return new Color(argb, true);
    }
}
