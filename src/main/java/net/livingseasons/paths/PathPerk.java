package net.livingseasons.paths;

import java.util.ArrayList;
import java.util.List;

/** Three for each path. Whoever gets to the level has the perk for good, on every path. */
public enum PathPerk {
	BATTLE_RUSH(Path.FIGHTER, 5, "Battle Rush", "Every monster you slay makes you hit 2% harder for 10 seconds, up to 20%."),
	LAST_STAND(Path.FIGHTER, 20, "Last Stand", "Below 4 hearts you take 20% less damage."),
	CHAMPIONS_HEART(Path.FIGHTER, 40, "Champion's Heart", "You have 3 more hearts."),

	LIGHT_PACK(Path.EXPLORER, 5, "Light Pack", "You burn 30% less food."),
	STONE_FRIEND(Path.EXPLORER, 20, "Friend of the Stones", "Travel by runestone costs 40% fewer levels."),
	KEEN_EYE(Path.EXPLORER, 40, "Sharp Eyes", "One treasure chest in five holds an extra find."),

	LONG_REACH(Path.SETTLER, 5, "Long Reach", "You build and break one block further away."),
	GOOD_NEIGHBOR(Path.SETTLER, 20, "Good Neighbor", "Good deeds bring 25% more reputation in villages."),
	BOUNTIFUL_LAND(Path.SETTLER, 40, "Bountiful Land", "One harvest in four gives an extra crop."),

	STEADY_SEAT(Path.RIDER, 5, "Steady Seat", "The animal you ride takes 25% less damage."),
	KIND_HAND(Path.RIDER, 20, "Kind Hand", "The animal you ride heals half a heart every 2 seconds."),
	AS_ONE(Path.RIDER, 40, "As One", "In the saddle you deal 20% more damage and take 15% less."),

	HAGGLER(Path.TRADER, 5, "Haggler", "Villagers ask 10% less."),
	SWIFT_WHEELS(Path.TRADER, 20, "Swift Wheels", "The carts you drive are 15% faster."),
	GOLDEN_TONGUE(Path.TRADER, 40, "Golden Tongue", "Village quests pay 50% more emeralds.");

	public final Path path;
	public final int level;
	public final String displayName;
	public final String description;

	PathPerk(Path path, int level, String displayName, String description) {
		this.path = path;
		this.level = level;
		this.displayName = displayName;
		this.description = description;
	}

	public static List<PathPerk> of(Path path) {
		List<PathPerk> out = new ArrayList<>();
		for (PathPerk p : values()) {
			if (p.path == path) {
				out.add(p);
			}
		}
		return out;
	}
}
