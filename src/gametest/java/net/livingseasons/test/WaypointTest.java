package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.book.Explored;
import net.livingseasons.book.Waypoints;
import net.livingseasons.book.Waypoints.Marks;
import net.livingseasons.book.Waypoints.Waypoint;
import net.livingseasons.client.book.OpenBook;
import net.livingseasons.client.book.OpenBook.Part;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.config.SeasonsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.Optional;
import java.util.UUID;

import static net.livingseasons.test.BookTest.book;
import static net.livingseasons.test.BookTest.click;
import static net.livingseasons.test.BookTest.level;
import static net.livingseasons.test.BookTest.moved;
import static net.livingseasons.test.RunestoneTest.check;
import static net.livingseasons.test.RunestoneTest.log;
import static net.livingseasons.test.RunestoneTest.on;

/**
 * The map grows with the land you see, in every dimension. Places are marked on it, named, followed on the compass ring and forgotten,
 * and the book travels there only with enough Exploration.
 */
public class WaypointTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> mc.options.guiScale().set(4));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("season set summer 3");
			server.runCommand("time set 3000");
			server.runCommand("gamerule advance_time false");
			server.runCommand("effect give @p resistance infinite 5 true");
			server.runCommand("effect give @p slow_falling infinite 0 true");
			server.runCommand("xp set @p 60 levels");
			server.runCommand("gamemode spectator @p");
			double[] start = on(server, p -> new double[]{p.getX(), p.getZ()});
			int homeX = (int) start[0], homeZ = (int) start[1];
			check(!on(server, p -> Explored.has(p, Level.OVERWORLD, homeX + 700, homeZ)), "Land far away is not explored at first");
			server.runCommand("gamemode creative @p");
			String part = System.getenv("LS_PART");
			for (int[] step : new int[][]{{180, 40}, {360, 120}, {540, 90}, {700, 0}, {760, -180}, {640, -340}, {0, 0}}) {
				server.runCommand("tp @p " + (homeX + step[0]) + " 200 " + (homeZ + step[1]));
				context.waitTicks(22);
			}
			check(on(server, p -> Explored.has(p, Level.OVERWORLD, homeX + 700, homeZ)), "Land on the way must be explored");
			check(!on(server, p -> Explored.has(p, Level.OVERWORLD, homeX - 700, homeZ)), "Land never seen must stay hidden");
			server.runCommand("execute at @p positioned over motion_blocking run tp @p ~ ~ ~ 180 -8");
			server.runCommand("gamemode survival @p");
			context.waitTicks(60);

			if (part == null || part.equals("map")) {
				mark(context, server);
				travel(context, server, homeX, homeZ);
			}
			if (part == null || part.equals("ring")) {
				ring(context, server, homeX, homeZ);
			}
			if (part == null || part.equals("abroad")) {
				abroad(context, server);
			}
		} finally {
			context.runOnClient(mc -> {
				SeasonsConfig.INSTANCE.seasonDialPinned = false;
				SeasonsConfig.INSTANCE.seasonDialSize = "medium";
			});
		}
	}

	private static Marks marks(TestServerContext server) {
		return on(server, Waypoints::of);
	}

	private static void type(ClientGameTestContext context, String text) {
		context.getInput().typeChars(text);
		context.waitTicks(2);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(6);
	}

	private static void mark(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(Part.MAP)));
		context.waitTicks(50);
		TestCompat.clearToasts(context);
		context.takeScreenshot("way_map_explored");
		// The tab with the marked places, then "mark where I stand". The name has a b in it, which must not close the book.
		click(context, false, 110, 37);
		context.waitTicks(3);
		context.takeScreenshot("way_none");
		click(context, false, 91, 153);
		context.waitTicks(6);
		context.takeScreenshot("way_naming");
		type(context, "Home by the bay");
		check(marks(server).points().size() == 1 && marks(server).points().getFirst().name().equals("Home by the bay"), "The place must have its name, but it is " + marks(server));
		// Another with the right button, high on the map and to the right.
		rightClick(context, 140, 70);
		context.waitTicks(4);
		type(context, "Old tower");
		rightClick(context, 132, 128);
		context.waitTicks(4);
		type(context, "Iron mine");
		check(marks(server).points().size() == 3, "Three places are marked");
		// Its color, and follow it.
		click(context, false, 16 + 2 * 19 + 8, 155);
		context.waitTicks(5);
		click(context, false, 40, 168);
		context.waitTicks(8);
		check(marks(server).points().getLast().color() == 2, "The color must change");
		check(marks(server).follows(marks(server).points().getLast().id()), "The place must be followed");
		context.takeScreenshot("way_picked");
		// One more, and away with it.
		rightClick(context, 60, 150);
		context.waitTicks(4);
		type(context, "Nothing");
		click(context, false, 150, 168);
		context.waitTicks(6);
		check(marks(server).points().size() == 3, "A place must be forgotten");
	}

	private static void rightClick(ClientGameTestContext context, float x, float y) {
		click(context, true, x, y, InputConstants.MOUSE_BUTTON_RIGHT);
	}

	private static void travel(ClientGameTestContext context, TestServerContext server, int homeX, int homeZ) {
		on(server, p -> {
			level(p, 45);
			return 0;
		});
		context.waitTicks(5);
		double[] start = {homeX, homeZ};
		// The last of the list is the furthest: the mine or the tower.
		click(context, false, 60, 46 + 16 + 8);
		context.waitTicks(4);
		context.takeScreenshot("way_locked");
		click(context, false, 91, 187);
		context.waitTicks(60);
		check(moved(server, start) < 30, "Exploration 45 is not enough for places without a stone");
		on(server, p -> {
			level(p, 60);
			return 0;
		});
		context.waitTicks(10);
		context.waitTicks(20);
		TestCompat.clearToasts(context);
		context.waitTick();
		context.takeScreenshot("way_unlocked");
		int before = on(server, p -> p.experienceLevel);
		click(context, false, 91, 187);
		context.waitTicks(110);
		double way = moved(server, start);
		int paid = before - on(server, p -> p.experienceLevel);
		check(way > 100, "The book did not take the player to the marked place, only " + way);
		check(paid > 0, "The trip must cost levels");
		log("waypoint: travelled " + Math.round(way) + " blocks for " + paid + " levels");
		server.runCommand("tp @p " + homeX + " 200 " + homeZ);
		context.waitTicks(10);
		server.runCommand("execute at @p positioned over motion_blocking run tp @p ~ ~ ~ 180 -8");
		context.waitTicks(40);
	}

	private static void look(ClientGameTestContext context, TestServerContext server, float yaw, String name) {
		server.runCommand("execute at @p run tp @p ~ ~ ~ " + yaw + " -8");
		context.waitTicks(8);
		TestCompat.clearToasts(context);
		context.takeScreenshot(name);
	}

	private static void ring(ClientGameTestContext context, TestServerContext server, int homeX, int homeZ) {
		context.runOnClient(mc -> {
			ClientCompat.setScreen(mc, null);
			Waypoints.of(mc.player).points().forEach(point -> ClientPlayNetworking.send(new Waypoints.Remove(point.id())));
		});
		String[] names = {"Iron mine", "Old tower", "Home"};
		int[][] places = {{260, 140}, {420, -160}, {-90, -240}};
		context.runOnClient(mc -> {
			for (int i = 0; i < 3; i++) {
				Waypoint point = new Waypoint(new UUID(9, i), names[i], i * 2 + 1, Level.OVERWORLD, new BlockPos(homeX + places[i][0], 80, homeZ + places[i][1]), true);
				ClientPlayNetworking.send(new Waypoints.Put(point));
				if (i == 0) {
					ClientPlayNetworking.send(new Waypoints.Follow(Optional.of(point)));
				}
			}
		});
		context.waitTicks(10);
		var goal = marks(server).followed().orElseThrow();
		double[] at = on(server, p -> new double[]{p.getX(), p.getZ()});
		float yaw = (float) Math.toDegrees(Math.atan2(goal.pos().getZ() - at[1], goal.pos().getX() - at[0])) - 90;
		// Above the trees, for a free view.
		server.runCommand("execute at @p run fill ~-1 150 ~-1 ~1 150 ~1 barrier");
		server.runCommand("execute at @p run tp @p ~ 151 ~ 180 -8");
		context.waitTicks(140);
		look(context, server, 180, "ring_north");
		look(context, server, yaw + 14, "ring_goal");
		look(context, server, yaw + 160, "ring_goal_behind");
		server.runCommand("bossbar add test \"A boss\"");
		server.runCommand("bossbar set test players @a");
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.seasonDialPinned = true);
		context.waitTicks(60);
		look(context, server, yaw - 30, "ring_down");
		server.runCommand("bossbar remove test");
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.seasonDialPinned = false);
		for (String size : new String[]{"small", "large"}) {
			context.runOnClient(mc -> SeasonsConfig.INSTANCE.seasonDialSize = size);
			context.waitTicks(30);
			look(context, server, yaw - 20, "ring_" + size);
		}
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.seasonDialSize = "medium");
		// There, it lets go.
		server.runCommand("tp @p " + goal.pos().getX() + " 150 " + goal.pos().getZ());
		context.waitTicks(30);
		check(marks(server).followed().isEmpty(), "Whoever arrives is no longer led");
		check(marks(server).points().size() == 3, "The place itself stays");
	}

	private static void abroad(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode spectator @p");
		for (String dimension : new String[]{"the_nether", "the_end"}) {
			server.runCommand("execute in " + dimension + " run tp @p " + (dimension.equals("the_end") ? "1300 90 200" : "40 70 40") + " 90 10");
			context.waitTicks(60);
			server.runCommand("gamemode creative @p");
			context.waitTicks(30);
			server.runCommand("execute at @p run tp @p ~200 ~ ~60");
			context.waitTicks(30);
			server.runCommand("gamemode spectator @p");
			check(on(server, p -> Explored.has(p, p.level().dimension(), p.getBlockX(), p.getBlockZ())), "The map must grow in " + dimension);
			context.takeScreenshot("ring_" + dimension);
			context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(Part.MAP)));
			context.waitTicks(80);
			TestCompat.clearToasts(context);
			context.takeScreenshot("way_map_" + dimension);
			context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		}
	}
}
