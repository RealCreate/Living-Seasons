package net.livingseasons.carving;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** config/livingseasons-runes.json: what every step of an enchantment asks for, and where runes turn up. */
public final class RuneConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static RuneConfig INSTANCE = new RuneConfig();

	/**
	 * What it takes to carve one step.
	 *
	 * @param level    the Enchanting level that unlocks it
	 * @param prestige the Enchanting prestige that unlocks it
	 * @param greater  whether it takes greater runes
	 * @param runes    how many runes of the enchantment
	 * @param xp       experience levels
	 * @param material the item it costs on top, which a farm can make
	 */
	public record Step(int level, int prestige, boolean greater, int runes, int xp, String material, int amount) {
		public Item item() {
			Identifier id = Identifier.tryParse(material);
			return id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
		}

		void write(RegistryFriendlyByteBuf buf) {
			buf.writeVarInt(level);
			buf.writeVarInt(prestige);
			buf.writeBoolean(greater);
			buf.writeVarInt(runes);
			buf.writeVarInt(xp);
			buf.writeUtf(material);
			buf.writeVarInt(amount);
		}

		static Step read(RegistryFriendlyByteBuf buf) {
			return new Step(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readVarInt());
		}
	}

	/** Stand for what the boss of a legendary rune leaves. */
	private static final String MATERIAL = "minecraft:air", HEART = "minecraft:nether_star";

	/**
	 * One way to take armor apart at the rune mill.
	 *
	 * @param materials how much of the material comes back from a piece like new, in percent
	 * @param runes     the same for runes and dragon scales
	 * @param material  what the mill takes for it, or air for nothing
	 */
	public record Grind(int materials, int runes, String material, int amount) {
		public Item item() {
			Identifier id = Identifier.tryParse(material);
			return id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
		}

		/** Whether it takes anything. */
		public boolean asks() {
			return amount > 0 && item() != Items.AIR;
		}

		void write(RegistryFriendlyByteBuf buf) {
			buf.writeVarInt(materials);
			buf.writeVarInt(runes);
			buf.writeUtf(material);
			buf.writeVarInt(amount);
		}

		static Grind read(RegistryFriendlyByteBuf buf) {
			return new Grind(buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readVarInt());
		}
	}

	/** Runes instead of random enchanting. Off = the enchanting table, books and anvils work as in Minecraft. */
	public boolean runes = true;
	/** Steps I to XX, and then I to III of the legendary runes, whose materials come from their boss. */
	public List<Step> steps = defaults();
	/** Dust that stands in for a missing rune. A rune crushed in the crafting grid gives one dust of its kind. */
	public int dustPerRune = 3;
	/** Chance of a rune in a treasure chest near the start, and how much more with every danger level (0 to 20) further out. */
	public float chestRuneChance = 0.6f;
	public float chestRuneChancePerLevel = 0.07f;
	/** Chance of a rune from a monster you fought yourself, and how much more with every danger level. */
	public float monsterRuneChance = 0.04f;
	public float monsterRuneChancePerLevel = 0.006f;
	/** The danger level where greater runes begin, and the chance there that a rune is greater. Two levels further out it is twice that, four levels three times. */
	public int greaterRunesFromLevel = 3;
	public float greaterRuneChance = 0.15f;
	/** The coarse, the fine and the flawless grind of the rune mill. */
	public List<Grind> mill = grinds();

	/** Which set of default numbers this file was written with. */
	private int balance;

	/** Numbers that nobody changed follow when the defaults do: a file remembers those of the version that wrote it. */
	private void rebalance() {
		if (balance < 1) {
			RuneConfig now = new RuneConfig();
			chestRuneChance = chestRuneChance == 0.45f ? now.chestRuneChance : chestRuneChance;
			chestRuneChancePerLevel = chestRuneChancePerLevel == 0.05f ? now.chestRuneChancePerLevel : chestRuneChancePerLevel;
			monsterRuneChance = monsterRuneChance == 0.03f ? now.monsterRuneChance : monsterRuneChance;
			monsterRuneChancePerLevel = monsterRuneChancePerLevel == 0.004f ? now.monsterRuneChancePerLevel : monsterRuneChancePerLevel;
			greaterRunesFromLevel = greaterRunesFromLevel == 5 ? now.greaterRunesFromLevel : greaterRunesFromLevel;
		}
		balance = 1;
	}

	private static List<Grind> grinds() {
		return new ArrayList<>(List.of(
			new Grind(50, 35, "minecraft:air", 0),
			new Grind(75, 50, "minecraft:amethyst_shard", 4),
			new Grind(100, 70, "livingseasons:ender_amber", 1)));
	}

	private static List<Step> defaults() {
		return new ArrayList<>(List.of(
			// Settle: iron and gold, a rune or two.
			new Step(1, 0, false, 1, 2, "minecraft:iron_ingot", 4),
			new Step(5, 0, false, 2, 4, "minecraft:iron_ingot", 12),
			new Step(12, 0, false, 3, 6, "minecraft:gold_ingot", 12),
			// Travel: whole blocks.
			new Step(25, 0, false, 4, 8, "minecraft:iron_block", 4),
			new Step(40, 0, false, 5, 10, "minecraft:gold_block", 4),
			// Far lands: greater runes.
			new Step(50, 0, true, 1, 13, "minecraft:iron_block", 8),
			new Step(62, 0, true, 2, 16, "minecraft:gold_block", 8),
			new Step(75, 0, true, 3, 19, "minecraft:iron_block", 16),
			new Step(88, 0, true, 4, 22, "minecraft:gold_block", 16),
			new Step(100, 0, true, 5, 25, "minecraft:diamond_block", 2),
			// Prestige.
			new Step(1, 1, true, 5, 28, "minecraft:iron_block", 24),
			new Step(1, 1, true, 6, 30, "minecraft:gold_block", 24),
			new Step(1, 2, true, 6, 32, "minecraft:iron_block", 32),
			new Step(1, 2, true, 7, 34, "minecraft:gold_block", 32),
			new Step(1, 3, true, 7, 36, "minecraft:iron_block", 48),
			new Step(1, 3, true, 8, 38, "minecraft:gold_block", 48),
			new Step(1, 4, true, 8, 40, "minecraft:iron_block", 64),
			new Step(1, 4, true, 9, 43, "minecraft:gold_block", 64),
			new Step(1, 5, true, 9, 46, "minecraft:diamond_block", 8),
			new Step(1, 5, true, 10, 50, "minecraft:netherite_ingot", 4),
			// Legendary runes, I to III: first the material of their boss, then its hearts.
			new Step(30, 0, true, 1, 15, MATERIAL, 6),
			new Step(60, 0, true, 1, 30, HEART, 1),
			new Step(90, 0, true, 2, 45, HEART, 3)));
	}

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-runes.json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					RuneConfig loaded = GSON.fromJson(reader, RuneConfig.class);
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
			INSTANCE = new RuneConfig();
		}
	}

	private void sanitize() {
		List<Step> all = defaults();
		for (int i = 0; steps != null && i < Math.min(steps.size(), all.size()); i++) {
			Step s = steps.get(i);
			if (s != null) {
				boolean legendary = i >= Runes.HIGHEST;
				all.set(i, new Step(Math.clamp(s.level, 1, 100), Math.clamp(s.prestige, 0, 10), s.greater, Math.clamp(s.runes, 0, 64), Math.clamp(s.xp, 0, 1000),
					legendary ? all.get(i).material : s.material == null ? "minecraft:air" : s.material, Math.clamp(s.amount, 0, 2304)));
			}
		}
		steps = all;
		List<Grind> ways = grinds();
		for (int i = 0; mill != null && i < Math.min(mill.size(), ways.size()); i++) {
			Grind g = mill.get(i);
			if (g != null) {
				ways.set(i, new Grind(Math.clamp(g.materials, 0, 100), Math.clamp(g.runes, 0, 100), g.material == null ? "minecraft:air" : g.material, Math.clamp(g.amount, 0, 64)));
			}
		}
		mill = ways;
		dustPerRune = Math.clamp(dustPerRune, 1, 64);
		chestRuneChance = Math.clamp(chestRuneChance, 0f, 1f);
		chestRuneChancePerLevel = Math.clamp(chestRuneChancePerLevel, 0f, 1f);
		monsterRuneChance = Math.clamp(monsterRuneChance, 0f, 1f);
		monsterRuneChancePerLevel = Math.clamp(monsterRuneChancePerLevel, 0f, 1f);
		greaterRunesFromLevel = Math.max(0, greaterRunesFromLevel);
		greaterRuneChance = Math.clamp(greaterRuneChance, 0f, 1f);
	}
}
