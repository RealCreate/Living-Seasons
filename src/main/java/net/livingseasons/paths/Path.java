package net.livingseasons.paths;

import net.livingseasons.skills.Prestige;
import net.livingseasons.skills.Skill;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A way to play. What a player does fills the paths by itself, and everyone walks all of them. Levels never end. One path can be
 * the main path: it grows faster and gives its title. Bonuses and perks work whichever path is the main one.
 */
public enum Path {
	FIGHTER("fighter", "Fighter", "Fight monsters, armies and bosses.", 1f,
		new String[]{"Recruit", "Soldier", "Knight", "Champion", "Warlord", "Legend"},
		List.of(Skill.SWORDS, Skill.AXES, Skill.SPEARS, Skill.MACES, Skill.TRIDENTS, Skill.ARCHERY, Skill.SHIELDS, Skill.TOUGHNESS),
		new Bonus("Monster damage", "How much harder you hit monsters, with any weapon.", 0.25f)),
	EXPLORER("explorer", "Explorer", "See new land, find places and open treasure.", 1.5f,
		new String[]{"Wanderer", "Scout", "Pathfinder", "Voyager", "Trailmaster", "Worldwalker"},
		List.of(Skill.EXPLORATION, Skill.AGILITY, Skill.LUCK),
		new Bonus("Walking speed", "How much faster you move on foot.", 0.1f)),
	SETTLER("settler", "Settler", "Farm, mine, build and raise animals.", 1f,
		new String[]{"Newcomer", "Homesteader", "Builder", "Steward", "Founder", "Architect"},
		List.of(Skill.WOODCUTTING, Skill.MINING, Skill.DIGGING, Skill.FARMING, Skill.FISHING, Skill.HUSBANDRY),
		new Bonus("Tool speed", "How much faster you mine, dig and chop.", 0.3f)),
	RIDER("rider", "Rider", "Ride animals, drive carts and fly dragons.", 2f,
		new String[]{"Stablehand", "Trail Rider", "Horsemaster", "Beastmaster", "Sky Rider", "Dragonlord"},
		List.of(Skill.RIDING, Skill.DRAGONCRAFT),
		new Bonus("Mount speed", "How much faster your mounts and carts are.", 0.2f)),
	TRADER("trader", "Trader", "Trade, help villages, carve runes and brew.", 2f,
		new String[]{"Peddler", "Merchant", "Caravaneer", "Guildmaster", "Magnate", "Coinmaster"},
		List.of(Skill.ENCHANTING, Skill.ALCHEMY),
		new Bonus("Tips", "Your chance that a trade gives you an emerald on top.", 0.25f));

	/** What every level gives, on every path. It comes ever closer to {@code most} and never gets there. */
	public record Bonus(String name, String help, float most) {
	}

	/** The levels a new title comes at. */
	public static final int TITLE_LEVELS = 10;
	private static final float HALFWAY = 60;

	public final String id;
	public final String displayName;
	public final String about;
	/** Path XP for every XP of its skills. Paths with few or slow skills get more. */
	final float weight;
	final String[] titles;
	public final List<Skill> skills;
	public final Bonus bonus;

	Path(String id, String displayName, String about, float weight, String[] titles, List<Skill> skills, Bonus bonus) {
		this.id = id;
		this.displayName = displayName;
		this.about = about;
		this.weight = weight;
		this.titles = titles;
		this.skills = skills;
		this.bonus = bonus;
	}

	public static @Nullable Path byId(String id) {
		for (Path p : values()) {
			if (p.id.equals(id)) {
				return p;
			}
		}
		return null;
	}

	static Path of(Skill skill) {
		for (Path p : values()) {
			if (p.skills.contains(skill)) {
				return p;
			}
		}
		throw new IllegalStateException(skill.id + " is on no path");
	}

	/** The title at a level. The last one counts on: Legend, Legend II, Legend III. */
	public String title(int level) {
		int step = level / TITLE_LEVELS;
		int last = titles.length - 1;
		return step <= last ? titles[step] : titles[last] + " " + Prestige.roman(step - last + 1);
	}

	/** How strong the bonus is at a level. */
	public float bonusAt(int level) {
		return level <= 1 ? 0 : bonus.most * (level - 1) / (level - 1 + HALFWAY);
	}

	// --- Levels ---

	/** XP from this level to the next. */
	public static long need(int level) {
		return 100 + 60L * level;
	}

	/** All XP it takes to get to a level from level 1. */
	public static long total(int level) {
		return 100L * (level - 1) + 30L * level * (level - 1);
	}

	public static int levelFor(long xp) {
		int level = Math.max(1, (int) ((Math.sqrt(4900 + 120.0 * (100 + xp)) - 70) / 60));
		while (total(level + 1) <= xp) {
			level++;
		}
		while (level > 1 && total(level) > xp) {
			level--;
		}
		return level;
	}
}
