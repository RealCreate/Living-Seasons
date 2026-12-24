package net.livingseasons.warband;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.livingseasons.band.Ally;
import net.livingseasons.band.BandConfig;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Member;
import net.livingseasons.band.Role;
import net.livingseasons.caravans.CaravanTest;
import net.livingseasons.carts.Cage;
import net.livingseasons.carts.Cargo;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.Carts;
import net.livingseasons.client.book.OpenBook;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonTrust;
import net.livingseasons.story.Stories;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.wishes.Bond;
import net.livingseasons.wishes.VillageDragons;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * LS_PART=looks: pictures of everyone and of the book. LS_PART=band: companions and soldiers join, follow, hold, fight, fall and
 * are there again after the world was closed. LS_PART=army: an army comes in waves, harms no villagers, animals or fields, and is
 * beaten. LS_PART=photos: staged scenes in a real village, only on request. LS_PART=dragon: a village gets the dragon it wishes for (stuck|dragon: it is shut in on the way to its food). LS_PART=story: the first chapter in a real village, up to the knight in the next one.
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
		if ("dragon".matches(PART)) {
			dragon(context);
		}
		if (PART.equals("photos")) {
			photos(context);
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
			photo(context, server, "band_companions", 0, 0.3, 1);
			on(server, p -> {
				allies(p).forEach(a -> a.setYBodyRot(20));
				allies(p).forEach(a -> stand(a, a.getX(), a.getZ(), 20));
				return 0;
			});
			photo(context, server, "band_companions_back", 0, 0.3, 1);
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
				photo(context, server, "army_" + clan.id, 0, 0.3, 0.6);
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
			TestCompat.clearToasts(context);
			context.waitTicks(40);
			TestCompat.clearToasts(context);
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
			photo(context, server, "band_soldiers", 0, 0.3, 1);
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
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(OpenBook.Part.BAND)));
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(30);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(427, 240);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	/** From close by, without anything on the screen. */
	private static void photo(ClientGameTestContext context, TestServerContext server, String name, double x, double up, double z) {
		context.runOnClient(mc -> mc.gui.hud.toggle());
		on(server, p -> {
			p.getInventory().clearContent();
			return 0;
		});
		shot(context, server, name, x, up, z, 8);
		context.runOnClient(mc -> mc.gui.hud.toggle());
	}

	private static void shot(ClientGameTestContext context, TestServerContext server, String name, double x, double up, double z, int wait) {
		put(server, x, 150 + up, z, 0, name.startsWith("army_") ? 2 : 10);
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
		long soldiers;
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
			long before = on(server, p -> Bands.of(p).soldiers());
			on(server, p -> {
				Ally soldier = allies(p).stream().filter(a -> !a.role().companion).findFirst().orElseThrow();
				soldier.hurtServer(p.level(), p.damageSources().genericKill(), 1e6f);
				Ally rowan = allies(p).stream().filter(a -> a.role() == Role.ROWAN).findFirst().orElseThrow();
				rowan.hurtServer(p.level(), p.damageSources().genericKill(), 1e6f);
				return 0;
			});
			context.waitTicks(40);
			check(on(server, p -> Bands.of(p).soldiers()) == before - 1, "A soldier must be gone");
			soldiers = before - 1;
			check(on(server, p -> Bands.of(p).companion(Role.ROWAN).isHurt(p.level().getGameTime()) && allies(p).stream().noneMatch(a -> a.role() == Role.ROWAN)), "Rowan must recover at home");
			context.waitTicks(20);
		}
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(80);
			long all = 2 + soldiers;
			check(on(server, p -> allies(p).size()) == all, "Two companions and every soldier after the world was closed, not " + on(server, p -> allies(p).size()));
			check(on(server, p -> Bands.of(p).members().size()) == all + 2, "The band must be the same");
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
			server.runCommand("execute as @p at @s run army call");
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
			server.runCommand("execute as @p at @s run army call warlord");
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

	// --- The dragon of a village ---

	private void dragon(ClientGameTestContext context) {
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = true;
		WorldSettings.pick(settings);
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			rules(server);
			server.runCommand("gamemode spectator @p");
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			Trip trip = CaravanTest.trip(context, server).back();
			server.runCommand("gamemode survival @p");
			put(server, trip.from().x(), trip.y()[0] + 2, trip.from().z(), 0, 10);
			until(context, server, 40, p -> Towns.at(p.level(), p.blockPosition()) != null, "There must be a village");
			Town town = on(server, p -> Towns.at(p.level(), p.blockPosition()));
			server.runCommand("effect give @p resistance infinite 4 true");
			server.runCommand("execute as @p at @s run dragonwish ask livingseasons:frost");
			context.waitTicks(20);
			check(on(server, p -> VillageDragons.wish(p) != null), "The village must wish for a dragon");
			big(context, "dragon_asks");
			wishBook(context, "book_dragon_find");
			int before = on(server, p -> points(p, town));

			BlockPos heard = on(server, p -> VillageDragons.wish(p).where());
			System.out.println("[BandTest] the dragon of " + town.name() + " lives at " + heard + ", the village is at " + town.center());
			beside(server, heard, 15);
			until(context, server, 200, p -> dragon(p) != null, "The dragon must be at its nest");
			BlockPos nest = on(server, p -> VillageDragons.wish(p).where());
			context.waitTicks(20);
			// In a hurry: it flies off.
			beside(server, on(server, p -> dragon(p).blockPosition()), 5);
			System.out.println("[BandTest] in a hurry at " + on(server, p -> p.position() + ", the dragon at " + dragon(p).position() + ", " + dragon(p).distanceTo(p) + " away"));
			until(context, server, 20, p -> dragon(p).isFlying(), "It must take off");
			context.waitTicks(60);
			face(server);
			big(context, "dragon_shy");
			beside(server, nest, 16);
			until(context, server, 120, p -> !dragon(p).isFlying(), "It must land again");
			// Sneaking, with something it likes.
			context.getInput().holdKey(o -> o.keyShift);
			context.waitTicks(5);
			beside(server, on(server, p -> dragon(p).blockPosition()), 9);
			on(server, p -> {
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COOKED_SALMON, 16));
				p.getInventory().add(VillageDragons.breed("livingseasons:frost").foods(p.level()).getFirst().copyWithCount(16));
				return 0;
			});
			if (PART.contains("stuck")) {
				// Shut in on all sides, it must still get to a friend with food in the end.
				on(server, p -> {
					BlockPos in = dragon(p).blockPosition();
					for (BlockPos at : BlockPos.betweenClosed(in.offset(-4, -1, -4), in.offset(4, 5, 4))) {
						if (Math.abs(at.getX() - in.getX()) == 4 || Math.abs(at.getZ() - in.getZ()) == 4 || at.getY() == in.getY() + 5) {
							p.level().setBlockAndUpdate(at, Blocks.BARRIER.defaultBlockState());
						}
					}
					return 0;
				});
			}
			for (int i = 0; i < 80 && on(server, p -> dragon(p).distanceTo(p)) > 4.5; i++) {
				context.waitTicks(5);
				face(server);
			}
			check(on(server, p -> dragon(p).distanceTo(p)) <= 4.5, "It must come to a friend with food, not stay " + on(server, p -> dragon(p).distanceTo(p)) + " away");
			big(context, "dragon_eats");
			feed(server);
			int first = on(server, p -> VillageDragons.wish(p).trust());
			check(first == 1, "The first meal must count once, not " + first);
			feed(server);
			check(on(server, p -> VillageDragons.wish(p).trust()) == 1, "It must chew first");
			// Hitting it costs trust and some of the good name, and no skills.
			String skills = on(server, p -> skills(p));
			on(server, p -> dragon(p).hurtServer(p.level(), p.damageSources().playerAttack(p), 1));
			context.waitTicks(5);
			int after = on(server, p -> points(p, town));
			System.out.printf("[BandTest] the good name went from %d to %d after a blow%n", before, after);
			check(after < before && on(server, p -> VillageDragons.wish(p).trust()) == 0, "A blow must cost trust and reputation");
			check(skills.equals(on(server, p -> skills(p))), "A blow must not cost skills");
			wishBook(context, "book_dragon_trust");
			beside(server, nest, 16);
			context.waitTicks(60);
			until(context, server, 120, p -> !dragon(p).isFlying(), "It must land again");
			on(server, p -> {
				p.setItemInHand(InteractionHand.MAIN_HAND, VillageDragons.breed("livingseasons:frost").foods(p.level()).getFirst().copyWithCount(16));
				return 0;
			});
			for (int i = 0; i < 6 && !on(server, p -> VillageDragons.wish(p).isLed()); i++) {
				beside(server, on(server, p -> dragon(p).blockPosition()), 4);
				feed(server);
				context.waitTicks(165);
			}
			check(on(server, p -> VillageDragons.wish(p).isLed() && dragon(p).isOwnedBy(p) && DragonTrust.trusts(dragon(p), p)), "It must trust now");
			context.getInput().releaseKey(o -> o.keyShift);
			context.waitTicks(20);
			face(server);
			big(context, "dragon_trusts");
			wishBook(context, "book_dragon_lead");

			// It lets its friend load it onto a cart, and stays there until it is let off.
			on(server, p -> {
				Dragon d = dragon(p);
				check(Cage.fits(d) && Cargo.WILLING.invoker().comes(p, d) == TriState.TRUE, "It must come along in a cage or on a cart");
				BlockPos at = d.blockPosition();
				Cart cart = Carts.spawn(p.level(), d.position().add(0, 0.5, 0), 0, new CartLook(CartTier.DRAGON_WAGON, Blocks.SPRUCE_PLANKS, CartLook.Roof.OPEN, CartLook.Pattern.STRIPES, DyeColor.RED, DyeColor.WHITE, CartLook.Lamp.LANTERN, CartLook.Metal.IRON));
				check(cart.stow(d), "There must be room for it at " + at);
				return 0;
			});
			context.waitTicks(80);
			check(on(server, p -> Cargo.isCarried(dragon(p)) && VillageDragons.wish(p).isLed()), "It must stay on the cart");
			on(server, p -> {
				stand(p, dragon(p).getX() + 7, dragon(p).getZ() + 4);
				return 0;
			});
			face(server);
			big(context, "dragon_cart");
			on(server, p -> {
				Entity cart = Cargo.carrier(dragon(p));
				Cargo.setDown(dragon(p));
				cart.discard();
				return 0;
			});

			// Home, a good walk at a time.
			for (int i = 0; i < 30 && on(server, p -> VillageDragons.wish(p) != null); i++) {
				on(server, p -> {
					double dx = town.center().getX() + 0.5 - p.getX();
					double dz = town.center().getZ() + 0.5 - p.getZ();
					double far = Math.max(1, Math.hypot(dx, dz));
					double hop = Math.min(1, 35 / far);
					stand(p, p.getX() + dx * hop, p.getZ() + dz * hop);
					return 0;
				});
				context.waitTicks(60);
			}
			check(on(server, p -> VillageDragons.wish(p) == null && dragon(p) != null && VillageDragons.bond(dragon(p)).stage() == Bond.Stage.KEEPER), "It must live in the village now");
			check(on(server, p -> points(p, town)) > before, "The village must be grateful");
			check(on(server, p -> p.getInventory().countItem(Items.EMERALD)) >= 24, "There must be a reward");
			face(server);
			context.waitTicks(260);
			on(server, p -> {
				BlockPos at = dragon(p).blockPosition();
				stand(p, at.getX() + 8.5, at.getZ() + 5.5);
				return 0;
			});
			context.waitTicks(10);
			face(server);
			big(context, "dragon_home");

			check(on(server, p -> Cargo.WILLING.invoker().comes(p, dragon(p))) == TriState.FALSE, "Nobody carts off the dragon of a village");
			// It guards the village, and leaves people and what belongs to them alone.
			float health = on(server, p -> p.getHealth());
			on(server, p -> {
				Husk named = EntityTypes.HUSK.spawn(p.level(), p.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, town.center().offset(-9, 0, 3)), EntitySpawnReason.COMMAND);
				named.setCustomName(net.minecraft.network.chat.Component.literal("Bob"));
				named.setNoAi(true);
				return 0;
			});
			BandConfig.INSTANCE.armyWarning = 2;
			on(server, p -> {
				stand(p, town.center().getX() + 0.5, town.center().getZ() + 0.5);
				return 0;
			});
			server.runCommand("execute as @p at @s run army call");
			int bitten = 0;
			int fallen = 0;
			boolean bob = false;
			for (int t = 0; t < 240 && fallen < 2; t++) {
				context.waitTicks(5);
				// The golem of the village may well go for it.
				bob |= on(server, p -> p.level().getEntitiesOfClass(Husk.class, p.getBoundingBox().inflate(80), Entity::hasCustomName).stream().anyMatch(h -> h.getLastHurtByMob() instanceof Dragon));
				bitten = Math.max(bitten, on(server, p -> (int) marauders(p).stream().filter(m -> m.getLastHurtByMob() instanceof Dragon).count()));
				fallen = on(server, p -> (int) p.level().getEntitiesOfClass(Marauder.class, p.getBoundingBox().inflate(100), m -> !m.isAlive() && m.getLastHurtByMob() instanceof Dragon).size()) > 0 ? fallen + 1 : fallen;
				if (bitten == 1 && fallen == 0 && t % 4 == 0) {
					face(server);
					big(context, "dragon_fights_" + t);
				}
			}
			System.out.printf("[BandTest] the keeper bit %d marauders, and some fell %d times, health of the player %.1f then %.1f%n", bitten, fallen, health, on(server, p -> p.getHealth()));
			server.runCommand("army stop");
			context.waitTicks(30);
			check(bitten > 0, "The dragon must fight an army");
			check(!bob, "The dragon must leave a monster with a name alone");

			// Beaten, it goes away to heal, and comes back.
			on(server, p -> dragon(p).hurtServer(p.level(), p.damageSources().genericKill(), 1e6f));
			context.waitTicks(20);
			check(on(server, p -> dragon(p) == null), "It must be away");
			context.waitTicks(220);
			check(on(server, p -> dragon(p) == null), "It must stay away for a while");
			put(server, town.center().getX() + 0.5, on(server, p -> p.getY()), town.center().getZ() + 0.5, 0, 10);
			on(server, p -> {
				stand(p, town.center().getX() + 0.5, town.center().getZ() + 0.5);
				return 0;
			});
			server.runCommand("execute as @p at @s run dragonwish heal");
			until(context, server, 100, p -> dragon(p) != null, "It must come back");
		}
	}

	/** People, an army and a dragon in a village, for the guide. */
	private void photos(ClientGameTestContext context) {
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = true;
		WorldSettings.pick(settings);
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			rules(server);
			server.runCommand("season set autumn 2");
			server.runCommand("gamemode spectator @p");
			context.runOnClient(mc -> mc.options.renderDistance().set(10));
			Trip trip = CaravanTest.trip(context, server);
			server.runCommand("gamemode creative @p");
			context.runOnClient(mc -> mc.gui.hud.toggle());
			on(server, p -> {
				stand(p, trip.from().x(), trip.from().z());
				return 0;
			});
			context.waitTicks(300);
			on(server, p -> {
				p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(100), m -> m instanceof net.minecraft.world.entity.animal.Animal).forEach(Entity::discard);
				return 0;
			});
			BlockPos square = on(server, p -> flat(p.level(), Towns.at(p.level(), p.blockPosition()).center(), 60));
			System.out.println("[BandTest] scene at " + square);
			on(server, p -> {
				for (BlockPos at : BlockPos.betweenClosed(square.offset(-11, -4, -11), square.offset(11, 5, 11))) {
					if (p.level().getBlockState(at).canBeReplaced() && p.level().getFluidState(at).isEmpty()) {
						p.level().setBlock(at, Blocks.AIR.defaultBlockState(), 2);
					}
				}
				return 0;
			});
			for (int side = 0; side < 4; side++) {
				double yaw = side * Math.PI / 2;
				int turn = side;
				on(server, p -> {
					for (int i = 0; i < 6; i++) {
						Ally ally = null;
						for (int tries = 0; ally == null && tries < 50; tries++) {
							ally = Bands.place(p, Role.values()[i], square);
						}
						scene(p, ally, square, yaw, (i - 2.5) * 1.5, 1.5 - Math.abs(i - 2.5) * 0.4, true);
					}
					camera(p, square, yaw, 0, 6.6, 1.7, 7);
					return 0;
				});
				scenePhoto(context, server, "scene_band_" + side);
				on(server, p -> {
					Clan clan = Clan.values()[turn];
					Marauder.Rank[] ranks = {Marauder.Rank.WARLORD, Marauder.Rank.CAPTAIN, Marauder.Rank.BRUTE, Marauder.Rank.BRUTE, Marauder.Rank.BLADE, Marauder.Rank.ARCHER, Marauder.Rank.BLADE, Marauder.Rank.ARCHER, Marauder.Rank.BLADE};
					double[][] at = {{0, 0}, {-1.8, 0.6}, {2.2, 0.8}, {-3.6, -0.6}, {1, 2}, {3.8, -0.4}, {-1, 2.2}, {-5, 0.4}, {-2.8, 1.8}};
					for (int i = 0; i < ranks.length; i++) {
						Marauder m = Marauder.TYPE.create(p.level(), EntitySpawnReason.EVENT);
						m.enlist(null, clan, ranks[i]);
						p.level().addFreshEntity(m);
						scene(p, m, square, yaw, at[i][0], at[i][1], true);
					}
					camera(p, square, yaw, 0, 7.2, 1.3, 0);
					return 0;
				});
				scenePhoto(context, server, "scene_army_" + side);
				on(server, p -> {
					Dragon d = (Dragon) VillageDragons.breed("livingseasons:" + new String[]{"frost", "ember", "bloom", "sun"}[turn]).make(p.level());
					p.level().addFreshEntity(d);
					scene(p, d, square, yaw, -0.6, 0, true);
					d.setYRot(d.getYRot() + 35);
					d.setYBodyRot(d.getYRot());
					d.setYHeadRot(d.getYRot() - 25);
					for (int i = 0; i < 3; i++) {
						var v = EntityTypes.VILLAGER.create(p.level(), EntitySpawnReason.EVENT);
						p.level().addFreshEntity(v);
						scene(p, v, square, yaw, 3 + i * 1.1, 1.5 - i, false);
						v.setYHeadRot(v.getYRot() + 50);
					}
					camera(p, square, yaw, 1, 6.4, 1.6, 5);
					return 0;
				});
				scenePhoto(context, server, "scene_dragon_" + side);
			}
		}
	}

	/** The most even spot around the middle of a village. */
	private static BlockPos flat(net.minecraft.server.level.ServerLevel level, BlockPos center, int reach) {
		BlockPos best = center;
		int least = Integer.MAX_VALUE;
		for (int dx = -reach; dx <= reach; dx += 3) {
			for (int dz = -reach; dz <= reach; dz += 3) {
				BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, center.offset(dx, 0, dz));
				int rough = (Math.abs(dx) + Math.abs(dz)) / 12;
				for (int x = -10; x <= 10; x += 2) {
					for (int z = -10; z <= 10; z += 2) {
						rough += Math.min(6, 2 * Math.abs(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at.getX() + x, at.getZ() + z) - at.getY())) * (Math.abs(x) + Math.abs(z) < 9 ? 3 : 1);
					}
				}
				if (rough < least) {
					least = rough;
					best = at;
				}
			}
		}
		return best;
	}

	/** Puts someone into a picture: right of the middle, and nearer to the camera. */
	private static void scene(ServerPlayer p, Mob mob, BlockPos middle, double yaw, double right, double near, boolean still) {
		double x = middle.getX() + 0.5 + Math.cos(yaw) * right - Math.sin(yaw) * near;
		double z = middle.getZ() + 0.5 + Math.sin(yaw) * right + Math.cos(yaw) * near;
		int y = p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
		if (y > middle.getY() + 2) {
			y = middle.getY(); // not on top of a lantern
		}
		float turn = (float) Math.toDegrees(yaw);
		mob.setNoAi(true);
		mob.snapTo(x, y, z, turn, 0);
		mob.setYHeadRot(turn);
		mob.setYBodyRot(turn);
	}

	private static void camera(ServerPlayer p, BlockPos middle, double yaw, double right, double far, double up, float down) {
		double x = middle.getX() + 0.5 + Math.cos(yaw) * right - Math.sin(yaw) * far;
		double z = middle.getZ() + 0.5 + Math.sin(yaw) * right + Math.cos(yaw) * far;
		int y = Math.max(middle.getY(), p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z)));
		p.getAbilities().flying = true;
		p.onUpdateAbilities();
		p.teleportTo(p.level(), x, y + up - 1.2, z, java.util.Set.of(), (float) Math.toDegrees(yaw) + 180, down, true);
	}

	private static void scenePhoto(ClientGameTestContext context, TestServerContext server, String name) {
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		TestCompat.clearToasts(context);
		context.getInput().resizeWindow(1920, 1080);
		on(server, p -> {
			p.getInventory().clearContent();
			return 0;
		});
		context.waitTicks(25);
		TestCompat.clearToasts(context);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(427, 240);
		on(server, p -> {
			p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(30), m -> m.isNoAi()).forEach(Entity::discard);
			return 0;
		});
		context.waitTicks(3);
	}

	private static void big(ClientGameTestContext context, String name) {
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(4);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(427, 240);
	}

	private static void wishBook(ClientGameTestContext context, String name) {
		context.waitTicks(3);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(OpenBook.Part.JOURNEY)));
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(30);
		context.runOnClient(mc -> mc.gui.screen().children().stream().filter(c -> c instanceof net.minecraft.client.gui.components.AbstractButton b && b.getMessage().getString().equals("A dragon wish"))
			.findFirst().ifPresent(b -> ((net.minecraft.client.gui.components.AbstractButton) b).onPress(null)));
		context.waitTicks(4);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(427, 240);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	private static void feed(TestServerContext server) {
		on(server, p -> UseEntityCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND, dragon(p), null));
	}

	private static Dragon dragon(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Dragon.class, p.getBoundingBox().inflate(120), d -> d.isAlive() && VillageDragons.isBonded(d)).stream().findFirst().orElse(null);
	}

	private static void stand(ServerPlayer p, double x, double z) {
		p.level().getChunk(BlockPos.containing(x, 0, z));
		int y = p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
		p.teleportTo(p.level(), x, y + 0.1, z, java.util.Set.of(), p.getYRot(), p.getXRot(), true);
	}

	private static void beside(TestServerContext server, BlockPos at, int far) {
		on(server, p -> {
			// On the side where the ground is as high as there, because a cliff is a long way for a player and a dragon.
			int best = 0;
			int least = Integer.MAX_VALUE;
			for (int side = 0; side < 8; side++) {
				int x = at.getX() + (int) Math.round(far * Math.cos(side * Math.PI / 4));
				int z = at.getZ() + (int) Math.round(far * Math.sin(side * Math.PI / 4));
				int off = Math.abs(p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - at.getY());
				if (off < least) {
					least = off;
					best = side;
				}
			}
			stand(p, at.getX() + 0.5 + Math.round(far * Math.cos(best * Math.PI / 4)), at.getZ() + 0.5 + Math.round(far * Math.sin(best * Math.PI / 4)));
			return 0;
		});
		face(server);
	}

	/** Has the player look at the dragon. */
	private static void face(TestServerContext server) {
		on(server, p -> {
			Dragon d = dragon(p);
			if (d != null) {
				double dx = d.getX() - p.getX();
				double dz = d.getZ() - p.getZ();
				double dy = d.getY(0.5) - p.getEyeY();
				p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), java.util.Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), true);
			}
			return 0;
		});
	}

	private static int points(ServerPlayer p, Town town) {
		return net.livingseasons.villagers.Villages.renown(p).get(town.id()).points();
	}

	private static String skills(ServerPlayer p) {
		return String.valueOf(p.getAttached(net.livingseasons.skills.Skills.DATA));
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
