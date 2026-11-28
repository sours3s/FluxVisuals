package ru.fluxvisuals.module.impl.visuals.esp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Vector4d;
import ru.fluxvisuals.config.friend.FriendManager;
import ru.fluxvisuals.module.impl.visuals.ESP;
import ru.fluxvisuals.ui.gui.clickgui.externall.render.ItemRender;
import ru.fluxvisuals.util.render.core.Renderer2D;
import ru.fluxvisuals.util.render.text.FontObject;
import ru.fluxvisuals.util.render.text.FontRegistry;

/** 2D-лейблы ESP: компактные плашки, полоски здоровья и предметы. */
@Environment(EnvType.CLIENT)
public final class EspLabels {
   private static final float FONT_SIZE = 5.5F;
   private static final EquipmentSlot[] ARMOR = {
         EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
   };
   private static final TypeFilter<Entity, ItemEntity> ITEMS = TypeFilter.instanceOf(ItemEntity.class);
   private static final Comparator<Target> PRIORITY = Comparator.comparing((Target t) -> !t.focused)
         .thenComparingInt(t -> (int) (t.distance * 0.5F)).thenComparingInt(t -> t.player.getId());
   private static final Pattern FORMATTING = Pattern.compile("(?i)\\u00a7[0-9a-fk-or]");
   private static final String[] HP_CACHE = new String[256];
   private static final String[] EXTRA_HP_CACHE = new String[128];
   private static final String[] METER_CACHE = new String[512];

   static {
      for (int i = 0; i < HP_CACHE.length; i++) {
         HP_CACHE[i] = i + "hp";
      }
      for (int i = 0; i < EXTRA_HP_CACHE.length; i++) {
         EXTRA_HP_CACHE[i] = "+" + i;
      }
      for (int i = 0; i < METER_CACHE.length; i++) {
         METER_CACHE[i] = i + "m";
      }
   }

   private final ESP module;
   private final MinecraftClient mc = MinecraftClient.getInstance();
   private final Map<UUID, Target> tracked = new HashMap<>();
   private final List<Target> targets = new ArrayList<>();
   private final List<ItemEntity> items = new ArrayList<>();
   private final Map<Integer, EspLabelLayout.Slot> itemSlots = new HashMap<>();
   private final EspLabelLayout layout = new EspLabelLayout();
   private final EspProjection projection = new EspProjection();
   private final Vector4d projected = new Vector4d();
   private final Set<String> enchantNames = new LinkedHashSet<>();
   private int stamp;
   private long lastFrame;
   private float frameDelta;
   private Target focus;
   private boolean healthOn, distanceOn, namesOn, armorOn, handsOn, enchantsOn, effectsOn, consumeOn, playersOn, itemsOn;

   public EspLabels(ESP module) {
      this.module = module;
   }

   public void updateMatrices(Matrix4f positionMatrix, Matrix4f projectionMatrix) {
      this.projection.update(positionMatrix, projectionMatrix);
   }

   public void clear() {
      this.tracked.clear();
      this.targets.clear();
      this.items.clear();
      this.itemSlots.clear();
      this.layout.begin(0.0F, 0.0F, 1.0F);
      this.focus = null;
      this.lastFrame = 0L;
   }

   public boolean hidesLabel(Entity entity) {
      if (!module.enable || mc.options.hudHidden || !playersOn && !itemsOn) {
         return false;
      }
      if (entity instanceof PlayerEntity player) {
         return namesOn && shouldRender(player);
      }
      return entity instanceof ItemEntity item && itemsOn && inRange(item);
   }

   private void refreshFlags() {
      healthOn = module.parts.isSelected("Здоровье");
      distanceOn = module.parts.isSelected("Дистанция");
      namesOn = module.parts.isSelected("Ники");
      armorOn = module.parts.isSelected("Броня");
      handsOn = module.parts.isSelected("Предметы в руках");
      enchantsOn = module.parts.isSelected("Зачарования");
      effectsOn = module.parts.isSelected("Эффекты");
      consumeOn = module.parts.isSelected("Потребление");
      playersOn = module.entityType.get("Игроки") || module.entityType.get("Себя");
      itemsOn = module.entityType.get("Предметы");
   }

