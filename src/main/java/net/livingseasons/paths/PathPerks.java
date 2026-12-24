package net.livingseasons.paths;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

import java.util.Map;
import java.util.WeakHashMap;

/** What the perks and bonuses do, as far as it needs more than one line where it happens. */
public final class PathPerks {
	private static final int RUSH_TICKS = 200;
	private static final int RUSH_MOST = 10;

	private record Rush(int slain, long until) {
	}

	private static final Map<ServerPlayer, Rush> RUSHES = new WeakHashMap<>();

	private PathPerks() {
	}

	static void onKill(ServerPlayer player) {
		if (Paths.has(player, PathPerk.BATTLE_RUSH)) {
			RUSHES.put(player, new Rush(Math.min(RUSH_MOST, rush(player) + 1), player.level().getGameTime() + RUSH_TICKS));
		}
	}

	private static int rush(ServerPlayer player) {
		Rush rush = RUSHES.get(player);
		return rush == null || player.level().getGameTime() >= rush.until ? 0 : rush.slain;
	}

	/** Damage from a player to anything. */
	public static float modifyDealt(ServerPlayer player, LivingEntity target, float damage) {
		if (!Paths.on()) {
			return damage;
		}
		if (target instanceof Enemy) {
			damage *= 1 + Paths.bonus(player, Path.FIGHTER);
		}
		if (Paths.has(player, PathPerk.BATTLE_RUSH)) {
			damage *= 1 + 0.02f * rush(player);
		}
		return riding(player) && Paths.has(player, PathPerk.AS_ONE) ? damage * 1.2f : damage;
	}

	/** Damage on its way to a player. */
	public static float modifyTaken(ServerPlayer player, DamageSource source, float damage) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return damage;
		}
		if (player.getHealth() < 8 && Paths.has(player, PathPerk.LAST_STAND)) {
			damage *= 0.8f;
		}
		return riding(player) && Paths.has(player, PathPerk.AS_ONE) ? damage * 0.85f : damage;
	}

	private static boolean riding(ServerPlayer player) {
		return player.getVehicle() instanceof LivingEntity;
	}

	/** Four times a second, and when a level is set. */
	public static void refresh(ServerPlayer player) {
		modify(player, Attributes.MOVEMENT_SPEED, Paths.bonus(player, Path.EXPLORER), AttributeModifier.Operation.ADD_MULTIPLIED_BASE, false);
		modify(player, Attributes.BLOCK_INTERACTION_RANGE, Paths.has(player, PathPerk.LONG_REACH) ? 1 : 0, AttributeModifier.Operation.ADD_VALUE, false);
		// Saved with the player, or joining again would cut their health back.
		modify(player, Attributes.MAX_HEALTH, Paths.has(player, PathPerk.CHAMPIONS_HEART) ? 6 : 0, AttributeModifier.Operation.ADD_VALUE, true);
		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}

	private static void modify(ServerPlayer player, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation, boolean saved) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		var id = LivingSeasons.id("path");
		AttributeModifier current = instance.getModifier(id);
		if (current == null ? amount == 0 : current.amount() == amount) {
			return;
		}
		if (amount == 0) {
			instance.removeModifier(id);
		} else if (saved) {
			instance.addOrReplacePermanentModifier(new AttributeModifier(id, amount, operation));
		} else {
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
		}
	}
}
