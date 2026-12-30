package net.livingseasons.bosses;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the legendary runes and the season weapons do. Every boss has one power for weapons and one for armor. A season weapon
 * has the power of its boss in it, and can still hold a legendary rune of another. Powers only ever touch monsters.
 */
public final class BossPowers {
	private static final Map<BossKind, List<ResourceKey<Enchantment>>> RUNES = Map.of(
		BossKind.THORN_STAG, List.of(key("bramble"), key("second_spring")),
		BossKind.CINDER_GIANT, List.of(key("eruption"), key("ember_skin")),
		BossKind.HOLLOW_REAPER, List.of(key("harvest"), key("fading")),
		BossKind.FROST_MATRIARCH, List.of(key("rime"), key("ice_shell")));
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** When each player's powers are ready again, by game time. */
	private static final Map<UUID, Map<String, Long>> READY = new HashMap<>();
	private static final Map<UUID, Integer> BLOWS = new HashMap<>();
	/** While a power hurts others, so that it does not set itself off. */
	private static boolean busy;

	private BossPowers() {
	}

	private static ResourceKey<Enchantment> key(String name) {
		return ResourceKey.create(Registries.ENCHANTMENT, LivingSeasons.id(name));
	}

	/** The rune for weapons, then the one for armor. */
	public static List<ResourceKey<Enchantment>> runes(BossKind kind) {
		return RUNES.get(kind);
	}

