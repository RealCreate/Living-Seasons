package net.livingseasons.client.maps;

import net.livingseasons.client.SeasonalColors;
import net.livingseasons.client.SeasonalLeaves;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The seasons on the maps of other mods. Those maps draw a block as the average of its own texture times its tint,
 * and know nothing of the bare branches and the gray leaf textures that we draw instead (see {@link SeasonalLeaves}).
 */
public final class MapColors {
	/** Bare branches, with the ground between them. */
	private static final int BARE = 0xFF7D6A54;
	/** The maps are drawn again this many times a year. */
	private static final int STEPS = 32;

	private MapColors() {
	}

	public static boolean isLeaves(BlockState state) {
		return state.getBlock() instanceof LeavesBlock;
	}

	/** The color of leaves on a map right now. {@code normal} is what the map would draw. */
	public static int leaves(BlockState state, BlockAndTintGetter level, BlockPos pos, int normal) {
		if (SeasonalColors.isBare(state, level, pos)) {
			return ARGB.color(ARGB.alpha(normal), BARE);
		}
		SeasonalLeaves.Look look = SeasonalColors.seasonalLook(state, level, pos);
		if (look == null) {
			return normal;
		}
		int tint = SeasonalColors.leaves(state, level, pos, look.tintFor(normal));
		float bright = look.brightness();
		return ARGB.color(ARGB.alpha(normal), Math.round(ARGB.red(tint) * bright), Math.round(ARGB.green(tint) * bright), Math.round(ARGB.blue(tint) * bright));
	}

	/** Changes each time the colors on a map have changed enough to draw it again. */
	public static int step() {
		return SeasonClock.isActive() ? 1 + (int) (SeasonClock.phase() * STEPS) : 0;
	}
}
