package net.livingseasons.work;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.skills.TreeFelling;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.people.BoardScreen;
import net.livingseasons.client.people.PostScreen;
import net.livingseasons.client.people.StoreScreen;
import net.livingseasons.client.people.WorkerScreen;
import net.livingseasons.people.Growth;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.Mayors;
import net.livingseasons.people.People;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.Villages;
import net.livingseasons.work.Works.Post;
import net.livingseasons.worldgen.villages.Blueprint;
import net.livingseasons.worldgen.villages.VillageBuilder;
import net.livingseasons.storage.StorageTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The workers of a real village: every job, the storehouse and its pages, orders, and work that goes on far away. LS_PART=pages leaves out the long part. */
public class WorkTest implements FabricClientGameTest {
	private BlockPos place;
	private Town town;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String part = System.getenv().getOrDefault("LS_PART", "all");
		net.livingseasons.worldgen.villages.VillageStructure.only(System.getenv().getOrDefault("LS_SIZE", "VILLAGE"));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 2000", "weather clear", "season set summer", "difficulty normal",
				"gamemode spectator @p"}) {
				server.runCommand(c);
			}
			if (System.getenv("LS_BIG") != null) {
				context.getInput().resizeWindow(1280, 720);
			}
			if (part.equals("designs")) {
				designs(context);
				return;
			}
			arrive(context, server);
			prepare(context, server);
			if (part.equals("mine")) {
				mine(context, server);
				return;
			}
			if (part.equals("build") || part.equals("border")) {
				build(context, server);
				return;
			}
			pages(context, server);
			if (part.equals("photo")) {
				photo(context, server);
			} else if (!part.equals("pages")) {
				work(context, server);
				away(context, server);
			}
		}
		log("All done");
	}

	private void arrive(ClientGameTestContext context, TestServerContext server) {
		BlockPos village = on(server, p -> p.level().findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 50, false));
		server.runCommand("tp @p " + village.getX() + " 140 " + village.getZ());
		context.runOnClient(mc -> mc.options.renderDistance().set(10));
		context.waitTicks(200);
		// A busy computer needs longer to load the middle of the village.
		for (int i = 0; i < 40 && town == null; i++) {
			// On the ground: high up may be above the village, if it lies in a valley.
			town = on(server, p -> Towns.at(p.level(), p.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, village.offset(3, 0, 3))));
			context.waitTicks(20);
		}
		check(town != null, "This must be a village");
		String answer = on(server, p -> {
			Villages.founder(p, town, 950);
			return HomeVillages.request(p, town);
		});
		check(answer.equals("yes"), "Moved in: " + answer);
		context.waitTicks(120);
		log("The mayor of " + town.name() + ": " + on(server, p -> HomeVillages.people(p.level().getServer(), town.id()).stream().filter(Mayors::isMayor).map(v -> People.of(v).fullName()).toList()));
	}

	/** A field, a grove, a pond, a pasture and a wild corner at the edge of the village, all made level. */
	private void prepare(ClientGameTestContext context, TestServerContext server) {
		place = on(server, p -> {
			ServerLevel level = p.level();
			BoundingBox land = HomeVillages.land(level.getServer(), town.id());
			BlockPos best = null;
			int least = Integer.MAX_VALUE;
			for (int[] at : new int[][]{{land.minX() - 32, land.getCenter().getZ()}, {land.maxX() + 32, land.getCenter().getZ()}, {land.getCenter().getX(), land.minZ() - 32}, {land.getCenter().getX(), land.maxZ() + 32}}) {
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
		log("Working at " + place);
		for (int s = -24; s < 24; s += 12) {
			server.runCommand("fill " + (x + s) + " " + y + " " + (z - 24) + " " + (x + s + 11) + " " + (y + 24) + " " + (z + 24) + " air");
			server.runCommand("fill " + (x + s) + " " + (y - 4) + " " + (z - 24) + " " + (x + s + 11) + " " + (y - 1) + " " + (z + 24) + " grass_block");
		}
		String[] all = {
			// Field, north west.
			"fill %d %d %d %d %d %d farmland[moisture=7]".formatted(x - 20, y - 1, z - 20, x - 10, y - 1, z - 10), "fill %d %d %d %d %d %d wheat[age=7]".formatted(x - 20, y, z - 20, x - 10, y, z - 16),
			"fill %d %d %d %d %d %d carrots[age=7]".formatted(x - 20, y, z - 14, x - 10, y, z - 10), "fill %d %d %d %d %d %d water".formatted(x - 20, y - 1, z - 15, x - 10, y - 1, z - 15),
			"fill %d %d %d %d %d %d air".formatted(x - 20, y, z - 15, x - 10, y, z - 15),
			// Pond, north east.
			"fill %d %d %d %d %d %d water".formatted(x + 10, y - 3, z - 20, x + 20, y - 1, z - 10),
			// Pasture, south east.
			"fill %d %d %d %d %d %d oak_fence".formatted(x + 9, y, z + 9, x + 21, y, z + 21), "fill %d %d %d %d %d %d air".formatted(x + 10, y, z + 10, x + 20, y, z + 20),
			"setblock %d %d %d oak_fence_gate[facing=west]".formatted(x + 9, y, z + 15)};
		for (String c : all) {
			server.runCommand(c);
		}
		for (int i = 0; i < 6; i++) {
			server.runCommand("place feature " + (i % 2 == 0 ? "oak" : "birch") + " " + (x - 20 + i % 3 * 5) + " " + y + " " + (z + 11 + i / 3 * 6));
		}
		for (String animal : new String[]{"sheep", "sheep", "sheep", "chicken", "chicken", "chicken", "cow", "cow", "cow"}) {
			server.runCommand("summon " + animal + " " + (x + 15) + " " + y + " " + (z + 15));
		}
		for (int i = 0; i < 6; i++) {
			server.runCommand("setblock " + (x - 3 + i) + " " + y + " " + (z + 18) + " sweet_berry_bush[age=3]");
			server.runCommand("setblock " + (x - 3 + i) + " " + y + " " + (z + 20) + " " + (i % 2 == 0 ? "poppy" : "oxeye_daisy"));
		}
		on(server, p -> {
			ServerLevel level = p.level();
			p.setPos(x + 0.5, y, z - 14 + 0.5);
			String refused = VillageBuilder.refuse(level, VillageBuilder.What.STOREHOUSE, town, new BlockPos(x, y, z - 10), Direction.SOUTH);
			check(refused == null, "A storehouse fits here: " + refused);
			BlockPos desk = VillageBuilder.build(level, VillageBuilder.What.STOREHOUSE, town, new BlockPos(x, y, z - 10), Direction.SOUTH);
			check(level.getBlockState(desk).is(Work.DESK), "It has a desk at " + desk);
			Work.placedDesk(p, desk, false);
			Works works = Works.of(level.getServer(), town.id());
			Object[][] posts = {{Job.FARMER, -15, -15, 7}, {Job.WOODCUTTER, -15, 14, 8}, {Job.FISHER, 9, -9, 8}, {Job.HERDER, 15, 15, 7}, {Job.GATHERER, 0, 19, 6}};
			for (Object[] o : posts) {
				BlockPos at = new BlockPos(x + (int) o[1], y, z + (int) o[2]);
				level.setBlockAndUpdate(at, Work.POST.defaultBlockState().setValue(WorkPostBlock.JOB, (Job) o[0]));
				works = works.with(new Post(at, (Job) o[0], (int) o[3], true));
			}
			works.save(level.getServer());
			return 0;
		});
		server.runCommand("gamemode creative @p");
		context.waitTicks(40);
	}

	private List<Villager> hands(ServerPlayer p) {
		return Work.workers(p.level(), town.id());
	}

	private void pages(ClientGameTestContext context, TestServerContext server) {
		// One is hired the way a player does it.
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p resistance infinite 5 true");
		server.runCommand("give @p emerald 40");
		server.runCommand("give @p iron_hoe");
		server.runCommand("give @p diamond_chestplate");
		server.runCommand("give @p bread 32");
		int id = on(server, p -> {
			Villager v = HomeVillages.people(p.level().getServer(), town.id()).stream().filter(a -> !a.isBaby() && !Mayors.isMayor(a)).findFirst().orElseThrow();
			v.stopSleeping();
			p.teleportTo(place.getX() + 0.5, place.getY(), place.getZ() - 14 + 0.5);
			v.snapTo(place.getX() + 0.5, place.getY(), place.getZ() - 12 + 0.5, 180, 0);
			return v.getId();
		});
		context.waitTicks(20);
		context.runOnClient(mc -> ClientPlayNetworking.send(new WorkPayloads.WorkerAsk(id, WorkPayloads.WorkerAsk.Wish.OPEN, 0)));
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof WorkerScreen), "The page to hire someone");
		shot(context, "work_hire", false);
		// Advancements for becoming a friend pay in emeralds too, and may come late on a busy computer.
		context.waitTicks(60);
		int emeralds = on(server, p -> p.getInventory().countItem(Items.EMERALD));
		click(context, 300, 47);
		context.waitTicks(10);
		check(on(server, p -> hands(p).size()) == 1, "Hired by a click");
		int left = on(server, p -> p.getInventory().countItem(Items.EMERALD));
		check(left == emeralds - 12, "For 12 emeralds, not from " + emeralds + " to " + left);
		// The hoe and the chestplate, from the hotbar.
		int hoe = on(server, p -> slot(p, Items.IRON_HOE)), plate = on(server, p -> slot(p, Items.DIAMOND_CHESTPLATE));
		click(context, 226 + hoe * 18, 164);
		context.waitTicks(8);
		click(context, 226 + plate * 18, 164);
		context.waitTicks(10);
		shot(context, "work_worker", false);
		check(on(server, p -> hands(p).getFirst().getAttachedOrElse(Work.TOOL, ItemStack.EMPTY).is(Items.IRON_HOE) && hands(p).getFirst().getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE)), "Has a hoe and a chestplate");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		// The storehouse.
		on(server, p -> {
			Store store = store(p);
			for (Object[] o : new Object[][]{{Items.OAK_LOG, 230}, {Items.WHEAT, 100}, {Items.COBBLESTONE, 1500}, {Items.BREAD, 90}, {Items.IRON_INGOT, 45}, {Items.SHIELD, 2}, {Items.TORCH, 170}}) {
				for (int n = (int) o[1]; n > 0; n -= 64) {
					store.put(new ItemStack((Item) o[0], Math.min(n, new ItemStack((Item) o[0]).getMaxStackSize())));
				}
			}
			p.teleportTo(place.getX() + 0.5, place.getY() + 1, place.getZ() - 5 + 0.5);
			return 0;
		});
		context.waitTicks(20);
		context.runOnClient(mc -> ClientPlayNetworking.send(new WorkPayloads.StoreAsk(WorkPayloads.StoreAsk.Wish.OPEN, ItemStack.EMPTY, 0)));
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof StoreScreen), "The page of the storehouse");
		shot(context, "work_store", false);
		context.getInput().typeChars("log");
		context.waitTicks(6);
		shot(context, "work_store_search", false);
		click(context, 29, 67);
		context.waitTicks(10);
		check(on(server, p -> p.getInventory().countItem(Items.OAK_LOG)) == 64, "A stack by a click");
		check(on(server, p -> store(p).count(Items.OAK_LOG)) == 166, "And the rest is still there");
		int logs = on(server, p -> slot(p, Items.OAK_LOG));
		click(context, 226 + logs * 18, 112);
		context.waitTicks(10);
		check(on(server, p -> p.getInventory().countItem(Items.OAK_LOG)) == 0, "Put away again by a click");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		// Orders.
		context.runOnClient(mc -> ClientPlayNetworking.send(new WorkPayloads.BoardAsk(Items.AIR, -1)));
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof BoardScreen), "The job board");
		click(context, 29, 61);
		context.waitTicks(8);
		click(context, 29, 61);
		context.waitTicks(8);
		shot(context, "work_board", false);
		check(on(server, p -> Works.of(p.level().getServer(), town.id()).orders().equals(Map.of(Items.WHEAT, 64))), "64 wheat after two clicks");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		on(server, p -> {
			p.teleportTo(place.getX() - 15 + 0.5, place.getY(), place.getZ() + 12 + 0.5);
			Work.openPost(p, new BlockPos(place.getX() - 15, place.getY(), place.getZ() + 14));
			return 0;
		});
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof PostScreen), "The page of a post");
		shot(context, "work_post", false);
		click(context, 163, 113);
		context.waitTicks(8);
		check(on(server, p -> Works.of(p.level().getServer(), town.id()).post(new BlockPos(place.getX() - 15, place.getY(), place.getZ() + 14)).radius()) == 10, "Larger by a click");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		context.waitTicks(5);
		// Last, because the rewards for it fill the hotbar.
		StorageTest.house(server, on(server, p -> Works.of(p.level().getServer(), town.id()).desk().orElseThrow()), (p, item) -> store(p).stock().stream().filter(x -> x.one().is(item)).mapToInt(Store.Stock::count).sum());
	}

	private Store store(ServerPlayer p) {
		return Store.of(p.level(), Works.of(p.level().getServer(), town.id()));
	}

	private static int slot(ServerPlayer p, Item item) {
		for (int i = 0; i < 9; i++) {
			if (p.getInventory().getItem(i).is(item)) {
				return i;
			}
		}
		throw new AssertionError("No " + item + " in the hotbar");
	}

	private void hireAll(TestServerContext server) {
		on(server, p -> {
			List<Villager> free = new ArrayList<>(HomeVillages.people(p.level().getServer(), town.id()).stream().filter(v -> !v.isBaby() && !v.hasAttached(Work.WORKER)).toList());
			log(free.size() + " more can work");
			Object[][] jobs = {{Job.WOODCUTTER, Items.IRON_AXE, 400}, {Job.FISHER, Items.FISHING_ROD, 0}, {Job.HERDER, Items.SHEARS, 400}, {Job.GATHERER, Items.SHEARS, 400}, {Job.STOREKEEPER, Items.AIR, 0}, {Job.FARMER, Items.DIAMOND_HOE, 400},
				{Job.WOODCUTTER, Items.AIR, 0}};
			for (int i = 0; i < Math.min(jobs.length, free.size()); i++) {
				Job job = (Job) jobs[i][0];
				free.get(i).setAttached(Work.WORKER, new Worker(job, Map.of(job, (int) jobs[i][2]), false, -1));
				free.get(i).setAttached(Work.TOOL, new ItemStack((Item) jobs[i][1]));
				free.get(i).stopSleeping();
				free.get(i).teleportTo(place.getX() - 6 + 2 * i, place.getY(), place.getZ() + 4);
			}
			store(p).put(new ItemStack(Items.STONE_AXE));
			return 0;
		});
	}

	/** Only on request: everyone at work, from close by. */
	private void photo(ClientGameTestContext context, TestServerContext server) {
		hireAll(server);
		server.runCommand("time set 3500");
		server.runCommand("gamemode spectator @p");
		server.runCommand("tp @p " + place.getX() + " " + (place.getY() + 5) + " " + place.getZ());
		context.runOnClient(mc -> mc.options.fov().set(50));
		context.waitTicks(250);
		int n = on(server, p -> hands(p).size());
		for (int round = 0; round < 3; round++) {
			for (int i = 0; i < n; i++) {
				int who = i, side = round;
				String job = on(server, p -> {
					Villager v = hands(p).get(who);
					double turn = Math.toRadians(v.yBodyRot + (side == 1 ? -35 : 40));
					double cx = v.getX() - Math.sin(turn) * 4.5, cz = v.getZ() + Math.cos(turn) * 4.5;
					p.teleportTo(p.level(), cx, v.getY() + 0.3, cz, java.util.Set.of(), (float) Math.toDegrees(turn) + 180, 10, true);
					return v.getAttachedOrThrow(Work.WORKER).job().getSerializedName();
				});
				context.waitTicks(4);
				shot(context, "photo_" + job + "_" + who + "_" + round, true);
			}
			context.waitTicks(80);
		}
		int x = place.getX(), y = place.getY(), z = place.getZ();
		int[][] wide = {{x - 2, y + 7, z - 27, 25, 22}, {x + 4, y + 4, z - 22, 20, 14}, {x + 1, y + 1, z - 8, 0, 8}};
		for (int i = 0; i < wide.length; i++) {
			server.runCommand("tp @p " + wide[i][0] + " " + wide[i][1] + " " + wide[i][2] + " " + wide[i][3] + " " + wide[i][4]);
			context.waitTicks(30);
			shot(context, "photo_wide_" + i, true);
		}
		on(server, p -> {
			Object[][] all = {{Items.BIRCH_LOG, 212}, {Items.SPRUCE_LOG, 640}, {Items.CARROT, 318}, {Items.POTATO, 150}, {Items.COD, 41}, {Items.SALMON, 27}, {Items.EGG, 33}, {Items.LEATHER, 24}, {Items.BEEF, 58}, {Items.SWEET_BERRIES, 96},
				{Items.POPPY, 14}, {Items.OXEYE_DAISY, 21}, {Items.FEATHER, 47}, {Items.APPLE, 38}, {Items.STICK, 120}, {Items.COAL, 88}, {Items.RAIL, 30}, {Items.GLASS, 64}, {Items.LEAD, 5}, {Items.COMPASS, 1}, {Items.SUGAR_CANE, 77}, {Items.FLINT, 9}};
			for (Object[] o : all) {
				for (int left = (int) o[1]; left > 0; left -= 64) {
					store(p).put(new ItemStack((Item) o[0], Math.min(left, new ItemStack((Item) o[0]).getMaxStackSize())));
				}
			}
			Works works = Works.of(p.level().getServer(), town.id());
			for (Object[] o : new Object[][]{{Items.WHEAT, 128}, {Items.CARROT, 256}, {Items.OAK_LOG, 512}, {Items.COD, 32}, {Items.LEATHER, 64}, {Items.BREAD, 64}, {Items.SUGAR_CANE, 64}}) {
				works = works.order((Item) o[0], (int) o[1]);
			}
			works.save(p.level().getServer());
			return 0;
		});
		server.runCommand("gamemode survival @p");
		context.runOnClient(mc -> ClientPlayNetworking.send(new WorkPayloads.StoreAsk(WorkPayloads.StoreAsk.Wish.OPEN, ItemStack.EMPTY, 0)));
		context.waitTicks(10);
		context.getInput().setCursorPos(3, 3);
		context.waitTicks(3);
		shot(context, "photo_store", false);
		context.runOnClient(mc -> ClientPlayNetworking.send(new WorkPayloads.BoardAsk(Items.AIR, -1)));
		context.waitTicks(10);
		shot(context, "photo_board", false);
	}

	private void work(ClientGameTestContext context, TestServerContext server) {
		hireAll(server);
		int x = place.getX(), y = place.getY(), z = place.getZ();
		int[][] views = {{x - 15, y + 3, z - 6, 180, 20}, {x - 15, y + 3, z + 5, 0, 15}, {x + 5, y + 3, z - 6, -120, 15}, {x + 5, y + 4, z + 8, -50, 20}, {x, y + 3, z + 12, 0, 20}, {x, y + 9, z - 22, 0, 25}};
		server.runCommand("gamemode spectator @p");
		for (int i = 0; i < 12; i++) {
			int[] v = views[i % views.length];
			server.runCommand("tp @p " + v[0] + " " + v[1] + " " + v[2] + " " + v[3] + " " + v[4]);
			context.waitTicks(300);
			shot(context, "work_view_" + i, true);
			on(server, p -> {
				for (Villager w : hands(p)) {
					Worker me = w.getAttachedOrThrow(Work.WORKER);
					log("  " + People.of(w).fullName() + " " + me.job() + " xp " + me.xp() + " at " + w.blockPosition().subtract(place).toShortString() + ": " + Work.doing(w).getString() + " bag " + w.getAttachedOrElse(Work.BAG, List.of()));
				}
				return 0;
			});
		}
		tell(server);
		on(server, p -> {
			for (Villager w : hands(p)) {
				Worker me = w.getAttachedOrThrow(Work.WORKER);
				if (me.job() == Job.WOODCUTTER && me.xp(me.job()) == 0) {
					// In a forest of giants an apprentice finds no tree of their size.
					List<String> trees = trees(p.level());
					log("Trees left (place, size, fits an apprentice): " + trees);
					check(trees.stream().noneMatch(t -> t.endsWith("fits")), "A woodcutter without work, but there are trees: " + trees);
					continue;
				}
				check(me.xp(me.job()) > 0, "Everyone has done something: " + People.of(w).fullName() + " " + me);
			}
			return 0;
		});
		log("Server tick " + on(server, p -> p.level().getServer().getAverageTickTimeNanos() / 1e6) + " ms");
	}

	/** The trees around the woodcutters' posts, and whether an apprentice may fell them. */
	private List<String> trees(ServerLevel level) {
		List<String> all = new ArrayList<>();
		java.util.Set<BlockPos> seen = new java.util.HashSet<>();
		for (Works.Post post : Works.of(level.getServer(), town.id()).posts()) {
			if (post.job() != Job.WOODCUTTER) {
				continue;
			}
			int r = post.radius();
			for (BlockPos q : BlockPos.betweenClosed(post.pos().offset(-r, 0, -r), post.pos().offset(r, 0, r))) {
				BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q).below();
				if (!level.getBlockState(at).is(net.minecraft.tags.BlockTags.LOGS)) {
					continue;
				}
				while (level.getBlockState(at.below()).is(net.minecraft.tags.BlockTags.LOGS)) {
					at = at.below();
				}
				if (!net.livingseasons.worldgen.WorldgenBlocks.isNatural(level.getBlockState(at.below())) || Towns.inHouse(level, at) || !seen.add(at)) {
					continue;
				}
				var tree = TreeFelling.find(level, at, 60);
				all.add(at.subtract(place).toShortString() + " " + (tree.logs().length > 1 ? tree.logs().length + " fits" : tree.tooBig() ? "too big" : "no tree"));
			}
		}
		return all;
	}

	/** A mine and a smithy, with three miners and a smith: they dig, smelt, and look after the tools. */
	private void mine(ClientGameTestContext context, TestServerContext server) {
		int x = place.getX(), y = place.getY(), z = place.getZ();
		BlockPos top = on(server, p -> {
			ServerLevel level = p.level();
			// Over the field, whose place is flat.
			for (Object[] o : new Object[][]{{Plans.MINE, x - 2, z + 7}, {Plans.SMITHY, x - 15, z + 1}}) {
				BlockPos at = new BlockPos((int) o[1], y, (int) o[2]);
				ItemStack stack = new ItemStack((Item) o[0]);
				p.setPos(at.getX() + 0.5, y, at.getZ() - 2);
				p.setYRot(0);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
				var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at.below()), Direction.UP, at.below(), false);
				BlockPos shaft = VillageBuilder.shaft(level, town, at, Direction.SOUTH);
				if (o[0] == Plans.MINE) {
					// An old mineshaft would be in the way. Players just take another place.
					Mine there = new Mine(shaft, net.minecraft.world.level.block.Rotation.NONE, List.of());
					log("Below: " + there.refuse(level));
					var b = there.bounds(level);
					for (BlockPos q : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY() - 2, b.maxZ())) {
						if (!level.getBlockState(q).isAir() && !net.livingseasons.worldgen.WorldgenBlocks.isNatural(level.getBlockState(q))) {
							level.setBlockAndUpdate(q, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
						}
					}
				}
				log("Step " + net.livingseasons.people.Step.of(level, town) + ", house refused: " + VillageBuilder.refuse(level, o[0] == Plans.MINE ? VillageBuilder.What.MINE : VillageBuilder.What.SMITHY, town, at, Direction.SOUTH)
					+ ", mine refused: " + new Mine(shaft, net.minecraft.world.level.block.Rotation.NONE, List.of()).refuse(level));
				stack.useOn(new net.minecraft.world.item.context.UseOnContext(level, p, net.minecraft.world.InteractionHand.MAIN_HAND, stack, hit));
			}
			Works works = Works.of(level.getServer(), town.id());
			check(works.mines().size() == 1, "A mine from the plans: " + works.mines());
			check(works.posts().stream().anyMatch(q -> q.job() == Job.MINER && works.mine(q.pos()) != null) && works.posts().stream().anyMatch(q -> q.job() == Job.SMITH), "Both have a post: " + works.posts());
			List<Villager> free = new ArrayList<>(HomeVillages.people(level.getServer(), town.id()).stream().filter(v -> !v.isBaby()).toList());
			Object[][] jobs = {{Job.MINER, Items.DIAMOND_PICKAXE, 9000}, {Job.MINER, Items.IRON_PICKAXE, 400}, {Job.MINER, Items.AIR, 0}, {Job.SMITH, Items.AIR, 400}, {Job.FARMER, Items.AIR, 0}, {Job.WOODCUTTER, Items.IRON_AXE, 0}};
			for (int i = 0; i < jobs.length; i++) {
				Villager v = free.get(i);
				Job job = (Job) jobs[i][0];
				v.setAttached(Work.WORKER, new Worker(job, Map.of(job, (int) jobs[i][2]), false, -1));
				ItemStack tool = new ItemStack((Item) jobs[i][1]);
				if (job == Job.WOODCUTTER) {
					tool.setDamageValue(200);
				}
				v.setAttached(Work.TOOL, tool);
				v.stopSleeping();
				v.teleportTo(x - 6 + 2 * i, y, z + 4);
			}
			Store store = store(p);
			for (Object[] o : new Object[][]{{Items.RAW_IRON, 60}, {Items.COAL, 20}, {Items.OAK_LOG, 32}, {Items.BREAD, 64}, {Items.SAND, 32}}) {
				store.put(new ItemStack((Item) o[0], (int) o[1]));
			}
			works.order(Items.GLASS, 32).save(level.getServer());
			return works.mines().getFirst().top();
		});
		server.runCommand("gamemode spectator @p");
		int[][] outside = {{x + 7, y + 4, z + 2, 35, 15}, {x - 15, y + 3, z - 7, 0, 15}, {x + 12, y + 7, z + 4, 60, 25}};
		net.livingseasons.villagers.VillagerConfig.INSTANCE.workSpeed = Float.parseFloat(System.getenv().getOrDefault("LS_SPEED", "4"));
		int rounds = Integer.parseInt(System.getenv().getOrDefault("LS_ROUNDS", "14"));
		for (int i = 0; i < rounds; i++) {
			int[] v = outside[i % outside.length];
			server.runCommand("tp @p " + v[0] + " " + v[1] + " " + v[2] + " " + v[3] + " " + v[4]);
			server.runCommand("time set 2000");
			context.waitTicks(600);
			shot(context, "mine_out_" + i, true);
			on(server, p -> {
				Mine mine = Works.of(p.level().getServer(), town.id()).mines().getFirst();
				log("Round: " + mine.dug() + " of " + mine.levels(p.level()) + " levels");
				for (Villager w : hands(p)) {
					Worker me = w.getAttachedOrThrow(Work.WORKER);
					log("  " + People.of(w).fullName() + " " + me.job() + " xp " + me.xp() + " at " + w.blockPosition().subtract(mine.top()).toShortString() + ": " + Work.doing(w).getString() + " tool " + w.getAttachedOrElse(Work.TOOL, ItemStack.EMPTY)
						+ " bag " + w.getAttachedOrElse(Work.BAG, List.of()));
				}
				return 0;
			});
			for (int side = 0; side < 3; side++) {
				int who = side;
				on(server, p -> {
					Villager m = hands(p).stream().filter(h -> h.getAttachedOrThrow(Work.WORKER).job() == Job.MINER).toList().get(who);
					double turn = Math.toRadians(m.yBodyRot + 180);
					p.teleportTo(p.level(), m.getX() - Math.sin(turn) * 1.8, m.getY() + 0.6, m.getZ() + Math.cos(turn) * 1.8, java.util.Set.of(), m.yBodyRot, 15, true);
					return 0;
				});
				context.waitTicks(5);
				shot(context, "mine_in_" + i + "_" + side, true);
			}
		}
		tell(server);
		// Looking down the shaft, along the first level, and the page.
		String[] looks = {"tp @p %d %d %d -45 60".formatted(top.getX() - 2, top.getY() + 1, top.getZ() - 2), "tp @p %d %d %d 135 40".formatted(top.getX() + 2, top.getY() - 5, top.getZ() + 2), "tp @p %d %d %d -45 -50".formatted(top.getX() - 1, top.getY() - 11, top.getZ() - 1), "tp @p %d %d %d -90 5".formatted(top.getX() - 5, top.getY() - 11, top.getZ() - 5),
			"tp @p %d %d %d 0 5".formatted(top.getX() + 5, top.getY() - 11, top.getZ() - 5), "tp @p %d %d %d -45 20".formatted(top.getX() - 2, top.getY() - 11, top.getZ() - 2)};
		for (int i = 0; i < looks.length; i++) {
			server.runCommand(looks[i]);
			context.waitTicks(10);
			shot(context, "mine_look_" + i, true);
		}
		if (System.getenv("LS_BIG") != null) {
			portraits(context, server);
			int sx = x - 19, sz = z + 3;
			String[] smithy = {"tp @p %d %d %d -25 12".formatted(sx + 2, y + 1, sz - 5), "tp @p %d %d %d 25 15".formatted(sx + 8, y + 2, sz - 6), "tp @p %d.3 %d.2 %d.5 -50 20".formatted(sx + 1, y + 1, sz + 1)};
			for (int i = 0; i < 9; i++) {
				server.runCommand(smithy[i % 3]);
				context.waitTicks(40);
				shot(context, "photo_smithy_" + i, true);
			}
			String[] around = {"tp @p %d %d %d 140 12".formatted(top.getX() + 10, top.getY() + 4, top.getZ() + 12), "tp @p %d %d %d 35 25".formatted(top.getX() + 9, top.getY() + 5, top.getZ() - 10), "tp @p %d %d %d -140 10".formatted(top.getX() - 9, top.getY() + 3, top.getZ() + 11),
				"tp @p %d %d %d 180 35".formatted(top.getX(), top.getY() + 5, top.getZ() + 6)};
			for (int i = 0; i < around.length; i++) {
				server.runCommand(around[i]);
				context.waitTicks(20);
				shot(context, "photo_mine_" + i, true);
			}
		}
		server.runCommand("gamemode creative @p");
		on(server, p -> {
			BlockPos post = Works.of(p.level().getServer(), town.id()).posts().stream().filter(q -> q.job() == Job.MINER).findFirst().orElseThrow().pos();
			p.teleportTo(post.getX() + 0.5, post.getY(), post.getZ() - 1.5);
			Work.openPost(p, post);
			return 0;
		});
		context.waitTicks(10);
		shot(context, "mine_page", false);
		on(server, p -> {
			Mine mine = Works.of(p.level().getServer(), town.id()).mines().getFirst();
			check(mine.dug(0) > Mine.LOOP, "The shaft reaches the first level: " + mine.dug());
			check(store(p).count(Items.IRON_INGOT) > 0, "Iron from the smith");
			check(hands(p).stream().allMatch(w -> !w.getAttachedOrThrow(Work.WORKER).job().usesTool() || !w.getAttachedOrElse(Work.TOOL, ItemStack.EMPTY).isEmpty()), "Everyone has a tool from the smith");
			return 0;
		});
		log("Server tick " + on(server, p -> p.level().getServer().getAverageTickTimeNanos() / 1e6) + " ms");
	}

	/** Pictures of all buildings in the builder's book, drawn without a village. LS_STYLES: only these. */
	private void designs(ClientGameTestContext context) {
		List<String> styles = System.getenv("LS_STYLES") == null ? Blueprint.styles() : List.of(System.getenv("LS_STYLES").split(":"));
		int w = 192, h = 120;
		context.runOnClient(mc -> {
			Blueprint.Model[] models = Blueprint.Model.values();
			for (int page = 0; page * 11 < styles.size(); page++) {
				List<String> some = styles.subList(page * 11, Math.min(styles.size(), page * 11 + 11));
				var sheet = new java.awt.image.BufferedImage(w * models.length, h * some.size(), java.awt.image.BufferedImage.TYPE_INT_RGB);
				for (int row = 0; row < some.size(); row++) {
					for (Blueprint.Model model : models) {
						Blueprint print = new Blueprint(model, model.isHome() ? Blueprint.TRADES.get((row + model.ordinal()) % Blueprint.TRADES.size()) : "none", some.get(row), "", "", row);
						long start = System.nanoTime();
						int[] picture = net.livingseasons.client.people.BuildPages.paint(print, w, h);
						long ms = (System.nanoTime() - start) / 1000000;
						if (ms > 120) {
							log("Slow: " + print + " " + ms + " ms");
						}
						var drawing = print.drawing();
						if (row == 0 || model == Blueprint.Model.HALL) {
							StringBuilder costs = new StringBuilder();
							for (Blueprint.Stuff stuff : Blueprint.Stuff.values()) {
								costs.append(stuff).append(' ').append(drawing.cost(stuff, 1)).append("  ");
							}
							log(print.style() + " " + model + ": " + drawing.parts().size() + " blocks, " + java.util.Arrays.toString(drawing.bounds()) + " costs " + costs);
						}
						for (int i = 0; i < picture.length; i++) {
							sheet.setRGB(model.ordinal() * w + i % w, row * h + i / w, picture[i] >>> 24 == 0 ? 0xE6D3A8 : picture[i]);
						}
					}
				}
				try {
					java.nio.file.Path to = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("screenshots/designs_" + page + ".png");
					java.nio.file.Files.createDirectories(to.getParent());
					javax.imageio.ImageIO.write(sheet, "png", to.toFile());
				} catch (java.io.IOException e) {
					throw new AssertionError(e);
				}
			}
		});
	}

	private void aim(ClientGameTestContext context, Blueprint print, BlockPos at, Direction ahead) {
		context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.Aim(print, at, ahead, true)));
		context.waitTicks(8);
	}

	/** The builder's book, building sites, families that move in, and the border. */
	private void build(ClientGameTestContext context, TestServerContext server) {
		int x = place.getX(), y = place.getY(), z = place.getZ();
		net.livingseasons.villagers.VillagerConfig.INSTANCE.workSpeed = Float.parseFloat(System.getenv().getOrDefault("LS_SPEED", "4"));
		// Free ground instead of the field and the pond.
		for (String c : new String[]{"kill @e[type=!player,type=!villager,distance=..60]", "fill %d %d %d %d %d %d air".formatted(x - 24, y, z, x - 8, y + 10, z + 24), "fill %d %d %d %d %d %d air".formatted(x + 9, y, z, x + 23, y + 10, z + 24), "fill %d %d %d %d %d %d air".formatted(x - 7, y, z + 5, x + 8, y + 10, z + 24), "fill %d %d %d %d %d %d grass_block".formatted(x - 24, y - 3, z - 24, x + 23, y - 1, z + 24),
			"fill %d %d %d %d %d %d air".formatted(x - 24, y, z - 24, x - 8, y + 4, z), "tp @p %d %d %d 0 10".formatted(x, y + 1, z + 1)}) {
			server.runCommand(c);
		}
		String own = on(server, p -> Blueprint.style(p.level(), town));
		log("Style " + own + ", " + on(server, p -> Growth.of(p.level().getServer(), town.id())));
		// The page to grow.
		context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.GrowAsk(BuildPayloads.GrowAsk.Wish.OPEN)));
		context.waitTicks(15);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof net.livingseasons.client.people.GrowScreen), "The page to grow");
		shot(context, "build_grow_0", false);
		Blueprint home = new Blueprint(Blueprint.Model.SMALL_HOME, "none", own, "", "", 3);
		int before = on(server, p -> Towns.homes(p.level(), town)), people = on(server, p -> HomeVillages.people(p.level().getServer(), town.id()).size());
		server.runCommand("give @p livingseasons:builders_book");
		on(server, p -> {
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Builds.BOOK));
			return 0;
		});
		for (int i = 0; i < 5; i++) {
			context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.GrowAsk(BuildPayloads.GrowAsk.Wish.UP)));
			context.waitTicks(10);
			log("Now " + on(server, p -> Growth.of(p.level().getServer(), town.id()).step() + " " + Growth.of(p.level().getServer(), town.id()).border()));
		}
		context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.GrowAsk(BuildPayloads.GrowAsk.Wish.BORDER, x - 40, z - 40, x + 40, z + 40)));
		context.waitTicks(15);
		shot(context, "build_grow_1", false);
		check(on(server, p -> Growth.of(p.level().getServer(), town.id()).border().isInside(new BlockPos(x + 20, Growth.of(p.level().getServer(), town.id()).border().minY(), z + 20))), "The border goes around the new land");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		if (System.getenv().getOrDefault("LS_PART", "").equals("border")) {
			// The border across the open field, as Show Me draws it.
			context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.GrowAsk(BuildPayloads.GrowAsk.Wish.BORDER, x - 40, z - 40, x + 10, z + 12)));
			context.waitTicks(10);
			log("Border " + on(server, p -> Growth.of(p.level().getServer(), town.id()).border()) + " around " + place);
			context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.GrowAsk(BuildPayloads.GrowAsk.Wish.SHOW)));
			context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
			BoundingBox b = on(server, p -> Growth.of(p.level().getServer(), town.id()).border());
			int[] far = {b.maxZ() - z, x - b.minX(), z - b.minZ(), b.maxX() - x};
			int side = 0;
			for (int i = 1; i < 4; i++) {
				side = far[i] < far[side] ? i : side;
			}
			int[] out = new int[][]{{0, 1}, {-1, 0}, {0, -1}, {1, 0}}[side];
			int back = far[side] - 11;
			for (int[] v : new int[][]{{5, 20, 25}, {2, 6, -20}}) {
				server.runCommand("gamemode spectator @p");
				server.runCommand("tp @p %d %d %d %d %d".formatted(x + out[0] * back, y + v[0], z + out[1] * back, side * 90 + v[2], v[1]));
				context.waitTicks(45);
				shot(context, "border_" + v[0], true);
			}
			return;
		}
		// The book.
		context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.PlansAsk()));
		context.waitTicks(15);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof net.livingseasons.client.people.PlansScreen), "The book");
		shot(context, "build_book_0", false);
		int[][] clicks = {{71, 48}, {137, 69}, {115, 90}, {93, 90}, {27, 69}};
		for (int i = 0; i < clicks.length; i++) {
			click(context, clicks[i][0], clicks[i][1]);
			context.getInput().setCursorPos(3, 3);
			context.waitTicks(4);
			shot(context, "build_book_" + (i + 1), false);
		}
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		// See-through in the world.
		server.runCommand("tp @p %d %d %d 0 24".formatted(x - 14, y + 4, z - 7));
		context.runOnClient(mc -> net.livingseasons.client.people.BuildPages.choose(home));
		context.waitTicks(20);
		log("Preview: " + context.computeOnClient(mc -> net.livingseasons.client.people.BuildPages.preview()));
		check("".equals(context.computeOnClient(mc -> net.livingseasons.client.people.BuildPages.preview())), "It may stand there");
		shot(context, "build_ghost", false);
		if (System.getenv("LS_BIG") != null) {
			var mode = on(server, p -> p.gameMode.getGameModeForPlayer());
			server.runCommand("gamemode creative @p");
			on(server, p -> {
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				return 0;
			});
			for (int[] v : new int[][]{{-18, 7, -20, 0, 20}, {-26, 8, -18, -25, 20}, {-14, 6, -16, 0, 18}}) {
				server.runCommand("tp @p %d %d %d %d %d".formatted(x + v[0], y + v[1], z + v[2], v[3], v[4]));
				context.waitTicks(30);
				shot(context, "photo_ghost_" + v[2], true);
			}
			on(server, p -> {
				p.getAbilities().flying = false;
				p.onUpdateAbilities();
				return 0;
			});
			server.runCommand("gamemode " + mode.getName() + " @p");
		}
		server.runCommand("tp @p %d %d %d 0 24".formatted(x, y + 4, z - 18));
		context.waitTicks(20);
		check("in_the_way".equals(context.computeOnClient(mc -> net.livingseasons.client.people.BuildPages.preview())), "Not into the storehouse: " + context.computeOnClient(mc -> net.livingseasons.client.people.BuildPages.preview()));
		shot(context, "build_ghost_red", false);
		server.runCommand("tp @p %d %d %d 0 24".formatted(x - 14, y + 4, z - 7));
		context.waitTicks(20);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(10);
		check(on(server, p -> Plot.of(p.level().getServer(), town.id()).size()) == 1, "A building site by a click");
		Plot first = on(server, p -> Plot.of(p.level().getServer(), town.id()).getFirst());
		log("Site " + first.box() + " chest " + first.chest() + " around " + place);
		context.waitTicks(5);
		shot(context, "build_site_0", false);
		// Stopped again: everything as it was.
		server.runCommand("tp @p %d %d %d 0 24".formatted(first.chest().getX(), first.chest().getY() + 1, first.chest().getZ() - 2));
		context.waitTicks(5);
		context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.SiteAsk(first.chest(), BuildPayloads.SiteAsk.Wish.STOP)));
		context.waitTicks(10);
		check(on(server, p -> Plot.of(p.level().getServer(), town.id()).isEmpty() && p.level().getBlockState(first.chest()).isAir()), "Stopped");
		// Now for real, with three builders.
		Object[][] all = {{home, x - 14, z + 3}, {new Blueprint(Blueprint.Model.WELL, "none", own, "", "", 1), x - 1, z + 9}, {new Blueprint(Blueprint.Model.LARGE_HOME, "librarian", own, "", "blue", 5), x + 12, z + 3}};
		for (Object[] o : all) {
			server.runCommand("tp @p %d %d %d 0 24".formatted((int) o[1], y + 1, (int) o[2] - 3));
			context.waitTicks(3);
			aim(context, (Blueprint) o[0], new BlockPos((int) o[1], y, (int) o[2]), Direction.SOUTH);
			log("Begun, now " + on(server, p -> Plot.of(p.level().getServer(), town.id()).stream().map(q -> q.spot().print().model() + " " + q.box()).toList()));
		}
		check(on(server, p -> Plot.of(p.level().getServer(), town.id()).size()) == 3, "Three building sites");
		on(server, p -> {
			Store store = store(p);
			for (Object[] o : new Object[][]{{Items.OAK_LOG, 192}, {Items.COBBLESTONE, 256}, {Items.BREAD, 64}, {Items.SAND, 32}, {net.minecraft.world.level.block.Blocks.WOOL.white().asItem(), 24}, {Items.IRON_INGOT, 20}}) {
				for (int n = (int) o[1]; n > 0; n -= 64) {
					store.put(new ItemStack((Item) o[0], Math.min(n, 64)));
				}
			}
			List<Villager> free = new ArrayList<>(HomeVillages.people(p.level().getServer(), town.id()).stream().filter(v -> !v.isBaby() && !Mayors.isMayor(v)).toList());
			Object[][] jobs = {{Items.DIAMOND_AXE, 9000}, {Items.IRON_AXE, 400}, {Items.AIR, 0}};
			for (int i = 0; i < jobs.length; i++) {
				Villager v = free.get(i);
				v.setAttached(Work.WORKER, new Worker(Job.BUILDER, Map.of(Job.BUILDER, (int) jobs[i][1]), false, -1));
				v.setAttached(Work.TOOL, new ItemStack((Item) jobs[i][0]));
				v.stopSleeping();
				v.teleportTo(x - 6 + 2 * i, y, z + 6);
			}
			return 0;
		});
		server.runCommand("give @p oak_log 256");
		server.runCommand("give @p cobblestone 640");
		int[][] views = {{x - 21, y + 7, z - 9, -28, 20}, {x + 21, y + 9, z - 10, 32, 24}, {x, y + 20, z - 9, 0, 45}};
		if (System.getenv("LS_BIG") != null) {
			views = new int[][]{{x - 27, y + 6, z - 5, -48, 14}, {x + 26, y + 7, z - 6, 42, 14}, {x - 4, y + 9, z + 23, 145, 25}};
		}
		int rounds = Integer.parseInt(System.getenv().getOrDefault("LS_ROUNDS", "14"));
		for (int i = 0; i < rounds && !on(server, p -> Plot.of(p.level().getServer(), town.id()).isEmpty()); i++) {
			int[] v = views[i % views.length];
			server.runCommand("gamemode spectator @p");
			server.runCommand("tp @p " + v[0] + " " + v[1] + " " + v[2] + " " + v[3] + " " + v[4]);
			server.runCommand("time set 2000");
			context.waitTicks(i < 4 || System.getenv("LS_BIG") != null ? 160 : 400);
			shot(context, "build_view_" + (i < 10 ? "0" : "") + i, true);
			on(server, p -> {
				for (Plot q : Plot.of(p.level().getServer(), town.id())) {
					log("Round: " + q.spot().print().model() + " " + q.done() + "% lacks " + java.util.Arrays.stream(Blueprint.Stuff.values()).map(q::lacks).toList());
				}
				for (Villager w : hands(p)) {
					log("  " + People.of(w).fullName() + " at " + w.blockPosition().subtract(place).toShortString() + ": " + Work.doing(w).getString() + " xp " + w.getAttachedOrThrow(Work.WORKER).xp());
				}
				return 0;
			});
			if (i == 3) {
				List<Plot> left = on(server, p -> Plot.of(p.level().getServer(), town.id()));
				Plot site = left.getLast();
				server.runCommand("gamemode survival @p");
				server.runCommand("tp @p %d %d %d 0 24".formatted(site.chest().getX(), site.chest().getY(), site.chest().getZ() - 2));
				context.waitTicks(10);
				shot(context, "build_chest", false);
				context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
				context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.SiteAsk(site.chest(), BuildPayloads.SiteAsk.Wish.OPEN)));
				context.waitTicks(10);
				check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof net.livingseasons.client.people.SiteScreen), "The page of a building site");
				shot(context, "build_page_0", false);
				click(context, 290, 176);
				context.waitTicks(10);
				shot(context, "build_page_1", false);
				check(on(server, p -> Plot.at(p.level().getServer(), site.chest()).lacks(Blueprint.Stuff.WOOD)) == 0, "All the wood given by a click");
				context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
			}
		}
		check(on(server, p -> Plot.of(p.level().getServer(), town.id()).isEmpty()), "All is built");
		check(on(server, p -> Towns.homes(p.level(), town)) == before + 2, "Two homes more than " + before);
		int now = on(server, p -> HomeVillages.people(p.level().getServer(), town.id()).size());
		check(now >= people + 4, "Two families moved in: " + people + " then " + now);
		log("People " + people + " then " + now + ", " + on(server, p -> Growth.of(p.level().getServer(), town.id()).has(p.level(), town)));
		for (int i = 0; i < views.length; i++) {
			server.runCommand("gamemode spectator @p");
			server.runCommand("tp @p " + views[i][0] + " " + views[i][1] + " " + views[i][2] + " " + views[i][3] + " " + views[i][4]);
			context.waitTicks(30);
			shot(context, "build_done_" + i, true);
		}
		server.runCommand("gamemode creative @p");
		// The worker's page with all jobs, and the map once more.
		int id = on(server, p -> {
			Villager v = hands(p).getFirst();
			p.teleportTo(v.getX(), v.getY(), v.getZ() + 1);
			return v.getId();
		});
		context.runOnClient(mc -> ClientPlayNetworking.send(new WorkPayloads.WorkerAsk(id, WorkPayloads.WorkerAsk.Wish.OPEN, 0)));
		context.waitTicks(10);
		shot(context, "build_worker", false);
		context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.GrowAsk(BuildPayloads.GrowAsk.Wish.OPEN)));
		context.waitTicks(15);
		shot(context, "build_grow_2", false);
		context.runOnClient(mc -> ClientPlayNetworking.send(new BuildPayloads.GrowAsk(BuildPayloads.GrowAsk.Wish.SHOW)));
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		on(server, p -> {
			BoundingBox b = Growth.of(p.level().getServer(), town.id()).border();
			int bx = b.maxX() - 12, bz = z;
			p.teleportTo(p.level(), bx, p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) + 3, bz, java.util.Set.of(), -70, 15, true);
			return 0;
		});
		context.waitTicks(45);
		shot(context, "build_border", true);
		log("Server tick " + on(server, p -> p.level().getServer().getAverageTickTimeNanos() / 1e6) + " ms");
	}

	/** Every miner from the side, from where nothing is in the way. */
	private void portraits(ClientGameTestContext context, TestServerContext server) {
		net.livingseasons.villagers.VillagerConfig.INSTANCE.workSpeed = 1;
		context.runOnClient(mc -> mc.options.fov().set(60));
		for (int round = 0; round < 5; round++) {
			for (int n = 0; n < 4; n++) {
				int who = n;
				boolean seen = on(server, p -> {
					List<Villager> all = hands(p).stream().filter(h -> h.getAttachedOrThrow(Work.WORKER).job() == (who < 3 ? Job.MINER : Job.SMITH)).toList();
					if (who % 3 >= all.size()) {
						return false;
					}
					Villager m = all.get(who % 3);
					for (int turn : new int[]{45, -45, 75, -75, 110, -110, 150, -150}) {
						for (double far = 3; far > 1.4; far -= 0.5) {
							double a = Math.toRadians(m.yBodyRot + turn);
							var eye = m.getEyePosition().add(-Math.sin(a) * far, 0.5, Math.cos(a) * far);
							var hit = p.level().clip(new net.minecraft.world.level.ClipContext(m.getEyePosition(), eye.add(-Math.sin(a) * 0.4, 0, Math.cos(a) * 0.4), net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, m));
							if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
								p.teleportTo(p.level(), eye.x, eye.y - p.getEyeHeight(), eye.z, java.util.Set.of(), (float) Math.toDegrees(a) + 180, 15, true);
								return true;
							}
						}
					}
					return false;
				});
				if (seen) {
					context.waitTicks(4);
					shot(context, "photo_" + (n < 3 ? "miner_" + n : "smith") + "_" + round, true);
				}
			}
			context.waitTicks(100);
		}
		context.runOnClient(mc -> mc.options.fov().set(70));
	}

	private void away(ClientGameTestContext context, TestServerContext server) {
		int before = on(server, p -> store(p).all());
		List<Integer> xp = on(server, p -> hands(p).stream().map(v -> v.getAttachedOrThrow(Work.WORKER).xp().values().stream().mapToInt(i -> i).sum()).toList());
		server.runCommand("tp @p " + (place.getX() + 900) + " 160 " + place.getZ());
		context.waitTicks(1800);
		int after = on(server, p -> Store.of(p.level(), Works.of(p.level().getServer(), town.id())) == null ? -1 : store(p).all());
		List<Integer> more = on(server, p -> hands(p).stream().map(v -> v.getAttachedOrThrow(Work.WORKER).xp().values().stream().mapToInt(i -> i).sum()).toList());
		log("Far away: " + before + " things, then " + after + "; experience " + xp + " then " + more + "; server tick " + on(server, p -> p.level().getServer().getAverageTickTimeNanos() / 1e6) + " ms");
		check(!xp.equals(more), "Work goes on while the player is far away");
		tell(server);
	}

	private void tell(TestServerContext server) {
		log("In the storehouse: " + on(server, p -> store(p).stock().stream().map(s -> s.count() + " " + s.one().getHoverName().getString()).toList()));
	}

	// --- Helpers ---

	private static void shot(ClientGameTestContext context, String name, boolean clean) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		if (clean) {
			context.getInput().pressKey(InputConstants.KEY_F1);
			context.waitTicks(3);
		}
		context.takeScreenshot(name);
		if (clean) {
			context.getInput().pressKey(InputConstants.KEY_F1);
			context.waitTicks(2);
		}
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
			double scale = Math.min(1, Math.min((w - 4) / 400.0, (h - 4) / 228.0)), gui = mc.getWindow().getScreenWidth() / (double) w;
			return new double[]{((w - 400 * scale) / 2 + x * scale) * gui, ((h - 228 * scale) / 2 + y * scale) * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[WorkTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
