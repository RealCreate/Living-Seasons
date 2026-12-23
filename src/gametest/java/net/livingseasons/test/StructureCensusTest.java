package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.compat.Compat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Counts the structures of a world around its middle, without generating it, and lists the biomes where each kind is
 * turned away. Then generates the nearest of each of the game's own kinds in the overworld and checks that it was built.
 *
 * <p>LS_SEED picks the seed, LS_RADIUS how many chunks to look each way, LS_BUILDINGS how common rare buildings are. LS_OLD=make, run on an older version, keeps its
 * world, and LS_OLD=check on the new version looks at that one instead of a new world. Runs only when LS_ONLY names it.
 */
public class StructureCensusTest implements FabricClientGameTest {
	private static final Path KEPT = Path.of(System.getProperty("java.io.tmpdir"), "livingseasons-census-world");
	/** A block that each kind always has and nature does not. */
	private static final Map<String, Block> SIGNS = Map.ofEntries(
			Map.entry("ancient_city", Blocks.DEEPSLATE_TILES), Map.entry("buried_treasure", Blocks.CHEST), Map.entry("desert_pyramid", Blocks.CUT_SANDSTONE),
			Map.entry("shipwreck", Blocks.CHEST), Map.entry("igloo", Blocks.CRAFTING_TABLE), Map.entry("jungle_pyramid", Blocks.MOSSY_COBBLESTONE), Map.entry("mineshaft", Blocks.OAK_PLANKS),
			Map.entry("monument", Blocks.PRISMARINE_BRICKS), Map.entry("pillager_outpost", Blocks.BIRCH_PLANKS), Map.entry("ruined_portal", Blocks.OBSIDIAN),
			Map.entry("swamp_hut", Blocks.SPRUCE_PLANKS), Map.entry("trial_chambers", Blocks.TUFF_BRICKS), Map.entry("village", Blocks.BELL),
			Map.entry("mansion", Blocks.DARK_OAK_PLANKS));

	private record Place(String id, ChunkPos chunk) {
		double distance() {
			return Math.hypot(chunk.getMinBlockX(), chunk.getMinBlockZ());
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"StructureCensusTest".equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		String old = System.getenv().getOrDefault("LS_OLD", "");
		String buildings = System.getenv("LS_BUILDINGS");
		context.runOnClient(client -> {
			client.options.renderDistance().set(2);
			WorldSettings settings = new WorldSettings();
			if (buildings != null) {
				settings.rareBuildings = Double.parseDouble(buildings);
			}
			WorldSettings.pick(settings);
		});
		try {
			TestWorldSave save;
			try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
				save = sp.getWorldSave();
				if (!old.equals("check")) {
					sp.getServer().runOnServer(StructureCensusTest::look);
				}
			}
			if (old.equals("make")) {
				FileUtils.deleteDirectory(KEPT.toFile());
				FileUtils.copyDirectory(save.getSaveDirectory().toFile(), KEPT.toFile());
				// Only the world's settings are wanted, not the land that is already there.
				FileUtils.deleteDirectory(KEPT.resolve("dimensions").toFile());
			} else if (old.equals("check")) {
				FileUtils.deleteDirectory(save.getSaveDirectory().toFile());
				FileUtils.copyDirectory(KEPT.toFile(), save.getSaveDirectory().toFile());
				try (TestSingleplayerContext sp = save.open()) {
					sp.getServer().runOnServer(StructureCensusTest::look);
				}
			}
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static void look(MinecraftServer server) {
		build(server.overworld(), count(server));
	}

	/** Generates the nearest of each kind and looks for the block that gives it away. */
	private static void build(ServerLevel level, List<Place> places) {
		Map<String, Place> nearest = new TreeMap<>();
		places.stream().sorted(Comparator.comparingDouble(Place::distance)).forEach(p -> nearest.putIfAbsent(p.id, p));
		List<String> missing = new ArrayList<>();
		for (Place place : nearest.values()) {
			var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(Identifier.parse(place.id));
			var start = level.getChunk(place.chunk.x(), place.chunk.z(), ChunkStatus.STRUCTURE_STARTS).getStartForStructure(structure);
			if (start == null || start.getPieces().isEmpty()) {
				missing.add(place.id + " has no start at " + place.chunk);
				continue;
			}
			Map<String, Integer> blocks = new TreeMap<>();
			int signs = 0;
			String kind = place.id.substring(place.id.indexOf(':') + 1);
			Block sign = SIGNS.entrySet().stream().filter(e -> kind.startsWith(e.getKey())).map(Map.Entry::getValue).findFirst().orElse(null);
			for (StructurePiece piece : start.getPieces()) {
				BoundingBox box = piece.getBoundingBox();
				// These find their ground only while they are built, and this box does not follow.
				boolean moves = List.of("buried_treasure", "igloo", "jungle_pyramid", "desert_pyramid", "swamp_hut").contains(kind) || kind.startsWith("shipwreck") || kind.startsWith("ocean_ruin");
				for (BlockPos p : BlockPos.betweenClosed(box.minX(), moves ? 0 : box.minY(), box.minZ(), box.maxX(), moves ? 250 : box.maxY(), box.maxZ())) {
					BlockState state = level.getBlockState(p);
					if (!state.isAir()) {
						blocks.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), 1, Integer::sum);
						signs += state.is(sign == null ? Blocks.AIR : sign) ? 1 : 0;
					}
				}
			}
			System.out.printf("[Census] built %s, %.0f blocks away at %s, %d pieces, sign %s: %d, %s%n", place.id, place.distance(), start.getBoundingBox().getCenter().toShortString(),
					start.getPieces().size(), sign, signs, blocks.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12).toList());
			if (sign != null && signs == 0) {
				missing.add(place.id + " was not built at " + start.getBoundingBox());
			}
		}
		System.out.println("[Census] not built: " + missing);
		if (!missing.isEmpty()) {
			throw new AssertionError("[Census] " + missing);
		}
	}

	private static List<Place> count(MinecraftServer server) {
		List<Place> places = new ArrayList<>();
		int radius = Integer.parseInt(System.getenv().getOrDefault("LS_RADIUS", "400"));
		for (ServerLevel level : server.getAllLevels()) {
			var state = level.getChunkSource().getGeneratorState();
			var generator = level.getChunkSource().getGenerator();
			var biomes = TestCompat.biomes(level);
			for (Holder<StructureSet> set : state.possibleStructureSets()) {
				String setName = set.unwrapKey().orElseThrow().identifier().toString();
				if (setName.equals("livingseasons:giant_trees")) {
					continue; // takes minutes, and EveryTreeTest looks at them
				}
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
							String id = structure.unwrapKey().orElseThrow().identifier().toString();
							made.merge(id, 1, Integer::sum);
							if (level == server.overworld() && id.startsWith("minecraft:")) {
								places.add(new Place(id, chunk));
							}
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
		return places;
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