   public void tick() {
      refreshFlags();
      if (mc.world == null || mc.player == null) {
         clear();
         return;
      }
      Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();
      stamp++;
      if (playersOn) {
         for (PlayerEntity player : mc.world.getPlayers()) {
            if (!shouldRender(player)) {
               continue;
            }
            Target target = tracked.get(player.getUuid());
            if (target == null || target.player != player) {
               target = new Target(player);
               tracked.put(player.getUuid(), target);
            }
            target.stamp = stamp;
            target.visible = canSee(player);
            refresh(target);
            if ((stamp + player.getId()) % 5 == 0 || target.enchants == null) {
               target.enchants = enchantsOn ? enchantments(player) : "";
               target.effects = effectsOn ? effects(player) : "";
            }
         }
      }
      tracked.values().removeIf(target -> target.stamp != stamp);
      if (itemsOn) {
         double reach = maxReach();
         items.clear();
         mc.world.collectEntitiesByType(ITEMS, new Box(camera.x - reach, camera.y - reach, camera.z - reach,
                     camera.x + reach, camera.y + reach, camera.z + reach),
               item -> !item.isRemoved() && item.squaredDistanceTo(camera) <= reach * reach
                     && canSee(item), items);
         items.sort(Comparator.comparingDouble(item -> item.squaredDistanceTo(camera)));
         itemSlots.keySet().removeIf(id -> !(mc.world.getEntityById(id) instanceof ItemEntity item)
               || item.isRemoved() || !inRange(item) || !items.contains(item));
      } else {
         items.clear();
         itemSlots.clear();
      }
   }

   private void refresh(Target target) {
      PlayerEntity player = target.player;
      target.friend = FriendManager.isFriend(player.getName().getString());
      target.health = Math.max(0.0F, player.getHealth());
      target.maxHealth = Math.max(1.0F, player.getMaxHealth());
      int hp = (int) Math.ceil(target.health);
      target.hp = hp >= 0 && hp < HP_CACHE.length ? HP_CACHE[hp] : hp + "hp";
      target.absorption = Math.max(0.0F, player.getAbsorptionAmount());
      int extra = (int) Math.ceil(target.absorption);
      target.extraHp = target.absorption > 0.0F
            ? extra >= 0 && extra < EXTRA_HP_CACHE.length ? EXTRA_HP_CACHE[extra] : "+" + extra
            : "";
      ItemStack active = player.getActiveItem();
      if (active.isEmpty() && player.isUsingItem() && player.getActiveHand() != null) {
         active = player.getStackInHand(player.getActiveHand());
      }
      target.using = consumeOn && player.isUsingItem() && !active.isEmpty()
            && active.contains(DataComponentTypes.CONSUMABLE) ? active : ItemStack.EMPTY;
      target.name = clean(player.getName().getString());
   }

