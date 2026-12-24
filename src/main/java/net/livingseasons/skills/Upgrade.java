package net.livingseasons.skills;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What prestige points buy: three upgrades per skill, for good, each with three ranks. The first of every skill, Mastery,
 * stretches the skill's own bonus. The other two are abilities of their own.
 *
 * @param text    one sentence, with {} where the values of the three ranks go
 * @param perRank what each rank adds
 * @param scale   turns perRank into the number shown, such as 100 for percent
 */
public record Upgrade(Skill skill, String id, String displayName, String text, float perRank, float scale) {
	public static final int MAX_RANK = 3;
	private static final int[] COST = {1, 1, 2};
	private static final Map<Skill, List<Upgrade>> ALL = new EnumMap<>(Skill.class);

	static {
		for (Skill skill : Skill.values()) {
			add(skill, "mastery", "Mastery", "What your level gives you, {}% stronger.", 0.1f, 100);
		}
	}

	public static final Upgrade LONG_ARMS = add(Skill.WOODCUTTING, "long_arms", "Long Arms", "Reach {} blocks further with an axe.", 0.5f, 1);
	public static final Upgrade GOLDEN_BOUGH = add(Skill.WOODCUTTING, "golden_bough", "Golden Bough", "{}% chance of a golden apple from a tree you fell.", 0.03f, 100);
	public static final Upgrade LONG_HAFT = add(Skill.MINING, "long_haft", "Long Haft", "Reach {} blocks further with a pickaxe.", 0.5f, 1);
	public static final Upgrade RICH_SEAM = add(Skill.MINING, "rich_seam", "Rich Seam", "{}% chance that an ore drops twice.", 0.05f, 100);
	public static final Upgrade SURE_STEP = add(Skill.DIGGING, "sure_step", "Sure Step", "Soul sand, honey and other slow ground slow you {}% less.", 1 / 3f, 100);
	public static final Upgrade BURIED_RICHES = add(Skill.DIGGING, "buried_riches", "Buried Riches", "{}% chance to dig up treasure from soil, sand and gravel.", 0.005f, 100);
	public static final Upgrade HEARTY = add(Skill.FARMING, "hearty", "Hearty", "{} more hearts.", 2f, 0.5f);
	public static final Upgrade GOLDEN_HARVEST = add(Skill.FARMING, "golden_harvest", "Golden Harvest", "{}% chance of a golden carrot from every harvest.", 0.01f, 100);
	public static final Upgrade DEEP_BREATH = add(Skill.FISHING, "deep_breath", "Deep Breath", "Your breath lasts {}% longer underwater.", 1f, 100);
	public static final Upgrade FULL_CREEL = add(Skill.FISHING, "full_creel", "Full Creel", "{}% chance to pull up two instead of one.", 0.1f, 100);
	public static final Upgrade COMPANION = add(Skill.HUSBANDRY, "companion", "Companion", "Your pets deal {}% more damage and take that much less.", 0.15f, 100);
	public static final Upgrade PLENTY = add(Skill.HUSBANDRY, "plenty", "Plenty", "{}% chance that an animal you slay drops everything twice.", 0.1f, 100);
	public static final Upgrade QUICK_BLADE = add(Skill.SWORDS, "quick_blade", "Quick Blade", "Swing a sword {}% faster.", 0.05f, 100);
	public static final Upgrade WIDE_SWEEP = add(Skill.SWORDS, "wide_sweep", "Wide Sweep", "Sweeping hits deal {}% of your damage on top.", 0.2f, 100);
	public static final Upgrade HEAVY_SWING = add(Skill.AXES, "heavy_swing", "Heavy Swing", "Swing an axe {}% faster.", 0.06f, 100);
	public static final Upgrade BLOODLUST = add(Skill.AXES, "bloodlust", "Bloodlust", "Slaying something with an axe heals {} hearts.", 1f, 0.5f);
	public static final Upgrade CHARGE = add(Skill.SPEARS, "charge", "Charge", "Move {}% faster while holding a spear.", 0.05f, 100);
	public static final Upgrade FIRM_GRIP = add(Skill.SPEARS, "firm_grip", "Firm Grip", "Enemies hit you back {}% less far while you hold a spear.", 0.25f, 100);
	public static final Upgrade SKYFALL = add(Skill.MACES, "skyfall", "Skyfall", "Fall {} blocks further unhurt while holding a mace.", 3f, 1);
	public static final Upgrade STUNNER = add(Skill.MACES, "stunner", "Stunner", "{}% chance that a mace hit stuns for 2 seconds.", 0.08f, 100);
	public static final Upgrade SEA_LEGS = add(Skill.TRIDENTS, "sea_legs", "Sea Legs", "Water slows you {}% less while you hold a trident.", 0.25f, 100);
	public static final Upgrade SALT_WOUNDS = add(Skill.TRIDENTS, "salt_wounds", "Salt in the Wound", "Tridents deal {}% more damage to anyone wet.", 0.1f, 100);
	public static final Upgrade STALKER = add(Skill.ARCHERY, "stalker", "Stalker", "Move {}% faster while holding a bow or crossbow.", 0.05f, 100);
	public static final Upgrade HUNTERS_MARK = add(Skill.ARCHERY, "hunters_mark", "Hunter's Mark", "What you hit glows through walls for {} seconds.", 3f, 1);
	public static final Upgrade QUIET_TRAVELER = add(Skill.EXPLORATION, "quiet_traveler", "Quiet Traveler", "Monsters notice you from {}% less far.", 0.15f, 100);
	public static final Upgrade TALES = add(Skill.EXPLORATION, "tales", "Tales to Tell", "Every discovery gives {} experience points.", 25f, 1);
	public static final Upgrade SPRING_HEELS = add(Skill.AGILITY, "spring_heels", "Spring Heels", "Jump {}% stronger.", 0.08f, 100);
	public static final Upgrade CATS_PAWS = add(Skill.AGILITY, "cats_paws", "Cat's Paws", "Sneak {}% faster.", 0.5f, 100);
	public static final Upgrade GEM_EYE = add(Skill.LUCK, "gem_eye", "Gem Eye", "{}% chance of an emerald from a monster you slay.", 0.03f, 100);
	public static final Upgrade CHARMED = add(Skill.LUCK, "charmed", "Charmed", "{}% chance that an attack misses you.", 0.03f, 100);
	public static final Upgrade STONE_BLOOD = add(Skill.TOUGHNESS, "stone_blood", "Stone Blood", "{} absorption hearts that come back after 30 seconds without damage.", 4f, 0.5f);
	public static final Upgrade FIREPROOF = add(Skill.TOUGHNESS, "fireproof", "Fireproof", "Fire and lava hurt you {}% less.", 1 / 3f, 100);
	public static final Upgrade BRACED = add(Skill.SHIELDS, "braced", "Braced", "Hits push you {}% less far while you carry a shield.", 0.25f, 100);
	public static final Upgrade PLATED = add(Skill.SHIELDS, "plated", "Plated", "{} more armor while you carry a shield.", 1f, 1);

