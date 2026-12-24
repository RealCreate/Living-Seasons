package net.livingseasons.client.skills;

import net.livingseasons.carving.Carving;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.season.Season;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Trial;
import net.livingseasons.skills.Upgrade;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

/** The item that stands for each skill, trial, perk and season in the skills book. */
public final class SkillIcons {
	private static final Map<Item, ItemStack> STACKS = new HashMap<>();

	private SkillIcons() {
	}

	static ItemStack stack(Item item) {
		return STACKS.computeIfAbsent(item, ItemStack::new);
	}

	/** For the gifts of the paths. A bundle, because chests look like presents only in December. */
	static final ItemStack GIFT = new ItemStack(Items.BUNDLE);

	static ItemStack of(Path path) {
		return stack(switch (path) {
			case FIGHTER -> Items.DIAMOND_SWORD;
			case EXPLORER -> Items.SPYGLASS;
			case SETTLER -> Items.HAY_BLOCK;
			case RIDER -> Items.SADDLE;
			case TRADER -> Items.EMERALD;
		});
	}

	static ItemStack of(PathPerk perk) {
		return stack(switch (perk) {
			case BATTLE_RUSH -> Items.BLAZE_POWDER;
			case LAST_STAND -> Items.TOTEM_OF_UNDYING;
			case CHAMPIONS_HEART -> Items.GOLDEN_APPLE;
			case LIGHT_PACK -> Items.BREAD;
			case STONE_FRIEND -> Items.AMETHYST_CLUSTER;
			case KEEN_EYE -> Items.ENDER_EYE;
			case LONG_REACH -> Items.SCAFFOLDING;
			case GOOD_NEIGHBOR -> Items.CAKE;
			case BOUNTIFUL_LAND -> Items.WHEAT;
			case STEADY_SEAT -> Items.DIAMOND_HORSE_ARMOR;
			case KIND_HAND -> Items.GOLDEN_CARROT;
			case AS_ONE -> Items.IRON_SPEAR;
			case HAGGLER -> Items.GOLD_NUGGET;
			case SWIFT_WHEELS -> Items.CHEST_MINECART;
			case GOLDEN_TONGUE -> Items.WRITTEN_BOOK;
		});
	}

	public static ItemStack of(Skill skill) {
		return stack(switch (skill) {
			case WOODCUTTING -> Items.IRON_AXE;
			case MINING -> Items.IRON_PICKAXE;
			case DIGGING -> Items.IRON_SHOVEL;
			case FARMING -> Items.WHEAT;
			case SWORDS -> Items.IRON_SWORD;
			case ARCHERY -> Items.BOW;
			case TOUGHNESS -> Items.IRON_CHESTPLATE;
			case FISHING -> Items.FISHING_ROD;
			case HUSBANDRY -> Items.EGG;
			case AGILITY -> Items.LEATHER_BOOTS;
			case LUCK -> Items.RABBIT_FOOT;
			case AXES -> Items.DIAMOND_AXE;
			case SPEARS -> Items.IRON_SPEAR;
			case MACES -> Items.MACE;
			case TRIDENTS -> Items.TRIDENT;
			case SHIELDS -> Items.SHIELD;
			case EXPLORATION -> Items.COMPASS;
			case RIDING -> Items.SADDLE;
			case ENCHANTING -> Items.ENCHANTING_TABLE;
			case DRAGONCRAFT -> DragonArmor.SCALE;
			case ALCHEMY -> Items.BREWING_STAND;
		});
	}

