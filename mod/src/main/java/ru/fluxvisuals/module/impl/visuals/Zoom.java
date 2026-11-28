package ru.fluxvisuals.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.Setting;
import ru.fluxvisuals.module.api.setting.impl.BindSettings;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;
import ru.fluxvisuals.util.render.utils.KeyUtil;

/**
 * Zoom — плавное оптическое приближение, пока удерживается назначенная клавиша.
 * Итоговый множитель применяется в GameRendererMixin на RETURN getFov, поэтому
 * не перетирает Custom FOV и работает вместе с ванильным FOV.
 */
@IModule(name = "Zoom", description = "Плавное оптическое приближение (удержание клавиши)", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public class Zoom extends Module {
   private static final MinecraftClient mc = MinecraftClient.getInstance();
   private static Zoom INSTANCE;

   public final BindSettings key = new BindSettings("Key", GLFW.GLFW_KEY_Z);
   public final SliderSetting multiplier = new SliderSetting("Multiplier", 4.0F, 2.0F, 10.0F, 0.5F, false);
   public final SliderSetting smooth = new SliderSetting("Smooth", 0.15F, 0.05F, 0.5F, 0.01F, false);

   private float currentFov = 1.0F;

   public Zoom() {
      this.addSettings(new Setting[]{key, multiplier, smooth});
      INSTANCE = this;
   }

   public static Zoom getInstance() { return INSTANCE; }

   public float getCurrentFov() {
      if (!this.enable || mc.player == null) {
         this.currentFov = 1.0F;
         return 1.0F;
      }

      int keyCode = key.get();
      boolean zooming = keyCode != -1 && KeyUtil.isKeyDown(keyCode);
      float target = zooming ? 1.0F / multiplier.get() : 1.0F;
      this.currentFov += (target - this.currentFov) * smooth.get();
      return this.currentFov;
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.currentFov = 1.0F;
   }
}
