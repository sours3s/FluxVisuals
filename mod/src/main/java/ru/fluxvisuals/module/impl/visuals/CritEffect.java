package ru.fluxvisuals.module.impl.visuals;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.player.AttackEvent;
import ru.fluxvisuals.event.render.WorldRenderEvent;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.impl.BooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.ColorSetting;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;
import ru.fluxvisuals.util.render.world.WorldRenderLayers;

@IModule(name = "Crit Effect", description = "Крит-удар по игроку: душа, волна по блокам и искры", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public class CritEffect extends Module {
   private static final int MAX_BLOCKS = 420;
   private static final int MAX_GHOSTS = 24;
   private static final int MAX_SPARKS = 260;
   private static final float SPARK_CHANCE = 0.2F;

   private final List<CritGhost> ghosts = new ArrayList<>();
   private final List<CritSpark> sparks = new ArrayList<>();
   private long lastSparkTime = Long.MIN_VALUE;

   public final ColorSetting criticalColor = new ColorSetting("Crit Color", new Color(0xFF4CA765, true));
   public final SliderSetting criticalLifeTime = new SliderSetting("Life time", 20.0F, 10.0F, 30.0F, 5.0F, false);
   public final SliderSetting criticalRise = new SliderSetting("Rise", 1.5F, 0.5F, 3.0F, 0.5F, false);
   public final SliderSetting criticalPulseRadius = new SliderSetting("Pulse radius", 5.0F, 3.0F, 8.0F, 1.0F, false);
   public final BooleanSetting criticalFilled = new BooleanSetting("Filled", true);
   public final BooleanSetting criticalIgnoreDepth = new BooleanSetting("Ignore depth", true);

   public CritEffect() {
      this.addSettings(criticalColor, criticalLifeTime, criticalRise,
            criticalPulseRadius, criticalFilled, criticalIgnoreDepth);
   }

   @EventInit
   public void onAttack(AttackEvent e) {
      Entity target = e.getTarget();
      if (target == null || mc.world == null || mc.player == null) {
         return;
      }
      if (!this.isCriticalHit(mc.player, target)) {
         return;
      }
      Vec3d origin = this.groundPoint(mc.world, mc.player);
      this.ghosts.add(new CritGhost(mc.player, origin, this.collectBlocks(mc.world, origin), System.currentTimeMillis()));
      this.trimGhosts();
   }

   @EventInit
   public void onWorld(WorldRenderEvent e) {
      this.renderCritical(e);
   }

   private void renderCritical(WorldRenderEvent e) {
      MinecraftClient client = e.client();
      Camera camera = client.gameRenderer != null ? client.gameRenderer.getCamera() : null;
      Vec3d cameraPos = camera != null ? camera.getCameraPos() : null;
      if (client.world == null || client.player == null || cameraPos == null) {
         this.clearCritical();
         return;
      }
      if (this.ghosts.isEmpty() && this.sparks.isEmpty()) {
         return;
      }

      long now = System.currentTimeMillis();
      this.tickSparks(now);
      Quaternionf rotation = camera.getRotation();
      if (rotation == null) {
         return;
      }
      Matrix4f matrix = new Matrix4f().rotation(rotation);
      boolean depth = !this.criticalIgnoreDepth.get();
      VertexConsumer quads = e.worldRenderer().getBuffer(depth
            ? WorldRenderLayers.POSITION_COLOR_QUADS()
            : WorldRenderLayers.POSITION_COLOR_QUADS_NO_DEPTH());
      VertexConsumer lines = e.worldRenderer().getBuffer(depth
            ? WorldRenderLayers.LINES(1.0)
            : WorldRenderLayers.LINES_NO_DEPTH(1.0));

      Iterator<CritGhost> iterator = this.ghosts.iterator();
      while (iterator.hasNext()) {
         CritGhost ghost = iterator.next();
         if (ghost.isExpired(now, this.lifetimeMs())) {
            iterator.remove();
            continue;
         }
         this.drawPulse(ghost, now, cameraPos, matrix, quads, lines);
         this.drawSoul(ghost, now, cameraPos, matrix, quads, lines);
      }
      this.drawSparks(quads, matrix, cameraPos);
   }

   private void drawPulse(CritGhost ghost, long now, Vec3d cameraPos, Matrix4f matrix,
                          VertexConsumer quads, VertexConsumer lines) {
      if (ghost.blocks.isEmpty()) {
         return;
      }
      float progress = ghost.progress(now, this.lifetimeMs());
      float fade = 1.0F - progress;
      fade *= fade;
      if (fade <= 0.025F) {
         return;
      }
      float eased = easeOutCubic(progress);
      double radius = this.criticalPulseRadius.get() * (double) eased;
      double band = 0.95 + (1.0 - eased) * 0.22;
      int base = this.criticalColor.getRGB();
      int highlight = lerpColor(base, 0xFFFFFFFF, 0.38F);

      for (BlockSample sample : ghost.blocks) {
         float ring = 1.0F - (float) MathHelper.clamp(Math.abs(sample.distance - radius) / band, 0.0, 1.0);
         if (ring <= 0.04F) {
            continue;
         }
         float strength = ring * fade;
         if (strength <= 0.02F) {
            continue;
         }
         if (!sample.sparked && radius + band * 0.45 >= sample.distance && ring > 0.55F) {
            sample.sparked = true;
            if (ThreadLocalRandom.current().nextFloat() < SPARK_CHANCE) {
               this.spawnSparks(sample, ghost.origin, strength, highlight);
            }
         }
         int inner = multiplyAlpha(base, Math.min(1.0F, strength * 0.38F * 0.72F));
         int mid = multiplyAlpha(highlight, Math.min(1.0F, strength * 0.22F));
         int outer = multiplyAlpha(highlight, Math.min(1.0F, strength * 0.11F));
         int far = multiplyAlpha(highlight, Math.min(1.0F, strength * 0.06F));
         int edge = multiplyAlpha(highlight, Math.min(1.0F, strength));
         double inflate = 0.018 + (double) ring * 0.04;

         for (Box local : sample.boxes) {
            Box world = local.offset(sample.pos.getX(), sample.pos.getY(), sample.pos.getZ());
            this.drawFilledBox(quads, matrix, cameraPos, world.expand(inflate * 2.8), far);
            this.drawFilledBox(quads, matrix, cameraPos, world.expand(inflate * 1.8), outer);
            this.drawFilledBox(quads, matrix, cameraPos, world.expand(inflate * 0.95), mid);
            this.drawFilledBox(quads, matrix, cameraPos, world, inner);
         }
         Vec3d center = new Vec3d(sample.pos.getX() + 0.5, sample.pos.getY() + 0.5, sample.pos.getZ() + 0.5);
         this.drawBoxOutline(lines, matrix, cameraPos, Box.of(center, 1.0, 1.0, 1.0), edge);
      }
   }

   private void drawSoul(CritGhost ghost, long now, Vec3d cameraPos, Matrix4f matrix,
                         VertexConsumer quads, VertexConsumer lines) {
      float progress = ghost.progress(now, this.lifetimeMs());
      float eased = easeOutCubic(progress);
      float fade = 1.0F - progress;
      fade *= fade;
      if (fade <= 0.025F) {
         return;
      }
      double lift = this.criticalRise.get() * (double) eased;
      Vec3d pos = ghost.origin.add(0.0, lift, 0.0);
      int base = this.criticalColor.getRGB();
      int highlight = lerpColor(base, 0xFFFFFFFF, 0.26F);
      float scale = 1.0F + (1.0F - progress) * 0.05F + (float) Math.sin((double) progress * Math.PI) * 0.12F;
      int outlineAlpha = MathHelper.clamp((int) (230.0F * fade), 0, 255);
      int fillAlpha = MathHelper.clamp((int) (155.0F * fade), 0, 255);
      Box box = playerBox(ghost, pos, scale);

      if (this.criticalFilled.get() && fillAlpha > 3) {
         this.drawFilledBox(quads, matrix, cameraPos, box.expand(0.15), withAlpha(highlight, (int) (fillAlpha * 0.34F)));
         this.drawFilledBox(quads, matrix, cameraPos, box.expand(0.07), withAlpha(highlight, (int) (fillAlpha * 0.66F)));
         this.drawFilledBox(quads, matrix, cameraPos, box, withAlpha(base, fillAlpha));
      }
      if (outlineAlpha > 3) {
         this.drawBoxOutline(lines, matrix, cameraPos, box, withAlpha(highlight, outlineAlpha));
      }
   }

   private void spawnSparks(BlockSample sample, Vec3d origin, float strength, int color) {
      ThreadLocalRandom random = ThreadLocalRandom.current();
      Vec3d away = new Vec3d(sample.centerX() - origin.x, 0.0, sample.centerZ() - origin.z);
      if (away.lengthSquared() <= 1.0E-6) {
         away = new Vec3d(random.nextDouble(-1.0, 1.0), 0.0, random.nextDouble(-1.0, 1.0));
      }
      away = away.normalize();
      Vec3d side = new Vec3d(-away.z, 0.0, away.x);
      boolean burst = random.nextFloat() < 0.1F;
      int count = burst ? 4 : 2;
      for (int i = 0; i < count; ++i) {
         double along = random.nextDouble(-0.22, 0.22);
         double out = random.nextDouble(-0.12, 0.12);
         Vec3d pos = new Vec3d(sample.centerX() + side.x * along + away.x * out,
               sample.centerY() + random.nextDouble(0.02, 0.1),
               sample.centerZ() + side.z * along + away.z * out);
         Vec3d velocity = away.multiply(random.nextDouble(0.02, 0.1))
               .add(side.multiply(random.nextDouble(-0.05, 0.05)))
               .add(0.0, random.nextDouble(0.04, 0.16), 0.0);
         int tint = lerpColor(color, 0xFFFFFFFF, random.nextFloat() * 0.45F);
         this.sparks.add(new CritSpark(pos, velocity, tint,
               0.028F + random.nextFloat() * 0.035F,
               Math.min(1.0F, strength * (0.5F + random.nextFloat() * 0.28F)),
               0.18F + random.nextFloat() * 0.22F));
      }
      int overflow = this.sparks.size() - MAX_SPARKS;
      if (overflow > 0) {
         this.sparks.subList(0, overflow).clear();
      }
   }

   private void tickSparks(long now) {
      if (this.lastSparkTime == Long.MIN_VALUE) {
         this.lastSparkTime = now;
         return;
      }
      double delta = Math.min((double) (now - this.lastSparkTime) / 1000.0, 0.05);
      this.lastSparkTime = now;
      for (int i = this.sparks.size() - 1; i >= 0; --i) {
         CritSpark spark = this.sparks.get(i);
         spark.tick(delta);
         if (spark.isDead()) {
            this.sparks.remove(i);
         }
      }
   }

   private void drawSparks(VertexConsumer quads, Matrix4f matrix, Vec3d cameraPos) {
      if (this.sparks.isEmpty()) {
         return;
      }
      for (CritSpark spark : this.sparks) {
         if (spark.life <= 0.02F || spark.size <= 0.004F) {
            continue;
         }
         int tint = multiplyAlpha(lerpColor(spark.color, 0xFFFFFFFF, 0.12F), Math.min(1.0F, spark.life));
         float half = spark.size * 0.5F;
         this.emitQuadVertex(quads, matrix, cameraPos, spark.pos.x - half, spark.pos.y - half, spark.pos.z, tint);
         this.emitQuadVertex(quads, matrix, cameraPos, spark.pos.x + half, spark.pos.y - half, spark.pos.z, tint);
         this.emitQuadVertex(quads, matrix, cameraPos, spark.pos.x + half, spark.pos.y + half, spark.pos.z, tint);
         this.emitQuadVertex(quads, matrix, cameraPos, spark.pos.x - half, spark.pos.y + half, spark.pos.z, tint);
      }
   }

   private List<BlockSample> collectBlocks(World world, Vec3d origin) {
      List<BlockSample> samples = new ArrayList<>();
      if (world == null) {
         return samples;
      }
      int extent = Math.max(2, MathHelper.floor(this.criticalPulseRadius.get()) + 2);
      BlockPos center = BlockPos.ofFloored(origin);
      double maxDistance = this.criticalPulseRadius.get() + 0.95 + 1.0;
      for (int x = -extent; x <= extent; ++x) {
         for (int y = -extent; y <= extent; ++y) {
            for (int z = -extent; z <= extent; ++z) {
               BlockPos pos = new BlockPos(center.getX() + x, center.getY() + y, center.getZ() + z);
               BlockState state = world.getBlockState(pos);
               VoxelShape shape = state.getOutlineShape(world, pos);
               if (shape.isEmpty() || !this.hasAirNeighbor(world, pos)) {
                  continue;
               }
               List<Box> boxes = shape.getBoundingBoxes();
               double distance = this.sampleDistance(origin, pos, boxes);
               if (distance > maxDistance) {
                  continue;
               }
               samples.add(new BlockSample(pos, boxes, distance));
            }
         }
      }
      samples.sort(Comparator.comparingDouble(sample -> sample.distance));
      if (samples.size() > MAX_BLOCKS) {
         return new ArrayList<>(samples.subList(0, MAX_BLOCKS));
      }
      return samples;
   }

   private Vec3d groundPoint(World world, PlayerEntity player) {
      Vec3d pos = new Vec3d(player.getX(), player.getY(), player.getZ());
      if (world == null) {
         return pos;
      }
      int x = MathHelper.floor(pos.x);
      int z = MathHelper.floor(pos.z);
      int y = MathHelper.floor(pos.y + 0.35);
      for (int i = 0; i <= 8; ++i) {
         BlockPos blockPos = new BlockPos(x, y - i, z);
         VoxelShape shape = world.getBlockState(blockPos).getOutlineShape(world, blockPos);
         if (shape.isEmpty()) {
            continue;
         }
         double top = shape.getBoundingBoxes().stream().mapToDouble(box -> box.maxY).max().orElse(1.0);
         return new Vec3d(pos.x, (double) blockPos.getY() + top + 0.008, pos.z);
      }
      return pos;
   }

   private boolean hasAirNeighbor(World world, BlockPos pos) {
      if (world == null) {
         return false;
      }
      for (Direction direction : Direction.values()) {
         BlockPos neighbor = pos.offset(direction);
         if (world.getBlockState(neighbor).getOutlineShape(world, neighbor).isEmpty()) {
            return true;
         }
      }
      return false;
   }

   private boolean isCriticalHit(PlayerEntity player, Entity target) {
      return player.fallDistance > 0.0
            && !player.isOnGround()
            && !player.isClimbing()
            && !player.isTouchingWater()
            && !player.isSubmergedInWater()
            && !player.hasStatusEffect(StatusEffects.BLINDNESS)
            && !player.hasVehicle()
            && player.getPose() != EntityPose.SWIMMING
            && !player.isSprinting()
            && player.getAttackCooldownProgress(0.5F) > 0.9F
            && target instanceof PlayerEntity
            && target != player
            && target.isAlive()
            && !target.isRemoved();
   }

   private double sampleDistance(Vec3d origin, BlockPos pos, List<Box> boxes) {
      double y = (double) pos.getY() + boxes.stream()
            .mapToDouble(box -> (box.minY + box.maxY) * 0.5)
            .average().orElse(0.5);
      double dx = (double) pos.getX() + 0.5 - origin.x;
      double dy = y - origin.y;
      double dz = (double) pos.getZ() + 0.5 - origin.z;
      return Math.sqrt(dx * dx + dz * dz + dy * dy * 0.35);
   }

   private static Box playerBox(CritGhost ghost, Vec3d pos, float scale) {
      double half = 0.3 * (double) scale;
      return new Box(pos.x - half, pos.y, pos.z - half,
            pos.x + half, pos.y + (double) (ghost.height * scale), pos.z + half);
   }

   private void drawFilledBox(VertexConsumer consumer, Matrix4f matrix, Vec3d cameraPos, Box box, int color) {
      double x1 = box.minX, y1 = box.minY, z1 = box.minZ;
      double x2 = box.maxX, y2 = box.maxY, z2 = box.maxZ;
      quad(consumer, matrix, cameraPos, color, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
      quad(consumer, matrix, cameraPos, color, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1);
      quad(consumer, matrix, cameraPos, color, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1);
      quad(consumer, matrix, cameraPos, color, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
      quad(consumer, matrix, cameraPos, color, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
      quad(consumer, matrix, cameraPos, color, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2);
   }

   private void drawBoxOutline(VertexConsumer consumer, Matrix4f matrix, Vec3d cameraPos, Box box, int color) {
      double x1 = box.minX, y1 = box.minY, z1 = box.minZ;
      double x2 = box.maxX, y2 = box.maxY, z2 = box.maxZ;
      line(consumer, matrix, cameraPos, color, x1, y1, z1, x2, y1, z1);
      line(consumer, matrix, cameraPos, color, x2, y1, z1, x2, y1, z2);
      line(consumer, matrix, cameraPos, color, x2, y1, z2, x1, y1, z2);
      line(consumer, matrix, cameraPos, color, x1, y1, z2, x1, y1, z1);
      line(consumer, matrix, cameraPos, color, x1, y2, z1, x2, y2, z1);
      line(consumer, matrix, cameraPos, color, x2, y2, z1, x2, y2, z2);
      line(consumer, matrix, cameraPos, color, x2, y2, z2, x1, y2, z2);
      line(consumer, matrix, cameraPos, color, x1, y2, z2, x1, y2, z1);
      line(consumer, matrix, cameraPos, color, x1, y1, z1, x1, y2, z1);
      line(consumer, matrix, cameraPos, color, x2, y1, z1, x2, y2, z1);
      line(consumer, matrix, cameraPos, color, x2, y1, z2, x2, y2, z2);
      line(consumer, matrix, cameraPos, color, x1, y1, z2, x1, y2, z2);
   }

   private void quad(VertexConsumer consumer, Matrix4f matrix, Vec3d cameraPos, int color,
                     double x1, double y1, double z1, double x2, double y2, double z2,
                     double x3, double y3, double z3, double x4, double y4, double z4) {
      this.emitQuadVertex(consumer, matrix, cameraPos, x1, y1, z1, color);
      this.emitQuadVertex(consumer, matrix, cameraPos, x2, y2, z2, color);
      this.emitQuadVertex(consumer, matrix, cameraPos, x3, y3, z3, color);
      this.emitQuadVertex(consumer, matrix, cameraPos, x4, y4, z4, color);
   }

   private void line(VertexConsumer consumer, Matrix4f matrix, Vec3d cameraPos, int color,
                     double x1, double y1, double z1, double x2, double y2, double z2) {
      this.emitLineVertex(consumer, matrix, cameraPos, x1, y1, z1, color);
      this.emitLineVertex(consumer, matrix, cameraPos, x2, y2, z2, color);
   }

   private void emitQuadVertex(VertexConsumer consumer, Matrix4f matrix, Vec3d cameraPos,
                               double x, double y, double z, int color) {
      int alpha = color >>> 24 & 0xFF;
      if (alpha == 0) {
         alpha = 255;
      }
      consumer.vertex(matrix, (float) (x - cameraPos.x), (float) (y - cameraPos.y), (float) (z - cameraPos.z))
            .color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, alpha);
   }

   private void emitLineVertex(VertexConsumer consumer, Matrix4f matrix, Vec3d cameraPos,
                               double x, double y, double z, int color) {
      int alpha = color >>> 24 & 0xFF;
      if (alpha == 0) {
         alpha = 255;
      }
      consumer.vertex(matrix, (float) (x - cameraPos.x), (float) (y - cameraPos.y), (float) (z - cameraPos.z))
            .color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, alpha)
            .normal(0.0F, 1.0F, 0.0F)
            .lineWidth(1.0F);
   }

   private static int multiplyAlpha(int color, float factor) {
      int alpha = MathHelper.clamp(Math.round((color >>> 24 & 0xFF) * factor), 0, 255);
      return withAlpha(color, alpha);
   }

   private static int withAlpha(int color, int alpha) {
      return (alpha & 0xFF) << 24 | color & 0xFFFFFF;
   }

   private static int lerpColor(int first, int second, float progress) {
      float t = MathHelper.clamp(progress, 0.0F, 1.0F);
      int a1 = first >>> 24 & 0xFF, r1 = first >> 16 & 0xFF, g1 = first >> 8 & 0xFF, b1 = first & 0xFF;
      int a2 = second >>> 24 & 0xFF, r2 = second >> 16 & 0xFF, g2 = second >> 8 & 0xFF, b2 = second & 0xFF;
      return withAlpha(first,
            MathHelper.clamp(Math.round(a1 + (a2 - a1) * t), 0, 255))
            | MathHelper.clamp(Math.round(r1 + (r2 - r1) * t), 0, 255) << 16
            | MathHelper.clamp(Math.round(g1 + (g2 - g1) * t), 0, 255) << 8
            | MathHelper.clamp(Math.round(b1 + (b2 - b1) * t), 0, 255);
   }

   private void trimGhosts() {
      int overflow = this.ghosts.size() - MAX_GHOSTS;
      if (overflow > 0) {
         this.ghosts.subList(0, overflow).clear();
      }
   }

   private void clearCritical() {
      this.ghosts.clear();
      this.sparks.clear();
      this.lastSparkTime = Long.MIN_VALUE;
   }

   private long lifetimeMs() {
      return Math.max(1L, (long) (this.criticalLifeTime.get() * 50.0F));
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.clearCritical();
   }

   private static final class CritGhost {
      final Vec3d origin;
      final float height;
      final List<BlockSample> blocks;
      final long spawnTime;

      CritGhost(PlayerEntity player, Vec3d origin, List<BlockSample> blocks, long spawnTime) {
         this.origin = origin;
         this.height = player.getHeight();
         this.blocks = blocks;
         this.spawnTime = spawnTime;
      }

      boolean isExpired(long now, long lifetime) {
         return now - this.spawnTime >= lifetime;
      }

      float progress(long now, long lifetime) {
         return MathHelper.clamp((float) (now - this.spawnTime) / (float) lifetime, 0.0F, 1.0F);
      }
   }

   private static final class BlockSample {
      final BlockPos pos;
      final List<Box> boxes;
      final double distance;
      boolean sparked;

      BlockSample(BlockPos pos, List<Box> boxes, double distance) {
         this.pos = pos;
         this.boxes = boxes;
         this.distance = distance;
      }

      double centerX() {
         return (double) this.pos.getX() + 0.5;
      }

      double centerY() {
         return (double) this.pos.getY() + 0.5;
      }

      double centerZ() {
         return (double) this.pos.getZ() + 0.5;
      }
   }

   private static final class CritSpark {
      Vec3d pos;
      Vec3d velocity;
      final int color;
      float size;
      float life;
      final float fadeRate;

      CritSpark(Vec3d pos, Vec3d velocity, int color, float size, float life, float fadeRate) {
         this.pos = pos;
         this.velocity = velocity;
         this.color = color;
         this.size = size;
         this.life = life;
         this.fadeRate = fadeRate;
      }

      void tick(double delta) {
         this.pos = this.pos.add(this.velocity.multiply(delta * 20.0));
         this.velocity = this.velocity.multiply(0.92).add(0.0, -0.008 * delta * 20.0, 0.0);
         this.life -= this.fadeRate * (float) delta * 4.0F;
         this.size *= 0.97F;
      }

      boolean isDead() {
         return this.life <= 0.02F || this.size <= 0.004F;
      }
   }

   private static float easeOutCubic(float t) {
      float x = 1.0F - t;
      return 1.0F - x * x * x;
   }
}