   public void draw(Renderer2D renderer, DrawContext context, int width, int height) {
      if (mc.world == null || mc.player == null || mc.options.hudHidden) {
         return;
      }
      refreshFlags();
      float screenW = width / EspProjection.SCALE;
      float screenH = height / EspProjection.SCALE;
      float scale = module.textScale.get();
      long now = System.nanoTime();
      float dt = lastFrame == 0L ? 1.0F / 60.0F
            : MathHelper.clamp((now - lastFrame) / 1_000_000_000.0F, 0.0F, 0.1F);
      lastFrame = now;
      frameDelta = dt;
      float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
      Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();

      targets.clear();
      Target candidate = null;
      float best = 144.0F;
      float held = Float.MAX_VALUE;
      for (Target target : tracked.values()) {
         target.slot.visible = false;
         target.focused = false;
         if (!shouldRender(target.player) || !target.visible
               || projection.getVector4D(target.player, tickDelta, target.box) == null) {
            continue;
         }
         double insetX = (target.box.z - target.box.x) * 0.10;
         target.box.x += insetX;
         target.box.z -= insetX;
         target.distance = (float) Math.sqrt(target.player.squaredDistanceTo(camera));
         targets.add(target);
         float dx = Math.max((float) target.box.x - screenW * 0.5F,
               Math.max(0.0F, screenW * 0.5F - (float) target.box.z));
         float dy = Math.max((float) target.box.y - screenH * 0.5F,
               Math.max(0.0F, screenH * 0.5F - (float) target.box.w));
         float score = dx * dx + dy * dy + target.distance * 0.05F;
         if (target.player == mc.targetedEntity) {
            score = -1.0F;
         }
         if (target == focus) {
            held = score;
         }
         if (score < best) {
            best = score;
            candidate = target;
         }
      }
      if (held > 225.0F || candidate != null && (best < 0.0F || best + 16.0F < held)) {
         focus = candidate;
      }
      if (focus != null) {
         focus.focused = true;
      }
      targets.sort(PRIORITY);
      layout.begin(screenW, screenH, scale);
      for (Target target : targets) {
         target.emphasis = MathHelper.lerp(MathHelper.clamp(dt * 8.0F, 0.0F, 1.0F),
               target.emphasis, target.focused ? 1.0F : 0.0F);
         float targetScale = scale * MathHelper.clamp(1.04F - target.distance * 0.003F, 0.72F, 1.0F);
         target.scale = targetScale;
         measure(renderer, target, targetScale, Math.min(126.0F * targetScale, screenW - 12.0F));
         layout.anchor(target.slot, (float) EspProjection.centerX(target.box), (float) target.box.y,
               target.slot.width, target.slot.height);
      }

      renderer.pushScale(EspProjection.SCALE);
      try {
         for (int i = targets.size() - 1; i >= 0; i--) {
            Target target = targets.get(i);
            if (healthOn && target.box.z - target.box.x >= 1.0F && target.box.w - target.box.y >= 2.0F) {
               healthBar(renderer, target, 1.0F, 255);
            }
            consumeBadge(renderer, context, target, target.scale, tickDelta, 255, now);
            if (target.slot.visible) {
               leader(renderer, target.slot, target.box, target.scale,
                     withTint(tone(target), target.focused ? 0.55F : 0.25F));
            }
         }
         if (itemsOn) {
            renderItems(renderer, context, tickDelta, scale);
         }
         for (int i = targets.size() - 1; i >= 0; i--) {
            Target target = targets.get(i);
            if (target.slot.visible) {
               drawTag(renderer, context, target, target.scale, 255);
            }
         }
      } finally {
         renderer.popScale();
      }
   }

   private boolean shouldRender(PlayerEntity player) {
      if (player.isRemoved() || !player.isAlive() || player.isSpectator()) {
         return false;
      }
      if (player == mc.player) {
         if (!module.entityType.get("Себя") || mc.options.getPerspective().isFirstPerson()) {
            return false;
         }
      } else if (!module.entityType.get("Игроки")) {
         return false;
      }
      return inRange(player);
   }

   private double maxReach() {
      int chunks = mc.options != null ? mc.options.getViewDistance().getValue() : 16;
      return Math.max(64.0, chunks * 16.0);
   }

   private boolean inRange(Entity entity) {
      if (entity instanceof PlayerEntity) {
         return true;
      }
      double reach = maxReach();
      return entity.squaredDistanceTo(mc.gameRenderer.getCamera().getCameraPos()) <= reach * reach;
   }

   /** Луч из камеры в несколько точек сущности: метка не рисуется, если её закрывает блок. */
   private boolean canSee(Entity entity) {
      if (mc.world == null || mc.player == null) {
         return false;
      }
      Camera camera = mc.gameRenderer.getCamera();
      if (camera == null) {
         return false;
      }
      Vec3d eye = camera.getCameraPos();
      Vec3d[] points = {
            new Vec3d(entity.getX(), entity.getY() + 0.1, entity.getZ()),
            entity.getBoundingBox().getCenter(),
            new Vec3d(entity.getX(), entity.getEyeY(), entity.getZ())
      };
      for (Vec3d point : points) {
         RaycastContext context = new RaycastContext(eye, point, RaycastContext.ShapeType.OUTLINE,
               RaycastContext.FluidHandling.NONE, mc.player);
         BlockHitResult hit = mc.world.raycast(context);
         if (hit.getType() == HitResult.Type.MISS || hit.getPos().squaredDistanceTo(point) < 1.0) {
            return true;
         }
      }
      return false;
   }

