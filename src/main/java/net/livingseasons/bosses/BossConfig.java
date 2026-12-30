package net.livingseasons.bosses;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/livingseasons-bosses.json */
public final class BossConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static BossConfig INSTANCE = new BossConfig();

	/** Whether the altars of the season circles take offerings. */
	public boolean seasonBosses = true;
	/** How hard they hit, and how much they take. 1 is what they are made for. */
	public float power = 1, toughness = 1;
	/** Whether each player can win only once in every season. */
	public boolean oncePerSeason = true;

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-bosses.json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					BossConfig loaded = GSON.fromJson(reader, BossConfig.class);
					if (loaded != null) {
						INSTANCE = loaded;
					}
				}
			}
			INSTANCE.power = Math.clamp(INSTANCE.power, 0.1f, 10f);
			INSTANCE.toughness = Math.clamp(INSTANCE.toughness, 0.1f, 20f);
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(INSTANCE, writer);
			}
		} catch (Exception e) {
			LivingSeasons.LOGGER.error("Could not read {}, using defaults", path, e);
			INSTANCE = new BossConfig();
		}
	}
}
