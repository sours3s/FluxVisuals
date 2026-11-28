package ru.fluxvisuals.cfg;

import com.google.gson.JsonObject;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fluxvisuals.client.FluxVisualsClient;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.impl.visuals.Ambient;
import ru.fluxvisuals.module.impl.visuals.ESP;
import ru.fluxvisuals.ui.draggable.DraggableManager;

@Environment(EnvType.CLIENT)
public final class Config implements ConfigUpdater {
   private final String name;
   private final File file;

   public Config(String name) {
      this.name = name;
      this.file = new File(ConfigManager.getConfigDirectoryPath(), name + ".json");
      if (!this.file.exists()) {
         try {
            this.file.createNewFile();
         } catch (Exception var3) {
         }
      }
   }

   public File getFile() {
      return this.file;
   }

   public String getName() {
      return this.name;
   }

   @Override
   public JsonObject save() {
      JsonObject jsonObject = new JsonObject();
      JsonObject modulesObject = new JsonObject();

      for (Module module : FluxVisualsClient.get.manager.module) {
         modulesObject.add(module.name, module.save());
      }

      jsonObject.add("Features", modulesObject);
      JsonObject draggablePositions = new JsonObject();
      Map<String, DraggableManager.NormalizedPosition> positions = DraggableManager.getInstance().snapshotNormalizedPositions();

      for (Entry<String, DraggableManager.NormalizedPosition> entry : positions.entrySet()) {
         JsonObject posObject = new JsonObject();
         posObject.addProperty("x", entry.getValue().x());
         posObject.addProperty("y", entry.getValue().y());
         draggablePositions.add(entry.getKey(), posObject);
      }

      jsonObject.add("DraggablePositions", draggablePositions);

      JsonObject draggableScales = new JsonObject();
      Map<String, Float> scales = DraggableManager.getInstance().snapshotScales();
      for (Entry<String, Float> entry : scales.entrySet()) {
         draggableScales.addProperty(entry.getKey(), entry.getValue());
      }
      jsonObject.add("DraggableScales", draggableScales);

      return jsonObject;
   }

   @Override
   public void load(JsonObject object) {
      System.out.println("[Config] Loading config: " + this.name);
      if (object.has("Features")) {
         JsonObject modulesObject = object.getAsJsonObject("Features");
         migrateNameTagsIntoEsp(modulesObject);
         migrateShaderFogIntoAmbient(modulesObject);
         int enabledCount = 0;

         for (Module module : FluxVisualsClient.get.manager.module) {
            if (module.enable) {
               module.toggle();
            }

            if (modulesObject.has(module.name)) {
               module.load(modulesObject.getAsJsonObject(module.name));
               if (module.enable) {
                  enabledCount++;
                  System.out.println("[Config] Module enabled: " + module.name);
               }
            }
         }

         System.out.println("[Config] Total modules enabled: " + enabledCount);
      }

      if (object.has("DraggablePositions")) {
         JsonObject draggablePositions = object.getAsJsonObject("DraggablePositions");
         Map<String, DraggableManager.NormalizedPosition> positions = new HashMap<>();

         for (String key : draggablePositions.keySet()) {
            JsonObject posObject = draggablePositions.getAsJsonObject(key);
            if (posObject.has("x") && posObject.has("y")) {
               float x = posObject.get("x").getAsFloat();
               float y = posObject.get("y").getAsFloat();

               try {
                  positions.put(key, new DraggableManager.NormalizedPosition(x, y));
               } catch (Exception var10) {
                  System.out.println("[Config] Failed to load position for: " + key);
               }
            }
         }

         DraggableManager.getInstance().loadNormalizedPositions(positions);
         System.out.println("[Config] Loaded " + positions.size() + " draggable positions");
      }

      if (object.has("DraggableScales")) {
         JsonObject draggableScales = object.getAsJsonObject("DraggableScales");
         Map<String, Float> scales = new HashMap<>();
         for (String key : draggableScales.keySet()) {
            try {
               scales.put(key, draggableScales.get(key).getAsFloat());
            } catch (Exception ignored) {
            }
         }
         DraggableManager.getInstance().loadScales(scales);
         System.out.println("[Config] Loaded " + scales.size() + " draggable scales");
      }
   }

   /**
    * NameTags больше не отдельный модуль: его functionality lives in ESP.
    * Из старого раздела переносим только то, что имеет смысл в новой модели.
    */
   private static void migrateNameTagsIntoEsp(JsonObject modulesObject) {
      if (modulesObject == null || !modulesObject.has("NameTags")) {
         return;
      }
      JsonObject legacy = modulesObject.getAsJsonObject("NameTags");
      modulesObject.remove("NameTags");
      if (legacy == null) {
         return;
      }
      JsonObject esp = modulesObject.has(ESP.class.getSimpleName())
            ? modulesObject.getAsJsonObject(ESP.class.getSimpleName())
            : new JsonObject();
      if (!esp.has("enable") && legacy.has("enable")) {
         esp.add("enable", legacy.get("enable"));
      }
      JsonObject settings = esp.has("Settings") && esp.get("Settings").isJsonObject()
            ? esp.getAsJsonObject("Settings")
            : new JsonObject();
      if (!settings.has("Ванильные неймтеги") && legacy.has("Ванильные неймтеги")) {
         settings.add("Ванильные неймтеги", legacy.get("Ванильные неймтеги"));
      }
      esp.add("Settings", settings);
      modulesObject.add(ESP.class.getSimpleName(), esp);
   }

   /**
    * Shader Fog больше не отдельный модуль: его шейдеры и настройки живут в Ambient.
    */
   private static void migrateShaderFogIntoAmbient(JsonObject modulesObject) {
      if (modulesObject == null || !modulesObject.has("Shader Fog")) {
         return;
      }
      JsonObject legacy = modulesObject.getAsJsonObject("Shader Fog");
      modulesObject.remove("Shader Fog");
      if (legacy == null) {
         return;
      }

      JsonObject ambient = modulesObject.has(Ambient.class.getSimpleName())
            ? modulesObject.getAsJsonObject(Ambient.class.getSimpleName())
            : new JsonObject();
      JsonObject settings = ambient.has("Settings") && ambient.get("Settings").isJsonObject()
            ? ambient.getAsJsonObject("Settings")
            : new JsonObject();

      boolean legacyEnabled = legacy.has("enable") && legacy.get("enable").getAsBoolean();
      if (!ambient.has("enable") && legacyEnabled) {
         ambient.add("enable", legacy.get("enable"));
      }

      if (legacy.has("Settings") && legacy.get("Settings").isJsonObject()) {
         JsonObject legacySettings = legacy.getAsJsonObject("Settings");
         if (legacyEnabled && legacySettings.has("Mode")) {
            settings.addProperty("Sky mode", "Shader");
            settings.addProperty("Sky shader", Ambient.shaderFogShaderForMode(legacySettings.get("Mode").getAsString()));
         }
         copySetting(legacySettings, settings, "Speed", "Fog speed");
         copySetting(legacySettings, settings, "Scale", "Fog scale");
         copySetting(legacySettings, settings, "Intensity", "Fog intensity");
         copySetting(legacySettings, settings, "Alpha", "Fog alpha");
         copySetting(legacySettings, settings, "Color", "Fog tint");
      }

      ambient.add("Settings", settings);
      modulesObject.add(Ambient.class.getSimpleName(), ambient);
   }

   private static void copySetting(JsonObject from, JsonObject to, String legacyKey, String newKey) {
      if (from.has(legacyKey) && !to.has(newKey)) {
         to.add(newKey, from.get(legacyKey));
      }
   }
}
