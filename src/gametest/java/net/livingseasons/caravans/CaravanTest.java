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
 * LS_PART picks parts by name: village, robbers, end. LS_SEED picks the world.
 */
public class CaravanTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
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
			if ("robbers".matches(PART)) {
				robbers(context, server, trip);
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
	private static Trip trip(ClientGameTestContext context, TestServerContext server) {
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
		Caravan caravan = meet(context, server, trip, trip.length() - 70);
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
			context.waitTicks(10);
			watch(server, caravan, 6, 7, 5);
		}
		Journey after = on(server, p -> caravan.journey());
		System.out.printf("[CaravanTest] left after %d ticks: %s%n", t * 10, on(server, p -> caravan.cart.position() + " " + after));
		check(after.part() == Part.ROAD && after.from().equals(before.to()), "It must go on from the village: " + after);
		var from = on(server, p -> caravan.cart.position());
		context.waitTicks(200);
		check(on(server, p -> caravan.cart.position().distanceTo(from)) > 15, "It must be on its way again");
		on(server, p -> {
			caravan.vanish();
			return 0;
		});
		context.waitTicks(5);
		check(on(server, p -> p.level().getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(60), e -> e instanceof Guard || e instanceof Cart || e instanceof WanderingTrader || e.is(EntityTypes.TRADER_LLAMA) || e.is(EntityTypes.ITEM)).size()) == 0, "It must leave nothing behind");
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
