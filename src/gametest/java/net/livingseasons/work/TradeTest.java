package net.livingseasons.work;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.carts.Cart;
import net.livingseasons.caravans.TradeCart;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.people.RoostScreen;
import net.livingseasons.client.people.TradeScreen;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Dragons;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.Mayors;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.Villages;
import net.livingseasons.work.TradePayloads.RoostAsk;
import net.livingseasons.work.TradePayloads.TradeAsk;
import net.livingseasons.work.Works.Post;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.villages.Blueprint;
import net.livingseasons.worldgen.villages.VillageBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Predicate;

/** Trade and the roost of a home village: the pages, a trip there and back, robbers, a world that is closed on the way, a village without a road, and dragons of two players. LS_PART: trade, roost. */
public class TradeTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");
	private BlockPos place, stall, roost;
	private Town town;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = true;
		WorldSettings.pick(settings);
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 2000", "weather clear", "season set summer 3", "difficulty normal",
				"gamemode spectator @p"}) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(6));
			context.getInput().resizeWindow(427, 240);
			arrive(context, server);
			prepare(context, server);
			if ("roost".matches(PART)) {
				roost(context, server);
			}
			if ("photo".equals(PART)) {
				photo(context, server);
				return;
			}
			if ("walk".equals(PART)) {
				server.runCommand("gamemode creative @p");
				page(context, new TradeAsk(Items.WHEAT, false, 256));
				context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
				on(server, p -> {
					Villager v = hire(p, Job.TRADER, Items.AIR, stall);
					v.teleportTo(place.getX() - 1 + 0.5, place.getY() + 1, place.getZ() - 20 + 0.5);
					return 0;
				});
				server.runCommand("tp @p %d %d %d 160 10".formatted(place.getX() - 5, place.getY(), place.getZ() - 6));
				context.waitTicks(100);
				shot(context, "walk", true);
				for (int i = 0; i < 8; i++) {
					log(on(server, p -> Work.doing(worker(p, Job.TRADER)).getString() + " at " + worker(p, Job.TRADER).blockPosition() + way(worker(p, Job.TRADER))));
					context.waitTicks(40);
				}
				return;
			}
			if (!"trade".matches(PART)) {
				log("All done");
				return;
			}
			pages(context, server);
			trip(context, server);
			noRoad(context, server);
			leave(context, server);
		}
		try (TestSingleplayerContext sp = save.open()) {
			again(context, sp.getServer());
		}
		log("All done");
	}

	private void arrive(ClientGameTestContext context, TestServerContext server) {
		BlockPos village = on(server, p -> p.level().findNearestMapStructure(StructureTags.VILLAGE, BlockPos.ZERO, 50, false));
		server.runCommand("tp @p " + village.getX() + " 140 " + village.getZ());
		context.waitTicks(100);
		for (int i = 0; i < 60 && town == null; i++) {
			town = on(server, p -> Towns.at(p.level(), p.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, village.offset(3, 0, 3))));
			context.waitTicks(20);
		}
		check(town != null, "This must be a village");
		String answer = on(server, p -> {
			Villages.founder(p, town, 950);
			return HomeVillages.request(p, town);
		});
		check(answer.equals("yes"), "Moved in: " + answer);
		context.waitTicks(120);
	}

	/** A level place beside the village with a storehouse, a stall and a roost. */
	private void prepare(ClientGameTestContext context, TestServerContext server) {
		place = on(server, p -> {
			ServerLevel level = p.level();
			BoundingBox land = HomeVillages.land(level.getServer(), town.id());
			BlockPos best = null;
			int least = 999;
			for (int[] at : new int[][]{{land.minX() - 28, land.getCenter().getZ()}, {land.maxX() + 28, land.getCenter().getZ()}, {land.getCenter().getX(), land.minZ() - 28}, {land.getCenter().getX(), land.maxZ() + 28}}) {
				int low = 999, high = 0;
				for (int x = -24; x <= 24; x += 6) {
					for (int z = -24; z <= 24; z += 6) {
						int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at[0] + x, at[1] + z);
						low = Math.min(low, y);
						high = Math.max(high, y);
					}
				}
				if (high - low < least && low > 62) {
					least = high - low;
					best = new BlockPos(at[0], (low + high) / 2, at[1]);
				}
			}
			return best;
		});
		check(place != null, "Nowhere flat");
		int x = place.getX(), y = place.getY(), z = place.getZ();
		log("Working at " + place + " beside " + town.name());
		for (int s = -24; s < 24; s += 12) {
			server.runCommand("fill " + (x + s) + " " + y + " " + (z - 24) + " " + (x + s + 11) + " " + (y + 24) + " " + (z + 24) + " air");
			server.runCommand("fill " + (x + s) + " " + (y - 4) + " " + (z - 24) + " " + (x + s + 11) + " " + (y - 1) + " " + (z + 24) + " grass_block");
		}
		server.runCommand("kill @e[type=item]");
		on(server, p -> {
			ServerLevel level = p.level();
			p.setPos(x + 0.5, y, z - 14 + 0.5);
			BlockPos desk = VillageBuilder.build(level, VillageBuilder.What.STOREHOUSE, town, new BlockPos(x, y, z - 10), Direction.NORTH);
			Work.placedDesk(p, desk, false);
			stall = put(level, Blueprint.Model.STALL, new BlockPos(x - 14, y, z - 4), 7);
			roost = put(level, Blueprint.Model.ROOST, new BlockPos(x + 2, y, z + 2), 12);
			for (Object[] o : new Object[][]{{Items.WHEAT, 1200}, {Items.OAK_LOG, 700}, {Items.CARROT, 40}, {Items.BEEF, 128}, {Items.DIAMOND, 5}, {Items.BRUSH, 2}}) {
				for (int n = (int) o[1]; n > 0; n -= 64) {
					store(p).put(new ItemStack((Item) o[0], Math.min(n, ((Item) o[0]).getDefaultMaxStackSize())));
				}
			}
			return 0;
		});
		check(stall != null && roost != null, "Both have a post");
		server.runCommand("tp @p " + x + " " + (y + 3) + " " + (z - 2));
		context.waitTicks(60);
	}

	private BlockPos put(ServerLevel level, Blueprint.Model model, BlockPos front, int radius) {
		Blueprint print = new Blueprint(model, "none", Blueprint.style(level, town), "", "", 3);
		Blueprint.Spot spot = print.spot(level, front, Direction.SOUTH);
		BlockPos post = null;
		for (Blueprint.Part part : print.drawing().parts()) {
			BlockPos at = spot.turned(part.pos());
			level.setBlock(at, part.state().rotate(spot.rotation()), 2);
			if (part.state().is(Work.POST)) {
				post = at;
				Works.of(level.getServer(), town.id()).with(new Post(at, part.state().getValue(WorkPostBlock.JOB), radius, true)).save(level.getServer());
			}
		}
		return post;
	}

	private Villager hire(ServerPlayer p, Job job, Item tool, BlockPos near) {
		Villager v = HomeVillages.people(p.level().getServer(), town.id()).stream().filter(a -> !a.isBaby() && !Mayors.isMayor(a) && !a.hasAttached(Work.WORKER)).findFirst().orElseThrow();
		v.setAttached(Work.WORKER, new Worker(job, Map.of(job, 400), false, -1));
		v.setAttached(Work.TOOL, new ItemStack(tool));
		v.stopSleeping();
		v.teleportTo(near.getX() + 0.5, near.getY(), near.getZ() - 1.5);
		return v;
	}

	private Villager worker(ServerPlayer p, Job job) {
		List<Villager> all = Work.workers(p.level(), town.id()).stream().filter(v -> v.getAttachedOrThrow(Work.WORKER).job() == job).toList();
		check(all.size() == 1, "One " + job + ": " + all);
		return all.getFirst();
	}

	private Market market(ServerPlayer p) {
		return Market.of(p.level().getServer(), town.id());
	}

	// --- The roost ---

	private Dragon dragon(ServerPlayer p, ServerPlayer owner, DragonKind kind, float growth, double dx, double dz, String name) {
		Dragon d = (Dragon) Dragons.DRAGON.create(p.level(), EntitySpawnReason.COMMAND);
		d.setKind(kind);
		d.setGrowth(growth);
		d.tame(owner);
		d.setCustomName(net.minecraft.network.chat.Component.literal(name));
		d.snapTo(place.getX() + dx, place.getY() + 1, place.getZ() + dz, 180, 0);
		p.level().addFreshEntity(d);
		d.setOrderedToSit(true);
		return d;
	}

	/** Only on request: the roost and the stall, from close by. */
	private void photo(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			DragonKind[] kinds = DragonKind.values();
			dragon(p, p, kinds[2], 0.8f, 5.5, 6.5, "Frost");
			dragon(p, p, kinds[3], 0.35f, 1, 5, "Moss").setHealth(3);
			dragon(p, p, kinds[1], 1.1f, -1.5, 8, "Ember").setHealth(5);
			hire(p, Job.DRAGON_KEEPER, Items.BRUSH, roost);
			hire(p, Job.TRADER, Items.AIR, stall);
			return 0;
		});
		server.runCommand("gamemode creative @p");
		context.waitTicks(40);
		page(context, new RoostAsk(-1, -1));
		shot(context, "roost_page", false);
		page(context, new TradeAsk(Items.WHEAT, false, 256));
		page(context, new TradeAsk(Items.LANTERN, true, 16));
		shot(context, "trade_page", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		context.runOnClient(mc -> mc.options.fov().set(60));
		int[][] views = {{2, 5, -8, 0, 22}, {10, 4, -5, 35, 18}, {-6, 4, -4, -40, 18}};
		for (int round = 0; round < 2; round++) {
			for (int i = 0; i < 3; i++) {
				view(server, views[i][0], views[i][1], views[i][2], views[i][3], views[i][4]);
				context.waitTicks(70);
				shot(context, "photo_roost_" + round + "_" + i, true);
			}
			server.runCommand("tp @p %.1f %.1f %.1f %d %d".formatted(stall.getX() - 3.5, stall.getY() + 0.8, stall.getZ() - 6.5, -25, 8));
			context.waitTicks(20);
			shot(context, "photo_stall_" + round, true);
		}
	}

	private void roost(ClientGameTestContext context, TestServerContext server) {
		Bot[] guest = new Bot[1];
		Dragon[] all = on(server, p -> {
			guest[0] = Bot.join(p.level().getServer(), "Guest");
			guest[0].player().teleportTo(p.level(), place.getX(), place.getY(), place.getZ(), Set.of(), 0, 0, true);
			DragonKind[] kinds = DragonKind.values();
			Dragon[] d = {dragon(p, p, kinds[0], 0.5f, 1, 7, "Ash"), dragon(p, p, kinds[1], 1.2f, 6, 8, "Bramble"), dragon(p, guest[0].player(), kinds[2], 1.1f, -3, 8, "Cinder")};
			d[1].setMolt(0);
			d[2].setMolt(0);
			d[0].setHealth(4);
			hire(p, Job.DRAGON_KEEPER, Items.BRUSH, roost);
			return d;
		});
		server.runCommand("gamemode creative @p");
		context.waitTicks(40);
		page(context, new RoostAsk(-1, -1));
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof RoostScreen), "The page of the dragons");
		shot(context, "roost_page", false);
		// Only its owner says what a dragon eats.
		int taste = DragonKind.values()[3].ordinal();
		context.runOnClient(mc -> {
			ClientPlayNetworking.send(new RoostAsk(all[2].getId(), taste));
			ClientPlayNetworking.send(new RoostAsk(all[1].getId(), all[1].kind().ordinal()));
		});
		context.waitTicks(10);
		shot(context, "roost_page_food", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		float grown = on(server, p -> all[0].growth());
		DragonKind[] was = on(server, p -> new DragonKind[]{all[0].kind(), all[1].kind(), all[2].kind()});
		view(server, -2, 6, -7, 25, 28);
		context.waitTicks(200);
		shot(context, "roost", true);
		until(context, server, p -> all[0].getHealth() >= all[0].getMaxHealth() - 1, 6000, "The hurt dragon is well again", Job.DRAGON_KEEPER);
		check(on(server, p -> all[0].growth()) > grown, "And grew");
		until(context, server, p -> all[1].molt() > 0, 3000, "The large one is brushed", Job.DRAGON_KEEPER);
		until(context, server, p -> store(p).stock().stream().anyMatch(s -> s.one().getItem().toString().contains("_scale")), 2000, "Its scales are in the storehouse", Job.DRAGON_KEEPER);
		context.waitTicks(600);
		on(server, p -> {
			check(all[2].molt() <= 0, "Nobody brushes the dragon of a guest");
			for (int i = 0; i < 3; i++) {
				check(all[i].kind() == was[i] && all[i].isOrderedToSit(), "Still the same, and still there: " + i);
			}
			check(all[2].getOwner() == guest[0].player(), "Still the guest's");
			log("Meat left: " + store(p).count(Items.BEEF) + " of 128");
			check(store(p).count(Items.BEEF) > 90, "They don't eat all day");
			guest[0].leave();
			return 0;
		});
		view(server, 9, 3, -1, -140 + 180, 12);
		context.waitTicks(60);
		shot(context, "roost_close", true);
	}

	// --- Trade ---

	private void pages(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p resistance infinite 5 true");
		for (TradeAsk ask : new TradeAsk[]{new TradeAsk(Items.WHEAT, false, 256), new TradeAsk(Items.OAK_LOG, false, 0), new TradeAsk(Items.CARROT, false, 32), new TradeAsk(Items.DIAMOND, false, 0), new TradeAsk(Items.LANTERN, true, 8), new TradeAsk(Items.DIAMOND, true, 64)}) {
			page(context, ask);
		}
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof TradeScreen), "The page of the trade");
		shot(context, "trade_page", false);
		check(on(server, p -> market(p).sells.equals(Map.of(Items.WHEAT, 256, Items.OAK_LOG, 0, Items.CARROT, 32)) && market(p).buys.equals(Map.of(Items.LANTERN, 8))), "Only what may be traded");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		view(server, -13, 1.5, -10, 0, 8);
	}

	private void trip(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> hire(p, Job.TRADER, Items.AIR, stall));
		context.waitTicks(60);
		shot(context, "trade_stall", true);
		until(context, server, p -> market(p).errands.size() == 1, 3000, "The cart is loaded", Job.TRADER);
		on(server, p -> {
			Errand e = market(p).errands.getFirst();
			log("To " + e.to + ", " + e.length + " long, for " + e.emeralds + " emeralds with " + e.goods + ", brings " + e.bought);
			check(store(p).count(Items.WHEAT) >= 256 && store(p).count(Items.CARROT) >= 32 && store(p).count(Items.DIAMOND) == 5, "What should stay is still there: " + store(p).stock().stream().map(a -> a.count() + " " + a.one().getItem()).toList());
			check(e.emeralds > 15 && e.emeralds <= 64 && e.bought.size() == 1 && e.bought.getFirst().is(Items.LANTERN), "A good load");
			return 0;
		});
		until(context, server, p -> worker(p, Job.TRADER).hasAttached(Errands.AWAY), 3000, "The trader has left", Job.TRADER);
		meet(context, server, 0.4);
		int first = on(server, p -> Errands.cart(worker(p, Job.TRADER)).index());
		beside(context, server, "trade_road");
		context.waitTicks(200);
		check(on(server, p -> Errands.cart(worker(p, Job.TRADER)) != null && Errands.cart(worker(p, Job.TRADER)).index() > first), "The cart drives on");
		// Robbers get the driver down: a part is gone, but nobody is lost.
		int due = on(server, p -> market(p).errands.getFirst().emeralds);
		on(server, p -> {
			TradeCart cart = Errands.cart(worker(p, Job.TRADER));
			market(p).errands.getFirst().met = true;
			check(!cart.driver().hurtServer(p.level(), p.level().damageSources().playerAttack(p), 100), "A player can't hurt them");
			check(cart.ambush(p.level()), "Robbers come");
			return 0;
		});
		context.waitTicks(40);
		beside(context, server, "trade_robbers");
		on(server, p -> {
			TradeCart cart = Errands.cart(worker(p, Job.TRADER));
			cart.driver().hurtServer(p.level(), p.level().damageSources().generic(), 1000);
			return 0;
		});
		context.waitTicks(10);
		int left = on(server, p -> market(p).errands.getFirst().emeralds);
		check(left < due && left > due / 2, "A part is gone: " + due + ", " + left);
		check(on(server, p -> worker(p, Job.TRADER).isAlive()), "The trader is well");
		server.runCommand("kill @e[type=livingseasons:robber]");
		// Far from everyone it goes on by itself.
		home(server);
		until(context, server, p -> Errands.cart(worker(p, Job.TRADER)) == null, 600, "The cart is gone when nobody is near", null);
		check(strays(server) == 0, "Nothing of it stays behind");
		int before = on(server, p -> store(p).count(Items.EMERALD));
		on(server, p -> market(p).errands.getFirst().walked = 2.0 * market(p).errands.getFirst().length + 190);
		until(context, server, p -> market(p).errands.isEmpty(), 400, "Back again", null);
		until(context, server, p -> store(p).count(Items.EMERALD) == before + left && store(p).count(Items.LANTERN) > 0, 3000, "Emeralds and lanterns are in the storehouse", Job.TRADER);
		check(on(server, p -> !worker(p, Job.TRADER).hasAttached(Errands.AWAY) && !worker(p, Job.TRADER).isInvisible() && !worker(p, Job.TRADER).isNoAi()), "The trader is there again");
		server.runCommand("gamemode creative @p");
		page(context, new TradeAsk());
		shot(context, "trade_page_after", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		context.waitTicks(300);
		check(on(server, p -> market(p).errands.isEmpty()), "One trip a day");
		log("They say: " + on(server, p -> Work.doing(worker(p, Job.TRADER)).getString()));
	}

	/** To the road, with the trip a part of the way there. */
	private void meet(ClientGameTestContext context, TestServerContext server, double part) {
		var ways = on(server, p -> {
			Errand e = market(p).errands.getFirst();
			return Errands.ask(p.level(), Towns.get(p.level().getServer(), p.level().dimension().identifier() + "/" + e.chunkX + "," + e.chunkZ), e.chunkX, e.chunkZ);
		});
		while (!ways.isDone()) {
			context.waitTicks(5);
		}
		int length = on(server, p -> market(p).errands.getFirst().length);
		var way = ways.join().stream().filter(t -> Math.abs(t.length() - length) <= 2).findFirst().orElseThrow().back();
		int i = (int) (length * part);
		while (!way.onLand(i) || !way.onLand(i + 6)) {
			i++;
		}
		int at = i;
		// Not as a spectator: they see no carts, because nobody should be there to see them.
		server.runCommand("gamemode creative @p");
		on(server, p -> {
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
			return 0;
		});
		server.runCommand("tp @p %d %d %d".formatted((int) way.x()[at], way.y()[at] + 12, (int) way.z()[at]));
		context.waitTicks(150);
		on(server, p -> market(p).errands.getFirst().walked = at);
		until(context, server, p -> Errands.cart(worker(p, Job.TRADER)) != null, 400, "The cart is on the road", null);
	}

	private void beside(ClientGameTestContext context, TestServerContext server, String name) {
		context.waitTicks(30);
		on(server, p -> {
			Cart cart = Errands.cart(worker(p, Job.TRADER)).cart();
			double yaw = Math.toRadians(cart.getYRot()), x = cart.getX() - Math.sin(yaw) * 8 + Math.cos(yaw) * 4, z = cart.getZ() + Math.cos(yaw) * 8 + Math.sin(yaw) * 4;
			double dx = cart.getX() - Math.sin(yaw) * 1.5 - x, dz = cart.getZ() + Math.cos(yaw) * 1.5 - z;
			p.teleportTo(p.level(), x, cart.getY() + 1.6, z, Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), 14, true);
			return 0;
		});
		context.waitTicks(6);
		shot(context, name, true);
	}

	private void home(TestServerContext server) {
		view(server, -13, 3, -8, 0, 10);
	}

	private int strays(TestServerContext server) {
		return on(server, p -> {
			int n = 0;
			for (var e : p.level().getAllEntities()) {
				n += e instanceof Cart ? 1 : 0;
			}
			return n;
		});
	}

	private void noRoad(ClientGameTestContext context, TestServerContext server) {
		// The next day, and as if no road led away.
		server.runCommand("time add 24000");
		on(server, p -> TradeChores.WAYS.put(town.id(), CompletableFuture.completedFuture(List.of())));
		int before = on(server, p -> store(p).count(Items.EMERALD));
		until(context, server, p -> market(p).reports.size() == 2, 3000, "Sold to a caravan", Job.TRADER);
		on(server, p -> {
			check(market(p).reports.getFirst().town().equals(Errands.CARAVAN) && market(p).errands.isEmpty() && !worker(p, Job.TRADER).hasAttached(Errands.AWAY), "Stayed at home");
			return 0;
		});
		until(context, server, p -> store(p).count(Items.EMERALD) > before, 2000, "The emeralds are in the storehouse", Job.TRADER);
		server.runCommand("gamemode creative @p");
		page(context, new TradeAsk());
		shot(context, "trade_page_caravan", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
	}

	/** The world is closed while the cart is in view. */
	private void leave(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time add 24000");
		until(context, server, p -> worker(p, Job.TRADER).hasAttached(Errands.AWAY), 5000, "The trader has left again", Job.TRADER);
		meet(context, server, 0.5);
		context.waitTicks(40);
	}

	private void again(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(100);
		check(on(server, p -> market(p).errands.size()) == 1, "The trip is not forgotten");
		until(context, server, p -> Errands.cart(worker(p, Job.TRADER)) != null, 1200, "The cart is on the road again", null);
		check(strays(server) == 1, "And only one: " + strays(server));
		home(server);
		until(context, server, p -> Errands.cart(worker(p, Job.TRADER)) == null, 600, "Out of sight", null);
		on(server, p -> market(p).errands.getFirst().walked = 2.0 * market(p).errands.getFirst().length + 190);
		until(context, server, p -> market(p).errands.isEmpty() && !worker(p, Job.TRADER).hasAttached(Errands.AWAY), 400, "Home after all", null);
		check(strays(server) == 0, "Nothing stays on the road");
		// Fired on the way: they come back into view.
		on(server, p -> {
			Villager v = worker(p, Job.TRADER);
			v.setAttached(Errands.AWAY, true);
			v.setInvisible(true);
			return 0;
		});
		until(context, server, p -> !worker(p, Job.TRADER).isInvisible(), 100, "Nobody stays unseen", null);
	}

	// --- Helpers ---

	private void view(TestServerContext server, double x, double y, double z, int yaw, int pitch) {
		server.runCommand("gamemode spectator @p");
		server.runCommand("tp @p %.1f %.1f %.1f %d %d".formatted(place.getX() + x, place.getY() + y, place.getZ() + z, yaw, pitch));
	}

	private void until(ClientGameTestContext context, TestServerContext server, Predicate<ServerPlayer> done, int most, String what, Job job) {
		int t = 0;
		while (!on(server, done::test)) {
			if (job != null && t % 400 == 0) {
				log("  " + on(server, p -> Work.doing(worker(p, job)).getString() + " at " + worker(p, job).blockPosition() + way(worker(p, job))));
			}
			check(t < most, what + ", but not after " + t);
			context.waitTicks(10);
			t += 10;
		}
		log(what + " after " + t);
	}

	private static String way(Villager v) {
		var path = v.getNavigation().getPath();
		return path == null ? ", no path" : ", path to " + path.getEndNode() + (path.canReach() ? "" : ", which is not " + path.getTarget());
	}

	private static void page(ClientGameTestContext context, net.minecraft.network.protocol.common.custom.CustomPacketPayload ask) {
		context.runOnClient(mc -> ClientPlayNetworking.send(ask));
		context.waitTicks(10);
	}

	private Store store(ServerPlayer p) {
		return Store.of(p.level(), Works.of(p.level().getServer(), town.id()));
	}

	private static void shot(ClientGameTestContext context, String name, boolean clean) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		if (clean) {
			context.getInput().pressKey(InputConstants.KEY_F1);
		}
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(3);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(427, 240);
		if (clean) {
			context.getInput().pressKey(InputConstants.KEY_F1);
		}
		context.waitTicks(2);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[TradeTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
