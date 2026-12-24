package net.livingseasons.worldgen.trees;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.WorldgenBlocks;
import net.livingseasons.worldgen.roads.RoadClearance;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CreakingHeartBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

/** Puts one grown tree into the world: picks a species, checks the spot and writes the blocks. */
public final class TreePlacer {
	/** A feature may only write into the chunks next to the one it runs in, so a tree can reach this far at most. */
	private static final int MAX_REACH = 23;
	private static final int MAX_ROOT = 12;
	private static final int UPDATE = 19;

	public record Choice(TreeSpecies species, int weight) {
		static final Codec<Choice> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.xmap(TreeSpecies::get, s -> s.name).fieldOf("tree").forGetter(Choice::species),
				Codec.intRange(1, 1000).fieldOf("weight").forGetter(Choice::weight)).apply(i, Choice::new));
	}

	/**
	 * @param spacing no other trunk within this many blocks
	 * @param maxWater deepest water it grows in
	 * @param dry also grows on sand, gravel and rock
	 * @param bees chance of a bee nest
	 * @param extras what grows on the tree: cocoa, vines, propagules, glow_berries, lights, pale_moss, creaking_heart
	 */
	public record Config(List<Choice> trees, int spacing, int maxWater, boolean dry, float bees, List<String> extras) {
		public static final MapCodec<Config> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Choice.CODEC.listOf(1, 64).fieldOf("trees").forGetter(Config::trees),
				Codec.intRange(0, 12).optionalFieldOf("spacing", 2).forGetter(Config::spacing),
				Codec.intRange(0, 8).optionalFieldOf("max_water", 0).forGetter(Config::maxWater),
				Codec.BOOL.optionalFieldOf("dry", false).forGetter(Config::dry),
				Codec.floatRange(0, 1).optionalFieldOf("bees", 0f).forGetter(Config::bees),
				Codec.STRING.listOf().optionalFieldOf("extras", List.of()).forGetter(Config::extras)).apply(i, Config::new));

		TreeSpecies pick(RandomSource random) {
			int total = 0;
			for (Choice c : trees) {
				total += c.weight;
			}
			int n = random.nextInt(total);
			for (Choice c : trees) {
				n -= c.weight;
				if (n < 0) {
					return c.species;
				}
			}
			return trees.getFirst().species;
		}
	}

	private TreePlacer() {
	}

	public static boolean place(WorldGenLevel level, RandomSource random, BlockPos origin, Config config) {
		boolean generating = level instanceof WorldGenRegion;
		TreeSpecies species = config.pick(random);
		long seed = random.nextLong();
		double size = WorldSettings.active().treeSize;
		int x = origin.getX(), y = origin.getY(), z = origin.getZ();
		if (generating) {
			// Cheap checks first: most tries end here.
			y = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
			if (!canStand(level, new BlockPos(x, y, z), config)) {
				return false;
			}
		}
		GrownTree tree = TreeGrower.grow(species, seed, size);
		if (generating) {
			for (int tries = 0; tree.reach() > MAX_REACH && tries < 4; tries++) {
				size *= 0.97 * MAX_REACH / tree.reach();
				tree = TreeGrower.grow(species, seed, size);
			}
			int reach = tree.reach();
			if (reach > MAX_REACH) {
				return false;
			}
			// Wide trees move a little towards the middle of the chunk so they fit inside its neighbours.
			int x2 = (x & ~15) + clamp(x & 15, reach - 16, 31 - reach), z2 = (z & ~15) + clamp(z & 15, reach - 16, 31 - reach);
			if (x2 != x || z2 != z) {
				x = x2;
				z = z2;
				y = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
				if (!canStand(level, new BlockPos(x, y, z), config)) {
					return false;
				}
			}
		}
		BlockPos foot = new BlockPos(x, y, z);
		if (y + tree.maxY >= level.getMaxY() || generating && !hasRoom(level, foot, config.spacing) || !fits(level, foot, tree, generating)
				|| generating && (VillageRoads.onSquare(level, x, z) || !clearOfRoads(level, foot, tree))) {
			return false;
		}
		write(level, random, foot, tree, species, config);
		if (generating) {
			FallenPetals.scatter(level, foot, tree, species, seed, null);
		}
		return true;
	}

	private static int clamp(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
	}

	private static boolean canStand(WorldGenLevel level, BlockPos foot, Config config) {
		BlockState ground = level.getBlockState(foot.below());
		if (!ground.is(WorldgenBlocks.TREE_SOIL) && !(config.dry && ground.is(WorldgenBlocks.DRY_TREE_SOIL))) {
			return false;
		}
		if (!WorldgenBlocks.isOpen(level.getBlockState(foot))) {
			return false;
		}
		return level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, foot.getX(), foot.getZ()) - foot.getY() <= config.maxWater;
	}

	/** No other trunk close by. Roots and trunks are looked for just above the ground. */
	private static boolean hasRoom(WorldGenLevel level, BlockPos foot, int spacing) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -spacing; dx <= spacing; dx++) {
			for (int dz = -spacing; dz <= spacing; dz++) {
				if (dx * dx + dz * dz <= spacing * spacing) {
					int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, foot.getX() + dx, foot.getZ() + dz);
					if (level.getBlockState(p.set(foot.getX() + dx, ground + 1, foot.getZ() + dz)).is(BlockTags.LOGS)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	/** The trunk and limbs need open air. Low roots may push into a slope, but never into something that was built. */
	private static boolean fits(WorldGenLevel level, BlockPos foot, GrownTree tree, boolean generating) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int wood = 0, blocked = 0;
		for (int i = 0; i < tree.positions.length && GrownTree.isWood(tree.kinds[i]); i++) {
			long k = tree.positions[i];
			int dy = GrownTree.y(k);
			BlockState there = level.getBlockState(p.set(foot.getX() + GrownTree.x(k), foot.getY() + dy, foot.getZ() + GrownTree.z(k)));
			wood++;
			if (!WorldgenBlocks.isOpen(there)) {
				boolean natural = WorldgenBlocks.isNatural(there);
				if (!natural && !there.is(BlockTags.LOGS)) {
					return false;
				}
				if (dy > 3 || !natural) {
					blocked++;
				}
				if (!generating && dy > 1) {
					return false;
				}
			}
		}
		return blocked * 16 <= wood;
	}

	/**
	 * Roads keep their headroom free of wood. A branch may lose its tip to that, but a tree does not grow where its trunk
	 * would be cut, or where any of its wood would be left hanging in the air.
	 */
	private static boolean clearOfRoads(WorldGenLevel level, BlockPos foot, GrownTree tree) {
		RoadClearance roads = VillageRoads.clearance(level, foot.getX(), foot.getZ(), tree.reach());
		if (roads == null) {
			return true;
		}
		LongOpenHashSet left = new LongOpenHashSet();
		LongArrayList cut = new LongArrayList();
		LongArrayList held = new LongArrayList();
		for (int i = 0; i < tree.positions.length && GrownTree.isWood(tree.kinds[i]); i++) {
			long k = tree.positions[i];
			int x = foot.getX() + GrownTree.x(k), dy = GrownTree.y(k), z = foot.getZ() + GrownTree.z(k);
			if (roads.cuts(x, foot.getY() + dy, z)) {
				cut.add(k);
				continue;
			}
			left.add(k);
			if (dy <= 0) {
				// Low wood gets a root down to the ground, see root.
				if (roads.undermines(x, level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1, z)) {
					return false;
				}
				held.add(k);
			}
		}
		for (int i = 0; i < cut.size(); i++) {
			long k = cut.getLong(i);
			// Part of the trunk: wood right above the cut would hang over the road.
			if (GrownTree.y(k) <= 0 || left.contains(GrownTree.pack(GrownTree.x(k), GrownTree.y(k) + 1, GrownTree.z(k)))) {
				return false;
			}
		}
		if (cut.isEmpty()) {
			return true;
		}
		// Everything that is left must still hang together with the foot of the tree.
		for (int i = 0; i < held.size(); i++) {
			left.remove(held.getLong(i));
		}
		while (!held.isEmpty()) {
			long k = held.popLong();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						long next = GrownTree.pack(GrownTree.x(k) + dx, GrownTree.y(k) + dy, GrownTree.z(k) + dz);
						if (left.remove(next)) {
							held.push(next);
						}
					}
				}
			}
		}
		return left.isEmpty();
	}

	static BlockState state(TreeSpecies species, byte kind) {
		if (kind < TreeGrower.LEAF) {
			if (kind == TreeGrower.WOOD) {
				return species.block("_wood");
			}
			if (kind == TreeGrower.BRANCH) {
				return WorldgenBlocks.block(species.branches + "_wood");
			}
			Direction.Axis axis = kind == TreeGrower.LOG_X ? Direction.Axis.X : kind == TreeGrower.LOG_Z ? Direction.Axis.Z : Direction.Axis.Y;
			return species.block("_log").setValue(RotatedPillarBlock.AXIS, axis);
		}
		boolean second = kind > TreeGrower.LEAF_2;
		BlockState leaf = second ? WorldgenBlocks.block(species.leaves2 + "_leaves") : species.block("_leaves");
		return leaf.trySetValue(LeavesBlock.DISTANCE, kind - (second ? TreeGrower.LEAF_2 : TreeGrower.LEAF)).trySetValue(LeavesBlock.PERSISTENT, false);
	}

	/** Fills the gap between the lowest wood and the ground on a slope. */
	static void root(WorldGenLevel level, BlockPos.MutableBlockPos p, BlockState wood) {
		int x = p.getX(), y = p.getY(), z = p.getZ();
		for (int i = 1; i <= MAX_ROOT; i++) {
			BlockState below = level.getBlockState(p.set(x, y - i, z));
			if (!WorldgenBlocks.isOpen(below)) {
				if (below.is(BlockTags.GRASS_BLOCKS)) {
					level.setBlock(p, Blocks.DIRT.defaultBlockState(), UPDATE);
				}
				return;
			}
			level.setBlock(p, wood, UPDATE);
		}
	}

	/** Leaves only fill air, so they never cut into other trees, hillsides or houses. */
	static void block(WorldGenLevel level, BlockPos.MutableBlockPos p, TreeSpecies species, byte kind, int dy) {
		BlockState there = level.getBlockState(p);
		if (GrownTree.isWood(kind)) {
			if (WorldgenBlocks.isOpen(there)) {
				BlockState wood = state(species, kind);
				level.setBlock(p, wood, UPDATE);
				if (dy <= 0) {
					root(level, p, wood);
				}
			}
		} else if (there.isAir()) {
			level.setBlock(p, state(species, kind), UPDATE);
		}
	}

	private static void write(WorldGenLevel level, RandomSource random, BlockPos foot, GrownTree tree, TreeSpecies species, Config config) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int i = 0; i < tree.positions.length; i++) {
			long k = tree.positions[i];
			int dy = GrownTree.y(k);
			block(level, p.set(foot.getX() + GrownTree.x(k), foot.getY() + dy, foot.getZ() + GrownTree.z(k)), species, tree.kinds[i], dy);
		}
		if (config.bees > 0 && random.nextFloat() < config.bees) {
			beeNest(level, random, foot, tree);
		}
		for (String extra : config.extras) {
			decorate(level, random, foot, tree, extra);
		}
	}

	/** Under a low limb or on the trunk, open to the south like vanilla's. */
	private static void beeNest(WorldGenLevel level, RandomSource random, BlockPos foot, GrownTree tree) {
		LongArrayList logs = new LongArrayList();
		for (int i = 0; i < tree.positions.length && GrownTree.isWood(tree.kinds[i]); i++) {
			int y = GrownTree.y(tree.positions[i]);
			if (y >= 2 && y <= 9) {
				logs.add(tree.positions[i]);
			}
		}
		for (int tries = 0; tries < 30 && !logs.isEmpty(); tries++) {
			BlockPos log = at(foot, logs.getLong(random.nextInt(logs.size())));
			BlockPos nest = random.nextBoolean() ? log.south() : log.below();
			if (level.isEmptyBlock(nest) && level.isEmptyBlock(nest.south())) {
				level.setBlock(nest, Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.FACING, Direction.SOUTH), UPDATE);
				if (level.getBlockEntity(nest) instanceof BeehiveBlockEntity hive) {
					for (int n = 2 + random.nextInt(2); n > 0; n--) {
						hive.storeBee(BeehiveBlockEntity.Occupant.create(random.nextInt(599)));
					}
				}
				return;
			}
		}
	}

	private static BlockPos at(BlockPos foot, long k) {
		return foot.offset(GrownTree.x(k), GrownTree.y(k), GrownTree.z(k));
	}

	private static void decorate(WorldGenLevel level, RandomSource random, BlockPos foot, GrownTree tree, String extra) {
		int n = tree.positions.length;
		switch (extra) {
			case "cocoa" -> {
				for (int i = 0; i < n && GrownTree.isWood(tree.kinds[i]); i++) {
					int y = GrownTree.y(tree.positions[i]);
					if (y >= 2 && y <= 12 && random.nextInt(9) == 0) {
						Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
						BlockPos p = at(foot, tree.positions[i]).relative(side);
						if (level.isEmptyBlock(p)) {
							level.setBlock(p, Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.AGE, random.nextInt(3))
									.setValue(CocoaBlock.FACING, side.getOpposite()), UPDATE);
						}
					}
				}
			}
			case "vines" -> {
				for (int i = 0; i < n; i++) {
					if (random.nextInt(14) == 0) {
						Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
						BlockPos p = at(foot, tree.positions[i]).relative(side);
						BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(side.getOpposite()), true);
						for (int len = 1 + random.nextInt(6); len > 0 && level.isEmptyBlock(p); len--, p = p.below()) {
							level.setBlock(p, vine, UPDATE);
						}
					}
				}
			}
			case "propagules" -> {
				for (int i = 0; i < n; i++) {
					BlockPos p = at(foot, tree.positions[i]).below();
					if (!GrownTree.isWood(tree.kinds[i]) && random.nextInt(8) == 0 && level.isEmptyBlock(p) && level.isEmptyBlock(p.below())) {
						level.setBlock(p, Blocks.MANGROVE_PROPAGULE.defaultBlockState().setValue(MangrovePropaguleBlock.HANGING, true)
								.setValue(MangrovePropaguleBlock.AGE, random.nextInt(5)), UPDATE);
					}
				}
			}
			case "lights" -> {
				// At the lower ends of hanging leaves, where nothing else depends on the leaf that makes way.
				for (int i = 0; i < n; i++) {
					BlockPos p = at(foot, tree.positions[i]);
					if (!GrownTree.isWood(tree.kinds[i]) && random.nextInt(22) == 0 && level.isEmptyBlock(p.below()) && level.getBlockState(p).is(BlockTags.LEAVES)) {
						level.setBlock(p, Blocks.VERDANT_FROGLIGHT.defaultBlockState(), UPDATE);
					}
				}
			}
			case "glow_berries" -> {
				// Under bare limbs, where they have wood to hang from.
				for (int i = 0; i < n && GrownTree.isWood(tree.kinds[i]); i++) {
					BlockPos p = at(foot, tree.positions[i]).below();
					if (GrownTree.y(tree.positions[i]) < 5 || random.nextInt(4) != 0) {
						continue;
					}
					int len = 0, most = 2 + random.nextInt(5);
					while (len < most && level.isEmptyBlock(p.below(len))) {
						len++;
					}
					for (int j = 0; j < len; j++) {
						BlockState vine = j == len - 1 ? Blocks.CAVE_VINES.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, GrowingPlantHeadBlock.MAX_AGE)
								: Blocks.CAVE_VINES_PLANT.defaultBlockState();
						level.setBlock(p.below(j), vine.setValue(CaveVines.BERRIES, random.nextInt(3) == 0), UPDATE);
					}
				}
			}
			case "pale_moss" -> {
				for (int i = 0; i < n; i++) {
					if (random.nextInt(9) == 0) {
						BlockPos p = at(foot, tree.positions[i]).below();
						int len = 0;
						while (len < 1 + random.nextInt(5) && level.isEmptyBlock(p.below(len))) {
							len++;
						}
						for (int j = 0; j < len; j++) {
							level.setBlock(p.below(j), Blocks.PALE_HANGING_MOSS.defaultBlockState().setValue(HangingMossBlock.TIP, j == len - 1), UPDATE);
						}
					}
				}
			}
			case "creaking_heart" -> {
				// Needs logs above and below; in the middle of a wide trunk it is also hidden.
				LongArrayList hearts = new LongArrayList();
				for (int i = 0; i < n && GrownTree.isWood(tree.kinds[i]); i++) {
					if (GrownTree.y(tree.positions[i]) >= 2 && GrownTree.y(tree.positions[i]) <= 8) {
						hearts.add(tree.positions[i]);
					}
				}
				for (int tries = 0; tries < 40 && !hearts.isEmpty(); tries++) {
					BlockPos p = at(foot, hearts.getLong(random.nextInt(hearts.size())));
					if (isPaleLog(level, p) && isPaleLog(level, p.above()) && isPaleLog(level, p.below())) {
						level.setBlock(p, Blocks.CREAKING_HEART.defaultBlockState().setValue(CreakingHeartBlock.NATURAL, true), UPDATE);
						// It wakes up only between two upright pale oak logs.
						BlockState log = Blocks.PALE_OAK_LOG.defaultBlockState();
						level.setBlock(p.above(), log, UPDATE);
						level.setBlock(p.below(), log, UPDATE);
						return;
					}
				}
			}
			default -> throw new IllegalStateException("Unknown tree extra " + extra);
		}
	}

	private static boolean isPaleLog(WorldGenLevel level, BlockPos p) {
		BlockState s = level.getBlockState(p);
		return s.is(Blocks.PALE_OAK_LOG) || s.is(Blocks.PALE_OAK_WOOD);
	}
}
