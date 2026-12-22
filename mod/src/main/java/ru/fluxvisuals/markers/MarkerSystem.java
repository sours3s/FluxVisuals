package ru.fluxvisuals.markers;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.impl.EventScreen;
import ru.fluxvisuals.event.input.KeyInputEvent;
import ru.fluxvisuals.event.render.WorldRenderEvent;
import ru.fluxvisuals.module.impl.visuals.esp.EspProjection;
import ru.fluxvisuals.ui.clickgui.FluxClickGuiScreen;
import ru.fluxvisuals.ui.fluxgui.client.gui.screen.ClickGui;
import ru.fluxvisuals.ui.fluxgui.command.CommandManager;
import ru.fluxvisuals.ui.fluxgui.module.Category;
import ru.fluxvisuals.ui.fluxgui.module.render.Markers;
import ru.fluxvisuals.ui.fluxgui.module.render.Markers$MarkerData;
import ru.fluxvisuals.util.render.text.FontRegistry;
import ru.fluxvisuals.util.render.world.WorldRenderer;

@Environment(EnvType.CLIENT)
public final class MarkerSystem {
    public static final MarkerSystem INSTANCE = new MarkerSystem();
    private final EspProjection projection = new EspProjection();
    private final List<ScreenLabel> screenLabels = new ArrayList<>();

    private MarkerSystem() {}

    @EventInit(ru.fluxvisuals.event.Priority.HIGH)
    public void onKeyPress(KeyInputEvent event) {
        // KeyboardMixin уже отфильтровывает открытые экраны и вызывает событие только на нажатии,
        // но проверка action защищает от автоповтора при зажатии клавиши.
        if (event.action() != 1) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.currentScreen != null || mc.player == null) return;

        Markers m = Markers.INSTANCE;
        m.ensureLoaded();
        int key = event.key();

