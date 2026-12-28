package net.livingseasons.client.mixin;

import net.livingseasons.client.deeds.DeedsScreen;
import net.livingseasons.config.SeasonsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The trophy hall wherever the game opens its own advancements screen: the L key and the button in the pause menu.
 * setScreen is in Minecraft on 26.1 and in Gui since 26.2, so one of the two never matches. DeedsTest checks that the other does.
 */
@Mixin({Minecraft.class, Gui.class})
public abstract class OpenChronicleMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, require = 0)
	private @Nullable Screen livingseasons$openChronicle(@Nullable Screen screen) {
		// Only the game's own screen. One that another mod put in its place is a choice of the player.
		return screen != null && screen.getClass() == AdvancementsScreen.class && SeasonsConfig.INSTANCE.advancementStyle
			? new DeedsScreen(((AdvancementsScreenAccessor) screen).livingseasons$lastScreen()) : screen;
	}
}
