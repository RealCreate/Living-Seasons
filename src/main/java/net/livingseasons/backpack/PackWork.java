package net.livingseasons.backpack;

import net.livingseasons.carts.CartTier.Cost;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.DragonConfig;
import net.livingseasons.dragonarmor.Dragoncraft;
import net.livingseasons.dragonarmor.Work;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What the next piece of work on a backpack takes: the step to the next level, or the scales of one of the seven kinds. Both
 * the server and the page of the backpack ask here, so that they never disagree.
 *
 * @param costs what is used up
 * @param xp    experience levels
 * @param level Dragoncraft level that it needs, or 0 if it has nothing to do with dragons
 */
public record PackWork(List<Cost> costs, int xp, int level) {
	/** How near a dragon forge has to be, in blocks. */
	public static final int REACH = 5;
	private static final DragonConfig.Step SCALES = new DragonConfig.Step(15, 8, 2, 15);

	/** Why it can't be done yet. */
	public enum Missing {
		KINDS, SKILL, FORGE, PARTS, XP
	}

	/** The step to the next level, or null at the top. */
	public static @Nullable PackWork up(PackTier tier, SkillData data) {
		return switch (tier) {
			case TRAVELER, IRONBOUND, ROYAL -> new PackWork(tier.next().costs, 0, 0);
			case BLACKFORGED -> dragon(SCALES, Work.SCALES, null, data);
			case DRAGONSCALE -> dragon(DragonConfig.INSTANCE.elder, Work.ELDER, null, data);
			case ELDER -> null;
		};
	}

	/** Scales of one more kind. */
	public static PackWork sew(PackScales scales, DragonKind kind, SkillData data) {
		DragonConfig.Step[] steps = DragonConfig.INSTANCE.elements;
		return dragon(steps[Math.min(scales.size(), steps.length - 1)], Work.ELEMENT, kind, data);
	}

	private static PackWork dragon(DragonConfig.Step step, Work work, @Nullable DragonKind kind, SkillData data) {
		DragonConfig.Step price = Dragoncraft.price(step, work, data);
		List<Cost> costs = new ArrayList<>();
		costs.add(new Cost(null, DragonArmor.part(work, kind), price.parts()));
		if (price.glue() > 0) {
			costs.add(new Cost(null, DragonArmor.glue(), price.glue()));
		}
		if (work == Work.SCALES) {
			costs.add(new Cost(null, Items.LEATHER, 16));
		}
		return new PackWork(costs, price.xp(), step.level());
	}

	/** The first thing that keeps a player from doing it, or null. */
	public @Nullable Missing missing(Player player, boolean forge) {
		if (player.isCreative()) {
			return null;
		}
		if (level > 0 && !Dragoncraft.open(Skills.data(player), new DragonConfig.Step(level, 0, 0, 0))) {
			return Missing.SKILL;
		}
		if (costs.stream().anyMatch(c -> c.owned(player) < c.count())) {
			return Missing.PARTS;
		}
		if (player.experienceLevel < xp) {
			return Missing.XP;
		}
		return level > 0 && !forge ? Missing.FORGE : null;
	}

	void pay(Player player) {
		if (!player.isCreative()) {
			costs.forEach(c -> c.take(player));
			player.giveExperienceLevels(-xp);
		}
	}

	public static boolean nearForge(Player player) {
		return forge(player) != null;
	}

	static @Nullable BlockPos forge(Player player) {
		BlockPos at = player.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-REACH, -REACH, -REACH), at.offset(REACH, REACH, REACH))) {
			if (player.level().getBlockState(pos).is(DragonArmor.FORGE)) {
				return pos.immutable();
			}
		}
		return null;
	}
}
