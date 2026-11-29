package ru.fluxvisuals.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.input.MouseScrollEvent;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.Setting;
import ru.fluxvisuals.module.api.setting.impl.BindSettings;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;
import ru.fluxvisuals.util.render.utils.KeyUtil;

/**
 * Zoom — плавное оптическое приближение. Удерживание клавишы включает зум,
 * колесо мыши меняет его силу; возврат к обычному FOV тоже плавный.
 * Итоговый множитель применяется в GameRendererMixin на RETURN getFov, поэтому
 * не перетирает Custom FOV и работает вместе с ванильным FOV.
 */
@IModule(name = "Zoom", description = "Плавное приближение: удержание клавиши и колесо мыши", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public class Zoom extends Module {
   private static final MinecraftClient mc = MinecraftClient.getInstance();
   private static Zoom INSTANCE;

   public final BindSettings key = new BindSettings("Key", GLFW.GLFW_KEY_Z);
   public final SliderSetting multiplier = new SliderSetting("Multiplier", 4.0F, 2.0F, 10.0F, 0.5F, false);
   public final SliderSetting smooth = new SliderSetting("Smooth", 0.15F, 0.05F, 0.5F, 0.01F, false);
   public final SliderSetting wheelStep = new SliderSetting("Wheel Step", 0.5F, 0.1F, 2.0F, 0.1F, false);

   private float currentFov = 1.0F;
   private float targetMultiplier = 4.0F;
   private boolean wheelZoom;

   public Zoom() {
      this.addSettings(new Setting[]{key, multiplier, smooth, wheelStep});
      INSTANCE = this;
   }

   public static Zoom getInstance() { return INSTANCE; }

   @EventInit
   public void onScroll(MouseScrollEvent e) {
      if (!this.enable || mc.player == null || mc.world == null || mc.currentScreen != null) {
         return;
      }

      // Ctrl+колесо используется HUD для масштабирования элементов — не перехватываем его.
      long handle = e.window();
      if (handle != 0L
            && (GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS)) {
         return;
      }

      double vertical = e.vertical();
      if (vertical == 0.0) {
         return;
      }

      // Когда зум неактивен, прокрутка вниз остаётся выбором слота хотбара.
      if (!this.wheelZoom && !this.isZoomKeyHeld() && vertical < 0.0) {
         return;
      }

      float max = Math.max(1.0F, this.multiplier.get());
      float next = this.targetMultiplier + (float)vertical * this.wheelStep.get();
      this.targetMultiplier = Math.max(1.0F, Math.min(max, next));
      this.wheelZoom = this.targetMultiplier > 1.001F;
      e.cancel();
   }

   public float getCurrentFov() {
      if (!this.enable || mc.player == null) {
         this.reset();
         return 1.0F;
      }

      float zoom = Math.max(1.0F, Math.min(this.multiplier.get(), this.targetMultiplier));
      float target = this.wheelZoom || this.isZoomKeyHeld() ? 1.0F / zoom : 1.0F;
      float speed = Math.max(0.01F, Math.min(1.0F, this.smooth.get()));
      this.currentFov += (target - this.currentFov) * speed;
      return this.currentFov;
   }

   private boolean isZoomKeyHeld() {
      int keyCode = this.key.get();
      return keyCode != -1 && KeyUtil.isKeyDown(keyCode);
   }

   private void reset() {
      this.currentFov = 1.0F;
      this.targetMultiplier = Math.max(1.0F, this.multiplier.get());
      this.wheelZoom = false;
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.reset();
   }
}
