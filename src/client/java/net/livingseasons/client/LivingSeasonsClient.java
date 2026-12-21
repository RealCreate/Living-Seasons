package net.livingseasons.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorResolverRegistry;
import net.livingseasons.net.SeasonSyncPayload;

public class LivingSeasonsClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ColorResolverRegistry.register(SeasonalColors.CLIMATE_RESOLVER);
		ClientPlayNetworking.registerGlobalReceiver(SeasonSyncPayload.TYPE, (payload, context) -> ClientSeasons.onSync(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientSeasons.onDisconnect());
		ClientTickEvents.END_CLIENT_TICK.register(ClientSeasons::tick);
		RankTooltips.init();
	}
}
