package net.livingseasons.skills;

/** The XP curve and what each level is worth. */
public final class Leveling {
	private Leveling() {
	}

	public static int totalXpFor(int level) {
		return totalXpFor(level, 0);
	}

	/** Total XP needed to reach a level. Level 20 is about 30 felled oaks, level 100 about 1800, and more in every prestige. */
	public static int totalXpFor(int level, int prestige) {
		if (level <= 1) {
			return 0;
		}
		return (int) Math.round(0.6 * Math.pow(level - 1, 2.5) * SkillsConfig.INSTANCE.xpCurveMultiplier * (1 + prestige * SkillsConfig.INSTANCE.prestigeXpStep));
	}

	/** The highest level this skill can reach before its next trial is passed. */
	public static int levelCap(int passed) {
		return Math.min(Skill.MAX_LEVEL, Skill.TIER_LEVELS * (passed + 1));
	}

	public static int levelFor(int xp, int passed, int prestige) {
		int cap = SkillsConfig.INSTANCE.trials ? levelCap(passed) : Skill.MAX_LEVEL;
		int level = 1;
		while (level < cap && xp >= totalXpFor(level + 1, prestige)) {
			level++;
		}
		return level;
	}

	public static String title(int level, int passed) {
		if (level >= Skill.MAX_LEVEL) {
			return Skill.TITLES[5];
		}
		if (!SkillsConfig.INSTANCE.trials) {
			return Skill.TITLES[Math.min(4, (level - 1) / Skill.TIER_LEVELS)];
		}
		return Skill.TITLES[passed];
	}

	/** 0 at level 1, 1 at level 100. */
	public static float t(int level) {
		return (Math.clamp(level, 1, Skill.MAX_LEVEL) - 1) / (float) (Skill.MAX_LEVEL - 1);
	}

	/** Felling time as a multiple of chopping every log: 1.5 at level 1 down to 0.3 at level 100 by default. Past that, Mastery makes it that much faster. */
	public static float fellingTime(float power) {
		SkillsConfig cfg = SkillsConfig.INSTANCE;
		return (cfg.fellingTimeAtLevel1 + (cfg.fellingTimeAtLevel100 - cfg.fellingTimeAtLevel1) * Math.min(1f, power)) / Math.max(1f, power);
	}

	/** What a skill gives: nothing at level 1, the config maximum at level 100, and up to 30% more with Mastery. */
	public static float bonus(SkillData data, Skill skill, float atMax) {
		return atMax * data.power(skill);
	}

	/** The same for what makes something less, such as damage: never all of it. */
	public static float reduction(SkillData data, Skill skill, float atMax) {
		return Math.min(0.95f, bonus(data, skill, atMax));
	}
}
