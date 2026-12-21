package net.livingseasons.skills;

import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * One rank track per kind of tool, plus armor. Each track has four mission goals: reaching the
 * n-th goal raises you from Novice to the next rank, up to Master.
 */
public enum Track {
	AXE("axe", "Axe", "trees felled", ItemTags.AXES, 10, 50, 150, 400),
	PICKAXE("pickaxe", "Pickaxe", "mining points (stone 1, ore 10)", ItemTags.PICKAXES, 500, 2500, 8000, 20000),
	SHOVEL("shovel", "Shovel", "blocks dug", ItemTags.SHOVELS, 300, 1500, 5000, 12000),
	HOE("hoe", "Hoe", "ripe crops harvested", ItemTags.HOES, 50, 250, 800, 2000),
	SWORD("sword", "Sword", "hostile mobs slain with a sword", ItemTags.SWORDS, 25, 100, 300, 800),
	BOW("bow", "Bow", "arrow hits (long shots count 3)", null, 20, 100, 300, 800),
	ARMOR("armor", "Armor", "hardship points (damage taken in armor, time in blizzards)", null, 150, 750, 2500, 6000);

	public static final String[] RANK_NAMES = {"Novice", "Apprentice", "Journeyman", "Expert", "Master"};
	public static final int MAX_RANK = RANK_NAMES.length - 1;

	public final String id;
	public final String displayName;
	public final String mission;
	private final @Nullable TagKey<Item> tag;
	private final int[] goals;

	Track(String id, String displayName, String mission, @Nullable TagKey<Item> tag, int... goals) {
		this.id = id;
		this.displayName = displayName;
		this.mission = mission;
		this.tag = tag;
		this.goals = goals;
	}

	/** Rank 0 (Novice) to 4 (Master) for this much progress. */
	public int rankFor(int progress) {
		int rank = 0;
		for (int goal : goals) {
			if (progress >= Math.max(1, Math.round(goal * SkillsConfig.INSTANCE.missionGoalMultiplier))) {
				rank++;
			}
		}
		return rank;
	}

	/** Progress needed for the next rank, or -1 at Master. */
	public int nextGoal(int progress) {
		int rank = rankFor(progress);
		return rank >= goals.length ? -1 : Math.max(1, Math.round(goals[rank] * SkillsConfig.INSTANCE.missionGoalMultiplier));
	}

	/** Which tool track an item belongs to, or null if it is not a ranked tool. Armor is handled separately. */
	public static @Nullable Track forTool(ItemStack stack) {
		if (stack.isEmpty()) {
			return null;
		}
		for (Track t : values()) {
			if (t.tag != null && stack.is(t.tag)) {
				return t;
			}
		}
		if (stack.is(Items.BOW) || stack.is(Items.CROSSBOW)) {
			return BOW;
		}
		return null;
	}
}
