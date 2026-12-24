package net.livingseasons.paths;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Danger;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the quests of the paths can ask for. Only things there is no end of, so that nobody runs out: new land, for example, but not new
 * kinds of biomes.
 */
public final class PathGoals {
	/** Everything the quests count. Those with the name of a {@link net.livingseasons.skills.Trial.Kind} are what skills count too. */
	public enum Event {
		SLAY, SLAY_FAR, SLAY_RIDING, ARROW_KILL, BLOCK, SMASH,
		LAND, PLACE, CHEST, STONE_TRIP, MOVE,
		HARVEST, ORE_MINED, BLOCK_MINED, TREE_FELLED, BREED, DUG, CATCH,
		RIDE, TAME,
		TRADE, EARN, SPEND, QUEST, CARVE, BREW, CARAVAN
	}

	/**
	 * @param base  how much a small quest asks for at level 1
	 * @param from  the path level it comes up at
	 * @param slow  for what stays much work: it hardly grows with the level
	 * @param keys  what counts, everything if empty
	 */
	public record Goal(String id, Path path, Event event, float base, int from, boolean slow, Item icon, String text, Set<String> keys) {
		/** "Slay 40 monsters", or "Tame 1 animal" from "Tame # animal|animals". */
		public String text(int amount) {
			String out = text.replace("#", String.valueOf(amount));
			int bar = out.indexOf('|');
			if (bar < 0) {
				return out;
			}
			int start = out.lastIndexOf(' ', bar) + 1;
			int end = out.indexOf(' ', bar);
			end = end < 0 ? out.length() : end;
			return out.substring(0, start) + (amount == 1 ? out.substring(start, bar) : out.substring(bar + 1, end)) + out.substring(end);
		}

		/** How much a quest asks for. */
		public int amount(int size, int level) {
			double grown = base * SIZES[size] * (1 + (level - 1) / (slow ? 80.0 : 20.0));
			int step = grown >= 1000 ? 100 : grown >= 200 ? 50 : grown >= 50 ? 10 : grown >= 20 ? 5 : 1;
			return Math.max(1, (int) Math.round(grown / step) * step);
		}
	}

	/** Small, medium and big. */
	public static final int COUNT = 3;
	private static final double[] SIZES = {1, 2.5, 6};
	/** The part of a level that a quest is worth. */
	private static final float[] PAY = {0.15f, 0.4f, 0.9f};

	private static final Map<String, Goal> ALL = new LinkedHashMap<>();

	private static final String[] UNDEAD = {"zombie", "husk", "drowned", "zombie_villager", "skeleton", "stray", "bogged", "parched", "wither_skeleton"};
	private static final String[] NETHER = {"blaze", "wither_skeleton", "piglin_brute", "hoglin", "magma_cube", "ghast"};

