package ru.fluxvisuals.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;

@IModule(name = "Motion Blur", description = "Плавное размытие движения", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public class MotionBlur extends Module {
   public final SliderSetting blurAmount = new SliderSetting("Сила", 50.0F, 1.0F, 100.0F, 1.0F, false);

   public MotionBlur() {
      this.addSettings(this.blurAmount);
   }
}
