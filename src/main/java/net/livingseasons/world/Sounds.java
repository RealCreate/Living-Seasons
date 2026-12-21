package net.livingseasons.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

final class Sounds {
	private Sounds() {
	}

	/** The snow block breaking sound: used for roof collapses, snow slides and avalanches. */
	static void snow(ServerLevel level, BlockPos pos, float volume, float pitch) {
		SoundEvents.SNOW.breakSound().ifPresent(sound -> level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, volume, pitch));
	}
}