   private void measure(Renderer2D renderer, Target target, float scale, float maxWidth) {
      float size = FONT_SIZE * scale;
      float small = 4.9F * scale;
      float gap = 3.0F * scale;
      target.gear.clear();
      target.lines.clear();
      target.armorCount = 0;
      if (armorOn) {
         for (EquipmentSlot slot : ARMOR) {
            addGear(target, target.player.getEquippedStack(slot));
         }
         target.armorCount = target.gear.size();
      }
      if (handsOn) {
         addGear(target, target.player.getMainHandStack());
         addGear(target, target.player.getOffHandStack());
      }
      if (enchantsOn) {
         addLine(renderer, target, target.enchants, small, maxWidth);
      }
      if (effectsOn) {
         addLine(renderer, target, target.effects, small, maxWidth);
      }
      float meta = healthOn ? textWidth(renderer, target.hp, small) : 0.0F;
      if (healthOn && !target.extraHp.isEmpty()) {
         meta += textWidth(renderer, target.extraHp, small) + 1.5F * scale;
      }
      if (distanceOn) {
         int meters = Math.round(target.distance);
         target.meters = meters >= 0 && meters < METER_CACHE.length ? METER_CACHE[meters] : meters + "m";
         meta += textWidth(renderer, target.meters, small) + (healthOn ? gap : 0.0F);
      } else {
         target.meters = "";
      }
      float relation = namesOn && target.friend ? 7.0F * scale : 0.0F;
      target.clippedName = namesOn
            ? clip(renderer, target.name, Math.max(0.0F, maxWidth - meta - relation
                  - 5.5F * scale - (meta > 0.0F ? 5.0F * scale : 0.0F)), size, "…")
            : "";
      target.nameW = textWidth(renderer, target.clippedName, size) + relation;
      float content = target.nameW + meta + (target.nameW > 0.0F && meta > 0.0F ? 5.0F * scale : 0.0F);
      target.tagW = content > 0.0F ? content + 5.5F * scale : 0.0F;
      target.tagH = content > 0.0F ? Math.max(7.2F * scale, fontHeight(size)) + 2.4F * scale : 0.0F;
      boolean split = target.armorCount > 0 && target.gear.size() > target.armorCount;
      target.gearW = target.gear.isEmpty() ? 0.0F
            : (target.gear.size() * 7.6F + 2.2F + (split ? 2.2F : 0.0F)) * scale;
      target.gearH = target.gear.isEmpty() ? 0.0F : 9.8F * scale;
      target.rowH = fontHeight(small) + 2.2F * scale;
      float width = Math.max(target.tagW, target.gearW);
      for (String line : target.lines) {
         width = Math.max(width, textWidth(renderer, line, small) + 4.5F * scale);
      }
      target.slot.width = width;
      target.slot.height = target.tagH + target.gearH + target.lines.size() * target.rowH;
   }

   private static void addGear(Target target, ItemStack stack) {
      if (!stack.isEmpty()) {
         target.gear.add(stack);
      }
   }

   private void addLine(Renderer2D renderer, Target target, String text, float size, float width) {
      if (text != null && !text.isBlank()) {
         target.lines.add(clip(renderer, clean(text), width - size, size, "…"));
      }
   }

   private void consumeBadge(Renderer2D renderer, DrawContext context, Target target, float scale,
         float tickDelta, int alpha, long now) {
      if (!consumeOn || target.using.isEmpty() || !target.player.isUsingItem()) {
         return;
      }
      float w = (float) (target.box.z - target.box.x);
      float h = (float) (target.box.w - target.box.y);
      if (w < 4.0F || h < 4.0F) {
         return;
      }
      float r = 7.2F * scale;
      float cx = (float) (target.box.x + target.box.z) * 0.5F;
      float cy = (float) (target.box.y + target.box.w) * 0.5F;
      int a = (int) (alpha * 0.96F);
      renderer.rect(cx - r, cy - r, r * 2.0F, r * 2.0F, r, EspPalette.shade((int) (a * 0.75F)));
      renderer.rect(cx - r + 0.6F, cy - r + 0.6F, r * 2.0F - 1.2F, r * 2.0F - 1.2F,
            r - 0.6F, EspPalette.bg(a));
      int total = Math.max(1, target.using.getMaxUseTime(target.player));
      float elapsed = MathHelper.clamp(target.player.getItemUseTime() + tickDelta, 0.0F, total);
      float degrees = elapsed / total * 360.0F;
      renderer.circle(cx, cy, r, 0.0F, 1.0F, EspPalette.textGhost(a));
      renderer.circle(cx, cy, r - 1.3F * scale, 0.0F, 1.0F, EspPalette.bg(a));
      if (degrees > 0.1F) {
         renderer.circle(cx, cy, r, degrees * 0.5F + 90.0F, degrees / 360.0F, EspPalette.accent(a));
         renderer.circle(cx, cy, r - 1.3F * scale, degrees * 0.5F + 90.0F, degrees / 360.0F, EspPalette.bg(a));
      }
      ItemRender.drawItemWithContext(context, target.using, cx - 4.5F * scale, cy - 4.5F * scale,
            scale * 0.56F, a / 255.0F);
      int tenths = Math.max(1, (int) Math.ceil((total - elapsed) * 0.5F));
      String time = tenths / 10 + "." + tenths % 10 + "s";
      float tw = textWidth(renderer, time, 5.2F * scale) + 4.5F * scale;
      float ty = cy + r + 1.5F * scale;
      renderer.rect(cx - tw * 0.5F, ty, tw, 8.0F * scale, 1.8F * scale, EspPalette.bg(a));
      drawTop(renderer, time, cx - (tw - 4.5F * scale) * 0.5F, ty, 5.2F * scale, EspPalette.text(a));
   }

