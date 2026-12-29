package net.livingseasons.dragon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.livingseasons.skills.Skill;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/livingseasons-elder.json: what the elder dragon asks for, and how hard it is. */
public final class ElderConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static ElderConfig INSTANCE = new ElderConfig();

	/** The Alchemy level from which someone can read the recipe on the elder chart. */
	public int learnAlchemy = 40;
	/** The Alchemy level that brewing the potion takes. */
	public int brewAlchemy = 60;
	/** The level of your best weapon skill from which your blows go all the way through its hide. 0 = always. */
	public int hideStrength = 60;
	/** How much harder it is to beat. Its health is 600 times this for one player. */
	public float toughness = 2f;
	/** How much is added to that for every further player in the fight. */
	public float toughnessPerPlayer = 1.4f;
	/** How hard its powers hit. */
	public float power = 1f;
	/** How long it rests after it fell in battle at your side, in minutes. */
	public int healMinutes = 10;
	/** Days in the game until someone who has beaten it can fight it again. 0 = as soon as another one sleeps in the lair, below 0 = never. */
	public int rematchDays = 7;
	/** How much more it can take for every time that whoever woke it has beaten it: 0.15 is 15% more. */
	public float rematchToughness = 0.15f;
	/** How much harder it hits for every one of these times. */
	public float rematchPower = 0.08f;
	/** After so many wins it does not get any stronger. */
	public int rematchMost = 10;

	/** Which set of default numbers this file was written with. */
	private int balance;

	/** Numbers that nobody changed follow when the defaults do: a file remembers those of the version that wrote it. */
	private void rebalance() {
		if (balance < 1) {
			ElderConfig now = new ElderConfig();
			learnAlchemy = learnAlchemy == 60 ? now.learnAlchemy : learnAlchemy;
			brewAlchemy = brewAlchemy == 75 ? now.brewAlchemy : brewAlchemy;
		}
		balance = 1;
	}

	static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-elder.json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					ElderConfig loaded = GSON.fromJson(reader, ElderConfig.class);
					if (loaded != null) {
						INSTANCE = loaded;
					}
				}
			}
			INSTANCE.rebalance();
			INSTANCE.sanitize();
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(INSTANCE, writer);
			}
		} catch (Exception e) {
			LivingSeasons.LOGGER.error("Could not read {}, using defaults", path, e);
			INSTANCE = new ElderConfig();
		}
	}

	private void sanitize() {
		learnAlchemy = Math.clamp(learnAlchemy, 0, Skill.MAX_LEVEL);
		brewAlchemy = Math.clamp(brewAlchemy, 0, Skill.MAX_LEVEL);
		hideStrength = Math.clamp(hideStrength, 0, Skill.MAX_LEVEL);
		toughness = Math.clamp(toughness, 0.1f, 100f);
		toughnessPerPlayer = Math.clamp(toughnessPerPlayer, 0f, 100f);
		power = Math.clamp(power, 0f, 20f);
		healMinutes = Math.clamp(healMinutes, 0, 1440);
		rematchDays = Math.clamp(rematchDays, -1, 1000);
		rematchToughness = Math.clamp(rematchToughness, 0f, 10f);
		rematchPower = Math.clamp(rematchPower, 0f, 10f);
		rematchMost = Math.clamp(rematchMost, 0, 100);
	}
}
