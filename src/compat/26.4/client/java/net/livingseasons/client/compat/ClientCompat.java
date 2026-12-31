package net.livingseasons.client.compat;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.deeds.Leaderboard;
import net.livingseasons.client.hud.SeasonDial;
import net.livingseasons.client.hud.TemperatureHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Client-side things that differ between Minecraft versions. Every folder under src/compat has its own copy. */
public final class ClientCompat {
	private ClientCompat() {
	}

	/** Puts the thermometer next to the hotbar. */
	public static void registerTemperatureHud() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("temperature"), TemperatureHud::extract);
	}

	/** What the voice of the story says. */
	public static void registerSubtitles() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, LivingSeasons.id("subtitles"), net.livingseasons.client.voice.Narrator::extract);
	}

	/** Hangs the leaderboard at the side of the screen. */
	public static void registerLeaderboard() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("leaderboard"), Leaderboard::extract);
	}

	/** Holds up the parchment of a mount that turned you away. */
	public static void registerMountCard() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("mount_card"), net.livingseasons.client.skills.MountCard::extract);
	}

	/** Slides in the parchment of a village. */
	public static void registerVillageCard() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("village_card"), net.livingseasons.client.villagers.VillageCard::extract);
	}

	/** Shows the wingbeats left under the crosshair. */
	public static void registerWingbeats() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, LivingSeasons.id("wingbeats"), net.livingseasons.client.dragonarmor.WingHud::extract);
	}

	/** Hangs the season dial at the top of the screen and moves the boss bars below it. */
	public static void registerSeasonDial() {
		HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, bars -> new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				bars.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor g) {
				SeasonDial.advance();
				g.pose().pushMatrix();
				g.pose().translate(0f, SeasonDial.height());
				bars.extractRenderState(g);
				g.pose().popMatrix();
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, LivingSeasons.id("season_dial"), SeasonDial::extract);
	}

	/** Opening and reading the current screen moved from Minecraft to Gui in 26.2. */
	public static void setScreen(net.minecraft.client.Minecraft mc, net.minecraft.client.gui.screens.@org.jspecify.annotations.Nullable Screen screen) {
		mc.gui.setScreen(screen);
	}

	public static net.minecraft.client.gui.screens.@org.jspecify.annotations.Nullable Screen screen(net.minecraft.client.Minecraft mc) {
		return mc.gui.screen();
	}

	/** Draws part of a texture at its own size. The pipeline argument has changed type twice. */
	public static void blit(GuiGraphicsExtractor g, net.minecraft.resources.Identifier texture, int x, int y, int u, int v, int w, int h, int textureW, int textureH) {
		g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, texture, x, y, u, v, w, h, textureW, textureH);
	}

	/** The same, washed with a color. */
	public static void blit(GuiGraphicsExtractor g, net.minecraft.resources.Identifier texture, int x, int y, int u, int v, int w, int h, int textureW, int textureH, int color) {
		g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, texture, x, y, u, v, w, h, textureW, textureH, color);
	}
}
