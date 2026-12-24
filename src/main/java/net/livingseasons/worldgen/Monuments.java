package net.livingseasons.worldgen;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.yungnickyoung.minecraft.yungsapi.world.structure.YungJigsawStructure;
import net.livingseasons.mixin.StructureAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turns down places for an ocean monument that the game would take: where a hill or an island stands in the way, and right next to
 * another monument. The game only looks at the biome, and YUNG's monument is twice as wide as the game's own.
 *
 * <p>This only ever takes monuments away, and one that is partly built stays, because its chunk keeps it. So it is safe in
 * worlds that exist already.
 */
public final class Monuments {
	/** The usual least distance between two monuments, in chunks. Where they are set closer together than this, it is their spacing. */
	private static final int APART = 24;
	/** Half the width of the largest monument, and how far around it the sea floor matters. */
	private static final int INSIDE = 60, AROUND = 90;
	/** The highest that the sea floor may be under a monument, and around it. Its own floor lies at 20. */
	private static final int HIGHEST_INSIDE = 40, HIGHEST_AROUND = 50;

	private static final Identifier YUNGS = Identifier.parse("betteroceanmonuments:ocean_monument");
	private static final Identifier VANILLA = Identifier.parse("minecraft:ocean_monuments");

	/** For each world that is running, the places that were looked at. */
	private static final Cache<RandomState, Map<Long, Boolean>> OPEN_SEA = CacheBuilder.newBuilder().weakKeys().build();

	private Monuments() {
	}

	/** Whether a place that suits the game suits us too. True for every other structure. */
	public static boolean keep(Structure structure, Structure.GenerationContext context, Structure.GenerationStub place) {
		boolean vanilla = structure instanceof OceanMonumentStructure;
		if (!vanilla && !isYungs(structure, context)) {
			return true;
		}
		StructureSet set = context.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET)
			.get(ResourceKey.create(Registries.STRUCTURE_SET, vanilla ? VANILLA : YUNGS)).map(s -> s.value()).orElse(null);
		if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement placement)) {
			return true;
		}
		ChunkPos chunk = context.chunkPos();
		// Someone who places one by command gets it wherever they want.
		if (!placement.getPotentialStructureChunk(context.seed(), chunk.x(), chunk.z()).equals(chunk)) {
			return true;
		}
		return isOpenSea(context, place.position()) && !hasNeighbour(structure, context, placement);
	}

	/**
	 * Whether a monument that stays is too close. Of two the one with the higher number stays, so it does not matter which one is asked
	 * for first, and this ends because the numbers only go up.
	 */
	private static boolean hasNeighbour(Structure structure, Structure.GenerationContext context, RandomSpreadStructurePlacement placement) {
		ChunkPos chunk = context.chunkPos();
		int spacing = placement.spacing(), apart = Math.min(APART, spacing);
		long rank = rank(context.seed(), chunk);
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				ChunkPos other = placement.getPotentialStructureChunk(context.seed(), chunk.x() + x * spacing, chunk.z() + z * spacing);
				if (!other.equals(chunk) && Math.hypot(other.x() - chunk.x(), other.z() - chunk.z()) < apart && rank(context.seed(), other) > rank
					&& stays(structure, at(context, other), placement)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean stays(Structure structure, Structure.GenerationContext context, RandomSpreadStructurePlacement placement) {
		Structure.GenerationStub place = ((StructureAccessor) structure).livingseasons$findGenerationPoint(context).filter(context::isValidBiome).orElse(null);
		return place != null && isOpenSea(context, place.position()) && !hasNeighbour(structure, context, placement);
	}

	/** The heights take a while, and a place is asked for again by its neighbours and by every search for a monument. */
	private static boolean isOpenSea(Structure.GenerationContext context, BlockPos middle) {
		return OPEN_SEA.asMap().computeIfAbsent(context.randomState(), r -> new ConcurrentHashMap<>())
			.computeIfAbsent(ChunkPos.pack(middle.getX(), middle.getZ()), p -> isLow(context, middle, INSIDE, INSIDE, HIGHEST_INSIDE)
				&& isLow(context, middle, INSIDE, 20, HIGHEST_INSIDE) && isLow(context, middle, AROUND, 30, HIGHEST_AROUND));
	}

	/** Looks at the sea floor in a square grid. */
	private static boolean isLow(Structure.GenerationContext context, BlockPos middle, int reach, int step, int highest) {
		for (int x = -reach; x <= reach; x += step) {
			for (int z = -reach; z <= reach; z += step) {
				if (context.chunkGenerator().getFirstOccupiedHeight(middle.getX() + x, middle.getZ() + z, Heightmap.Types.OCEAN_FLOOR_WG,
					context.heightAccessor(), context.randomState()) > highest) {
					return false;
				}
			}
		}
		return true;
	}

	private static Structure.GenerationContext at(Structure.GenerationContext context, ChunkPos chunk) {
		return new Structure.GenerationContext(context.registryAccess(), context.chunkGenerator(), context.biomeSource(), context.climateSampler(),
			context.randomState(), context.structureTemplateManager(), context.seed(), chunk, context.heightAccessor(), context.validBiome());
	}

	private static long rank(long seed, ChunkPos chunk) {
		return RandomSource.create(seed ^ chunk.x() * 0x9E3779B97F4A7C15L ^ chunk.z() * 0xC2B2AE3D27D4EB4FL).nextLong();
	}

	private static boolean isYungs(Structure structure, Structure.GenerationContext context) {
		return structure instanceof YungJigsawStructure && structure == yungs(context.registryAccess());
	}

	/** YUNG's monument, or null if there is none. */
	public static @Nullable Structure yungs(HolderGetter.Provider registries) {
		return registries.lookupOrThrow(Registries.STRUCTURE).get(ResourceKey.create(Registries.STRUCTURE, YUNGS)).map(s -> s.value()).orElse(null);
	}
}
