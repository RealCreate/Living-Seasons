package net.livingseasons.client;

import com.yungnickyoung.minecraft.travelerstitles.TravelersTitlesClient;
import net.livingseasons.client.bars.BossBars;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorResolverRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.net.RulesPayload;
import net.livingseasons.net.SeasonSyncPayload;
import net.livingseasons.together.ServerRules;
import net.livingseasons.world.Climate;
import net.minecraft.core.registries.Registries;

import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.deeds.Leaderboard;
import net.livingseasons.client.hud.SeasonDial;
import net.livingseasons.client.hud.TemperatureHud;
import net.livingseasons.deeds.StandingsPayload;
import net.livingseasons.net.BodyTemperaturePayload;

public class LivingSeasonsClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		SeasonalLeaves.init();
		ColorResolverRegistry.register(SeasonalColors.CLIMATE_RESOLVER);
		ClientPlayNetworking.registerGlobalReceiver(SeasonSyncPayload.TYPE, (payload, context) -> ClientSeasons.onSync(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientSeasons.onDisconnect());
		ClientPlayNetworking.registerGlobalReceiver(RulesPayload.TYPE, (payload, context) -> {
			// In one's own world both sides already share them.
			if (!context.client().hasSingleplayerServer()) {
				ServerRules.follow(payload.json());
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ServerRules::leave));
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
			if (client) {
				registries.lookup(Registries.BIOME).ifPresent(biomes -> Climate.assignZones(biomes));
				Climate.clearRivers(true);
			}
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> Climate.assignZones(handler.registryAccess()));
		ClientTickEvents.END_CLIENT_TICK.register(ClientSeasons::tick);
		ClientTickEvents.END_CLIENT_TICK.register(ClientWeather::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientWeather.reset());
		ClientPlayNetworking.registerGlobalReceiver(BodyTemperaturePayload.TYPE, (payload, context) -> TemperatureHud.onSync(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TemperatureHud.reset());
		ClientCompat.registerTemperatureHud();
		ClientPlayNetworking.registerGlobalReceiver(StandingsPayload.TYPE, (payload, context) -> Leaderboard.onSync(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> Leaderboard.reset());
		ClientCompat.registerLeaderboard();
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SeasonDial.reset());
		ClientCompat.registerSeasonDial();
		TravelersTitlesClient.TITLES.setUp(() -> SeasonsConfig.INSTANCE.placeTitles, () -> SeasonDial.height() + Math.max(0, BossBars.height() - 44));
		net.livingseasons.client.skills.SkillsClient.init();
		net.livingseasons.client.runes.RunesClient.init();
		net.livingseasons.client.storage.StorageClient.init();
		net.livingseasons.client.maps.MapStones.init();
		net.livingseasons.client.distant.DistantLand.init();
		net.livingseasons.client.carving.CarvingClient.init();
		net.livingseasons.client.carts.CartsClient.init();
		net.livingseasons.client.festive.FestiveClient.init();
		net.livingseasons.client.wild.WildClient.init();
		net.livingseasons.client.ships.ShipsClient.init();
		net.livingseasons.client.guards.GuardRenderer.init();
		net.livingseasons.client.dragonarmor.DragonArmorClient.init();
		net.livingseasons.client.backpack.PackClient.init();
		net.livingseasons.client.dragon.DragonsClient.init();
		net.livingseasons.client.danger.MarkLayer.init();
		net.livingseasons.client.villagers.VillagesClient.init();
		net.livingseasons.client.people.PeopleClient.init();
		net.livingseasons.client.end.EndClient.init();
		net.livingseasons.client.bosses.BossRenderer.init();
		net.livingseasons.client.halls.HallRenderers.init();
		net.livingseasons.client.band.BandClient.init();
		net.livingseasons.client.music.Band.init();
		net.livingseasons.client.voice.Narrator.init();
		ClientCompat.registerSubtitles();
		BossBars.init();
		net.livingseasons.client.chat.NameColorPicker.init();
	}
}
