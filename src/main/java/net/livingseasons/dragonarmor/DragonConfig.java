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

	/** Scales of the seven kinds on one piece of armor: what the first of them takes, the second, and so on. */
	public Step[] elements = {new Step(40, 2, 1, 10), new Step(45, 2, 1, 12), new Step(50, 3, 1, 14), new Step(55, 3, 1, 17), new Step(60, 4, 2, 20), new Step(65, 4, 2, 24), new Step(70, 5, 2, 28)};
	/** Scales of the elder dragon on a piece of armor, a tool or a weapon that has all seven kinds. */
	public Step elder = new Step(90, 16, 4, 50);
	/** Dust in a tool or a weapon, in three levels. */
	public Step[] dust = {new Step(20, 6, 1, 8), new Step(35, 12, 1, 16), new Step(60, 24, 2, 30)};
	/** Dragoncraft level from which a second kind of dust goes into the same tool. Each kind after that needs 5 more. */
	public int fusionLevel = 50;
	/** Dragoncraft level from which shards can be ground, and how much dust each one gives. */
	public int grindLevel = 15;
	public int dustPerShard = 2;

	/** Minutes until a dragon that you raised has loose scales again, which a brush takes off, and the same for the elder dragon. */
	public int minutesPerBrush = 20;
	public int minutesPerElderBrush = 30;
	/** Scales of the elder dragon for each time you beat it, and for each time you brush it. */
	public int elderScalesForWin = 16;
	public int elderScalesPerBrush = 4;

	/** How much less harm each scale of the seven kinds lets through, whatever it is from, and each piece with elder scales. */
	public float guardPerElement = 0.01f;
	public float guardPerElder = 0.1f;
	/** How much less harm every step of netherite armor lets through: with 0.01, 100 steps on all four pieces halve it. */
	public float guardPerStep = 0.01f;
	/** What the steps cost, 1 for the usual. */
	public float stepCost = 1f;
	/** Minutes until a whole set of elder armor can save its wearer from death again. */
	public int elderRiseMinutes = 10;

	/** Scales for a player's first dragon, and the least and the most for every later one. */
	public int scalesFirstDragon = 8;
	public int scalesMin = 6;
	public int scalesMax = 9;
	/** Whether the first Ender Dragon that a player beats always gives wings. The two numbers below are for every dragon after the first wings. */
	public boolean wingsFromFirstDragon = true;
	/** Chance of wings from a dragon, and the kill without wings on which they come for certain. */
	public float wingsChance = 0.25f;
	public int wingsAtLatest = 4;
	/** Minutes in the air after which a living dragon has lost one scale, on average. */
	public float minutesPerShedScale = 60;
	/** Chance of a Dragonsmith's Scroll in a chest of an end city. */
	public float scrollChance = 0.1f;
	/** Whether new land and chests still hold Minecraft's elytra. If not, wings come from dragons only, and an end ship has a scroll in its place. */
	public boolean elytraInWorld = false;

	/** Wingbeats before the wings are tired, and ticks until one of them comes back. On the ground they rest four times as fast. */
	public int wingbeats = 3;
	public int wingbeatRest = 160;
	/** Arrows that the wings stop before they need a rest, without shards and with shards I to III, and ticks until one comes back. */
	public int[] guard = {3, 5, 8, 12};
	public int guardRest = 40;

	/** Which set of default numbers this file was written with. */
	private int balance;

	/** Numbers that nobody changed follow when the defaults do: a file remembers those of the version that wrote it. */
	private void rebalance() {
		if (balance < 1) {
			DragonConfig now = new DragonConfig();
			elder = new Step(90, 16, 6, 50).equals(elder) ? now.elder : elder;
			elderScalesForWin = elderScalesForWin == 8 ? now.elderScalesForWin : elderScalesForWin;
			elderScalesPerBrush = elderScalesPerBrush == 2 ? now.elderScalesPerBrush : elderScalesPerBrush;
		}
		balance = 1;
	}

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
			INSTANCE.rebalance();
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
		elements = sane(elements, d.elements);
		elder = elder == null ? d.elder : elder.sane();
		dust = sane(dust, d.dust);
		fusionLevel = Math.clamp(fusionLevel, 1, 100);
		grindLevel = Math.clamp(grindLevel, 1, 100);
		dustPerShard = Math.clamp(dustPerShard, 1, 64);
		minutesPerBrush = Math.clamp(minutesPerBrush, 1, 10000);
		minutesPerElderBrush = Math.clamp(minutesPerElderBrush, 1, 10000);
		elderScalesForWin = Math.clamp(elderScalesForWin, 0, 640);
		elderScalesPerBrush = Math.clamp(elderScalesPerBrush, 1, 64);
		guardPerElement = Math.clamp(guardPerElement, 0f, 0.03f);
		guardPerElder = Math.clamp(guardPerElder, 0f, 0.2f);
		guardPerStep = Math.clamp(guardPerStep, 0f, 0.1f);
		stepCost = Math.clamp(stepCost, 0.1f, 10f);
		elderRiseMinutes = Math.clamp(elderRiseMinutes, 0, 10000);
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
