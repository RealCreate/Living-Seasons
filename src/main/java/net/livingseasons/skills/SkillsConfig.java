package net.livingseasons.skills;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/livingseasons-skills.json: tree felling, skills, trials and perks. */
public final class SkillsConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int[] DEFAULT_FELLING_SIZES = {160, 350, 800, 1500, 3000};
	public static SkillsConfig INSTANCE = new SkillsConfig();

	/** Breaking a log of a natural tree with an axe fells the whole tree (sneak to break one log). */
	public boolean treeFelling = true;
	/**
	 * Most logs in a tree you can fell at once from Woodcutting level 1, 20, 40, 60 and 80. Bigger trees lose one log at a
	 * time. From Prestige I, or with skills off, every tree comes down.
	 */
	public int[] fellingSizes = DEFAULT_FELLING_SIZES.clone();
	/** Felling time as a multiple of chopping every log yourself, at Woodcutting level 1 and level 100. */
	public float fellingTimeAtLevel1 = 1.5f;
	public float fellingTimeAtLevel100 = 0.3f;

	/** Skills, levels and XP. */
	public boolean skills = true;
	/** Every 20 levels a skill waits for its trial. Turn off to level straight to 100. */
	public boolean trials = true;
	/** Scales the XP needed for every level. 0.5 = levels come twice as fast. */
	public float xpCurveMultiplier = 1.0f;
	/** Bonus XP for skills in their season (Woodcutting in winter, Farming in fall, and so on). */
	public boolean seasonalXpBonus = true;
	/** Show "+XP" above the hotbar while you work. */
	public boolean xpPopups = true;

	/** Paths: five ways to play that grow with your skills and never end. */
	public boolean paths = true;
	/** How much faster your main path grows (0.5 = +50%). */
	public float mainPathBonus = 0.5f;

	/** How often a skill at level 100 can start again. 0 turns prestige off. */
	public int maxPrestige = 5;
	/** How much more XP each prestige asks for: 0.5 = 1.5 times as much in Prestige I, twice as much in Prestige II. */
	public float prestigeXpStep = 0.5f;
	/** Points for upgrades that each prestige gives. Everything a skill offers costs 12. */
	public int pointsPerPrestige = 2;

	/** At level 100: extra mining and digging speed (0.6 = +60%). */
	public float miningSpeedAtMax = 0.6f;
	/** At level 100: extra damage with every weapon. */
	public float combatDamageAtMax = 0.4f;
	/** At level 100: chance of an extra crop when you harvest. */
	public float extraCropChanceAtMax = 0.4f;
	/** At level 100: less damage taken while wearing at least two armor pieces. */
	public float armorProtectionAtMax = 0.15f;
	/** At level 100: less freezing and hypothermia damage. */
	public float coldResistanceAtMax = 0.5f;
	/** At level 100: chance that a treasure chest holds an extra find. */
	public float luckyFindChanceAtMax = 0.75f;
	/** At level 100: how much faster fish bite. */
	public float biteSpeedAtMax = 0.6f;
	/** At level 100: chance of twins when you breed animals. */
	public float twinChanceAtMax = 0.4f;
	/** At level 100: extra movement speed. */
	public float moveSpeedAtMax = 0.15f;
	/** At level 100: less damage from falls. */
	public float fallProtectionAtMax = 0.5f;
	/** At level 100: part of a blocked blow that goes back to the attacker. */
	public float shieldReturnAtMax = 0.4f;
	/** At level 100 Exploration: less hunger. */
	public float hungerSavingAtMax = 0.4f;
	/** At level 100 Riding: extra speed for the animal you ride. */
	public float mountSpeedAtMax = 0.3f;
	/** At level 100 Enchanting: how many fewer experience levels carving a rune costs. */
	public float carvingSavingAtMax = 0.3f;
	/** At level 100: how many fewer experience levels it costs to work with dragon scales. */
	public float graftingSavingAtMax = 0.5f;
	/** At level 100 Alchemy: how much longer the good effects of a potion you drink last. */
	public float potionTimeAtMax = 0.5f;
	/** Mounts that a data pack or mod gives demands, such as dragons, only let you ride them once your skills are high enough. */
	public boolean mountDemands = true;

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-skills.json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					SkillsConfig loaded = GSON.fromJson(reader, SkillsConfig.class);
					if (loaded != null) {
						INSTANCE = loaded;
					}
				}
			}
			INSTANCE.sanitize();
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(INSTANCE, writer);
			}
		} catch (Exception e) {
			LivingSeasons.LOGGER.error("Could not read {}, using defaults", path, e);
			INSTANCE = new SkillsConfig();
		}
	}

	private void sanitize() {
		if (fellingSizes == null || fellingSizes.length != DEFAULT_FELLING_SIZES.length) {
			fellingSizes = DEFAULT_FELLING_SIZES.clone();
		}
		for (int i = 0; i < fellingSizes.length; i++) {
			fellingSizes[i] = Math.clamp(fellingSizes[i], 1, TreeShape.MAX_LOGS);
		}
		fellingTimeAtLevel1 = Math.clamp(fellingTimeAtLevel1, 0.01f, 20f);
		fellingTimeAtLevel100 = Math.clamp(fellingTimeAtLevel100, 0.01f, 20f);
		xpCurveMultiplier = Math.clamp(xpCurveMultiplier, 0.01f, 100f);
		mainPathBonus = Math.clamp(mainPathBonus, 0f, 10f);
		maxPrestige = Math.clamp(maxPrestige, 0, 10);
		prestigeXpStep = Math.clamp(prestigeXpStep, 0f, 10f);
		pointsPerPrestige = Math.clamp(pointsPerPrestige, 0, 12);
		miningSpeedAtMax = Math.clamp(miningSpeedAtMax, 0f, 5f);
		combatDamageAtMax = Math.clamp(combatDamageAtMax, 0f, 5f);
		extraCropChanceAtMax = Math.clamp(extraCropChanceAtMax, 0f, 1f);
		armorProtectionAtMax = Math.clamp(armorProtectionAtMax, 0f, 0.6f);
		coldResistanceAtMax = Math.clamp(coldResistanceAtMax, 0f, 0.9f);
		luckyFindChanceAtMax = Math.clamp(luckyFindChanceAtMax, 0f, 1f);
		biteSpeedAtMax = Math.clamp(biteSpeedAtMax, 0f, 5f);
		twinChanceAtMax = Math.clamp(twinChanceAtMax, 0f, 1f);
		moveSpeedAtMax = Math.clamp(moveSpeedAtMax, 0f, 1f);
		fallProtectionAtMax = Math.clamp(fallProtectionAtMax, 0f, 0.9f);
		shieldReturnAtMax = Math.clamp(shieldReturnAtMax, 0f, 5f);
		hungerSavingAtMax = Math.clamp(hungerSavingAtMax, 0f, 0.9f);
		mountSpeedAtMax = Math.clamp(mountSpeedAtMax, 0f, 2f);
		carvingSavingAtMax = Math.clamp(carvingSavingAtMax, 0f, 0.9f);
		graftingSavingAtMax = Math.clamp(graftingSavingAtMax, 0f, 0.9f);
		potionTimeAtMax = Math.clamp(potionTimeAtMax, 0f, 5f);
	}
}
