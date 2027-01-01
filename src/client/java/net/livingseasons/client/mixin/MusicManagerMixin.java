package net.livingseasons.client.mixin;

import net.livingseasons.client.music.Band;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.Music;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MusicManager.class)
public class MusicManagerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "startPlaying", at = @At("HEAD"))
	private void livingseasons$begins(Music music, CallbackInfo ci) {
		Band.begins(minecraft, music);
	}
}
