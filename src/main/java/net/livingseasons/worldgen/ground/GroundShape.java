package net.livingseasons.worldgen.ground;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.livingseasons.mixin.NoiseColumnAccessor;
import net.livingseasons.worldgen.Monuments;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.IntBinaryOperator;

/**
 * Blends the land into large structures of any mod: hills slope down to them and hollows are filled up to their floor, instead
 * of ending at a straight wall. It works on the bare land of a chunk, so the slopes get the biome's own grass, sand and trees.
 *
 * <p>Everything here follows from the structures' own pieces and the generator's heights, so a chunk looks the same whenever it
 * is made. It would leave steps next to land that is already finished, so only worlds made with it have it
 * ({@link WorldSettings#groundShapes}).
 */
public final class GroundShape {
	/** On the game's ChunkTerrainBuilder. */
	public interface Target {
		void livingseasons$shape(@Nullable GroundShape shape);

		void livingseasons$caves(net.livingseasons.worldgen.rivers.@Nullable RiverCaves caves);
	}

	/** What is known about the structures that are loaded. */
	private static final Cache<StructureStart, Optional<Site>> SITES = CacheBuilder.newBuilder().weakKeys().build();
	/** This much ground below a new surface is made solid, so that no cave opens up under it. */
	private static final int CRUST = 5;

	/** How far below a new surface its biome reaches. */
	private static final int BIOME_DEPTH = 12;
	/** This far above the ground there is no cave biome. */
	private static final int OPEN_SKY = 24;

	private record Near(Site site, int[] edge) {
	}

	private final List<Near> sites;
	private final long seed;
	/** From this height up no tunnel may be dug in the column that was moved last. */
	private int whole = Integer.MAX_VALUE;

	private GroundShape(List<Near> sites, long seed) {
		this.sites = sites;
		this.seed = seed;
	}

	/** The shape of a chunk's ground, or null if there is nothing near it that changes it. */
	public static @Nullable GroundShape of(WorldGenRegion region, ChunkGenerator generator, RandomState random, ChunkPos chunk) {
		ServerLevel level = region.getLevel();
		if (WorldSettings.active().groundShapes < 1 || level.dimension() != Level.OVERWORLD || !level.structureManager().shouldGenerateStructures()) {
			return null;
		}
		List<Near> near = new ArrayList<>();
		for (int x = -Site.SIGHT; x <= Site.SIGHT; x++) {
			for (int z = -Site.SIGHT; z <= Site.SIGHT; z++) {
				Map<Structure, StructureStart> starts = region.getChunk(chunk.x() + x, chunk.z() + z, ChunkStatus.STRUCTURE_STARTS).getAllStarts();
				for (Map.Entry<Structure, StructureStart> entry : starts.entrySet()) {
					Structure structure = entry.getKey();
					StructureStart start = entry.getValue();
					if (start.getPieces().isEmpty() || !standsOnLand(structure)
						|| WorldSettings.active().groundShapes < FIRST_WITH_VILLAGES && isVillage(level, structure)) {
						continue;
					}
					Site site = site(level, generator, random, start);
					if (site != null && site.touches(chunk)) {
						near.add(new Near(site, site.edgeNear(chunk)));
					}
				}
			}
		}
		return near.isEmpty() ? null : new GroundShape(near, level.getSeed());
	}

	/** Land shapes from this number on include villages, and the sea floor under monuments. */
	public static final int FIRST_WITH_VILLAGES = 2, FIRST_WITH_MONUMENTS = 3;

	/** The shape of a chunk's ground around some villages, for those who need to know it before the chunk is made. */
	public static @Nullable GroundShape of(List<Site> villages, long seed, ChunkPos chunk) {
		List<Near> near = villages.stream().filter(site -> site.touches(chunk)).map(site -> new Near(site, site.edgeNear(chunk))).toList();
		return near.isEmpty() ? null : new GroundShape(near, seed);
	}

