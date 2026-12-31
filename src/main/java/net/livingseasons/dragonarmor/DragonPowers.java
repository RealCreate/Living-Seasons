package net.livingseasons.dragonarmor;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Upgrade;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Enemy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * What scales do, by the piece they are on. Helmet: endermen stay calm, then sight in the dark, then a sense for monsters.
 * Chestplate: hearts. Leggings: less harm from fire. Boots: less harm from falls. A whole set shrugs off dragon's breath and
 * roars when its wearer is in danger.
 */
public final class DragonPowers {
	private static final float[] FIRE = {0f, 0.3f, 0.6f, 0.9f};
	private static final float[] FALL = {0f, 0.3f, 0.6f, 1f};
	private static final int ROAR_REST = 1800;
	private static final float ROAR_BELOW = 0.35f;

	/** Game time of each player's last roar. By id, so that dying or rejoining does not reset it. */
	private static final Map<UUID, Long> ROARED = new HashMap<>();
	/** How far each player had fallen a tick ago, for the landing. */
	private static final Map<ServerPlayer, Double> FALLING = new WeakHashMap<>();

	private DragonPowers() {
	}

	static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer player && isBreath(source) && set(player) > 0));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof ServerPlayer player && player.isAlive() && player.getHealth() <= player.getMaxHealth() * ROAR_BELOW) {
				roar(player);
			}
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> ROARED.clear());
		DragonElements.init();
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				tick(player);
			}
		});
	}

	public static int scales(LivingEntity entity, EquipmentSlot slot) {
		return DragonGear.of(entity.getItemBySlot(slot)).scales();
	}

	/** The level of a whole set: that of its lowest piece. */
	public static int set(LivingEntity entity) {
		return Math.min(Math.min(scales(entity, EquipmentSlot.HEAD), scales(entity, EquipmentSlot.CHEST)), Math.min(scales(entity, EquipmentSlot.LEGS), scales(entity, EquipmentSlot.FEET)));
	}

	/** The breath of the Ender Dragon, and the clouds that it leaves. */
	private static boolean isBreath(DamageSource source) {
		return source.is(DamageTypes.DRAGON_BREATH) || source.is(DamageTypes.INDIRECT_MAGIC) && source.getEntity() instanceof EnderDragon;
	}

	private static void tick(ServerPlayer player) {
		double before = FALLING.getOrDefault(player, 0.0);
		double falling = player.fallDistance;
		if (before > 6 && player.onGround() && scales(player, EquipmentSlot.FEET) >= 3 && !player.isSpectator()) {
			land(player);
		}
		FALLING.put(player, falling);
		DragonElements.tick(player);
		DragonTools.tick(player);
		if ((player.tickCount + player.getId()) % 10 != 0) {
			return;
		}
		refresh(player);
		int head = scales(player, EquipmentSlot.HEAD);
		if (head >= 2 && player.tickCount % 40 < 10 && player.level().getMaxLocalRawBrightness(player.blockPosition()) <= 5) {
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 0, true, false, false));
		}
		if (head >= 3 && player.isCrouching()) {
			for (LivingEntity mob : monsters(player, 20)) {
				mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 25, 0, true, false, false), player);
			}
		}
	}

	static List<LivingEntity> monsters(ServerPlayer player, double radius) {
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius), e -> e instanceof Enemy && e.isAlive() && e.distanceToSqr(player) <= radius * radius);
	}

	/** Armor, toughness and hearts are modifiers on the player, not on the item, so that they never get in the way of what the armor itself gives. */
	static void refresh(ServerPlayer player) {
		int all = 0;
		for (EquipmentSlot slot : DragonGear.SLOTS) {
			all += scales(player, slot);
		}
		int elders = DragonEssence.elders(player);
		modify(player, Attributes.ARMOR, all * 0.5 + elders + DragonWings.worn(player).shards());
		modify(player, Attributes.ARMOR_TOUGHNESS, all * 0.5 + elders);
		modify(player, Attributes.MAX_HEALTH, scales(player, EquipmentSlot.CHEST) * 2 + elders * 2);
		DragonElements.refresh(player);
		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}

	static void modify(ServerPlayer player, Holder<Attribute> attribute, double amount) {
		modify(player, attribute, amount, AttributeModifier.Operation.ADD_VALUE);
	}

	static void modify(ServerPlayer player, Holder<Attribute> attribute, double amount, AttributeModifier.Operation how) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		var id = LivingSeasons.id("dragon_armor");
		AttributeModifier now = instance.getModifier(id);
		if (now == null ? amount == 0 : now.amount() == amount) {
			return;
		}
		if (amount == 0) {
			instance.removeModifier(id);
		} else {
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, how));
		}
	}

	/** Called for every hit on anyone. */
	public static float modifyTaken(LivingEntity target, DamageSource source, float damage) {
		if (!(target instanceof ServerPlayer player) || damage <= 0f) {
			return damage;
		}
		if (source.is(DamageTypeTags.IS_FIRE)) {
			damage *= 1f - FIRE[scales(player, EquipmentSlot.LEGS)];
		}
		if (source.is(DamageTypeTags.IS_FALL)) {
			damage *= 1f - FALL[scales(player, EquipmentSlot.FEET)];
		}
		return DragonWings.soften(player, source, DragonElements.soften(player, source, Tempering.soften(player, source, damage)));
	}

	/** The best boots land like a dragon: monsters around are thrown back. */
	private static void land(ServerPlayer player) {
		ServerLevel level = player.level();
		for (LivingEntity mob : monsters(player, 4)) {
			mob.knockback(1.1, player.getX() - mob.getX(), player.getZ() - mob.getZ(), player.damageSources().playerAttack(player), 0f, true);
		}
		level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 30, 1.2, 0.05, 1.2, 0.1);
		level.playSound(null, player.blockPosition(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 0.7f, 0.9f);
	}

	/** In danger, a whole set throws monsters back and gives its wearer strength. */
	private static void roar(ServerPlayer player) {
		int set = set(player);
		if (set == 0) {
			return;
		}
		long now = player.level().getServer().overworld().getGameTime();
		SkillData data = Skills.data(player);
		int rest = data.has(Perk.DEEP_LUNGS) ? ROAR_REST / 2 : ROAR_REST;
		Long last = ROARED.get(player.getUUID());
		if (last != null && now >= last && now - last < rest) {
			return;
		}
		ROARED.put(player.getUUID(), now);
		ServerLevel level = player.level();
		float damage = data.value(Upgrade.WRATH);
		for (LivingEntity mob : monsters(player, 4 + 2 * set)) {
			mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100 + 40 * set, 0), player);
			if (damage > 0) {
				mob.hurtServer(level, player.damageSources().indirectMagic(player, player), damage);
			}
			DragonElements.roar(player, mob);
			mob.knockback(0.8 + 0.4 * set, player.getX() - mob.getX(), player.getZ() - mob.getZ(), player.damageSources().playerAttack(player), 0f, true);
		}
		player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 80 + 40 * set, set >= 3 ? 1 : 0, true, false, true));
		player.addEffect(new MobEffectInstance(MobEffects.SPEED, 80 + 40 * set, 0, true, false, true));
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY(0.6), player.getZ(), 120, 0.4, 0.5, 0.4, 0.6);
		level.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.8f, 1.3f);
		player.sendSystemMessage(Component.translatable("livingseasons.dragon_armor.roar").withStyle(ChatFormatting.LIGHT_PURPLE), true);
	}
}
