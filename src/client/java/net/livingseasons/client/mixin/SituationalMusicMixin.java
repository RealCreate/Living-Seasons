package net.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.client.music.Band;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.Music;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public class SituationalMusicMixin {
	@ModifyReturnValue(method = "getSituationalMusic", at = @At("RETURN"))
	private @Nullable Music livingseasons$ourMusic(@Nullable Music music) {
		return Band.choose((Minecraft) (Object) this, music);
	}

	@ModifyReturnValue(method = "getMusicVolume", at = @At("RETURN"))
	private float livingseasons$fade(float volume) {
		return Band.volume((Minecraft) (Object) this, volume);
	}
}
