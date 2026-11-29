package ru.fluxvisuals.module.api.setting.impl;

import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fluxvisuals.module.api.setting.Setting;

@Environment(EnvType.CLIENT)
public class ButtonSetting extends Setting {
   public int mode;
   public String description;
   private final Runnable action;

   public ButtonSetting(String name, int mode) {
      this(name, mode, null);
   }

   public ButtonSetting(String name, int mode, Runnable action) {
      this.name = name;
      this.mode = mode;
      this.action = action;
   }

   public Runnable getAction() {
      return this.action;
   }

   public int get() {
      return this.mode;
   }

   public void set(int mode) {
      this.mode = mode;
   }

   public ButtonSetting hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden;
      return this;
   }
}
