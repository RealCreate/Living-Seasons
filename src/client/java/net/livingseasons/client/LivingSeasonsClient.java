package net.livingseasons.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorResolverRegistry;
import net.livingseasons.net.SeasonSyncPayload;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.hud.TemperatureHud;
import net.livingseasons.net.BodyTemperaturePayload;

public class LivingSeasonsClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ColorResolverRegistry.register(SeasonalColors.CLIMATE_RESOLVER);
		ClientPlayNetworking.registerGlobalReceiver(SeasonSyncPayload.TYPE, (payload, context) -> ClientSeasons.onSync(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientSeasons.onDisconnect());
		ClientTickEvents.END_CLIENT_TICK.register(ClientSeasons::tick);
		ClientTickEvents.END_CLIENT_TICK.register(ClientWeather::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientWeather.reset());
		ClientPlayNetworking.registerGlobalReceiver(BodyTemperaturePayload.TYPE, (payload, context) -> TemperatureHud.onSync(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TemperatureHud.reset());
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("temperature"), TemperatureHud::extract);
	}
}