   private void healthBar(Renderer2D renderer, Target target, float scale, int alpha) {
      float x = (float) target.box.x - 2.8F * scale;
      float y = (float) target.box.y;
      float h = (float) (target.box.w - target.box.y);
      float w = 1.5F * scale;
      if (h < 6.0F * scale) {
         return;
      }
      if (x < scale) {
         x = (float) target.box.z + 1.5F * scale;
      }
      if (x + w > mc.getWindow().getFramebufferWidth() / EspProjection.SCALE) {
         return;
      }
      float ratio = MathHelper.clamp(target.health / target.maxHealth, 0.0F, 1.0F);
      if (target.visualHp < 0.0F) {
         target.visualHp = ratio;
         target.ghostHp = ratio;
      } else {
         target.visualHp = MathHelper.lerp(frameDelta * 12.0F, target.visualHp, ratio);
         if (target.ghostHp < target.visualHp) {
            target.ghostHp = target.visualHp;
         } else {
            target.ghostHp = MathHelper.lerp(frameDelta * 4.0F, target.ghostHp, target.visualHp);
         }
      }
      float r = w * 0.5F;
      renderer.rect(x - 0.5F * scale, y - 0.5F * scale, w + scale, h + scale, r + 0.5F * scale,
            EspPalette.shade((int) (alpha * 0.85F)));
      renderer.rect(x, y, w, h, r, EspPalette.inset(alpha));
      float ghostH = h * MathHelper.clamp(target.ghostHp, 0.0F, 1.0F);
      if (ghostH > 0.5F && target.ghostHp > target.visualHp + 0.005F) {
         renderer.rect(x, y + h - ghostH, w, ghostH, Math.min(r, ghostH * 0.5F),
               EspPalette.withAlpha(0xFF4860, (int) (alpha * 0.65F)));
      }
      float fillH = h * MathHelper.clamp(target.visualHp, 0.0F, 1.0F);
      if (fillH > 0.5F) {
         int top = EspPalette.health((int) target.health, (int) target.maxHealth, alpha);
         int bottom = EspPalette.health(Math.max(0, (int) (target.health - 4.0F)),
               (int) target.maxHealth, alpha);
         float fillR = Math.min(r, fillH * 0.5F);
         renderer.verticalGradient(x, y + h - fillH, w, fillH, fillR, top, bottom);
         renderer.verticalGradient(x, y + h - fillH, w, fillH, fillR,
               EspPalette.sheen((int) (alpha * 0.45F)), EspPalette.sheen(0));
         if (ratio <= 0.25F) {
            float pulse = 0.5F + 0.5F * (float) Math.sin(System.nanoTime() / 120_000_000.0);
            renderer.rect(x, y + h - fillH, w, fillH, fillR,
                  EspPalette.sheen((int) (alpha * 0.2F * pulse)));
         }
      }
      if (h > 36.0F * scale) {
         for (int i = 1; i <= 3; i++) {
            renderer.rect(x, y + h * (i / 4.0F), w, 0.5F * scale, 0.0F,
                  EspPalette.shade((int) (alpha * 0.4F)));
         }
      }
      if (target.absorption > 0.0F) {
         float extra = MathHelper.clamp(target.absorption / target.maxHealth, 0.0F, 1.0F);
         float extraH = h * extra;
         float aw = w * 0.85F;
         float ar = aw * 0.5F;
         float ax = x < (float) target.box.x ? x - (aw + 1.2F * scale) : x + w + 1.2F * scale;
         if (ax >= scale && ax + aw <= mc.getWindow().getFramebufferWidth() / EspProjection.SCALE) {
            renderer.rect(ax - 0.5F * scale, y - 0.5F * scale, aw + scale, h + scale,
                  ar + 0.5F * scale, EspPalette.shade((int) (alpha * 0.85F)));
            renderer.rect(ax, y, aw, h, ar, EspPalette.inset(alpha));
            if (extraH > 0.5F) {
               renderer.verticalGradient(ax, y + h - extraH, aw, extraH, Math.min(ar, extraH * 0.5F),
                     EspPalette.withAlpha(0xFFDF70, alpha), EspPalette.withAlpha(0xFF9E00, alpha));
            }
         }
      }
   }

