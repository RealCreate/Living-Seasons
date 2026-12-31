package net.livingseasons.client.distant;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;

/**
 * Pictures of the far land of Distant Horizons through the year. Runs with LS_ONLY=DistantLandTest and Distant Horizons in
 * -Dfabric.addMods=FOLDER. LS_SEED, LS_AT="x y z yaw pitch", LS_FAR (chunks), LS_WAIT (seconds for the land to be made),
 * LS_SEASONS="summer 3,winter 4,winter 4 off", where "off" shows it without our seasons.
 */
public class DistantLandTest implements FabricClientGameTest {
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
			mc.options.hideGui = true;
		});
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(env("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule show_advancement_messages false", "gamerule send_command_feedback false",
				"time set 6000", "weather clear", "season set summer 3", "gamemode spectator @a", "tp @a " + env("LS_AT", "872 190 -536 30 12")}) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> {
				DhApi.Delayed.configs.graphics().chunkRenderDistance().setValue(far);
				DhApi.Delayed.configs.worldGenerator().enableDistantWorldGeneration().setValue(true);
				DhApi.Delayed.configs.worldGenerator().GeneratorPlan().setValue(EDhApiGeneratorPlan.valueOf(env("LS_PLAN", "CHUNKS_ONLY")));
			});
			int wait = Integer.parseInt(env("LS_WAIT", "60"));
			for (int i = 0; i < wait; i += 10) {
				context.waitTicks(200);
				System.out.println("[DistantLandTest] waited " + (i + 10) + " s");
			}
			for (String season : env("LS_SEASONS", "summer 3,fall 4,winter 4,spring 5").split(",")) {
				SeasonsConfig.INSTANCE.distantSeasons = !season.endsWith(" off");
				server.runCommand("season set " + season.replace(" off", ""));
				context.waitTicks(300);
				TestCompat.waitForChunksRender(sp);
				TestCompat.clearToasts(context);
				context.takeScreenshot("far_" + season.replace(" ", ""));
			}
		}
	}

	private static String env(String name, String otherwise) {
		return System.getenv().getOrDefault(name, otherwise);
	}
}
