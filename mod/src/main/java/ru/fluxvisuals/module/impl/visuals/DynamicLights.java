package ru.fluxvisuals.module.impl.visuals;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LightBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.lifecycle.ClientTickEvent;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.Setting;
import ru.fluxvisuals.module.api.setting.impl.BooleanSetting;

/**
 * Dynamic Lights — как одноимённый мод: вместо подмены lightmap модуль ставит
 * настоящие блоки minecraft:light[level=N] в клиентском мире. Уровни для
 * предметов взяты из data/dynamiclights донора (3/6/9/15), настраиваемого
 * радиуса и силы нет — свет распространяется ванильной системой освещения.
 */
@IModule(name = "Dynamic Lights", description = "Динамическое освещение от факелов и горящих сущностей", category = Category.Visuals, bind = -1)
@Environment(EnvType.CLIENT)
public class DynamicLights extends Module {
   private static final MinecraftClient mc = MinecraftClient.getInstance();
   private static final int ENTITY_SEARCH_RANGE_SQ = 48 * 48;
   private static DynamicLights INSTANCE;

   public final BooleanSetting heldItems = new BooleanSetting("Held Items", true);
   public final BooleanSetting burningEntities = new BooleanSetting("Burning Entities", true);

   private final Map<BlockPos, BlockState> originalStates = new HashMap<>();
   private final Map<BlockPos, Integer> placedLevels = new HashMap<>();
   private ClientWorld activeWorld;

   public DynamicLights() {
      this.addSettings(new Setting[]{heldItems, burningEntities});
      INSTANCE = this;
   }

   public static DynamicLights getInstance() {
      return INSTANCE;
   }

