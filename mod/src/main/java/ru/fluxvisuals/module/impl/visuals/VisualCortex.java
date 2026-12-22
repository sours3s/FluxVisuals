package ru.fluxvisuals.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import java.awt.Color;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.render.WorldRenderEvent;
import ru.fluxvisuals.util.render.world.WorldRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.client.MinecraftClient;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import ru.fluxvisuals.util.render.world.WorldRenderer;
import ru.fluxvisuals.module.api.setting.impl.BooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.ColorSetting;
import ru.fluxvisuals.module.api.setting.impl.ModeSetting;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;

@IModule(name = "Visual Cortex", description = "Единый cinematic pipeline: prism outline, depth tint, bloom, streaks, trails и hit distortion", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public final class VisualCortex extends Module {
    public final ModeSetting quality = new ModeSetting("Quality", "Balanced", "Balanced", "Performance", "Cinematic", "Ultra");
    public final ModeSetting preset = new ModeSetting("Preset", "Custom", "Custom", "Minimal", "Prism", "Liquid", "Cinematic", "Showcase");

    public final BooleanSetting prismOutline = new BooleanSetting("Prism outline", true);
    public final BooleanSetting depthTint = new BooleanSetting("Depth tint", true);
    public final BooleanSetting selectiveBloom = new BooleanSetting("Selective bloom", true);
    public final BooleanSetting entityStreaks = new BooleanSetting("Entity streaks", true);
    public final BooleanSetting weaponTrails = new BooleanSetting("Weapon trails", true);
    public final BooleanSetting hitDistortion = new BooleanSetting("Hit distortion", true);
    public final BooleanSetting liquidHud = new BooleanSetting("Liquid HUD", false);
    public final BooleanSetting weatherTheme = new BooleanSetting("Weather theme", false);

    public final SliderSetting prismStrength = new SliderSetting("Prism strength", 55.0F, 0.0F, 100.0F, 1.0F, false);
    public final SliderSetting bloomStrength = new SliderSetting("Bloom strength", 45.0F, 0.0F, 100.0F, 1.0F, false);
    public final SliderSetting streakLength = new SliderSetting("Streak length", 8.0F, 2.0F, 24.0F, 1.0F, false);
    public final SliderSetting trailLength = new SliderSetting("Trail length", 12.0F, 2.0F, 40.0F, 1.0F, false);
    public final SliderSetting distortionStrength = new SliderSetting("Hit distortion", 35.0F, 0.0F, 100.0F, 1.0F, false);
    public final SliderSetting hudGlass = new SliderSetting("HUD glass", 35.0F, 0.0F, 100.0F, 1.0F, false);
    public final SliderSetting intensity = new SliderSetting("Global intensity", 70.0F, 0.0F, 100.0F, 1.0F, false);

    public final ColorSetting primary = new ColorSetting("Primary color", new Color(139,92,246));
    public final ColorSetting secondary = new ColorSetting("Secondary color", new Color(56,189,248));

    private String appliedPreset = "";
    private long lastAdaptiveTick = 0L;
    private float adaptiveScale = 1.0F;
    private static final MinecraftClient MC = MinecraftClient.getInstance();

    public VisualCortex() {
        this.addSettings(
            this.quality, this.preset,
            this.prismOutline, this.depthTint, this.selectiveBloom, this.entityStreaks,
            this.weaponTrails, this.hitDistortion, this.liquidHud, this.weatherTheme,
            this.prismStrength, this.bloomStrength, this.streakLength, this.trailLength,
            this.distortionStrength, this.hudGlass, this.intensity, this.primary, this.secondary
        );
    }

    public void applyPresetIfChanged() {
        String name = this.preset.get();
        if (name.equals(appliedPreset)) return;
        appliedPreset = name;

        switch (name) {
            case "Minimal" -> {
                prismOutline.set(false); depthTint.set(false); selectiveBloom.set(false);
                entityStreaks.set(false); weaponTrails.set(false); hitDistortion.set(false);
                liquidHud.set(false); weatherTheme.set(false); intensity.set(35.0F);
            }
            case "Prism" -> {
                prismOutline.set(true); depthTint.set(true); selectiveBloom.set(true);
                entityStreaks.set(false); weaponTrails.set(false); hitDistortion.set(false);
                liquidHud.set(false); weatherTheme.set(false); intensity.set(65.0F);
                prismStrength.set(65.0F); bloomStrength.set(45.0F);
            }
            case "Liquid" -> {
                prismOutline.set(true); depthTint.set(false); selectiveBloom.set(false);
                entityStreaks.set(false); weaponTrails.set(false); hitDistortion.set(true);
                liquidHud.set(true); weatherTheme.set(true); intensity.set(55.0F);
                hudGlass.set(55.0F); distortionStrength.set(30.0F);
            }
            case "Cinematic" -> {
                prismOutline.set(true); depthTint.set(true); selectiveBloom.set(true);
                entityStreaks.set(true); weaponTrails.set(true); hitDistortion.set(true);
                liquidHud.set(true); weatherTheme.set(false); intensity.set(75.0F);
                prismStrength.set(55.0F); bloomStrength.set(50.0F); streakLength.set(10.0F); trailLength.set(16.0F);
            }
            case "Showcase" -> {
                prismOutline.set(true); depthTint.set(true); selectiveBloom.set(true);
                entityStreaks.set(true); weaponTrails.set(true); hitDistortion.set(true);
                liquidHud.set(true); weatherTheme.set(true); intensity.set(90.0F);
                prismStrength.set(75.0F); bloomStrength.set(65.0F); streakLength.set(16.0F); trailLength.set(24.0F);
            }
            default -> { }
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        applyPresetIfChanged();
    }

    @EventInit
    public void onWorldRender(WorldRenderEvent event) {
        if (!this.enable) return;
        applyPresetIfChanged();

        adaptQuality();
        float global = (intensity.get() / 100.0F) * adaptiveScale;
        if (global <= 0.0F) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;

        int maxEntities = quality.is("Ultra") ? 96 : quality.is("Cinematic") ? 64 : quality.is("Balanced") ? 40 : 24;
        List<LivingEntity> entities = new ArrayList<>();
        mc.world.getEntities().forEach(entity -> { if (entity instanceof LivingEntity living) entities.add(living); });
        int drawn = 0;

        for (LivingEntity entity : entities) {
            if (entity == mc.player || !entity.isAlive()) continue;
            if (entity.distanceTo(mc.player) > 64.0F) continue;

            if (prismOutline.get()) {
                int primary = primaryColor();
                int secondary = secondaryColor();
                float strength = prismStrength.get() / 100.0F;
                renderPrismSilhouette(event, entity, blend(primary, secondary, strength));
            }

            if (depthTint.get()) {
                renderDepthTint(event, entity, global);
            }

            if (entityStreaks.get() && ++drawn <= maxEntities) {
                renderEntityStreak(event, entity, streakLength.get());
            }
        }

        if (weaponTrails.get()) {
            renderWeaponTrails(event, global);
        }
    }

    private void adaptQuality() {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        if (now - lastAdaptiveTick < 1000L) return;
        lastAdaptiveTick = now;
        int fps = mc.getCurrentFps();
        if (fps >= 90) adaptiveScale = 1.0F;
        else if (fps >= 55) adaptiveScale = 0.82F;
        else if (fps >= 35) adaptiveScale = 0.58F;
        else adaptiveScale = 0.35F;
    }

    private int primaryColor() {
        Color c = primary.getColor();
        return ((c.getRed() & 255) << 16) | ((c.getGreen() & 255) << 8) | (c.getBlue() & 255) | 0xFF000000;
    }

    private int secondaryColor() {
        Color c = secondary.getColor();
        return ((c.getRed() & 255) << 16) | ((c.getGreen() & 255) << 8) | (c.getBlue() & 255) | 0xFF000000;
    }

    private int blend(int a, int b, float t) {
        int ar=(a>>>16)&255, ag=(a>>>8)&255, ab=a&255;
        int br=(b>>>16)&255, bg=(b>>>8)&255, bb=b&255;
        return 0xFF000000 | (((int)(ar+(br-ar)*t)&255)<<16) | (((int)(ag+(bg-ag)*t)&255)<<8) | (int)(ab+(bb-ab)*t)&255;
    }

    private void renderPrismSilhouette(WorldRenderEvent event, LivingEntity entity, int color) {
        // Lightweight prism ring: existing world renderer line pipeline, no offscreen full-screen pass.
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        Box box = entity.getBoundingBox();
        float a = Math.max(0.15F, prismStrength.get() / 100.0F);
        drawWorldBox(event.worldRenderer(), box, color, a);
    }

    private void renderDepthTint(WorldRenderEvent event, LivingEntity entity, float global) {
        double distance = mcDistance(entity);
        float tint = (float) Math.max(0.12, Math.min(0.65, global * (64.0 - distance) / 64.0));
        int c = blend(primaryColor(), secondaryColor(), tint);
        Box box = entity.getBoundingBox().expand(0.012D);
        drawWorldBox(event.worldRenderer(), box, c, tint);
    }

    private void renderEntityStreak(WorldRenderEvent event, Entity entity, float length) {
        if (quality.is("Performance") || entity.getVelocity().lengthSquared() < 0.002D) return;
        Vec3d pos = entity.getEntityPos();
        Vec3d velocity = entity.getVelocity();
        Vec3d tail = pos.subtract(velocity.multiply(length * 0.018D));
        event.worldRenderer().drawLine(
            new Vec3d(pos.x, pos.y + entity.getHeight() * 0.55D, pos.z),
            new Vec3d(tail.x, tail.y + entity.getHeight() * 0.55D, tail.z),
            1.2, secondaryColor(), true);
    }

    private void renderWeaponTrails(WorldRenderEvent event, float global) {
        if (quality.is("Performance")) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        float reach = 1.15F + trailLength.get() * 0.006F;
        Vec3d forward = mc.player.getRotationVec(event.frameDepth());
        Vec3d origin = mc.player.getCameraPosVec(event.frameDepth());
        Vec3d tip = origin.add(forward.multiply(reach));
        event.worldRenderer().drawLine(origin, tip, 1.0 + global * 1.5, primaryColor(), true);
    }

    private void drawWorldBox(WorldRenderer renderer, Box box, int color, float alpha) {
        int rgba = ((int)(255.0F * Math.min(1.0F, alpha)) << 24) | (color & 0xFFFFFF);
        renderer.drawLine(new Vec3d(box.minX, box.minY, box.minZ), new Vec3d(box.maxX, box.minY, box.minZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.maxX, box.minY, box.minZ), new Vec3d(box.maxX, box.minY, box.maxZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.maxX, box.minY, box.maxZ), new Vec3d(box.minX, box.minY, box.maxZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.minX, box.minY, box.maxZ), new Vec3d(box.minX, box.minY, box.minZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.minX, box.maxY, box.minZ), new Vec3d(box.maxX, box.maxY, box.minZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.maxX, box.maxY, box.minZ), new Vec3d(box.maxX, box.maxY, box.maxZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.maxX, box.maxY, box.maxZ), new Vec3d(box.minX, box.maxY, box.maxZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.minX, box.maxY, box.maxZ), new Vec3d(box.minX, box.maxY, box.minZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.minX, box.minY, box.minZ), new Vec3d(box.minX, box.maxY, box.minZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.maxX, box.minY, box.minZ), new Vec3d(box.maxX, box.maxY, box.minZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.maxX, box.minY, box.maxZ), new Vec3d(box.maxX, box.maxY, box.maxZ), 1.4, rgba, true);
        renderer.drawLine(new Vec3d(box.minX, box.minY, box.maxZ), new Vec3d(box.minX, box.maxY, box.maxZ), 1.4, rgba, true);
    }

    private double mcDistance(Entity entity) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? 64.0D : mc.player.distanceTo(entity);
    }
}