	/** The boss that leaves this rune, or null for any other rune. */
	public static @Nullable BossKind bossOf(Holder<Enchantment> rune) {
		ResourceKey<Enchantment> key = rune.unwrapKey().orElse(null);
		for (Map.Entry<BossKind, List<ResourceKey<Enchantment>>> e : RUNES.entrySet()) {
			if (e.getValue().contains(key)) {
				return e.getKey();
			}
		}
		return null;
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (busy || !(entity.level() instanceof ServerLevel level)) {
				return;
			}
			if (source.getEntity() instanceof ServerPlayer player && entity instanceof Enemy && taken > 0 && (source.getDirectEntity() == player || source.getDirectEntity() instanceof Projectile)) {
				strike(level, player, entity, false);
			} else if (entity instanceof ServerPlayer player && taken > 0) {
				struck(level, player, source);
			}
		});
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (!busy && killer instanceof ServerPlayer player && killed instanceof Enemy && source.getDirectEntity() == player) {
				strike(level, player, killed, true);
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer player) || !fades(player, source));
		net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			READY.remove(handler.player.getUUID());
			BLOWS.remove(handler.player.getUUID());
		});
	}

	private static int rune(ServerPlayer player, ItemStack stack, BossKind kind, int which) {
		return player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(RUNES.get(kind).get(which)).map(e -> EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(e)).orElse(0);
	}

	/** How strong a boss's power is in the weapon of a player: from a rune, from a season weapon, or both. */
	private static int weapon(ServerPlayer player, BossKind kind) {
		ItemStack stack = player.getMainHandItem();
		int own = BossItems.weaponOf(stack) == kind ? (BossItems.level(stack) + 1) / 2 : 0;
		return own + rune(player, stack, kind, 0);
	}

	private static int armor(ServerPlayer player, BossKind kind) {
		int most = 0;
		for (EquipmentSlot slot : ARMOR) {
			most = Math.max(most, rune(player, player.getItemBySlot(slot), kind, 1));
		}
		return most;
	}

	private static boolean ready(ServerPlayer player, String power, int ticks) {
		long now = player.level().getGameTime();
		Map<String, Long> all = READY.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
		if (all.getOrDefault(power, 0L) > now) {
			return false;
		}
		all.put(power, now + ticks);
		return true;
	}

	private static List<LivingEntity> monsters(ServerLevel level, LivingEntity around, double reach) {
		return level.getEntitiesOfClass(LivingEntity.class, around.getBoundingBox().inflate(reach), e -> e instanceof Enemy && e.isAlive() && e != around);
	}

	private static void hurt(ServerLevel level, ServerPlayer player, LivingEntity who, float damage) {
		busy = true;
		try {
			who.damageCooldownTime = 0;
			who.hurtServer(level, level.damageSources().indirectMagic(player, player), damage);
		} finally {
			busy = false;
		}
	}

	// --- Weapons ---

	private static void strike(ServerLevel level, ServerPlayer player, LivingEntity target, boolean killed) {
		double x = target.getX(), y = target.getY(0.5), z = target.getZ();
		if (BossItems.weaponOf(player.getMainHandItem()) != null) {
			Deeds.max(player, "max/season_weapon", BossItems.level(player.getMainHandItem()));
		}
		int power = weapon(player, BossKind.HOLLOW_REAPER);
		if (power > 0) {
			if (killed) {
				// Harvest: a kill heals, and withers what stands around it.
				player.heal(1 + power);
				level.sendParticles(ParticleTypes.SOUL, x, y, z, 8 + 3 * power, 0.4, 0.5, 0.4, 0.04);
				for (LivingEntity other : monsters(level, target, 3 + 0.5 * power)) {
					other.addEffect(new MobEffectInstance(MobEffects.WITHER, 40 + 20 * power, 1), player);
				}
			} else if (target.isAlive() && target.getHealth() < target.getMaxHealth() * 0.35f) {
				hurt(level, player, target, 1.5f * power);
			}
		}
		if (killed || !target.isAlive()) {
			return;
		}
		power = weapon(player, BossKind.THORN_STAG);
		if (power > 0 && ready(player, "bramble", 60)) {
			// Bramble: roots hold it where it is.
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20 + 10 * power, 5), player);
			level.sendParticles(new DustParticleOptions(BossKind.THORN_STAG.color, 1.5f), x, target.getY() + 0.3, z, 24, 0.6, 0.3, 0.6, 0);
			level.playSound(null, x, y, z, SoundEvents.CREAKING_ATTACK, SoundSource.PLAYERS, 1, 0.7f);
			hurt(level, player, target, 2 + 2 * power);
		}
		power = weapon(player, BossKind.CINDER_GIANT);
		if (power > 0 && BLOWS.merge(player.getUUID(), 1, Integer::sum) % 4 == 0) {
			// Eruption: every fourth blow bursts into fire.
			level.sendParticles(ParticleTypes.LAVA, x, y, z, 14, 0.5, 0.4, 0.5, 0);
			level.sendParticles(ParticleTypes.FLAME, x, y, z, 50, 1, 0.5, 1, 0.12);
			level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6f, 1.5f);
			for (LivingEntity other : monsters(level, target, 3)) {
				other.igniteForSeconds(4);
				hurt(level, player, other, 3 + 2 * power);
			}
			target.igniteForSeconds(4);
			hurt(level, player, target, 3 + 2 * power);
		}
		power = weapon(player, BossKind.FROST_MATRIARCH);
		if (power > 0 && ready(player, "rime", 40)) {
			// Rime: the frost jumps over to those who stand close.
			chill(target, power, player);
			level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 30, 0.8, 0.5, 0.8, 0.08);
			level.playSound(null, x, y, z, SoundEvents.PLAYER_HURT_FREEZE, SoundSource.PLAYERS, 0.8f, 1.2f);
			for (LivingEntity other : monsters(level, target, 2 + power)) {
				chill(other, power, player);
				hurt(level, player, other, 2 + 1.5f * power);
			}
		}
	}

	private static void chill(LivingEntity who, int power, ServerPlayer player) {
		who.setTicksFrozen(who.getTicksRequiredToFreeze() + 40 * power);
		who.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40 + 20 * power, 1), player);
	}

	// --- Armor ---

	private static void struck(ServerLevel level, ServerPlayer player, DamageSource source) {
		if (!player.isAlive()) {
			return;
		}
		int power = armor(player, BossKind.THORN_STAG);
		if (power > 0 && player.getHealth() < player.getMaxHealth() * 0.4f && ready(player, "second_spring", 1800)) {
			// Second Spring: close to death, new life grows.
			player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80 + 40 * power, 2));
			level.sendParticles(ParticleTypes.CHERRY_LEAVES, player.getX(), player.getY(0.7), player.getZ(), 50, 1, 0.8, 1, 0);
			level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 2, 0.8f);
		}
		power = armor(player, BossKind.CINDER_GIANT);
		if (power > 0) {
			if (source.is(DamageTypeTags.IS_FIRE)) {
				player.clearFire();
			} else if (source.getEntity() instanceof LivingEntity attacker && attacker instanceof Enemy && attacker.distanceTo(player) < 6 && ready(player, "ember_skin", 20)) {
				// Ember Skin: whoever strikes it burns.
				attacker.igniteForSeconds(3 + power);
				level.sendParticles(ParticleTypes.FLAME, attacker.getX(), attacker.getY(0.5), attacker.getZ(), 16, 0.4, 0.5, 0.4, 0.04);
				hurt(level, player, attacker, 2 + 2 * power);
			}
		}
		power = armor(player, BossKind.FROST_MATRIARCH);
		if (power > 0 && source.getEntity() instanceof Enemy && player.getHealth() < player.getMaxHealth() * 0.6f && ready(player, "ice_shell", 1200)) {
			// Ice Shell: ice takes the next blows, and slows everyone around.
			player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 300, power));
			level.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY(0.5), player.getZ(), 70, 1.5, 0.8, 1.5, 0.1);
			level.playSound(null, player.blockPosition(), SoundEvents.BRITTLE_ICE_CRACK, SoundSource.PLAYERS, 1.5f, 0.6f);
			for (LivingEntity other : monsters(level, player, 4 + power)) {
				chill(other, power, player);
			}
		}
	}

	/** Fading: now and then a blow goes right through. */
	private static boolean fades(ServerPlayer player, DamageSource source) {
		if (busy || !(source.getEntity() instanceof Enemy) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		int power = armor(player, BossKind.HOLLOW_REAPER);
		if (power == 0 || player.getRandom().nextFloat() >= 0.05f * power || !ready(player, "fading", 60)) {
			return false;
		}
		player.level().sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY(0.5), player.getZ(), 24, 0.4, 0.6, 0.4, 0.02);
		player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6f, 1.6f);
		return true;
	}
}
