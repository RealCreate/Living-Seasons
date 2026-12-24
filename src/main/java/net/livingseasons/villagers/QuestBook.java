package net.livingseasons.villagers;

import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Trial;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Every quest there is. Each master asks for things of their own trade, and pays in the skills it teaches. */
public final class QuestBook {
	public enum Kind {
		/** Bring things. They are handed over. */
		BRING,
		/** Beat monsters in a real fight. Those in a farm do not count. */
		SLAY,
		/** Do something that a skill also counts, see {@link Trial.Kind}. */
		DO,
		/** Take a letter to the villagers of another village. */
		LETTER
	}

	/**
	 * @param tier  0 for strangers, 1 for friends, 2 for heroes
	 * @param keys  what counts, everything if empty
	 * @param icon  the item to bring, or one that stands for the work
	 * @param extra what a master gives on top, as "item" or "item x 4", or "rune" for a librarian's
	 */
	public record Quest(String id, String job, int tier, @Nullable Skill skill, Kind kind, Trial.@Nullable Kind event, Set<String> keys, int amount, String icon, String text, @Nullable String extra) {
		public Item item() {
			Identifier id = Identifier.withDefaultNamespace(icon);
			return BuiltInRegistries.ITEM.getOptional(id).orElse(Items.PAPER);
		}

		public boolean isAmends() {
			return job.equals(ANYONE);
		}
	}

	static final String ANYONE = "anyone";

	private static final Map<String, Quest> ALL = new LinkedHashMap<>();
	private static final Map<String, List<Quest>> BY_JOB = new LinkedHashMap<>();

	private static final String[] UNDEAD = {"zombie", "husk", "drowned", "zombie_villager", "skeleton", "stray", "bogged", "parched", "wither_skeleton"};
	private static final String[] ARCHERS = {"skeleton", "stray", "bogged", "parched"};
	private static final String[] SPIDERS = {"spider", "cave_spider"};
	private static final String[] RAIDERS = {"pillager", "vindicator", "evoker", "ravager", "witch"};

