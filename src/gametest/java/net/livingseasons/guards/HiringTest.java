package net.livingseasons.guards;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.caravans.CaravanTest;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.villagers.Renown;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Trading;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Guards and guides for hire. LS_PART=guard: a guard follows, waits, fights, is there again after the world was closed and goes home.
 * LS_PART=arrive: only the last 90 blocks of the way.
 * LS_PART=guide: a cartographer and a smith offer contracts by reputation, and a guide leads along a real road to the next village.
 */
public class HiringTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if ("guard".matches(PART)) {
			guard(context);
		}
		if ("guide".matches(PART) || "arrive".equals(PART)) {
			guide(context);
		}
	}

	private static void rules(TestServerContext server) {
		for (String c : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
			"time set 3000", "weather clear", "season set summer 3", "difficulty normal")) {
			server.runCommand(c);
		}
	}

	private static void use(TestServerContext server, Item contract, int count) {
		on(server, p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(contract, count));
			return 0;
		});
		use(server);
	}

	private static void use(TestServerContext server) {
		on(server, p -> p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND));
	}

	private static void put(TestServerContext server, double x, double y, double z, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
	}

	private static double away(TestServerContext server) {
		return on(server, p -> guards(p).stream().mapToDouble(g -> g.distanceTo(p)).max().orElse(999));
	}

	private void guard(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			rules(server);
			server.runCommand("forceload add -32 -32 40 60");
			server.runCommand("fill -30 149 -30 40 149 60 grass_block");
			server.runCommand("gamemode survival @p");
			put(server, 0.5, 150, 0.5, 0, 10);
			context.waitTicks(60);

			int most = VillagerConfig.INSTANCE.mostGuards;
			use(server, Hiring.GUARD_CONTRACT, most + 1);
			for (int i = 0; i < most; i++) {
				context.waitTicks(5);
				use(server);
			}
			check(on(server, p -> guards(p).size()) == most, "As many guards as allowed, not " + on(server, p -> guards(p).size()));
			check(on(server, p -> p.getMainHandItem().getCount()) == 1, "The contract too many must stay in the hand");

			// They come along, on foot and over a long way.
			put(server, 0.5, 150, 25.5, 180, 10);
			context.waitTicks(20);
			for (int t = 0; t < 40 && away(server) > 7; t++) {
				context.waitTicks(5);
			}
			check(away(server) <= 7, "Guards must follow, not stay " + away(server) + " away");
			on(server, p -> {
				for (int i = 0; i < guards(p).size(); i++) {
					Guard g = guards(p).get(i);
					g.setNoAi(true);
					g.snapTo(-0.6 + i * 1.5, 150, 25 + i * 0.4, 168 + i * 24, 0);
					g.setYHeadRot(168 + i * 24);
				}
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				return 0;
			});
			put(server, 0.1, 150, 21.4, 0, 10);
			context.runOnClient(mc -> mc.gui.hud.toggle());
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(15);
			context.takeScreenshot("hire_guards");
			context.getInput().resizeWindow(427, 240);
			context.runOnClient(mc -> mc.gui.hud.toggle());
			on(server, p -> {
				guards(p).forEach(g -> g.setNoAi(false));
				return 0;
			});

			// One waits when clicked.
			on(server, p -> guards(p).getFirst().mobInteract(p, InteractionHand.MAIN_HAND));
			var stands = on(server, p -> guards(p).getFirst().position());
			int waiting = on(server, p -> guards(p).getFirst().getId());
			put(server, 0.5, 150, 5.5, 0, 10);
			context.waitTicks(100);
			check(on(server, p -> p.level().getEntity(waiting).position().distanceTo(stands)) < 1.5, "The one told to wait must stay");
			check(on(server, p -> guards(p).stream().filter(g -> g.getId() != waiting).allMatch(g -> g.distanceTo(p) < 9)), "The other one must come");
			on(server, p -> ((Guard) p.level().getEntity(waiting)).mobInteract(p, InteractionHand.MAIN_HAND));

			// They fight what attacks, and nothing that belongs to people.
			on(server, p -> {
				var wolf = EntityTypes.WOLF.spawn(p.level(), p.blockPosition().offset(3, 0, 0), EntitySpawnReason.COMMAND);
				wolf.tame(p);
				EntityTypes.IRON_GOLEM.spawn(p.level(), p.blockPosition().offset(-4, 0, 0), EntitySpawnReason.COMMAND).setPlayerCreated(true);
				for (int i = 0; i < 3; i++) {
					EntityTypes.HUSK.spawn(p.level(), p.blockPosition().offset(i * 2 - 2, 0, 12), EntitySpawnReason.COMMAND);
				}
				// A blow by mistake is forgiven.
				guards(p).getFirst().hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
				return 0;
			});
			int t = 0;
			for (; t < 80 && on(server, p -> !husks(p).isEmpty()); t++) {
				context.waitTicks(5);
				if (t == 8) {
					view(context, server, "hire_fight");
				}
				check(on(server, p -> guards(p).stream().noneMatch(g -> g.getTarget() == p)), "A guard must never turn on who hired them");
			}
			System.out.printf("[HiringTest] three husks took %d ticks, guards %s%n", t * 5, on(server, p -> guards(p).stream().map(Guard::getHealth).toList()));
			check(on(server, p -> husks(p).isEmpty()), "The guards must win");
			check(on(server, p -> p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.wolf.Wolf.class, p.getBoundingBox().inflate(40)).size()) == 1, "The wolf must live");
			context.waitTicks(20);
		}
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(60);
			int most = VillagerConfig.INSTANCE.mostGuards;
			check(on(server, p -> guards(p).size()) == most, "They must be there after the world was closed: " + on(server, p -> guards(p).size()));
			put(server, 0.5, 150, 40.5, 0, 10);
			context.waitTicks(20);
			for (int t = 0; t < 40 && away(server) > 7; t++) {
				context.waitTicks(5);
			}
			check(away(server) <= 7, "They must still follow");
			on(server, p -> {
				guards(p).forEach(g -> g.hire(p.level().getGameTime() + 10));
				return 0;
			});
			context.waitTicks(40);
			check(on(server, p -> guards(p).isEmpty()), "They must go home when their time is over");
		}
	}

	private void guide(ClientGameTestContext context) {
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = true;
		WorldSettings.pick(settings);
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			rules(server);
			server.runCommand("gamemode spectator @p");
			context.runOnClient(mc -> mc.options.renderDistance().set(6));
			Trip trip = CaravanTest.trip(context, server).back();
			put(server, trip.from().x(), trip.y()[0] + 2, trip.from().z(), 0, 10);
			context.waitTicks(140);
			offers(context, server, trip);

			int start = "arrive".equals(PART) ? trip.length() - 90 : 5;
			while (!trip.onLand(start)) {
				start++;
			}
			server.runCommand("gamemode survival @p");
			server.runCommand("effect give @p resistance infinite 4 true");
			put(server, trip.x()[start], trip.y()[start] + 1, trip.z()[start], 0, 10);
			context.waitTicks(60);
			var ways = on(server, p -> RoadTrips.passing(p.level(), p.getX(), p.getZ(), 160));
			for (int t = 0; t < 200 && !ways.isDone(); t++) {
				context.waitTicks(5);
			}
			System.out.println("[HiringTest] roads here: " + (ways.isDone() ? ways.join().stream().map(w -> w.from() + " to " + w.to()).toList() : "still looking"));
			System.out.println("[HiringTest] known villages: " + on(server, p -> Villages.renown(p).towns()));
			use(server, Hiring.GUIDE_CONTRACT, 1);
			for (int t = 0; t < 100 && on(server, p -> guards(p).isEmpty()); t++) {
				context.waitTicks(5);
			}
			check(on(server, p -> guards(p).size() == 1 && guards(p).getFirst().isGuide()), "A guide must come");
			check(on(server, p -> p.getMainHandItem().isEmpty()), "The contract must be used up");
			context.waitTicks(20);
			view(context, server, "hire_guide");

			// Alone they wait.
			var before = on(server, p -> guards(p).getFirst().position());
			context.waitTicks(300);
			double went = on(server, p -> guards(p).getFirst().position().distanceTo(before));
			double gap = away(server);
			System.out.printf("[HiringTest] without the player the guide went %.0f, and waits %.0f away%n", went, gap);
			check(gap > 4 && gap < 22, "The guide must go ahead and wait, not be " + gap + " away");

			// Saved and loaded, they still know the way.
			on(server, p -> {
				Guard g = guards(p).getFirst();
				TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, p.registryAccess());
				g.saveWithoutId(saved);
				g.discard();
				Guard again = Guard.TYPE.create(p.level(), EntitySpawnReason.LOAD);
				again.load(TagValueInput.create(ProblemReporter.DISCARDING, p.registryAccess(), saved.buildResult()));
				check(again.isLeading() && p.level().addFreshEntity(again), "The guide must be there again");
				return 0;
			});
			context.waitTicks(20);

			// Someone who walks behind gets there.
			long began = System.currentTimeMillis();
			int t = 0;
			double longest = 0;
			var last = on(server, p -> guards(p).getFirst().position());
			for (; t < 1500 && on(server, p -> guards(p).stream().anyMatch(Guard::isLeading)); t++) {
				on(server, p -> {
					Guard g = guards(p).getFirst();
					if (g.distanceTo(p) > 5) {
						// Two seconds of walking, on the road.
						p.teleportTo(p.level(), p.getX() + (g.getX() - p.getX()) * 0.5, g.getY(), p.getZ() + (g.getZ() - p.getZ()) * 0.5, java.util.Set.of(), g.getYRot(), 10, true);
					}
					return 0;
				});
				context.waitTicks(10);
				var at = on(server, p -> guards(p).isEmpty() ? null : guards(p).getFirst().position());
				check(at != null, "The guide must not get lost on the way");
				longest = Math.max(longest, at.distanceTo(last));
				last = at;
				if (t == 14) {
					view(context, server, "hire_way");
				}
				if (t % 50 == 0) {
					System.out.println("[HiringTest] the guide is at " + at);
				}
			}
			var end = last;
			var way = on(server, p -> Towns.at(p.level(), p.blockPosition()));
			System.out.printf("[HiringTest] the guide took %d ticks (%d s) for %d blocks, longest step %.1f, ends at %s, village %s%n", t * 10, (System.currentTimeMillis() - began) / 1000, trip.length(), longest, end, way);
			check(on(server, p -> guards(p).stream().noneMatch(Guard::isLeading)), "The guide must arrive, not be at " + end);
			check(way != null, "The way must end in a village");
			context.waitTicks(20);
			view(context, server, "hire_arrived");
		}
	}

	/** What the villagers sell, by reputation. */
	private void offers(ClientGameTestContext context, TestServerContext server, Trip trip) {
		BlockPos square = on(server, p -> p.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(trip.from().x(), 0, trip.from().z())));
		for (String job : List.of("cartographer", "weaponsmith", "armorer", "farmer")) {
			server.runCommand("summon villager " + square.getX() + " " + square.getY() + " " + square.getZ() + " {NoAI:1b,Tags:[\"" + job + "\"],VillagerData:{profession:\"minecraft:" + job + "\",level:2,type:\"minecraft:plains\"}}");
		}
		context.waitTicks(10);
		on(server, p -> {
			Towns.Town town = Towns.at(p.level(), square);
			check(town != null, "The test needs a village");
			for (int points : new int[] {500, 700, 950}) {
				Renown.Entry e = Villages.renown(p).get(town.id());
				Map<String, Renown.Entry> all = new HashMap<>(Villages.renown(p).towns());
				all.put(town.id(), new Renown.Entry(town.name(), points, e == null ? 0 : e.day(), 0, 0, e == null ? 0 : e.day()));
				p.setAttached(Villages.RENOWN, new Renown(Map.copyOf(all)));
				Standing standing = Villages.standing(p, town);
				for (Villager villager : p.level().getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(square).inflate(3), v -> !v.entityTags().isEmpty())) {
					String job = villager.entityTags().iterator().next();
					Trading.begin(villager, p);
					long guides = villager.getOffers().stream().filter(o -> o.getResult().is(Hiring.GUIDE_CONTRACT)).count();
					long guards = villager.getOffers().stream().filter(o -> o.getResult().is(Hiring.GUARD_CONTRACT)).count();
					check(guides == (job.equals("cartographer") && standing.atLeast(Standing.FRIEND) ? 1 : 0), job + " has " + guides + " guides for " + standing);
					check(guards == ((job.equals("weaponsmith") || job.equals("armorer")) && standing == Standing.HERO ? 1 : 0), job + " has " + guards + " guards for " + standing);
				}
				System.out.println("[HiringTest] offers are right for " + standing);
				if (standing == Standing.HERO) {
					break;
				}
			}
			return 0;
		});
		// The counter of a smith, as a hero sees it.
		server.runCommand("gamemode survival @p");
		on(server, p -> {
			Villager smith = p.level().getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(square).inflate(3), v -> v.entityTags().contains("weaponsmith")).getFirst();
			p.teleportTo(p.level(), smith.getX(), smith.getY(), smith.getZ(), java.util.Set.of(), 0, 0, true);
			smith.mobInteract(p, InteractionHand.MAIN_HAND);
			return 0;
		});
		context.waitTicks(15);
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(3);
		context.takeScreenshot("hire_counter");
		context.getInput().resizeWindow(427, 240);
		context.runOnClient(mc -> mc.player.closeContainer());
		on(server, p -> {
			p.level().getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(square).inflate(3), v -> !v.entityTags().isEmpty()).forEach(Entity::discard);
			return 0;
		});
	}

	/** A picture of the first one, from the front. */
	private static void view(ClientGameTestContext context, TestServerContext server, String name) {
		double[] back = on(server, p -> {
			Entity g = guards(p).getFirst();
			double[] was = {p.getX(), p.getY(), p.getZ()};
			double x = g.getX();
			double z = g.getZ();
			for (int turn : new int[] {25, -25, 55, -55, 90, -90, 180}) {
				double yaw = Math.toRadians(g.getYRot() + turn);
				x = g.getX() - Math.sin(yaw) * 4;
				z = g.getZ() + Math.cos(yaw) * 4;
				if (p.level().noCollision(new net.minecraft.world.phys.AABB(g.getEyePosition(), new net.minecraft.world.phys.Vec3(x, g.getEyeY(), z)).inflate(0.3, 0.2, 0.3))) {
					break;
				}
			}
			p.teleportTo(p.level(), x, g.getY() + 0.3, z, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(x - g.getX(), g.getZ() - z)), 12, true);
			return was;
		});
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		TestCompat.clearToasts(context);
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(3);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(427, 240);
		put(server, back[0], back[1], back[2], 0, 10);
		context.waitTicks(1);
	}

	private static List<Husk> husks(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Husk.class, p.getBoundingBox().inflate(60), Entity::isAlive);
	}

	private static List<Guard> guards(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Guard.class, p.getBoundingBox().inflate(80), Entity::isAlive);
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
