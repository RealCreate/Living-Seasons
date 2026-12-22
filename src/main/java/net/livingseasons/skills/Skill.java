package net.livingseasons.skills;

import net.livingseasons.season.Season;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The seven skills. Each levels from 1 to 100 with XP from the work itself. Every 20 levels it stops at a cap
 * until you pass that tier's trial, which gives you the next title. At Journeyman and Master you pick a perk.
 */
public enum Skill {
	WOODCUTTING("woodcutting", "Woodcutting", ItemTags.AXES, Season.WINTER, 1.25f, "firewood season",
		List.of(
			Trial.distinct("wc1", "Fell trees of 3 different kinds", 3, Trial.Kind.TREE_FELLED, e -> e.key()),
			Trial.count("wc2", "Fell 10 trees in winter", 10, Trial.Kind.TREE_FELLED, e -> e.season() == Season.WINTER ? 1 : 0),
			Trial.count("wc3", "Fell a giant tree of 40 or more logs", 1, Trial.Kind.TREE_FELLED, e -> e.amount() >= 40 ? 1 : 0),
			Trial.distinct("wc4", "Fell trees of 6 different kinds", 6, Trial.Kind.TREE_FELLED, e -> e.key())),
		Perk.LOG_CARRIER, Perk.REPLANTER, Perk.CLEAN_CUT, Perk.GIANT_SLAYER),
	MINING("mining", "Mining", ItemTags.PICKAXES, null, 1f, null,
		List.of(
			Trial.count("mi1", "Mine 20 iron ore", 20, Trial.Kind.ORE_MINED, e -> e.key().equals("iron") ? 1 : 0),
			Trial.count("mi2", "Mine 5 diamond ore", 5, Trial.Kind.ORE_MINED, e -> e.key().equals("diamond") ? 1 : 0),
			Trial.count("mi3", "Mine 500 blocks below y 0", 500, Trial.Kind.BLOCK_MINED, e -> e.distance() < 0 ? 1 : 0),
			Trial.count("mi4", "Mine 4 ancient debris", 4, Trial.Kind.ORE_MINED, e -> e.key().equals("netherite") ? 1 : 0)),
		Perk.VEIN_MINER, Perk.PROSPECTOR, Perk.DEEP_DELVER, Perk.GOLD_RUSH),
	DIGGING("digging", "Digging", ItemTags.SHOVELS, Season.SUMMER, 1.2f, "soft summer ground",
		List.of(
			Trial.count("di1", "Dig 64 gravel", 64, Trial.Kind.DUG, e -> e.key().equals("gravel") ? 1 : 0),
			Trial.count("di2", "Shovel 200 snow", 200, Trial.Kind.DUG, e -> e.key().startsWith("snow") ? 1 : 0),
			Trial.count("di3", "Dig 64 clay", 64, Trial.Kind.DUG, e -> e.key().equals("clay") ? 1 : 0),
			Trial.count("di4", "Dig 64 soul sand or soul soil", 64, Trial.Kind.DUG, e -> e.key().startsWith("soul_") ? 1 : 0)),
		Perk.TREASURE_HUNTER, Perk.SNOW_PLOUGH, Perk.ARCHAEOLOGIST, Perk.WIDE_SHOVEL),
	FARMING("farming", "Farming", ItemTags.HOES, Season.FALL, 1.5f, "harvest season",
		List.of(
			Trial.distinct("fa1", "Harvest 4 different crops", 4, Trial.Kind.HARVEST, e -> e.key()),
			Trial.count("fa2", "Harvest 64 crops in fall", 64, Trial.Kind.HARVEST, e -> e.season() == Season.FALL ? 1 : 0),
			Trial.count("fa3", "Harvest 100 melons or pumpkins", 100, Trial.Kind.HARVEST, e -> e.key().equals("melon") || e.key().equals("pumpkin") ? 1 : 0),
			Trial.count("fa4", "Harvest 64 nether wart", 64, Trial.Kind.HARVEST, e -> e.key().equals("nether_wart") ? 1 : 0)),
		Perk.REPLANT, Perk.GREEN_THUMB, Perk.HARVEST_MOON, Perk.BUMPER_CROP),
	SWORDS("swords", "Swords", ItemTags.SWORDS, null, 1f, null,
		List.of(
			Trial.count("sw1", "Slay 10 skeletons", 10, Trial.Kind.KILL, e -> e.key().equals("skeleton") || e.key().equals("stray") || e.key().equals("bogged") ? 1 : 0),
			Trial.count("sw2", "Slay 5 endermen", 5, Trial.Kind.KILL, e -> e.key().equals("enderman") ? 1 : 0),
			Trial.count("sw3", "Slay 10 blazes or wither skeletons", 10, Trial.Kind.KILL, e -> e.key().equals("blaze") || e.key().equals("wither_skeleton") ? 1 : 0),
			Trial.count("sw4", "Slay a warden, wither, elder guardian or ender dragon", 1, Trial.Kind.KILL,
				e -> switch (e.key()) {
					case "warden", "wither", "elder_guardian", "ender_dragon" -> 1;
					default -> 0;
				})),
		Perk.CRITICAL_STRIKE, Perk.LIFESTEAL, Perk.EXECUTIONER, Perk.GUARDIAN),
	ARCHERY("archery", "Archery", null, Season.FALL, 1.2f, "hunting season",
		List.of(
			Trial.count("ar1", "Hit 10 targets from 24 or more blocks", 10, Trial.Kind.ARROW_HIT, e -> e.distance() >= 24 ? 1 : 0),
			Trial.count("ar2", "Hit 5 flying mobs (phantoms, ghasts, blazes, breezes, vexes)", 5, Trial.Kind.ARROW_HIT,
				e -> switch (e.key()) {
					case "phantom", "ghast", "blaze", "breeze", "vex" -> 1;
					default -> 0;
				}),
			Trial.count("ar3", "Hit 10 targets from 40 or more blocks", 10, Trial.Kind.ARROW_HIT, e -> e.distance() >= 40 ? 1 : 0),
			Trial.count("ar4", "Slay 10 mobs with arrows from 40 or more blocks", 10, Trial.Kind.ARROW_KILL, e -> e.distance() >= 40 ? 1 : 0)),
		Perk.ARROW_RETRIEVAL, Perk.STEADY_AIM, Perk.PINNING_SHOT, Perk.HEADHUNTER),
	TOUGHNESS("toughness", "Toughness", null, Season.WINTER, 1.5f, "winter hardship",
		List.of(
			Trial.count("to1", "Spend 2 minutes in blizzards wearing armor", 120, Trial.Kind.BLIZZARD, e -> e.amount()),
			Trial.count("to2", "Take 200 damage while wearing armor", 200, Trial.Kind.DAMAGE_TAKEN, e -> e.amount()),
			Trial.count("to3", "Survive a single hit of 15 or more damage", 1, Trial.Kind.DAMAGE_TAKEN, e -> e.distance() >= 15 ? 1 : 0),
			Trial.count("to4", "Spend 20 minutes in blizzards wearing armor", 1200, Trial.Kind.BLIZZARD, e -> e.amount())),
		Perk.WINTER_COAT, Perk.THICK_SKIN, Perk.IRON_WILL, Perk.SECOND_WIND);

