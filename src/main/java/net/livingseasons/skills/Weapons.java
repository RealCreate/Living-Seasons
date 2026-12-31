package net.livingseasons.skills;

import net.livingseasons.danger.Fights;
import net.livingseasons.compat.Mobs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** The weapon skills and the shield: which weapon struck, what its level and perks add, and what a blow sets off. */
final class Weapons {
	/** How far you must fall for a mace hit to be a smash, as in the game itself. */
	private static final double SMASH_FALL = 1.5;

	/** True while a perk deals damage of its own, so that it is not made stronger again or sets off another. */
	private static boolean echo;
	/** Damage of the blow a player is striking right now, for perks that pass part of it on. */
	private static float blow;
	/** Things to do once the game has finished with the hit, which would otherwise overwrite them. */
	private static final List<Runnable> AFTER_HIT = new ArrayList<>();
	private static final Map<ServerPlayer, Long> RALLIED = new WeakHashMap<>();

	private Weapons() {
	}

	/** The weapon skill behind this damage: the weapon in hand, a thrown trident or an arrow. */
	static @Nullable Skill of(ServerPlayer attacker, DamageSource source) {
		if (echo) {
			return null;
		}
		if (source.getDirectEntity() instanceof ThrownTrident) {
			return Skill.TRIDENTS;
		}
		if (source.getDirectEntity() instanceof AbstractArrow) {
			return Skill.ARCHERY;
		}
		return source.getDirectEntity() == attacker ? Skill.forWeapon(attacker.getMainHandItem()) : null;
	}

	private static boolean smashes(ServerPlayer attacker) {
		return attacker.fallDistance > SMASH_FALL && !attacker.isFallFlying();
	}

	static float modifyDamage(ServerPlayer attacker, LivingEntity target, DamageSource source, float damage) {
		Skill skill = of(attacker, source);
		if (skill == null) {
			return damage;
		}
		SkillData data = Skills.data(attacker);
		damage *= 1f + Leveling.bonus(data, skill, SkillsConfig.INSTANCE.combatDamageAtMax);
		switch (skill) {
			case SWORDS -> {
				if (data.has(Perk.CRITICAL_STRIKE) && attacker.getRandom().nextFloat() < 0.15f) {
					damage *= 1.5f;
					Skills.critEffect(target);
				}
				if (data.has(Perk.EXECUTIONER) && target.getHealth() < target.getMaxHealth() * 0.3f) {
					damage *= 1.5f;
				}
			}
			case ARCHERY -> {
				if (data.has(Perk.STEADY_AIM) && attacker.distanceTo(target) >= 24) {
					damage *= 1.3f;
				}
				if (data.has(Perk.HEADHUNTER) && attacker.getRandom().nextFloat() < 0.15f) {
					damage *= 2f;
					Skills.critEffect(target);
				}
			}
			case AXES -> {
				if (data.has(Perk.ARMOR_BREAKER) && Skills.armorPieces(target) > 0) {
					damage *= 1.3f;
				}
			}
			case SPEARS -> {
				if (data.has(Perk.CAVALRY) && attacker.isPassenger()) {
					damage *= 1.4f;
				}
				if (data.has(Perk.FIRST_STRIKE) && target.getHealth() >= target.getMaxHealth()) {
					damage *= 1.4f;
				}
			}
			case MACES -> {
				if (data.has(Perk.METEOR) && smashes(attacker)) {
					damage *= 1.3f;
				}
			}
			case TRIDENTS -> {
				if (data.has(Perk.SEA_HUNTER) && attacker.isInWaterOrRain()) {
					damage *= 1.3f;
				}
				if (target.isInWaterOrRain()) {
					damage *= 1f + data.value(Upgrade.SALT_WOUNDS);
				}
				if (data.has(Perk.THUNDERHEAD) && source.getDirectEntity() instanceof ThrownTrident && attacker.getRandom().nextFloat() < 0.15f) {
					damage += 5f;
					flash(target);
				}
			}
			default -> {
			}
		}
		blow = damage;
		return damage;
	}

	/** Lightning to look at: it starts no fires and turns no villagers into witches. */
	private static void flash(LivingEntity target) {
		if (target.level() instanceof ServerLevel level) {
			LightningBolt bolt = Mobs.<LightningBolt>as(Mobs.LIGHTNING_BOLT).create(level, EntitySpawnReason.TRIGGERED);
			if (bolt != null) {
				bolt.snapTo(target.position());
				bolt.setVisualOnly(true);
				level.addFreshEntity(bolt);
			}
		}
	}

