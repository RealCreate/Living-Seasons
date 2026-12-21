package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Walks a real world through the seasons and takes screenshots of what the player sees:
 * fall colors, falling leaves, bare winter trees, snow, blizzard fog, dry summer grass.
 */
public class SeasonsVisualTest implements FabricClientGameTest {
	// A birch and oak forest in the world with this seed.
	private static final String SEED = "4242";
	private static final String FOREST = "872 %d -536";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.smokeOnly()) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed(SEED))
			.create()) {
			var server = sp.getServer();
			server.runCommand("gamemode spectator @a");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("forceload add 840 -570 904 -500");

			shot(context, sp, "summer", 3, "summer_forest");
			shot(context, sp, "fall", 4, "fall_forest");

			// Let snow build up through a winter storm.
			server.runCommand("season set winter 2");
			server.runCommand("gamerule random_tick_speed 60");
			server.runCommand("weather rain");
			server.runCommand("tick sprint 3000");
			TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 60 * 20);
			server.runCommand("weather clear");
			server.runCommand("gamerule random_tick_speed 3");
			shot(context, sp, "winter", 4, "winter_forest");

			server.runCommand("season wind 90 0.95");
			server.runCommand("weather thunder");
			context.waitTicks(200);
			context.takeScreenshot("blizzard");

			// Spring sun melts it again.
			server.runCommand("weather clear");
			server.runCommand("season wind 0 0.2");
			server.runCommand("season set spring 3");
			server.runCommand("gamerule random_tick_speed 60");
			server.runCommand("tick sprint 3000");
			TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 60 * 20);
			server.runCommand("gamerule random_tick_speed 3");
			shot(context, sp, "spring", 0, "spring_melt");

			shot(context, sp, "summer", 6, "late_summer_forest");
		}
	}

	private static void shot(ClientGameTestContext context, TestSingleplayerContext sp, String season, int day, String name) {
		var server = sp.getServer();
		if (day > 0) {
			server.runCommand("season set " + season + " " + day);
		}
		server.runCommand("tp @a " + FOREST.formatted(120) + " 30 25");
		context.waitTicks(100);
		TestCompat.waitForChunksRender(sp);
		context.waitTicks(60);
		context.takeScreenshot(name);
	}
}
