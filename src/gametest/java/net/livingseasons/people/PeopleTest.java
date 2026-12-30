package net.livingseasons.people;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.people.HomeScreen;
import net.livingseasons.client.people.PeopleClient;
import net.livingseasons.client.people.PersonScreen;
import net.livingseasons.test.TestCompat;
import net.livingseasons.band.Ally;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Role;
import net.livingseasons.story.Stories;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.villagers.Towns;
import net.livingseasons.worldgen.villages.Blueprint;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.Villages;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.function.Function;

/** The people of a real village: families, talking, a home that goes on without its player, a camp, and the first companion. LS_PART picks one. */
public class PeopleTest implements FabricClientGameTest {
	private BlockPos village;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String part = System.getenv("LS_PART"); // looks, talk, home, farms, camp or companion
		net.livingseasons.worldgen.villages.VillageStructure.only(System.getenv("LS_SIZE"));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 2000", "weather clear", "season set " + System.getenv().getOrDefault("LS_SEASON", "summer"), "difficulty normal",
				"gamemode spectator @p"}) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			if (System.getenv("LS_BIG") != null) {
				context.getInput().resizeWindow(1280, 720);
			}
			if (part == null || part.equals("looks")) {
				looks(context, server);
			}
			arrive(context, server);
			if (part == null || part.equals("companion")) {
				companion(context, server);
			}
			if (part == null || part.equals("families") || part.equals("talk")) {
				families(context, server);
			}
			if (part == null || part.equals("talk")) {
				talk(context, server);
			}
			if (part == null || part.equals("home")) {
				home(context, server);
			}
			if (part == null || part.equals("farms")) {
				farms(context, server);
			}
			if (part == null || part.equals("hearts")) {
				hearts(context, server);
			}
			if ("photo".equals(part)) {
				photo(context, server);
			}
			if (part == null || part.equals("camp")) {
				camp(context, server);
			}
		}
		log("All done");
	}

	/** Couples and children of all kinds, side by side. */
	private void looks(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tp @p 0 200 0");
		context.waitTicks(40);
		server.runCommand("fill -14 199 -8 14 199 12 grass_block");
		server.runCommand("fill -14 200 9 14 206 9 stripped_spruce_log");
		String[] jobs = {"none", "farmer", "librarian", "weaponsmith", "fisherman", "none", "cleric"};
		on(server, p -> {
			ServerLevel level = p.level();
			Folk[] folks = Folk.values();
			for (int row = 0; row < 3; row++) {
				for (int i = 0; i < 7; i++) {
					List<Villager> house = new java.util.ArrayList<>();
					int children = row == 0 ? 1 : 0;
					for (int n = 0; n < 2 + children; n++) {
						house.add((Villager) net.minecraft.world.entity.EntityTypes.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT));
					}
					People.settle(house, children, folks[i], net.minecraft.util.RandomSource.create(row * 100 + i * 7L));
					for (int n = 0; n < house.size(); n++) {
						Villager v = house.get(n);
						v.snapTo(-12 + i * 4 + (n == 1 ? 1.2 : n == 2 ? 0.6 : 0) + 0.5, 200, row * 3 + (n == 2 ? -0.8 : 0) + 0.5, 180, 0);
						v.setYHeadRot(180);
						v.setYBodyRot(180);
						v.setNoAi(true);
						String job = jobs[(i + row * 2 + n * 3) % jobs.length];
						if (n < 2 && row > 0) {
							v.setVillagerData(v.getVillagerData().withProfession(level.registryAccess(), net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.VILLAGER_PROFESSION, net.minecraft.resources.Identifier.withDefaultNamespace(job))));
						}
						level.addFreshEntity(v);
					}
				}
			}
			return 0;
		});
		for (int[] at : new int[][]{{-8, -4}, {4, -4}, {-6, -3}, {8, -3}}) {
			server.runCommand("tp @p " + at[0] + " 200.6 " + at[1] + " 0 6");
			context.waitTicks(20);
			shot(context, "people_looks_" + at[0], true);
		}
		server.runCommand("tp @p 0 200.6 14 180 6");
		context.waitTicks(4);
		server.runCommand("fill -14 200 9 14 206 9 air");
		context.waitTicks(20);
		shot(context, "people_looks_back", true);
		server.runCommand("kill @e[type=villager]");
	}

	private void arrive(ClientGameTestContext context, TestServerContext server) {
		village = on(server, p -> p.level().findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 50, false));
		check(village != null, "No village near the start");
		server.runCommand("gamemode spectator @p");
		server.runCommand("tp @p " + village.getX() + " 140 " + village.getZ());
		context.waitTicks(160);
		server.runCommand("effect give @p resistance infinite 5 true");
		ground(context, server, village.getX() + 3, village.getZ() + 3);
		server.runCommand("gamemode survival @p");
		context.waitTicks(40);
		check(town(server) != null, "This must be a village");
		context.runOnClient(mc -> mc.options.renderDistance().set("farms".equals(System.getenv("LS_PART")) ? 6 : 12));
		context.waitTicks(100);
	}

	private static void ground(ClientGameTestContext context, TestServerContext server, int x, int z) {
		int y = on(server, p -> p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
		server.runCommand("tp @p " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 30 5");
		context.waitTicks(5);
	}

	private static Town town(TestServerContext server) {
		return on(server, p -> Towns.at(p.level(), p.blockPosition()));
	}

	private static List<Villager> all(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(160, 60, 160));
	}

	private void families(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			List<Villager> all = all(p);
			long couples = all.stream().filter(v -> People.of(v) != null && People.of(v).partner().isPresent()).count() / 2, children = all.stream().filter(Villager::isBaby).count();
			long strangers = all.stream().filter(v -> People.of(v) == null).count();
			log("Village " + Towns.at(p.level(), p.blockPosition()).name() + ": " + Towns.homes(p.level(), Towns.at(p.level(), p.blockPosition())) + " homes, " + all.size() + " people, " + couples + " couples, " + children + " children, " + strangers + " without a name");
			all.stream().limit(12).forEach(v -> log("  " + People.of(v)));
			check(all.size() > 3 && couples > 0 && strangers == 0, "Everyone is someone, and most live as couples");
			for (Villager v : all) {
				Person who = People.of(v);
				if (who.partner().isPresent()) {
					Villager w = People.find(p.level(), who.partner().get());
					check(w != null && People.of(w).family().equals(who.family()) && People.of(w).woman() != who.woman(), "A couple shares its name: " + who);
				}
			}
			// A baby takes after its parents.
			Villager one = all.stream().filter(v -> People.of(v).partner().isPresent()).findFirst().orElseThrow(), other = People.find(p.level(), People.of(one).partner().get());
			Villager child = one.getBreedOffspring(p.level(), other);
			check(People.of(child) != null && People.of(child).family().equals(People.of(one).family()) && !People.of(child).mother().isEmpty(), "A child knows its parents: " + People.of(child));
			return 0;
		});
		server.runCommand("time set 11500");
		context.waitTicks(300);
		shot(context, "people_village", true);
		server.runCommand("time set 2000");
	}

	/** Someone right in front of the player. */
	private static Person stand(ClientGameTestContext context, TestServerContext server, String job, boolean child) {
		server.runCommand("execute at @p run kill @e[type=villager,tag=stage]");
		Person who = on(server, p -> {
			BlockPos at = p.blockPosition();
			ServerLevel level = p.level();
			List<Villager> house = new java.util.ArrayList<>();
			for (int n = 0; n < 3; n++) {
				house.add((Villager) net.minecraft.world.entity.EntityTypes.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT));
			}
			People.settle(house, 1, Folk.NORTH, net.minecraft.util.RandomSource.create(5));
			for (int n = 0; n < 3; n++) {
				Villager v = house.get(n);
				boolean front = child ? n == 2 : n == 0;
				v.snapTo(at.getX() + 0.5 + (front ? 0 : 3 + n), at.getY(), at.getZ() + 2.5, 180, 0);
				v.setNoAi(true);
				v.addTag("stage");
				if (n < 2) {
					v.setVillagerData(v.getVillagerData().withLevel(2).withProfession(level.registryAccess(), net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.VILLAGER_PROFESSION, net.minecraft.resources.Identifier.withDefaultNamespace(job))));
				}
				level.addFreshEntity(v);
			}
			return People.of(house.get(child ? 2 : 0));
		});
		double y = child ? 28 : 8;
		server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 " + y);
		context.waitTicks(20);
		return who;
	}

	private static Villager front(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(6), v -> v.entityTags().contains("stage")).stream().min(java.util.Comparator.comparingDouble(v -> v.distanceToSqr(p))).orElseThrow();
	}

	private void talk(ClientGameTestContext context, TestServerContext server) {
		Town town = town(server);
		int x = town.center().getX(), y = town.center().getY() + 20, z = town.center().getZ();
		server.runCommand("fill " + (x - 9) + " " + (y - 1) + " " + (z - 9) + " " + (x + 9) + " " + (y - 1) + " " + (z + 9) + " grass_block");
		server.runCommand("tp @p " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 0 10");
		context.waitTicks(20);
		Person who = stand(context, server, "farmer", false);
		shot(context, "people_name", false);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof MerchantScreen), "Someone with a job still trades first");
		shot(context, "people_trade", false);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(5);
		sneakClick(context);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof PersonScreen), "A click while sneaking begins a talk");
		context.waitTicks(10);
		shot(context, "people_talk", false);
		int before = on(server, p -> People.of(front(p)).mood());
		say(context, 0);
		check(on(server, p -> People.of(front(p)).mood()) > before, "A talk cheers people up");
		say(context, 1);
		shot(context, "people_joke", false);
		say(context, 2);
		shot(context, "people_news", false);
		int glad = on(server, p -> {
			net.livingseasons.villagers.Renown.Entry e = Villages.renown(p).get(town.id());
			return e.points();
		});
		// Every wish is in the bag, as nobody knows which it is.
		for (String s : "apple bread cookie pumpkin_pie cake honey_bottle sweet_berries baked_potato cooked_salmon poppy cornflower oxeye_daisy sunflower book lantern painting flower_pot item_frame clock leather_boots".split(" ")) {
			server.runCommand("give @p " + s);
		}
		context.waitTicks(5);
		say(context, 3);
		shot(context, "people_wish", false);
		check(on(server, p -> Villages.renown(p).get(town.id()).points()) > glad, "A wish that comes true is a good deed");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		stand(context, server, "none", true);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof PersonScreen), "Children talk at any click");
		shot(context, "people_child", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		server.runCommand("kill @e[tag=stage]");
		log("Talked with " + who.fullName());
	}

	private static void sneakClick(ClientGameTestContext context) {
		context.getInput().holdKey(o -> o.keyShift);
		context.waitTicks(4);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(6);
		context.getInput().releaseKey(o -> o.keyShift);
		context.waitTicks(4);
	}

	private static void say(ClientGameTestContext context, int line) {
		click(context, 290, 109 + line * 17);
		context.waitTicks(6);
	}

	private void home(ClientGameTestContext context, TestServerContext server) {
		Town town = town(server);
		context.runOnClient(mc -> PeopleClient.ask(PeoplePayloads.HomeAsk.Wish.OPEN));
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof HomeScreen), "The page of the village");
		shot(context, "people_home_stranger", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		askMayor(context, server, town);
		shot(context, "people_mayor_no", false);
		check(on(server, p -> HomeVillages.of(p)) == null, "A stranger can't move in");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		on(server, p -> {
			Villages.founder(p, town, 950);
			return 0;
		});
		context.runOnClient(mc -> PeopleClient.ask(PeoplePayloads.HomeAsk.Wish.OPEN));
		context.waitTicks(10);
		shot(context, "people_home_hero", false);
		click(context, 101, 195);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) == null), "The button looks for the mayor");
		check(on(server, p -> HomeVillages.of(p)) == null, "Only the mayor lets you in");
		context.takeScreenshot("people_mayor_found");
		askMayor(context, server, town);
		shot(context, "people_mayor_yes", false);
		check(on(server, p -> HomeVillages.of(p)) != null, "A hero can");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		context.runOnClient(mc -> PeopleClient.ask(PeoplePayloads.HomeAsk.Wish.OPEN));
		context.waitTicks(10);
		shot(context, "people_home_yours", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		context.waitTicks(120);
		int people = on(server, p -> {
			// Someone from the wild outside may be in view too.
			List<Villager> here = all(p).stream().filter(v -> Towns.at(p.level(), v.blockPosition()) != null || HomeVillages.isCitizen(v)).toList();
			long listed = here.stream().filter(HomeVillages::isCitizen).count();
			log(listed + " of " + here.size() + " belong to the village, and " + (all(p).size() - here.size()) + " live outside");
			here.stream().filter(v -> !HomeVillages.isCitizen(v)).forEach(v -> log("  not " + People.of(v) + " at " + v.blockPosition()));
			check(listed == here.size(), "All who live there are on the list");
			return (int) listed;
		});
		// Beaten, but not dead. Not even by a zombie.
		java.util.UUID hurt = on(server, p -> {
			Villager v = all(p).stream().filter(w -> !w.isBaby() && HomeVillages.isCitizen(w)).findFirst().orElseThrow();
			net.minecraft.world.entity.monster.zombie.Zombie zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
			v.hurtServer(p.level(), p.damageSources().mobAttack(zombie), 1000);
			check(v.isAlive() && v.isInvulnerable() && v.hasAttached(People.RESTS), "Someone of the list rests instead of dying");
			log(People.of(v).fullName() + " rests, asleep: " + v.isSleeping());
			return v.getUUID();
		});
		context.waitTicks(20);
		on(server, p -> {
			Villager v = People.find(p.level(), hurt);
			v.setAttached(People.RESTS, p.level().getGameTime() - 1);
			return 0;
		});
		context.waitTicks(30);
		check(on(server, p -> {
			Villager v = People.find(p.level(), hurt);
			return !v.isNoAi() && !v.isInvulnerable() && v.getHealth() == v.getMaxHealth();
		}), "And gets up again");
		// Taken off the list, someone dies as in the game.
		check(on(server, p -> {
			Villager v = People.find(p.level(), hurt);
			HomeVillages.list(p, v, false);
			v.setInvulnerableTime(0);
			v.hurtServer(p.level(), p.damageSources().generic(), 1000);
			return !v.isAlive();
		}), "Whoever is off the list keeps the rules of the game");
		// Far away, life goes on.
		server.runCommand("gamemode spectator @p");
		server.runCommand("tp @p " + (town.center().getX() + 6000) + " 160 " + town.center().getZ());
		context.waitTicks(300);
		ChunkPos middle = ChunkPos.containing(town.center());
		long[] at = on(server, p -> new long[]{p.level().getChunkSource().getLoadedChunksCount(), folk(p, town).size(), folk(p, town).stream().mapToLong(v -> v.tickCount).sum()});
		check(on(server, p -> p.level().isPositionEntityTicking(town.center())), "The village must run at " + middle);
		check(at[1] >= people - 2, "Its people are still there: " + at[1] + " of " + people);
		long start = System.nanoTime();
		context.waitTicks(100);
		long after = on(server, p -> folk(p, town).stream().mapToLong(v -> v.tickCount).sum());
		log("Far away: " + at[0] + " chunks loaded, its " + at[1] + " people lived " + (after - at[2]) + " ticks in 100, server tick " + on(server, p -> p.level().getServer().getAverageTickTimeNanos() / 1e6) + " ms");
		check(after - at[2] >= at[1] * 80, "They must live on");
		if (System.getenv("LS_SIZE") != null) {
			// How much of it is the thinking of its people?
			for (int pace : new int[]{1, 4, 0}) {
				on(server, p -> {
					HomeVillages.pace = Math.max(1, pace);
					folk(p, town).forEach(v -> v.setNoAi(pace == 0));
					return 0;
				});
				context.waitTicks(220);
				log((pace == 0 ? "Its people stand still" : "They think every " + pace + " ticks") + ": server tick " + on(server, p -> p.level().getServer().getAverageTickTimeNanos() / 1e6) + " ms");
			}
			HomeVillages.pace = 4;
			on(server, p -> {
				folk(p, town).forEach(v -> v.setNoAi(false));
				return 0;
			});
		}
		context.runOnClient(mc -> PeopleClient.ask(PeoplePayloads.HomeAsk.Wish.OPEN));
		context.waitTicks(10);
		shot(context, "people_home_far", false);
		click(context, 143, 195);
		click(context, 143, 195);
		context.waitTicks(10);
		check(on(server, p -> HomeVillages.of(p)) == null, "Moved out after a second click");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		context.waitTicks(300);
		check(!on(server, p -> p.level().isPositionEntityTicking(town.center())), "Nobody's village sleeps again");
		log("Without a home: " + on(server, p -> p.level().getChunkSource().getLoadedChunksCount() + " chunks loaded, server tick " + p.level().getServer().getAverageTickTimeNanos() / 1e6 + " ms"));
	}

	private static void ask(ClientGameTestContext context, FamilyPayloads.FamilyAsk.Wish wish, int one, int other) {
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new FamilyPayloads.FamilyAsk(wish, one, other)));
		context.waitTicks(10);
	}

	/** A school high above the village, with children in it. */
	private void school(ClientGameTestContext context, TestServerContext server, Town town) {
		server.runCommand("gamemode spectator @p");
		server.runCommand("time set 3000");
		int x = town.center().getX(), y = 180, z = town.center().getZ();
		server.runCommand("fill " + (x - 28) + " " + (y - 1) + " " + (z - 28) + " " + (x + 28) + " " + (y - 1) + " " + (z + 28) + " grass_block");
		BlockPos in = on(server, p -> {
			var spot = new Blueprint(Blueprint.Model.SCHOOL, "none", Blueprint.style(p.level(), town), "", "", 0).spot(p.level(), new BlockPos(x, y, z), net.minecraft.core.Direction.SOUTH);
			spot.print().drawing().parts().forEach(part -> p.level().setBlock(spot.turned(part.pos()), spot.turned(part.state()), 18));
			var box = spot.box();
			log("School " + box + ", chest at " + spot.origin());
			for (int i = 0; i < 6; i++) {
				List<Villager> one = List.of((Villager) net.minecraft.world.entity.EntityTypes.VILLAGER.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT));
				People.settle(one, 0, Folk.NORTH, net.minecraft.util.RandomSource.create(i * 31L));
				Villager v = one.getFirst();
				if (i > 0) {
					v.setAge(-20000);
				}
				BlockPos at = spot.turned(i == 0 ? new BlockPos(4, 1, 10) : new BlockPos(i % 2 == 0 ? 2 : 6, 1, i < 3 ? 2 : i < 5 ? 4 : 6));
				BlockPos to = spot.turned(i == 0 ? new BlockPos(4, 1, 2) : new BlockPos(4, 1, 9));
				float yaw = (float) Math.toDegrees(Math.atan2(at.getX() - to.getX(), to.getZ() - at.getZ()));
				v.snapTo(at.getX() + 0.5, at.getY() + (i == 0 ? 0 : 0.5), at.getZ() + 0.5, yaw, 0);
				v.setYHeadRot(yaw);
				v.setYBodyRot(yaw);
				v.setNoAi(true);
				p.level().addFreshEntity(v);
			}
			BlockPos eye = spot.turned(new BlockPos(7, 1, 8)), at = spot.turned(new BlockPos(2, 1, 3));
			p.teleportTo(eye.getX() + 0.5, eye.getY() + 1.6, eye.getZ() + 0.5);
			p.setYRot((float) Math.toDegrees(Math.atan2(eye.getX() - at.getX(), at.getZ() - eye.getZ())));
			return box.getCenter();
		});
		float yaw = on(server, p -> p.getYRot());
		server.runCommand("execute as @p at @s run tp @s ~ ~ ~ " + yaw + " 24");
		context.waitTicks(80);
		shot(context, "people_school_inside", true);
		for (int[] d : new int[][]{{15, 15, 135}, {-15, 15, -135}, {-15, -15, -45}, {15, -15, 45}}) {
			server.runCommand("tp @p " + (in.getX() + d[0]) + " " + (y + 11) + " " + (in.getZ() + d[1]) + " " + d[2] + " 12");
			context.waitTicks(30);
			shot(context, "people_school_" + d[2], true);
		}
	}

	/** Two meet, marry, have a baby, and the child learns and grows up. */
	private void hearts(ClientGameTestContext context, TestServerContext server) {
		net.livingseasons.villagers.VillagerConfig config = net.livingseasons.villagers.VillagerConfig.INSTANCE;
		Town town = town(server);
		String id = town.id();
		String answer = on(server, p -> {
			Villages.founder(p, town, 950);
			return HomeVillages.of(p) != null ? "yes" : HomeVillages.request(p, town);
		});
		check(answer.equals("yes"), "Moved in: " + answer);
		context.waitTicks(120);
		check(on(server, p -> {
			List<Villager> people = HomeVillages.people(p.level().getServer(), id).stream().filter(v -> !v.isBaby() && !v.isSleeping()).toList();
			people.forEach(v -> v.getInventory().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 24)));
			long ready = people.stream().filter(Villager::canBreed).peek(v -> log("  " + People.of(v).fullName() + " at " + v.position() + ", on the ground " + v.onGround() + ", on " + p.level().getBlockState(v.blockPosition().below()) + " in " + p.level().getBlockState(v.blockPosition()))).count();
			log("With bread, " + ready + " of " + people.size() + " would have children as in the game");
			people.forEach(v -> v.getInventory().clearContent());
			return ready;
		}) == 0, "The people of the village don't breed as the game's do");
		// Six newcomers: three women and three men.
		int[] ids = on(server, p -> {
			int[] out = new int[6];
			int women = 0, men = 0;
			while (women + men < 6) {
				Villager v = (Villager) net.minecraft.world.entity.EntityTypes.VILLAGER.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
				v.snapTo(p.getX() + women + men - 2.5, p.getY(), p.getZ() + 2.5, 180, 0);
				People.lone(v);
				boolean woman = People.of(v).woman();
				if ((woman ? women : men) == 3) {
					continue;
				}
				p.level().addFreshEntity(v);
				HomeVillages.welcome(p.level().getServer(), id, v);
				out[woman ? women++ : 3 + men++] = v.getId();
			}
			return out;
		});
		ask(context, FamilyPayloads.FamilyAsk.Wish.OPEN, -1, -1);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof net.livingseasons.client.people.FamiliesScreen), "The page of the families");
		shot(context, "people_families", false);
		ask(context, FamilyPayloads.FamilyAsk.Wish.PICK, ids[0], -1);
		shot(context, "people_families_pick", false);
		int start = on(server, p -> Villages.renown(p).get(id).points());
		int tries = 0, failed = 0;
		while (tries++ < 60 && !on(server, p -> Kin.of((Villager) p.level().getEntity(ids[0])).promised().isPresent())) {
			ask(context, FamilyPayloads.FamilyAsk.Wish.INTRODUCE, ids[0], ids[3]);
			if (!on(server, p -> Kin.of((Villager) p.level().getEntity(ids[0])).promised().isPresent())) {
				if (failed++ == 0) {
					shot(context, "people_families_no", false);
					long again = on(server, p -> Kin.of((Villager) p.level().getEntity(ids[0])).again());
					check(again > on(server, p -> Villages.today(p.level().getServer())), "After a bad evening they want to be alone");
				}
				on(server, p -> {
					for (int i : ids) {
						Villager v = (Villager) p.level().getEntity(i);
						Kin.of(v).tired(-1).save(v);
						People.cheer(v, 10);
					}
					return 0;
				});
			}
		}
		check(tries < 60, "They never like each other");
		log("They like each other after " + tries + " tries");
		check(on(server, p -> Villages.renown(p).get(id).points()) >= start, "A match is a good deed");
		shot(context, "people_families_yes", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		// The wedding at noon.
		server.runCommand("gamemode spectator @p");
		BlockPos square = on(server, p -> Families.square(p.level(), town));
		log("They marry at " + square + ", the middle is " + town.center());
		// From where nothing is in the way, from the open side if possible.
		double[] eye = on(server, p -> {
			var couple = new net.minecraft.world.phys.Vec3(square.getX() + 1, square.getY() + 1.2, square.getZ() + 0.5);
			double[] best = null;
			double most = 0;
			for (int turn : new int[]{0, 25, -25, 50, -50, 75, -75, 100, -100, 130, -130, 180}) {
				double a = Math.toRadians(turn);
				var from = couple.add(Math.sin(a) * 6.5, 2.6, -Math.cos(a) * 6.5);
				double free = p.level().clip(new net.minecraft.world.level.ClipContext(couple, from.add(Math.sin(a), 0, -Math.cos(a)), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getLocation().distanceTo(couple);
				if (free > most + 0.5) {
					most = free;
					best = new double[]{from.x, from.y - 1.62, from.z, turn};
				}
			}
			return best;
		});
		server.runCommand("tp @p " + eye[0] + " " + eye[1] + " " + eye[2] + " " + (int) eye[3] + " 20");
		server.runCommand("time set 5250");
		int waited = 0;
		while (waited++ < 60 && !on(server, p -> People.of((Villager) p.level().getEntity(ids[0])).partner().isPresent())) {
			context.waitTicks(20);
			if (waited % 2 == 0) {
				shot(context, "people_wedding_" + waited, true);
			}
		}
		context.waitTicks(12);
		shot(context, "people_wedding", true);
		log("Married after " + waited + " s: " + on(server, p -> People.of((Villager) p.level().getEntity(ids[0])) + ", " + Kin.of((Villager) p.level().getEntity(ids[0]))));
		check(waited < 60, "The wedding");
		// They wait for a home, and a new one is theirs.
		on(server, p -> {
			for (int i : new int[]{ids[0], ids[3]}) {
				Villager v = (Villager) p.level().getEntity(i);
				Kin.of(v).lives(true, -1).save(v);
			}
			String name = Families.moveIn(p.level(), id);
			check(People.of((Villager) p.level().getEntity(ids[0])).family().equals(name), "The home is theirs: " + name);
			check(Families.moveIn(p.level(), id) == null, "Nobody else waits");
			return 0;
		});
		// A baby in the evening, but only for those with a home, and then a pause.
		float likely = config.babies;
		config.babies = 100;
		int before = on(server, p -> {
			HomeVillages.people(p.level().getServer(), id).forEach(v -> {
				People.set(v, People.of(v).feels(90));
				Kin k = Kin.of(v);
				k.lives(!(v.getId() == ids[0] || v.getId() == ids[3]) && People.of(v).partner().isPresent(), -1).save(v);
			});
			Customs.of(p.level().getServer(), id).born(-1).save(p.level().getServer());
			return Kin.of((Villager) p.level().getEntity(ids[0])).babies();
		});
		server.runCommand("time set 10100");
		context.waitTicks(230);
		Kin mother = on(server, p -> Kin.of((Villager) p.level().getEntity(ids[0])));
		log("Mother: " + mother);
		check(mother.babies() == before + 1 && mother.next() > 2, "One baby, and then a pause");
		config.babies = likely;
		int child = on(server, p -> {
			String name = People.of((Villager) p.level().getEntity(ids[0])).name(), family = People.of((Villager) p.level().getEntity(ids[0])).family();
			return HomeVillages.people(p.level().getServer(), id).stream().filter(v -> v.isBaby() && People.of(v).mother().equals(name) && People.of(v).family().equals(family)).findFirst().orElseThrow().getId();
		});
		// It learns from its mother, and with a school whatever a player chooses.
		on(server, p -> {
			Villager v = (Villager) p.level().getEntity(ids[0]);
			v.setAttached(net.livingseasons.work.Work.WORKER, new net.livingseasons.work.Worker(net.livingseasons.work.Job.HERDER, java.util.Map.of(), false, -1));
			return 0;
		});
		server.runCommand("time set 2000");
		context.waitTicks(420);
		Kin young = on(server, p -> Kin.of((Villager) p.level().getEntity(child)));
		log("Child: " + young);
		check(young.learned().getOrDefault(net.livingseasons.work.Job.HERDER, 0) > 0, "It learns the job of its mother");
		on(server, p -> {
			Growth growth = Growth.of(p.level().getServer(), id);
			growth.with(p.level().getServer(), new Blueprint(Blueprint.Model.SCHOOL, "none", Blueprint.style(p.level(), town), "", "", 0).spot(p.level(), p.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, town.center().offset(12, 0, 12)), net.minecraft.core.Direction.SOUTH));
			return 0;
		});
		ask(context, FamilyPayloads.FamilyAsk.Wish.LEARN, child, net.livingseasons.work.Job.MINER.ordinal());
		click(context, 310, 48);
		context.waitTicks(5);
		click(context, 250, 72);
		context.waitTicks(5);
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(3);
		shot(context, "people_families_children", false);
		ask(context, FamilyPayloads.FamilyAsk.Wish.DAY, 2, 0);
		check(on(server, p -> Customs.of(p.level().getServer(), id).day()) == Customs.Day.LONG, "A long working day");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		context.waitTicks(420);
		check(on(server, p -> Kin.of((Villager) p.level().getEntity(child)).learned().getOrDefault(net.livingseasons.work.Job.MINER, 0)) > 0, "It learns at school");
		on(server, p -> {
			((Villager) p.level().getEntity(child)).setAge(-5);
			return 0;
		});
		context.waitTicks(230);
		log("Grown: " + on(server, p -> Kin.of((Villager) p.level().getEntity(child))));
		check(on(server, p -> !Kin.of((Villager) p.level().getEntity(child)).child() && Families.isRaised((Villager) p.level().getEntity(child))), "The child is grown up");
		// Parting them.
		server.runCommand("gamemode survival @p");
		on(server, p -> {
			Villager v = (Villager) p.level().getEntity(ids[0]);
			p.teleportTo(v.getX(), v.getY(), v.getZ() + 1.5);
			return 0;
		});
		context.waitTicks(5);
		context.runOnClient(mc -> PeopleClient.say(ids[0], PeoplePayloads.Choice.OPEN));
		context.waitTicks(10);
		shot(context, "people_talk_couple", false);
		context.runOnClient(mc -> PeopleClient.say(ids[0], PeoplePayloads.Choice.SPLIT));
		context.waitTicks(10);
		shot(context, "people_talk_split", false);
		check(on(server, p -> People.of((Villager) p.level().getEntity(ids[0])).partner().isEmpty() && People.of((Villager) p.level().getEntity(ids[3])).partner().isEmpty()), "They are no couple any more");
		check(on(server, p -> Villages.renown(p).get(id).points()) < start + 20, "That is no good deed");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		school(context, server, town);
	}

	/** Brings the mayor and their partner here, and asks them. */
	private static void askMayor(ClientGameTestContext context, TestServerContext server, Town town) {
		on(server, p -> {
			Villager mayor = Mayors.of(p.level(), town);
			check(mayor != null, "The village has a mayor");
			log("Mayor " + People.of(mayor) + ", partner " + People.of(mayor).partner());
			mayor.stopSleeping();
			p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(4)).forEach(v -> v.teleportTo(v.getX() + 12, v.getY(), v.getZ()));
			mayor.setNoAi(true);
			mayor.snapTo(p.getX(), p.getY(), p.getZ() + 2.5, 180, 0);
			mayor.setYHeadRot(180);
			mayor.setYBodyRot(180);
			if (People.of(mayor).partner().isPresent() && People.find(p.level(), People.of(mayor).partner().get()) instanceof Villager partner) {
				partner.stopSleeping();
				partner.setNoAi(true);
				partner.snapTo(p.getX() + 1.3, p.getY(), p.getZ() + 2.7, 180, 0);
				partner.setYHeadRot(180);
				partner.setYBodyRot(180);
			}
			return 0;
		});
		server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 8");
		context.waitTicks(20);
		shot(context, "people_mayor", true);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof PersonScreen), "The mayor talks to you");
		int id = on(server, p -> Mayors.of(p.level(), town).getId());
		context.runOnClient(mc -> PeopleClient.say(id, PeoplePayloads.Choice.LIVE));
		context.waitTicks(10);
		on(server, p -> {
			p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(6)).forEach(v -> v.setNoAi(false));
			return 0;
		});
	}

	/** Only on request: the pictures of the guide. */
	private void photo(ClientGameTestContext context, TestServerContext server) {
		Town town = town(server);
		server.runCommand("time set 3500");
		server.runCommand("gamemode spectator @p");
		context.runOnClient(mc -> mc.options.renderDistance().set(14));
		for (int side = 0; side < 4; side++) {
			double turn = side * Math.PI / 2;
			on(server, p -> {
				ServerLevel level = p.level();
				all(p).forEach(net.minecraft.world.entity.Entity::discard);
				String[] jobs = {"farmer", "none", "librarian", "weaponsmith", "fisherman", "shepherd", "cleric", "none"};
				double cos = Math.cos(turn), sin = Math.sin(turn);
				java.util.function.BiFunction<Double, Double, net.minecraft.world.phys.Vec3> at = (right, ahead) -> {
					double x = town.center().getX() + 0.5 + right * cos - ahead * sin, z = town.center().getZ() + 0.5 + right * sin + ahead * cos;
					return new net.minecraft.world.phys.Vec3(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z)), z);
				};
				float yaw = (float) Math.toDegrees(turn);
				for (int i = 0; i < 4; i++) {
					List<Villager> house = new java.util.ArrayList<>();
					for (int n = 0; n < 2 + i % 2; n++) {
						house.add((Villager) net.minecraft.world.entity.EntityTypes.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT));
					}
					People.settle(house, i % 2, Folk.NORTH, net.minecraft.util.RandomSource.create(31 + i * 7L));
					for (int n = 0; n < house.size(); n++) {
						Villager v = house.get(n);
						net.minecraft.world.phys.Vec3 spot = at.apply(-4.5 + i * 2.8 + (n == 1 ? 1.1 : n == 2 ? 0.5 : 0), 9 + (i % 2) * 1.2 - (n == 2 ? 1.1 : 0));
						v.snapTo(spot.x, spot.y, spot.z, yaw + 180 + (n == 0 ? -20 : 20), 0);
						v.setYHeadRot(yaw + 180 + (n == 0 ? -8 : 8));
						v.setYBodyRot(v.getYRot());
						v.setNoAi(true);
						if (i == 0) {
							v.setAttached(Mayors.OFFICE, n + 1);
						}
						if (n < 2) {
							v.setVillagerData(v.getVillagerData().withProfession(level.registryAccess(), net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.VILLAGER_PROFESSION, net.minecraft.resources.Identifier.withDefaultNamespace(jobs[i * 2 + n]))));
						}
						level.addFreshEntity(v);
					}
				}
				net.minecraft.world.phys.Vec3 eye = at.apply(0.0, 3.5);
				p.teleportTo(level, eye.x, at.apply(0.0, 9.0).y + 0.6, eye.z, java.util.Set.of(), yaw, 4, true);
				return 0;
			});
			server.runCommand("kill @e[type=livingseasons:ally]");
			context.waitTicks(side == 0 ? 200 : 60);
			shot(context, "photo_people_" + side, true);
			context.runOnClient(mc -> mc.options.fov().set(45));
			on(server, p -> {
				Villager mayor = all(p).stream().filter(Mayors::isMayor).findFirst().orElseThrow();
				p.teleportTo(p.level(), mayor.getX() + 0.5 * Math.cos(turn) + 4.2 * Math.sin(turn), mayor.getY() + 0.3, mayor.getZ() + 0.5 * Math.sin(turn) - 4.2 * Math.cos(turn), java.util.Set.of(), (float) Math.toDegrees(turn), 6, true);
				return 0;
			});
			context.waitTicks(6);
			shot(context, "photo_mayor_" + side, true);
			context.runOnClient(mc -> mc.options.fov().set(70));
		}
		server.runCommand("kill @e[type=villager]");
		server.runCommand("gamemode survival @p");
		int x = town.center().getX(), y = town.center().getY() + 20, z = town.center().getZ();
		server.runCommand("fill " + (x - 9) + " " + (y - 1) + " " + (z - 9) + " " + (x + 9) + " " + (y - 1) + " " + (z + 9) + " grass_block");
		server.runCommand("tp @p " + (x + 0.5) + " " + y + " " + (z + 0.5) + " 0 10");
		context.waitTicks(20);
		stand(context, server, "farmer", false);
		sneakClick(context);
		context.waitTicks(10);
		say(context, 0);
		shot(context, "photo_talk", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
	}

	/** A breeder, a trading hall and an iron farm: out in the wild, and in the middle of the home village. */
	private void farms(ClientGameTestContext context, TestServerContext server) {
		Town town = town(server);
		server.runCommand("gamerule spawn_mobs false");
		context.runOnClient(mc -> mc.options.renderDistance().set(3)); // drawing all of it takes far longer than the farms do
		for (boolean home : new boolean[]{true, false}) {
			if (home) {
				on(server, p -> {
					Villages.founder(p, town, 950);
					check(HomeVillages.moveIn(p, town), "Moved in");
					return 0;
				});
			}
			int x = town.center().getX() + (home ? 0 : 600), z = town.center().getZ();
			// At home right above the houses, where everyone belongs to the village as soon as they are seen.
			int y = home ? on(server, p -> Towns.land(p.level(), town).maxY()) - 3 : 190;
			String where = home ? "in the home village" : "in the wild";
			server.runCommand("gamemode spectator @p");
			server.runCommand("tp @p " + x + " " + (y + 8) + " " + z + " 0 40");
			context.waitTicks(200);
			server.runCommand("time set 2000");

			if (!"iron".equals(System.getenv("LS_FARM"))) {
				// Two villagers with bread, their beds and one more.
				box(server, x - 4, y, z - 4, x + 4, z + 4);
				for (int i = 0; i < 4; i++) {
					server.runCommand("setblock " + (x - 3 + i * 2) + " " + y + " " + (z + 2) + " white_bed[part=foot,facing=south]");
					server.runCommand("setblock " + (x - 3 + i * 2) + " " + y + " " + (z + 3) + " white_bed[part=head,facing=south]");
				}
				AABB pen = new AABB(x - 4, y, z - 4, x + 5, y + 3, z + 5);
				for (int i = 0; i < 2; i++) {
					server.runCommand("summon villager " + (x + i + 0.5) + " " + y + " " + (z + 0.5) + " {Silent:1b,Inventory:[{id:\"minecraft:bread\",count:24}]}");
				}
				int bred = wait(context, server, 6000, p -> p.level().getEntitiesOfClass(Villager.class, pen, Villager::isBaby).size() > 0);
				log("Breeder " + where + ": a child after " + bred + " ticks, " + on(server, p -> p.level().getEntitiesOfClass(Villager.class, pen).stream().map(v -> People.of(v) + ", listed " + HomeVillages.isCitizen(v)).toList()));
				if (home) {
					context.waitTicks(200);
					check(on(server, p -> p.level().getEntitiesOfClass(Villager.class, pen).stream().allMatch(HomeVillages::isCitizen)), "They must be on the list, as newcomers are right after moving in");
					// Those who are on the list have to go on too.
					on(server, p -> {
						p.level().getEntitiesOfClass(Villager.class, pen).forEach(v -> {
							if (v.isBaby()) {
								v.discard();
							} else {
								v.setAge(0);
								v.getInventory().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 24));
							}
						});
						return 0;
					});
					server.runCommand("time set 2000");
					int again = wait(context, server, 6000, p -> p.level().getEntitiesOfClass(Villager.class, pen, Villager::isBaby).size() > 0);
					log("Breeder with people of the list: a child after " + again + " ticks");
					check(again < 6000, "A breeder with people of the list must go on");
				}
				check(bred < 6000, "Villagers must have children " + where);
				server.runCommand("kill @e[type=villager,x=" + (x - 5) + ",y=" + (y - 1) + ",z=" + (z - 5) + ",dx=11,dy=5,dz=11]");
				check(on(server, p -> p.level().getEntitiesOfClass(Villager.class, pen, Villager::isAlive).isEmpty()), "The kill command must work on everyone");
				server.runCommand("fill " + (x - 4) + " " + (y - 1) + " " + (z - 4) + " " + (x + 4) + " " + (y + 3) + " " + (z + 4) + " air");

				// Six cells, each with something to work at. They take the job, sell out, and restock.
				server.runCommand("time set 2000");
				String[] works = {"lectern", "smithing_table", "fletching_table", "cartography_table", "composter", "blast_furnace"};
				server.runCommand("fill " + (x - 7) + " " + (y - 1) + " " + (z - 2) + " " + (x + 7) + " " + (y + 2) + " " + (z + 2) + " glass");
				for (int i = 0; i < works.length; i++) {
					int cx = x - 5 + i * 2;
					server.runCommand("fill " + cx + " " + y + " " + z + " " + cx + " " + (y + 1) + " " + z + " air");
					server.runCommand("setblock " + cx + " " + y + " " + (z + 1) + " " + works[i]);
					server.runCommand("summon villager " + (cx + 0.5) + " " + y + " " + (z + 0.5) + " {Silent:1b}");
				}
				AABB hall = new AABB(x - 7, y, z - 2, x + 8, y + 2, z + 3);
				int hired = wait(context, server, 3000, p -> p.level().getEntitiesOfClass(Villager.class, hall).stream().filter(v -> !v.getOffers().isEmpty()).count() == works.length);
				check(hired < 3000, "Everyone in the hall must take a job " + where);
				on(server, p -> {
					p.level().getEntitiesOfClass(Villager.class, hall).forEach(v -> v.getOffers().forEach(net.minecraft.world.item.trading.MerchantOffer::setToOutOfStock));
					return 0;
				});
				int restocked = wait(context, server, 5000, p -> p.level().getEntitiesOfClass(Villager.class, hall).stream().allMatch(v -> v.getOffers().stream().noneMatch(net.minecraft.world.item.trading.MerchantOffer::isOutOfStock)));
				log("Trading hall " + where + ": jobs after " + hired + " ticks, restocked after " + restocked);
				check(restocked < 5000, "A hall must restock " + where);
				server.runCommand("kill @e[type=villager,x=" + (x - 8) + ",y=" + (y - 1) + ",z=" + (z - 3) + ",dx=17,dy=5,dz=7]");
				server.runCommand("fill " + (x - 7) + " " + (y - 1) + " " + (z - 2) + " " + (x + 7) + " " + (y + 2) + " " + (z + 2) + " air");
			}

			// Three villagers who slept, and a zombie that scares them.
			server.runCommand("time set midnight");
			server.runCommand("fill " + (x - 12) + " " + (y - 1) + " " + (z - 12) + " " + (x + 12) + " " + (y - 1) + " " + (z + 12) + " stone");
			server.runCommand("fill " + (x - 2) + " " + y + " " + (z - 1) + " " + (x + 2) + " " + (y + 2) + " " + (z + 6) + " glass");
			server.runCommand("fill " + (x - 1) + " " + y + " " + z + " " + (x + 1) + " " + (y + 1) + " " + z + " air");
			server.runCommand("fill " + x + " " + (y + 1) + " " + (z + 1) + " " + x + " " + (y + 1) + " " + (z + 3) + " air");
			server.runCommand("fill " + x + " " + y + " " + (z + 4) + " " + x + " " + (y + 1) + " " + (z + 4) + " air");
			for (int i = -1; i <= 1; i++) {
				server.runCommand("summon villager " + (x + i + 0.5) + " " + y + " " + (z + 0.5) + " {Silent:1b}");
			}
			// A golem of the village that passes below is one too many for them, as it always was in Minecraft.
			server.runCommand("kill @e[type=iron_golem]");
			server.runCommand("summon zombie " + (x + 0.5) + " " + y + " " + (z + 4.5) + " {Silent:1b,PersistenceRequired:1b}");
			AABB farm = new AABB(x - 16, y - 2, z - 16, x + 17, y + 14, z + 17);
			on(server, p -> {
				p.level().getEntitiesOfClass(Villager.class, farm).forEach(v -> {
					v.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.LAST_SLEPT, p.level().getGameTime());
					v.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.GOLEM_DETECTED_RECENTLY);
				});
				return 0;
			});
			int golem = wait(context, server, 1800, p -> !p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, farm).isEmpty());
			log("Iron farm " + where + ": a golem after " + golem + " ticks");
			log(on(server, p -> p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, farm.inflate(16)).stream().map(e -> e.typeHolder().getRegisteredName() + " " + e.blockPosition().toShortString()
				+ (e instanceof Villager v ? " scared " + v.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.NEAREST_HOSTILE) + " golem seen " + v.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.GOLEM_DETECTED_RECENTLY)
				+ " slept " + v.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.LAST_SLEPT) + " listed " + HomeVillages.isCitizen(v) : "")).toList()).toString());
			check(golem < 1800, "No iron golem came " + where);
			on(server, p -> {
				net.minecraft.world.entity.animal.golem.IronGolem g = p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, farm).getFirst();
				g.hurtServer(p.level(), p.damageSources().lava(), 1000);
				check(!g.isAlive(), "Lava must kill the golem");
				return 0;
			});
			context.waitTicks(2);
			int iron = on(server, p -> p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, farm.inflate(4), e -> e.getItem().is(net.minecraft.world.item.Items.IRON_INGOT)).stream().mapToInt(e -> e.getItem().getCount()).sum());
			check(iron >= 3 && iron <= 5, "A golem gives 3 to 5 iron " + where + ", got " + iron);
		}
	}

	private static void box(TestServerContext server, int x, int y, int z, int toX, int toZ) {
		server.runCommand("fill " + (x - 1) + " " + (y - 1) + " " + (z - 1) + " " + (toX + 1) + " " + (y + 3) + " " + (toZ + 1) + " glass hollow");
		server.runCommand("fill " + x + " " + (y - 1) + " " + z + " " + toX + " " + (y - 1) + " " + toZ + " stone");
	}

	private static int wait(ClientGameTestContext context, TestServerContext server, int most, java.util.function.Predicate<ServerPlayer> done) {
		int ticks = 0;
		while (ticks < most && !on(server, done::test)) {
			server.runCommand("tick sprint 20");
			net.livingseasons.test.TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 1200);
			ticks += 20;
		}
		return ticks;
	}

	private static List<Villager> folk(ServerPlayer p, Town town) {
		return p.level().getEntitiesOfClass(Villager.class, new AABB(town.center()).inflate(160, 80, 160));
	}

	private void camp(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode spectator @p");
		// The nearest open and even place.
		BlockPos spot = null;
		for (int i = 1; i < 14 && spot == null; i++) {
			int x = village.getX() + 260 * i, z = village.getZ() + 180;
			server.runCommand("tp @p " + x + " 150 " + z);
			context.waitTicks(100);
			spot = on(server, p -> {
				for (int dx = -40; dx <= 40; dx += 8) {
					for (int dz = -40; dz <= 40; dz += 8) {
						BlockPos at = p.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x + dx, 0, z + dz));
						p.setPos(at.getX() + 0.5, at.getY() + 20, at.getZ() + 0.5);
						String why = Camps.refuse(p, at, net.minecraft.core.Direction.SOUTH);
						// The click may land a block beside it.
						if (why == null && Camps.refuse(p, at.north(), net.minecraft.core.Direction.SOUTH) == null && Camps.refuse(p, at.south(), net.minecraft.core.Direction.SOUTH) == null) {
							return at;
						}
					}
				}
				return null;
			});
		}
		check(spot != null, "Nowhere to settle");
		BlockPos at = spot;
		server.runCommand("tp @p " + (at.getX() + 0.5) + " " + at.getY() + " " + (at.getZ() - 1.5) + " 0 55");
		server.runCommand("gamemode survival @p");
		server.runCommand("clear @p");
		server.runCommand("item replace entity @p weapon.mainhand with livingseasons:settlers_banner");
		context.waitTicks(40);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(40);
		HomeVillages.Residence lives = on(server, p -> HomeVillages.of(p));
		check(lives != null, "The banner founds a camp, but " + on(server, p -> Camps.refuse(p, at, net.minecraft.core.Direction.SOUTH) + ", looking at " + p.pick(5, 1, false).getLocation() + " with " + p.getMainHandItem() + " at " + p.position()));
		log("Founded " + lives.name() + " at " + at);
		check(on(server, p -> all(p).stream().filter(HomeVillages::isCitizen).count()) == 2, "Two people live there");
		check(on(server, p -> !p.getMainHandItem().is(Camps.BANNER)), "The banner is used up");
		server.runCommand("gamemode spectator @p");
		server.runCommand("execute in overworld run tp @p " + (at.getX() + 0.5) + " " + (at.getY() + 5) + " " + (at.getZ() - 12.5) + " 0 22");
		context.waitTicks(60);
		shot(context, "people_camp", true);
		server.runCommand("tp @p " + (at.getX() - 1.5) + " " + (at.getY() + 0.2) + " " + (at.getZ() - 1.5) + " -70 5");
		context.waitTicks(20);
		shot(context, "people_camp_tent", true);
		context.runOnClient(mc -> PeopleClient.ask(PeoplePayloads.HomeAsk.Wish.OPEN));
		context.waitTicks(10);
		shot(context, "people_camp_home", false);
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		grow(context, server, at);
	}

	/** From a camp to a farmstead as a player does it: hire a builder, choose, give material by hand, and take the step. */
	private void grow(ClientGameTestContext context, TestServerContext server, BlockPos at) {
		net.livingseasons.villagers.VillagerConfig.INSTANCE.workSpeed = 12;
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p resistance infinite 5 true");
		String town = on(server, p -> HomeVillages.of(p).town());
		int id = on(server, p -> {
			p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 30));
			Villager v = HomeVillages.people(p.level().getServer(), town).getFirst();
			v.stopSleeping();
			p.teleportTo(v.getX(), v.getY(), v.getZ() + 1.5);
			return v.getId();
		});
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new net.livingseasons.work.WorkPayloads.WorkerAsk(id, net.livingseasons.work.WorkPayloads.WorkerAsk.Wish.HIRE, net.livingseasons.work.Job.BUILDER.ordinal())));
		context.waitTicks(15);
		check(on(server, p -> p.getInventory().contains(i -> i.is(net.livingseasons.work.Builds.BOOK))), "The builder brings the book");
		shot(context, "people_camp_hire", false);
		// A bag full of logs must not stop a builder who has no storehouse.
		on(server, p -> {
			p.level().getEntity(id).setAttached(net.livingseasons.work.Work.BAG, java.util.stream.Stream.of("oak", "birch", "spruce", "cherry", "acacia").map(w -> new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(w + "_log")), 64)).toList());
			return 0;
		});
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		String own = on(server, p -> Blueprint.style(p.level(), Towns.get(p.level().getServer(), town)));
		int homes = on(server, p -> Towns.homes(p.level(), Towns.get(p.level().getServer(), town)));
		log("Camp in the style " + own + " with " + homes + " homes, " + on(server, p -> Growth.of(p.level().getServer(), town).border()));
		Blueprint.Model[] all = {Blueprint.Model.WELL, Blueprint.Model.SMALL_HOME, Blueprint.Model.SMALL_HOME, Blueprint.Model.SMALL_HOME};
		for (int n = 0; n < all.length; n++) {
			// The nearest place where it can stand, found the way a player would.
			Blueprint print = new Blueprint(all[n], "none", own, "", "", n * 5);
			BlockPos chest = on(server, p -> {
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.livingseasons.work.Builds.BOOK));
				Growth growth = Growth.of(p.level().getServer(), town);
				for (int r = 8; r < 46; r += 4) {
					for (int a = 0; a < 16; a++) {
						BlockPos q = p.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.offset((int) (Math.cos(a * Math.PI / 8) * r), 0, (int) (Math.sin(a * Math.PI / 8) * r)));
						var spot = print.spot(p.level(), q, net.minecraft.core.Direction.SOUTH);
						var b = spot.box();
						var land = growth.border();
						if (Blueprint.refuse(p.level(), spot, 5) == null && b.minX() > land.minX() && b.maxX() < land.maxX() && b.minZ() > land.minZ() && b.maxZ() < land.maxZ()
							&& Math.hypot(b.getCenter().getX() - at.getX(), b.getCenter().getZ() - at.getZ()) > 16 && growth.built().stream().noneMatch(o -> o.box().inflatedBy(3).intersects(b))) {
							p.teleportTo(q.getX() + 0.5, q.getY(), q.getZ() + 0.5);
							return q;
						}
					}
				}
				return null;
			});
			check(chest != null, "No place for the building " + n);
			context.waitTicks(5);
			context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new net.livingseasons.work.BuildPayloads.Aim(print, chest, net.minecraft.core.Direction.SOUTH, true)));
			context.waitTicks(10);
			server.runCommand("give @p birch_planks 700");
			server.runCommand("give @p andesite 400");
			server.runCommand("give @p red_wool 40");
			server.runCommand("give @p sand 20");
			server.runCommand("give @p copper_ingot 20");
			BlockPos box = on(server, p -> BlockPos.betweenClosedStream(p.blockPosition().offset(-14, -8, -14), p.blockPosition().offset(14, 8, 14)).filter(q -> p.level().getBlockState(q).getBlock() instanceof net.livingseasons.work.BuildersChestBlock).map(BlockPos::immutable).findFirst().orElse(null));
			check(box != null, "A building site " + n);
			server.runCommand("tp @p " + box.getX() + " " + (box.getY() + 1) + " " + box.getZ());
			context.waitTicks(10);
			context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new net.livingseasons.work.BuildPayloads.SiteAsk(box, net.livingseasons.work.BuildPayloads.SiteAsk.Wish.GIVE)));
			context.waitTicks(15);
			shot(context, "people_camp_site_" + n, false);
			context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
			int waited = 0;
			while (on(server, p -> p.level().getBlockState(box).getBlock() instanceof net.livingseasons.work.BuildersChestBlock) && waited++ < 120) {
				// The first one is watched, the others go up out of sight.
				if (n > 0 && waited == 3) {
					server.runCommand("gamemode spectator @p");
					server.runCommand("tp @p " + box.getX() + " 300 " + box.getZ());
				}
				server.runCommand("time set 2000");
				context.waitTicks(40);
			}
			log("Built " + all[n] + " after " + waited * 2 + " s: " + on(server, p -> net.livingseasons.work.Work.doing((Villager) p.level().getEntity(id)).getString()));
			check(waited < 120, "It is never finished");
			server.runCommand("gamemode survival @p");
		}
		check(on(server, p -> Towns.homes(p.level(), Towns.get(p.level().getServer(), town))) == homes + 3, "Three more homes");
		log("People: " + on(server, p -> HomeVillages.people(p.level().getServer(), town).stream().map(v -> People.of(v).fullName()).toList()));
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new net.livingseasons.work.BuildPayloads.GrowAsk(net.livingseasons.work.BuildPayloads.GrowAsk.Wish.UP)));
		context.waitTicks(15);
		shot(context, "people_camp_grown", false);
		check(on(server, p -> Growth.of(p.level().getServer(), town).step()) == Step.FARMSTEAD, "The camp is a farmstead now");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		server.runCommand("gamemode spectator @p");
		for (int turn = 0; turn < 4; turn++) {
			double a = turn * Math.PI / 2;
			server.runCommand("tp @p %d %d %d %d 28".formatted(at.getX() + (int) (Math.sin(a) * 38), at.getY() + 20, at.getZ() - (int) (Math.cos(a) * 38), turn * 90));
			context.waitTicks(20);
			shot(context, "people_farmstead_" + turn, true);
		}
		net.livingseasons.villagers.VillagerConfig.INSTANCE.workSpeed = 1;
	}

	private void companion(ClientGameTestContext context, TestServerContext server) {
		int waited = 0;
		while (on(server, p -> ally(p)) == null && waited++ < 40) {
			context.waitTicks(20);
		}
		check(on(server, p -> ally(p)) != null, "The first companion waits in the first village");
		log("Rowan is here after " + waited + " seconds: " + on(server, p -> Stories.hearsay(p).getString()));
		on(server, p -> {
			Ally ally = ally(p);
			// From wherever they can be seen well.
			for (int turn = 0; turn < 16; turn++) {
				double x = ally.getX() + Math.sin(turn * Math.PI / 8) * 5, z = ally.getZ() + Math.cos(turn * Math.PI / 8) * 5;
				double y = p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
				p.teleportTo(x, y, z);
				if (Math.abs(y - ally.getY()) < 1.5 && p.hasLineOfSight(ally)) {
					break;
				}
			}
			p.setYRot(0);
			return 0;
		});
		if (System.getenv("LS_BIG") != null) {
			// For the guide: on the square, where they can be seen well.
			Town town = town(server);
			on(server, p -> {
				int x = town.center().getX(), z = town.center().getZ();
				Ally ally = ally(p);
				ally.snapTo(x - 7.5, p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x - 8, z), z + 0.5, -90, 0);
				ally.setNoAi(true);
				p.teleportTo(x - 2.5, p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x - 3, z), z + 1.5);
				return 0;
			});
		}
		server.runCommand("execute as @p at @s run tp @s ~ ~ ~ facing entity @e[type=livingseasons:ally,limit=1,sort=nearest] eyes");
		context.waitTicks(20);
		tidy(context);
		shot(context, "people_companion", false);
		on(server, p -> {
			Stories.met(p, ally(p));
			return 0;
		});
		context.waitTicks(10);
		check(on(server, p -> Bands.of(p).companion(Role.ROWAN)) != null && on(server, p -> Stories.of(p).step()) == 2, "And joins, then come the quests");
		shot(context, "people_companion_joined", false);
	}

	private static Ally ally(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Ally.class, p.getBoundingBox().inflate(100), Ally::isWaiting).stream().findFirst().orElse(null);
	}

	// --- Helpers ---

	private static void tidy(ClientGameTestContext context) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
	}

	private static void shot(ClientGameTestContext context, String name, boolean clean) {
		tidy(context);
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
		System.out.println("[PeopleTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
