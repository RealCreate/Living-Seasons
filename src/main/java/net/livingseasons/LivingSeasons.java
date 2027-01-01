package net.livingseasons;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.livingseasons.net.BodyTemperaturePayload;
import net.livingseasons.survival.BodyTemperature;
import net.livingseasons.survival.TerrainEffects;
import net.livingseasons.life.SeasonalLife;
import net.livingseasons.life.Migration;
import net.livingseasons.life.SeasonalSpawns;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.net.SeasonSyncPayload;
import net.livingseasons.world.CatchUp;
import net.livingseasons.world.FloodRepair;
import net.livingseasons.world.Climate;
import net.minecraft.core.registries.Registries;
import net.livingseasons.world.MapSketches;
import net.livingseasons.world.SeasonServer;
import net.livingseasons.worldgen.LivingWorlds;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LivingSeasons implements ModInitializer {
	public static final String MOD_ID = "livingseasons";
	public static final Logger LOGGER = LoggerFactory.getLogger("Living Seasons");

	@Override
	public void onInitialize() {
		SeasonsConfig.load();
		ModBlocks.init();
		net.livingseasons.runes.Runestones.init();
		net.livingseasons.book.OpenBooks.init();
		net.livingseasons.carts.Carts.init();
		net.livingseasons.ships.Ships.init();
		net.livingseasons.end.TheEnd.init();
		net.livingseasons.dragon.Dragons.init();
		SeasonServer.init();
		MapSketches.init();
		net.livingseasons.skills.Skills.init();
		net.livingseasons.paths.Paths.init();
		net.livingseasons.chat.NameColors.init();
		// After Skills, whose perks double what a mob drops: that is for its usual drops only.
		net.livingseasons.danger.DangerZones.init();
		// Last, so that nothing above doubles the runes that a mob drops.
		net.livingseasons.carving.Carving.init();
		net.livingseasons.dragonarmor.DragonArmor.init();
		net.livingseasons.bosses.Bosses.init();
		net.livingseasons.halls.Halls.init();
		net.livingseasons.backpack.Backpacks.init();
		// Before LivingWorlds, which forgets the picked world settings once a world has started.
		VillageRoads.init();
		LivingWorlds.init();
		net.livingseasons.deeds.Deeds.init();
		net.livingseasons.villagers.Villages.init();
		net.livingseasons.people.People.init();
		net.livingseasons.work.Work.init();
		net.livingseasons.festive.Festive.init();
		net.livingseasons.wild.WildAnimals.init();
		net.livingseasons.storage.Vaults.init();
		net.livingseasons.dragonfight.DragonFights.init();
		net.livingseasons.caravans.Caravans.init();
		net.livingseasons.band.Bands.init();
		net.livingseasons.story.Stories.init();
		net.livingseasons.challenges.Challenges.init();
		net.livingseasons.story.Lore.init();
		net.livingseasons.warband.Warbands.init();
		net.livingseasons.robbers.RobberCamps.init();
		net.livingseasons.wishes.VillageDragons.init();

		net.livingseasons.music.Songs.init();
		net.livingseasons.voice.Voices.init();
		net.livingseasons.bars.Helpers.init();
		net.livingseasons.together.Owed.init();
		net.livingseasons.together.Seats.init();
		net.livingseasons.together.ServerRules.init();

		PayloadTypeRegistry.clientboundPlay().register(SeasonSyncPayload.TYPE, SeasonSyncPayload.CODEC);
		BodyTemperature.init();
		PayloadTypeRegistry.clientboundPlay().register(BodyTemperaturePayload.TYPE, BodyTemperaturePayload.CODEC);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				BodyTemperature.tick(player.level(), player);
				TerrainEffects.tick(player.level(), player);
			}
		});

		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.dimension() == Level.OVERWORLD) {
				SeasonServer.tickOverworld(level);
				Migration.tick(level);
				SeasonalSpawns.tick(level);
			}
			SeasonServer.tickLevel(level);
		});
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
			CatchUp.onChunkLoad(level, chunk);
			FloodRepair.onChunkLoad(level, chunk, generated);
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sender.sendPacket(SeasonServer.payload()));
		// Before any chunk loads, and again whenever biome tags change.
		ServerLifecycleEvents.SERVER_STARTING.register(server -> Climate.assignZones(server.registryAccess()));
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
			if (!client) {
				registries.lookup(Registries.BIOME).ifPresent(biomes -> Climate.assignZones(biomes));
				Climate.clearRivers(false);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			SeasonServer.onServerStopped();
			BodyTemperature.clear();
		});
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
				SeasonalLife.onBlockBroken(serverLevel, pos, state);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
				SeasonalLife.onAnimalDeath(serverLevel, entity);
			}
		});
		ServerEntityEvents.ENTITY_LOAD.register(SeasonalSpawns::onEntityLoad);
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> SeasonCommands.register(dispatcher));

		LOGGER.info("Living Seasons loaded: {} days per season", SeasonsConfig.INSTANCE.daysPerSeason);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
