package ru.fluxvisuals.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fluxvisuals.client.FluxVisualsClient;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.Setting;
import ru.fluxvisuals.module.api.setting.impl.BooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.MultiBooleanSetting;

@IModule(
   name = "No Render",
   description = "Отключает рендеринг различных элементов игры",
   category = Category.Visuals,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class NoRender extends Module {
   public static MultiBooleanSetting elements = new MultiBooleanSetting(
        "Элементы",
        new BooleanSetting("Fire", false),
        new BooleanSetting("Bad Effects", false),
        new BooleanSetting("Rain", false),
        new BooleanSetting("Warden Darkness", false),
        new BooleanSetting("Armor Stands", false)
   );

   public NoRender() {
      this.addSettings(new Setting[]{elements});
   }

   public static NoRender getInstance() {
      return FluxVisualsClient.get != null && FluxVisualsClient.get.manager != null
         ? FluxVisualsClient.get.manager.get(NoRender.class)
         : null;
   }

   /** Единая проверка для всех хуков: модуль может быть ещё не создан во время старта клиента. */
   public static boolean isActive(String element) {
      NoRender module = getInstance();
      return module != null && module.enable && elements.get(element);
   }
}
