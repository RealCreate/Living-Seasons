package net.livingseasons.client.skills;

import net.livingseasons.season.Season;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Trial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

/** The item that stands for each skill, trial, perk and season in the skills book. */
final class SkillIcons {
	private static final Map<Item, ItemStack> STACKS = new HashMap<>();

	private SkillIcons() {
	}

	private static ItemStack stack(Item item) {
		return STACKS.computeIfAbsent(item, ItemStack::new);
	}

	static ItemStack of(Skill skill) {
		return stack(switch (skill) {
			case WOODCUTTING -> Items.IRON_AXE;
			case MINING -> Items.IRON_PICKAXE;
			case DIGGING -> Items.IRON_SHOVEL;
			case FARMING -> Items.WHEAT;
			case SWORDS -> Items.IRON_SWORD;
			case ARCHERY -> Items.BOW;
			case TOUGHNESS -> Items.IRON_CHESTPLATE;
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
		});
	}
}
