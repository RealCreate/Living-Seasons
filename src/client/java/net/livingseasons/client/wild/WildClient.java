package net.livingseasons.client.wild;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.livingseasons.wild.WildAnimals;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.WritableRegistry;

/** The looks of the wild animals, and the birds in the trees that one only hears. */
public final class WildClient {
	private WildClient() {
	}

	@SuppressWarnings("unchecked")
	public static void init() {
		WildRenderer.init();
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, WildAnimals.STORK_NEST, StorkNestRenderer::new);
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> mc.getSoundManager().addListener((sound, events, range, silent) -> FarmLooks.heard(sound)));
		ClientTickEvents.END_CLIENT_TICK.register(Birdsong::tick);
	}
}
