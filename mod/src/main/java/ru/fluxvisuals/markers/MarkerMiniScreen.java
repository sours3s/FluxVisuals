package ru.fluxvisuals.markers;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import ru.fluxvisuals.ui.fluxgui.module.render.Markers;
import ru.fluxvisuals.ui.fluxgui.module.render.Markers$MarkerData;
import ru.fluxvisuals.util.render.utils.KeyUtil;

import java.util.List;

@Environment(EnvType.CLIENT)
public class MarkerMiniScreen extends Screen {
    private static final int W = 360;
    private static final int H = 292;
    private int captureAction = -1; // 0 add,1 mini,2 menu,3 remove

    public MarkerMiniScreen() {
        super(Text.literal("Метки"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        Markers m = Markers.INSTANCE;
        m.ensureLoaded();
        int x = (this.width - W) / 2;
        int y = (this.height - H) / 2;

        context.fill(0, 0, this.width, this.height, 0x70000000);
        context.fill(x, y, x + W, y + H, 0xE6121218);
        context.fill(x, y, x + W, y + 1, 0xFF8B5CF6);
        context.fill(x, y + H - 1, x + W, y + H, 0xFF8B5CF6);
        context.fill(x, y, x + 1, y + H, 0xFF8B5CF6);
        context.fill(x + W - 1, y, x + W, y + H, 0xFF8B5CF6);

        context.drawTextWithShadow(this.textRenderer, "Метки", x + 14, y + 12, 0xFFFFFFFF);
        context.drawTextWithShadow(this.textRenderer, "Мини-меню (быстрое управление)", x + 14, y + 24, 0xFFB9B9C4);

        int btnY = y + 44;
        drawButton(context, x + 14, btnY, 160, 20, "Добавить метку [" + KeyUtil.getKey(m.addMarkerKey) + "]", mouseX, mouseY, 0xFF8B5CF6);
        drawButton(context, x + 186, btnY, 160, 20, "Удалить ближайшую [" + KeyUtil.getKey(m.removeNearestKey) + "]", mouseX, mouseY, 0xFF3A2A2A);

        int tY = y + 74;
        drawToggle(context, x + 14, tY, 160, 18, "Включено", m.enabled, mouseX, mouseY);
        drawToggle(context, x + 186, tY, 160, 18, "Через стены", m.throughWalls, mouseX, mouseY);
        drawToggle(context, x + 14, tY + 24, 160, 18, "Beam", m.beam, mouseX, mouseY);
        drawToggle(context, x + 186, tY + 24, 160, 18, "Название/дистанция", m.labels, mouseX, mouseY);
        drawToggle(context, x + 14, tY + 48, 160, 18, "Координаты", m.coordinates, mouseX, mouseY);
        drawToggle(context, x + 186, tY + 48, 160, 18, "Пульсация", m.pulse, mouseX, mouseY);

        drawButton(context, x + 14, y + 150, 160, 20, "Открыть вкладку Метки [" + KeyUtil.getKey(m.openMenuKey) + "]", mouseX, mouseY, 0xFF2E2E38);
        drawButton(context, x + 186, y + 150, 160, 20, "Хоткей мини-GUI [" + KeyUtil.getKey(m.openMiniGuiKey) + "]", mouseX, mouseY, captureAction == 1 ? 0xFF6D4BC2 : 0xFF2E2E38);

        drawButton(context, x + 14, y + 176, 106, 18, "Бинд: добавить", mouseX, mouseY, captureAction == 0 ? 0xFF6D4BC2 : 0xFF2A2A32);
        drawButton(context, x + 126, y + 176, 106, 18, "Бинд: меню", mouseX, mouseY, captureAction == 2 ? 0xFF6D4BC2 : 0xFF2A2A32);
        drawButton(context, x + 238, y + 176, 108, 18, "Бинд: удалить", mouseX, mouseY, captureAction == 3 ? 0xFF6D4BC2 : 0xFF2A2A32);

        context.drawTextWithShadow(this.textRenderer, "Ближайшие метки:", x + 14, y + 204, 0xFFD6D6DE);
        List<Markers$MarkerData> list = m.getMarkers();
        int rowY = y + 218;
        if (list.isEmpty()) {
            context.drawTextWithShadow(this.textRenderer, "Нет меток. Нажми 'Добавить метку'.", x + 14, rowY, 0xFF8E8E98);
        } else {
            int max = Math.min(list.size(), 3);
            for (int i = 0; i < max; i++) {
                Markers$MarkerData mm = list.get(i);
                String line = (i + 1) + ". " + mm.getName() + "  (" + (int) mm.getX() + ", " + (int) mm.getY() + ", " + (int) mm.getZ() + ")";
                context.drawTextWithShadow(this.textRenderer, trim(line, 38), x + 14, rowY + i * 18, 0xFFEAEAF2);
                drawButton(context, x + 300, rowY + i * 18 - 3, 46, 14, "X", mouseX, mouseY, 0xFF5A2D2D);
            }
        }

        String hint = captureAction >= 0 ? "Нажми клавишу для бинда... (Esc - отмена)" : "Esc - закрыть";
        context.drawTextWithShadow(this.textRenderer, hint, x + 14, y + H - 16, captureAction >= 0 ? 0xFFFFD27A : 0xFF9A9AA6);
    }

    private void drawButton(DrawContext ctx, int x, int y, int w, int h, String text, int mx, int my, int color) {
        boolean hover = mx >= x && mx <= x + w && my >= y && my <= y + h;
        ctx.fill(x, y, x + w, y + h, hover ? brighten(color) : color);
        ctx.fill(x, y, x + w, y + 1, 0x40FFFFFF);
        ctx.fill(x, y + h - 1, x + w, y + h, 0x40000000);
        String t = trim(text, Math.max(6, (w - 8) / 6));
        int tw = this.textRenderer.getWidth(t);
        ctx.drawTextWithShadow(this.textRenderer, t, x + (w - tw) / 2, y + (h - 8) / 2, 0xFFFFFFFF);
    }

    private void drawToggle(DrawContext ctx, int x, int y, int w, int h, String label, boolean on, int mx, int my) {
        boolean hover = mx >= x && mx <= x + w && my >= y && my <= y + h;
        ctx.fill(x, y, x + w, y + h, hover ? 0xFF2A2A33 : 0xFF1E1E26);
        int boxX = x + w - 20;
        int boxY = y + 3;
        ctx.fill(boxX, boxY, boxX + 12, boxY + 12, on ? 0xFF8B5CF6 : 0xFF444450);
        ctx.drawTextWithShadow(this.textRenderer, trim(label, 20), x + 6, y + 5, 0xFFE6E6EE);
    }

    private static int brighten(int c) {
        int a = (c >>> 24) & 255;
        int r = Math.min(255, ((c >> 16) & 255) + 20);
        int g = Math.min(255, ((c >> 8) & 255) + 20);
        int b = Math.min(255, (c & 255) + 20);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static String trim(String s, int maxChars) {
        if (s == null) return "";
        if (s.length() <= maxChars) return s;
        return s.substring(0, Math.max(0, maxChars - 1)) + "…";
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = (double) click.comp_4798();
        double mouseY = (double) click.comp_4799();
        int button = click.button();
        if (button != 0) return super.mouseClicked(click, doubled);
        Markers m = Markers.INSTANCE;
        MinecraftClient mc = MinecraftClient.getInstance();
        int x = (this.width - W) / 2;
        int y = (this.height - H) / 2;

        if (hit(mouseX, mouseY, x + 14, y + 44, 160, 20)) { MarkerSystem.addMarkerHere(mc); return true; }
        if (hit(mouseX, mouseY, x + 186, y + 44, 160, 20)) { MarkerSystem.removeNearest(mc); return true; }

        int tY = y + 74;
        if (hit(mouseX, mouseY, x + 14, tY, 160, 18)) { m.enabled = !m.enabled; m.save(); return true; }
        if (hit(mouseX, mouseY, x + 186, tY, 160, 18)) { m.throughWalls = !m.throughWalls; m.save(); return true; }
        if (hit(mouseX, mouseY, x + 14, tY + 24, 160, 18)) { m.beam = !m.beam; m.save(); return true; }
        if (hit(mouseX, mouseY, x + 186, tY + 24, 160, 18)) { m.labels = !m.labels; m.save(); return true; }
        if (hit(mouseX, mouseY, x + 14, tY + 48, 160, 18)) { m.coordinates = !m.coordinates; m.save(); return true; }
        if (hit(mouseX, mouseY, x + 186, tY + 48, 160, 18)) { m.pulse = !m.pulse; m.save(); return true; }

        if (hit(mouseX, mouseY, x + 14, y + 150, 160, 20)) { MarkerSystem.openMarksTab(mc); return true; }
        if (hit(mouseX, mouseY, x + 186, y + 150, 160, 20)) { captureAction = 1; return true; }
        if (hit(mouseX, mouseY, x + 14, y + 176, 106, 18)) { captureAction = 0; return true; }
        if (hit(mouseX, mouseY, x + 126, y + 176, 106, 18)) { captureAction = 2; return true; }
        if (hit(mouseX, mouseY, x + 238, y + 176, 108, 18)) { captureAction = 3; return true; }

        List<Markers$MarkerData> list = m.getMarkers();
        int rowY = y + 218;
        int max = Math.min(list.size(), 3);
        for (int i = 0; i < max; i++) {
            if (hit(mouseX, mouseY, x + 300, rowY + i * 18 - 3, 46, 14)) {
                m.removeMarker(i);
                return true;
            }
        }

        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.comp_4795();
        if (captureAction >= 0) {
            if (key == 256) { // ESC cancels capture
                captureAction = -1;
                return true;
            }
            Markers m = Markers.INSTANCE;
            if (captureAction == 0) m.addMarkerKey = key;
            else if (captureAction == 1) m.openMiniGuiKey = key;
            else if (captureAction == 2) m.openMenuKey = key;
            else if (captureAction == 3) m.removeNearestKey = key;
            m.save();
            captureAction = -1;
            return true;
        }
        return super.keyPressed(input);
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
