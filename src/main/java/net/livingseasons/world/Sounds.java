package net.livingseasons.world;

import net.livingseasons.compat.Compat;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

final class Sounds {
	private Sounds() {
	}

	/** The snow block breaking sound: used for roof collapses, snow slides and avalanches. */
	static void snow(ServerLevel level, BlockPos pos, float volume, float pitch) {
		Compat.playSnowBreak(level, pos, volume, pitch);
	}
}
