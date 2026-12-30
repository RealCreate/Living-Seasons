package net.livingseasons.client.ships;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.livingseasons.ships.Ships;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.core.WritableRegistry;

/** The looks of ships, their book and their keys. */
public final class ShipsClient {
	private ShipsClient() {
	}

	@SuppressWarnings("unchecked")
	public static void init() {
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, Ships.SHIP, ShipRenderer::new);
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, Ships.CANNONBALL, ThrownItemRenderer::new);
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN, Ships.MENU, ShipScreen::new);
		ClientTickEvents.END_CLIENT_TICK.register(ShipTouch::tick);
	}
}
