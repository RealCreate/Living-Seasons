package net.livingseasons.caravans;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.carts.Cart;
import net.livingseasons.caravans.Journey.Part;
import net.livingseasons.client.villagers.VillageCard;
import net.livingseasons.guards.Guard;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Villages;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * A trader caravan on a real road: it comes when called, drives into the village, rests at the square, goes on to the next one,
 * is robbed and defended, is there again after the world was closed, and falls apart without its trader.
 * Players ride along with it. LS_PART picks parts by name: village, leave, robbers, guests, call, end; photo, only by its name, takes pictures of four caravans on a meadow. LS_SEED picks the world, LS_ROADS=n tries only the first roads out of the village.
 */
public class CaravanTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if ("photo".equals(PART)) {
			pictures(context);
			return;
		}
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = true;
		WorldSettings.pick(settings);
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
				"time set noon", "weather clear", "season set summer 3", "difficulty normal", "gamemode spectator @p")) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(6));
			on(server, p -> {
				goods();
				return 0;
			});
			Trip trip = trip(context, server);
			if ("village".matches(PART)) {
				village(context, server, trip);
			}
			if ("leave".matches(PART)) {
				leave(context, server, trip);
			}
			if ("robbers".matches(PART)) {
				robbers(context, server, trip);
			}
			if ("guests".matches(PART)) {
				guests(context, server, trip);
			}
			if ("call".matches(PART)) {
				call(context, server, trip);
			}
			if (!"end".matches(PART)) {
				return;
			}
			meet(context, server, trip, trip.length() / 2);
		}
		try (TestSingleplayerContext sp = save.open()) {
			end(context, sp.getServer());
		}
	}

	private static void goods() {
		for (Land land : Land.values()) {
			for (MerchantOffer offer : land.goods()) {
				check(!offer.getResult().isEmpty(), land + " sells nothing");
			}
			check(land.goods().size() >= 6 && land.wanted().size() == 2 && !land.cargo().isEmpty(), land + " lacks goods: " + land.goods().stream().map(o -> BuiltInRegistries.ITEM.getKey(o.getResult().getItem()).getPath()).toList());
		}
	}

	/** The shortest trip out of the village that is nearest to the start, turned round to lead there. */
	public static Trip trip(ClientGameTestContext context, TestServerContext server) {
		BlockPos village = on(server, p -> p.level().findNearestMapStructure(StructureTags.VILLAGE, BlockPos.ZERO, 50, false));
		server.runCommand("tp @p " + village.getX() + " 150 " + village.getZ());
		context.waitTicks(100);
		CompletableFuture<List<Trip>> asked = on(server, p -> RoadTrips.from(p.level(), village.getX() >> 4, village.getZ() >> 4, village.getX(), village.getZ()));
		for (int i = 0; i < 600 && !asked.isDone(); i++) {
			context.waitTicks(5);
		}
		List<Trip> trips = asked.join();
		check(!trips.isEmpty(), "No road at the first village");
		for (Trip t : trips) {
			System.out.printf("[CaravanTest] a trip of %d, %s %d,%d to %s %d,%d%n", t.length(), Land.of(t.from().biome()), t.from().x(), t.from().z(), Land.of(t.to().biome()), t.to().x(), t.to().z());
			for (int i = 1; i < t.length(); i++) {
				check(Math.hypot(t.x()[i] - t.x()[i - 1], t.z()[i] - t.z()[i - 1]) < 9, "A trip must have no gaps, this has one at " + i + " of " + t.length());
			}
			check(Math.hypot(t.x()[0] - t.from().x(), t.z()[0] - t.from().z()) < 150, "A trip must start at its village");
		}
		Trip best = trips.stream().min(java.util.Comparator.comparingInt(Trip::length)).orElseThrow();
		int i = best.nearest(village.getX(), village.getZ());
		return i > best.length() / 2 ? best : best.back();
	}

	/** Puts the player at a point of the road and a caravan a little way back. */
	private static Caravan meet(ClientGameTestContext context, TestServerContext server, Trip trip, int at) {
		int i = at;
		while (!trip.onLand(i) || !trip.onLand(i - 12)) {
			i--;
		}
		int point = i;
		server.runCommand(String.format(Locale.ROOT, "tp @p %.1f %d %.1f %.1f 20", trip.x()[i], trip.y()[i] + 9, trip.z()[i], Caravans.yaw(trip, i, i - 6)));
		context.waitTicks(140);
		Caravan caravan = on(server, p -> Caravans.spawn(p.level(), trip, point));
		check(caravan != null, "The caravan must be there");
		context.waitTicks(10);
		on(server, p -> {
			Cart cart = caravan.cart;
			check(cart.animals().size() == 2 && caravan.trader() != null && cart.riders().size() == 3, "Two llamas, a trader and two guards: " + cart.getPassengers());
			check(caravan.trader().getOffers().stream().filter(Land::isCaravan).count() >= 6, "The trader has goods of the land");
			return 0;
		});
		return caravan;
	}

	private static void watch(TestServerContext server, Caravan caravan, double side, double ahead, double up) {
		on(server, p -> {
			Cart cart = caravan.cart;
			double yaw = Math.toRadians(cart.getYRot());
			double x = cart.getX() - Math.sin(yaw) * ahead + Math.cos(yaw) * side;
			double z = cart.getZ() + Math.cos(yaw) * ahead + Math.sin(yaw) * side;
			double dx = cart.getX() - Math.sin(yaw) * 1.5 - x;
			double dz = cart.getZ() + Math.cos(yaw) * 1.5 - z;
			p.teleportTo(p.level(), x, cart.getY() + up, z, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) Math.toDegrees(Math.atan2(up + 0.3, Math.hypot(dx, dz))), true);
			return 0;
		});
	}

	private static void photo(ClientGameTestContext context, String name) {
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		TestCompat.clearToasts(context);
		// Small while it only drives: that takes a third of the time.
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(3);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(427, 240);
		context.waitTicks(1);
	}

	private void village(ClientGameTestContext context, TestServerContext server, Trip trip) {
		context.getInput().resizeWindow(427, 240);
		Caravan caravan = meet(context, server, trip, trip.length() - 40);
		watch(server, caravan, 2.6, 7, 2);
		context.waitTicks(25);
		photo(context, "caravan_road");
		boolean entered = false;
		long began = System.currentTimeMillis();
		int t = 0;
		for (; t < 300 && on(server, p -> caravan.journey().part()) != Part.RESTING; t++) {
			context.waitTicks(10);
			watch(server, caravan, 6, 7, 5);
			if (t % 20 == 0) {
				String place = on(server, p -> caravan.journey().part() + " " + caravan.cart.position());
				System.out.println("[CaravanTest] " + place);
			}
			if (!entered && on(server, p -> caravan.journey().part()) == Part.ENTERING) {
				entered = true;
				context.waitTicks(30);
				photo(context, "caravan_entering");
			}
		}
		String where = on(server, p -> caravan.journey().part() + " at " + caravan.cart.position() + ", " + (int) Math.hypot(caravan.cart.getX() - trip.to().x(), caravan.cart.getZ() - trip.to().z()) + " from the square");
		System.out.printf("[CaravanTest] after %d ticks (%d s): %s%n", t * 10, (System.currentTimeMillis() - began) / 1000, where);
		check(entered && on(server, p -> caravan.journey().part()) == Part.RESTING, "It must arrive: " + where);
		context.waitTicks(20);
		watch(server, caravan, 5, 7, 3);
		context.waitTicks(20);
		photo(context, "caravan_square");
		server.runCommand("gamemode survival @p");
		on(server, p -> {
			WanderingTrader trader = caravan.trader();
			p.teleportTo(p.level(), trader.getX(), trader.getY(), trader.getZ(), java.util.Set.of(), 0, 0, true);
			trader.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
			return 0;
		});
		context.waitTicks(15);
		photo(context, "caravan_trades");
		context.runOnClient(mc -> mc.player.closeContainer());
		server.runCommand("gamemode spectator @p");

		// On to the next village.
		Journey before = caravan.journey();
		on(server, p -> {
			caravan.hurry();
			return 0;
		});
		for (t = 0; t < 240 && on(server, p -> caravan.journey().part()) != Part.ROAD; t++) {
			check(on(server, p -> !caravan.cart.isRemoved()), "It must not fall apart in the village: " + on(server, p -> caravan.cart.position() + " " + caravan.cart.getRemovalReason()));
			if (t % 20 == 0) {
				String place = on(server, p -> caravan.journey().part() + " " + caravan.cart.position());
				System.out.println("[CaravanTest] " + place);
			}
			context.waitTicks(10);
			watch(server, caravan, 6, 7, 5);
		}
		Journey after = on(server, p -> caravan.journey());
		System.out.printf("[CaravanTest] left after %d ticks: %s%n", t * 10, on(server, p -> caravan.cart.position() + " " + after));
		check(after.part() == Part.ROAD && after.from().equals(before.to()), "It must go on from the village: " + after);
		var from = on(server, p -> caravan.cart.position());
		// It may have to turn round between the houses first, which takes a while.
		for (t = 0; t < 60 && on(server, p -> caravan.cart.position().distanceTo(from)) <= 15; t++) {
			context.waitTicks(10);
		}
		check(on(server, p -> caravan.cart.position().distanceTo(from)) > 15, "It must be on its way again: " + on(server, p -> caravan.state()));
		on(server, p -> {
			caravan.vanish();
			return 0;
		});
		context.waitTicks(5);
		// Mushrooms that pop off in the caves far below are not from the caravan.
		String left = on(server, p -> p.level().getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(60, 24, 60), e -> e instanceof Guard || e instanceof Cart || e instanceof WanderingTrader || e.is(EntityTypes.TRADER_LLAMA) || e.is(EntityTypes.ITEM))
			.stream().map(e -> e + (e instanceof net.minecraft.world.entity.item.ItemEntity i ? " " + i.getItem() + " aged " + i.getAge() : "")).toList().toString());
		check(left.equals("[]"), "It must leave nothing behind: " + left);
	}

	/** Leaves the village for every other one that a road leads to, from the place where it rested. */
	private void leave(ClientGameTestContext context, TestServerContext server, Trip in) {
		context.getInput().resizeWindow(427, 240);
		List<Trip> trips = on(server, p -> RoadTrips.from(p.level(), in.to().chunkX(), in.to().chunkZ(), in.to().x(), in.to().z())).join();
		StringBuilder wrong = new StringBuilder();
		int most = Integer.parseInt(System.getenv().getOrDefault("LS_ROADS", "99"));
		for (Trip out : trips.subList(0, Math.min(most, trips.size()))) {
			Caravan caravan = meet(context, server, in, in.length() - 40);
			for (int t = 0; t < 300 && on(server, p -> caravan.journey().part()) != Part.RESTING; t++) {
				context.waitTicks(10);
				watch(server, caravan, 6, 7, 5);
			}
			on(server, p -> {
				caravan.setOff(caravan.trader(), out);
				return 0;
			});
			String name = out.to().x() + "," + out.to().z();
			StringBuilder line = new StringBuilder("[CaravanTest] to " + name + ", the road starts");
			for (int i = 0; i < 60; i += 4) {
				line.append(String.format(Locale.ROOT, " %.0f,%d,%.0f%s", out.x()[i], out.y()[i], out.z()[i], out.onLand(i) ? "" : "*"));
			}
			System.out.println(line);
			int along = -1;
			int t = 0;
			for (; t < 160 && along < 40; t++) {
				if (t % 8 == 0) {
					System.out.println("[CaravanTest]   " + on(server, p -> caravan.state()));
				}
				context.waitTicks(10);
				watch(server, caravan, 6, 7, 5);
				along = on(server, p -> caravan.along());
			}
			System.out.printf("[CaravanTest] to %s: %d points along the road after %d ticks, %s%n", name, along, t * 10, on(server, p -> caravan.state()));
			if (along < 40 || on(server, p -> caravan.trouble()) > 0) {
				photo(context, "caravan_stuck_" + out.to().x());
				wrong.append(' ').append(name);
			}
			on(server, p -> {
				caravan.vanish();
				return 0;
			});
		}
		check(wrong.isEmpty(), "It must get out of the village without giving up on its way, but does not when it goes to" + wrong);
	}

	private static void pictures(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 3000",
				"weather clear", "season set summer 3", "difficulty normal", "gamemode spectator @p", "forceload add -32 -32 40 60", "fill -30 149 -30 40 149 60 grass_block")) {
				server.runCommand(c);
			}
			for (int x = 0; x < 28; x += 7) {
				server.runCommand("fill " + (x - 2) + " 149 -30 " + (x + 1) + " 149 60 dirt_path");
			}
			server.runCommand("tp @p 10 153 24 180 10");
			context.waitTicks(100);
			List<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>> biomes = List.of(net.minecraft.world.level.biome.Biomes.DESERT,
				net.minecraft.world.level.biome.Biomes.CHERRY_GROVE, net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS, net.minecraft.world.level.biome.Biomes.JUNGLE);
			List<Caravan> caravans = on(server, p -> {
				List<Caravan> out = new java.util.ArrayList<>();
				var all = p.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
				for (int k = 0; k < 4; k++) {
					float[] x = new float[80];
					float[] z = new float[80];
					short[] y = new short[80];
					for (int i = 0; i < 80; i++) {
						x[i] = k * 7;
						z[i] = i - 25;
						y[i] = 149;
					}
					var stop = new RoadTrips.Stop(1000, 1000, 0, 0, all.getOrThrow(biomes.get(k)));
					out.add(Caravans.spawn(p.level(), new Trip(stop, stop, x, z, y, new byte[80]), 10 + k % 2 * 3));
				}
				return out;
			});
			context.waitTicks(60);
			view(server, -7, 153.5, 14, 11, 150, -4);
			context.waitTicks(20);
			photo(context, "caravan_lands");
			double z = on(server, p -> caravans.get(1).cart.getZ());
			view(server, 4.2, 152.6, z + 5.6, 7, 151.9, z + 0.8);
			context.waitTicks(3);
			photo(context, "caravan_guards");
			on(server, p -> {
				for (int k = 1; k < 4; k++) {
					caravans.get(k).vanish();
				}
				caravans.getFirst().robbers(p.level());
				return 0;
			});
			for (int t = 0; t < 60 && on(server, p -> guards(p).stream().noneMatch(g -> g.getTarget() != null && g.distanceTo(g.getTarget()) < 4)); t++) {
				context.waitTicks(3);
			}
			var at = on(server, p -> guards(p).stream().filter(g -> g.getTarget() != null).findFirst().map(Entity::position).orElse(caravans.getFirst().cart.position()));
			var cart = on(server, p -> caravans.getFirst().cart.position());
			view(server, at.x + (at.x - cart.x) * 0.5 + 3, 153, at.z + (at.z - cart.z) * 0.5 + 3, (at.x + cart.x) / 2, 150.6, (at.z + cart.z) / 2);
			context.waitTicks(3);
			photo(context, "caravan_battle");
		}
	}

	private static void view(TestServerContext server, double x, double y, double z, double toX, double toY, double toZ) {
		double eye = y + 1.62;
		on(server, p -> {
			p.teleportTo(p.level(), x, y, z, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(x - toX, toZ - z)), (float) Math.toDegrees(Math.atan2(eye - toY, Math.hypot(toX - x, toZ - z))), true);
			return 0;
		});
	}

	private void robbers(ClientGameTestContext context, TestServerContext server, Trip trip) {
		context.getInput().resizeWindow(427, 240);
		int at = trip.length() - 60;
		Caravan caravan = meet(context, server, trip, at);
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p resistance infinite 4 true");
		server.runCommand("effect give @p slow_falling infinite 0 true");
		watch(server, caravan, -2.6, 7, 1.5);
		for (int i = 0; i < 400 && context.computeOnClient(mc -> VillageCard.age()) < 1200; i++) {
			context.waitTick();
		}
		watch(server, caravan, -3.5, 8, 1.5);
		context.waitTicks(3);
		photo(context, "caravan_card");
		server.runCommand("execute as @p run caravan robbers");
		context.waitTicks(3);
		int robbers = on(server, p -> monsters(p).size());
		check(robbers >= 2, "Robbers must come, not " + robbers);
		// The player beats one, the guards the others.
		on(server, p -> {
			Mob robber = monsters(p).getFirst();
			p.teleportTo(p.level(), robber.getX() + 1, robber.getY(), robber.getZ() + 1, java.util.Set.of(), 0, 0, true);
			robber.hurtServer(p.level(), p.damageSources().playerAttack(p), 500);
			return 0;
		});
		context.waitTicks(1);
		check(on(server, p -> caravan.journey().helpers().getOrDefault(p.getUUID(), 0)) > 0, "The trader must remember who helped");
		boolean fought = false;
		int t = 0;
		for (; t < 120 && on(server, p -> !monsters(p).isEmpty()); t++) {
			context.waitTicks(10);
			watch(server, caravan, -7, 7, 3);
			if (!fought && on(server, p -> guards(p).stream().anyMatch(g -> !g.isPassenger()))) {
				fought = true;
				context.waitTicks(15);
				photo(context, "caravan_fight");
			}
		}
		System.out.printf("[CaravanTest] the fight took %d ticks, guards %s, trader %s%n", t * 10, on(server, p -> guards(p).stream().map(g -> g.getHealth()).toList()), on(server, p -> caravan.trader() == null ? "dead" : "" + caravan.trader().getHealth()));
		check(fought, "Guards must get off to fight");
		check(on(server, p -> monsters(p).isEmpty()), "The guards must win");
		check(on(server, p -> caravan.trader() != null), "The trader must live");
		for (t = 0; t < 60 && on(server, p -> guards(p).stream().anyMatch(g -> !g.isPassenger())); t++) {
			context.waitTicks(10);
		}
		check(on(server, p -> guards(p).stream().allMatch(Entity::isPassenger)), "The guards must get back on");
		int before = 500;
		for (t = 0; t < 300 && on(server, p -> caravan.journey().part()) != Part.RESTING; t++) {
			context.waitTicks(10);
			watch(server, caravan, 5, 5, 3);
		}
		check(on(server, p -> caravan.journey().part()) == Part.RESTING, "It must arrive after the fight: " + on(server, p -> caravan.cart.position() + " " + caravan.journey()));
		context.waitTicks(50);
		photo(context, "caravan_thanks");
		int points = on(server, p -> {
			Towns.Town town = Caravans.town(p.level(), caravan.journey().to(), caravan.cart.blockPosition());
			return Villages.renown(p).get(town.id()).points();
		});
		System.out.printf("[CaravanTest] reputation after helping: %d%n", points);
		check(points > before, "The village must thank who helped: " + points);
		// And the other way round.
		on(server, p -> {
			caravan.trader().hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
			return 0;
		});
		context.waitTicks(5);
		int now = on(server, p -> Villages.renown(p).get(Caravans.town(p.level(), caravan.journey().to(), null).id()).points());
		check(now < points, "Hurting the trader must cost reputation: " + now);
		on(server, p -> {
			caravan.vanish();
			return 0;
		});
		server.runCommand("gamemode spectator @p");
	}

	/** Two players ride along to the next village, a third finds no room, and nobody drives but the trader. */
	private void guests(ClientGameTestContext context, TestServerContext server, Trip trip) {
		context.getInput().resizeWindow(427, 240);
		Caravan caravan = meet(context, server, trip, trip.length() - 70);
		server.runCommand("gamemode survival @p");
		Cart cart = caravan.cart;
		List<ServerPlayer> others = server.computeOnServer(s -> List.of(net.livingseasons.test.CartTeamTest.join(s, "Guest1", cart.position()), net.livingseasons.test.CartTeamTest.join(s, "Guest2", cart.position())));
		on(server, p -> {
			// The village knows this one for bad deeds.
			Towns.Town town = Towns.at(p.level(), new BlockPos(trip.to().x(), 80, trip.to().z()));
			check(town != null, "There must be a village at the end");
			net.livingseasons.villagers.Villages.caravanHarmed(others.getFirst(), town, -900);
			click(others.getFirst(), cart);
			check(others.getFirst().getVehicle() == null, "A trader takes no outlaw along");
			net.livingseasons.villagers.Villages.caravanSafe(others.getFirst(), town, 900);
			click(p, cart);
			check(p.getVehicle() == cart && cart.guests().equals(List.of(p)), "The player must ride along");
			click(others.getFirst(), cart.animals().getFirst());
			click(others.get(1), cart);
			check(cart.guests().size() == 2 && others.get(1).getVehicle() == null, "There is room for two guests, not " + cart.guests().size());
			check(cart.getControllingPassenger() == null && p.containerMenu == p.inventoryMenu, "Guests neither drive nor see the load");
			check(cart.riders().getFirst() instanceof WanderingTrader, "The trader keeps the reins");
			others.get(1).teleportTo(cart.getX(), cart.getY() + 80, cart.getZ());
			return 0;
		});
		context.getInput().holdKey(o -> o.keyDown);
		context.waitTicks(40);
		context.getInput().releaseKey(o -> o.keyDown);
		context.runOnClient(mc -> check(((Cart) mc.player.getVehicle()).guests().size() == 2, "The client must know both guests"));
		var from = on(server, p -> cart.position());
		context.waitTicks(100);
		double far = on(server, p -> cart.position().distanceTo(from));
		System.out.printf("[CaravanTest] with guests %.1f blocks in 100 ticks%n", far);
		check(far > 12, "It must drive on, and faster than on foot");
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
		photo(context, "caravan_guests");
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		context.runOnClient(mc -> mc.player.setYRot(mc.player.getVehicle().getYRot()));
		photo(context, "caravan_guest_eyes");
		// Whoever leaves the game does not take the caravan along.
		server.computeOnServer(s -> {
			others.getFirst().connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(net.minecraft.network.chat.Component.literal("bye")));
			return 0;
		});
		check(on(server, p -> !cart.isRemoved() && cart.guests().size() == 1), "The caravan must stay when a guest leaves the game");
		int t = 0;
		for (; t < 200 && on(server, p -> caravan.journey().part()) != Part.RESTING; t++) {
			context.waitTicks(10);
		}
		System.out.printf("[CaravanTest] arrived with a guest after %d ticks%n", t * 10);
		check(on(server, p -> caravan.journey().part() == Part.RESTING && p.getVehicle() == cart), "It must arrive with its guest: " + on(server, p -> cart.position() + " " + caravan.journey()));
		context.getInput().holdKeyFor(o -> o.keyShift, 5);
		context.waitTicks(5);
		check(on(server, p -> p.getVehicle() == null), "Sneaking must get a guest off");
		on(server, p -> {
			click(p, cart);
			check(p.getVehicle() == cart, "And on again");
			caravan.vanish();
			check(!p.isRemoved() && p.getVehicle() == null, "A caravan that goes leaves its guests behind");
			return 0;
		});
		server.computeOnServer(s -> {
			s.getPlayerList().remove(others.get(1));
			return 0;
		});
		server.runCommand("gamemode spectator @p");
	}

	/** As the server handles a click with an empty hand. */
	private static void click(ServerPlayer p, Entity entity) {
		p.setShiftKeyDown(false);
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		p.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY);
		if (net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(p, p.level(), hand, entity, null) == net.minecraft.world.InteractionResult.PASS) {
			entity.interact(p, hand, entity.position());
		}
	}

	/** One that comes by itself, out of sight, and the game's own trader, who has nothing to do with it. */
	private void call(ClientGameTestContext context, TestServerContext server, Trip trip) {
		int at = trip.length() / 2;
		server.runCommand(String.format(Locale.ROOT, "tp @p %.1f %d %.1f", trip.x()[at], trip.y()[at] + 3, trip.z()[at]));
		context.waitTicks(140);
		server.runCommand("execute as @p at @s run caravan");
		for (int t = 0; t < 40 && on(server, p -> Caravans.all().isEmpty()); t++) {
			context.waitTicks(5);
		}
		check(on(server, p -> Caravans.all().size()) == 1, "A caravan must come when called");
		Caravan caravan = on(server, p -> Caravans.all().getFirst());
		double far = on(server, p -> Math.sqrt(p.distanceToSqr(caravan.cart)));
		check(far > 40, "It must not appear in front of the player, but " + far + " away");
		double near = far;
		for (int t = 0; t < 120 && near > 12; t++) {
			context.waitTicks(10);
			near = Math.min(near, on(server, p -> Math.sqrt(p.distanceToSqr(caravan.cart))));
		}
		System.out.printf("[CaravanTest] called from %.0f blocks away, came as near as %.0f%n", far, near);
		check(near <= 12, "It must pass by the player, not stay " + near + " away");
		on(server, p -> {
			WanderingTrader usual = EntityTypes.WANDERING_TRADER.spawn(p.level(), p.blockPosition(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
			check(!usual.isPassenger() && !usual.hasCustomName() && usual.getOffers().stream().noneMatch(Land::isCaravan), "The game's own trader must stay as he is");
			usual.discard();
			caravan.vanish();
			return 0;
		});
	}

	private void end(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(100);
		check(on(server, p -> Caravans.all().size()) == 1, "It must be there after the world was closed");
		Caravan caravan = on(server, p -> Caravans.all().getFirst());
		var from = on(server, p -> caravan.cart.position());
		for (int t = 0; t < 60 && on(server, p -> caravan.cart.position().distanceTo(from)) < 12; t++) {
			context.waitTicks(10);
		}
		check(on(server, p -> caravan.cart.position().distanceTo(from)) >= 12, "It must find its way again: " + on(server, p -> caravan.cart.position() + " " + caravan.journey()));
		on(server, p -> {
			caravan.trader().kill(p.level());
			return 0;
		});
		context.waitTicks(10);
		on(server, p -> {
			check(Caravans.all().isEmpty() && caravan.cart.isRemoved(), "Without a trader there is no caravan");
			check(!p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, caravan.cart.getBoundingBox().inflate(12)).isEmpty(), "Its goods must lie on the road");
			return 0;
		});
	}

	private static List<Mob> monsters(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(60), m -> m instanceof Enemy && m.isAlive());
	}

	private static List<Guard> guards(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Guard.class, p.getBoundingBox().inflate(60), Entity::isAlive);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> work) {
		return server.computeOnServer(s -> work.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