	static {
		job("armorer");
		bring(0, Skill.TOUGHNESS, 12, "iron_ingot", "Bring 12 iron ingots", null);
		task(0, Skill.SHIELDS, Trial.Kind.BLOCK, 10, "shield", "Block 10 attacks with a shield", null);
		slay(1, Skill.TOUGHNESS, 12, "skeleton_skull", "Slay 12 skeletons", "iron_ingot x 12", ARCHERS);
		bring(1, Skill.SHIELDS, 6, "diamond", "Bring 6 diamonds", "shield");
		slay(2, Skill.TOUGHNESS, 5, "crossbow", "Slay 5 raiders", "diamond x 3", RAIDERS);

		job("butcher");
		bring(0, Skill.HUSBANDRY, 12, "beef", "Bring 12 raw beef", null);
		task(0, Skill.HUSBANDRY, Trial.Kind.BREED, 4, "wheat", "Breed 4 pairs of animals", null);
		bring(1, Skill.HUSBANDRY, 24, "cooked_mutton", "Bring 24 cooked mutton", "golden_carrot x 8");
		task(1, Skill.HUSBANDRY, Trial.Kind.BREED, 10, "hay_block", "Breed 10 pairs of animals", "cooked_beef x 16");
		bring(2, Skill.HUSBANDRY, 8, "rabbit_stew", "Bring 8 rabbit stews", "golden_apple x 2");

		job("cartographer");
		letter(0, Skill.EXPLORATION, "paper", "Take a letter to another village", null);
		task(0, Skill.EXPLORATION, Trial.Kind.BIOME, 1, "map", "Discover a new biome", null);
		task(1, Skill.EXPLORATION, Trial.Kind.STRUCTURE, 1, "compass", "Find a new kind of structure", "spyglass");
		task(1, Skill.EXPLORATION, Trial.Kind.BIOME, 3, "filled_map", "Discover 3 new biomes", "ender_pearl x 4");
		task(2, Skill.LUCK, Trial.Kind.CHEST, 5, "chest", "Open 5 treasure chests", "golden_apple x 2");

		job("cleric");
		slay(0, Skill.LUCK, 10, "rotten_flesh", "Slay 10 undead", null, UNDEAD);
		bring(0, Skill.LUCK, 8, "gold_ingot", "Bring 8 gold ingots", null);
		bring(1, Skill.ALCHEMY, 16, "nether_wart", "Bring 16 nether wart", "glowstone x 8");
		slay(1, Skill.LUCK, 20, "bone", "Slay 20 undead", "golden_apple", UNDEAD);
		bring(2, Skill.ALCHEMY, 4, "ghast_tear", "Bring 4 ghast tears", "golden_apple x 3");

		job("farmer");
		task(0, Skill.FARMING, Trial.Kind.HARVEST, 32, "wheat", "Harvest 32 ripe crops", null);
		bring(0, Skill.FARMING, 24, "carrot", "Bring 24 carrots", null);
		task(1, Skill.FARMING, Trial.Kind.HARVEST, 24, "pumpkin", "Harvest 24 pumpkins or melons", "golden_carrot x 8", "pumpkin", "melon");
		task(1, Skill.FARMING, Trial.Kind.HARVEST, 96, "iron_hoe", "Harvest 96 ripe crops", "bone_meal x 48");
		bring(2, Skill.FARMING, 6, "cake", "Bring 6 cakes for a feast", "golden_apple x 2");

		job("fisherman");
		task(0, Skill.FISHING, Trial.Kind.CATCH, 6, "fishing_rod", "Catch 6 fish", null, "cod", "salmon", "tropical_fish", "pufferfish");
		bring(0, Skill.FISHING, 8, "salmon", "Bring 8 raw salmon", null);
		task(1, Skill.FISHING, Trial.Kind.CATCH, 2, "name_tag", "Fish up 2 treasures", "nautilus_shell", "treasure");
		slay(1, Skill.TRIDENTS, 8, "copper_ingot", "Slay 8 drowned", "nautilus_shell", "drowned");
		slay(2, Skill.TRIDENTS, 6, "prismarine_shard", "Slay 6 guardians", "heart_of_the_sea", "guardian", "elder_guardian");

		job("fletcher");
		bring(0, Skill.ARCHERY, 32, "feather", "Bring 32 feathers", null);
		task(0, Skill.ARCHERY, Trial.Kind.ARROW_KILL, 5, "bow", "Slay 5 monsters with arrows", null);
		task(1, Skill.ARCHERY, Trial.Kind.ARROW_KILL, 12, "arrow", "Slay 12 monsters with arrows", "spectral_arrow x 24");
		slay(1, Skill.ARCHERY, 10, "gunpowder", "Slay 10 creepers", "spectral_arrow x 24", "creeper");
		slay(2, Skill.ARCHERY, 5, "phantom_membrane", "Slay 5 phantoms", "spectral_arrow x 64", "phantom");

		job("leatherworker");
		bring(0, Skill.RIDING, 12, "leather", "Bring 12 leather", null);
		task(0, Skill.RIDING, Trial.Kind.RIDE, 1000, "saddle", "Ride 1000 blocks", null);
		task(1, Skill.RIDING, Trial.Kind.TAME, 1, "golden_carrot", "Tame an animal", "saddle");
		task(1, Skill.AGILITY, Trial.Kind.MOVE, 3000, "leather_boots", "Run 3000 blocks", "golden_carrot x 8", "run");
		task(2, Skill.RIDING, Trial.Kind.RIDE, 6000, "diamond_horse_armor", "Ride 6000 blocks", "diamond_horse_armor");

		job("librarian");
		bring(0, Skill.ENCHANTING, 6, "book", "Bring 6 books for the rune archive", "dust x 4");
		task(0, Skill.ENCHANTING, Trial.Kind.CARVE, 1, "enchanting_table", "Carve a rune at a rune table", "dust x 4");
		slay(1, Skill.ENCHANTING, 10, "spider_eye", "Slay 10 spiders", "rune", SPIDERS);
		task(1, Skill.ENCHANTING, Trial.Kind.CARVE, 3, "enchanting_table", "Carve 3 runes", "rune");
		slay(2, Skill.ENCHANTING, 5, "ender_pearl", "Slay 5 endermen", "rune x 2", "enderman");

		job("mason");
		bring(0, Skill.DIGGING, 32, "clay_ball", "Bring 32 clay", null);
		task(0, Skill.MINING, Trial.Kind.BLOCK_MINED, 128, "stone_pickaxe", "Mine 128 blocks with a pickaxe", null);
		task(1, Skill.DIGGING, Trial.Kind.DUG, 128, "iron_shovel", "Dig 128 blocks with a shovel", "quartz_block x 16");
		task(1, Skill.MINING, Trial.Kind.ORE_MINED, 24, "iron_pickaxe", "Mine 24 ores", "quartz_block x 16");
		task(2, Skill.MINING, Trial.Kind.ORE_MINED, 6, "diamond_ore", "Mine 6 diamond or emerald ores", "diamond x 3", "diamond", "emerald");

		job("shepherd");
		bring(0, Skill.HUSBANDRY, 16, "white_wool", "Bring 16 white wool", null);
		task(0, Skill.HUSBANDRY, Trial.Kind.BREED, 3, "white_dye", "Breed 3 pairs of sheep", null, "sheep");
		task(1, Skill.HUSBANDRY, Trial.Kind.TAME, 1, "bone", "Tame an animal", "lead x 4");
		bring(1, Skill.HUSBANDRY, 8, "honeycomb", "Bring 8 honeycomb", "honey_bottle x 6");
		task(2, Skill.HUSBANDRY, Trial.Kind.BREED, 20, "shears", "Breed 20 pairs of animals", "golden_apple x 2");

		job("toolsmith");
		task(0, Skill.WOODCUTTING, Trial.Kind.TREE_FELLED, 6, "iron_axe", "Fell 6 trees", null);
		bring(0, Skill.MINING, 32, "coal", "Bring 32 coal", null);
		task(1, Skill.MINING, Trial.Kind.ORE_MINED, 16, "raw_iron", "Mine 16 iron ore", "iron_ingot x 16", "iron");
		task(1, Skill.WOODCUTTING, Trial.Kind.TREE_FELLED, 20, "oak_log", "Fell 20 trees", "diamond");
		task(2, Skill.DIGGING, Trial.Kind.DUG, 400, "diamond_shovel", "Dig 400 blocks with a shovel", "diamond x 3");

		job("weaponsmith");
		slay(0, Skill.SWORDS, 10, "iron_sword", "Slay 10 zombies", null, "zombie", "husk", "drowned", "zombie_villager");
		slay(0, Skill.AXES, 8, "iron_axe", "Slay 8 spiders", null, SPIDERS);
		slay(1, Skill.SPEARS, 20, "iron_spear", "Slay 20 monsters", "iron_block x 2");
		slay(1, Skill.MACES, 10, "mace", "Slay 10 creepers", "gunpowder x 16", "creeper");
		slay(2, Skill.SWORDS, 8, "diamond_sword", "Slay 8 raiders", "diamond x 3", RAIDERS);

		job(ANYONE);
		bring(0, null, 16, "bread", "Bring 16 bread for the village", null);
		bring(0, null, 10, "emerald", "Pay back 10 emeralds", null);
		slay(0, null, 8, "wooden_sword", "Slay 8 monsters to keep us safe", null);
		bring(0, null, 32, "oak_log", "Bring 32 oak logs for repairs", null);
	}

