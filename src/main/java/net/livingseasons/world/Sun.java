package net.livingseasons.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/** Is a spot in direct sunlight right now? Traces a short ray toward the sun. */
public final class Sun {
	private Sun() {
	}

	/** Sun elevation angle in radians: 0 at sunrise (east), PI/2 at noon, PI at sunset (west). */
	private static float sunAngle(ServerLevel level) {
		long t = Math.floorMod(level.getOverworldClockTime(), 24000L);
		return (float) (t / 24000.0 * Math.PI * 2.0);
	}

	public static boolean isDay(ServerLevel level) {
		return Mth.sin(sunAngle(level)) > 0.08f;
	}

	public static boolean isSunlit(ServerLevel level, BlockPos pos) {
		float a = sunAngle(level);
		float dy = Mth.sin(a);
		if (dy <= 0.08f) {
			return false;
		}
		float dx = Mth.cos(a);
		double x = pos.getX() + 0.5;
		double y = pos.getY() + 0.6;
		double z = pos.getZ() + 0.5;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int maxY = level.getMaxY();
		for (int i = 0; i < 48; i++) {
			x += dx * 0.75;
			y += dy * 0.75;
			if (y > maxY) {
				return true;
			}
			p.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
			if (p.equals(pos)) {
				continue;
			}
			BlockState s = level.getBlockState(p);
			if (!s.isAir() && (s.canOcclude() || s.is(net.minecraft.tags.BlockTags.LEAVES))) {
				return false;
			}
		}
		return true;
	}
}