   private void leader(Renderer2D renderer, EspLabelLayout.Slot slot, Vector4d box, float scale, int color) {
      float anchorX = MathHelper.clamp((float) EspProjection.centerX(box), 0.0F,
            mc.getWindow().getFramebufferWidth() / EspProjection.SCALE);
      float anchorY = MathHelper.clamp((float) (slot.below ? box.w : box.y), 0.0F,
            mc.getWindow().getFramebufferHeight() / EspProjection.SCALE);
      float endX = MathHelper.clamp(anchorX, slot.x + 2.0F * scale, slot.x + slot.width - 2.0F * scale);
      float endY = slot.below ? slot.y : slot.y + slot.height;
      if (Math.abs(anchorX - endX) < 2.0F * scale && Math.abs(anchorY - endY) < 4.5F * scale) {
         return;
      }
      float joint = (anchorY + endY) * 0.5F;
      renderer.rect(anchorX, Math.min(anchorY, joint), 0.5F * scale, Math.abs(anchorY - joint), 0.0F, color);
      renderer.rect(Math.min(anchorX, endX), joint, Math.abs(anchorX - endX) + 0.5F * scale,
            0.5F * scale, 0.0F, color);
      renderer.rect(endX, Math.min(endY, joint), 0.5F * scale, Math.abs(endY - joint), 0.0F, color);
   }

   private void drawTag(Renderer2D renderer, DrawContext context, Target target, float scale, int alpha) {
      EspLabelLayout.Slot slot = target.slot;
      float center = slot.x + slot.width * 0.5F;
      float size = FONT_SIZE * scale;
      float small = 4.9F * scale;
      float y = slot.y;
      for (String line : target.lines) {
         float width = textWidth(renderer, line, small);
         float x = center - width * 0.5F;
         renderer.rect(x - 2.2F * scale, y, width + 4.4F * scale, target.rowH - 0.6F * scale,
               1.8F * scale, EspPalette.bg((int) (alpha * 0.92F)));
         drawTop(renderer, line, x, y + scale, small, EspPalette.textDim(alpha));
         y += target.rowH;
      }
      float gearX = center - target.gearW * 0.5F + 1.4F * scale;
      boolean split = target.armorCount > 0 && target.gear.size() > target.armorCount;
      if (target.gearW > 0.0F) {
         renderer.rect(center - target.gearW * 0.5F, y, target.gearW, target.gearH - 0.6F * scale,
               1.8F * scale, EspPalette.bg((int) (alpha * 0.92F)));
      }
      for (int i = 0; i < target.gear.size(); i++) {
         if (split && i == target.armorCount) {
            gearX += 2.2F * scale;
         }
         gear(renderer, context, target.gear.get(i), gearX, y + 1.1F * scale, 6.4F * scale, alpha);
         gearX += 7.6F * scale;
      }
      y += target.gearH;
      if (target.tagH == 0.0F) {
         return;
      }
      float x = center - target.tagW * 0.5F;
      int background = EspPalette.mix(0x1C232D, 0x293440, target.emphasis * 0.6F);
      renderer.rect(x, y, target.tagW, target.tagH, 2.2F * scale,
            EspPalette.withAlpha(background, (int) (alpha * 0.95F)));
      float cursor = x + 2.75F * scale;
      if (namesOn) {
         int nameColor = target.friend ? 0x30D158 : 0xFFFFFF;
         if (target.friend) {
            drawTop(renderer, "✓", cursor, y, 5.5F * scale,
                  EspPalette.withAlpha(nameColor, alpha));
            cursor += 7.0F * scale;
         }
         drawTop(renderer, target.clippedName, cursor, y + (target.tagH - fontHeight(size)) * 0.5F,
               size, EspPalette.withAlpha(nameColor, alpha));
         cursor += textWidth(renderer, target.clippedName, size);
      }
      if (target.nameW > 0.0F && (healthOn || distanceOn)) {
         renderer.rect(cursor + 2.2F * scale, y + 2.4F * scale, 0.5F * scale,
               target.tagH - 4.8F * scale, 0.0F, EspPalette.line((int) (alpha * 0.5F)));
         cursor += 5.0F * scale;
      }
      float textY = y + (target.tagH - fontHeight(small)) * 0.5F;
      if (healthOn) {
         drawTop(renderer, target.hp, cursor, textY, small,
               EspPalette.health((int) target.health, (int) target.maxHealth, alpha));
         cursor += textWidth(renderer, target.hp, small);
         if (!target.extraHp.isEmpty()) {
            cursor += 1.5F * scale;
            drawTop(renderer, target.extraHp, cursor, textY, small, EspPalette.warn(alpha));
            cursor += textWidth(renderer, target.extraHp, small);
         }
      }
      if (distanceOn) {
         if (healthOn) {
            cursor += 3.0F * scale;
         }
         drawTop(renderer, target.meters, cursor, textY, small, EspPalette.textDim(alpha));
      }
   }

