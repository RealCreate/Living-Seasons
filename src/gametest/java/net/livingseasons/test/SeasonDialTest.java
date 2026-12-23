package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.client.hud.SeasonDial;
import net.livingseasons.config.SeasonsConfig;

/** Pictures of the season dial through the year, by day and night and with other season lengths. Checks when it hides. */
public class SeasonDialTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		int before = SeasonsConfig.INSTANCE.daysPerSeason;
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> mc.options.guiScale().set(4));
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("gamemode creative @a");
			picture(context, server, 7, "spring 1", 500, "dial_spring_first_day");
			picture(context, server, 7, "summer 4", 6000, "dial_summer_noon");
			picture(context, server, 7, "fall 6", 12200, "dial_fall_dusk");
			picture(context, server, 7, "winter 7", 18000, "dial_winter_midnight");
			picture(context, server, 1, "fall 1", 3000, "dial_1_day");
			picture(context, server, 3, "summer 2", 9000, "dial_3_days");
			picture(context, server, 14, "fall 9", 6000, "dial_14_days");
			picture(context, server, 30, "winter 17", 22800, "dial_30_days");
			picture(context, server, 120, "spring 101", 6000, "dial_120_days");
			picture(context, server, 7, "fall 3", 9000, "dial_fall");

			int full = height(context);
			check(full > 0, "the dial is not on the screen");
			server.runCommand("bossbar add test \"A boss\"");
			server.runCommand("bossbar set test players @a");
			context.waitTicks(20);
			context.takeScreenshot("dial_boss_bar");
			server.runCommand("bossbar remove test");

			context.getInput().holdKey(o -> o.keyPlayerList);
			context.waitTicks(40);
			check(height(context) == 0, "the dial covers the player list");
			context.takeScreenshot("dial_player_list");
			context.getInput().releaseKey(o -> o.keyPlayerList);
			context.waitTicks(40);
			check(height(context) == full, "the dial did not come back");

			context.runOnClient(mc -> SeasonsConfig.INSTANCE.seasonDial = false);
			context.waitTicks(10);
			check(height(context) == 0, "the dial cannot be switched off");
			context.runOnClient(mc -> SeasonsConfig.INSTANCE.seasonDial = true);

			context.runOnClient(mc -> mc.options.guiScale().set(3));
			context.waitTicks(40);
			context.takeScreenshot("dial_scale_3");
			server.runCommand("execute in the_nether run tp @a 0 100 0");
			context.waitTicks(100);
			check(height(context) == 0, "the dial shows in the Nether");
		} finally {
			SeasonsConfig.INSTANCE.daysPerSeason = before;
			context.runOnClient(mc -> mc.options.guiScale().set(0));
			context.getInput().resizeWindow(854, 480);
		}
	}

	private static void picture(ClientGameTestContext context, TestServerContext server, int days, String season, int time, String name) {
		server.runOnServer(s -> SeasonsConfig.INSTANCE.daysPerSeason = days);
		server.runCommand("time set " + time);
		server.runCommand("season set " + season);
		// The wheel takes a moment to turn there.
		context.waitTicks(80);
		TestCompat.clearToasts(context);
		context.takeScreenshot(name);
	}

	private static int height(ClientGameTestContext context) {
		return context.computeOnClient(mc -> SeasonDial.height());
	}

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError("Season dial: " + what);
		}
	}
}