	static ItemStack of(Upgrade upgrade) {
		return stack(switch (upgrade.id()) {
			case "mastery" -> Items.NETHER_STAR;
			case "tailwind" -> Items.FEATHER;
			case "wrath" -> Items.DRAGON_HEAD;
			case "vigor" -> Items.GLISTERING_MELON_SLICE;
			case "spare_bottle" -> Items.GLASS_BOTTLE;
			case "long_arms" -> Items.STICK;
			case "golden_bough" -> Items.GOLDEN_APPLE;
			case "long_haft" -> Items.STICK;
			case "rich_seam" -> Items.RAW_GOLD;
			case "sure_step" -> Items.SOUL_SAND;
			case "buried_riches" -> Items.EMERALD;
			case "hearty" -> Items.BREAD;
			case "golden_harvest" -> Items.GOLDEN_CARROT;
			case "deep_breath" -> Items.TURTLE_HELMET;
			case "full_creel" -> Items.COD;
			case "companion" -> Items.BONE;
			case "plenty" -> Items.BEEF;
			case "quick_blade" -> Items.GOLDEN_SWORD;
			case "wide_sweep" -> Items.FEATHER;
			case "heavy_swing" -> Items.GOLDEN_AXE;
			case "bloodlust" -> Items.REDSTONE;
			case "charge" -> Items.SUGAR;
			case "firm_grip" -> Items.LEATHER;
			case "skyfall" -> Items.WIND_CHARGE;
			case "stunner" -> Items.BELL;
			case "sea_legs" -> Items.NAUTILUS_SHELL;
			case "salt_wounds" -> Items.PRISMARINE_CRYSTALS;
			case "stalker" -> Items.LEATHER_BOOTS;
			case "hunters_mark" -> Items.SPECTRAL_ARROW;
			case "quiet_traveler" -> Items.LEATHER_HELMET;
			case "tales" -> Items.EXPERIENCE_BOTTLE;
			case "spring_heels" -> Items.SLIME_BALL;
			case "cats_paws" -> Items.STRING;
			case "gem_eye" -> Items.EMERALD;
			case "charmed" -> Items.RABBIT_FOOT;
			case "stone_blood" -> Items.STONE;
			case "fireproof" -> Items.MAGMA_CREAM;
			case "braced" -> Items.ANVIL;
			case "plated" -> Items.IRON_INGOT;
			case "high_leap" -> Items.RABBIT_HIDE;
			case "barding" -> Items.IRON_HORSE_ARMOR;
			case "steady_hand" -> Items.AMETHYST_SHARD;
			case "keen_eye" -> Items.ENDER_EYE;
			default -> Items.PAPER;
		});
	}

	static ItemStack of(Season season) {
		return stack(switch (season) {
			case SPRING -> Items.PINK_TULIP;
			case SUMMER -> Items.SUNFLOWER;
			case FALL -> Items.PUMPKIN;
			case WINTER -> Items.SNOWBALL;
		});
	}

