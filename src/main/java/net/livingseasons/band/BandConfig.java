package net.livingseasons.band;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/livingseasons-quests.json: the quest line, companions, soldiers and the armies that march on you. */
public final class BandConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static BandConfig INSTANCE = new BandConfig();

	/** The quest line that leads from the first village to the End. Nothing in the game waits for it. */
	public boolean story = true;
	/** Three challenges in every season, see the book (B). */
	public boolean seasonChallenges = true;
	/** How many companions can go with you at the same time. The others rest until you call them. */
	public int mostCompanions = 3;
	/** Minutes until a companion who fell is back. */
	public int recoverMinutes = 15;

	/** Friends of a village can recruit soldiers there. The price is in emeralds. */
	public boolean soldiers = true;
	public int soldierPrice = 14;
	/** How many soldiers you can have at first, how many more every chapter of the quest line allows, and the most there can be. */
	public int firstSoldiers = 4;
	public int soldiersPerChapter = 2;
	public int mostSoldiers = 16;

	/** Armies of marauders march on you now and then. They never break blocks, harm villagers or trample fields. */
	public boolean armies = true;
	/** Minecraft days between two of them, about. Only armies that belong to the quest line come before you have a war horn. */
	public int armyDays = 6;
	/** Seconds between the warning and the attack. */
	public int armyWarning = 90;
	/** Multiplies how many marauders come. */
	public float armySize = 1f;

	/** Some villages ask for a dragon, which then lives there and guards them. */
	public boolean villageDragons = true;

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-quests.json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					BandConfig loaded = GSON.fromJson(reader, BandConfig.class);
					if (loaded != null) {
						INSTANCE = loaded;
					}
				}
			}
			INSTANCE.sanitize();
			INSTANCE.save();
		} catch (Exception e) {
			LivingSeasons.LOGGER.error("Could not read {}, using defaults", path, e);
			INSTANCE = new BandConfig();
		}
	}

	public void save() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-quests.json");
		try (Writer writer = Files.newBufferedWriter(path)) {
			GSON.toJson(this, writer);
		} catch (Exception e) {
			LivingSeasons.LOGGER.error("Could not write {}", path, e);
		}
	}

	private void sanitize() {
		mostCompanions = Math.clamp(mostCompanions, 0, 6);
		recoverMinutes = Math.max(0, recoverMinutes);
		soldierPrice = Math.clamp(soldierPrice, 1, 64);
		mostSoldiers = Math.clamp(mostSoldiers, 0, 40);
		firstSoldiers = Math.clamp(firstSoldiers, 0, mostSoldiers);
		soldiersPerChapter = Math.max(0, soldiersPerChapter);
		armyDays = Math.max(1, armyDays);
		armyWarning = Math.clamp(armyWarning, 5, 1200);
		armySize = Math.clamp(armySize, 0.1f, 4f);
	}
}
