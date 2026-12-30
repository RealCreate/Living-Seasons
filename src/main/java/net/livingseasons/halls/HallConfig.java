package net.livingseasons.halls;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/livingseasons-halls.json */
public final class HallConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static HallConfig INSTANCE = new HallConfig();

	/** Whether new land has halls of the clans. */
	public boolean halls = true;
	/** After how many years of the game a hall is full again. 0 means never. */
	public float refillYears = 1;
	/** How hard the keepers hit, and how much they take. 1 is what they are made for. */
	public float keeperPower = 1, keeperToughness = 1;
	/** Whether caravans sell maps to the halls, and robber chiefs carry them. */
	public boolean maps = true;

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-halls.json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					HallConfig loaded = GSON.fromJson(reader, HallConfig.class);
					if (loaded != null) {
						INSTANCE = loaded;
					}
				}
			}
			INSTANCE.refillYears = Math.clamp(INSTANCE.refillYears, 0f, 100f);
			INSTANCE.keeperPower = Math.clamp(INSTANCE.keeperPower, 0.1f, 10f);
			INSTANCE.keeperToughness = Math.clamp(INSTANCE.keeperToughness, 0.1f, 20f);
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(INSTANCE, writer);
			}
		} catch (Exception e) {
			LivingSeasons.LOGGER.error("Could not read {}, using defaults", path, e);
			INSTANCE = new HallConfig();
		}
	}
}