	public static final int MAX_LEVEL = 100;
	public static final int TIER_LEVELS = 20;
	public static final String[] TITLES = {"Novice", "Apprentice", "Journeyman", "Expert", "Master", "Grandmaster"};

	public final String id;
	public final String displayName;
	private final @Nullable TagKey<Item> tool;
	/** The season this skill earns bonus XP in, and how much. */
	public final @Nullable Season bonusSeason;
	public final float bonusMultiplier;
	public final @Nullable String bonusReason;
	public final List<Trial> trials;
	/** Journeyman perk options, then Master perk options. */
	public final Perk[] perks;

	Skill(String id, String displayName, @Nullable TagKey<Item> tool, @Nullable Season bonusSeason, float bonusMultiplier,
		@Nullable String bonusReason, List<Trial> trials, Perk... perks) {
		this.id = id;
		this.displayName = displayName;
		this.tool = tool;
		this.bonusSeason = bonusSeason;
		this.bonusMultiplier = bonusMultiplier;
		this.bonusReason = bonusReason;
		this.trials = trials;
		this.perks = perks;
	}

	public static @Nullable Skill byId(String id) {
		for (Skill s : values()) {
			if (s.id.equals(id)) {
				return s;
			}
		}
		return null;
	}

	/** The skill a held tool trains, or null if it is not one of the skill tools. Armor is Toughness, handled separately. */
	public static @Nullable Skill forTool(ItemStack stack) {
		if (stack.isEmpty()) {
			return null;
		}
		for (Skill s : values()) {
			if (s.tool != null && stack.is(s.tool)) {
				return s;
			}
		}
		if (stack.is(Items.BOW) || stack.is(Items.CROSSBOW)) {
			return ARCHERY;
		}
		return null;
	}

	/** The two perks to choose from at Journeyman (tier 0) or Master (tier 1). */
	public Perk[] perkOptions(int perkTier) {
		return new Perk[]{perks[perkTier * 2], perks[perkTier * 2 + 1]};
	}
}
