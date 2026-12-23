package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.compat.Compat;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Counts the structures of a new world around its middle, without generating it, and lists the biomes where each kind is
 * turned away. LS_SEED picks the seed, LS_RADIUS how many chunks to look each way. Runs only when LS_ONLY names it.
 */
public class StructureCensusTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"StructureCensusTest".equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			sp.getServer().runOnServer(StructureCensusTest::count);
		}
	}

	private static void count(MinecraftServer server) {
		int radius = Integer.parseInt(System.getenv().getOrDefault("LS_RADIUS", "400"));
		for (ServerLevel level : server.getAllLevels()) {
			var state = level.getChunkSource().getGeneratorState();
			var generator = level.getChunkSource().getGenerator();
			var biomes = TestCompat.biomes(level);
			for (Holder<StructureSet> set : state.possibleStructureSets()) {
				String setName = set.unwrapKey().orElseThrow().identifier().toString();
				if (!(set.value().placement() instanceof RandomSpreadStructurePlacement placement)) {
					System.out.println("[Census] " + setName + " is not spread at random");
					continue;
				}
				// Rare in number but tried in every chunk: a smaller area is enough.
				int r = placement.spacing() < 4 ? Math.min(radius, 150) : radius, step = placement.spacing();
				long start = System.nanoTime();
				int tried = 0;
				Map<String, Integer> made = new TreeMap<>(), none = new TreeMap<>();
				for (int x = -r; x < r; x += step) {
					for (int z = -r; z < r; z += step) {
						ChunkPos chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), x, z);
						if (!placement.isStructureChunk(state, chunk.x(), chunk.z())) {
							continue;
						}
						tried++;
						Holder<Structure> structure = pick(level, set.value(), chunk);
						if (structure != null) {
							made.merge(structure.unwrapKey().orElseThrow().identifier().toString(), 1, Integer::sum);
						} else {
							Holder<Biome> biome = biomes.at(chunk.getMinBlockX() + 8 >> 2, 500 >> 2, chunk.getMinBlockZ() + 8 >> 2);
							none.merge(biome.unwrapKey().orElseThrow().identifier().toString(), 1, Integer::sum);
						}
					}
				}
				int total = made.values().stream().mapToInt(i -> i).sum();
				double area = Math.pow(2.0 * r / 64, 2);
				System.out.printf("[Census] %s | %s | tried %d | made %d | %.2f per square km | %d ms%n", level.dimension().identifier(), setName, tried, total,
						total / area, (System.nanoTime() - start) / 1_000_000);
				System.out.println("[Census]    made " + made);
				System.out.println("[Census]    none in " + none.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(14).toList());
			}
		}
	}

	/** The structure a set puts in a chunk, or null: the same draw as ChunkGenerator.createStructures. */
	private static Holder<Structure> pick(ServerLevel level, StructureSet set, ChunkPos chunk) {
		var state = level.getChunkSource().getGeneratorState();
		List<StructureSet.StructureSelectionEntry> left = new ArrayList<>(set.structures());
		WorldgenRandom draw = new WorldgenRandom(new LegacyRandomSource(0L));
		draw.setLargeFeatureSeed(state.getLevelSeed(), chunk.x(), chunk.z());
		int total = left.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
		while (!left.isEmpty()) {
			int index = 0;
			if (set.structures().size() > 1) {
				int choice = draw.nextInt(total);
				while ((choice -= left.get(index).weight()) >= 0) {
					index++;
				}
			}
			var entry = left.remove(index);
			total -= entry.weight();
			Structure structure = entry.structure().value();
			if (structure.findValidGenerationPoint(Compat.structureContext(level, level.getChunkSource().getGenerator(), state, structure, chunk)).isPresent()) {
				return entry.structure();
			}
		}
		return null;
	}
}
