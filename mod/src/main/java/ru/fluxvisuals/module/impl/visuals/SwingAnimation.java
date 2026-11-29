package ru.fluxvisuals.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.Arm;
import net.minecraft.client.util.math.MatrixStack;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.render.HandAnimationEvent;
import ru.fluxvisuals.event.render.RenderItemEvent;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.Setting;
import ru.fluxvisuals.module.api.setting.impl.BooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.ButtonSetting;
import ru.fluxvisuals.module.api.setting.impl.ModeSetting;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;
import ru.fluxvisuals.module.impl.visuals.swing.SwingAnimationType;
import ru.fluxvisuals.module.impl.visuals.swing.SwingAnimationType.SwingContext;
import ru.fluxvisuals.module.impl.visuals.swing.SwingPoseScreen;

@IModule(name = "Swing Animation", description = "Customizes item swinging animations and weapon positioning", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public class SwingAnimation extends Module {
   public static ModeSetting swingMode = new ModeSetting("Animation Mode", "Twist", SwingAnimationType.configNames());

   private static float lastAppliedProgress = 0.0F;
   private static float lastAppliedEquipProgress = 0.0F;
   private static int lastAppliedSide = 1;
   public static SliderSetting animSpeed = new SliderSetting("Swing Speed", 1.0F, 0.1F, 3.0F, 0.1F, false);
   public static SliderSetting animgsize = new SliderSetting("Swing Scale", 3.7F, 1.0F, 10.0F, 0.1F, false);
   public static BooleanSetting swingBothHands = new BooleanSetting("Swing Both Hands", false);
   public static BooleanSetting customhands = new BooleanSetting("Custom Hand View", false);
   public static BooleanSetting zemetria = new BooleanSetting("Sync Both Hands", false)
         .hidden(() -> !customhands.get());
   public static SliderSetting x = new SliderSetting("X", 0.0F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> !customhands.get() || !zemetria.get());
   public static SliderSetting y = new SliderSetting("Y", 0.0F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> !customhands.get() || !zemetria.get());
   public static SliderSetting z = new SliderSetting("Z", 0.0F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> !customhands.get() || !zemetria.get());
   public static SliderSetting right_x = new SliderSetting("Right X", 0.0F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> !customhands.get() || zemetria.get());
   public static SliderSetting right_y = new SliderSetting("Right Y", 0.0F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> !customhands.get() || zemetria.get());
   public static SliderSetting right_z = new SliderSetting("Right Z", 0.0F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> !customhands.get() || zemetria.get());
   public static SliderSetting lefvt_x = new SliderSetting("Left X", 0.0F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> !customhands.get() || zemetria.get());
   public static SliderSetting lefvt_y = new SliderSetting("Left Y", 0.0F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> !customhands.get() || zemetria.get());
   public static SliderSetting lefvt_z = new SliderSetting("Left Z", 0.0F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> !customhands.get() || zemetria.get());

   // Hidden pose values edited by the Custom mode screen, saved with the module config.
   public static SliderSetting customOffsetX = new SliderSetting("Custom Offset X", 0.56F, -1.0F, 1.0F, 0.01F, false)
         .hidden(() -> true);
   public static SliderSetting customOffsetY = new SliderSetting("Custom Offset Y", -0.52F, -1.0F, 1.0F, 0.01F, false)
         .hidden(() -> true);
   public static SliderSetting customOffsetZ = new SliderSetting("Custom Offset Z", -0.72F, -2.0F, 2.0F, 0.01F, false)
         .hidden(() -> true);
   public static SliderSetting customRotationX = new SliderSetting("Custom Rotation X", -180.0F, -180.0F, 180.0F, 1.0F, false)
         .hidden(() -> true);
   public static SliderSetting customRotationY = new SliderSetting("Custom Rotation Y", 0.0F, -180.0F, 180.0F, 1.0F, false)
         .hidden(() -> true);
   public static SliderSetting customRotationZ = new SliderSetting("Custom Rotation Z", 0.0F, -180.0F, 180.0F, 1.0F, false)
         .hidden(() -> true);
   public static ButtonSetting openPoseEditor = new ButtonSetting("Open Pose Editor", 0, () -> {
      MinecraftClient client = MinecraftClient.getInstance();
      if (client.currentScreen != null) {
         client.setScreen(new SwingPoseScreen(client.currentScreen));
      }
   }).hidden(() -> SwingAnimationType.fromConfig(swingMode.get()) != SwingAnimationType.CUSTOM);

   public SwingAnimation() {
      this.addSettings(
            new Setting[] { swingMode, animSpeed, animgsize, swingBothHands, customhands, zemetria, x, y, z,
                  right_x, right_y, right_z, lefvt_x, lefvt_y, lefvt_z,
                  customOffsetX, customOffsetY, customOffsetZ,
                  customRotationX, customRotationY, customRotationZ, openPoseEditor });
   }

   @EventInit
   public void onEvent(HandAnimationEvent event) {
      if (!this.enable) return;
      if (!isCustomAnimationActive() || event.getSwingProgress() <= 0.0F) return;
      if (event.getHand() == Hand.MAIN_HAND) {
         // Поза уже применена до рендера руки в HeldItemRendererMixin.
         event.cancel();
      } else if (swingBothHands.get()) {
         // Офф-хенд двигается зеркальной позой из RenderItemEvent.
         event.cancel();
      }
   }

   /** Apply the custom swing pose on the shared first-person stack before the item render. */
   public static void applyFirstPersonPose(MatrixStack matrix, Hand hand, float swingProgress, float equipProgress) {
      if (hand != Hand.MAIN_HAND || swingProgress <= 0.0F) return;
      if (mc == null || mc.player == null) return;
      SwingAnimationType type = SwingAnimationType.fromConfig(swingMode.get());
      if (type.isOff()) return;

      int armSide = mc.player.getMainArm() == Arm.RIGHT ? 1 : -1;
      type.apply(matrix, new SwingContext(swingProgress, equipProgress, animgsize.get(), armSide));
      lastAppliedProgress = swingProgress;
      lastAppliedEquipProgress = equipProgress;
      lastAppliedSide = armSide;
   }

   @EventInit
   public void onEvent(RenderItemEvent event) {
      if (!this.enable || !isCustomAnimationActive()) return;

      MatrixStack matrix = event.getMatrix();
      Hand hand = event.getHand();
      ItemStack stack = event.getStack();

      if (hand == Hand.OFF_HAND && swingBothHands.get() && lastAppliedProgress > 0.0F) {
         if (stack == null || (stack.getItem() instanceof CrossbowItem)) return;
         SwingAnimationType.fromConfig(swingMode.get()).apply(matrix,
               new SwingContext(lastAppliedProgress, lastAppliedEquipProgress, animgsize.get(), -lastAppliedSide));
      }

      // The Custom mode already applies its own offsets; avoid stacking the legacy ones.
      if (SwingAnimationType.fromConfig(swingMode.get()) == SwingAnimationType.CUSTOM) return;
      if (!customhands.get()) return;

      if (zemetria.get()) {
         if (hand == Hand.MAIN_HAND) {
            matrix.translate(x.get(), y.get(), z.get());
         } else {
            matrix.translate(-x.get(), y.get(), z.get());
         }
      } else {
         if (hand == Hand.MAIN_HAND) {
            matrix.translate(right_x.get(), right_y.get(), right_z.get());
         } else {
            matrix.translate(lefvt_x.get(), lefvt_y.get(), lefvt_z.get());
         }
      }
   }

   public static boolean isCustomAnimationActive() {
      // Modes removed from the enum can still be present in an old config.
      if (!swingMode.modes.contains(swingMode.get())) {
         swingMode.currentMode = "Off";
         swingMode.index = swingMode.modes.indexOf("Off");
      }
      if (net.minecraft.client.MinecraftClient.getInstance().player != null && net.minecraft.client.MinecraftClient.getInstance().player.getMainHandStack().isEmpty()) {
         return false;
      }
      return !SwingAnimationType.fromConfig(swingMode.get()).isOff();
   }
}
