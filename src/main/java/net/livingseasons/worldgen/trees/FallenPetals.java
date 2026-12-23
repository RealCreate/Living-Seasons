package net.livingseasons.worldgen.trees;

import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/**
 * Pink petals on the grass under a cherry tree: thick around the trunk, thinner outwards, gone at the edge of the crown.
 * Every spot is decided by the tree's seed and its place alone. That way the world generator's own random numbers stay
 * the same, and a giant tree gets one ring although each chunk places its own part.
 */
final class FallenPetals {
	private static final int UPDATE = 19;

	private FallenPetals() {
	}

	/** @param box the only part that may be written, or null for all of it */
	static void scatter(WorldGenLevel level, BlockPos foot, GrownTree tree, TreeSpecies species, long seed, @Nullable BoundingBox box) {
		if (!WorldSettings.active().fallenPetals || !species.leaves.equals("cherry")) {
			return;
		}
		double trunk = trunk(tree);
		// Never further than the tree itself, so a feature stays inside the chunks it may write to. Small trees have room.
		int reach = tree.reach() < 10 ? tree.reach() + 1 : tree.reach();
		double phase = unit(seed, 0, 0) * 2 * Math.PI;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				int x = foot.getX() + dx, z = foot.getZ() + dz;
				if (box != null && (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ())) {
					continue;
				}
				// An uneven edge, not a circle.
				double angle = Math.atan2(dz, dx);
				double edge = reach * (0.9 + 0.07 * Math.sin(2 * angle + phase) + 0.03 * Math.sin(5 * angle - 2 * phase));
				double away = Math.max(0, Math.sqrt(dx * dx + dz * dz) - trunk) / Math.max(1, edge - trunk);
				if (away >= 1) {
					continue;
				}
				double thick = 1 - away;
				if (unit(seed, x, z) >= 0.9 * thick) {
					continue;
				}
				int amount = Math.clamp(1 + (int) (4 * thick * (0.5 + unit(seed + 1, x, z))), 1, 4);
				Direction facing = Direction.from2DDataValue((int) (4 * unit(seed + 2, x, z)));
				put(level, p, x, z, foot.getY(), Blocks.PINK_PETALS.defaultBlockState().setValue(FlowerBedBlock.AMOUNT, amount).setValue(FlowerBedBlock.FACING, facing));
			}
		}
	}

	/** Only on grass that lies open: not on roads, in water or on what a structure has built. */
	private static void put(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int footY, BlockState petals) {
		int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
		// A ledge far above or a valley far below the tree is not under it.
		if (Math.abs(y - footY) > 12 || !level.getBlockState(p.set(x, y - 1, z)).is(BlockTags.GRASS_BLOCKS)) {
			return;
		}
		BlockState there = level.getBlockState(p.set(x, y, z));
		if (there.isAir() || there.is(Blocks.SHORT_GRASS)) {
			level.setBlock(p, petals, UPDATE);
		}
	}

	/** How far the wood reaches from the middle just above the ground. */
	private static double trunk(GrownTree tree) {
		int most = 0;
		for (int i = 0; i < tree.positions.length && GrownTree.isWood(tree.kinds[i]); i++) {
			long k = tree.positions[i];
			if (GrownTree.y(k) == 1) {
				most = Math.max(most, GrownTree.x(k) * GrownTree.x(k) + GrownTree.z(k) * GrownTree.z(k));
			}
		}
		return Math.sqrt(most);
	}

	/** An even number from 0 to 1 for a place. */
	private static double unit(long seed, int x, int z) {
		long h = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
		h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
		h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
		return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
	}
}
