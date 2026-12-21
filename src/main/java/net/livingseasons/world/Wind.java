package net.livingseasons.world;

import net.minecraft.tags.BlockTags;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Wind helpers: which way is downwind, and is a spot sheltered from the wind. */
public final class Wind {
	private Wind() {
	}

	/** Downwind step along X, as -1, 0 or 1. */
	public static int dx() {
		float x = SeasonClock.windX();
		return Math.abs(x) < 0.38f ? 0 : (x > 0 ? 1 : -1);
	}

	public static int dz() {
		float z = SeasonClock.windZ();
		return Math.abs(z) < 0.38f ? 0 : (z > 0 ? 1 : -1);
	}

	public static int height(ServerLevel level, int x, int z, Heightmap.Types type) {
		return level.getHeight(type, x, z);
	}

	/**
	 * A column is sheltered if something at least 2 blocks taller stands upwind within 5 blocks:
	 * a wall, a house, a hill. Snow and leaves settle there instead of blowing away.
	 */
	public static boolean isSheltered(ServerLevel level, int x, int z, int surfaceY, Heightmap.Types type) {
		int ux = -dx();
		int uz = -dz();
		if (ux == 0 && uz == 0) {
			return true;
		}
		for (int i = 1; i <= 5; i++) {
			int h = height(level, x + ux * i, z + uz * i, type);
			// A lone tree trunk doesn't stop the wind, walls, houses and hills do.
			if (h >= surfaceY + 2 && !level.getBlockState(new BlockPos(x + ux * i, h - 1, z + uz * i)).is(BlockTags.LOGS)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Follow the wind from a spot until it reaches a sheltered column (the lee of a wall), or give up.
	 * Returns the x/z of the drift spot packed in a BlockPos (y unused), or null.
	 */
	public static BlockPos findDrift(ServerLevel level, int x, int z, int maxSteps, Heightmap.Types type) {
		int sx = dx();
		int sz = dz();
		if (sx == 0 && sz == 0) {
			return null;
		}
		int cx = x;
		int cz = z;
		for (int i = 0; i < maxSteps; i++) {
			cx += sx;
			cz += sz;
			int h = height(level, cx, cz, type);
			if (isSheltered(level, cx, cz, h, type)) {
				return new BlockPos(cx, h, cz);
			}
		}
		return null;
	}
}
