package net.livingseasons.client.compat;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.hud.TemperatureHud;

/** Client-side things that differ between Minecraft versions. Every folder under src/compat has its own copy. */
public final class ClientCompat {
	private ClientCompat() {
	}

	/** Puts the thermometer next to the hotbar. */
	public static void registerTemperatureHud() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("temperature"), (graphics, delta) -> TemperatureHud.extract(graphics));
	}

	/** Opening and reading the current screen moved from Minecraft to Gui in 26.2. */
	public static void setScreen(net.minecraft.client.Minecraft mc, net.minecraft.client.gui.screens.@org.jspecify.annotations.Nullable Screen screen) {
		mc.gui.setScreen(screen);
	}

	public static net.minecraft.client.gui.screens.@org.jspecify.annotations.Nullable Screen screen(net.minecraft.client.Minecraft mc) {
		return mc.gui.screen();
	}
}