	/** Incoming damage, for the perks that work by holding something. */
	static float modifyTaken(ServerPlayer player, SkillData data, DamageSource source, float damage) {
		if (data.has(Perk.BULWARK) && (player.getMainHandItem().is(Items.SHIELD) || player.getOffhandItem().is(Items.SHIELD))) {
			damage *= 0.9f;
		}
		if (data.has(Perk.PHALANX) && Skill.forWeapon(player.getMainHandItem()) == Skill.SPEARS && source.getEntity() != null
			&& player.getLookAngle().dot(source.getEntity().position().subtract(player.position())) > 0) {
			damage *= 0.8f;
		}
		return damage;
	}

	/** A hit that the target survived. */
	static void onHit(ServerPlayer attacker, LivingEntity target, DamageSource source, float dealt) {
		Skill skill = of(attacker, source);
		if (skill == null) {
			return;
		}
		SkillData data = Skills.data(attacker);
		String type = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
		switch (skill) {
			case SWORDS -> {
				if (data.has(Perk.LIFESTEAL)) {
					attacker.heal(dealt * 0.1f);
				}
			}
			case ARCHERY, TRIDENTS -> {
				if (source.getDirectEntity() != attacker) {
					double distance = attacker.distanceTo(target);
					Skills.addXp(attacker, skill, Math.max(1, Math.round((dealt + (int) (distance / 6)) * Fights.lesson(target, attacker))));
					Skills.trialEvent(attacker, skill, Trial.Kind.ARROW_HIT, type, 1, distance);
				}
				if (skill == Skill.ARCHERY && data.rank(Upgrade.HUNTERS_MARK) > 0) {
					target.addEffect(new MobEffectInstance(MobEffects.GLOWING, Math.round(data.value(Upgrade.HUNTERS_MARK) * 20), 0));
				}
				if (skill == Skill.TRIDENTS && source.getDirectEntity() != attacker && data.has(Perk.HARPOON)) {
					Vec3 pull = attacker.position().subtract(target.position());
					push(target, pull.normalize().scale(Math.min(2.2, 0.35 + pull.length() * 0.09)).add(0, 0.25, 0));
				}
			}
			case AXES -> {
				if (data.has(Perk.CRIPPLING_BLOW)) {
					target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
				}
			}
			case MACES -> {
				if (attacker.getRandom().nextFloat() < data.value(Upgrade.STUNNER)) {
					target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 6));
					target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 3));
				} else if (data.has(Perk.HEAVY_HANDED)) {
					target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 3));
				}
			}
			default -> {
			}
		}
		struck(attacker, target, skill, data, type);
	}

	/** What every hit does, whether the target lived or not. */
	private static void struck(ServerPlayer attacker, LivingEntity target, Skill skill, SkillData data, String type) {
		if (skill == Skill.AXES && data.has(Perk.CLEAVE)) {
			splash(attacker, target, 2.5, blow * 0.3f);
		}
		if (skill == Skill.MACES && smashes(attacker)) {
			Skills.trialEvent(attacker, skill, Trial.Kind.SMASH, type, 1, attacker.fallDistance);
			if (data.has(Perk.AFTERSHOCK)) {
				splash(attacker, target, 4, blow * 0.4f);
			}
		}
	}

	/** Hurts the other monsters around the one that was hit. Never animals, pets or players. */
	private static void splash(ServerPlayer attacker, LivingEntity center, double radius, float damage) {
		ServerLevel level = attacker.level();
		echo = true;
		try {
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(radius),
				e -> e instanceof Enemy && e != center && e.isAlive())) {
				e.hurtServer(level, level.damageSources().playerAttack(attacker), damage);
			}
		} finally {
			echo = false;
		}
	}

	static void onKill(ServerPlayer killer, LivingEntity killed, DamageSource source) {
		String type = BuiltInRegistries.ENTITY_TYPE.getKey(killed.getType()).getPath();
		Skill skill = of(killer, source);
		if (skill == null) {
			return;
		}
		SkillData data = Skills.data(killer);
		if (skill != Skill.ARCHERY) {
			Skills.addXp(killer, skill, Math.max(1, Math.round(Math.max(2, killed.getMaxHealth() / 2f) * Fights.lesson(killed, killer))));
			Skills.trialEvent(killer, skill, Trial.Kind.KILL, type, 1, killer.isPassenger() ? 1 : 0);
		}
		if (source.getDirectEntity() != killer) {
			// The game only reports hits that leave the target alive, so a deadly throw counts here.
			if (skill == Skill.TRIDENTS) {
				Skills.trialEvent(killer, skill, Trial.Kind.ARROW_HIT, type, 1, killer.distanceTo(killed));
			}
			Skills.trialEvent(killer, skill, Trial.Kind.ARROW_KILL, type, 1, killer.distanceTo(killed));
		}
		if (skill == Skill.AXES && data.rank(Upgrade.BLOODLUST) > 0) {
			killer.heal(data.value(Upgrade.BLOODLUST));
		}
		if (skill == Skill.AXES && data.has(Perk.FRENZY)) {
			killer.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 160, 0, true, false, true));
		}
		if (skill == Skill.SPEARS && data.has(Perk.MOMENTUM)) {
			killer.addEffect(new MobEffectInstance(MobEffects.SPEED, 160, 1, true, false, true));
		}
		struck(killer, killed, skill, data, type);
	}

	/** A shield took the blow. */
	static void onBlocked(ServerPlayer player, DamageSource source, float damage) {
		if (source.getEntity() == player || damage <= 0 || echo) {
			return;
		}
		SkillData data = Skills.data(player);
		Skills.addXp(player, Skill.SHIELDS, Math.max(1, Math.round(damage * 2 * (source.getEntity() == null ? 1 : Fights.lesson(source.getEntity(), player)))));
		boolean arrow = source.getDirectEntity() instanceof AbstractArrow;
		String key = arrow ? "arrow" : source.getEntity() == null ? "" : BuiltInRegistries.ENTITY_TYPE.getKey(source.getEntity().getType()).getPath();
		Skills.trialEvent(player, Skill.SHIELDS, Trial.Kind.BLOCK, key, 1, damage);

		if (source.getDirectEntity() instanceof LivingEntity attacker) {
			float back = damage * Leveling.bonus(data, Skill.SHIELDS, SkillsConfig.INSTANCE.shieldReturnAtMax);
			if (back >= 0.5f) {
				echo = true;
				try {
					attacker.hurtServer(player.level(), player.damageSources().thorns(player), back);
				} finally {
					echo = false;
				}
			}
			if (data.has(Perk.SHIELD_BASH)) {
				Vec3 away = attacker.position().subtract(player.position()).multiply(1, 0, 1).normalize();
				push(attacker, away.scale(0.7).add(0, 0.3, 0));
			}
		}
		if (data.has(Perk.RALLY)) {
			long now = player.level().getGameTime();
			Long last = RALLIED.get(player);
			if (last == null || now < last || now - last >= 40) {
				RALLIED.put(player, now);
				player.heal(1f);
			}
		}
		if (arrow && data.has(Perk.ARROW_CATCHER) && !(source.getDirectEntity() instanceof ThrownTrident)) {
			var caught = source.getDirectEntity();
			AFTER_HIT.add(() -> {
				if (!caught.isRemoved()) {
					caught.discard();
					ItemStack stack = new ItemStack(Items.ARROW);
					if (!player.getInventory().add(stack)) {
						Block.popResource(player.level(), player.blockPosition(), stack);
					}
					player.level().playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.4f);
				}
			});
		}
	}

	private static void push(LivingEntity target, Vec3 motion) {
		AFTER_HIT.add(() -> {
			if (target.isAlive()) {
				target.setDeltaMovement(motion);
				target.needsSync = true;
			}
		});
	}

	static void tick() {
		if (!AFTER_HIT.isEmpty()) {
			List<Runnable> now = List.copyOf(AFTER_HIT);
			AFTER_HIT.clear();
			now.forEach(Runnable::run);
		}
	}

	/** Every 5 seconds, for whoever holds a trident in the water. */
	static void tidewalk(ServerPlayer player, SkillData data) {
		if (data.has(Perk.TIDEWALKER) && player.isInWater() && player.getMainHandItem().is(Items.TRIDENT)) {
			player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 240, 0, true, false, true));
			player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 240, 0, true, false, true));
		}
	}
}
