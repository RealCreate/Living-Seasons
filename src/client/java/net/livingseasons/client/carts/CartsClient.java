package net.livingseasons.client.carts;

import net.livingseasons.carts.Carts;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.WritableRegistry;

/** The looks of carts and their book. */
public final class CartsClient {
	private CartsClient() {
	}

	@SuppressWarnings("unchecked")
	public static void init() {
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, Carts.CART, CartRenderer::new);
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, Carts.CAGE, CageRenderer::new);
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN, Carts.MENU, CartScreen::new);
	}
}
