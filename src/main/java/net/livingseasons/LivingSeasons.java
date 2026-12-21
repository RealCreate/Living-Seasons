package net.livingseasons;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.net.SeasonSyncPayload;
import net.livingseasons.world.CatchUp;
import net.livingseasons.world.SeasonServer;
import net.livingseasons.worldgen.LivingWorlds;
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
		SeasonServer.init();
		LivingWorlds.init();

		PayloadTypeRegistry.clientboundPlay().register(SeasonSyncPayload.TYPE, SeasonSyncPayload.CODEC);

		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.dimension() == Level.OVERWORLD) {
				SeasonServer.tickOverworld(level);
			}
			SeasonServer.tickLevel(level);
		});
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> CatchUp.onChunkLoad(level, chunk));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sender.sendPacket(SeasonServer.payload()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SeasonServer.onServerStopped());
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> SeasonCommands.register(dispatcher));

		LOGGER.info("Living Seasons loaded: {} days per season", SeasonsConfig.INSTANCE.daysPerSeason);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
