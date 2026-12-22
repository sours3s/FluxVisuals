package ru.fluxvisuals.ui.fluxgui.module.render;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import ru.fluxvisuals.ui.fluxgui.setting.ColorSetting;

/** Хранилище меток мира и настроек вкладки "Метки". */
public final class Markers {
    public static final Markers INSTANCE = new Markers();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final char[] MARK_ICON_CHARS = new char[]{'a', 'b', 'c', 'd', 'e', 'f'};
    public static final ColorSetting iconBackgroundColor = new ColorSetting("Фон иконки", 0x80000000);

    private final List<Markers$MarkerData> markers = new ArrayList<>();
    private boolean loaded;

    // Settings (configured from Marks tab / mini GUI hotkeys)
    public boolean enabled = true;
    public boolean throughWalls = true;
    public boolean beam = true;
    public boolean labels = true;
    public boolean coordinates = false;
    public boolean pulse = true;
    public float maxDistance = 512.0F;
    public float markerScale = 1.0F;
    public float beamHeight = 24.0F;
    public int defaultColor = 0xFF8B5CF6;

    public int addMarkerKey = 78;      // N
    public int openMenuKey = 45;       // X (legacy) - opens ClickGUI on Marks tab
    public int openMiniGuiKey = 77;    // M
    public int removeNearestKey = 82;  // R

    private Markers() {}

    public List<Markers$MarkerData> getMarkers() {
        ensureLoaded();
        return markers;
    }

    public void addMarker(Markers$MarkerData marker) {
        ensureLoaded();
        markers.add(marker);
        save();
    }

    public void removeMarker(int index) {
        ensureLoaded();
        if (index >= 0 && index < markers.size()) {
            markers.remove(index);
            save();
        }
    }

    public void save() {
        try {
            Path file = markerFile();
            Files.createDirectories(file.getParent());
            JsonObject root = new JsonObject();
            JsonObject s = new JsonObject();
            s.addProperty("enabled", enabled);
            s.addProperty("throughWalls", throughWalls);
            s.addProperty("beam", beam);
            s.addProperty("labels", labels);
            s.addProperty("coordinates", coordinates);
            s.addProperty("pulse", pulse);
            s.addProperty("maxDistance", maxDistance);
            s.addProperty("markerScale", markerScale);
            s.addProperty("beamHeight", beamHeight);
            s.addProperty("defaultColor", defaultColor);
            s.addProperty("addMarkerKey", addMarkerKey);
            s.addProperty("openMenuKey", openMenuKey);
            s.addProperty("openMiniGuiKey", openMiniGuiKey);
            s.addProperty("removeNearestKey", removeNearestKey);
            root.add("settings", s);
            root.add("markers", GSON.toJsonTree(markers));
            Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception ignored) {}
    }

    public void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        load();
    }

    public void load() {
        try {
            Path file = markerFile();
            if (!Files.exists(file)) return;
            String json = Files.readString(file, StandardCharsets.UTF_8).trim();
            if (json.isEmpty()) return;
            JsonElement parsed = JsonParser.parseString(json);
            markers.clear();
            if (parsed.isJsonArray()) {
                Markers$MarkerData[] loadedMarkers = GSON.fromJson(parsed, Markers$MarkerData[].class);
                if (loadedMarkers != null) java.util.Collections.addAll(markers, loadedMarkers);
                return;
            }
            if (!parsed.isJsonObject()) return;
            JsonObject root = parsed.getAsJsonObject();
            if (root.has("settings") && root.get("settings").isJsonObject()) {
                JsonObject s = root.getAsJsonObject("settings");
                enabled = getBool(s, "enabled", enabled);
                throughWalls = getBool(s, "throughWalls", throughWalls);
                beam = getBool(s, "beam", beam);
                labels = getBool(s, "labels", labels);
                coordinates = getBool(s, "coordinates", coordinates);
                pulse = getBool(s, "pulse", pulse);
                maxDistance = getFloat(s, "maxDistance", maxDistance);
                markerScale = getFloat(s, "markerScale", markerScale);
                beamHeight = getFloat(s, "beamHeight", beamHeight);
                defaultColor = getInt(s, "defaultColor", defaultColor);
                addMarkerKey = getInt(s, "addMarkerKey", addMarkerKey);
                openMenuKey = getInt(s, "openMenuKey", openMenuKey);
                openMiniGuiKey = getInt(s, "openMiniGuiKey", openMiniGuiKey);
                removeNearestKey = getInt(s, "removeNearestKey", removeNearestKey);
            }
            JsonArray arr = root.has("markers") && root.get("markers").isJsonArray() ? root.getAsJsonArray("markers") : null;
            if (arr != null) {
                Markers$MarkerData[] loadedMarkers = GSON.fromJson(arr, Markers$MarkerData[].class);
                if (loadedMarkers != null) java.util.Collections.addAll(markers, loadedMarkers);
            }
        } catch (Exception ignored) {}
    }

    private static boolean getBool(JsonObject o, String k, boolean d) { return o.has(k) ? o.get(k).getAsBoolean() : d; }
    private static float getFloat(JsonObject o, String k, float d) { return o.has(k) ? o.get(k).getAsFloat() : d; }
    private static int getInt(JsonObject o, String k, int d) { return o.has(k) ? o.get(k).getAsInt() : d; }

    public static int opaqueColor(int color) {
        return 0xFF000000 | (color & 0x00FFFFFF);
    }

    public static int getIconBackgroundColor() {
        return iconBackgroundColor.getValue();
    }

    public static int getIconBackgroundGradientTop(int color) {
        return color;
    }

    public static int getIconBackgroundGradientBottom(int color) {
        int r = Math.max(0, ((color >> 16) & 0xFF) - 28);
        int g = Math.max(0, ((color >> 8) & 0xFF) - 28);
        int b = Math.max(0, (color & 0xFF) - 28);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    private static Path markerFile() {
        MinecraftClient mc = MinecraftClient.getInstance();
        Path runDir = mc != null && mc.runDirectory != null ? mc.runDirectory.toPath() : Path.of(".");
        return runDir.resolve("config/fluxvisuals-markers.json");
    }
}
