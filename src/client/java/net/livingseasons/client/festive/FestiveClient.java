package net.livingseasons.client.festive;

import net.livingseasons.festive.Festive;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.WritableRegistry;

/** The looks of wreaths and lights. */
public final class FestiveClient {
	private FestiveClient() {
	}

	@SuppressWarnings("unchecked")
	public static void init() {
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, Festive.WREATH, WreathRenderer::new);
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, Festive.LIGHTS, LightStringRenderer::new);
	}
}