	private static String current = "";

	private QuestBook() {
	}

	private static void job(String job) {
		current = job;
		BY_JOB.put(job, new ArrayList<>());
	}

	private static void add(int tier, @Nullable Skill skill, Kind kind, Trial.@Nullable Kind event, int amount, String icon, String text, @Nullable String extra, String... keys) {
		List<Quest> list = BY_JOB.get(current);
		Quest quest = new Quest(current + "_" + list.size(), current, tier, skill, kind, event, Set.of(keys), amount, icon, text, extra);
		list.add(quest);
		ALL.put(quest.id, quest);
	}

	private static void bring(int tier, @Nullable Skill skill, int amount, String item, String text, @Nullable String extra) {
		add(tier, skill, Kind.BRING, null, amount, item, text, extra);
	}

	private static void slay(int tier, @Nullable Skill skill, int amount, String icon, String text, @Nullable String extra, String... mobs) {
		add(tier, skill, Kind.SLAY, null, amount, icon, text, extra, mobs);
	}

	private static void task(int tier, Skill skill, Trial.Kind event, int amount, String icon, String text, @Nullable String extra, String... keys) {
		add(tier, skill, Kind.DO, event, amount, icon, text, extra, keys);
	}

	private static void letter(int tier, Skill skill, String icon, String text, @Nullable String extra) {
		add(tier, skill, Kind.LETTER, null, 1, icon, text, extra);
	}

	public static @Nullable Quest get(String id) {
		return ALL.get(id);
	}

	static List<Quest> of(String job) {
		return BY_JOB.getOrDefault(job, List.of());
	}

	public static Iterable<Quest> all() {
		return ALL.values();
	}
}