	static ItemStack of(Trial trial) {
		return stack(switch (trial.id()) {
			case "wc1" -> Items.OAK_LOG;
			case "wc2" -> Items.SPRUCE_LOG;
			case "wc3" -> Items.DARK_OAK_LOG;
			case "wc4" -> Items.CHERRY_LOG;
			case "mi1" -> Items.IRON_ORE;
			case "mi2" -> Items.DIAMOND_ORE;
			case "mi3" -> Items.DEEPSLATE;
			case "mi4" -> Items.ANCIENT_DEBRIS;
			case "di1" -> Items.GRAVEL;
			case "di2" -> Items.SNOW_BLOCK;
			case "di3" -> Items.CLAY;
			case "di4" -> Items.SOUL_SAND;
			case "fa1" -> Items.CARROT;
			case "fa2" -> Items.HAY_BLOCK;
			case "fa3" -> Items.MELON;
			case "fa4" -> Items.NETHER_WART;
			case "sw1" -> Items.BONE;
			case "sw2" -> Items.ENDER_PEARL;
			case "sw3" -> Items.BLAZE_ROD;
			case "sw4" -> Items.NETHER_STAR;
			case "ar1" -> Items.TARGET;
			case "ar2" -> Items.PHANTOM_MEMBRANE;
			case "ar3" -> Items.SPYGLASS;
			case "ar4" -> Items.SPECTRAL_ARROW;
			case "to1" -> Items.SNOWBALL;
			case "to2" -> Items.SHIELD;
			case "to3" -> Items.ANVIL;
			case "to4" -> Items.BLUE_ICE;
			case "fi1" -> Items.COD;
			case "fi2" -> Items.ICE;
			case "fi3" -> Items.NAUTILUS_SHELL;
			case "fi4" -> Items.PUFFERFISH;
			case "hu1" -> Items.WHEAT;
			case "hu2" -> Items.PINK_TULIP;
			case "hu3" -> Items.BONE;
			case "hu4" -> Items.GOLDEN_CARROT;
			case "ag1" -> Items.DIRT_PATH;
			case "ag2" -> Items.HAY_BLOCK;
			case "ag3" -> Items.WATER_BUCKET;
			case "ag4" -> Items.FEATHER;
			case "lu1" -> Items.CHEST;
			case "lu2" -> Items.GILDED_BLACKSTONE;
			case "lu3" -> Items.TRIAL_KEY;
			case "lu4" -> Items.PURPUR_BLOCK;
			case "ax1" -> Items.ROTTEN_FLESH;
			case "ax2" -> Items.CROSSBOW;
			case "ax3" -> Items.GOLDEN_AXE;
			case "ax4" -> Items.SADDLE;
			case "sp1" -> Items.SPIDER_EYE;
			case "sp2" -> Items.GUNPOWDER;
			case "sp3" -> Items.SADDLE;
			case "sp4" -> Items.PORKCHOP;
			case "ma1" -> Items.MACE;
			case "ma2" -> Items.WIND_CHARGE;
			case "ma3" -> Items.BREEZE_ROD;
			case "ma4" -> Items.ELYTRA;
			case "tr1" -> Items.COPPER_INGOT;
			case "tr2" -> Items.TARGET;
			case "tr3" -> Items.PRISMARINE_SHARD;
			case "tr4" -> Items.WET_SPONGE;
			case "sh1" -> Items.SHIELD;
			case "sh2" -> Items.ARROW;
			case "sh3" -> Items.TNT;
			case "sh4" -> Items.SADDLE;
			case "ex1" -> Items.MAP;
			case "ex2" -> Items.BELL;
			case "ex3" -> Items.END_STONE;
			case "ex4" -> Items.FILLED_MAP;
			case "ri1" -> Items.SADDLE;
			case "ri2" -> Items.IRON_SPEAR;
			case "ri3" -> Items.CARROT_ON_A_STICK;
			case "ri4" -> Items.WARPED_FUNGUS_ON_A_STICK;
			case "en1" -> Items.ENCHANTING_TABLE;
			case "en2" -> Items.CLOCK;
			case "en3" -> Items.GOLD_BLOCK;
			case "en4" -> Carving.GREATER_DUST;
			case "dc1" -> DragonArmor.SCALE;
			case "dc2" -> DragonArmor.WINGS;
			case "dc3" -> Items.ARROW;
			case "dc4" -> Items.DRAGON_HEAD;
			case "al1" -> Items.NETHER_WART;
			case "al2" -> Items.GLOWSTONE_DUST;
			case "al3" -> Items.GHAST_TEAR;
			case "al4" -> Items.DRAGON_BREATH;
			default -> Items.PAPER;
		});
	}

