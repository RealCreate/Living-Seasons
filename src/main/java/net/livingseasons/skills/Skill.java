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
 * The skills. Each levels from 1 to 100 with XP from the work itself. Every 20 levels it stops at a cap
 * until you pass that tier's trial, which gives you the next title. At Journeyman and Master you pick a perk.
 */
public enum Skill {
	WOODCUTTING("woodcutting", "Woodcutting", ItemTags.AXES, Season.WINTER, 1.25f, "firewood season",
		List.of(
			Trial.distinct("wc1", "Fell trees of 3 different kinds", 3, Trial.Kind.TREE_FELLED, e -> e.key()),
			Trial.count("wc2", "Fell 10 trees in winter", 10, Trial.Kind.TREE_FELLED, e -> e.season() == Season.WINTER ? 1 : 0),
			Trial.count("wc3", "Fell a big tree of 40 or more logs", 1, Trial.Kind.TREE_FELLED, e -> e.amount() >= 40 ? 1 : 0),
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
			Trial.count("sw4", "Slay a warden, wither, dragon or elder guardian", 1, Trial.Kind.KILL,
				e -> switch (e.key()) {
					case "warden", "wither", "elder_guardian", "ender_dragon" -> 1;
					default -> 0;
				})),
		Perk.CRITICAL_STRIKE, Perk.LIFESTEAL, Perk.EXECUTIONER, Perk.GUARDIAN),
	ARCHERY("archery", "Archery", null, Season.FALL, 1.2f, "hunting season",
		List.of(
			Trial.count("ar1", "Hit 10 targets from 24 or more blocks", 10, Trial.Kind.ARROW_HIT, e -> e.distance() >= 24 ? 1 : 0),
			Trial.count("ar2", "Hit 5 phantoms, ghasts, blazes, breezes or vexes", 5, Trial.Kind.ARROW_HIT,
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
		Perk.WINTER_COAT, Perk.THICK_SKIN, Perk.IRON_WILL, Perk.SECOND_WIND),
	FISHING("fishing", "Fishing", null, Season.SUMMER, 1.25f, "season of long evenings",
		List.of(
			Trial.distinct("fi1", "Catch 3 different kinds of fish", 3, Trial.Kind.CATCH, e -> isFish(e.key()) ? e.key() : null),
			Trial.count("fi2", "Catch 20 fish in winter", 20, Trial.Kind.CATCH, e -> isFish(e.key()) && e.season() == Season.WINTER ? 1 : 0),
			Trial.count("fi3", "Fish up 5 treasures", 5, Trial.Kind.CATCH, e -> e.key().equals("treasure") ? 1 : 0),
			Trial.count("fi4", "Catch 15 pufferfish or tropical fish", 15, Trial.Kind.CATCH, e -> e.key().equals("pufferfish") || e.key().equals("tropical_fish") ? 1 : 0)),
		Perk.DOUBLE_CATCH, Perk.TREASURE_ANGLER, Perk.ICE_FISHER, Perk.SALVAGER),
	HUSBANDRY("husbandry", "Husbandry", null, Season.SPRING, 1.5f, "lambing season",
		List.of(
			Trial.distinct("hu1", "Breed 3 different animals", 3, Trial.Kind.BREED, e -> e.key()),
			Trial.count("hu2", "Breed 20 animals in spring", 20, Trial.Kind.BREED, e -> e.season() == Season.SPRING ? 1 : 0),
			Trial.distinct("hu3", "Tame 3 different animals", 3, Trial.Kind.TAME, e -> e.key()),
			Trial.distinct("hu4", "Breed 8 different animals", 8, Trial.Kind.BREED, e -> e.key())),
		Perk.BUTCHER, Perk.SHEPHERD, Perk.NURSERY, Perk.LOYAL_PACK),
	AGILITY("agility", "Agility", null, Season.SUMMER, 1.2f, "season of dry trails",
		List.of(
			Trial.count("ag1", "Run 5000 blocks", 5000, Trial.Kind.MOVE, e -> e.key().equals("run") ? e.amount() : 0),
			Trial.count("ag2", "Survive a fall of 12 or more blocks", 1, Trial.Kind.FALL, e -> e.distance() >= 12 ? 1 : 0),
			Trial.count("ag3", "Swim 1000 blocks", 1000, Trial.Kind.MOVE, e -> e.key().equals("swim") ? e.amount() : 0),
			Trial.count("ag4", "Survive a fall of 30 or more blocks", 1, Trial.Kind.FALL, e -> e.distance() >= 30 ? 1 : 0)),
		Perk.SOFT_LANDING, Perk.MOUNTAIN_GOAT, Perk.DODGE, Perk.MARATHON),
	LUCK("luck", "Luck", null, Season.SPRING, 1.25f, "clover season",
		List.of(
			Trial.distinct("lu1", "Open treasure chests in 3 kinds of places", 3, Trial.Kind.CHEST, e -> e.key()),
			Trial.count("lu2", "Open 5 chests in nether fortresses or bastions", 5, Trial.Kind.CHEST, e -> e.key().equals("nether_bridge") || e.key().equals("bastion") ? 1 : 0),
			Trial.count("lu3", "Open 5 chests in ancient cities or trial chambers", 5, Trial.Kind.CHEST, e -> e.key().equals("ancient_city") || e.key().equals("trial_chambers") ? 1 : 0),
			Trial.count("lu4", "Open 3 chests in end cities", 3, Trial.Kind.CHEST, e -> e.key().equals("end_city_treasure") ? 1 : 0)),
		Perk.TREASURE_SENSE, Perk.LUCKY_STRIKE, Perk.JACKPOT, Perk.NINE_LIVES),
	AXES("axes", "Axes", null, null, 1f, null,
		List.of(
			Trial.count("ax1", "Slay 10 zombies", 10, Trial.Kind.KILL, e -> any(e.key(), "zombie", "husk", "drowned", "zombie_villager")),
			Trial.count("ax2", "Slay 10 pillagers or vindicators", 10, Trial.Kind.KILL, e -> any(e.key(), "pillager", "vindicator")),
			Trial.count("ax3", "Slay 5 piglin brutes", 5, Trial.Kind.KILL, e -> any(e.key(), "piglin_brute")),
			Trial.count("ax4", "Slay 3 ravagers", 3, Trial.Kind.KILL, e -> any(e.key(), "ravager"))),
		Perk.CLEAVE, Perk.FRENZY, Perk.ARMOR_BREAKER, Perk.CRIPPLING_BLOW),
	SPEARS("spears", "Spears", ItemTags.SPEARS, null, 1f, null,
		List.of(
			Trial.count("sp1", "Slay 10 spiders", 10, Trial.Kind.KILL, e -> any(e.key(), "spider", "cave_spider")),
			Trial.count("sp2", "Slay 10 creepers", 10, Trial.Kind.KILL, e -> any(e.key(), "creeper")),
			Trial.count("sp3", "Slay 10 monsters while riding", 10, Trial.Kind.KILL, e -> e.distance() > 0 ? 1 : 0),
			Trial.count("sp4", "Slay 10 hoglins or zoglins", 10, Trial.Kind.KILL, e -> any(e.key(), "hoglin", "zoglin"))),
		Perk.CAVALRY, Perk.FIRST_STRIKE, Perk.MOMENTUM, Perk.PHALANX),
	MACES("maces", "Maces", null, null, 1f, null,
		List.of(
			Trial.count("ma1", "Land 10 smash attacks", 10, Trial.Kind.SMASH, e -> 1),
			Trial.count("ma2", "Smash something from 10 or more blocks up", 1, Trial.Kind.SMASH, e -> e.distance() >= 10 ? 1 : 0),
			Trial.count("ma3", "Slay 10 breezes", 10, Trial.Kind.KILL, e -> any(e.key(), "breeze")),
			Trial.count("ma4", "Smash something from 40 or more blocks up", 1, Trial.Kind.SMASH, e -> e.distance() >= 40 ? 1 : 0)),
		Perk.FEATHERWEIGHT, Perk.HEAVY_HANDED, Perk.METEOR, Perk.AFTERSHOCK),
	TRIDENTS("tridents", "Tridents", null, null, 1f, null,
		List.of(
			Trial.count("tr1", "Slay 10 drowned", 10, Trial.Kind.KILL, e -> any(e.key(), "drowned")),
			Trial.count("tr2", "Hit 10 targets from 15 or more blocks", 10, Trial.Kind.ARROW_HIT, e -> e.distance() >= 15 ? 1 : 0),
			Trial.count("tr3", "Slay 10 guardians", 10, Trial.Kind.KILL, e -> any(e.key(), "guardian")),
			Trial.count("tr4", "Slay an elder guardian", 1, Trial.Kind.KILL, e -> any(e.key(), "elder_guardian"))),
		Perk.SEA_HUNTER, Perk.HARPOON, Perk.THUNDERHEAD, Perk.TIDEWALKER),
	SHIELDS("shields", "Shields", null, null, 1f, null,
		List.of(
			Trial.count("sh1", "Block 20 attacks", 20, Trial.Kind.BLOCK, e -> 1),
			Trial.count("sh2", "Block 30 arrows", 30, Trial.Kind.BLOCK, e -> any(e.key(), "arrow")),
			Trial.count("sh3", "Block 5 creeper explosions", 5, Trial.Kind.BLOCK, e -> any(e.key(), "creeper")),
			Trial.count("sh4", "Block 5 hits from ravagers", 5, Trial.Kind.BLOCK, e -> any(e.key(), "ravager"))),
		Perk.BULWARK, Perk.SHIELD_BASH, Perk.RALLY, Perk.ARROW_CATCHER),
	EXPLORATION("exploration", "Exploration", null, Season.FALL, 1.25f, "season of clear skies",
		List.of(
			Trial.distinct("ex1", "Discover 8 biomes", 8, Trial.Kind.BIOME, e -> e.key()),
			Trial.distinct("ex2", "Find 5 kinds of structures", 5, Trial.Kind.STRUCTURE, e -> e.key()),
			Trial.distinct("ex3", "Discover 5 biomes outside the Overworld", 5, Trial.Kind.BIOME, e -> e.distance() > 0 ? e.key() : null),
			Trial.distinct("ex4", "Discover 40 biomes", 40, Trial.Kind.BIOME, e -> e.key())),
		Perk.PATHFINDER, Perk.FRESH_EYES, Perk.TRAILBLAZER, Perk.CAVE_EYES),
	RIDING("riding", "Riding", null, Season.SPRING, 1.25f, "foaling season",
		List.of(
			Trial.count("ri1", "Ride 3000 blocks", 3000, Trial.Kind.RIDE, Trial.Event::amount),
			Trial.count("ri2", "Slay 10 monsters while riding", 10, Trial.Kind.KILL, e -> 1),
			Trial.distinct("ri3", "Ride 5 different kinds of animals", 5, Trial.Kind.RIDE, Trial.Event::key),
			Trial.count("ri4", "Ride 3000 blocks in the Nether or the End", 3000, Trial.Kind.RIDE, e -> e.distance() > 0 ? e.amount() : 0)),
		Perk.HORSE_WHISPERER, Perk.WAR_MOUNT, Perk.WHISTLE, Perk.GOOD_CARE),
	ENCHANTING("enchanting", "Enchanting", null, Season.WINTER, 1.25f, "season of long nights",
		List.of(
			Trial.distinct("en1", "Carve 5 different runes", 5, Trial.Kind.CARVE, Trial.Event::key),
			Trial.distinct("en2", "Carve a rune in every season", 4, Trial.Kind.CARVE, e -> e.season().name()),
			Trial.count("en3", "Carve 3 runes that are worth step V or more", 3, Trial.Kind.CARVE, e -> e.amount() >= 5 ? 1 : 0),
			Trial.count("en4", "Carve 5 times with greater runes", 5, Trial.Kind.CARVE, e -> e.distance() > 0 ? 1 : 0)),
		Perk.FINE_GRINDER, Perk.THRIFTY_CARVER, Perk.DEEP_CARVER, Perk.RUNE_FINDER),
	/** Learned in the End, from a dragonsmith's scroll. Until then it gives nothing and counts nothing. */
	DRAGONCRAFT("dragoncraft", "Dragoncraft", null, null, 1f, null,
		List.of(
			Trial.distinct("dc1", "Graft scales onto 4 different kinds of armor", 4, Trial.Kind.GRAFT, Trial.Event::key),
			Trial.count("dc2", "Fly 10000 blocks on your own wings", 10000, Trial.Kind.WINGS, Trial.Event::amount),
			Trial.count("dc3", "Stop 50 arrows with your wings", 50, Trial.Kind.WING_GUARD, Trial.Event::amount),
			Trial.count("dc4", "Defeat the Ender Dragon 8 times", 8, Trial.Kind.DRAGON, Trial.Event::amount)),
		Perk.SCALE_SAVER, Perk.DEEP_LUNGS, Perk.STRONG_PINIONS, Perk.UNBROKEN_GUARD),
	ALCHEMY("alchemy", "Alchemy", null, Season.FALL, 1.25f, "season of roots and berries",
		List.of(
			Trial.distinct("al1", "Brew 4 different potions", 4, Trial.Kind.BREW, e -> e.distance() == 1 ? e.key() : null),
			Trial.count("al2", "Make 12 potions stronger or longer", 12, Trial.Kind.BREW, e -> e.distance() == 2 ? 1 : 0),
			Trial.distinct("al3", "Brew 8 different potions", 8, Trial.Kind.BREW, e -> e.distance() == 1 ? e.key() : null),
			Trial.count("al4", "Brew 12 lingering potions", 12, Trial.Kind.BREW, e -> any(e.key(), "lingering"))),
		Perk.QUICK_BOIL, Perk.BOTTOMLESS_FLASK, Perk.FRUGAL_BREWER, Perk.IRON_STOMACH);

	/** The chapters of the skills book. */
	public enum Chapter {
		CRAFTS("Crafts"), COMBAT("Combat"), ADVENTURE("Adventure"), LORE("Lore");

		public final String displayName;

		Chapter(String displayName) {
			this.displayName = displayName;
		}

		/** The skills in this chapter, in the order the book lists them. */
		public List<Skill> skills() {
			return switch (this) {
				case CRAFTS -> List.of(WOODCUTTING, MINING, DIGGING, FARMING, FISHING, HUSBANDRY);
				case COMBAT -> List.of(SWORDS, AXES, SPEARS, MACES, TRIDENTS, ARCHERY);
				case ADVENTURE -> List.of(AGILITY, TOUGHNESS, SHIELDS, RIDING);
				case LORE -> List.of(ENCHANTING, ALCHEMY, EXPLORATION, LUCK, DRAGONCRAFT);
			};
		}
	}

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

	/** The chapter of the skills book that this skill is in. */
	public Chapter chapter() {
		for (Chapter c : Chapter.values()) {
			if (c.skills().contains(this)) {
				return c;
			}
		}
		throw new IllegalStateException(id + " is in no chapter");
	}

	private static int any(String key, String... wanted) {
		return List.of(wanted).contains(key) ? 1 : 0;
	}

	private static boolean isFish(String key) {
		return !key.equals("treasure") && !key.equals("junk");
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
		if (stack.is(Items.FISHING_ROD)) {
			return FISHING;
		}
		if (stack.is(Items.SHEARS)) {
			return HUSBANDRY;
		}
		if (stack.is(Items.MACE)) {
			return MACES;
		}
		if (stack.is(Items.TRIDENT)) {
			return TRIDENTS;
		}
		if (stack.is(Items.SHIELD)) {
			return SHIELDS;
		}
		return null;
	}

	/** The skill that fighting with this item in hand trains, or null. An axe is a tool too: chopping with it is Woodcutting. */
	public static @Nullable Skill forWeapon(ItemStack stack) {
		if (stack.is(ItemTags.AXES)) {
			return AXES;
		}
		Skill skill = forTool(stack);
		return skill == SWORDS || skill == SPEARS || skill == MACES || skill == TRIDENTS ? skill : null;
	}

	/** The two perks to choose from at Journeyman (tier 0) or Master (tier 1). */
	public Perk[] perkOptions(int perkTier) {
		return new Perk[]{perks[perkTier * 2], perks[perkTier * 2 + 1]};
	}
}
