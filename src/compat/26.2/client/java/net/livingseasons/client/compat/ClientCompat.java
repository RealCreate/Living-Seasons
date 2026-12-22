package net.livingseasons.client.compat;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.deeds.Leaderboard;
import net.livingseasons.client.hud.TemperatureHud;

/** Client-side things that differ between Minecraft versions. Every folder under src/compat has its own copy. */
public final class ClientCompat {
	private ClientCompat() {
	}

	/** Puts the thermometer next to the hotbar. */
	public static void registerTemperatureHud() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("temperature"), (graphics, delta) -> TemperatureHud.extract(graphics));
	}

	/** Hangs the leaderboard at the side of the screen. */
	public static void registerLeaderboard() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("leaderboard"), (graphics, delta) -> Leaderboard.extract(graphics));
	}

	/** Opening and reading the current screen moved from Minecraft to Gui in 26.2. */
	public static void setScreen(net.minecraft.client.Minecraft mc, net.minecraft.client.gui.screens.@org.jspecify.annotations.Nullable Screen screen) {
		mc.gui.setScreen(screen);
	}

	public static net.minecraft.client.gui.screens.@org.jspecify.annotations.Nullable Screen screen(net.minecraft.client.Minecraft mc) {
		return mc.gui.screen();
	}

	/** Draws part of a texture at its own size. The pipeline argument has changed type twice. */
	public static void blit(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.resources.Identifier texture, int x, int y, int u, int v, int w, int h, int textureW, int textureH) {
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, w, h, textureW, textureH);
	}
}
