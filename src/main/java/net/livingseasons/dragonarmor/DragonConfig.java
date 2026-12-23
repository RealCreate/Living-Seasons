package net.livingseasons.dragonarmor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/livingseasons-dragonarmor.json: what working with dragon scales takes, what a dragon gives, and what the wings can do. */
public final class DragonConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static DragonConfig INSTANCE = new DragonConfig();

	/**
	 * One step of the craft.
	 *
	 * @param level Dragoncraft level that opens it
	 * @param parts scales, wings or shards that it takes
	 * @param glue  pieces of Ender Amber
	 * @param xp    experience levels
	 */
	public record Step(int level, int parts, int glue, int xp) {
		void write(RegistryFriendlyByteBuf buf) {
			buf.writeVarInt(level).writeVarInt(parts).writeVarInt(glue).writeVarInt(xp);
		}

		static Step read(RegistryFriendlyByteBuf buf) {
			return new Step(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
		}

		Step sane() {
			return new Step(Math.clamp(level, 1, 100), Math.clamp(parts, 1, 64), Math.clamp(glue, 0, 64), Math.clamp(xp, 0, 100));
		}
	}

	/** The three levels of scales on a piece of armor. */
	public Step[] scales = {new Step(1, 2, 1, 5), new Step(15, 4, 1, 12), new Step(40, 8, 2, 25)};
	/** Wings on a chestplate that has scales. */
	public Step wings = new Step(20, 1, 4, 20);
	/** The three levels of shards on the wings. */
	public Step[] shards = {new Step(30, 6, 1, 10), new Step(45, 12, 1, 18), new Step(60, 18, 1, 28)};
	/** Dragoncraft level from which a scale can be split, and how many shards it gives. */
	public int splitLevel = 10;
	public int shardsPerScale = 3;

	/** Scales for a player's first dragon, and the least and the most for every later one. */
	public int scalesFirstDragon = 8;
	public int scalesMin = 6;
	public int scalesMax = 9;
	/** Chance of wings from a dragon, and the kill without wings on which they come for certain. */
	public float wingsChance = 0.25f;
	public int wingsAtLatest = 4;
	/** Minutes in the air after which a living dragon has lost one scale, on average. */
	public float minutesPerShedScale = 60;
	/** Chance of a Dragonsmith's Scroll in a chest of an end city. */
	public float scrollChance = 0.1f;

	/** Wingbeats before the wings are tired, and ticks until one of them comes back. On the ground they rest four times as fast. */
	public int wingbeats = 3;
	public int wingbeatRest = 160;
	/** Arrows that the wings stop before they need a rest, without shards and with shards I to III, and ticks until one comes back. */
	public int[] guard = {3, 5, 8, 12};
	public int guardRest = 40;

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-dragonarmor.json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					DragonConfig loaded = GSON.fromJson(reader, DragonConfig.class);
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
			LivingSeasons.LOGGER.warn("Could not read or write {}, using defaults", path, e);
			INSTANCE = new DragonConfig();
		}
	}

	private static Step[] sane(Step[] steps, Step[] defaults) {
		if (steps == null || steps.length != defaults.length) {
			return defaults;
		}
		for (int i = 0; i < steps.length; i++) {
			steps[i] = steps[i] == null ? defaults[i] : steps[i].sane();
		}
		return steps;
	}

	private void sanitize() {
		DragonConfig d = new DragonConfig();
		scales = sane(scales, d.scales);
		shards = sane(shards, d.shards);
		wings = wings == null ? d.wings : wings.sane();
		splitLevel = Math.clamp(splitLevel, 1, 100);
		shardsPerScale = Math.clamp(shardsPerScale, 1, 64);
		scalesFirstDragon = Math.clamp(scalesFirstDragon, 0, 640);
		scalesMin = Math.clamp(scalesMin, 0, 640);
		scalesMax = Math.clamp(scalesMax, scalesMin, 640);
		wingsChance = Math.clamp(wingsChance, 0f, 1f);
		wingsAtLatest = Math.max(1, wingsAtLatest);
		minutesPerShedScale = Math.max(1f, minutesPerShedScale);
		scrollChance = Math.clamp(scrollChance, 0f, 1f);
		wingbeats = Math.clamp(wingbeats, 0, 20);
		wingbeatRest = Math.max(1, wingbeatRest);
		guard = guard == null || guard.length != 4 ? d.guard : guard;
		guardRest = Math.max(1, guardRest);
	}
}