	static {
		add("slay", Path.FIGHTER, Event.SLAY, 12, 1, Items.IRON_SWORD, "Slay # monsters");
		add("undead", Path.FIGHTER, Event.SLAY, 8, 1, Items.ROTTEN_FLESH, "Slay # undead", UNDEAD);
		add("creepers", Path.FIGHTER, Event.SLAY, 3, 1, Items.GUNPOWDER, "Slay # creepers", "creeper");
		add("spiders", Path.FIGHTER, Event.SLAY, 5, 1, Items.SPIDER_EYE, "Slay # spiders", "spider", "cave_spider");
		add("arrows", Path.FIGHTER, Event.ARROW_KILL, 6, 1, Items.BOW, "Shoot # monsters");
		add("block", Path.FIGHTER, Event.BLOCK, 8, 1, Items.SHIELD, "Block # attacks");
		add("far", Path.FIGHTER, Event.SLAY_FAR, 8, 10, Items.DIAMOND_SWORD, "Slay # monsters far out");
		add("nether", Path.FIGHTER, Event.SLAY, 5, 15, Items.BLAZE_ROD, "Slay # Nether beasts", NETHER);

		add("land", Path.EXPLORER, Event.LAND, 6, 1, Items.FILLED_MAP, "Explore # new areas");
		add("chests", Path.EXPLORER, Event.CHEST, 2, 1, Items.CHEST, "Open # chest|chests");
		add("run", Path.EXPLORER, Event.MOVE, 1200, 1, Items.LEATHER_BOOTS, "Run # blocks", "run");
		add("swim", Path.EXPLORER, Event.MOVE, 150, 1, Items.TURTLE_HELMET, "Swim # blocks", "swim");
		slow("places", Path.EXPLORER, Event.PLACE, 1, 1, Items.COMPASS, "Find # new place|places");
		slow("stones", Path.EXPLORER, Event.STONE_TRIP, 1, 5, Items.AMETHYST_CLUSTER, "Take # rune trip|trips");

		add("harvest", Path.SETTLER, Event.HARVEST, 40, 1, Items.WHEAT, "Harvest # ripe crops");
		add("ores", Path.SETTLER, Event.ORE_MINED, 10, 1, Items.RAW_IRON, "Mine # ores");
		add("stone", Path.SETTLER, Event.BLOCK_MINED, 100, 1, Items.IRON_PICKAXE, "Mine # blocks");
		add("trees", Path.SETTLER, Event.TREE_FELLED, 4, 1, Items.IRON_AXE, "Fell # trees");
		add("breed", Path.SETTLER, Event.BREED, 3, 1, Items.EGG, "Breed # animal pairs");
		add("dig", Path.SETTLER, Event.DUG, 60, 1, Items.IRON_SHOVEL, "Shovel # blocks");
		add("fish", Path.SETTLER, Event.CATCH, 4, 1, Items.FISHING_ROD, "Catch # fish", "cod", "salmon", "tropical_fish", "pufferfish");

		add("ride", Path.RIDER, Event.RIDE, 600, 1, Items.SADDLE, "Ride # blocks");
		add("saddle", Path.RIDER, Event.SLAY_RIDING, 4, 1, Items.IRON_SPEAR, "Slay # while riding");
		add("horses", Path.RIDER, Event.RIDE, 500, 1, Items.IRON_HORSE_ARMOR, "Ride horses # blocks", "horse", "donkey", "mule", "skeleton_horse", "zombie_horse");
		slow("tame", Path.RIDER, Event.TAME, 1, 1, Items.LEAD, "Tame # animal|animals");
		slow("foals", Path.RIDER, Event.BREED, 1, 1, Items.GOLDEN_CARROT, "Breed # mount pair|pairs", "horse", "donkey", "llama", "camel", "strider");
		add("cart", Path.RIDER, Event.RIDE, 400, 5, Items.CHEST_MINECART, "Drive carts # blocks", "cart");
		add("dragon", Path.RIDER, Event.RIDE, 1000, 20, Items.DRAGON_HEAD, "Fly a dragon # blocks", "dragon", "elder_dragon");

		add("trade", Path.TRADER, Event.TRADE, 6, 1, Items.BELL, "Make # trades");
		add("earn", Path.TRADER, Event.EARN, 6, 1, Items.EMERALD, "Earn # emeralds");
		add("spend", Path.TRADER, Event.SPEND, 6, 1, Items.GOLD_INGOT, "Spend # emeralds");
		slow("quests", Path.TRADER, Event.QUEST, 1, 1, Items.WRITABLE_BOOK, "Do # village quest|quests");
		slow("carve", Path.TRADER, Event.CARVE, 1.5f, 1, Items.ENCHANTING_TABLE, "Carve # rune|runes");
		slow("brew", Path.TRADER, Event.BREW, 3, 1, Items.BREWING_STAND, "Brew # potions");
		slow("caravan", Path.TRADER, Event.CARAVAN, 0.6f, 10, Items.TRADER_LLAMA_SPAWN_EGG, "Guard # caravan|caravans");
	}

	private PathGoals() {
	}

	private static void add(String id, Path path, Event event, float base, int from, Item icon, String text, String... keys) {
		ALL.put(path.id + "/" + id, new Goal(path.id + "/" + id, path, event, base, from, false, icon, text, Set.of(keys)));
	}

	private static void slow(String id, Path path, Event event, float base, int from, Item icon, String text, String... keys) {
		ALL.put(path.id + "/" + id, new Goal(path.id + "/" + id, path, event, base, from, true, icon, text, Set.of(keys)));
	}

	public static @Nullable Goal get(String id) {
		return ALL.get(id);
	}

	/** What the few words of a quest leave open, or null if they say it all. */
	public static @Nullable String help(Goal goal) {
		return switch (goal.event) {
			case SLAY_FAR -> "Far out begins about " + (int) (Danger.start(Paths.FAR) * SeasonsConfig.INSTANCE.dangerDistance) + " blocks from the start. The End counts too.";
			case ARROW_KILL -> "With a bow, a crossbow or a thrown trident.";
			case LAND -> "Go where you have never been. An area is 128 blocks wide.";
			case PLACE -> "Villages, temples, mines, ruins: every building you have not been to yet.";
			case STONE_TRIP -> "Travel between runestones.";
			case CARAVAN -> "Go along with a trader's caravan, and keep it safe until it arrives.";
			default -> null;
		};
	}

	public static List<Goal> all() {
		return List.copyOf(ALL.values());
	}

	/** Path XP for a quest: a part of the level the player had when it came up. */
	public static int pay(int size, int level) {
		return Math.round(Path.need(level) * PAY[size]);
	}

	/** A goal that is not already open on this path. */
	static Goal pick(Path path, int level, Set<String> not, RandomSource random) {
		List<Goal> can = new ArrayList<>();
		for (Goal g : ALL.values()) {
			if (g.path == path && level >= g.from && !not.contains(g.id) && (g.event != Event.SLAY_FAR || Danger.on())) {
				can.add(g);
			}
		}
		return can.get(random.nextInt(can.size()));
	}
}