	public static final Upgrade HIGH_LEAP = add(Skill.RIDING, "high_leap", "High Leap", "Your mount jumps {}% stronger.", 0.08f, 100);
	public static final Upgrade BARDING = add(Skill.RIDING, "barding", "Barding", "{} more armor for the animal you ride.", 2f, 1);

	public static final Upgrade STEADY_HAND = add(Skill.ENCHANTING, "steady_hand", "Steady Hand", "{}% chance that carving does not use up the runes.", 0.08f, 100);
	public static final Upgrade KEEN_EYE = add(Skill.ENCHANTING, "keen_eye", "Keen Eye", "{}% more chance that a rune you find is a greater one.", 0.05f, 100);

	public static final Upgrade TAILWIND = add(Skill.DRAGONCRAFT, "tailwind", "Tailwind", "Every wingbeat is {}% stronger.", 0.1f, 100);
	public static final Upgrade WRATH = add(Skill.DRAGONCRAFT, "wrath", "Wrath", "The Dragon's Roar deals {} hearts of damage.", 4f, 0.5f);

	public static final Upgrade VIGOR = add(Skill.ALCHEMY, "vigor", "Vigor", "Every potion you drink also heals {} hearts.", 2f, 0.5f);
	public static final Upgrade SPARE_BOTTLE = add(Skill.ALCHEMY, "spare_bottle", "Spare Bottle", "{}% chance that a brew you started gives one more potion.", 0.1f, 100);

	private static Upgrade add(Skill skill, String id, String displayName, String text, float perRank, float scale) {
		Upgrade upgrade = new Upgrade(skill, id, displayName, text, perRank, scale);
		ALL.computeIfAbsent(skill, s -> new ArrayList<>()).add(upgrade);
		return upgrade;
	}

	/** The three upgrades of a skill. */
	public static List<Upgrade> of(Skill skill) {
		return ALL.get(skill);
	}

	public static Upgrade mastery(Skill skill) {
		return ALL.get(skill).getFirst();
	}

	static @Nullable Upgrade byKey(String key) {
		for (List<Upgrade> list : ALL.values()) {
			for (Upgrade u : list) {
				if (u.key().equals(key)) {
					return u;
				}
			}
		}
		return null;
	}

	/** The name it is saved under. */
	public String key() {
		return skill.id + ":" + id;
	}

	/** Points to go from this rank to the next. */
	public static int cost(int rank) {
		return COST[rank];
	}

	/** Points spent to reach a rank. */
	static int spent(int rank) {
		int sum = 0;
		for (int i = 0; i < Math.min(rank, MAX_RANK); i++) {
			sum += COST[i];
		}
		return sum;
	}

	/** The text with the values of all three ranks, such as "5 / 10 / 15". */
	public String description() {
		StringBuilder values = new StringBuilder();
		for (int rank = 1; rank <= MAX_RANK; rank++) {
			float v = perRank * rank * scale;
			v = v >= 10 ? Math.round(v) : Math.round(v * 10) / 10f;
			values.append(rank > 1 ? " / " : "").append(v == Math.rint(v) ? String.valueOf((int) v) : String.format(Locale.ROOT, "%.1f", v));
		}
		return text.replace("{}", values);
	}
}
