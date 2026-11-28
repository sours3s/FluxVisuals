package ru.fluxvisuals.module.impl.utils;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity.RemovalReason;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import ru.fluxvisuals.event.EventInit;
import ru.fluxvisuals.event.EventManager;
import ru.fluxvisuals.event.impl.EntityDeathEvent;
import ru.fluxvisuals.event.impl.EventChangeWorld;
import ru.fluxvisuals.event.input.MouseButtonEvent;
import ru.fluxvisuals.event.lifecycle.ClientTickEvent;
import ru.fluxvisuals.event.player.AttackEvent;
import ru.fluxvisuals.module.impl.visuals.KillEffect;
import ru.fluxvisuals.module.api.Category;
import ru.fluxvisuals.module.api.IModule;
import ru.fluxvisuals.module.api.Module;
import ru.fluxvisuals.module.api.setting.Setting;
import ru.fluxvisuals.module.api.setting.impl.BooleanSetting;
import ru.fluxvisuals.module.api.setting.impl.SliderSetting;
import ru.fluxvisuals.module.api.setting.impl.StringSetting;

@IModule(name = "FakePlayer", description = "Спавнит копию игрока на клиенте для тренировки.", category = Category.Utils, bind = 0)
@Environment(EnvType.CLIENT)
public final class FakePlayer extends Module {
   public final StringSetting name = new StringSetting("Name", "FakePlayer");
   public final BooleanSetting lookAtPlayer = new BooleanSetting("Look At Player", true);
   public final BooleanSetting followPlayer = new BooleanSetting("Follow Player", false);
   public final SliderSetting followDistance = new SliderSetting("Follow Distance", 3.0F, 1.0F, 8.0F, 0.5F, false)
         .hidden(() -> !this.followPlayer.get());
   public final BooleanSetting totem = new BooleanSetting("Totem", true);
   public final BooleanSetting copyEquip = new BooleanSetting("Copy Equipment", true);
   public final SliderSetting health = new SliderSetting("Health", 20.0F, 1.0F, 40.0F, 1.0F, false);

   private OtherClientPlayerEntity fakePlayer;
   private float currentHp;

   private static final byte STATUS_HURT = 2;
   private static final byte STATUS_TOTEM = 35;
   private static int fakeId = -42069;

   public FakePlayer() {
      this.addSettings(new Setting[]{
            this.name,
            this.lookAtPlayer,
            this.followPlayer,
            this.followDistance,
            this.totem,
            this.copyEquip,
            this.health
      });
   }

   @Override
   public void onEnable() {
      super.onEnable();
      this.spawn();
   }

   @Override
   public void onDisable() {
      this.remove();
      super.onDisable();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      MinecraftClient client = event.client();
      if (client.player != null && client.world != null) {
         if (this.fakePlayer == null) {
            this.spawn(client);
         } else {
            if (this.fakePlayer.hurtTime > 0) {
               this.fakePlayer.hurtTime--;
            }

            if (this.followPlayer.get()) {
               double dx = client.player.getX() - this.fakePlayer.getX();
               double dz = client.player.getZ() - this.fakePlayer.getZ();
               double horizontal = Math.sqrt(dx * dx + dz * dz);
               double radius = this.followDistance.get();
               if (horizontal > radius) {
                  double step = Math.min(0.3, horizontal - radius);
                  double nx = this.fakePlayer.getX() + dx / horizontal * step;
                  double nz = this.fakePlayer.getZ() + dz / horizontal * step;
                  double ny = this.fakePlayer.getY() + (client.player.getY() - this.fakePlayer.getY()) * 0.2;
                  this.fakePlayer.refreshPositionAndAngles(nx, ny, nz, this.fakePlayer.getYaw(), this.fakePlayer.getPitch());
               }
            }

            this.fakePlayer.setHealth(this.currentHp);
            if (this.lookAtPlayer.get()) {
               double dGetX = client.player.getX() - this.fakePlayer.getX();
               double dGetZ = client.player.getZ() - this.fakePlayer.getZ();
               double dGetEyeY = client.player.getEyeY() - this.fakePlayer.getEyeY();
               double dSqrt = Math.sqrt(dGetX * dGetX + dGetZ * dGetZ);
               float degrees = (float)Math.toDegrees(Math.atan2(dGetZ, dGetX)) - 90.0F;
               float f = (float)(-Math.toDegrees(Math.atan2(dGetEyeY, dSqrt)));
               this.fakePlayer.setYaw(degrees);
               this.fakePlayer.setPitch(f);
               this.fakePlayer.headYaw = degrees;
               this.fakePlayer.bodyYaw = degrees;
            }
         }
      }
   }

