package net.livingseasons.worldgen.rivers;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.livingseasons.compat.Compat;
import net.livingseasons.mixin.NoiseColumnAccessor;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.ground.GroundShape;
import net.livingseasons.worldgen.nether.NetherNoise;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * The caves in which rivers go through mountains, wide and high enough for boats. {@link RiverNetwork} says where a river lies under a
 * mountain, this digs the cave there while the land is made: water at the height of the sea, a bank here and there, and an arch of rock
 * above. At both ends the land gets lower until the arch opens and the river goes on under the sky.
 */
public final class RiverCaves {
	/** Rock that is left between the cave and the open air. Where there would be less, there is no roof. */
	private static final int ROOF = 4;
	/** Solid rock around the cave, so that its water stays in. */
	private static final int SHELL = 3;
	/** Furthest that anything here reaches past the banks of the river, in blocks. */
	private static final double BEYOND = 6;
	private static final Cache<RandomState, Optional<RiverCaves>> KNOWN = CacheBuilder.newBuilder().weakKeys().softValues().build();

	/** One column of a cave. The floor is its highest rock and the top the highest block of air. Rock only: no cave, but right next to one. */
	private record Shape(int floor, int top, boolean rock) {
	}

	/** What was dug in a column. Nothing else may dig between the two heights. */
	public record Dug(int from, int to, boolean isOpen) {
		public boolean canDig(int y) {
			return y < from || y > to;
		}
	}

	private final RiverNetwork rivers;
	private final long seed;
	/** The height of the sea: the first block above the water. */
	private final int sea;

	private RiverCaves(RiverNetwork rivers, long seed, int sea) {
		this.rivers = rivers;
		this.seed = seed;
		this.sea = sea;
	}

	/** The caves of a world, or null if its rivers have none. */
	public static @Nullable RiverCaves of(ChunkGenerator generator, RandomState random) {
		if (WorldSettings.active().riverShapes < 3) {
			return null;
		}
		Optional<RiverCaves> known = KNOWN.getIfPresent(random);
		if (known == null) {
			known = Optional.ofNullable(Compat.rivers(generator, random)).map(rivers -> new RiverCaves(rivers, random.seed() ^ 0x5CA7E5L, generator.getSeaLevel()));
			KNOWN.put(random, known);
		}
		return known.orElse(null);
	}

	/** All of them that begin within a distance. */
	public List<RiverNetwork.Tunnel> near(int x, int z, int distance) {
		return rivers.tunnels(x, z, distance);
	}

	/** The closest one, or null if there is none within a distance. */
	public RiverNetwork.@Nullable Tunnel nearest(BlockPos pos, int distance) {
		// The rivers of a large area take a while to find, so look close by first.
		for (int reach = Math.min(1500, distance); ; reach = Math.min(2 * reach, distance)) {
			RiverNetwork.Tunnel best = null;
			for (RiverNetwork.Tunnel tunnel : near(pos.getX(), pos.getZ(), reach)) {
				best = best == null || tunnel.away(pos.getX(), pos.getZ()) < best.away(pos.getX(), pos.getZ()) ? tunnel : best;
			}
			if (best != null || reach == distance) {
				return best;
			}
		}
	}

	private double noise(int salt, double x, double z, double size) {
		return NetherNoise.at(seed + salt, x / size, z / size);
	}

	private @Nullable Shape shape(int x, int z) {
		double[] river = rivers.under(x, z, BEYOND + 4);
		if (river == null) {
			return null;
		}
		// Narrower than under the sky, but two boats can still pass each other.
		double water = Math.clamp(river[1] * 0.55, 8, 16) + 2 * noise(1, x, z, 21);
		double bank = 0.8 + 3.2 * NetherNoise.step(-0.1, 0.35, noise(2, x, z, 40));
		double wide = water + bank, d = river[0];
		if (d >= wide + SHELL) {
			return null;
		}
		if (d >= wide) {
			return new Shape(sea - 5, sea + 3, true);
		}
		double high = 9.5 + 0.35 * water + 5 * noise(3, x, z, 55);
		int top = (int) (sea - 1 + high * Math.sqrt(1 - Math.pow(d / (wide + 0.6), 2)) + 1.8 * noise(4, x, z, 7));
		if (d < water) {
			return new Shape((int) (sea - 3.5 - 4.5 * (1 - Math.pow(d / water, 2)) + noise(5, x, z, 9)), Math.max(sea + 4, top), false);
		}
		return new Shape(sea - 1 + (d > water + 1.5 && noise(6, x, z, 8) > 0 ? 1 : 0), Math.max(sea + 2, top), false);
	}

