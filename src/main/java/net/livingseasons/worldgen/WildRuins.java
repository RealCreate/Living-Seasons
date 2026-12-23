package net.livingseasons.worldgen;

import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.livingseasons.yungs.Yungs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The wells, obelisks and ruins of YUNG's Extras in deserts and swamps. They are placed from here and not from the
 * biomes' feature lists, because a longer list would change the random numbers of all other features in existing worlds.
 */
public final class WildRuins {
	private static final TagKey<Biome> DESERT = biomes("desert_decorations"), SWAMP = biomes("swamp_structures");
	private static final int SALT = 0x5EA50115;
	/** Room to keep to roads, about half of the longest ruin. */
	private static final int REACH = 8;

	private WildRuins() {
	}

	private static TagKey<Biome> biomes(String name) {
		return TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(Yungs.EXTRAS, "has_structure/" + name));
	}

	/** Runs after villages and before roads and plants. */
	public static void place(WorldGenLevel level, ChunkAccess chunk, ChunkGenerator generator) {
		if (!Yungs.has(Yungs.EXTRAS)) {
			return;
		}
		ChunkPos at = chunk.getPos();
		int x = at.getMiddleBlockX(), z = at.getMiddleBlockZ();
		Holder<Biome> biome = level.getBiome(new BlockPos(x, chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z));
		String kind = biome.is(DESERT) ? "desert/" : biome.is(SWAMP) ? "swamp/" : null;
		if (kind == null || taken(level, at)) {
			return;
		}
		Registry<PlacedFeature> registry = level.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE);
		List<Map.Entry<ResourceKey<PlacedFeature>, PlacedFeature>> ruins = registry.entrySet().stream()
				.filter(e -> e.getKey().identifier().getNamespace().equals(Yungs.EXTRAS) && e.getKey().identifier().getPath().startsWith(kind))
				.sorted(Comparator.comparing(e -> e.getKey().identifier())).toList();
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0));
		for (var ruin : ruins) {
			// By name, so that a new kind would not move the others.
			random.setLargeFeatureWithSalt(level.getSeed(), at.x(), at.z(), SALT ^ ruin.getKey().identifier().hashCode());
			random.setSeed(random.nextLong());
			if (ruin.getValue().place(level, generator, random, at.getWorldPosition())) {
				LivingSeasons.LOGGER.debug("{} in chunk {}", ruin.getKey().identifier(), at);
				return;
			}
		}
	}

	/** Whether a road, a village or something else on the ground needs the space. */
	private static boolean taken(WorldGenLevel level, ChunkPos at) {
		if (VillageRoads.clearance(level, at.getMiddleBlockX(), at.getMiddleBlockZ(), 8 + REACH) != null) {
			return true;
		}
		return ChunkPos.rangeClosed(at, 1).anyMatch(near -> level.getChunk(near.x(), near.z()).getAllReferences().entrySet().stream()
				.anyMatch(e -> !e.getValue().isEmpty() && e.getKey().step() == GenerationStep.Decoration.SURFACE_STRUCTURES));
	}
}