   @EventInit
   public void onMouseButton(MouseButtonEvent event) {
      MinecraftClient client = mc;
      if (client != null
         && client.player != null
         && client.world != null
         && this.fakePlayer != null
         && event.button() == 0
         && event.action() == 1
         && client.currentScreen == null) {
         if (client.crosshairTarget instanceof EntityHitResult entityHitResult && entityHitResult.getEntity() == this.fakePlayer) {
            event.cancel();
            this.applyHit(client);
         }
      }
   }

   @EventInit
   public void onWorldChange(EventChangeWorld event) {
      this.remove();
      if (this.enable) {
         this.currentHp = this.health.get();
         this.spawn();
      }
   }

   private void applyHit(MinecraftClient client) {
      if (client.player != null && client.world != null && this.fakePlayer != null) {
         float attackCooldown = client.player.getAttackCooldownProgress(0.5F);
         if (!(attackCooldown < 0.2F)) {
            EventManager.call(new AttackEvent(this.fakePlayer));
            float damage = (float)client.player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE)
               * (0.2F + attackCooldown * attackCooldown * 0.8F);
            if (!client.player.isOnGround()
               && !(client.player.fallDistance <= 0.0)
               && !client.player.isSprinting()
               && !client.player.isClimbing()
               && !client.player.isTouchingWater()
               && client.player.getVehicle() == null
               && !client.player.hasStatusEffect(StatusEffects.BLINDNESS)
               && !(attackCooldown <= 0.9F)) {
               damage *= 1.5F;
               client.player.addCritParticles(this.fakePlayer);
               client.world.playSoundClient(
                  this.fakePlayer.getX(),
                  this.fakePlayer.getY(),
                  this.fakePlayer.getZ(),
                  SoundEvents.ENTITY_PLAYER_ATTACK_CRIT,
                  SoundCategory.PLAYERS,
                  1.0F,
                  1.0F,
                  false
               );
            } else if (attackCooldown > 0.9F) {
               client.world.playSoundClient(
                  this.fakePlayer.getX(),
                  this.fakePlayer.getY(),
                  this.fakePlayer.getZ(),
                  SoundEvents.ENTITY_PLAYER_ATTACK_STRONG,
                  SoundCategory.PLAYERS,
                  1.0F,
                  1.0F,
                  false
               );
            } else {
               client.world.playSoundClient(
                  this.fakePlayer.getX(),
                  this.fakePlayer.getY(),
                  this.fakePlayer.getZ(),
                  SoundEvents.ENTITY_PLAYER_ATTACK_WEAK,
                  SoundCategory.PLAYERS,
                  1.0F,
                  1.0F,
                  false
               );
            }

            float armor = (float)this.fakePlayer.getAttributeValue(EntityAttributes.ARMOR);
            float dealt = Math.max(
               0.0F,
               damage
                  * (
                     1.0F
                        - Math.min(
                             20.0F,
                             Math.max(
                                armor * 0.2F,
                                Math.min(
                                   armor,
                                   armor - damage / (2.0F + (float)this.fakePlayer.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS) / 4.0F)
                                )
                             )
                        )
                        / 25.0F
                  )
            );
            this.fakePlayer.hurtTime = 10;
            this.fakePlayer.maxHurtTime = 10;
            this.fakePlayer.handleStatus(STATUS_HURT);
            client.world.playSoundClient(
               this.fakePlayer.getX(),
               this.fakePlayer.getY(),
               this.fakePlayer.getZ(),
               SoundEvents.ENTITY_PLAYER_HURT,
               SoundCategory.PLAYERS,
               1.0F,
               1.0F,
               false
            );
            client.player.resetTicksSinceLastAttack();
            this.currentHp = Math.max(0.0F, this.currentHp - dealt);
            this.fakePlayer.setHealth(this.currentHp);
            if (this.currentHp <= 0.0F) {
               this.onFatalHit(client);
            }
         }
      }
   }

   private void onFatalHit(MinecraftClient client) {
      if (this.fakePlayer != null && client.world != null) {
         if (this.totem.get()
            && (
               this.fakePlayer.getEquippedStack(EquipmentSlot.OFFHAND).getItem() == Items.TOTEM_OF_UNDYING
                  || this.fakePlayer.getEquippedStack(EquipmentSlot.MAINHAND).getItem() == Items.TOTEM_OF_UNDYING
            )) {
            this.currentHp = 1.0F;
            this.fakePlayer.setHealth(this.currentHp);
            this.fakePlayer.handleStatus(STATUS_TOTEM);
            KillEffect.handleTotem(this.fakePlayer);
            if (this.fakePlayer.getEquippedStack(EquipmentSlot.OFFHAND).getItem() == Items.TOTEM_OF_UNDYING) {
               this.fakePlayer.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            } else {
               this.fakePlayer.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            }

            client.world.playSoundClient(
               this.fakePlayer.getX(),
               this.fakePlayer.getY(),
               this.fakePlayer.getZ(),
               SoundEvents.ITEM_TOTEM_USE,
               SoundCategory.PLAYERS,
               1.0F,
               1.0F,
               false
            );
         } else {
            client.world.playSoundClient(
               this.fakePlayer.getX(),
               this.fakePlayer.getY(),
               this.fakePlayer.getZ(),
               SoundEvents.ENTITY_PLAYER_DEATH,
               SoundCategory.PLAYERS,
               1.0F,
               1.0F,
               false
            );
            EventManager.call(new EntityDeathEvent(this.fakePlayer));
            this.remove();
            this.currentHp = this.health.get();
            this.spawn(client);
         }
      }
   }

   private void spawn() {
      this.spawn(mc);
   }

   private void spawn(MinecraftClient client) {
      if (client != null && client.player != null && client.world != null) {
         this.remove(client);
         this.currentHp = this.health.get();
         ClientWorld world = client.world;
         String playerName = this.name.get();
         if (playerName == null || playerName.isBlank()) {
            playerName = "FakePlayer";
         }

         OtherClientPlayerEntity fake = new OtherClientPlayerEntity(world, new GameProfile(UUID.randomUUID(), playerName));
         fake.copyFrom(client.player);
         fake.setId(fakeId--);
         double radians = Math.toRadians(client.player.getYaw());
         double spawnDistance = this.followDistance.get();
         fake.refreshPositionAndAngles(
            client.player.getX() - Math.sin(radians) * spawnDistance,
            client.player.getY(),
            client.player.getZ() + Math.cos(radians) * spawnDistance,
            client.player.getYaw() + 180.0F,
            0.0F
         );
         fake.headYaw = fake.getYaw();
         fake.bodyYaw = fake.getYaw();
         fake.setHealth(this.currentHp);
         if (this.copyEquip.get()) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
               fake.equipStack(slot, client.player.getEquippedStack(slot).copy());
            }
         }

         if (this.totem.get()) {
            fake.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
         }

         world.addEntity(fake);
         this.fakePlayer = fake;
      }
   }

   private void remove() {
      this.remove(mc);
   }

   private void remove(MinecraftClient client) {
      if (this.fakePlayer != null) {
         if (client != null && client.world != null) {
            client.world.removeEntity(this.fakePlayer.getId(), RemovalReason.DISCARDED);
         }

         this.fakePlayer = null;
      }
   }
}
