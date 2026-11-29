package ru.fluxvisuals.module.impl.visuals;

import java.awt.Color;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Arm;
import ru.fluxvisuals.client.FluxVisualsClient;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.Theme;
import ru.fluxvisuals.module.api.setting.Setting;
import ru.fluxvisuals.module.api.setting.impl.BooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.ColorSetting;
import ru.fluxvisuals.module.api.setting.impl.ModeSetting;
import ru.fluxvisuals.module.api.setting.impl.MultiBooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;
import ru.fluxvisuals.render.handglow.HandGlowRenderer;
import ru.fluxvisuals.ui.gui.clickgui.externall.render.IrisCompat;

/** Port of the Blade hand shader stack with the SystemDLC two-colour gradient. */
@IModule(name = "Hand Glow", description = "Шейдерная подсветка рук: fill/outline/glow, плазма, стекло и градиент из двух цветов", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public class HandGlow extends Module {
   public static final String FILL = "Fill";
   public static final String OUTLINE = "Outline";
   public static final String GLOW = "Glow";
   public static final String GLASS = "Glass";
   public static final String SOLID = "Solid";
   public static final String PLASMA = "Plasma";

   private static HandGlow instance;

   public final MultiBooleanSetting effects = new MultiBooleanSetting("Effects",
         new BooleanSetting(FILL, true),
         new BooleanSetting(OUTLINE, false),
         new BooleanSetting(GLOW, true));
   public final ModeSetting colorMode = new ModeSetting("Color Mode", "Custom", "Custom", "Theme");
   public final ColorSetting color = new ColorSetting("Color", new Color(0x7986CB));
   public final SliderSetting fillOpacity = new SliderSetting("Fill Opacity", 0.19F, 0.0F, 1.0F, 0.01F, false);
   public final ModeSetting fillType = new ModeSetting("Fill Type", GLASS, GLASS, SOLID, PLASMA);
   public final SliderSetting plasmaSpeed = new SliderSetting("Plasma Speed", 1.0F, 0.1F, 5.0F, 0.1F, false);
   public final SliderSetting glassBlur = new SliderSetting("Glass Blur", 19.0F, 0.0F, 60.0F, 1.0F, false);
   public final BooleanSetting mirror = new BooleanSetting("Mirror", true);
   public final SliderSetting glowRadius = new SliderSetting("Glow Radius", 18.0F, 1.0F, 50.0F, 1.0F, false);
   public final SliderSetting glowStrength = new SliderSetting("Glow Strength", 1.0F, 0.0F, 1.0F, 0.01F, false);
   public final BooleanSetting flame = new BooleanSetting("Flame", true);
   public final SliderSetting flameSpeed = new SliderSetting("Flame Speed", 1.1F, 0.1F, 5.0F, 0.1F, false);
   public final SliderSetting flameTrail = new SliderSetting("Flame Trail", 1.0F, 0.0F, 1.0F, 0.01F, false);
   public final SliderSetting outlineThickness = new SliderSetting("Outline Thickness", 1.5F, 0.5F, 5.0F, 0.1F, false);
   public final BooleanSetting bothHands = new BooleanSetting("Both Hands", true);

   public final BooleanSetting gradient = new BooleanSetting("Gradient", true);
   public final ColorSetting secondColor = new ColorSetting("Second Color", new Color(0xFF66C7));
   public final SliderSetting gradientSpeed = new SliderSetting("Gradient Speed", 0.45F, 0.0F, 5.0F, 0.05F, false);

   public HandGlow() {
      instance = this;
      this.color.hidden = () -> !this.colorMode.is("Custom");
      this.fillOpacity.hidden = () -> !hasFill();
      this.fillType.hidden = () -> !hasFill();
      this.plasmaSpeed.hidden = () -> !hasPlasma();
      this.glassBlur.hidden = () -> !hasGlass();
      this.mirror.hidden = () -> !hasGlass();
      this.glowRadius.hidden = () -> !hasGlow();
      this.glowStrength.hidden = () -> !hasGlow();
      this.flame.hidden = () -> !hasGlow();
      this.flameSpeed.hidden = () -> !hasFlame();
      this.flameTrail.hidden = () -> !hasFlame();
      this.outlineThickness.hidden = () -> !hasOutline();
      this.secondColor.hidden = () -> !this.gradient.get();
      this.gradientSpeed.hidden = () -> !this.gradient.get();
      this.addSettings(new Setting[] {
            this.effects, this.colorMode, this.color, this.fillOpacity, this.fillType,
            this.plasmaSpeed, this.glassBlur, this.mirror, this.glowRadius, this.glowStrength,
            this.flame, this.flameSpeed, this.flameTrail, this.outlineThickness, this.bothHands,
            this.gradient, this.secondColor, this.gradientSpeed
      });
   }

   public static HandGlow getInstance() {
      return instance;
   }

   public static boolean isActive() {
      HandGlow self = instance;
      if (self == null || !self.enable) {
         return false;
      }

      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc == null || mc.player == null || mc.world == null) {
         return false;
      }
      if (mc.gameRenderer != null && mc.gameRenderer.isRenderingPanorama()) {
         return false;
      }
      if (mc.options != null && mc.options.getPerspective() != null
            && !mc.options.getPerspective().isFirstPerson()) {
         return false;
      }
      if (IrisCompat.shadersActive()) {
         return false;
      }
      // Motion Blur меняет main до рук; маска сочла бы эти изменения за руки.
      if (FluxVisualsClient.get != null && FluxVisualsClient.get.manager != null) {
         Module motionBlur = FluxVisualsClient.get.manager.getModule(MotionBlur.class);
         if (motionBlur != null && motionBlur.enable) {
            return false;
         }
      }
      return true;
   }

   public boolean hasFill() {
      return this.effects.get(FILL);
   }

   public boolean hasGlass() {
      return hasFill() && this.fillType.is(GLASS);
   }

   public boolean hasPlasma() {
      return hasFill() && this.fillType.is(PLASMA);
   }

   public boolean hasOutline() {
      return this.effects.get(OUTLINE);
   }

   public boolean hasGlow() {
      return this.effects.get(GLOW);
   }

   public boolean hasFlame() {
      return hasGlow() && this.flame.get();
   }

   public int resolvedColor() {
      return this.colorMode.is("Theme") ? Theme.VISUAL.accent() : this.color.getRGB();
   }

   /** Which screen sides are allowed to glow, in left/right order. */
   public static boolean[] glowSides() {
      HandGlow self = instance;
      boolean both = self == null || self.bothHands.get();
      Arm mainArm = MinecraftClient.getInstance().player != null
            ? MinecraftClient.getInstance().player.getMainArm()
            : Arm.RIGHT;
      return new boolean[] {
            both || mainArm == Arm.LEFT,
            both || mainArm == Arm.RIGHT
      };
   }

   @Override
   public void onEnable() {
      super.onEnable();
      HandGlowRenderer.getInstance().clearHistory();
   }

   @Override
   public void onDisable() {
      super.onDisable();
      HandGlowRenderer.getInstance().reset();
   }
}
