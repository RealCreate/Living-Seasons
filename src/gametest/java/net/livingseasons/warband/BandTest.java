package net.livingseasons.warband;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.band.Ally;
import net.livingseasons.band.BandConfig;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Member;
import net.livingseasons.band.Role;
import net.livingseasons.caravans.CaravanTest;
import net.livingseasons.client.band.BandScreen;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.story.Stories;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * LS_PART=looks: pictures of everyone and of the book. LS_PART=band: companions and soldiers join, follow, hold, fight, fall and
 * are there again after the world was closed. LS_PART=army: an army comes in waves, harms no villagers, animals or fields, and is
 * beaten. LS_PART=story: the first chapter in a real village, up to the knight in the next one.
 */
public class BandTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		BandConfig.INSTANCE = new BandConfig();
		if ("looks".matches(PART)) {
			looks(context);
		}
		if ("band".matches(PART)) {
			band(context);
		}
		if ("army".matches(PART)) {
			army(context);
		}
		if ("story".matches(PART)) {
			story(context);
		}
	}

	private static void rules(TestServerContext server) {
		for (String c : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
			"time set 3000", "weather clear", "season set summer 3", "difficulty normal")) {
			server.runCommand(c);
		}
	}

	private static void field(ClientGameTestContext context, TestServerContext server) {
		rules(server);
		server.runCommand("forceload add -64 -64 64 64");
		for (int x = -64; x < 64; x += 32) {
			server.runCommand("fill " + x + " 149 -64 " + (x + 31) + " 149 64 grass_block");
		}
		server.runCommand("gamemode survival @p");
		put(server, 0.5, 150, 0.5, 0, 10);
		context.waitTicks(60);
	}

	// --- Looks ---

	private void looks(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			field(context, server);
			server.runCommand("gamemode creative @p");
			on(server, p -> {
				for (int i = 0; i < 6; i++) {
					Ally a = Bands.place(p, Role.values()[i], p.blockPosition());
					stand(a, 4.4 - i * 1.75, 6 + Math.abs(i - 2.5) * 0.25, 180);
				}
				return 0;
			});
			shot(context, server, "band_companions", 0, 0.6, 0, 4);
			on(server, p -> {
				allies(p).forEach(a -> a.setYBodyRot(20));
				allies(p).forEach(a -> stand(a, a.getX(), a.getZ(), 20));
				return 0;
			});
			shot(context, server, "band_companions_back", 0, 0.6, 0, 4);
			clear(server);
			for (Clan clan : Clan.values()) {
				on(server, p -> {
					Marauder.Rank[] ranks = Marauder.Rank.values();
					double[] at = {4.6, 3, 1.1, -1.2, -4.3};
					for (int i = 0; i < ranks.length; i++) {
						Marauder m = Marauder.TYPE.create(p.level(), EntitySpawnReason.EVENT);
						m.enlist(null, clan, ranks[i]);
						stand(m, at[i], 6.5, 180);
						p.level().addFreshEntity(m);
					}
					return 0;
				});
				shot(context, server, "army_" + clan.id, 0, 0.8, 0, 2);
				clear(server);
			}
			server.runCommand("gamemode survival @p");
			// The book: at the start, and in the middle of it.
			context.waitTicks(10);
			book(context, "book_start");
			server.runCommand("story chapter @p 6");
			on(server, p -> {
				for (Role role : List.of(Role.ROWAN, Role.TOLK, Role.WREN, Role.MAREN)) {
					Bands.join(p, role, null);
				}
				p.setAttached(Stories.STORY, Stories.of(p));
				return 0;
			});
			hire(context, server, Bands.FOOTMAN_OATH, 3);
			hire(context, server, Bands.ARCHER_OATH, 3);
			on(server, p -> {
				Bands.teach(p, m -> 90);
				return 0;
			});
			context.waitTicks(20);
			book(context, "book_middle");
			shot(context, server, "card_story", 0, 1.5, 0, 10);
			put(server, 0.5, 150, 0.5, 0, 10);
			context.waitTicks(40);
			List<Ally> all = on(server, BandTest::allies);
			on(server, p -> {
				int i = 0;
				for (Ally a : all) {
					if (!a.role().companion) {
						stand(a, 3.8 - i++ * 1.5, 6, 180);
					} else {
						a.discard();
					}
				}
				return 0;
			});
			shot(context, server, "band_soldiers", 0, 0.6, 0, 1);
		}
	}

	private static void stand(Mob mob, double x, double z, float yaw) {
		mob.setNoAi(true);
		mob.snapTo(x, 150, z, yaw, 0);
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
	}

	private static void clear(TestServerContext server) {
		on(server, p -> {
			p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40)).forEach(Entity::discard);
			return 0;
		});
	}

	private static void book(ClientGameTestContext context, String name) {
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new BandScreen()));
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(4);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(427, 240);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	private static void shot(ClientGameTestContext context, TestServerContext server, String name, double x, double up, double z, int wait) {
		put(server, x, 150 + up, z, 0, 14);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		TestCompat.clearToasts(context);
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(4 + wait);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(427, 240);
	}

	// --- The band ---

	private static void hire(ClientGameTestContext context, TestServerContext server, Item oath, int count) {
		for (int i = 0; i < count; i++) {
			on(server, p -> {
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(oath));
				p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				return 0;
			});
			context.waitTicks(1);
		}
	}

	private static void blow(TestServerContext server) {
		on(server, p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bands.WAR_HORN));
			p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			return 0;
		});
	}

	private void band(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			field(context, server);
			for (Role role : List.of(Role.ROWAN, Role.MAREN, Role.EMBER, Role.BJORN)) {
				on(server, p -> {
					Bands.join(p, role, null);
					return 0;
				});
			}
			hire(context, server, Bands.FOOTMAN_OATH, 3);
			hire(context, server, Bands.ARCHER_OATH, 2);
			context.waitTicks(30);
			check(on(server, p -> Bands.of(p).soldiers()) == 4, "Four soldiers at first, not " + on(server, p -> Bands.of(p).soldiers()));
			check(on(server, p -> allies(p).size()) == 7, "Three companions and four soldiers, not " + on(server, p -> allies(p).size()));
			check(on(server, p -> Bands.of(p).companion(Role.BJORN).order()) == Member.Order.REST, "The fourth companion must rest");

			// They come along, hold on the horn, and follow again.
			put(server, 0.5, 150, 30.5, 180, 10);
			for (int t = 0; t < 50 && away(server) > 9; t++) {
				context.waitTicks(5);
			}
			check(away(server) <= 9, "They must follow, not stay " + away(server) + " away");
			blow(server);
			context.waitTicks(30);
			put(server, 0.5, 150, 0.5, 0, 10);
			context.waitTicks(80);
			check(on(server, p -> allies(p).stream().mapToDouble(a -> a.distanceTo(p)).min().orElse(0)) > 20, "They must hold");
			blow(server);
			for (int t = 0; t < 60 && away(server) > 9; t++) {
				context.waitTicks(5);
			}
			check(away(server) <= 9, "They must come again, not stay " + away(server) + " away");

			// They fight what is after them, and leave alone what belongs to people.
			int kept = on(server, p -> {
				Husk named = EntityTypes.HUSK.spawn(p.level(), p.blockPosition().offset(5, 0, 4), EntitySpawnReason.COMMAND);
				named.setCustomName(net.minecraft.network.chat.Component.literal("Bob"));
				named.setNoAi(true);
				EntityTypes.COW.spawn(p.level(), p.blockPosition().offset(0, 0, 9), EntitySpawnReason.COMMAND);
				EntityTypes.VILLAGER.spawn(p.level(), p.blockPosition().offset(1, 0, 9), EntitySpawnReason.COMMAND);
				for (int i = 0; i < 6; i++) {
					EntityTypes.HUSK.spawn(p.level(), p.blockPosition().offset(i * 2 - 5, 0, 13), EntitySpawnReason.COMMAND);
				}
				return named.getId();
			});
			int t = 0;
			for (; t < 120 && on(server, p -> husks(p).size() > 1); t++) {
				context.waitTicks(5);
				if (t == 5) {
					shot(context, server, "band_fight", -3, 1.5, -4, 0);
				}
			}
			System.out.printf("[BandTest] six husks took %d ticks, the band has %s%n", t * 5, on(server, p -> Bands.of(p).members().stream().map(m -> m.role() + " " + m.level() + "/" + m.xp()).toList()));
			check(on(server, p -> husks(p).size() == 1 && husks(p).getFirst().getId() == kept), "Six husks must fall, and the one with a name must stay");
			check(on(server, p -> p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class, p.getBoundingBox().inflate(60)).size()) == 1, "The cow must live");
			check(on(server, p -> p.level().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, p.getBoundingBox().inflate(60)).size()) == 1, "The villager must live");
			check(on(server, p -> Bands.of(p).members().stream().anyMatch(m -> m.xp() > 0 || m.level() > 2)), "They must learn from a fight");

			// A soldier who falls is gone, a companion comes back.
			on(server, p -> {
				Ally soldier = allies(p).stream().filter(a -> !a.role().companion).findFirst().orElseThrow();
				soldier.hurtServer(p.level(), p.damageSources().genericKill(), 1e6f);
				Ally rowan = allies(p).stream().filter(a -> a.role() == Role.ROWAN).findFirst().orElseThrow();
				rowan.hurtServer(p.level(), p.damageSources().genericKill(), 1e6f);
				return 0;
			});
			context.waitTicks(40);
			check(on(server, p -> Bands.of(p).soldiers()) == 3, "A soldier must be gone");
			check(on(server, p -> Bands.of(p).companion(Role.ROWAN).isHurt(p.level().getGameTime()) && allies(p).stream().noneMatch(a -> a.role() == Role.ROWAN)), "Rowan must recover at home");
			context.waitTicks(20);
		}
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(80);
			check(on(server, p -> allies(p).size()) == 5, "Two companions and three soldiers after the world was closed, not " + on(server, p -> allies(p).size()));
			check(on(server, p -> Bands.of(p).members().size()) == 7, "The band must be the same");
		}
	}

	private static double away(TestServerContext server) {
		return on(server, p -> allies(p).stream().mapToDouble(a -> a.distanceTo(p)).max().orElse(999));
	}

	// --- An army ---

	private void army(ClientGameTestContext context) {
		BandConfig.INSTANCE.armyWarning = 6;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			field(context, server);
			server.runCommand("effect give @p resistance infinite 4 true");
			for (Role role : List.of(Role.ROWAN, Role.WREN, Role.BJORN)) {
				on(server, p -> {
					Bands.join(p, role, null);
					return 0;
				});
			}
			hire(context, server, Bands.FOOTMAN_OATH, 2);
			hire(context, server, Bands.ARCHER_OATH, 2);
			on(server, p -> {
				for (int i = 0; i < 5; i++) {
					EntityTypes.VILLAGER.spawn(p.level(), p.blockPosition().offset(i * 3 - 6, 0, 3), EntitySpawnReason.COMMAND);
					EntityTypes.SHEEP.spawn(p.level(), p.blockPosition().offset(i * 3 - 6, 0, -4), EntitySpawnReason.COMMAND);
				}
				for (BlockPos at : BlockPos.betweenClosed(-14, 149, -14, 14, 149, -9)) {
					p.level().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmlandBlock.MOISTURE, 7));
				}
				return 0;
			});
			context.waitTicks(20);
			server.runCommand("army call");
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(20);
			context.takeScreenshot("army_warning");
			context.getInput().resizeWindow(427, 240);
			int t = 0;
			int most = 0;
			boolean[] shot = {false};
			for (; t < 900 && on(server, p -> Warbands.of(p) != null); t++) {
				context.waitTicks(5);
				int now = on(server, p -> marauders(p).size());
				most = Math.max(most, now);
				double near = on(server, p -> marauders(p).stream().mapToDouble(m -> m.distanceTo(p)).min().orElse(99));
				if (!shot[0] && near < 16) {
					shot[0] = true;
					on(server, p -> {
						Marauder m = marauders(p).stream().min(java.util.Comparator.comparingDouble(o -> o.distanceTo(p))).orElseThrow();
						p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), java.util.Set.of(), (float) Math.toDegrees(Math.atan2(p.getX() - m.getX(), m.getZ() - p.getZ())), 5, true);
						return 0;
					});
					context.getInput().resizeWindow(1280, 720);
					context.waitTicks(10);
					context.takeScreenshot("army_comes");
					context.getInput().resizeWindow(427, 240);
				}
				if (t % 40 == 0) {
					System.out.printf("[BandTest] after %d ticks: %d marauders, nearest %.0f, band %s%n", t * 5, now, near, on(server, p -> allies(p).size()));
					on(server, p -> {
						// Someone who fights too: one sword blow every ten seconds.
						marauders(p).stream().filter(m -> m.distanceTo(p) < 5).findFirst().ifPresent(m -> m.hurtServer(p.level(), p.damageSources().playerAttack(p), 8));
						return 0;
					});
				}
			}
			System.out.printf("[BandTest] the army took %d ticks, at most %d at once, band after it %s%n", t * 5, most, on(server, p -> Bands.of(p).members().stream().map(m -> m.role() + " " + m.level()).toList()));
			check(on(server, p -> Warbands.of(p) == null), "The army must end");
			check(most >= 4, "An army must be more than " + most);
			check(on(server, p -> p.getInventory().countItem(Items.EMERALD)) >= 10, "There must be a reward");
			check(on(server, p -> p.level().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, p.getBoundingBox().inflate(60)).size()) == 5, "Every villager must live");
			check(on(server, p -> p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.sheep.Sheep.class, p.getBoundingBox().inflate(60)).size()) == 5, "Every sheep must live");
			check(on(server, p -> BlockPos.betweenClosedStream(-14, 149, -14, 14, 149, -9).filter(at -> p.level().getBlockState(at).is(net.minecraft.world.level.block.Blocks.FARMLAND)).count()) == 29 * 6, "Nobody may trample a field");
			context.waitTicks(10);
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(10);
			context.takeScreenshot("army_won");
			context.getInput().resizeWindow(427, 240);

			// One that nobody waits for goes away, and leaves nothing behind.
			server.runCommand("army call warlord");
			context.waitTicks(160);
			check(on(server, p -> marauders(p).size()) > 3, "The warlord's army must be there");
			server.runCommand("army stop");
			context.waitTicks(25);
			check(on(server, p -> marauders(p).isEmpty()), "It must be gone");
		}
	}

	// --- The quest line ---

	private void story(ClientGameTestContext context) {
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = true;
		WorldSettings.pick(settings);
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			rules(server);
			server.runCommand("gamemode spectator @p");
			context.runOnClient(mc -> mc.options.renderDistance().set(6));
			Trip trip = CaravanTest.trip(context, server).back();
			server.runCommand("gamemode survival @p");
			server.runCommand("effect give @p resistance infinite 4 true");
			put(server, trip.from().x(), trip.y()[0] + 2, trip.from().z(), 0, 10);
			until(context, server, 40, p -> Stories.of(p).step() == 1, "A village must count");
			on(server, p -> {
				Stories.helped(p);
				return 0;
			});
			check(on(server, p -> Stories.of(p).step()) == 2, "Now the knight");
			until(context, server, 200, p -> Stories.of(p).target().isPresent(), "People along the road must have heard of the knight");
			var target = on(server, p -> Stories.of(p).target().get());
			System.out.println("[BandTest] the knight is said to be at " + target + ", the road leads to " + trip.to());
			book(context, "book_way");
			int y = on(server, p -> {
				p.level().getChunk(target.pos());
				return p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target.pos().getX(), target.pos().getZ());
			});
			put(server, target.pos().getX() + 0.5, y + 1, target.pos().getZ() + 0.5, 0, 10);
			until(context, server, 120, p -> !allies(p).isEmpty(), "The knight must be in the village");
			on(server, p -> {
				Ally a = allies(p).getFirst();
				double yaw = Math.toRadians(a.getYRot());
				p.teleportTo(p.level(), a.getX() - Math.sin(yaw) * 4, a.getY() + 0.2, a.getZ() + Math.cos(yaw) * 4, java.util.Set.of(), a.getYRot() + 180, 8, true);
				return 0;
			});
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(30);
			context.takeScreenshot("story_knight");
			context.getInput().resizeWindow(427, 240);
			on(server, p -> allies(p).getFirst().interact(p, InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO));
			context.waitTicks(20);
			check(on(server, p -> Bands.of(p).companion(Role.ROWAN) != null && p.getInventory().countItem(Bands.WAR_HORN) == 1 && Stories.of(p).step() == 3), "Rowan must join and bring the horn");
		}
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

	private static List<Husk> husks(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Husk.class, p.getBoundingBox().inflate(60), Entity::isAlive);
	}

	private static List<Ally> allies(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Ally.class, p.getBoundingBox().inflate(80), Entity::isAlive);
	}

	private static List<Marauder> marauders(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Marauder.class, p.getBoundingBox().inflate(100), Entity::isAlive);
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
