package net.livingseasons.worldgen.rocks;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.WorldgenBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

/** Sets one boulder, arch or spire into the ground. */
public final class RockPlacer {
	private static final int MAX_REACH = 23, MAX_BASE = 14;
	/** Rocks that ask for at least this much water are out at sea. */
	private static final int OPEN_SEA = 3;

	public record Choice(RockGrower.Kind rock, int weight) {
		static final Codec<Choice> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.xmap(RockGrower::kind, RockGrower.Kind::name).fieldOf("rock").forGetter(Choice::rock),
				Codec.intRange(1, 1000).fieldOf("weight").forGetter(Choice::weight)).apply(i, Choice::new));
	}

	/**
	 * @param chance chance per chunk, before the world's boulder setting. Above 1 there can be several.
	 * @param minWater least and
	 * @param maxWater most water over the ground, for rocks in rivers and the sea
	 */
	public record Config(List<Choice> rocks, float chance, int minWater, int maxWater) {
		public static final MapCodec<Config> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Choice.CODEC.listOf(1, 64).fieldOf("rocks").forGetter(Config::rocks),
				Codec.floatRange(0, 8).fieldOf("chance").forGetter(Config::chance),
				Codec.intRange(0, 64).optionalFieldOf("min_water", 0).forGetter(Config::minWater),
				Codec.intRange(0, 64).optionalFieldOf("max_water", 1).forGetter(Config::maxWater)).apply(i, Config::new));
	}

	private RockPlacer() {
	}

	/** Runs once per chunk with the chunk's corner, or once at a spot when a player calls it with /place. */
	public static boolean place(WorldGenLevel level, RandomSource random, BlockPos origin, Config config) {
		if (!(level instanceof WorldGenRegion)) {
			return one(level, random, origin.getX(), origin.getZ(), config, false);
		}
		double expected = config.chance * WorldSettings.active().boulders;
		boolean any = false;
		for (double left = expected; left > 0; left--) {
			if (random.nextDouble() < left) {
				any |= one(level, random, (origin.getX() & ~15) + random.nextInt(16), (origin.getZ() & ~15) + random.nextInt(16), config, true);
			}
		}
		return any;
	}

	private static boolean one(WorldGenLevel level, RandomSource random, int x, int z, Config config, boolean generating) {
		RockGrower.Kind kind = pick(config, random);
		long seed = random.nextLong();
		// Worlds made before the redrawn rocks keep the old ones, so the sea looks the same on both sides of explored land.
		boolean redrawn = WorldSettings.active().rockShapes >= 2, stack = redrawn && kind.name().equals("sea_stack");
		// Out in the sea a low reef, pillars only at the foot of rocky shores.
		boolean reef = stack && config.minWater >= OPEN_SEA;
		RockGrower.Rock rock = stack ? null : RockGrower.grow(kind, seed, 1);
		int reach = reef ? SeaRocks.REACH : stack ? SeaStack.REACH : rock.reach();
		if (reach > MAX_REACH) {
			return false;
		}
		Heightmap.Types floor = generating ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
		if (generating) {
			x = (x & ~15) + Math.max(reach - 16, Math.min(31 - reach, x & 15));
			z = (z & ~15) + Math.max(reach - 16, Math.min(31 - reach, z & 15));
		}
		int ground = level.getHeight(floor, x, z), low = ground;
		int water = level.getHeight(generating ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.WORLD_SURFACE, x, z) - ground;
		if (water < config.minWater || water > config.maxWater || stack && !reef && water >= OPEN_SEA) {
			return false;
		}
		int d = Math.max(1, reach / 2);
		for (int[] side : new int[][]{{0, 0}, {d, 0}, {-d, 0}, {0, d}, {0, -d}}) {
			int g = level.getHeight(floor, x + side[0], z + side[1]);
			if (!WorldgenBlocks.isNatural(level.getBlockState(new BlockPos(x + side[0], g - 1, z + side[1])))) {
				return false;
			}
			low = Math.min(low, g);
		}
		// Sit into a slope instead of standing out of it, but not on the edge of a cliff.
		if (ground - low > 4 + reach / 2) {
			return false;
		}
		int y = (ground + low) / 2;
		if (stack) {
			rock = reef ? SeaRocks.grow(seed, level.getSeaLevel() - y) : SeaStack.grow(seed, level.getSeaLevel() - y);
		}
		if (y + rock.top() >= level.getMaxY()) {
			return false;
		}
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int[] cells = rock.cells();
		for (int i = 0; i < cells.length; i += 3) {
			BlockState there = level.getBlockState(p.set(x + cells[i], y + cells[i + 1], z + cells[i + 2]));
			if (stack && (there.is(Blocks.KELP) || there.is(Blocks.KELP_PLANT) || buried(level, floor, p, 3))) {
				continue;
			}
			if (!WorldgenBlocks.isOpen(there) && !WorldgenBlocks.isNatural(there) || there.is(BlockTags.LOGS)) {
				return false;
			}
		}
		String[] names = rock.names();
		for (int i = 0; i < names.length; i++) {
			int cy = cells[i * 3 + 1];
			p.set(x + cells[i * 3], y + cy, z + cells[i * 3 + 2]);
			if (stack && buried(level, floor, p, 1)) {
				continue;
			}
			String name = names[i];
			if (redrawn && name.equals("grass_block") && !level.getFluidState(p.move(0, 1, 0)).isEmpty()) {
				// Grass does not grow under water.
				name = kind.stones()[0];
			}
			level.setBlock(p.setY(y + cy), WorldgenBlocks.block(name), 2);
			if (WorldSettings.active().fallenPetals && level.getBlockState(p.setY(y + cy + 1)).is(Blocks.PINK_PETALS)) {
				// A cherry tree in the next chunk was there first, and petals only lie on soil.
				level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
			}
			if (cy == 0) {
				// Nothing hangs over a drop: carry the foot down to the ground.
				BlockState foot = WorldgenBlocks.block(kind.stones()[0]);
				for (int k = 1; k <= MAX_BASE && WorldgenBlocks.isOpen(level.getBlockState(p.setY(y - k))); k++) {
					level.setBlock(p, foot, 2);
				}
			}
		}
		return true;
	}

	/** Whether a spot is at least this far under the sea floor, where a rock would only replace ore or a mineshaft. */
	private static boolean buried(WorldGenLevel level, Heightmap.Types floor, BlockPos pos, int depth) {
		return pos.getY() < level.getHeight(floor, pos.getX(), pos.getZ()) - depth;
	}

	private static RockGrower.Kind pick(Config config, RandomSource random) {
		int total = 0;
		for (Choice c : config.rocks) {
			total += c.weight;
		}
		int n = random.nextInt(total);
		for (Choice c : config.rocks) {
			n -= c.weight;
			if (n < 0) {
				return c.rock;
			}
		}
		return config.rocks.getFirst().rock;
	}
}
