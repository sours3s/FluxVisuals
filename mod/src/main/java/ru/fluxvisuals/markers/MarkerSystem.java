package ru.fluxvisuals.markers;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.impl.EventScreen;
import ru.fluxvisuals.event.impl.KeyPressEvent;
import ru.fluxvisuals.event.render.WorldRenderEvent;
import ru.fluxvisuals.module.impl.visuals.esp.EspProjection;
import ru.fluxvisuals.ui.clickgui.FluxClickGuiScreen;
import ru.fluxvisuals.ui.fluxgui.client.gui.screen.ClickGui;
import ru.fluxvisuals.ui.fluxgui.module.Category;
import ru.fluxvisuals.ui.fluxgui.module.render.Markers;
import ru.fluxvisuals.ui.fluxgui.module.render.Markers$MarkerData;
import ru.fluxvisuals.util.render.text.FontRegistry;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class MarkerSystem {
    public static final MarkerSystem INSTANCE = new MarkerSystem();

    private final EspProjection projection = new EspProjection();
    private final List<ScreenLabel> screenLabels = new ArrayList<>();

    private MarkerSystem() {}

    @EventInit
    public void onKey(KeyPressEvent event) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (event.getAction() != 1 || mc.player == null) return;
        if (mc.currentScreen != null) return;

        Markers m = Markers.INSTANCE;
        m.ensureLoaded();

        if (m.addMarkerKey > 0 && event.getKey() == m.addMarkerKey) {
            addMarkerHere(mc);
        } else if (m.removeNearestKey > 0 && event.getKey() == m.removeNearestKey) {
            removeNearest(mc);
        } else if (m.openMiniGuiKey > 0 && event.getKey() == m.openMiniGuiKey) {
            mc.setScreen(new MarkerMiniScreen());
        } else if (m.openMenuKey > 0 && event.getKey() == m.openMenuKey) {
            openMarksTab(mc);
        }
    }

    public static void openMarksTab(MinecraftClient mc) {
        ClickGui.selectedCategory = Category.MARKS;
        mc.setScreen(new FluxClickGuiScreen());
    }

    public static void addMarkerHere(MinecraftClient mc) {
        if (mc.player == null) return;
        Markers m = Markers.INSTANCE;
        m.ensureLoaded();
        Vec3d pos = mc.player.getEntityPos();
        int accent = m.defaultColor != 0 ? m.defaultColor : 0xFF8B5CF6;
        m.addMarker(new Markers$MarkerData(
            "Метка " + (m.getMarkers().size() + 1),
            pos.x, pos.y, pos.z,
            'a', accent, 0xFFFFFFFF, 0xFFFFFFFF,
            255, clamp(m.markerScale, 0.9F, 2.25F), withAlpha(0x08080C, 200)
        ));
    }

    public static void removeNearest(MinecraftClient mc) {
        if (mc.player == null) return;
        Markers m = Markers.INSTANCE;
        List<Markers$MarkerData> markers = m.getMarkers();
        if (markers.isEmpty()) return;
        int nearestIndex = -1;
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < markers.size(); i++) {
            Markers$MarkerData marker = markers.get(i);
            Vec3d pos = new Vec3d(marker.getX(), marker.getY(), marker.getZ());
            double d = mc.player.getEntityPos().squaredDistanceTo(pos);
            if (d < best) {
                best = d;
                nearestIndex = i;
            }
        }
        if (nearestIndex != -1) {
            m.removeMarker(nearestIndex);
        }
    }

    @EventInit
    public void onWorldRender(WorldRenderEvent event) {
        screenLabels.clear();
        MinecraftClient mc = MinecraftClient.getInstance();
        Markers m = Markers.INSTANCE;
        m.ensureLoaded();
        if (!m.enabled || mc.world == null || mc.player == null || mc.options.hudHidden) return;

        projection.update(event.positionMatrix(), event.projectionMatrix());

        long now = System.currentTimeMillis();
        float pulseScale = m.pulse ? 1.0F + (float) (Math.sin(now * 0.004D) * 0.08D) : 1.0F;
        float scale = clamp(m.markerScale, 0.6F, 2.5F) * pulseScale;
        Vec3d camera = mc.player.getEntityPos();

        for (Markers$MarkerData marker : m.getMarkers()) {
            Vec3d pos = new Vec3d(marker.getX(), marker.getY(), marker.getZ());
            double distance = camera.distanceTo(pos);
            if (distance > Math.max(16.0F, m.maxDistance)) continue;

            int accent = marker.getIconBackgroundColor() != 0 ? marker.getIconBackgroundColor() : (m.defaultColor != 0 ? m.defaultColor : 0xFF8B5CF6);
            int textColor = marker.getTextColor() != 0 ? marker.getTextColor() : 0xFFFFFFFF;
            int beamColor = withAlpha(accent, 170);
            int lineColor = withAlpha(accent, 255);

            if (m.beam) {
                double h = Math.max(2.0F, m.beamHeight);
                Vec3d top = pos.add(0.0D, h, 0.0D);
                event.worldRenderer().drawLine(pos, top, 1.8D * scale, beamColor, m.throughWalls);
                event.worldRenderer().drawLine(pos.add(0.0D, h - 0.15D, 0.0D), top, 3.2D * scale, withAlpha(accent, 90), m.throughWalls);
                event.worldRenderer().drawLine(pos.subtract(0.22D * scale, 0.0D, 0.0D), pos.add(0.22D * scale, 0.0D, 0.0D), 1.2D, lineColor, m.throughWalls);
                event.worldRenderer().drawLine(pos.subtract(0.0D, 0.0D, 0.22D * scale), pos.add(0.0D, 0.0D, 0.22D * scale), 1.2D, lineColor, m.throughWalls);
                event.worldRenderer().drawLine(top.add(-0.28D * scale, -0.45D * scale, 0.0D), top.add(0.0D, 0.0D, 0.0D), 1.4D, lineColor, m.throughWalls);
                event.worldRenderer().drawLine(top.add(0.28D * scale, -0.45D * scale, 0.0D), top.add(0.0D, 0.0D, 0.0D), 1.4D, lineColor, m.throughWalls);
                event.worldRenderer().drawLine(top.add(-0.28D * scale, -0.45D * scale, 0.0D), top.add(0.0D, -0.9D * scale, 0.0D), 1.4D, lineColor, m.throughWalls);
                event.worldRenderer().drawLine(top.add(0.28D * scale, -0.45D * scale, 0.0D), top.add(0.0D, -0.9D * scale, 0.0D), 1.4D, lineColor, m.throughWalls);
            }

            if (m.labels) {
                double h = Math.max(2.0F, m.beamHeight);
                Vec3d labelPos = pos.add(0.0D, Math.max(1.8D, h + 0.8D), 0.0D);
                double[] projectedPos = projection.projectPoint(labelPos);
                if (projectedPos == null) continue;
                String text = safeName(marker.getName()) + "  •  " + formatDistance(distance);
                if (m.coordinates) {
                    text += "  •  " + (int) marker.getX() + " " + (int) marker.getY() + " " + (int) marker.getZ();
                }
                screenLabels.add(new ScreenLabel(projectedPos[0], projectedPos[1], text, textColor, accent, distance));
            }
        }
    }

    @EventInit
    public void onScreen(EventScreen event) {
        Markers m = Markers.INSTANCE;
        if (!m.enabled || !m.labels || screenLabels.isEmpty()) return;
        DrawContext context = event.drawContext();
        int screenW = event.viewportWidth();
        int screenH = event.viewportHeight();

        for (ScreenLabel label : screenLabels) {
            float alpha = (float) MathHelper.clamp(1.0D - (label.distance / Math.max(32.0D, m.maxDistance)) * 0.20D, 0.75D, 1.0D);
            float textSize = 6.0F * MathHelper.clamp(m.markerScale, 0.8F, 1.6F);
            float textWidth = event.renderer().measureText(FontRegistry.INTER_MEDIUM, label.text, textSize).width;
            float padX = 7.0F;
            float padY = 4.0F;
            float dotArea = 8.0F;
            float boxW = textWidth + padX * 2.0F + dotArea;
            float boxH = textSize + padY * 2.0F;
            float x = (float) (label.x - boxW / 2.0F);
            float y = (float) (label.y - boxH / 2.0F);

            x = MathHelper.clamp(x, 4.0F, screenW - boxW - 4.0F);
            y = MathHelper.clamp(y, 4.0F, screenH - boxH - 4.0F);

            int bg = withAlpha(0x0A0A10, (int) (185 * alpha));
            int border = withAlpha(label.accent, (int) (170 * alpha));
            int glow = withAlpha(label.accent, (int) (45 * alpha));
            int dot = withAlpha(label.accent, (int) (255 * alpha));
            int text = withAlpha(label.textColor, (int) (255 * alpha));

            context.fill((int) x - 1, (int) y - 1, (int) (x + boxW) + 1, (int) (y + boxH) + 1, glow);
            context.fill((int) x, (int) y, (int) (x + boxW), (int) (y + boxH), bg);
            context.fill((int) x, (int) y, (int) (x + boxW), (int) y + 1, border);
            context.fill((int) x, (int) (y + boxH) - 1, (int) (x + boxW), (int) (y + boxH), border);
            context.fill((int) x, (int) y, (int) x + 1, (int) (y + boxH), border);
            context.fill((int) (x + boxW) - 1, (int) y, (int) (x + boxW), (int) (y + boxH), border);
            context.fill((int) (x + 5.0F), (int) (y + boxH / 2.0F - 2.0F), (int) (x + 9.0F), (int) (y + boxH / 2.0F + 2.0F), dot);

            event.renderer().text(FontRegistry.INTER_MEDIUM, x + padX + dotArea, y + padY + textSize * 0.82F, textSize, label.text, text);
        }
    }

    private static String safeName(String name) {
        if (name == null || name.isBlank()) return "Метка";
        return name.trim();
    }

    private static String formatDistance(double distance) {
        if (distance >= 1000.0D) {
            return String.format(java.util.Locale.US, "%.1fkm", distance / 1000.0D);
        }
        return (int) Math.round(distance) + "m";
    }

    private static int withAlpha(int color, int alpha) {
        return (MathHelper.clamp(alpha, 0, 255) << 24) | (color & 0x00FFFFFF);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static final class ScreenLabel {
        final double x;
        final double y;
        final String text;
        final int textColor;
        final int accent;
        final double distance;

        private ScreenLabel(double x, double y, String text, int textColor, int accent, double distance) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.textColor = textColor;
            this.accent = accent;
            this.distance = distance;
        }
    }
}