	/**
	 * Whether the game should leave the land around a structure alone, because it is shaped here. Its own way makes small mounds
	 * and hollows right at each house of a village.
	 */
	public static boolean replacesOwn(ServerLevel level, StructureStart start) {
		return WorldSettings.active().groundShapes >= FIRST_WITH_VILLAGES && level.dimension() == Level.OVERWORLD
			&& standsOnLand(start.getStructure()) && isVillage(level, start.getStructure())
			&& site(level, level.getChunkSource().getGenerator(), level.getChunkSource().randomState(), start) != null;
	}

	private static boolean isVillage(ServerLevel level, Structure structure) {
		return level.registryAccess().lookupOrThrow(Registries.STRUCTURE).wrapAsHolder(structure).is(StructureTags.VILLAGE);
	}

	public static boolean standsOnLand(Structure structure) {
		return structure.step() != GenerationStep.Decoration.UNDERGROUND_STRUCTURES && structure.step() != GenerationStep.Decoration.STRONGHOLDS
			&& structure.terrainAdaptation() != TerrainAdjustment.BURY && structure.terrainAdaptation() != TerrainAdjustment.ENCAPSULATE;
	}

	/** What a village means for the land, or null if the land stays as it is. */
	public static @Nullable Site village(ServerLevel level, ChunkGenerator generator, RandomState random, ChunkPos start, List<StructurePiece> pieces) {
		return Site.ofVillage(start, pieces, level.getStructureTemplateManager(), generator.getSeaLevel(), land(level, generator, random));
	}

	private static IntBinaryOperator land(ServerLevel level, ChunkGenerator generator, RandomState random) {
		return (x, z) -> generator.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
	}

	/** What a structure means for the land, or null if the land stays as it is. Worked out once per structure. */
	public static @Nullable Site site(ServerLevel level, ChunkGenerator generator, RandomState random, StructureStart start) {
		try {
			return SITES.get(start, () -> Optional.ofNullable(isVillage(level, start.getStructure())
				? village(level, generator, random, start.getChunkPos(), start.getPieces())
				: WorldSettings.active().groundShapes >= FIRST_WITH_MONUMENTS && start.getStructure() == Monuments.yungs(level.registryAccess())
				? Site.ofMonument(start, level.getStructureTemplateManager())
				: Site.of(start, level.getStructureTemplateManager(), generator.getSeaLevel(), land(level, generator, random)))).orElse(null);
		} catch (ExecutionException e) {
			throw new IllegalStateException("Could not read a structure", e);
		}
	}

	/**
	 * Moves the ground of one column.
	 *
	 * @return the height below which nothing of the column is surface, or Integer.MAX_VALUE if it was left alone
	 */
	public int apply(ChunkAccess chunk, NoiseColumn column, int x, int z) {
		whole = Integer.MAX_VALUE;
		int top = column.findTopSolidBlockY();
		if (top < column.minBlockY()) {
			return Integer.MAX_VALUE;
		}
		int target = Math.min(moved(x, z, top), column.maxBlockY());
		if (target == top) {
			return Integer.MAX_VALUE;
		}

		BlockState[] blocks = ((NoiseColumnAccessor) column).livingseasons$blocks();
		BlockState above = column.getBlock(top + 1);
		boolean sea = WorldSettings.active().groundShapes >= FIRST_WITH_MONUMENTS && above != null && above.is(Blocks.WATER);
		if (sea) {
			whole = target - CRUST;
		}
		if (target < top) {
			// Where the sea floor goes down, the sea follows.
			for (int i = Math.max(0, target + 1 - column.minBlockY()); i <= (sea ? top - column.minBlockY() : column.topIndexY()); i++) {
				blocks[i] = sea ? above : NoiseColumn.AIR;
			}
			surfaceBiome(chunk, x, z, target - BIOME_DEPTH, top, top + 1);
		} else if (WorldSettings.active().groundShapes >= 2) {
			// Filled up where a cave comes to light: the new ground belongs to the land around it, not to the cave.
			surfaceBiome(chunk, x, z, top - 1, target + 1, Math.min(chunk.getMaxY(), target + OPEN_SKY));
		}
		for (int y = Math.max(column.minBlockY(), Math.min(top, target - CRUST)); y <= target; y++) {
			column.setSolid(y);
		}
		// How steep the new ground is decides between grass and bare rock.
		((NoiseColumnAccessor) column).livingseasons$surfaceGradientX(gradient(column.surfaceGradientX(), height(x + 1, z, top) - height(x - 1, z, top)));
		((NoiseColumnAccessor) column).livingseasons$surfaceGradientZ(gradient(column.surfaceGradientZ(), height(x, z + 1, top) - height(x, z - 1, top)));
		return target - 8;
	}