	/** Digs the cave in a column before the game fills it with rock, or returns null where there is none. The chunk is null for a mere look. */
	public @Nullable Dug dig(@Nullable ChunkAccess chunk, NoiseColumn column, int x, int z) {
		Shape shape = shape(x, z);
		if (shape == null) {
			return null;
		}
		int ground = column.findTopSolidBlockY();
		BlockState[] blocks = ((NoiseColumnAccessor) column).livingseasons$blocks();
		int bottom = column.minBlockY();
		boolean bed = ground < sea - 1;
		if (shape.rock) {
			if (!bed) {
				for (int y = shape.floor - 6; y <= Math.min(ground, shape.top + 14); y++) {
					// Below the water everything is rock. Above it, other caves may join, but not water from them.
					if (y < sea + 1 || !column.isSolid(y) && !column.isEmpty(y)) {
						column.setSolid(y);
					}
				}
			}
			return new Dug(shape.floor - 9, sea + 1, false);
		}
		boolean open = ground <= shape.top + ROOF;
		if (bed && shape.floor >= sea - 1) {
			// The river itself, right in front of the cave.
			return null;
		}
		int floor = Math.min(shape.floor, ground);
		if (!bed) {
			for (int y = floor - SHELL; y <= floor; y++) {
				column.setSolid(y);
			}
		}
		for (int y = floor + 1; y <= (open ? Math.max(ground, column.topBlockY()) : shape.top); y++) {
			blocks[y - bottom] = y < sea ? Blocks.WATER.defaultBlockState() : NoiseColumn.AIR;
		}
		if (!open) {
			for (int y = shape.top + 1; y <= shape.top + SHELL; y++) {
				column.setSolid(y);
			}
		} else if (chunk != null && ground > floor) {
			GroundShape.surfaceBiome(chunk, x, z, floor - 6, ground, ground + 1);
		}
		return new Dug(floor - SHELL - 1, open ? Integer.MAX_VALUE : shape.top + SHELL, open);
	}

	/** Whether a block that would be land is water or air because of such a cave. Right below the surface the roof does not count. */
	public boolean isOpen(int x, int y, int z) {
		if (y < sea - 10 || y > sea + 40) {
			return false;
		}
		Shape shape = shape(x, z);
		return shape != null && !shape.rock && y > shape.floor && y <= shape.top + ROOF;
	}

	/** The highest block of the cave in a column with its roof, or far below everything where there is none. */
	public int top(int x, int z) {
		Shape shape = shape(x, z);
		return shape == null || shape.rock ? Integer.MIN_VALUE : shape.top + ROOF;
	}

	/** Whether a part of a building would stand in one of the caves. */
	public boolean meets(BoundingBox box) {
		if (box.minY() > sea + 30 || box.maxY() < sea - 14) {
			return false;
		}
		for (int x = box.minX(); x <= box.maxX() + 3; x += 4) {
			for (int z = box.minZ(); z <= box.maxZ() + 3; z += 4) {
				Shape shape = shape(Math.min(x, box.maxX()), Math.min(z, box.maxZ()));
				if (shape != null && box.minY() <= shape.top + ROOF && box.maxY() >= shape.floor - SHELL) {
					return true;
				}
			}
		}
		return false;
	}

	/** Whether water or lava that springs here would run into a cave. */
	public boolean isNear(BlockPos pos) {
		Shape shape = pos.getY() > sea + 30 || pos.getY() < sea - 12 ? null : shape(pos.getX(), pos.getZ());
		return shape != null && pos.getY() <= shape.top + 6;
	}

