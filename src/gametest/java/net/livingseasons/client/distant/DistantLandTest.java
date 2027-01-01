package net.livingseasons.client.distant;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.levelgen.Heightmap;
import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Pictures of the far land of Distant Horizons through the year. Runs with LS_ONLY=DistantLandTest and Distant Horizons in
 * -Dfabric.addMods=FOLDER. LS_SEED, LS_AT="x y z" or "village x z" for the village nearest to there, LS_LOOKS="yaw pitch,yaw pitch", LS_FAR (chunks), LS_WAIT (seconds for the land to be made),
 * LS_SEASONS="summer 3,winter 4,winter 4 off", where "off" shows it without our seasons.
 * LS_PART=server does it on a server of its own, LS_REDRAW=1 shows what it is like when the land is drawn again.
 */
public class DistantLandTest implements FabricClientGameTest {
	private static String at = env("LS_AT", "872 190 -536");
	private static String look = "30 12";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY")) || !FabricLoader.getInstance().isModLoaded("distanthorizons")) {
			return;
		}
		int far = Integer.parseInt(env("LS_FAR", "48"));
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> {
			WorldSettings.pick(new WorldSettings());
			mc.options.renderDistance().set(5);
		});
		if ("server".equals(System.getenv("LS_PART"))) {
			Properties properties = new Properties();
			properties.setProperty("level-seed", env("LS_SEED", "4242"));
			try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties); TestDedicatedServerConnection connection = server.connect()) {
				// On a server far land is what the player has seen before, so go there first. LS_VISIT="x y z,x y z".
				server.runCommand("gamemode spectator @a");
				context.getInput().resizeWindow(160, 90);
				context.runOnClient(mc -> mc.options.renderDistance().set(8));
				for (String place : env("LS_VISIT", at).split(",")) {
					server.runCommand("tp @a " + place);
					// Land that is new to the server takes longer than waitForChunksRender allows.
					for (long end = System.nanoTime() + 25_000_000_000L; System.nanoTime() < end; ) {
						context.waitTicks(20);
					}
					System.out.println("[DistantLandTest] saw " + context.computeOnClient(mc -> mc.level.getChunkSource().getLoadedChunksCount()) + " chunks at " + place);
				}
				context.runOnClient(mc -> mc.options.renderDistance().set(5));
				pictures(context, server, connection, far);
			}
			return;
		}
		// LS_KEEP=FOLDER keeps the world with its far land there, and later runs start from it.
		Path kept = System.getenv("LS_KEEP") == null ? null : Path.of(System.getenv("LS_KEEP"));
		boolean made = kept != null && Files.exists(kept);
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(env("LS_SEED", "4242"))).create()) {
			save = sp.getWorldSave();
			if (!made) {
				pictures(context, sp.getServer(), sp.getConnection(), far);
			}
		}
		try {
			if (made) {
				FileUtils.deleteDirectory(save.getSaveDirectory().toFile());
				FileUtils.copyDirectory(kept.toFile(), save.getSaveDirectory().toFile());
			} else if (kept != null) {
				FileUtils.copyDirectory(save.getSaveDirectory().toFile(), kept.toFile());
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		if (made) {
			try (TestSingleplayerContext sp = save.open()) {
				pictures(context, sp.getServer(), sp.getConnection(), far);
			}
		}
	}

	private static void pictures(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, int far) {
		for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule show_advancement_messages false", "gamerule send_command_feedback false",
			"time set 6000", "weather clear", "season set summer 3", "gamemode spectator @a"}) {
			server.runCommand(c);
		}
		if (at.startsWith("village")) {
			String[] near = at.split(" ");
			BlockPos village = server.computeOnServer(s -> s.overworld().findNearestMapStructure(StructureTags.VILLAGE, new BlockPos(Integer.parseInt(near[1]), 64, Integer.parseInt(near[2])), 50, false));
			int ground = server.computeOnServer(s -> s.overworld().getChunk(village).getHeight(Heightmap.Types.WORLD_SURFACE, village.getX(), village.getZ()));
			at = (village.getX() - 150) + " " + (ground + 75) + " " + (village.getZ() - 150);
			look = "-45 14";
			System.out.println("[DistantLandTest] village at " + village + ", ground " + ground);
		}
		server.runCommand("tp @a " + at + " " + look);
		context.runOnClient(mc -> {
			DhApi.Delayed.configs.graphics().chunkRenderDistance().setValue(far);
			DhApi.Delayed.configs.graphics().fog().enableDhFog().setValue(false);
			DhApi.Delayed.configs.multiThreading().threadCount().setValue(4);
			DhApi.Delayed.configs.worldGenerator().enableDistantWorldGeneration().setValue(true);
			DhApi.Delayed.configs.worldGenerator().GeneratorPlan().setValue(EDhApiGeneratorPlan.valueOf(env("LS_PLAN", "CHUNKS_ONLY")));
		});
		// Drawing in software takes the time that making land needs, so the window is tiny until the first picture.
		context.getInput().resizeWindow(160, 90);
		long end = System.nanoTime() + Integer.parseInt(env("LS_WAIT", "60")) * 1_000_000_000L;
		while (System.nanoTime() < end) {
			context.waitTicks(100);
			System.out.println("[DistantLandTest] seconds left to make land: " + (end - System.nanoTime()) / 1_000_000_000L);
		}
		for (String season : env("LS_SEASONS", "summer 3,fall 4,winter 4,spring 5").split(",")) {
			SeasonsConfig.INSTANCE.distantSeasons = !season.endsWith(" off");
			server.runCommand("season set " + season.replace(" off", ""));
			context.waitTicks(200);
			connection.waitForChunksRender();
			TestCompat.clearToasts(context);
			context.getInput().resizeWindow(1280, 720);
			for (String to : env("LS_LOOKS", look).split(",")) {
				server.runCommand("tp @a " + at + " " + to);
				context.waitTicks(20);
				context.takeScreenshot("far_" + season.replace(" ", "") + "_" + to.replace(" ", "_"));
			}
			context.getInput().resizeWindow(160, 90);
		}
		if (System.getenv("LS_REDRAW") != null) {
			redraw(context);
		}
	}

	/** What the player notices when the far land is drawn again: how long the game stands still, and pictures of the moments after. */
	private static void redraw(ClientGameTestContext context) {
		context.getInput().resizeWindow(640, 360);
		context.waitTicks(20);
		context.takeScreenshot("redraw_before");
		long took = context.computeOnClient(mc -> {
			long start = System.nanoTime();
			DhApi.Delayed.renderProxy.reloadRenderDataCache();
			return System.nanoTime() - start;
		});
		System.out.println("[DistantLandTest] redraw held the game for " + took / 1000 + " microseconds");
		for (int ticks = 1; ticks <= 81; ticks += 20) {
			context.waitTicks(ticks == 1 ? 1 : 20);
			context.takeScreenshot("redraw_after_" + ticks);
		}
	}

	private static String env(String name, String otherwise) {
		return System.getenv().getOrDefault(name, otherwise);
	}
}