   private static void gear(Renderer2D renderer, DrawContext context, ItemStack stack, float x, float y,
         float size, int alpha) {
      ItemRender.drawItemWithContext(context, stack, x, y, size / 16.0F, alpha / 255.0F);
      if (!stack.isDamageable() || stack.getMaxDamage() <= 0) {
         return;
      }
      float ratio = MathHelper.clamp(1.0F - stack.getDamage() / (float) stack.getMaxDamage(), 0.0F, 1.0F);
      renderer.rect(x, y + size + 0.4F, size, 0.6F, EspPalette.line(alpha));
      if (ratio > 0.0F) {
         renderer.rect(x, y + size + 0.4F, size * ratio, 0.6F,
               EspPalette.health((int) (ratio * 20.0F), 20, alpha));
      }
   }

   private void renderItems(Renderer2D renderer, DrawContext context, float tickDelta, float scale) {
      int count = 0;
      float size = 5.1F * scale;
      float small = 4.6F * scale;
      for (ItemEntity item : items) {
         if (count >= 16) {
            break;
         }
         ItemStack stack = item.getStack();
         if (item.isRemoved() || stack.isEmpty() || !inRange(item)
               || projection.getVector4D(item, tickDelta, projected) == null) {
            continue;
         }
         String total = stack.getCount() > 1 ? "×" + stack.getCount() : "";
         float countW = total.isEmpty() ? 0.0F : textWidth(renderer, total, small) + 4.0F * scale;
         String name = clip(renderer, clean(stack.getName().getString()), 105.0F * scale - countW, size, "…");
         float height = Math.max(7.2F * scale, fontHeight(size)) + 2.2F * scale;
         float width = textWidth(renderer, name, size) + 13.0F * scale + countW;
         EspLabelLayout.Slot slot = itemSlots.computeIfAbsent(item.getId(), id -> new EspLabelLayout.Slot());
         if (!layout.place(slot, (float) EspProjection.centerX(projected), (float) projected.y,
               (float) projected.w, width, height)) {
            continue;
         }
         count++;
         leader(renderer, slot, projected, scale, EspPalette.textDim(80));
         renderer.rect(slot.x, slot.y, width, height, 2.2F * scale, EspPalette.bg(238));
         ItemRender.drawItemWithContext(context, stack, slot.x + 2.2F * scale,
               slot.y + (height - 6.4F * scale) * 0.5F, scale * 0.4F, 1.0F);
         drawTop(renderer, name, slot.x + 10.0F * scale,
               slot.y + (height - fontHeight(size)) * 0.5F, size, EspPalette.text(255));
         if (!total.isEmpty()) {
            drawTop(renderer, total, slot.x + width - countW + 1.5F * scale,
                  slot.y + (height - fontHeight(small)) * 0.5F, small, EspPalette.textDim(255));
         }
      }
   }