	/** Light, plants and stones in the caves of a chunk. Runs after its other plants have grown. */
	public void furnish(WorldGenLevel level, ChunkAccess chunk) {
		int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
		if (rivers.under(x0 + 8, z0 + 8, BEYOND + 40) == null) {
			return;
		}
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = x0; x < x0 + 16; x++) {
			for (int z = z0; z < z0 + 16; z++) {
				Shape shape = shape(x, z);
				if (shape == null || shape.rock || level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) <= shape.top + 1) {
					continue;
				}
				boolean cold = level.getBiome(p.set(x, 200, z)).value().getBaseTemperature() < 0.25f;
				double roll = NetherNoise.roll(seed + 20, x, z), patch = noise(21, x, z, 11);
				BlockPos ground = new BlockPos(x, shape.floor, z), above = ground.above();
				if (level.getBlockState(ground).isSolidRender()) {
					if (shape.floor < sea - 1) {
						level.setBlock(ground, (patch > 0.3 ? Blocks.CLAY : patch > -0.1 ? Blocks.GRAVEL : patch > -0.4 ? Blocks.SAND : Blocks.STONE).defaultBlockState(), 2);
						if (level.getBlockState(above).is(Blocks.WATER) && roll < 0.12) {
							level.setBlock(above, (roll < 0.02 ? Blocks.SEA_PICKLE : Blocks.SEAGRASS).defaultBlockState(), 2);
						}
					} else {
						level.setBlock(ground, (cold ? patch > 0 ? Blocks.GRAVEL : Blocks.STONE : patch > -0.15 ? Blocks.MOSS_BLOCK : Blocks.GRAVEL).defaultBlockState(), 2);
						if (!cold && patch > -0.15 && roll < 0.45 && level.isEmptyBlock(above)) {
							level.setBlock(above, (roll < 0.2 ? Blocks.MOSS_CARPET : roll < 0.38 ? Blocks.SHORT_GRASS : roll < 0.42 ? Blocks.AZALEA : Blocks.FLOWERING_AZALEA).defaultBlockState(), 2);
						}
					}
				}
				BlockPos roof = new BlockPos(x, shape.top, z);
				if (level.isEmptyBlock(roof) && level.getBlockState(roof.above()).isSolidRender()) {
					double hang = NetherNoise.roll(seed + 22, x, z);
					if (!cold && hang < 0.028) {
						vines(level, roof, 1 + (int) (NetherNoise.roll(seed + 23, x, z) * 5));
					} else if (hang > (cold ? 0.96 : 0.985)) {
						level.setBlock(roof.above(), Blocks.AMETHYST_BLOCK.defaultBlockState(), 2);
						level.setBlock(roof, Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(net.minecraft.world.level.block.AmethystClusterBlock.FACING, Direction.DOWN), 2);
					}
				}
				for (int y = Math.max(sea, shape.floor + 1); y <= shape.top; y++) {
					if (NetherNoise.roll(seed + 24 + y * 31L, x, z) < (cold ? 0.16 : 0.09) + 0.1 * patch) {
						lichen(level, p.set(x, y, z));
					}
				}
			}
		}
	}

	/** Glow berries, high enough for a boat to pass below. */
	private void vines(WorldGenLevel level, BlockPos roof, int length) {
		length = Math.min(length, roof.getY() - sea - 3);
		for (int i = 0; i < length; i++) {
			if (!level.isEmptyBlock(roof.below(i))) {
				return;
			}
			BlockState vine = (i == length - 1 ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState();
			level.setBlock(roof.below(i), vine.setValue(CaveVines.BERRIES, i == length - 1 || i % 2 == 0), 2);
		}
	}

	private static void lichen(WorldGenLevel level, BlockPos pos) {
		if (!level.isEmptyBlock(pos)) {
			return;
		}
		BlockState lichen = Blocks.GLOW_LICHEN.defaultBlockState();
		boolean any = false;
		for (Direction side : Direction.values()) {
			// Only faces inside the chunk or right beside it are looked at.
			if (side != Direction.DOWN && level.getBlockState(pos.relative(side)).isSolidRender()) {
				lichen = lichen.setValue(MultifaceBlock.getFaceProperty(side), true);
				any = true;
			}
		}
		if (any) {
			level.setBlock(pos, lichen, 2);
		}
	}
}
