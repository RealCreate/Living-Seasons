package net.livingseasons.worldgen.end;

import net.livingseasons.end.EndBlocks;
import net.livingseasons.end.LumenVinesBlock;
import net.livingseasons.worldgen.end.EndLand.Region;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;

/** Dresses the islands of {@link EndLand}: first the ground, before any building stands on it, and later what grows there. */
public final class EndGarden {
	private static final BlockState STONE = Blocks.END_STONE.defaultBlockState();

	private final WorldGenLevel level;
	private final EndLand land;
	private final RandomSource random;
	private final int x0, z0;
	/** Where buildings stand. */
	private List<BoundingBox> built = List.of();

	private EndGarden(WorldGenLevel level, EndLand land, RandomSource random, BlockPos origin) {
		this.level = level;
		this.land = land;
		this.random = random;
		x0 = SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(origin.getX()));
		z0 = SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(origin.getZ()));
	}

	/** Whether a chunk belongs to the middle of the End, which stays as it is. */
	private static boolean middle(BlockPos origin) {
		return Math.hypot(origin.getX() + 8, origin.getZ() + 8) < EndLand.START - 60;
	}

	// ---------------------------------------------------------------- the ground

	public static boolean ground(WorldGenLevel level, EndLand land, RandomSource random, BlockPos origin) {
		if (middle(origin)) {
			return false;
		}
		new EndGarden(level, land, random, origin).ground();
		return true;
	}

	private void ground() {
		ChunkAccess chunk = level.getChunk(SectionPos.blockToSectionCoord(x0), SectionPos.blockToSectionCoord(z0));
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = x0; x < x0 + 16; x++) {
			for (int z = z0; z < z0 + 16; z++) {
				Region region = land.region(x, z);
				if (region == Region.HIGHLANDS) {
					continue;
				}
				double patch = land.noise(91, x / 21.0, 0, z / 21.0) * 0.7 + land.noise(92, x / 6.0, 0, z / 6.0) * 0.3;
				boolean airAbove = true;
				for (int s = chunk.getSectionsCount() - 1; s >= 0; s--) {
					if (chunk.getSection(s).hasOnlyAir()) {
						airAbove = true;
						continue;
					}
					int low = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(s));
					for (int y = low + 15; y >= low; y--) {
						BlockState here = chunk.getBlockState(p.set(x, y, z));
						if (here.is(Blocks.END_STONE)) {
							BlockState to = paint(region, x, y, z, patch, airAbove);
							if (to != null) {
								chunk.setBlockState(p, to);
							}
							airAbove = false;
						} else {
							airAbove = here.isAir();
						}
					}
				}
			}
		}
	}

	/** What the ground turns into, or null if it stays end stone. Every land keeps bare spots, which gateways need to find a place to land. */
	private BlockState paint(Region region, int x, int y, int z, double patch, boolean top) {
		return switch (region) {
			case CHORUS_WILDS -> top && patch < 0.42 ? EndBlocks.CHORUS_MOSS.defaultBlockState() : null;
			case STARLIT_MEADOWS -> top && patch < 0.5 ? EndBlocks.STARLIT_TURF.defaultBlockState() : null;
			case AMBER_GROVE -> top && patch < 0.45 ? EndBlocks.AMBER_TURF.defaultBlockState() : null;
			case DRIFTING_ISLES -> top && patch < 0.38 ? (patch < -0.12 ? EndBlocks.CHORUS_MOSS : EndBlocks.STARLIT_TURF).defaultBlockState() : null;
			case CRYSTAL_CRAGS -> {
				// Dark layers that lie at a slant through the rock.
				double layer = (y + 0.35 * x - 0.2 * z + 9 * land.noise(93, x / 40.0, y / 40.0, z / 40.0)) / 19;
				yield layer - Math.floor(layer) < 0.42 ? EndBlocks.VOIDSTONE.defaultBlockState() : null;
			}
			case DRAGON_SPIRES -> land.noise(94, x / 26.0, y / 20.0, z / 26.0) + (y - 74) / 40.0 > (top ? 0.05 : -0.25) ? EndBlocks.VOIDSTONE.defaultBlockState() : null;
			case HIGHLANDS -> null;
		};
	}

	// ---------------------------------------------------------------- what grows

	public static boolean plants(WorldGenLevel level, EndLand land, RandomSource random, BlockPos origin) {
		if (middle(origin)) {
			return false;
		}
		new EndGarden(level, land, random, origin).plants();
		return true;
	}

	private void plants() {
		built = EndPlaces.near(level, new ChunkPos(SectionPos.blockToSectionCoord(x0), SectionPos.blockToSectionCoord(z0)));
		Region region = land.region(x0 + 8, z0 + 8);
		switch (region) {
			case CHORUS_WILDS -> {
				trees(random.nextInt(3) == 0 ? 2 : 1, this::duskwood);
				times(1 + random.nextInt(2), 1, () -> {
					BlockPos at = spot();
					if (at != null) {
						// Chorus plants only stand on what the game calls their ground, which includes our moss.
						ChorusFlowerBlock.generatePlant(level, at, random, 8);
					}
				});
				tufts(9, EndBlocks.DUSK_SPROUTS, 18);
				tufts(2, EndBlocks.GLOWCAP, 7);
				times(1, 12, this::vent);
			}
			case STARLIT_MEADOWS -> {
				tufts(12, EndBlocks.STARLIT_GRASS, 24);
				tufts(land.noise(95, x0 / 60.0, 0, z0 / 60.0) > 0.1 ? 5 : 1, EndBlocks.STARBLOOM, 14);
				times(1, 9, () -> spike(EndBlocks.AZURE_CRYSTAL, EndBlocks.AZURE_CRYSTAL_CLUSTER, 3 + random.nextInt(3)));
				if (random.nextInt(14) == 0) {
					trees(1, this::duskwood);
				}
				times(1, 14, this::vent);
			}
			case CRYSTAL_CRAGS -> {
				boolean rose = land.noise(96, x0 / 90.0, 0, z0 / 90.0) > 0.05;
				Block block = rose ? EndBlocks.ROSE_CRYSTAL : EndBlocks.AZURE_CRYSTAL, cluster = rose ? EndBlocks.ROSE_CRYSTAL_CLUSTER : EndBlocks.AZURE_CRYSTAL_CLUSTER;
				times(1, 2, () -> spike(block, cluster, 5 + random.nextInt(10)));
				times(1 + random.nextInt(2), 1, () -> spike(block, cluster, 2 + random.nextInt(3)));
				clusters(90, cluster);
				times(1, 9, this::vent);
			}
			case DRAGON_SPIRES -> {
				times(1, 4, () -> spike(EndBlocks.VOIDSTONE, EndBlocks.ROSE_CRYSTAL_CLUSTER, 4 + random.nextInt(6)));
				clusters(14, EndBlocks.ROSE_CRYSTAL_CLUSTER);
				tufts(2, EndBlocks.GLOWCAP, 5);
				times(1, 5, this::vent);
				if (random.nextInt(7) == 0) {
					trees(1, this::deadwood);
				}
			}
			case AMBER_GROVE -> {
				trees(2 + random.nextInt(2), this::amberwood);
				tufts(9, EndBlocks.AMBER_FERN, 18);
				tufts(1, EndBlocks.GLOWCAP, 5);
				times(1, 16, this::vent);
				if (random.nextInt(75) == 0) {
					trees(1, this::elder);
				}
			}
			case DRIFTING_ISLES -> {
				if (random.nextInt(3) == 0) {
					trees(1, this::duskwood);
				}
				tufts(5, EndBlocks.STARLIT_GRASS, 14);
				tufts(1, EndBlocks.STARBLOOM, 8);
				vines(26);
				times(1, 2, this::vent);
				clusters(6, EndBlocks.AZURE_CRYSTAL_CLUSTER);
			}
			case HIGHLANDS -> {
			}
		}
	}

	private void times(int count, int oneIn, Runnable what) {
		for (int i = 0; i < count; i++) {
			if (random.nextInt(oneIn) == 0) {
				what.run();
			}
		}
	}

	private int top(int x, int z) {
		return level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
	}

	private boolean isGround(BlockPos below) {
		return level.getBlockState(below).is(EndBlocks.GROUND);
	}

	/** The air above a random spot of open ground in this chunk, or null. */
	private BlockPos spot() {
		int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
		for (BoundingBox box : built) {
			if (x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) {
				return null;
			}
		}
		BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
		return at.getY() > level.getMinY() + 8 && isGround(at.below()) ? at : null;
	}

	private interface Tree {
		void grow(BlockPos foot);
	}

	private void trees(int count, Tree tree) {
		for (int i = 0; i < count; i++) {
			for (int tries = 0; tries < 6; tries++) {
				BlockPos at = spot();
				// Ground on all sides, so that no tree hangs over an edge.
				if (at != null && Math.abs(top(at.getX() + 2, at.getZ()) - at.getY()) < 4 && Math.abs(top(at.getX() - 2, at.getZ()) - at.getY()) < 4
						&& Math.abs(top(at.getX(), at.getZ() + 2) - at.getY()) < 4 && Math.abs(top(at.getX(), at.getZ() - 2) - at.getY()) < 4) {
					tree.grow(at);
					break;
				}
			}
		}
	}

	private void tufts(int count, Block plant, int size) {
		BlockState state = plant.defaultBlockState();
		for (int i = 0; i < count; i++) {
			BlockPos middle = spot();
			if (middle == null) {
				continue;
			}
			for (int k = 0; k < size; k++) {
				BlockPos at = middle.offset(random.nextInt(4) - random.nextInt(4), random.nextInt(3) - 1, random.nextInt(4) - random.nextInt(4));
				if (level.isEmptyBlock(at) && isGround(at.below())) {
					level.setBlock(at, state, Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	private void vent() {
		BlockPos at = spot();
		if (at != null && level.isEmptyBlock(at)) {
			for (int i = 0; i < 9; i++) {
				BlockPos rim = at.offset(i % 3 - 1, -1, i / 3 - 1);
				if (isGround(rim)) {
					level.setBlock(rim, i == 4 ? EndBlocks.GALE_VENT.defaultBlockState() : STONE, Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	/** Lumen vines on the undersides of the islands. */
	private void vines(int count) {
		for (int i = 0; i < count; i++) {
			int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 24, z);
			int from = 24 + random.nextInt(130);
			for (int y = from; y < Math.min(from + 60, 200); y++) {
				if (!level.isEmptyBlock(p.setY(y))) {
					// Only where it came up from below, out of the open.
					if (y > from + 3 && isGround(p)) {
						int length = 2 + random.nextInt(9);
						for (int k = 1; k <= length && level.isEmptyBlock(p.setY(y - k)); k++) {
							level.setBlock(p, EndBlocks.LUMEN_VINES.defaultBlockState().setValue(LumenVinesBlock.RIPE, random.nextInt(6) == 0), Block.UPDATE_CLIENTS);
						}
					}
					break;
				}
			}
		}
	}

	/** Clusters on floors, walls and ceilings, also inside the rock where it is hollow. */
	private void clusters(int tries, Block cluster) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int i = 0; i < tries; i++) {
			p.set(x0 + random.nextInt(16), 30 + random.nextInt(120), z0 + random.nextInt(16));
			if (level.isEmptyBlock(p)) {
				Direction side = Direction.getRandom(random);
				BlockPos wall = p.relative(side);
				if (isGround(wall)) {
					level.setBlock(p, cluster.defaultBlockState().setValue(AmethystClusterBlock.FACING, side.getOpposite()), Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	/** A leaning spike that ends in a point, with clusters around its foot. */
	private void spike(Block block, Block cluster, int height) {
		BlockPos foot = spot();
		if (foot == null) {
			return;
		}
		double leanX = (random.nextDouble() - 0.5) * 0.9, leanZ = (random.nextDouble() - 0.5) * 0.9, wide = 0.6 + height * 0.13;
		for (int y = -2; y <= height; y++) {
			double t = Math.max(0, (double) y / height), r = wide * (1 - t) + 0.25, cx = leanX * y, cz = leanZ * y;
			int reach = (int) Math.ceil(r);
			for (int dx = -reach; dx <= reach; dx++) {
				for (int dz = -reach; dz <= reach; dz++) {
					if (Math.abs(dx) * 0.9 + Math.abs(dz) * 0.7 <= r * 1.15) {
						BlockPos at = foot.offset((int) Math.round(cx) + dx, y, (int) Math.round(cz) + dz);
						if (level.getBlockState(at).canBeReplaced()) {
							level.setBlock(at, block.defaultBlockState(), Block.UPDATE_CLIENTS);
						}
					}
				}
			}
		}
		int around = (int) wide + 3;
		for (int i = 0; i < 8 + height; i++) {
			BlockPos at = foot.offset(random.nextInt(2 * around + 1) - around, random.nextInt(4) - 1, random.nextInt(2 * around + 1) - around);
			if (level.isEmptyBlock(at) && (isGround(at.below()) || level.getBlockState(at.below()).is(block))) {
				level.setBlock(at, cluster.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
	}

	// ---------------------------------------------------------------- trees

	/** A winding dark trunk under wide, flat crowns whose rims hang down. */
	private void duskwood(BlockPos foot) {
		EndPlant tree = new EndPlant();
		Block log = EndBlocks.DUSKWOOD.log;
		int height = 8 + random.nextInt(9);
		double x = foot.getX() + 0.5, z = foot.getZ() + 0.5, y = foot.getY() - 1, turn = random.nextDouble() * Math.PI * 2, bend = 0.25 + 0.25 * random.nextDouble();
		int branches = 1 + random.nextInt(3), next = height / 2;
		for (int i = 0; i <= height; i++) {
			double nx = x + Math.cos(turn) * bend, nz = z + Math.sin(turn) * bend;
			tree.branch(x, y, z, nx, y + 1, nz, log);
			if (height > 12 && i < 4) {
				tree.branch(x + 1, y, z, x + 1, y + 1, z, log);
				tree.branch(x, y, z + 1, x, y + 1, z + 1, log);
			}
			x = nx;
			z = nz;
			y++;
			turn += (random.nextDouble() - 0.5) * 1.1;
			if (i >= next && branches > 0 && i < height - 1) {
				branches--;
				next = i + 2;
				double a = random.nextDouble() * Math.PI * 2, reach = 2.5 + 2 * random.nextDouble();
				double bx = x + Math.cos(a) * reach, bz = z + Math.sin(a) * reach, by = y + 1.5;
				tree.branch(x, y, z, bx, by, bz, log);
				crown(tree, bx, by, bz, 2.4 + random.nextDouble());
			}
		}
		crown(tree, x, y, z, 3.4 + height * 0.1 + random.nextDouble() * 0.8);
		for (int i = 0; i < 3; i++) {
			double a = i * 2.1 + turn;
			tree.branch(foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5, foot.getX() + 0.5 + Math.cos(a) * 1.8, foot.getY() - 0.8, foot.getZ() + 0.5 + Math.sin(a) * 1.8, log);
		}
		tree.place(level);
	}

	private void crown(EndPlant tree, double x, double y, double z, double r) {
		BlockState leaf = EndBlocks.DUSKWOOD.leaves.defaultBlockState();
		int reach = (int) Math.ceil(r);
		BlockPos middle = BlockPos.containing(x, y, z);
		// Spokes inside the crown keep its rim alive.
		for (int i = 0; i < 4; i++) {
			double a = i * Math.PI / 2 + 0.4;
			tree.branch(x, y, z, x + Math.cos(a) * r * 0.55, y, z + Math.sin(a) * r * 0.55, EndBlocks.DUSKWOOD.log);
		}
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				double d = Math.hypot(dx, dz) + 0.5 * random.nextDouble();
				if (d > r + 0.3) {
					continue;
				}
				tree.leaf(middle.offset(dx, d < r * 0.75 ? 1 : 0, dz), leaf);
				if (d < r * 0.45) {
					tree.leaf(middle.offset(dx, 2, dz), leaf);
				}
				if (d >= r * 0.6) {
					int hang = d > r - 1 ? random.nextInt(4) : 1;
					for (int k = 0; k <= hang; k++) {
						tree.leaf(middle.offset(dx, -k, dz), leaf);
					}
				}
			}
		}
	}

	/** A pale trunk with round golden crowns. */
	private void amberwood(BlockPos foot) {
		EndPlant tree = new EndPlant();
		Block log = EndBlocks.AMBERWOOD.log;
		int height = 7 + random.nextInt(8);
		double x = foot.getX() + 0.5, y = foot.getY(), z = foot.getZ() + 0.5;
		double tx = x + (random.nextDouble() - 0.5) * 3, tz = z + (random.nextDouble() - 0.5) * 3;
		tree.branch(x, y - 1, z, tx, y + height, tz, log);
		ball(tree, tx, y + height + 0.5, tz, 2.8 + random.nextDouble());
		int branches = 2 + random.nextInt(3);
		double turn = random.nextDouble() * Math.PI * 2;
		for (int i = 0; i < branches; i++) {
			double t = 0.5 + 0.4 * i / branches, a = turn + i * 2.4, reach = 2.6 + 1.6 * random.nextDouble();
			double bx = x + (tx - x) * t, by = y + height * t, bz = z + (tz - z) * t;
			double ex = bx + Math.cos(a) * reach, ey = by + 1.5 + random.nextDouble() * 1.5, ez = bz + Math.sin(a) * reach;
			tree.branch(bx, by, bz, ex, ey, ez, log);
			ball(tree, ex, ey + 0.5, ez, 1.9 + random.nextDouble());
		}
		tree.place(level);
	}

	private void ball(EndPlant tree, double x, double y, double z, double r) {
		BlockState leaf = EndBlocks.AMBERWOOD.leaves.defaultBlockState();
		int reach = (int) Math.ceil(r);
		BlockPos middle = BlockPos.containing(x, y, z);
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				for (int dy = -reach; dy <= reach; dy++) {
					if (Math.sqrt(dx * dx + dz * dz + dy * dy * 1.9) + 0.6 * random.nextDouble() < r + 0.2) {
						tree.leaf(middle.offset(dx, dy, dz), leaf);
					}
				}
			}
		}
	}

	/** One of the oldest trees of the grove. Amber runs out of its trunk, and only out of these. */
	private void elder(BlockPos foot) {
		EndPlant tree = new EndPlant();
		Block log = EndBlocks.AMBERWOOD.log;
		int height = 19 + random.nextInt(5), weeping = 1 + random.nextInt(2);
		double x = foot.getX() + 0.5, y = foot.getY(), z = foot.getZ() + 0.5, turn = random.nextDouble() * Math.PI * 2;
		for (int i = -2; i <= height; i++) {
			double r = 2.3 * (1 - 0.6 * i / height) + (i < 3 ? 0.4 * (3 - i) : 0);
			for (int dx = -4; dx <= 4; dx++) {
				for (int dz = -4; dz <= 4; dz++) {
					if (Math.hypot(dx, dz) <= r) {
						tree.log(x + dx, y + i, z + dz, log.defaultBlockState());
					}
				}
			}
		}
		for (int i = 0; i < 7; i++) {
			double a = turn + i * 2.4, t = 0.5 + 0.07 * i, reach = 7 - 0.6 * i;
			double by = y + height * t, ex = x + Math.cos(a) * reach, ey = by + 2.5, ez = z + Math.sin(a) * reach;
			tree.branch(x, by, z, ex, ey, ez, log);
			ball(tree, ex, ey + 1, ez, 3.4);
			ball(tree, x + (ex - x) * 0.6, ey + 1, z + (ez - z) * 0.6, 2.6);
		}
		ball(tree, x, y + height + 1, z, 4.2);
		for (int i = 0; i < 6; i++) {
			double a = turn + i * 1.05;
			tree.branch(x, y + 1, z, x + Math.cos(a) * 4.5, y - 1.5, z + Math.sin(a) * 4.5, log);
		}
		for (int i = 0; i < weeping; i++) {
			// In the bark at eye height, where one finds it when walking around the trunk.
			double a = turn + 1 + i * 2.6;
			int at = 2 + random.nextInt(3);
			double r = 2.3 * (1 - 0.6 * at / height) - 0.2;
			tree.log(x + Math.cos(a) * r, y + at, z + Math.sin(a) * r, EndBlocks.WEEPING_AMBERWOOD_LOG.defaultBlockState());
		}
		tree.place(level);
	}

	/** What the wind of the spires has left of a tree. */
	private void deadwood(BlockPos foot) {
		EndPlant tree = new EndPlant();
		Block log = EndBlocks.DUSKWOOD.log;
		int height = 5 + random.nextInt(5);
		double x = foot.getX() + 0.5, y = foot.getY(), z = foot.getZ() + 0.5, a = random.nextDouble() * Math.PI * 2;
		double tx = x + Math.cos(a) * 2, tz = z + Math.sin(a) * 2;
		tree.branch(x, y - 1, z, tx, y + height, tz, log);
		tree.branch((x + tx) / 2, y + height * 0.5, (z + tz) / 2, x + Math.cos(a + 2) * 3, y + height * 0.8, z + Math.sin(a + 2) * 3, log);
		tree.branch(x + (tx - x) * 0.75, y + height * 0.75, z + (tz - z) * 0.75, x + Math.cos(a - 1.6) * 3, y + height * 0.95, z + Math.sin(a - 1.6) * 3, log);
		tree.place(level);
	}
}