	/** Whether a tunnel may go through the column that was moved last at this height. Under the sea it would let air into the water. */
	public boolean canDig(int y) {
		return y < whole;
	}

	/** Gives a column the biome that it has further up. Otherwise cave biomes would come to light where much land goes. */
	public static void surfaceBiome(ChunkAccess chunk, int x, int z, int from, int top, int above) {
		Holder<Biome> biome = chunk.getBiome(x, above, z);
		for (int y = Math.max(chunk.getMinY(), from); y <= Math.min(chunk.getMaxY(), top); y++) {
			if (chunk.getBiome(x, y, z) != biome
				&& chunk.getSection(chunk.getSectionIndex(y)).getBiomes() instanceof PalettedContainer<Holder<Biome>> biomes) {
				biomes.set(x & 15, y & 15, z & 15, biome);
			}
		}
	}

	private static int gradient(int old, double now) {
		int slope = (int) Math.round(now);
		return Math.abs(old) <= Math.abs(slope) + 1 ? old : slope;
	}

	/** Where the highest solid block of a column ends up. */
	public int moved(int x, int z, int top) {
		return Mth.floor(height(x, z, top) + 0.5);
	}

	/** Where ground that would lie at a height ends up. */
	public double height(int x, int z, double height) {
		double uneven = Double.NaN;
		List<double[]> limits = new ArrayList<>(sites.size());
		for (Near near : sites) {
			if (Double.isNaN(uneven)) {
				uneven = uneven(x, z);
			}
			double[] limit = near.site.at(x, z, near.edge, uneven);
			if (limit != null) {
				limits.add(limit);
			}
		}
		// The nearest structure has the last word.
		limits.sort((a, b) -> Double.compare(b[2], a[2]));
		for (double[] limit : limits) {
			double off = height - limit[0], free = limit[1];
			double much = free <= 0 ? 0 : off / free;
			height = free <= 0 ? limit[0] : limit[0] + off / Math.cbrt(1 + Math.abs(much * much * much));
		}
		return height;
	}

	/** Slow waves over the land, -1 to 1. */
	private double uneven(int x, int z) {
		return Math.clamp(wave(x, z, 27, 1) * 0.75 + wave(x, z, 9, 2) * 0.35, -1, 1);
	}

	private double wave(int x, int z, int size, int salt) {
		int cx = Math.floorDiv(x, size), cz = Math.floorDiv(z, size);
		double tx = Mth.smoothstep((float) Math.floorMod(x, size) / size), tz = Mth.smoothstep((float) Math.floorMod(z, size) / size);
		return Mth.lerp2(tx, tz, corner(cx, cz, salt), corner(cx + 1, cz, salt), corner(cx, cz + 1, salt), corner(cx + 1, cz + 1, salt));
	}

	private double corner(int x, int z, int salt) {
		long h = seed + salt * 0x9E3779B97F4A7C15L + x * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L;
		h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
		h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
		return ((h ^ h >>> 31) >>> 11) * 0x1.0p-52 - 1;
	}
}
