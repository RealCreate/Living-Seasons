package net.livingseasons.skills;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/livingseasons-skills.json: tree felling, the Timber enchantment and tool/armor ranks. */
public final class SkillsConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static SkillsConfig INSTANCE = new SkillsConfig();

	/** Breaking a log of a natural tree with an axe fells the whole tree (sneak to break one log). */
	public boolean treeFelling = true;
	/** Most logs one felling can take. Bigger trees fall partly. */
	public int maxTreeLogs = 256;
	/**
	 * How long felling takes, as a multiple of chopping every log by hand, for each rank (Novice to Master).
	 * 1.0 = the same time as chopping each log yourself.
	 */
	public float[] fellingTimeByRank = {1.5f, 1.2f, 0.95f, 0.75f, 0.6f};
	/** Each level of Timber multiplies the felling time by this. */
	public float timberTimePerLevel = 0.75f;

	/** Tool and armor ranks with missions. */
	public boolean ranks = true;
	/** Scales every mission goal. 0.5 = ranks come twice as fast. */
	public float missionGoalMultiplier = 1.0f;
	/** Bonus per rank above Novice: mining speed, sword and bow damage. 0.1 = +10% per rank. */
	public float toolBonusPerRank = 0.1f;
	/** Damage taken is reduced this much per armor rank while wearing at least two armor pieces. */
	public float armorProtectionPerRank = 0.03f;
	/** Freezing damage (blizzards, powder snow) is reduced this much per armor rank. */
	public float armorColdResistPerRank = 0.15f;
	/** Chance per hoe rank of an extra crop when you harvest. */
	public float hoeExtraCropChancePerRank = 0.1f;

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
		maxTreeLogs = Math.clamp(maxTreeLogs, 1, 2048);
		if (fellingTimeByRank == null || fellingTimeByRank.length != Track.RANK_NAMES.length) {
			fellingTimeByRank = new SkillsConfig().fellingTimeByRank;
		}
		for (int i = 0; i < fellingTimeByRank.length; i++) {
			fellingTimeByRank[i] = Math.clamp(fellingTimeByRank[i], 0.01f, 20f);
		}
		timberTimePerLevel = Math.clamp(timberTimePerLevel, 0.05f, 1f);
		missionGoalMultiplier = Math.clamp(missionGoalMultiplier, 0.01f, 100f);
		toolBonusPerRank = Math.clamp(toolBonusPerRank, 0f, 2f);
		armorProtectionPerRank = Math.clamp(armorProtectionPerRank, 0f, 0.2f);
		armorColdResistPerRank = Math.clamp(armorColdResistPerRank, 0f, 0.25f);
		hoeExtraCropChancePerRank = Math.clamp(hoeExtraCropChancePerRank, 0f, 0.25f);
	}
}