   /** Уровень света предмета в руке по правилам мода Dynamic Lights (0 = не источник). */
   public int getHeldLightLevel() {
      if (mc.player == null) return 0;
      ItemStack stack = mc.player.getMainHandStack();
      if (stack.isEmpty()) return 0;

      if (stack.isOf(Items.TORCH)
            || stack.isOf(Items.LANTERN)
            || stack.isOf(Items.CAMPFIRE)
            || stack.isOf(Items.LAVA_BUCKET)
            || stack.isOf(Items.GLOWSTONE)
            || stack.isOf(Items.SEA_LANTERN)
            || stack.isOf(Items.JACK_O_LANTERN)
            || stack.isOf(Items.SHROOMLIGHT)
            || stack.isOf(Items.END_ROD)
            || stack.isOf(Items.BEACON)
            || stack.isOf(Items.CONDUIT)
            || stack.isOf(Items.OCHRE_FROGLIGHT)
            || stack.isOf(Items.PEARLESCENT_FROGLIGHT)
            || stack.isOf(Items.VERDANT_FROGLIGHT)) {
         return 15;
      }
      if (stack.isOf(Items.SOUL_TORCH)
            || stack.isOf(Items.SOUL_LANTERN)
            || stack.isOf(Items.SOUL_CAMPFIRE)
            || stack.isOf(Items.GLOWSTONE_DUST)
            || stack.isOf(Items.BLAZE_ROD)
            || stack.isOf(Items.SPECTRAL_ARROW)
            || stack.isOf(Items.GLOW_BERRIES)
            || stack.isOf(Items.GLOW_ITEM_FRAME)
            || stack.isOf(Items.GLOW_INK_SAC)
            || stack.isOf(Items.PRISMARINE_CRYSTALS)
            || stack.isOf(Items.SEA_PICKLE)
            || stack.isOf(Items.CRYING_OBSIDIAN)
            || stack.isOf(Items.END_CRYSTAL)) {
         return 9;
      }
      if (stack.isOf(Items.REDSTONE_TORCH)
            || stack.isOf(Items.FIRE_CHARGE)
            || stack.isOf(Items.BLAZE_POWDER)
            || stack.isOf(Items.NETHER_STAR)
            || stack.isOf(Items.AMETHYST_CLUSTER)
            || stack.isOf(Items.AMETHYST_SHARD)
            || stack.isOf(Items.GLOW_LICHEN)
            || stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)
            || stack.isOf(Items.ENCHANTING_TABLE)
            || stack.isOf(Items.ENCHANTED_BOOK)
            || stack.isOf(Items.ENDER_CHEST)
            || stack.isOf(Items.SCULK_CATALYST)
            || stack.isOf(Items.VAULT)) {
         return 6;
      }
      if (stack.isOf(Items.MAGMA_BLOCK)
            || stack.isOf(Items.MAGMA_CREAM)
            || stack.isOf(Items.LARGE_AMETHYST_BUD)
            || stack.isOf(Items.MEDIUM_AMETHYST_BUD)
            || stack.isOf(Items.SMALL_AMETHYST_BUD)
            || stack.isOf(Items.HEART_OF_THE_SEA)
            || stack.isOf(Items.TOTEM_OF_UNDYING)) {
         return 3;
      }
      return 0;
   }

   @EventInit
   public void onTick(ClientTickEvent e) {
      ClientWorld world = mc.world;
      if (!this.enable || mc.player == null || world == null) {
         clearPlaced();
         return;
      }
      if (this.activeWorld != world) {
         clearPlaced();
         this.activeWorld = world;
      }

      Map<BlockPos, Integer> desired = new HashMap<>();
      if (heldItems.get()) {
         int level = getHeldLightLevel();
         if (level > 0) {
            addDesired(desired, BlockPos.ofFloored(mc.player.getX(), mc.player.getY(), mc.player.getZ()), level);
         }
      }
      if (burningEntities.get()) {
         for (Entity entity : world.getEntities()) {
            if (entity == mc.player || !entity.isOnFire()) continue;
            if (entity.squaredDistanceTo(mc.player) > ENTITY_SEARCH_RANGE_SQ) continue;
            addDesired(desired, BlockPos.ofFloored(entity.getX(), entity.getY(), entity.getZ()), 15);
         }
      }

      applyDesired(world, desired);
   }

   private void addDesired(Map<BlockPos, Integer> desired, BlockPos base, int level) {
      BlockPos target = base;
      if (!isPlaceable(originalAt(target))) {
         target = base.up();
      }
      if (!isPlaceable(originalAt(target))) {
         return;
      }
      desired.merge(target, level, Math::max);
   }

   private void applyDesired(ClientWorld world, Map<BlockPos, Integer> desired) {
      Iterator<Map.Entry<BlockPos, Integer>> it = this.placedLevels.entrySet().iterator();
      while (it.hasNext()) {
         Map.Entry<BlockPos, Integer> entry = it.next();
         if (desired.containsKey(entry.getKey())) continue;
         BlockState original = this.originalStates.remove(entry.getKey());
         if (original != null) {
            world.setBlockState(entry.getKey(), original, Block.NOTIFY_ALL);
         }
         it.remove();
      }

      for (Map.Entry<BlockPos, Integer> entry : desired.entrySet()) {
         BlockPos pos = entry.getKey();
         int level = entry.getValue();
         Integer current = this.placedLevels.get(pos);
         if (current != null && current == level) continue;
         BlockState original = this.originalStates.computeIfAbsent(pos, world::getBlockState);
         boolean waterlogged = original.isOf(Blocks.WATER);
         world.setBlockState(pos, Blocks.LIGHT.getDefaultState()
               .with(LightBlock.LEVEL_15, level)
               .with(LightBlock.WATERLOGGED, waterlogged), Block.NOTIFY_ALL);
         this.placedLevels.put(pos, level);
      }
   }

   private BlockState originalAt(BlockPos pos) {
      BlockState original = this.originalStates.get(pos);
      return original != null ? original : mc.world.getBlockState(pos);
   }

   private static boolean isPlaceable(BlockState state) {
      return state.isOf(Blocks.AIR)
            || state.isOf(Blocks.CAVE_AIR)
            || state.isOf(Blocks.VOID_AIR)
            || state.isOf(Blocks.WATER);
   }

   private void clearPlaced() {
      if (this.activeWorld != null) {
         for (Map.Entry<BlockPos, BlockState> entry : this.originalStates.entrySet()) {
            this.activeWorld.setBlockState(entry.getKey(), entry.getValue(), Block.NOTIFY_ALL);
         }
      }
      this.originalStates.clear();
      this.placedLevels.clear();
      this.activeWorld = null;
   }

   @Override
   public void onDisable() {
      super.onDisable();
      clearPlaced();
   }
}
