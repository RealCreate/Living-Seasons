package net.livingseasons.robbers;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.people.RescueScreen;
import net.livingseasons.caravans.CaravanTest;
import net.livingseasons.danger.Fights;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.People;
import net.livingseasons.robbers.Camp.Stage;
import net.livingseasons.robbers.Robber.Rank;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * LS_PART=looks: pictures of the robbers and their camp on a meadow. LS_PART=camp: the camp stands, survives a restart, is beaten,
 * its captive is freed and goes home or to the player's village, and the land is as it was. LS_PART=road: camps beside real roads,
 * with pictures.
 */
public class RobberTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if ("looks".matches(PART)) {
			looks(context);
		}
		if ("camp".matches(PART)) {
			camp(context);
		}
		if ("road".matches(PART)) {
			road(context);
		}
	}

	private static void field(ClientGameTestContext context, TestServerContext server) {
		rules(server);
		server.runCommand("forceload add -64 -64 64 64");
		for (int x = -64; x < 64; x += 32) {
			server.runCommand("fill " + x + " 149 -64 " + (x + 31) + " 149 64 grass_block");
			server.runCommand("fill " + x + " 148 -64 " + (x + 31) + " 148 64 dirt");
		}
		// A little uneven, and with things that grow.
		server.runCommand("fill -12 150 -30 -5 150 -10 grass_block");
		server.runCommand("fill -12 149 -30 -5 149 -10 dirt");
		server.runCommand("fill -4 150 -20 10 150 -19 short_grass");
		server.runCommand("fill 6 149 -30 16 150 -6 dirt");
		server.runCommand("fill 6 151 -30 16 151 -6 grass_block");
		server.runCommand("fill 9 151 -30 16 151 -12 dirt");
		server.runCommand("fill 9 152 -30 16 152 -12 coal_ore");
		server.runCommand("fill 9 153 -30 16 153 -12 grass_block");
		server.runCommand("setblock 5 150 -14 dandelion");
		put(server, 0.5, 150, 0.5, 180, 10);
		context.waitTicks(60);
	}

	private static void rules(TestServerContext server) {
		for (String c : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
			"time set 3000", "weather clear", "season set summer 3", "difficulty normal")) {
			server.runCommand(c);
		}
	}

	// --- Looks ---

	private void looks(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			field(context, server);
			server.runCommand("gamemode creative @p");
			on(server, p -> {
				Rank[] ranks = {Rank.CUTTHROAT, Rank.CUTTHROAT, Rank.CUTTHROAT, Rank.ARCHER, Rank.ARCHER, Rank.ARCHER, Rank.CHIEF};
				for (int i = 0; i < ranks.length; i++) {
					Robber r = Robber.TYPE.create(p.level(), EntitySpawnReason.EVENT);
					r.enlist(ranks[i], i, 0, false);
					r.setNoAi(true);
					float turn = i == 4 ? 200 : 20 - i * 6;
					r.snapTo(-4.2 + i * 1.5, 150, 5.5, turn + 180, 0);
					r.setYHeadRot(turn + 180);
					r.setYBodyRot(turn + 180);
					p.level().addFreshEntity(r);
				}
				return 0;
			});
			put(server, 0.6, 150, 0.5, 0, 6);
			context.waitTicks(20);
			photo(context, "robbers", true);
			server.runCommand("kill @e[type=livingseasons:robber]");
			context.waitTicks(30);
			put(server, 0.5, 150, 0.5, 180, 10);
			context.waitTicks(5);
			server.runCommand("execute as @p at @s run robbers here");
			context.waitTicks(20);
			BlockPos c = on(server, p -> RobberCamps.all(p.level()).getFirst().center);
			views(context, server, c, "meadow");
		}
	}

	private static void views(ClientGameTestContext context, TestServerContext server, BlockPos c, String name) {
		on(server, p -> {
			p.level().getEntitiesOfClass(Robber.class, p.getBoundingBox().inflate(80)).forEach(r -> r.setTarget(null));
			return 0;
		});
		server.runCommand("gamemode spectator @p");
		var road = on(server, p -> RobberCamps.all(p.level()).stream().filter(k -> k.center.equals(c)).findFirst().orElseThrow().road);
		double yaw = Math.toRadians(road.toYRot());
		double[][] spots = {{0, 21, 6, 0, -2}, {-17, 15, 11, 0, 0}, {2.5, 1.5, 3.2, 0, -6}, {17, 13, 12, 0, 0}, {3, 6, 3.4, -2, 0}, {0, -20, 12, 0, 0}, {0, 7, 3.4, 0, -4}};
		String[] names = {"front", "side", "cage", "tower", "tent", "back", "inside"};
		for (int i = 0; i < spots.length; i++) {
			double[] s = spots[i];
			double x = c.getX() + 0.5 - Math.sin(yaw) * s[1] - Math.cos(yaw) * s[0], z = c.getZ() + 0.5 + Math.cos(yaw) * s[1] - Math.sin(yaw) * s[0];
			double tx = c.getX() + 0.5 - Math.sin(yaw) * s[4], tz = c.getZ() + 0.5 + Math.cos(yaw) * s[4];
			double dy = s[2] - 1.5;
			put(server, x, c.getY() + s[2] - 1.6 + 0.2, z, Math.toDegrees(Math.atan2(x - tx, tz - z)), Math.toDegrees(Math.atan2(dy, Math.hypot(tx - x, tz - z))));
			context.waitTicks(i == 0 ? 60 : 25);
			photo(context, "robber_camp_" + name + "_" + names[i], true);
		}
	}

	// --- The whole story ---

	private void camp(ClientGameTestContext context) {
		TestWorldSave save;
		List<BlockState> before;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			field(context, server);
			before = on(server, RobberTest::land);
			server.runCommand("gamemode creative @p");
			server.runCommand("execute as @p at @s run robbers here");
			context.waitTicks(10);
			Villager[] bystander = new Villager[1];
			on(server, p -> {
				Camp camp = only(p);
				List<Robber> gang = RobberCamps.robbers(p.level(), camp);
				check(gang.size() == 4, "A chief and three more, but " + gang.size());
				check(gang.stream().filter(r -> r.getY() > camp.center.getY() + 3).count() == 1, "Only the lookout is up high: " + gang.stream().map(Robber::position).toList());
				check(gang.stream().filter(r -> r.rank() == Rank.CHIEF).count() == 1, "One chief");
				check(Fights.rewardLevel(gang.getFirst()) >= 0, "Robbers are worth their loot");
				Villager captive = RobberCamps.captive(p.level(), camp);
				check(captive != null && captive.isNoAi() && People.of(captive).partner().isEmpty() && People.of(captive).home().isEmpty(), "Someone sits in the cage, alone");
				check(captive.level().noCollision(captive), "The captive has room");
				bystander[0] = EntityTypes.VILLAGER.create(p.level(), EntitySpawnReason.EVENT);
				bystander[0].snapTo(camp.center.getX() + 0.5, camp.center.getY(), camp.center.getZ() + 5.5);
				bystander[0].setNoAi(true);
				p.level().addFreshEntity(bystander[0]);
				return 0;
			});
			context.waitTicks(100);
			on(server, p -> {
				check(bystander[0].getHealth() == bystander[0].getMaxHealth(), "Robbers leave villagers alone");
				bystander[0].discard();
				Robber lookout = gang(p, Rank.ARCHER).stream().max(java.util.Comparator.comparingDouble(Robber::getY)).orElseThrow();
				check(lookout.getY() >= only(p).center.getY() + 4, "Someone keeps watch on the tower, at " + lookout.getY());
				return 0;
			});
			// Seen by day, they attack.
			server.runCommand("gamemode survival @p");
			server.runCommand("effect give @p resistance 60 4 true");
			until(context, server, 60, p -> gang(p, null).stream().anyMatch(r -> r.getTarget() == p), "They must see a player by day");
			server.runCommand("gamemode creative @p");
			context.waitTicks(20);
		}
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(60);
			on(server, p -> {
				Camp camp = only(p);
				check(camp.stage == Stage.HELD && gang(p, null).size() == 4 && gang(p, Rank.CHIEF).size() == 1, "The camp is there after a restart, with " + gang(p, null).size());
				Robber chief = gang(p, Rank.CHIEF).getFirst();
				check(chief.getMaxHealth() == 56 && chief.hasHome() && !chief.getMainHandItem().isEmpty(), "The chief is the same: " + chief.getMaxHealth() + " " + chief.hasHome());
				check(camp.told.contains(p.getUUID()), "The player was told");
				p.teleportTo(p.level(), camp.center.getX() + 0.5, camp.center.getY(), camp.center.getZ() - 2.5, java.util.Set.of(), 180, 10, true);
				return 0;
			});
			context.waitTicks(5);
			click(server);
			context.waitTicks(5);
			on(server, p -> {
				check(only(p).stage == Stage.HELD, "The cage stays shut while the chief has the key");
				kill(p, gang(p, Rank.CHIEF).getFirst());
				return 0;
			});
			context.waitTicks(5);
			photo(context, "robbers_key", false);
			on(server, p -> {
				check(only(p).stage == Stage.OPEN, "The chief's key opens the cage");
				p.getInventory().clearContent();
				return 0;
			});
			click(server);
			context.waitTicks(10);
			photo(context, "robbers_page", false);
			on(server, p -> {
				check(only(p).stage == Stage.FREE, "The captive is free");
				check(p.getInventory().countItem(Items.EMERALD) >= 6, "The player is paid, but has " + p.getInventory().countItem(Items.EMERALD));
				check(Deeds.count(p, "rescue") == 1 && Deeds.count(p, "rescue_bold") == 1 && Deeds.count(p, "robber/chief") == 1, "It counts for advancements");
				return 0;
			});
			press(context, 0);
			context.waitTicks(10);
			on(server, p -> {
				check(only(p).stage == Stage.LEFT && Captives.onTheWay(p.level()) == 1, "They are on their way home");
				return 0;
			});
			context.waitTicks(60);
			photo(context, "robbers_leaving", false);
			String far = on(server, p -> p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(60)).stream().map(v -> v.position() + "").toList().toString());
			log("After 3 seconds they are at " + far);
			// Out of sight, they are gone.
			put(server, 0.5, 150, 60.5, 0, 0);
			until(context, server, 20, p -> p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(120)).isEmpty(), "Nobody is left behind");
			// This origin is the start of the world, and loaded: there they arrive.
			until(context, server, 260, p -> Captives.onTheWay(p.level()) == 0, "They arrive");
			on(server, p -> {
				List<Villager> there = p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(120));
				check(there.size() == 1 && !there.getFirst().isNoAi() && People.of(there.getFirst()) != null, "One free villager arrives: " + there);
				there.getFirst().discard();
				return 0;
			});
			// The camp goes when it is told to, and nothing of it is left.
			server.runCommand("robbers leave");
			context.waitTicks(5);
			List<BlockState> after = on(server, RobberTest::land);
			int wrong = 0;
			for (int i = 0; i < before.size(); i++) {
				if (!before.get(i).is(after.get(i).getBlock())) {
					wrong++;
					log("At " + (-17 + i % 35) + " " + (146 + i / 35 % 25) + " " + (-32 + i / 35 / 25) + " was " + before.get(i) + ", is " + after.get(i));
				}
			}
			check(wrong == 0, wrong + " blocks are not as they were");
			check(on(server, p -> RobberCamps.all(p.level()).isEmpty() && gang(p, null).isEmpty()), "Nobody is left");
			join(context, server);
		}
	}

	/** The second one moves in with the player. */
	private void join(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @p");
		put(server, 40.5, 150, 40.5, 0, 55);
		server.runCommand("clear @p");
		server.runCommand("item replace entity @p weapon.mainhand with livingseasons:settlers_banner");
		context.waitTicks(30);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(30);
		String home = on(server, p -> HomeVillages.of(p) == null ? "" : HomeVillages.of(p).town());
		check(!home.isEmpty(), "The player has a home");
		server.runCommand("gamemode creative @p");
		put(server, 0.5, 150, 0.5, 180, 10);
		context.waitTicks(10);
		server.runCommand("execute as @p at @s run robbers here");
		context.waitTicks(10);
		String name = on(server, p -> {
			Camp camp = only(p);
			gang(p, null).forEach(r -> kill(p, r));
			p.teleportTo(p.level(), camp.center.getX() + 0.5, camp.center.getY(), camp.center.getZ() - 2.5, java.util.Set.of(), 180, 10, true);
			return camp.name;
		});
		context.waitTicks(5);
		click(server);
		context.waitTicks(10);
		photo(context, "robbers_page_home", false);
		press(context, 1);
		until(context, server, 300, p -> HomeVillages.people(p.level().getServer(), home).stream().anyMatch(v -> People.of(v).fullName().equals(name)), "The rescued one joins the home village");
		log(name + " lives in the home village now");
		photo(context, "robbers_joined", false);
	}

	// --- Beside real roads ---

	private void road(ClientGameTestContext context) {
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = true;
		WorldSettings.pick(settings);
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			rules(server);
			server.runCommand("gamemode spectator @p");
			context.runOnClient(mc -> mc.options.renderDistance().set(12));
			Trip first = CaravanTest.trip(context, server);
			var asked = on(server, p -> RoadTrips.from(p.level(), first.to().chunkX(), first.to().chunkZ(), first.to().x(), first.to().z()));
			for (int i = 0; i < 600 && !asked.isDone(); i++) {
				context.waitTicks(5);
			}
			int camps = 0, stops = 0;
			List<Trip> trips = asked.join().stream().sorted(java.util.Comparator.comparingInt(t -> -t.length())).limit(5).toList();
			for (Trip trip : trips) {
				for (int at = 160; at < trip.length() - 100 && camps < 3 && stops < 14; at += 150) {
					int i = at;
					stops++;
					server.runCommand(String.format(Locale.ROOT, "tp @p %.1f %d %.1f", trip.x()[i], trip.y()[i] + 20, trip.z()[i]));
					context.waitTicks(160);
					int had = on(server, p -> RobberCamps.all(p.level()).size());
					String places = on(server, p -> places(p.level(), trip, i));
					server.runCommand("execute as @p at @s run robbers camp");
					context.waitTicks(40);
					List<BlockPos> all = on(server, p -> RobberCamps.all(p.level()).stream().map(c -> c.center).toList());
					log("At " + i + " of " + trip.length() + ": " + (all.size() > had ? "a camp at " + all.getLast() : "no place") + ", " + places);
					if (all.size() > had) {
						camps++;
						views(context, server, all.getLast(), "road" + camps);
					}
				}
			}
			check(camps > 0, "No camp along a whole road");
		}
	}

	/** How many places along this part of the road would do, and what is wrong with the others. */
	private static String places(ServerLevel level, Trip trip, int at) {
		java.util.Map<String, Integer> n = new java.util.TreeMap<>();
		for (int i = Math.max(4, at - 120); i < Math.min(trip.length() - 4, at + 120); i += 8) {
			if (!trip.onLand(i)) {
				n.merge("mine or bridge", 8, Integer::sum);
				continue;
			}
			double dx = trip.x()[i + 4] - trip.x()[i - 4], dz = trip.z()[i + 4] - trip.z()[i - 4], length = Math.max(1, Math.hypot(dx, dz));
			for (int off : new int[]{-34, -28, -21, -14, 14, 21, 28, 34}) {
				int x = (int) Math.floor(trip.x()[i] - dz / length * off), z = (int) Math.floor(trip.z()[i] + dx / length * off);
				if (level.isPositionEntityTicking(new BlockPos(x + 16, 0, z + 16)) && level.isPositionEntityTicking(new BlockPos(x - 16, 0, z - 16))) {
					BlockPos c = CampBuilder.ground(level, x, z);
					String tame = RobberCamps.tame(level, c, trip), wrong = tame != null ? tame : Math.abs(c.getY() - trip.y()[i]) > 13 ? "too high or low"
						: CampBuilder.wrong(level, c, net.minecraft.core.Direction.getApproximateNearest(trip.x()[i] - x, 0, trip.z()[i] - z));
					n.merge(wrong == null ? "GOOD" : wrong, 1, Integer::sum);
				}
			}
		}
		return n.toString();
	}

	// --- Helpers ---

	private static Camp only(ServerPlayer p) {
		List<Camp> all = RobberCamps.all(p.level());
		check(all.size() == 1, "One camp, but there are " + all.size());
		return all.getFirst();
	}

	private static List<Robber> gang(ServerPlayer p, Rank rank) {
		return p.level().getEntitiesOfClass(Robber.class, p.getBoundingBox().inflate(120), r -> r.isAlive() && (rank == null || r.rank() == rank));
	}

	private static void kill(ServerPlayer p, Robber robber) {
		robber.hurtServer(p.level(), p.damageSources().playerAttack(p), 100000);
	}

	private static void click(TestServerContext server) {
		on(server, p -> UseEntityCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND, RobberCamps.captive(p.level(), only(p)), null));
	}

	private static void press(ClientGameTestContext context, int which) {
		context.runOnClient(mc -> {
			check(ClientCompat.screen(mc) instanceof RescueScreen, "The page is open");
			List<AbstractButton> buttons = new ArrayList<>();
			ClientCompat.screen(mc).children().forEach(c -> {
				if (c instanceof AbstractButton b) {
					buttons.add(b);
				}
			});
			check(buttons.get(which).active, "This can be chosen");
			buttons.get(which).onPress(null);
		});
	}

	/** Every block around the place of the camp. */
	private static List<BlockState> land(ServerPlayer p) {
		ServerLevel level = p.level();
		List<BlockState> out = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(-17, 146, -32, 17, 170, 2)) {
			out.add(level.getBlockState(pos));
		}
		return out;
	}

	private static void photo(ClientGameTestContext context, String name, boolean hide) {
		context.runOnClient(mc -> {
			mc.gui.hud.getChat().clearMessages(true);
			if (hide) {
				mc.gui.hud.toggle();
			}
		});
		TestCompat.clearToasts(context);
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(5);
		context.takeScreenshot(name);
		if (hide) {
			context.runOnClient(mc -> mc.gui.hud.toggle());
		}
		context.getInput().resizeWindow(427, 240);
		context.waitTicks(1);
	}

	private static void until(ClientGameTestContext context, TestServerContext server, int tries, Function<ServerPlayer, Boolean> done, String message) {
		for (int i = 0; i < tries; i++) {
			if (on(server, done)) {
				return;
			}
			context.waitTicks(5);
		}
		throw new AssertionError(message);
	}

	private static void put(TestServerContext server, double x, double y, double z, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> work) {
		return server.computeOnServer(s -> work.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[RobberTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
