package net.livingseasons.dragonarmor;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.backpack.PackPowers;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.survival.BodyTemperature;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the scales of the seven kinds do on armor, and those of the elder dragon. Every scale lets a little less of any harm
 * through and guards against the harm of its own element, more with every piece that has it. On all four pieces it also gives
 * an ability, and answers blows with the breath of that dragon.
 */
public final class DragonElements {
	private static final int WHOLE = DragonGear.SLOTS.length;
	/** How much of the harm of its own element each piece keeps off. */
	private static final float EMBER = 0.2f, FROST = 0.25f, BLOOM = 0.2f, SUN = 0.15f, SOUL = 0.25f, TIDE = 0.25f, VOID = 0.1f;
	private static final float SLIP = 0.125f;

	/** Game time at which a set of elder armor last saved each player. */
	private static final Map<UUID, Long> RISEN = new HashMap<>();
	/** The kinds of which someone wears all four, worked out twice a second. */
	private static final Map<UUID, List<DragonKind>> FULL = new HashMap<>();

	private DragonElements() {
	}

	static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer player) || !wardsOff(player, source));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof ServerPlayer player && source.getDirectEntity() instanceof LivingEntity attacker && attacker != player) {
				answer(player, attacker);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Enemy && source.getEntity() instanceof ServerPlayer player && full(player).contains(DragonKind.SOUL)) {
				player.heal(2);
			}
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> !(entity instanceof ServerPlayer player) || !rise(player, source));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			RISEN.clear();
			FULL.clear();
		});
	}

	/** The kinds that someone wears on all four pieces. */
	public static List<DragonKind> full(ServerPlayer player) {
		return FULL.getOrDefault(player.getUUID(), List.of());
	}

	private static boolean isCold(DamageSource source) {
		return source.is(DamageTypeTags.IS_FREEZING) || source.is(BodyTemperature.HYPOTHERMIA);
	}

	/** Harm that cannot touch someone with four scales of its element, and blows that go right through the void. */
	private static boolean wardsOff(ServerPlayer player, DamageSource source) {
		List<DragonKind> full = full(player);
		if (full.isEmpty() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		if (full.contains(DragonKind.FROST) && isCold(source) || full.contains(DragonKind.TIDE) && source.is(DamageTypeTags.IS_DROWNING)
			|| full.contains(DragonKind.SOUL) && source.is(DamageTypes.WITHER) || full.contains(DragonKind.SUN) && source.is(BodyTemperature.HEATSTROKE)) {
			return true;
		}
		if (full.contains(DragonKind.VOID) && source.getEntity() != null && player.getInvulnerableTime() <= 10 && player.getRandom().nextFloat() < SLIP) {
			ServerLevel level = player.level();
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY(0.5), player.getZ(), 40, 0.3, 0.6, 0.3, 0.2);
			level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.5f, 1.6f);
			return true;
		}
		return false;
	}

	/** How much of a hit gets through. */
	static float soften(ServerPlayer player, DamageSource source, float damage) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return damage;
		}
		int all = 0;
		for (DragonKind kind : DragonKind.values()) {
			all += DragonEssence.worn(player, kind);
		}
		int elders = DragonEssence.elders(player);
		if (all == 0 && elders == 0) {
			return damage;
		}
		damage *= (1 - DragonConfig.INSTANCE.guardPerElement * all) * (1 - DragonConfig.INSTANCE.guardPerElder * elders);
		if (source.is(DamageTypeTags.IS_FIRE)) {
			damage *= 1 - EMBER * DragonEssence.worn(player, DragonKind.EMBER);
		}
		if (isCold(source)) {
			damage *= 1 - FROST * DragonEssence.worn(player, DragonKind.FROST);
		}
		if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.THORNS) || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH)) {
			damage *= 1 - BLOOM * DragonEssence.worn(player, DragonKind.BLOOM);
		}
		if (source.is(DamageTypeTags.IS_EXPLOSION)) {
			damage *= 1 - SUN * DragonEssence.worn(player, DragonKind.SUN);
		}
		if (source.is(DamageTypes.WITHER) || source.is(DamageTypes.WITHER_SKULL) || source.is(DamageTypes.SONIC_BOOM)) {
			damage *= 1 - SOUL * DragonEssence.worn(player, DragonKind.SOUL);
		}
		if (source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypeTags.IS_LIGHTNING)) {
			damage *= 1 - TIDE * DragonEssence.worn(player, DragonKind.TIDE);
		}
		if (source.is(DamageTypeTags.IS_PROJECTILE)) {
			damage *= 1 - VOID * DragonEssence.worn(player, DragonKind.VOID);
		}
		return damage;
	}

	/** How the weather feels through scales of frost and sun. */
	public static float feels(ServerPlayer player, float feel) {
		return PackPowers.feels(player, feel) * (1 - 0.25f * DragonEssence.worn(player, feel < 0 ? DragonKind.FROST : DragonKind.SUN));
	}

	/** Whoever strikes someone in a full set meets the breath of one of its dragons. */
	private static void answer(ServerPlayer player, LivingEntity attacker) {
		List<DragonKind> full = full(player);
		if (full.isEmpty() || !attacker.isAlive() || player.isAlliedTo(attacker)) {
			return;
		}
		DragonKind kind = full.get(player.getRandom().nextInt(full.size()));
		kind.touch(player.level(), attacker, player);
		sparks(player.level(), attacker, kind, 10);
	}

	static void sparks(ServerLevel level, LivingEntity on, DragonKind kind, int count) {
		level.sendParticles(new DustParticleOptions(kind.color, 1.2f), on.getX(), on.getY(0.6), on.getZ(), count, on.getBbWidth() * 0.4, on.getBbHeight() * 0.25, on.getBbWidth() * 0.4, 0);
	}

	/** The roar of a set carries every element that is whole in it. */
	static void roar(ServerPlayer player, LivingEntity mob) {
		for (DragonKind kind : full(player)) {
			kind.touch(player.level(), mob, player);
		}
	}

	/** Every tick. */
	static void tick(ServerPlayer player) {
		List<DragonKind> full = full(player);
		if (full.isEmpty() || player.isSpectator()) {
			return;
		}
		if (full.contains(DragonKind.EMBER) && player.isOnFire()) {
			player.clearFire();
		}
		if (full.contains(DragonKind.FROST) && player.getTicksFrozen() > 0) {
			player.setTicksFrozen(0);
		}
		if (full.contains(DragonKind.TIDE) && player.getAirSupply() < player.getMaxAirSupply()) {
			player.setAirSupply(player.getMaxAirSupply());
		}
		if (full.contains(DragonKind.SOUL)) {
			player.removeEffect(MobEffects.WITHER);
		}
		if (full.contains(DragonKind.SUN)) {
			player.removeEffect(MobEffects.BLINDNESS);
			player.removeEffect(MobEffects.DARKNESS);
		}
		if (full.contains(DragonKind.BLOOM)) {
			player.removeEffect(MobEffects.POISON);
			if (player.tickCount % 80 == 0 && player.getHealth() < player.getMaxHealth() && player.getCombatTracker().getCombatDuration() == 0) {
				player.heal(1);
			}
		}
	}

	/** Twice a second, and when something was forged. */
	static void refresh(ServerPlayer player) {
		List<DragonKind> full = new ArrayList<>();
		for (DragonKind kind : DragonKind.values()) {
			if (DragonEssence.worn(player, kind) == WHOLE) {
				full.add(kind);
			}
		}
		FULL.put(player.getUUID(), full);
		int elders = DragonEssence.elders(player);
		DragonPowers.modify(player, Attributes.WATER_MOVEMENT_EFFICIENCY, full.contains(DragonKind.TIDE) ? 1 : 0);
		DragonPowers.modify(player, Attributes.KNOCKBACK_RESISTANCE, 0.25 * elders);
	}

	/** A whole set of elder armor does not let its wearer die. After that it has to gather its strength for a while. */
	private static boolean rise(ServerPlayer player, DamageSource source) {
		int minutes = DragonConfig.INSTANCE.elderRiseMinutes;
		if (minutes == 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || DragonEssence.elders(player) < WHOLE) {
			return false;
		}
		long now = player.level().getServer().overworld().getGameTime();
		Long last = RISEN.get(player.getUUID());
		if (last != null && now >= last && now - last < minutes * 1200L) {
			return false;
		}
		RISEN.put(player.getUUID(), now);
		player.setHealth(player.getMaxHealth() / 2);
		player.clearFire();
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 2, true, false, true));
		player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1, true, false, true));
		ServerLevel level = player.level();
		for (LivingEntity mob : DragonPowers.monsters(player, 10)) {
			roar(player, mob);
			mob.knockback(2, player.getX() - mob.getX(), player.getZ() - mob.getZ(), player.damageSources().playerAttack(player), 0f, true);
		}
		for (DragonKind kind : DragonKind.values()) {
			level.sendParticles(new DustParticleOptions(kind.color, 2.2f), player.getX(), player.getY(0.5), player.getZ(), 40, 1.6, 1, 1.6, 0);
		}
		level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY(0.5), player.getZ(), 80, 0.3, 0.5, 0.3, 0.35);
		level.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.5f, 0.7f);
		level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7f, 0.7f);
		player.sendSystemMessage(Component.translatable("livingseasons.dragon_armor.rise").withStyle(ChatFormatting.GOLD), true);
		Deeds.event(player, "dragoncraft", "rise", 1);
		LivingSeasons.LOGGER.debug("Elder armor saved {}", player.getPlainTextName());
		return true;
	}
}
