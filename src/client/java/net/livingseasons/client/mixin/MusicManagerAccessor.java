package net.livingseasons.client.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MusicManager.class)
public interface MusicManagerAccessor {
	@Accessor("currentMusic")
	@Nullable SoundInstance livingseasons$current();

	@Accessor("currentGain")
	void livingseasons$gain(float gain);

	@Accessor("nextSongDelay")
	int livingseasons$pause();
}