   private int tone(Target target) {
      int argb = module.color.getRGB();
      int alpha = (argb >>> 24) == 0 ? 255 : argb >>> 24;
      return target.friend ? EspPalette.withAlpha(0x30D158, alpha) : EspPalette.withAlpha(argb & 0xFFFFFF, alpha);
   }

   private static int withTint(int premultiplied, float alphaScale) {
      int a = Math.round(((premultiplied >>> 24) & 255) * MathHelper.clamp(alphaScale, 0.0F, 1.0F));
      return premultiplied & 0x00FFFFFF | a << 24;
   }

   private String enchantments(PlayerEntity player) {
      enchantNames.clear();
      for (EquipmentSlot slot : ARMOR) {
         collectEnchants(player.getEquippedStack(slot));
      }
      collectEnchants(player.getMainHandStack());
      collectEnchants(player.getOffHandStack());
      return String.join(" · ", enchantNames);
   }

   private void collectEnchants(ItemStack stack) {
      var enchants = stack.get(DataComponentTypes.ENCHANTMENTS);
      if (enchants == null || enchants.isEmpty()) {
         return;
      }
      for (var entry : enchants.getEnchantments()) {
         enchantNames.add(Enchantment.getName(entry, enchants.getLevel(entry)).getString());
      }
   }

   private static String effects(PlayerEntity player) {
      StringBuilder text = new StringBuilder();
      for (StatusEffectInstance effect : player.getStatusEffects()) {
         if (!text.isEmpty()) {
            text.append(" · ");
         }
         text.append(effect.getEffectType().getKey().map(key -> key.getValue().getPath()).orElse("эффект"));
         if (effect.getAmplifier() > 0) {
            text.append(' ').append(effect.getAmplifier() + 1);
         }
         if (effect.getDuration() > 0) {
            text.append(' ').append(effect.getDuration() / 20).append('s');
         }
      }
      return text.toString();
   }

   private static String clean(String text) {
      if (text == null) {
         return "";
      }
      if (text.indexOf('\u00a7') >= 0) {
         text = FORMATTING.matcher(text).replaceAll("");
      }
      return text.replace('\n', ' ').replace('\r', ' ').strip();
   }

   private static float fontHeight(float size) {
      return 1.21F * size;
   }

   private static float textWidth(Renderer2D renderer, String text, float size) {
      return renderer.measureText(FontRegistry.INTER_MEDIUM, text, size * EspProjection.SCALE).width;
   }

   private static void drawTop(Renderer2D renderer, String text, float x, float topY, float size, int color) {
      if (text == null || text.isEmpty()) {
         return;
      }
      renderer.text(FontRegistry.INTER_MEDIUM, x, topY + size * 0.95F, size * EspProjection.SCALE, text, color);
   }

   private static String clip(Renderer2D renderer, String text, float maxWidth, float size, String ellipsis) {
      if (text == null || size <= 0.0F) {
         return "";
      }
      if (textWidth(renderer, text, 1.0F) * size <= maxWidth) {
         return text;
      }
      float budget = maxWidth / size - textWidth(renderer, ellipsis, 1.0F);
      if (budget <= 0.0F) {
         return ellipsis;
      }
      float used = 0.0F;
      int cut = 0;
      int previous = -1;
      for (int i = 0; i < text.length(); ) {
         int code = text.codePointAt(i);
         if (code == '\n') {
            break;
         }
         used += textWidth(renderer, new String(Character.toChars(code)), 1.0F);
         if (used > budget) {
            break;
         }
         previous = code;
         i += Character.charCount(code);
         cut = i;
      }
      return text.substring(0, cut) + ellipsis;
   }

   private static final class Target {
      private final PlayerEntity player;
      private final Vector4d box = new Vector4d();
      private final EspLabelLayout.Slot slot = new EspLabelLayout.Slot();
      private final List<ItemStack> gear = new ArrayList<>(6);
      private final List<String> lines = new ArrayList<>(2);
      private String name, clippedName, hp, extraHp, meters, enchants, effects;
      private ItemStack using = ItemStack.EMPTY;
      private float distance, health, maxHealth, absorption, scale, nameW, tagW, tagH, gearW, gearH, rowH;
      private float visualHp = -1.0F, ghostHp = -1.0F, emphasis;
      private int stamp, armorCount;
      private boolean friend, visible, focused;

      private Target(PlayerEntity player) {
         this.player = player;
      }
   }
}
