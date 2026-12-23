package net.livingseasons.dragonfight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.livingseasons.skills.Skill;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/livingseasons-dragon.json: what the End portal asks for, and how hard the Ender Dragon is. */
public final class DragonFightConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static DragonFightConfig INSTANCE = new DragonFightConfig();

	// --- The End portal ---
	/** The last eye of an End portal settles only for a player with these skill levels. Everyone may walk through a lit one. */
	public boolean portalAsksForSkills = true;
	/** The level of your best weapon skill. */
	public int portalStrength = 30;
	public int portalToughness = 30;
	public int portalExploration = 25;
	public int portalEnchanting = 20;

	// --- The fight ---
	/** Our dragon fight. Off = the dragon of Minecraft. */
	public boolean hardDragon = true;
	/** The level of your best weapon skill from which your blows go all the way through the dragon's scales. 0 = always. */
	public int scalesStrength = 45;
	/** How many times harder the dragon is to kill than Minecraft's, for one player. */
	public float toughness = 4f;
	/** How much is added to that for every further player in the fight. */
	public float toughnessPerPlayer = 3f;
	/** How many times harder the dragon hits than Minecraft's. */
	public float power = 2f;
	/** How much is added to that for every further player in the fight. */
	public float powerPerPlayer = 0.2f;
	/** How much stronger every win makes the next dragon, for up to five wins. */
	public float strongerEachWin = 0.15f;

	/** Every win leaves an egg on the portal, not only the first. */
	public boolean eggEachWin = true;

	static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-dragon.json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					DragonFightConfig loaded = GSON.fromJson(reader, DragonFightConfig.class);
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
			INSTANCE = new DragonFightConfig();
		}
	}

	private void sanitize() {
		portalStrength = Math.clamp(portalStrength, 0, Skill.MAX_LEVEL);
		portalToughness = Math.clamp(portalToughness, 0, Skill.MAX_LEVEL);
		portalExploration = Math.clamp(portalExploration, 0, Skill.MAX_LEVEL);
		portalEnchanting = Math.clamp(portalEnchanting, 0, Skill.MAX_LEVEL);
		scalesStrength = Math.clamp(scalesStrength, 0, Skill.MAX_LEVEL);
		toughness = Math.clamp(toughness, 0.1f, 100f);
		toughnessPerPlayer = Math.clamp(toughnessPerPlayer, 0f, 100f);
		power = Math.clamp(power, 0f, 20f);
		powerPerPlayer = Math.clamp(powerPerPlayer, 0f, 5f);
		strongerEachWin = Math.clamp(strongerEachWin, 0f, 5f);
	}
}