	static ItemStack of(Perk perk) {
		return stack(switch (perk) {
			case LOG_CARRIER -> Items.CHEST;
			case REPLANTER -> Items.OAK_SAPLING;
			case CLEAN_CUT -> Items.DIAMOND_AXE;
			case GIANT_SLAYER -> Items.DARK_OAK_LOG;
			case VEIN_MINER -> Items.IRON_ORE;
			case PROSPECTOR -> Items.RAW_GOLD;
			case DEEP_DELVER -> Items.DEEPSLATE;
			case GOLD_RUSH -> Items.GOLDEN_PICKAXE;
			case TREASURE_HUNTER -> Items.EMERALD;
			case SNOW_PLOUGH -> Items.SNOW_BLOCK;
			case ARCHAEOLOGIST -> Items.BRUSH;
			case WIDE_SHOVEL -> Items.DIAMOND_SHOVEL;
			case REPLANT -> Items.WHEAT_SEEDS;
			case GREEN_THUMB -> Items.BONE_MEAL;
			case HARVEST_MOON -> Items.PUMPKIN;
			case BUMPER_CROP -> Items.HAY_BLOCK;
			case CRITICAL_STRIKE -> Items.DIAMOND_SWORD;
			case LIFESTEAL -> Items.GLISTERING_MELON_SLICE;
			case EXECUTIONER -> Items.WITHER_SKELETON_SKULL;
			case GUARDIAN -> Items.SHIELD;
			case ARROW_RETRIEVAL -> Items.ARROW;
			case STEADY_AIM -> Items.SPYGLASS;
			case PINNING_SHOT -> Items.COBWEB;
			case HEADHUNTER -> Items.SKELETON_SKULL;
			case WINTER_COAT -> Items.LEATHER_CHESTPLATE;
			case THICK_SKIN -> Items.TURTLE_SCUTE;
			case IRON_WILL -> Items.IRON_BLOCK;
			case SECOND_WIND -> Items.GOLDEN_APPLE;
			case DOUBLE_CATCH -> Items.SALMON;
			case TREASURE_ANGLER -> Items.NAUTILUS_SHELL;
			case ICE_FISHER -> Items.ICE;
			case SALVAGER -> Items.OAK_BOAT;
			case BUTCHER -> Items.BEEF;
			case SHEPHERD -> Items.SHEARS;
			case NURSERY -> Items.EGG;
			case LOYAL_PACK -> Items.BONE;
			case SOFT_LANDING -> Items.FEATHER;
			case MOUNTAIN_GOAT -> Items.GOAT_HORN;
			case DODGE -> Items.WIND_CHARGE;
			case MARATHON -> Items.GOLDEN_BOOTS;
			case TREASURE_SENSE -> Items.COMPASS;
			case LUCKY_STRIKE -> Items.GOLDEN_SWORD;
			case JACKPOT -> Items.DIAMOND;
			case NINE_LIVES -> Items.TOTEM_OF_UNDYING;
			case CLEAVE -> Items.GOLDEN_AXE;
			case FRENZY -> Items.BLAZE_POWDER;
			case ARMOR_BREAKER -> Items.IRON_CHESTPLATE;
			case CRIPPLING_BLOW -> Items.FERMENTED_SPIDER_EYE;
			case CAVALRY -> Items.SADDLE;
			case FIRST_STRIKE -> Items.GOLDEN_SPEAR;
			case MOMENTUM -> Items.SUGAR;
			case PHALANX -> Items.DIAMOND_SPEAR;
			case FEATHERWEIGHT -> Items.FEATHER;
			case HEAVY_HANDED -> Items.ANVIL;
			case METEOR -> Items.FIRE_CHARGE;
			case AFTERSHOCK -> Items.CRACKED_STONE_BRICKS;
			case SEA_HUNTER -> Items.WATER_BUCKET;
			case HARPOON -> Items.LEAD;
			case THUNDERHEAD -> Items.GLOWSTONE_DUST;
			case TIDEWALKER -> Items.HEART_OF_THE_SEA;
			case BULWARK -> Items.IRON_BLOCK;
			case SHIELD_BASH -> Items.PISTON;
			case RALLY -> Items.GLISTERING_MELON_SLICE;
			case ARROW_CATCHER -> Items.ARROW;
			case PATHFINDER -> Items.DIRT_PATH;
			case FRESH_EYES -> Items.SPYGLASS;
			case TRAILBLAZER -> Items.CAMPFIRE;
			case CAVE_EYES -> Items.GLOW_BERRIES;
			case HORSE_WHISPERER -> Items.GOLDEN_CARROT;
			case WAR_MOUNT -> Items.DIAMOND_HORSE_ARMOR;
			case WHISTLE -> Items.GOAT_HORN;
			case GOOD_CARE -> Items.GLISTERING_MELON_SLICE;
			case FINE_GRINDER -> Carving.DUST;
			case THRIFTY_CARVER -> Items.IRON_INGOT;
			case DEEP_CARVER -> Items.NETHERITE_CHESTPLATE;
			case RUNE_FINDER -> Items.CHEST;
			case SCALE_SAVER -> DragonArmor.SCALE;
			case DEEP_LUNGS -> Items.DRAGON_BREATH;
			case STRONG_PINIONS -> DragonArmor.WINGS;
			case UNBROKEN_GUARD -> DragonArmor.SHARD;
			case QUICK_BOIL -> Items.BLAZE_POWDER;
			case BOTTOMLESS_FLASK -> Items.HONEY_BOTTLE;
			case FRUGAL_BREWER -> Items.NETHER_WART;
			case IRON_STOMACH -> Items.MILK_BUCKET;
		});
	}
}
