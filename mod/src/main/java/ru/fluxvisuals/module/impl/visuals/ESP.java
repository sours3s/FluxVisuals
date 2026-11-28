package ru.fluxvisuals.module.impl.visuals;

import java.awt.Color;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.impl.EventChangeWorld;
import ru.fluxvisuals.event.impl.EventScreen;
import ru.fluxvisuals.event.lifecycle.ClientTickEvent;
import ru.fluxvisuals.event.render.WorldRenderEvent;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.Setting;
import ru.fluxvisuals.module.api.setting.impl.BooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.ColorSetting;
import ru.fluxvisuals.module.api.setting.impl.ListSetting;
import ru.fluxvisuals.module.api.setting.impl.MultiBooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;
import ru.fluxvisuals.module.impl.visuals.esp.EspLabels;

@IModule(name = "ESP", description = "Подсветка игроков и предметов: лейблы, здоровье, экипировка", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public class ESP extends Module {
   public final MultiBooleanSetting entityType = new MultiBooleanSetting("Тип сущности",
         new BooleanSetting("Игроки", true),
         new BooleanSetting("Себя", false),
         new BooleanSetting("Предметы", true));
   public final ListSetting parts = new ListSetting("Показывать",
         "Ники", "Здоровье", "Дистанция", "Броня", "Предметы в руках", "Зачарования", "Эффекты", "Потребление");
   public final ColorSetting color = new ColorSetting("Цвет", new Color(0x9664FF));
   public final SliderSetting textScale = new SliderSetting("Размер текста", 1.3F, 0.65F, 2.0F, 0.05F, false);
   public final BooleanSetting vanillaTags = new BooleanSetting("Ванильные неймтеги", false);

   private final EspLabels labels = new EspLabels(this);

   public ESP() {
      this.parts.selected.add("Ники");
      this.parts.selected.add("Здоровье");
      this.parts.selected.add("Дистанция");
      this.parts.selected.add("Потребление");
      this.addSettings(new Setting[] {
            this.entityType, this.parts, this.color, this.textScale, this.vanillaTags
      });
   }

   @Override
   public void onEnable() {
      super.onEnable();
      this.labels.clear();
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.labels.clear();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      this.labels.tick();
   }

   @EventInit
   public void onWorldRender(WorldRenderEvent event) {
      this.labels.updateMatrices(event.positionMatrix(), event.projectionMatrix());
   }

   @EventInit
   public void onScreen(EventScreen event) {
      this.labels.draw(event.renderer(), event.drawContext(), event.viewportWidth(), event.viewportHeight());
   }

   @EventInit
   public void clear(EventChangeWorld event) {
      this.labels.clear();
   }

   public boolean hidesLabel(Entity entity) {
      return this.labels.hidesLabel(entity);
   }
}
