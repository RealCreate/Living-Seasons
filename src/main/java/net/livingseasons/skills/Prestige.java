package net.livingseasons.skills;

import net.livingseasons.LivingSeasons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Prestige: a skill at level 100 can start again at level 1. The bonus, the perks and the passed trials stay, every level
 * takes more XP than the last time round, and each prestige gives points for the skill's {@link Upgrade}s.
 */
public final class Prestige {
	private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
	private static final long ABSORPTION_DELAY = 600;

	/** Upgrades that are attribute modifiers, and so also work on the client. */
	private record Boost(Upgrade upgrade, Holder<Attribute> attribute, AttributeModifier.Operation operation, boolean held) {
	}

	private static final List<Boost> BOOSTS = List.of(
		held(Upgrade.LONG_ARMS, Attributes.BLOCK_INTERACTION_RANGE, AttributeModifier.Operation.ADD_VALUE),
		held(Upgrade.LONG_HAFT, Attributes.BLOCK_INTERACTION_RANGE, AttributeModifier.Operation.ADD_VALUE),
		always(Upgrade.SURE_STEP, Attributes.MOVEMENT_EFFICIENCY, AttributeModifier.Operation.ADD_VALUE),
		always(Upgrade.HEARTY, Attributes.MAX_HEALTH, AttributeModifier.Operation.ADD_VALUE),
		always(Upgrade.DEEP_BREATH, Attributes.OXYGEN_BONUS, AttributeModifier.Operation.ADD_VALUE),
		held(Upgrade.QUICK_BLADE, Attributes.ATTACK_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
		held(Upgrade.WIDE_SWEEP, Attributes.SWEEPING_DAMAGE_RATIO, AttributeModifier.Operation.ADD_VALUE),
		held(Upgrade.HEAVY_SWING, Attributes.ATTACK_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
		held(Upgrade.CHARGE, Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
		held(Upgrade.FIRM_GRIP, Attributes.KNOCKBACK_RESISTANCE, AttributeModifier.Operation.ADD_VALUE),
		held(Upgrade.SKYFALL, Attributes.SAFE_FALL_DISTANCE, AttributeModifier.Operation.ADD_VALUE),
		held(Upgrade.SEA_LEGS, Attributes.WATER_MOVEMENT_EFFICIENCY, AttributeModifier.Operation.ADD_VALUE),
		held(Upgrade.STALKER, Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
		always(Upgrade.SPRING_HEELS, Attributes.JUMP_STRENGTH, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
		always(Upgrade.CATS_PAWS, Attributes.SNEAKING_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
		always(Upgrade.STONE_BLOOD, Attributes.MAX_ABSORPTION, AttributeModifier.Operation.ADD_VALUE),
		held(Upgrade.BRACED, Attributes.KNOCKBACK_RESISTANCE, AttributeModifier.Operation.ADD_VALUE),
		held(Upgrade.PLATED, Attributes.ARMOR, AttributeModifier.Operation.ADD_VALUE));

	/** Game time each player was last hurt, for Stone Blood. */
	private static final Map<ServerPlayer, Long> HURT = new WeakHashMap<>();

	private Prestige() {
	}

	private static Boost held(Upgrade upgrade, Holder<Attribute> attribute, AttributeModifier.Operation operation) {
		return new Boost(upgrade, attribute, operation, true);
	}

	private static Boost always(Upgrade upgrade, Holder<Attribute> attribute, AttributeModifier.Operation operation) {
		return new Boost(upgrade, attribute, operation, false);
	}

	public static String roman(int prestige) {
		return prestige < ROMAN.length ? ROMAN[prestige] : String.valueOf(prestige);
	}

	/** Whether a skill can go on to its next prestige now. */
	public static boolean ready(SkillData data, Skill skill) {
		return data.level(skill) >= Skill.MAX_LEVEL && data.prestige(skill) < SkillsConfig.INSTANCE.maxPrestige;
	}

	/** Starts the next prestige. False if the skill is not ready for it. */
	public static boolean begin(ServerPlayer player, Skill skill) {
		SkillData data = Skills.data(player);
		if (!SkillsConfig.INSTANCE.skills || !ready(data, skill)) {
			return false;
		}
		int prestige = data.prestige(skill) + 1;
		Skills.set(player, data.withPrestige(skill, prestige).withPassed(skill, skill.trials.size()).withXp(skill, 0));
		player.level().getServer().getPlayerList().broadcastSystemMessage(Component.empty().append(player.getDisplayName())
			.append(Component.literal(" has reached ").withStyle(ChatFormatting.GRAY))
			.append(Component.literal(skill.displayName + " Prestige " + roman(prestige)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)), false);
		player.sendSystemMessage(Component.literal("You have " + SkillsConfig.INSTANCE.pointsPerPrestige + " points for its upgrades. Press K to spend them.").withStyle(ChatFormatting.AQUA));
		if (skill == Skill.WOODCUTTING && prestige == 1 && SkillsConfig.INSTANCE.treeFelling) {
			player.sendSystemMessage(Component.literal("No tree is too big for you now. Even the giants come down in one go.").withStyle(ChatFormatting.AQUA));
		}
		player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 0.8f);
		return true;
	}

	/** Buys the next rank of an upgrade. False if there are not enough points, or no rank left. */
	public static boolean buy(ServerPlayer player, Upgrade upgrade) {
		SkillData data = Skills.data(player);
		if (!SkillsConfig.INSTANCE.skills || !canBuy(data, upgrade)) {
			return false;
		}
		int rank = data.rank(upgrade) + 1;
		Skills.set(player, data.withRank(upgrade, rank));
		player.sendSystemMessage(Component.literal(upgrade.displayName() + " " + roman(rank)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal("  " + upgrade.description()).withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false))));
		player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1f);
		return true;
	}

	public static boolean canBuy(SkillData data, Upgrade upgrade) {
		int rank = data.rank(upgrade);
		return rank < Upgrade.MAX_RANK && data.points(upgrade.skill()) >= Upgrade.cost(rank);
	}

	/** Whether there is anything to spend this skill's points on. */
	public static boolean hasChoice(SkillData data, Skill skill) {
		for (Upgrade u : Upgrade.of(skill)) {
			if (canBuy(data, u)) {
				return true;
			}
		}
		return false;
	}

	private static boolean holds(ServerPlayer player, Skill skill) {
		var stack = player.getMainHandItem();
		if (skill == Skill.SHIELDS) {
			return stack.is(Items.SHIELD) || player.getOffhandItem().is(Items.SHIELD);
		}
		return Skill.forTool(stack) == skill || Skill.forWeapon(stack) == skill;
	}

	/** Four times a second, and whenever skills change. */
	static void refresh(ServerPlayer player) {
		SkillData data = Skills.data(player);
		for (Boost b : BOOSTS) {
			AttributeInstance instance = player.getAttribute(b.attribute);
			if (instance == null) {
				continue;
			}
			float amount = SkillsConfig.INSTANCE.skills && (!b.held || holds(player, b.upgrade.skill())) ? data.value(b.upgrade) : 0;
			var id = LivingSeasons.id("upgrade/" + b.upgrade.id());
			AttributeModifier current = instance.getModifier(id);
			if (current == null ? amount == 0 : current.amount() == amount) {
				continue;
			}
			if (amount == 0) {
				instance.removeModifier(id);
			} else if (b.upgrade == Upgrade.HEARTY) {
				// Saved with the player, or joining again would cut their health back to 10 hearts.
				instance.addOrReplacePermanentModifier(new AttributeModifier(id, amount, b.operation));
			} else {
				instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, b.operation));
			}
			if (b.upgrade == Upgrade.HEARTY && player.getHealth() > player.getMaxHealth()) {
				player.setHealth(player.getMaxHealth());
			}
		}
		float absorption = data.value(Upgrade.STONE_BLOOD);
		if (SkillsConfig.INSTANCE.skills && absorption > 0 && player.isAlive() && player.getAbsorptionAmount() < absorption
			&& player.level().getGameTime() - HURT.getOrDefault(player, -ABSORPTION_DELAY) >= ABSORPTION_DELAY) {
			player.setAbsorptionAmount(absorption);
		}
	}

	/** Damage on its way to a player: fire hurts less, and Stone Blood has to wait again. */
	static float modifyTaken(ServerPlayer player, SkillData data, DamageSource source, float damage) {
		if (source.is(DamageTypeTags.IS_FIRE)) {
			damage *= Math.max(0f, 1f - data.value(Upgrade.FIREPROOF));
		}
		if (damage > 0 && data.rank(Upgrade.STONE_BLOOD) > 0) {
			HURT.put(player, player.level().getGameTime());
		}
		return damage;
	}

	/** Fire does nothing at all at the last rank of Fireproof. */
	static boolean ignores(ServerPlayer player, DamageSource source) {
		return SkillsConfig.INSTANCE.skills && source.is(DamageTypeTags.IS_FIRE) && Skills.data(player).rank(Upgrade.FIREPROOF) >= Upgrade.MAX_RANK;
	}
}
