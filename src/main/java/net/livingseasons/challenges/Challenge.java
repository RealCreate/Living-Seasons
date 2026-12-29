package net.livingseasons.challenges;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.paths.Path;
import net.livingseasons.season.Season;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a season can ask for. Every season has four for each {@link Slot}, and they take turns from year to year. All of them can be
 * done by a new player, and none needs luck with the weather that its season does not have. The texts are
 * livingseasons.challenge.&lt;id&gt; in the language file, with the amount as %s.
 *
 * @param stat  what counts: the name that {@link Challenges#happened} is called with
 * @param keys  which of them count, all if empty
 * @param base  how much it asks for at first
 * @param most  no more than this, 0 for no limit
 * @param unit  how the amount is counted
 */
public record Challenge(String id, Season season, Slot slot, Item icon, String stat, Set<String> keys, int base, int most, Unit unit) {
	/** One of each kind is open at a time, and each belongs to a path. */
	public enum Slot {
		/** Go out and see the world. */
		ROAM(Path.EXPLORER),
		/** Be brave. */
		DARE(Path.FIGHTER),
		/** What this time of the year is good for. */
		WORK(Path.SETTLER);

		public final Path path;

		Slot(Path path) {
			this.path = path;
		}
	}

	public enum Unit {
		TIMES,
		/** Only different ones count. */
		KINDS,
		/** Counted in seconds, told in minutes. */
		TIME
	}

	private static final Map<String, Challenge> ALL = new LinkedHashMap<>();
	private static final String[] UNDEAD = {"zombie", "husk", "drowned", "zombie_villager", "skeleton", "stray", "bogged", "parched", "wither_skeleton"};
	private static final String[] FISH = {"cod", "salmon", "tropical_fish", "pufferfish"};

	static {
		add(Season.SPRING, Slot.ROAM, "land", Items.FILLED_MAP, "path/LAND", 8);
		add(Season.SPRING, Slot.ROAM, "lands", Items.COMPASS, "biome", 5, 8, Unit.KINDS);
		add(Season.SPRING, Slot.ROAM, "swim", Items.TURTLE_HELMET, "swam", 250);
		add(Season.SPRING, Slot.ROAM, "places", Items.BELL, "place", 2);
		add(Season.SPRING, Slot.DARE, "spiders", Items.SPIDER_EYE, "slew", 8, 0, Unit.TIMES, "spider", "cave_spider");
		add(Season.SPRING, Slot.DARE, "monsters", Items.IRON_SWORD, "slew", 15);
		add(Season.SPRING, Slot.DARE, "night", Items.LANTERN, "night", 300, 0, Unit.TIME);
		add(Season.SPRING, Slot.DARE, "creepers", Items.GUNPOWDER, "slew", 4, 0, Unit.TIMES, "creeper");
		add(Season.SPRING, Slot.WORK, "saplings", Items.OAK_SAPLING, "saplings", 12);
		add(Season.SPRING, Slot.WORK, "breed", Items.EGG, "breed", 6);
		add(Season.SPRING, Slot.WORK, "spot", Items.SPYGLASS, "spotted", 4, 7, Unit.KINDS);
		add(Season.SPRING, Slot.WORK, "shear", Items.SHEARS, "shear", 8);

		add(Season.SUMMER, Slot.ROAM, "ride", Items.SADDLE, "path/RIDE", 1500);
		add(Season.SUMMER, Slot.ROAM, "land", Items.FILLED_MAP, "path/LAND", 10);
		add(Season.SUMMER, Slot.ROAM, "chests", Items.CHEST, "chest", 4);
		add(Season.SUMMER, Slot.ROAM, "swim", Items.TURTLE_HELMET, "swam", 400);
		add(Season.SUMMER, Slot.DARE, "far", Items.DIAMOND_SWORD, "slew_far", 6);
		add(Season.SUMMER, Slot.DARE, "undead", Items.ROTTEN_FLESH, "slew", 15, 0, Unit.TIMES, UNDEAD);
		add(Season.SUMMER, Slot.DARE, "night", Items.LANTERN, "night", 360, 0, Unit.TIME);
		add(Season.SUMMER, Slot.DARE, "archers", Items.BONE, "slew", 6, 0, Unit.TIMES, "skeleton", "stray", "bogged", "parched");
		add(Season.SUMMER, Slot.WORK, "fish", Items.FISHING_ROD, "catch", 10, 0, Unit.TIMES, FISH);
		add(Season.SUMMER, Slot.WORK, "feast", Items.MELON_SLICE, "eat", 6, 9, Unit.KINDS);
		add(Season.SUMMER, Slot.WORK, "harvest", Items.WHEAT, "harvest", 80);
		add(Season.SUMMER, Slot.WORK, "honey", Items.HONEY_BOTTLE, "honey", 3);

		add(Season.FALL, Slot.ROAM, "rain", Items.WATER_BUCKET, "rain", 240, 0, Unit.TIME);
		add(Season.FALL, Slot.ROAM, "places", Items.BELL, "place", 2);
		add(Season.FALL, Slot.ROAM, "lands", Items.COMPASS, "biome", 6, 9, Unit.KINDS);
		add(Season.FALL, Slot.ROAM, "chests", Items.CHEST, "chest", 4);
		add(Season.FALL, Slot.DARE, "spiders", Items.SPIDER_EYE, "slew", 10, 0, Unit.TIMES, "spider", "cave_spider");
		add(Season.FALL, Slot.DARE, "monsters", Items.IRON_SWORD, "slew", 20);
		add(Season.FALL, Slot.DARE, "night", Items.LANTERN, "night", 300, 0, Unit.TIME);
		add(Season.FALL, Slot.DARE, "endermen", Items.ENDER_PEARL, "slew", 2, 0, Unit.TIMES, "enderman");
		add(Season.FALL, Slot.WORK, "trees", Items.IRON_AXE, "fell", 10);
		add(Season.FALL, Slot.WORK, "harvest", Items.WHEAT, "harvest", 120);
		add(Season.FALL, Slot.WORK, "spot", Items.SPYGLASS, "spotted", 5, 8, Unit.KINDS);
		add(Season.FALL, Slot.WORK, "quests", Items.WRITABLE_BOOK, "quest", 2);

		add(Season.WINTER, Slot.ROAM, "blizzard", Items.LEATHER_CHESTPLATE, "blizzard", 180, 0, Unit.TIME);
		add(Season.WINTER, Slot.ROAM, "land", Items.FILLED_MAP, "path/LAND", 6);
		add(Season.WINTER, Slot.ROAM, "ice", Items.OAK_BOAT, "ice_boat", 60, 180, Unit.TIME);
		add(Season.WINTER, Slot.ROAM, "places", Items.BELL, "place", 2);
		add(Season.WINTER, Slot.DARE, "undead", Items.ROTTEN_FLESH, "slew", 20, 0, Unit.TIMES, UNDEAD);
		add(Season.WINTER, Slot.DARE, "night", Items.LANTERN, "night", 300, 0, Unit.TIME);
		add(Season.WINTER, Slot.DARE, "far", Items.DIAMOND_SWORD, "slew_far", 8);
		add(Season.WINTER, Slot.DARE, "monsters", Items.IRON_SWORD, "slew", 20);
		add(Season.WINTER, Slot.WORK, "soup", Items.RABBIT_STEW, "hot_meal", 5);
		add(Season.WINTER, Slot.WORK, "ores", Items.RAW_IRON, "path/ORE_MINED", 30);
		add(Season.WINTER, Slot.WORK, "snow", Items.IRON_SHOVEL, "dug/snow", 60);
		add(Season.WINTER, Slot.WORK, "brew", Items.BREWING_STAND, "brew", 6);
	}

	private static void add(Season season, Slot slot, String name, Item icon, String stat, int base) {
		add(season, slot, name, icon, stat, base, 0, Unit.TIMES);
	}

	private static void add(Season season, Slot slot, String name, Item icon, String stat, int base, int most, Unit unit, String... keys) {
		String id = season.id() + "/" + name;
		if (ALL.put(id, new Challenge(id, season, slot, icon, stat, Set.of(keys), base, most, unit)) != null) {
			throw new IllegalStateException(id + " twice");
		}
	}

	public static @Nullable Challenge get(String id) {
		return ALL.get(id);
	}

	public static List<Challenge> all() {
		return List.copyOf(ALL.values());
	}

	/** Those that can come up now, in a fixed order. */
	static List<Challenge> of(Season season, Slot slot) {
		List<Challenge> out = new ArrayList<>();
		for (Challenge c : ALL.values()) {
			if (c.season == season && c.slot == slot && (!c.stat.equals("blizzard") || SeasonsConfig.INSTANCE.blizzards)) {
				out.add(c);
			}
		}
		return out;
	}

	/** Translation key of what to do. The name behind the season is enough: the same challenge reads the same in all of them. */
	public String text() {
		return "livingseasons.challenge.to." + id.substring(id.indexOf('/') + 1);
	}

	/** How much it asks of a player who has come this far, half as much again with every step. */
	public int amount(int rank) {
		double grown = base * (1 + 0.5 * rank);
		int step = unit == Unit.TIME ? 60 : grown >= 500 ? 100 : grown >= 50 ? 10 : grown >= 20 ? 5 : 1;
		int amount = Math.max(1, (int) Math.round(grown / step)) * step;
		return most > 0 ? Math.min(most, amount) : amount;
	}

	/** An amount as it is told. */
	public String told(int amount) {
		return String.valueOf(unit == Unit.TIME ? amount / 60 : amount);
	}

	/** How far it is, such as "3/8" or "1:20/5:00". */
	public String told(int progress, int amount) {
		return unit == Unit.TIME ? String.format(java.util.Locale.ROOT, "%d:%02d/%d:00", progress / 60, progress % 60, amount / 60) : progress + "/" + amount;
	}
}