        if (m.addMarkerKey > 0 && key == m.addMarkerKey) {
            event.cancel();
            addMarkerHere(mc);
        } else if (m.removeNearestKey > 0 && key == m.removeNearestKey) {
            event.cancel();
            removeNearest(mc);
        } else if (m.openMiniGuiKey > 0 && key == m.openMiniGuiKey) {
            event.cancel();
            mc.setScreen(new MarkerMiniScreen());
            if (mc.mouse != null) mc.mouse.unlockCursor();
        } else if (m.openMenuKey > 0 && key == m.openMenuKey) {
            event.cancel();
            openMarksTab(mc);
        }
    }

    public static void openMarksTab(MinecraftClient mc) {
        ClickGui.selectedCategory = Category.MARKS;
        mc.setScreen(new FluxClickGuiScreen());
        if (mc.mouse != null) mc.mouse.unlockCursor();
    }

    public static void addMarkerHere(MinecraftClient mc) {
        if (mc.player == null) return;
        Markers m = Markers.INSTANCE;
        m.ensureLoaded();
        Vec3d pos = mc.player.getEntityPos();
        int accent = m.defaultColor != 0 ? m.defaultColor : 0xFF8B5CF6;
        String name = "Метка " + (m.getMarkers().size() + 1);
        m.addMarker(new Markers$MarkerData(
            name, pos.x, pos.y, pos.z,
            'a', accent, 0xFFFFFFFF, 0xFFFFFFFF,
            255, clamp(m.markerScale, 0.9F, 2.25F), withAlpha(0x08080C, 200)
        ));
        CommandManager.addChatMessage("§d[Метки] §f" + name + " §7добавлена (" + (int) pos.x + ", " + (int) pos.y + ", " + (int) pos.z + ")");
    }

    public static void removeNearest(MinecraftClient mc) {
        if (mc.player == null) return;
        Markers m = Markers.INSTANCE;
        List<Markers$MarkerData> markers = m.getMarkers();
        if (markers.isEmpty()) {
            CommandManager.addChatMessage("§d[Метки] §7Нет меток для удаления");
            return;
        }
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
            String name = safeName(markers.get(nearestIndex).getName());
            m.removeMarker(nearestIndex);
            CommandManager.addChatMessage("§d[Метки] §f" + name + " §7удалена");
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
        Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();
        WorldRenderer wr = event.worldRenderer();
        boolean throughWalls = m.throughWalls;

        for (Markers$MarkerData marker : m.getMarkers()) {
            Vec3d pos = new Vec3d(marker.getX(), marker.getY(), marker.getZ());
            double distance = camera.distanceTo(pos);
            if (distance > Math.max(16.0F, m.maxDistance)) continue;

            int accent = marker.getIconBackgroundColor() != 0 ? marker.getIconBackgroundColor() : (m.defaultColor != 0 ? m.defaultColor : 0xFF8B5CF6);
            int textColor = marker.getTextColor() != 0 ? marker.getTextColor() : 0xFFFFFFFF;
            int beamColor = withAlpha(accent, 200);
            int lineColor = withAlpha(accent, 255);
            double h = Math.max(2.0F, m.beamHeight);

            // Наземный ромб и крест — метка видна даже если beam выключен
            double r = 0.55D * scale;
            Vec3d n = pos.add(0.0D, 0.06D, 0.0D);
            drawLoop(wr, new Vec3d[]{
                n.add(0.0D, 0.0D, -r), n.add(r, 0.0D, 0.0D),
                n.add(0.0D, 0.0D, r), n.add(-r, 0.0D, 0.0D)
            }, 2.2D, lineColor, throughWalls);
            wr.drawLine(n.add(-r * 0.45D, 0.0D, 0.0D), n.add(r * 0.45D, 0.0D, 0.0D), 1.6D, lineColor, throughWalls);
            wr.drawLine(n.add(0.0D, 0.0D, -r * 0.45D), n.add(0.0D, 0.0D, r * 0.45D), 1.6D, lineColor, throughWalls);

            if (m.beam) {
                Vec3d top = pos.add(0.0D, h, 0.0D);
                wr.drawLine(pos, top, 2.2D * scale, beamColor, throughWalls);
                wr.drawLine(pos.add(0.0D, h - 0.2D, 0.0D), top, 4.0D * scale, withAlpha(accent, 110), throughWalls);
                Vec3d diamondCenter = pos.add(0.0D, h * 0.55D, 0.0D);
                double dr = 0.42D * scale;
                Vec3d[] diamond = new Vec3d[]{
                    diamondCenter.add(0.0D, dr, 0.0D), diamondCenter.add(dr, 0.0D, 0.0D),
                    diamondCenter.add(0.0D, -dr, 0.0D), diamondCenter.add(-dr, 0.0D, 0.0D)
                };
                drawLoop(wr, diamond, 2.0D, lineColor, throughWalls);
                // Крест на вершине луча
                wr.drawLine(top.add(-0.32D * scale, 0.0D, 0.0D), top.add(0.32D * scale, 0.0D, 0.0D), 2.0D, lineColor, throughWalls);
                wr.drawLine(top.add(0.0D, 0.0D, -0.32D * scale), top.add(0.0D, 0.0D, 0.32D * scale), 2.0D, lineColor, throughWalls);
            }

            if (m.labels) {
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

    private static void drawLoop(WorldRenderer wr, Vec3d[] points, double width, int color, boolean throughWalls) {
        for (int i = 0; i < points.length; i++) {
            wr.drawLine(points[i], points[(i + 1) % points.length], width, color, throughWalls);
        }
    }

    @EventInit
    public void onScreen(EventScreen event) {
        Markers m = Markers.INSTANCE;
        if (!m.enabled || !m.labels || screenLabels.isEmpty()) return;
        DrawContext context = event.drawContext();
        int frameW = event.viewportWidth();
        int frameH = event.viewportHeight();
        // EspProjection возвращает координаты в логических пикселях (framebuffer / SCALE),
        // а DrawContext и Renderer2D рисуют в пикселях framebuffer.
        float scale = EspProjection.SCALE;

        for (ScreenLabel label : screenLabels) {
            float alpha = (float) MathHelper.clamp(1.0D - (label.distance / Math.max(32.0D, m.maxDistance)) * 0.20D, 0.75D, 1.0D);
            float textSize = 22.0F * MathHelper.clamp(m.markerScale, 0.8F, 1.6F); // Renderer2D делит size на 2
            float textWidth = event.renderer().measureText(FontRegistry.INTER_MEDIUM, label.text, textSize).width;
            float padX = 12.0F;
            float padY = 7.0F;
            float dotArea = 16.0F;
            float boxW = textWidth + padX * 2.0F + dotArea;
            float boxH = textSize * 0.62F + padY * 2.0F;
            float x = (float) (label.x * scale - boxW / 2.0F);
            float y = (float) (label.y * scale - boxH / 2.0F);

            x = MathHelper.clamp(x, 6.0F, Math.max(6.0F, frameW - boxW - 6.0F));
            y = MathHelper.clamp(y, 6.0F, Math.max(6.0F, frameH - boxH - 6.0F));

            int bg = withAlpha(0x0A0A10, (int) (205 * alpha));
            int border = withAlpha(label.accent, (int) (200 * alpha));
            int glow = withAlpha(label.accent, (int) (55 * alpha));
            int dot = withAlpha(label.accent, (int) (255 * alpha));
            int text = withAlpha(label.textColor, (int) (255 * alpha));

            context.fill((int) x - 2, (int) y - 2, (int) (x + boxW) + 2, (int) (y + boxH) + 2, glow);
            context.fill((int) x, (int) y, (int) (x + boxW), (int) (y + boxH), bg);
            context.fill((int) x, (int) y, (int) (x + boxW), (int) y + 2, border);
            context.fill((int) x, (int) (y + boxH) - 2, (int) (x + boxW), (int) (y + boxH), border);
            context.fill((int) x, (int) y, (int) x + 2, (int) (y + boxH), border);
            context.fill((int) (x + boxW) - 2, (int) y, (int) (x + boxW), (int) (y + boxH), border);
            float dotY = y + boxH / 2.0F;
            context.fill((int) (x + padX), (int) (dotY - 4.0F), (int) (x + padX + 8.0F), (int) (dotY + 4.0F), dot);

            event.renderer().text(FontRegistry.INTER_MEDIUM, x + padX + dotArea, y + padY + textSize * 0.36F, textSize, label.text, text);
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
