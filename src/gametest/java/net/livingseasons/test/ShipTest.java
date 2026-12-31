package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.carts.CartLook;
import net.livingseasons.ships.Crew;
import net.livingseasons.ships.Ship;
import net.livingseasons.ships.ShipItem;
import net.livingseasons.ships.ShipLook;
import net.livingseasons.ships.ShipMenu;
import net.livingseasons.ships.ShipTier;
import net.livingseasons.ships.Ships;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Ships in a real world: putting them on the water, sailing with the real keys, banks, bridges and ice, animals, the crew with
 * other players, cannons, and above all that nothing on a ship gets lost. LS_PART picks parts by name: looks, sail, animals,
 * crew, cannon, load.
 */
public class ShipTest implements FabricClientGameTest {
	private static final int Y = 150;
	/** The surface of the water. */
	private static final double WATER = Y - 1 + 8 / 9.0;
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false",
				"time set 3000", "weather clear", "season set summer", "difficulty normal", "forceload add -32 -32 32 180", "gamemode spectator @p", "tp @p 0.5 " + (Y + 1) + " -13.5 0 0"}) {
				server.runCommand(c);
			}
			context.waitTicks(60);
			// A long basin with a quay in front.
			for (int z = -30; z < 170; z += 50) {
				int to = z + 49;
				server.runCommand("fill -30 " + (Y - 5) + " " + z + " 30 " + (Y - 5) + " " + to + " stone");
				server.runCommand("fill -30 " + (Y - 4) + " " + z + " 30 " + (Y - 1) + " " + to + " water");
				server.runCommand("fill -31 " + (Y - 5) + " " + z + " -31 " + Y + " " + to + " stone");
				server.runCommand("fill 31 " + (Y - 5) + " " + z + " 31 " + Y + " " + to + " stone");
			}
			server.runCommand("fill -31 " + (Y - 5) + " 170 31 " + Y + " 170 stone");
			server.runCommand("fill -31 " + (Y - 5) + " -30 31 " + (Y - 1) + " -10 grass_block");
			server.runCommand("tp @p 0.5 " + Y + " -13.5 0 0");
			server.runCommand("gamemode survival @p");
			context.waitTicks(80);
			server.runCommand("clear @p");
			if ("looks".matches(PART)) {
				looks(context, server);
			}
			if ("sail".matches(PART)) {
				sail(context, server);
				land(context, server);
			}
			if ("animals".matches(PART)) {
				animals(context, server);
			}
			if ("crew".matches(PART)) {
				crew(context, server);
			}
			if ("storm".matches(PART)) {
				storm(context, server);
			}
			// Only when asked for by name.
			if (PART.contains("photos")) {
				photos(context, server);
			}
			if ("cannon".matches(PART)) {
				cannon(context, server);
			}
			if ("load".matches(PART)) {
				load(context, server);
			}
		}
		if ("load".matches(PART)) {
			relog(context, save);
		}
	}

	// --- Looks ---

	private static final ShipLook[] LOOKS = {
		new ShipLook(ShipTier.ROWBOAT, Blocks.OAK_PLANKS, CartLook.Pattern.PLAIN, DyeColor.WHITE, DyeColor.RED, CartLook.Lamp.NONE, CartLook.Metal.IRON),
		new ShipLook(ShipTier.FISHING_BOAT, Blocks.SPRUCE_PLANKS, CartLook.Pattern.PLAIN, DyeColor.WHITE, DyeColor.LIGHT_BLUE, CartLook.Lamp.LANTERN, CartLook.Metal.IRON),
		new ShipLook(ShipTier.RIVER_BARGE, Blocks.BIRCH_PLANKS, CartLook.Pattern.STRIPES, DyeColor.GREEN, DyeColor.WHITE, CartLook.Lamp.LANTERN, CartLook.Metal.COPPER),
		new ShipLook(ShipTier.TRADING_SHIP, Blocks.OAK_PLANKS, CartLook.Pattern.BANDS, DyeColor.WHITE, DyeColor.BLUE, CartLook.Lamp.LANTERN, CartLook.Metal.GOLD),
		new ShipLook(ShipTier.LONGSHIP, Blocks.SPRUCE_PLANKS, CartLook.Pattern.STRIPES, DyeColor.RED, DyeColor.WHITE, CartLook.Lamp.LANTERN, CartLook.Metal.GOLD),
		new ShipLook(ShipTier.DRAGON_SHIP, Blocks.DARK_OAK_PLANKS, CartLook.Pattern.BORDER, DyeColor.PURPLE, DyeColor.YELLOW, CartLook.Lamp.SOUL, CartLook.Metal.NETHERITE)};

	/** Each on its own on the water, under sail, from the side and from the front. */
	private static void looks(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1280, 720);
		for (int i = 0; i < LOOKS.length; i++) {
			ShipLook look = LOOKS[i];
			ShipTier tier = look.tier();
			String name = "ship_" + (i + 1) + "_" + tier.name().toLowerCase(Locale.ROOT);
			on(server, p -> {
				Ship ship = put(p, look, 0, 20, 0);
				for (int s = 0; s < ship.getContainerSize() * 2 / 3; s++) {
					ship.setItem(s, new ItemStack(Items.WHEAT, 5));
				}
				return 0;
			});
			server.runCommand("gamemode spectator @p");
			context.waitTicks(20);
			double far = 3 + tier.length * 0.95;
			context.runOnClient(mc -> {
				for (Ship ship : mc.level.getEntitiesOfClass(Ship.class, mc.player.getBoundingBox().inflate(80))) {
					ship.showOff = true;
				}
			});
			context.waitTicks(40);
			photo(context, server, name, far * 0.78, 1.6 + tier.length * 0.24, 20 + far * 0.72, 0, 0.6 + tier.length * 0.18, 20);
			photo(context, server, name + "_back", -far * 0.7, 1.6 + tier.length * 0.42, 20 - far * 0.62, 0, 0.4 + tier.length * 0.13, 20);
			server.runCommand("gamemode survival @p");
			clean(context, server);
		}
		// The book.
		on(server, p -> {
			Ship ship = put(p, LOOKS[3], 0, -7, 90);
			ship.setCrew(Crew.of(p));
			ship.setCustomName(net.minecraft.network.chat.Component.literal("Grey Heron"));
			for (int s = 0; s < 40; s++) {
				ship.setItem(s, new ItemStack(s % 3 == 0 ? Items.SALMON : s % 3 == 1 ? Items.BARREL : Items.WHEAT, 5 + s));
			}
			for (ItemStack stack : new ItemStack[]{new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.OAK_PLANKS, 64),
				new ItemStack(Items.WOOL.pick(DyeColor.WHITE), 40), new ItemStack(Items.IRON_BLOCK, 12), new ItemStack(Items.GOLD_BLOCK, 6)}) {
				p.getInventory().add(stack);
			}
			p.level().getServer().getPlayerList();
			ship.openCustomInventoryScreen(p);
			return 0;
		});
		Bot[] bots = server.computeOnServer(s -> new Bot[]{Bot.join(s, "Rowan"), Bot.join(s, "Maren")});
		on(server, p -> {
			Ship ship = ship(p);
			ship.setCrew(ship.crew().toggle(new Crew.Mate(bots[0].player().getUUID(), "Rowan")));
			return 0;
		});
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(20);
		TestCompat.clearToasts(context);
		context.waitTicks(1);
		context.takeScreenshot("ship_book_load");
		String[] pages = {"workshop", "looks", "crew"};
		for (int i = 0; i < 3; i++) {
			tab(context, 3 + i);
			context.takeScreenshot("ship_book_" + pages[i]);
		}
		on(server, p -> {
			p.closeContainer();
			bots[0].leave();
			bots[1].leave();
			return 0;
		});
		clean(context, server);
	}

	private static void tab(ClientGameTestContext context, int i) {
		context.runOnClient(mc -> {
			var tabs = mc.gui.screen().children().stream().filter(c -> c.getClass().getSimpleName().equals("Tab")).toList();
			((net.minecraft.client.gui.components.AbstractButton) tabs.get(i)).onPress(null);
		});
		TestCompat.clearToasts(context);
		context.waitTicks(10);
	}

	private static void photo(ClientGameTestContext context, TestServerContext server, String name, double x, double y, double z, double atX, double atY, double atZ) {
		double yaw = Math.toDegrees(Math.atan2(-(atX - x), atZ - z));
		double pitch = Math.toDegrees(Math.atan2(y - atY, Math.hypot(atX - x, atZ - z)));
		on(server, p -> {
			p.connection.teleport(x, Y + y - 1.62, z, (float) yaw, (float) pitch);
			return 0;
		});
		context.waitTicks(10);
		context.takeScreenshot(name);
	}

	// --- Sailing ---

	private static void sail(ClientGameTestContext context, TestServerContext server) {
		// Every level goes on the water from the quay, and is faster than the one before.
		double before = 0;
		for (ShipTier tier : ShipTier.values()) {
			server.runCommand("tp @p 0.5 " + Y + " -10.3 0 35");
			context.waitTicks(10);
			on(server, p -> {
				ItemStack stack = new ItemStack(Ships.ITEM);
				stack.set(Ships.LOOK, LOOKS[tier.ordinal()]);
				p.setItemInHand(InteractionHand.MAIN_HAND, stack);
				return 0;
			});
			context.waitTicks(5);
			context.getInput().pressKey(o -> o.keyUse);
			context.waitTicks(10);
			on(server, p -> {
				Ship ship = ship(p);
				check(ship.tier() == tier && ship.crew().isOwner(p) && p.getMainHandItem().isEmpty(), "The ship must be on the water and belong to the player");
				check(Math.abs(ship.getY() + tier.draft - WATER) < 0.15, tier + " must float, but its keel is at " + ship.getY());
				return 0;
			});
			if (tier == ShipTier.LONGSHIP) {
				// Its bow is far outside the box the game knows of.
				on(server, p -> {
					Ship ship = ship(p);
					ship.snapTo(0, ship.getY(), -4, 0, 0);
					p.connection.teleport(0.5, Y, -10.4, 0, 12);
					return 0;
				});
				context.waitTicks(15);
				context.getInput().pressKey(o -> o.keyUse);
				context.waitTicks(10);
				check(on(server, p -> p.getVehicle() instanceof Ship), "A click on the stern must reach the ship");
				on(server, p -> {
					p.stopRiding();
					return 0;
				});
			}
			on(server, p -> click(p, ship(p)));
			place(server, 0, 0, 0);
			context.waitTicks(20);
			double from = on(server, p -> p.getVehicle().getZ());
			context.getInput().holdKeyFor(o -> o.keyUp, 100);
			double way = on(server, p -> p.getVehicle().getZ()) - from;
			log(tier + ": " + String.format(Locale.ROOT, "%.1f", way) + " blocks in 5 s from a stand");
			check(way > before * 1.04 && way > 24, tier + " must be faster than the level before");
			before = way;
			if (tier.ordinal() >= ShipTier.LONGSHIP.ordinal()) {
				check(context.computeOnClient(mc -> ((Ship) mc.player.getVehicle()).sails) > 0.9f, "The sails must be set");
			}
			// A full circle has to fit between two banks of a river.
			place(server, 0, 60, 0);
			context.waitTicks(20);
			double[] box = {1e9, -1e9};
			float yaw = on(server, p -> p.getVehicle().getYRot());
			float turned = 0;
			int ticks = 0;
			context.getInput().holdKey(o -> o.keyUp);
			context.getInput().holdKey(o -> o.keyRight);
			while (turned < 360 && ticks < 500) {
				context.waitTicks(4);
				ticks += 4;
				double[] now = on(server, p -> new double[]{p.getVehicle().getX(), p.getVehicle().getYRot()});
				turned += net.minecraft.util.Mth.wrapDegrees((float) now[1] - yaw);
				yaw = (float) now[1];
				box = new double[]{Math.min(box[0], now[0]), Math.max(box[1], now[0])};
			}
			context.getInput().releaseKey(o -> o.keyUp);
			context.getInput().releaseKey(o -> o.keyRight);
			log(tier + ": a circle in " + ticks + " ticks, " + String.format(Locale.ROOT, "%.1f", box[1] - box[0]) + " wide");
			check(turned >= 360 && box[1] - box[0] < 34, tier + " must be able to turn");
			clean(context, server);
		}
	}

	/** A bank, a bridge, lilies and ice. */
	private static void land(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Ship ship = put(p, LOOKS[4], 0, 0, 0);
			click(p, ship);
			// A bridge that the hull fits under, but the mast does not.
			fill(p, -30, Y + 3, 40, 30, Y + 3, 44, Blocks.OAK_PLANKS);
			fill(p, -6, Y, 20, 6, Y, 24, Blocks.LILY_PAD);
			fill(p, -30, Y - 1, 60, 30, Y - 1, 66, ModBlocks.THIN_ICE);
			fill(p, -30, Y - 3, 90, 30, Y + 1, 90, Blocks.STONE);
			return 0;
		});
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(20);
		context.getInput().holdKey(o -> o.keyUp);
		float down = 0;
		double far = 0;
		boolean shot = false;
		for (int i = 0; i < 150; i++) {
			context.waitTicks(2);
			double z = on(server, p -> p.getVehicle().getZ());
			far = Math.max(far, z);
			float now = context.computeOnClient(mc -> ((Ship) mc.player.getVehicle()).down);
			if (z > 33 && z < 46) {
				down = Math.max(down, now);
				if (!shot && z > 36) {
					shot = true;
					context.takeScreenshot("ship_bridge");
				}
				if (z > 38 && z < 43) {
					check(now > 0.9f, "The mast must lie down under the bridge, " + now + " at " + z);
				}
			}
		}
		context.getInput().releaseKey(o -> o.keyUp);
		log("Under a bridge, through lilies and ice, stopped at " + far);
		check(down > 0.9f, "The mast must come down for the bridge");
		check(far > 82 && far + ShipTier.LONGSHIP.length / 2 < 90.4, "It must stop with its bow at the wall, not at " + far);
		check(context.computeOnClient(mc -> ((Ship) mc.player.getVehicle()).down) < 0.1f, "And the mast must be up again");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		// Backwards, away from the wall.
		context.getInput().holdKeyFor(o -> o.keyDown, 60);
		double back = on(server, p -> p.getVehicle().getZ());
		check(back < far - 3, "It must back away from the wall, from " + far + " to " + back);
		on(server, p -> {
			fill(p, -30, Y + 3, 40, 30, Y + 3, 44, Blocks.AIR);
			fill(p, -30, Y - 3, 90, 30, Y - 1, 90, Blocks.WATER);
			fill(p, -30, Y, 90, 30, Y + 1, 90, Blocks.AIR);
			fill(p, -30, Y - 1, 60, 30, Y - 1, 66, Blocks.WATER);
			fill(p, -6, Y, 20, 6, Y, 24, Blocks.AIR);
			return 0;
		});
		clean(context, server);
	}

	// --- Animals ---

	private static void animals(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Ship boat = put(p, LOOKS[0], 0, -8, 90);
			boat.setCrew(Crew.of(p));
			Mob horse = animal(p, "horse", 2, -12);
			horse.setLeashedTo(p, true);
			click(p, boat);
			check(boat.cargo().isEmpty() && horse.isLeashed(), "A horse is too big for a rowboat");
			horse.discard();
			Mob sheep = animal(p, "sheep", 2, -12);
			sheep.setLeashedTo(p, true);
			click(p, boat);
			check(boat.cargo().size() == 1 && !sheep.isLeashed() && p.getInventory().countItem(Items.LEAD) == 1, "A sheep fits, and the lead comes back");
			check(!boat.stow(animal(p, "chicken", 2, -12)), "But only one animal");
			sheep.discard();
			boat.discard();
			// Lily pads all around are no land.
			fill(p, -6, Y, 12, 6, Y, 28, Blocks.LILY_PAD);
			for (ShipTier tier : ShipTier.values()) {
				if (tier.ordinal() == 0) {
					continue;
				}
				Ship ship = put(p, LOOKS[tier.ordinal()], 0, 20, 0);
				int cows = 0;
				while (cows < 9 && ship.stow(animal(p, "cow", 2, -12))) {
					cows++;
				}
				check(cows == tier.animals, tier + " must carry " + tier.animals + " cows, not " + cows);
				for (int s = 0; s < tier.seats.size() - 1; s++) {
					check(animal(p, "villager", 2, -12).startRiding(ship), "Seat " + s + " of " + tier);
				}
				check(!animal(p, "villager", 2, -12).startRiding(ship) && p.startRiding(ship) && ship.getControllingPassenger() == p, "The helm must stay free for the crew");
				check(!ship.unload() && ship.cargo().size() == cows, "Nobody may be put into the sea");
				p.stopRiding();
				List.copyOf(ship.getPassengers()).forEach(Entity::discard);
				ship.discard();
			}
			p.level().getEntitiesOfClass(Mob.class, new AABB(-40, 0, -40, 40, 300, 200)).forEach(Entity::discard);
			fill(p, -6, Y, 12, 6, Y, 28, Blocks.AIR);
			// At the quay they get off on land.
			Ship ship = put(p, LOOKS[5], 0, -7.8, 90);
			for (String kind : new String[]{"cow", "horse", "sheep", "pig"}) {
				check(ship.stow(animal(p, kind, 2, -12)), "The " + kind + " must fit");
			}
			check(ship.unload() && ship.cargo().isEmpty(), "At the quay everyone must get off");
			for (Mob mob : p.level().getEntitiesOfClass(Mob.class, new AABB(-40, 0, -40, 40, 300, 200))) {
				check(mob.getZ() < -9 && mob.getY() > Y - 0.1, mob + " must stand on land");
			}
			return 0;
		});
		clean(context, server);
		// Nobody falls off on the way, and the way ashore is dry.
		on(server, p -> {
			Ship ship = put(p, LOOKS[5], 0, 10, 0);
			for (String kind : new String[]{"cow", "horse", "sheep", "pig", "chicken"}) {
				ship.stow(animal(p, kind, 2, -12));
			}
			click(p, ship);
			return 0;
		});
		context.waitTicks(10);
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.getInput().holdKeyFor(o -> o.keyUp, 100);
		TestCompat.clearToasts(context);
		context.takeScreenshot("ship_animals");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		on(server, p -> {
			check(ship(p).cargo().size() == 5 && ship(p).cargo().stream().allMatch(e -> e.position().distanceTo(ship(p).position()) < 7), "All five must still be on board");
			return 0;
		});
		clean(context, server);
	}

	// --- Other players ---

	private static void crew(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			Bot one = Bot.join(s, "Mate"), two = Bot.join(s, "Stranger");
			ServerPlayer mate = one.player(), stranger = two.player();
			for (ServerPlayer b : List.of(mate, stranger)) {
				b.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				b.teleportTo(0.5, Y, -10.5);
			}
			Ship ship = put(p, LOOKS[5], 0, 20, 0);
			ship.setCrew(Crew.of(p));
			full(ship);
			check(click(stranger, ship) && stranger.getVehicle() == ship && ship.getControllingPassenger() == null, "A stranger can ride along, but not steer");
			Vec3 helm = ship.getPassengerRidingPosition(stranger);
			ship.openCustomInventoryScreen(stranger);
			check(!(stranger.containerMenu instanceof ShipMenu), "And can't open the load");
			check(ship.getControllingPassenger() == null, "Nobody steers");
			for (int i = 0; i < 20; i++) {
				ship.hurtServer(p.level(), p.damageSources().playerAttack(stranger), 10);
			}
			check(ship.isAlive() && kept(ship, ShipTier.MOST_SLOTS), "And can't break it");
			enlist(stranger, ship, stranger);
			check(!ship.crew().allows(stranger), "Nor join by themselves");
			enlist(p, ship, mate);
			check(ship.crew().allows(mate), "The owner takes the mate into the crew");
			enlist(mate, ship, stranger);
			check(!ship.crew().allows(stranger), "Only the owner chooses");
			click(mate, ship);
			check(ship.getControllingPassenger() == mate && ship.getPassengerRidingPosition(mate).distanceTo(helm) > 0.5, "The mate steers from the helm");
			ship.openCustomInventoryScreen(mate);
			check(mate.containerMenu instanceof ShipMenu, "And opens the load");
			mate.closeContainer();
			click(p, ship);
			check(p.getVehicle() == ship && ship.getControllingPassenger() == mate, "The owner comes along");
		});
		context.waitTicks(20);
		// The mate steers, and the owner sees it.
		double from = context.computeOnClient(mc -> mc.player.getZ());
		for (int i = 0; i < 40; i++) {
			server.runOnServer(s -> {
				ServerPlayer mate = s.getPlayerList().getPlayerByName("Mate");
				Vec3 at = mate.getVehicle().position();
				bot("Mate").steer(at.add(0, 0, 0.7));
			});
			context.waitTicks(1);
		}
		context.waitTicks(10);
		double way = context.computeOnClient(mc -> mc.player.getZ()) - from;
		check(way > 20, "Everyone on board must come along, but the owner went " + way);
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			Ship ship = ship(p);
			// Whoever leaves the game leaves the ship to the others.
			bot("Mate").leave();
			check(!ship.isRemoved() && ship.getControllingPassenger() == p, "The next one of the crew is at the helm");
			bot("Stranger").leave();
			check(kept(ship, ShipTier.MOST_SLOTS), "Nothing may be lost");
		});
		clean(context, server);
	}

	/** A big wave in a winter storm: it washes people off a small one, never off a large one, and the animals and the load stay. */
	private static void storm(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("fillbiome -8 " + (Y - 4) + " 10 8 " + (Y + 6) + " 30 minecraft:ocean");
		server.runCommand("season set winter");
		server.runCommand("weather thunder");
		context.waitTicks(130);
		for (int i : new int[]{0, 3}) {
			on(server, p -> {
				Ship ship = put(p, LOOKS[i], 0, 20, 0);
				ship.setCrew(Crew.of(p));
				full(ship);
				check(ship.stow(animal(p, "sheep", 2, -12)) && click(p, ship), "Both on board");
				return 0;
			});
			context.waitTicks(5);
			on(server, p -> {
				Ship ship = ship(p);
				log("Season " + net.livingseasons.season.SeasonClock.season() + ", thunder " + p.level().isThundering() + ", " + p.level().getBiome(ship.blockPosition()).getRegisteredName());
				check(p.level().isThundering() && net.livingseasons.survival.TerrainEffects.isRoughSea(p.level(), ship), "The sea must be rough");
				try {
					var tick = java.util.Arrays.stream(net.livingseasons.survival.TerrainEffects.class.getDeclaredMethods()).filter(m -> m.getName().equals("tick")).findFirst().orElseThrow();
					p.tickCount = 1000 - p.getId() % 10;
					for (int n = 0; n < 3000 && p.getVehicle() == ship; n++) {
						tick.invoke(null, p.level(), p);
					}
				} catch (ReflectiveOperationException e) {
					throw new AssertionError(e);
				}
				check((p.getVehicle() == ship) == (i == 3), LOOKS[i].tier() + " in a storm");
				check(ship.cargo().size() == 1 && kept(ship, ship.tier().slots), "The sheep and the load must stay on board");
				return 0;
			});
			clean(context, server);
		}
		server.runCommand("season set summer");
		server.runCommand("weather clear");
		context.waitTicks(20);
	}

	// --- Pictures for the guide ---

	private static void photos(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1280, 800);
		// A wooded shore behind the water instead of the wall.
		server.runCommand("fill -31 " + (Y - 4) + " -30 31 " + (Y - 1) + " -12 grass_block");
		for (int[] t : new int[][]{{-24, -20}, {-17, -15}, {-9, -22}, {-3, -16}, {5, -21}, {11, -15}, {18, -20}, {25, -16}, {-28, -14}, {29, -23}, {-13, -27}, {1, -27}, {14, -27}, {-21, -28}, {22, -28}}) {
			server.runCommand("place feature minecraft:" + (t[0] % 2 == 0 ? "spruce " : "oak ") + t[0] + " " + Y + " " + t[1]);
		}
		server.runCommand("time set 2000");
		server.runCommand("gamemode spectator @p");
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		for (int i = 0; i < LOOKS.length; i++) {
			ShipLook look = LOOKS[i];
			float l = look.tier().length;
			on(server, p -> {
				laden(put(p, look, 0, 2, 55));
				return 0;
			});
			sails(context);
			photo(context, server, "photo_" + (i + 1), -l * 0.3, 1.6 + l * 0.22, 3.4 + l * 0.8, 0, 0.6 + l * 0.2, 2);
			clean(context, server);
		}
		// The whole fleet.
		on(server, p -> {
			double[] x = {-13.5, -10.5, -6.4, -1, 5.2, 12.2}, z = {8, 6.5, 5, 3, 1, -1};
			for (int i = 0; i < LOOKS.length; i++) {
				laden(put(p, LOOKS[i], x[i], z[i], 8));
			}
			return 0;
		});
		sails(context);
		photo(context, server, "photo_fleet", -5, 5.4, 21, -2.4, 2.6, 2);
		clean(context, server);
		// With friends and animals on board.
		on(server, p -> {
			Ship ship = laden(put(p, LOOKS[4], 0, 2, 60));
			for (String kind : new String[]{"horse", "cow", "sheep", "pig"}) {
				check(ship.stow(animal(p, kind, 2, -12)), kind);
			}
			for (String name : new String[]{"Rowan", "Maren", "Tolk", "Wren", "Birk", "Ylva"}) {
				ServerPlayer b = Bot.join(p.level().getServer(), name).player();
				b.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				ship.setCrew(ship.crew().toggle(new Crew.Mate(b.getUUID(), name)));
				check(b.startRiding(ship), name);
				b.setYRot(55);
				b.setYHeadRot(55);
			}
			return 0;
		});
		sails(context);
		photo(context, server, "photo_crew", 2.5, 5, 12, 0, 1.9, 2);
		on(server, p -> {
			for (String name : new String[]{"Rowan", "Maren", "Tolk", "Wren", "Birk", "Ylva"}) {
				bot(name).leave();
			}
			return 0;
		});
		clean(context, server);
		// A small dragon on deck, and a shot from the side.
		on(server, p -> {
			Ship ship = put(p, LOOKS[5], 0, 2, -50);
			var d = net.livingseasons.dragon.Dragons.DRAGON.create(p.level(), EntitySpawnReason.COMMAND);
			d.snapTo(2, Y, -12, 0, 0);
			d.setKind(net.livingseasons.dragon.DragonKind.EMBER);
			d.setGrowth(0.62f);
			d.tame(p);
			p.level().addFreshEntity(d);
			check(ship.stow(d), "The dragon must fit");
			return 0;
		});
		sails(context);
		photo(context, server, "photo_dragon", -4, 6.2, 12.5, 0, 2.2, 2);
		clean(context, server);
		on(server, p -> {
			Ship ship = put(p, LOOKS[5], 0, 3, 90);
			ship.setCrew(Crew.of(p));
			Bot gunner = Bot.join(p.level().getServer(), "Rowan");
			ServerPlayer b = gunner.player();
			b.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
			ship.setCrew(ship.crew().toggle(new Crew.Mate(b.getUUID(), "Rowan")));
			b.startRiding(ship);
			b.setYRot(0);
			b.setYHeadRot(0);
			return 0;
		});
		sails(context);
		photo(context, server, "photo_x", 5.5, 3.6, 16, 0, 2.6, 3);
		on(server, p -> {
			ServerPlayer b = bot("Rowan").player();
			b.setYRot(0);
			b.setXRot(-8);
			try {
				var fire = Ship.class.getDeclaredMethod("fire", ServerPlayer.class);
				fire.setAccessible(true);
				fire.invoke(b.getVehicle(), b);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
			return 0;
		});
		context.waitTicks(3);
		context.takeScreenshot("photo_cannon");
		on(server, p -> {
			bot("Rowan").leave();
			return 0;
		});
		clean(context, server);
		context.runOnClient(mc -> mc.gui.hud.toggle());
		server.runCommand("gamemode survival @p");
	}

	private static Ship laden(Ship ship) {
		for (int s = 0; s < ship.getContainerSize() * 2 / 3; s++) {
			ship.setItem(s, new ItemStack(Items.WHEAT, 5));
		}
		return ship;
	}

	private static void sails(ClientGameTestContext context) {
		context.waitTicks(15);
		context.runOnClient(mc -> mc.level.getEntitiesOfClass(Ship.class, mc.player.getBoundingBox().inflate(80)).forEach(ship -> ship.showOff = true));
		context.waitTicks(35);
	}

	private static Bot bot(String name) {
		try {
			var all = Bot.class.getDeclaredField("ALL");
			all.setAccessible(true);
			return ((List<?>) all.get(null)).stream().map(Bot.class::cast).filter(b -> b.name.equals(name)).findFirst().orElseThrow();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void enlist(ServerPlayer by, Ship ship, ServerPlayer who) {
		try {
			var m = Ships.class.getDeclaredMethod("enlist", ServerPlayer.class, Ship.class, java.util.UUID.class);
			m.setAccessible(true);
			m.invoke(null, by, ship, who.getUUID());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	// --- Cannons ---

	private static void cannon(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Ship ship = put(p, LOOKS[5], 0, 20, 0);
			ship.setCrew(Crew.of(p));
			ship.setItem(0, new ItemStack(Items.GUNPOWDER, 3));
			fill(p, 10, Y, 21, 14, Y, 25, Blocks.STONE);
			click(p, ship);
			return 0;
		});
		context.waitTicks(20);
		int[] ids = on(server, p -> {
			Mob zombie = animal(p, "husk", 12, 23.5);
			zombie.setNoGravity(false);
			zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
			zombie.setPos(12, Y + 1, 23.5);
			Mob cow = animal(p, "cow", 12, 22.5);
			cow.setPos(12, Y + 1, 22.5);
			cow.setNoAi(true);
			return new int[]{zombie.getId(), cow.getId()};
		});
		context.waitTicks(10);
		for (int i = 0; i < 2; i++) {
			// Aimed as a player does, from the eye.
			float[] aim = on(server, p -> {
				Entity foe = p.level().getEntity(ids[0]);
				Vec3 to = (foe == null ? new Vec3(12, Y + 2, 23.5) : foe.getEyePosition()).subtract(p.getVehicle().position().add(2.3, 1.9, 3.45));
				return new float[]{(float) Math.toDegrees(Math.atan2(-to.x, to.z)), (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()))};
			});
			context.runOnClient(mc -> {
				mc.player.setYRot(aim[0]);
				mc.player.setXRot(aim[1]);
			});
			context.waitTicks(3);
			context.getInput().pressKey(o -> o.keyJump);
			context.waitTicks(4);
			if (i == 0) {
				context.takeScreenshot("ship_cannon");
			}
			context.getInput().pressKey(o -> o.keyJump);
			context.waitTicks(65);
		}
		on(server, p -> {
			Entity foe = p.level().getEntity(ids[0]), cow = p.level().getEntity(ids[1]);
			int left = ship(p).countItem(Items.GUNPOWDER);
			check(left == 1, "Two shots must take two gunpowder, and the second press at once none, left " + left);
			check(foe == null || !foe.isAlive(), "Two shots must kill a husk, it has " + (foe instanceof LivingEntity l ? l.getHealth() : 0));
			check(cow instanceof LivingEntity l && l.getHealth() == l.getMaxHealth(), "The cow beside it must be fine");
			check(p.level().getBlockState(new BlockPos(12, Y, 23)).is(Blocks.STONE), "No block may break");
			fill(p, 10, Y, 21, 14, Y, 25, Blocks.AIR);
			return 0;
		});
		clean(context, server);
	}

	// --- Nothing gets lost ---

	private static void load(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Ship ship = put(p, LOOKS[0], 0, 0, 90);
			ship.setCrew(Crew.of(p));
			while (ship.tier().next() != null) {
				full(ship);
				int slots = ship.tier().slots;
				ShipTier next = ship.tier().next();
				check(!upgrade(p, ship), "Without the materials there is no " + next);
				next.costs.forEach(c -> {
					for (int left = c.count(); left > 0; left -= 64) {
						p.getInventory().add(new ItemStack(c.item(), Math.min(64, left)));
					}
				});
				check(upgrade(p, ship) && ship.tier() == next && kept(ship, slots), "The load must stay when it becomes a " + next);
				check(p.getInventory().isEmpty(), "All the materials must be taken for " + next);
			}
			full(ship);
			p.closeContainer();
			for (int i = 0; i < 20; i++) {
				ship.hurtServer(p.level(), p.damageSources().playerAttack(p), 10);
			}
			ship.hurtServer(p.level(), p.damageSources().explosion(null, null), 100);
			ship.hurtServer(p.level(), p.damageSources().lava(), 100);
			check(ship.isAlive() && kept(ship, ShipTier.MOST_SLOTS), "A full ship must not break");
			ship.stow(animal(p, "horse", 0, -12));
			ship.stow(animal(p, "llama", 0, -12));
			return 0;
		});
		server.runCommand("forceload remove all");
		server.runCommand("forceload add 2990 2990 3010 3010");
		server.runCommand("fill 2990 " + (Y - 1) + " 2990 3010 " + (Y - 1) + " 3010 grass_block");
		server.runCommand("tp @p 3000.5 " + Y + " 3000.5 0 0");
		for (int i = 0; i < 80 && server.computeOnServer(s -> !ships(s.overworld()).isEmpty()); i++) {
			context.waitTicks(10);
		}
		check(server.computeOnServer(s -> ships(s.overworld()).isEmpty()), "The ship must be unloaded for this test");
		server.runCommand("tp @p 0.5 " + Y + " -10.5 0 20");
		for (int i = 0; i < 80 && server.computeOnServer(s -> ships(s.overworld()).isEmpty()); i++) {
			context.waitTicks(10);
		}
		context.waitTicks(20);
		on(server, p -> {
			Ship ship = ship(p);
			check(kept(ship, ShipTier.MOST_SLOTS) && ship.cargo().size() == 2 && ship.crew().isOwner(p), "The load, the animals and the crew must be there after the land was unloaded");
			click(p, ship);
			check(p.getVehicle() == ship, "At the helm");
			return 0;
		});
		context.waitTicks(40);
	}

	/** The player left the game at the helm. */
	private static void relog(ClientGameTestContext context, TestWorldSave save) {
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(60);
			on(server, p -> {
				check(p.getVehicle() instanceof Ship, "The player must be on the ship again, not on " + p.getVehicle());
				Ship ship = (Ship) p.getVehicle();
				check(kept(ship, ShipTier.MOST_SLOTS) && ship.cargo().size() == 2 && ship.getControllingPassenger() == p && ships(p.level()).size() == 1, "With the load, the animals and the helm");
				p.stopRiding();
				check(p.getZ() < -9.9 || p.getY() > Y - 1.5, "Off the ship, not under water: " + p.position());
				p.getInventory().clearContent();
				ship.clearContent();
				ship.cargo().forEach(Entity::discard);
				for (int i = 0; i < 20 && ship.isAlive(); i++) {
					ship.hurtServer(p.level(), p.damageSources().playerAttack(p), 10);
				}
				check(!ship.isAlive(), "An empty ship must break");
				var drops = p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, ship.getBoundingBox().inflate(4));
				check(drops.size() == 1 && drops.getFirst().getItem().is(Ships.ITEM) && ShipItem.look(drops.getFirst().getItem()).tier() == ShipTier.DRAGON_SHIP, "It must drop with its level, not " + drops);
				return 0;
			});
			log("Nothing got lost");
		}
	}

	private static boolean upgrade(ServerPlayer p, Ship ship) {
		ShipTier before = ship.tier();
		// As the button of the book does it.
		try {
			var m = Ships.class.getDeclaredMethod("upgrade", ServerPlayer.class, Ship.class);
			m.setAccessible(true);
			m.invoke(null, p, ship);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
		return ship.tier() != before;
	}

	private static void full(Ship ship) {
		for (int i = 0; i < ship.getContainerSize(); i++) {
			ship.setItem(i, new ItemStack(i % 2 == 0 ? Items.DIAMOND : Items.EMERALD, i % 64 + 1));
		}
	}

	private static boolean kept(Ship ship, int slots) {
		for (int i = 0; i < slots; i++) {
			ItemStack stack = ship.getItem(i);
			if (!stack.is(i % 2 == 0 ? Items.DIAMOND : Items.EMERALD) || stack.getCount() != i % 64 + 1) {
				return false;
			}
		}
		return true;
	}

	// --- Tools ---

	private static Ship put(ServerPlayer p, ShipLook look, double x, double z, float yaw) {
		Ship ship = Ships.spawn(p.level(), new Vec3(x, WATER - look.tier().draft, z), yaw, look);
		check(ship != null, "The ship must be there");
		return ship;
	}

	/** Puts the ship that the player steers somewhere, as a portal does. */
	private static void place(TestServerContext server, double x, double z, float yaw) {
		on(server, p -> {
			Entity ship = p.getVehicle();
			check(ship instanceof Ship, "The player must be on the ship");
			ship.teleportTo(p.level(), x, ship.getY(), z, java.util.Set.of(), yaw, 0, false);
			return 0;
		});
	}

	private static void clean(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.stopRiding();
			ships(p.level()).forEach(c -> {
				c.clearContent();
				List.copyOf(c.getPassengers()).forEach(Entity::discard);
				c.discard();
			});
			p.connection.teleport(0.5, Y, -13.5, 0, 0);
			return 0;
		});
		server.runCommand("kill @e[type=!player]");
		server.runCommand("clear @p");
		context.waitTicks(10);
	}

	private static List<Ship> ships(ServerLevel level) {
		return level.getEntitiesOfClass(Ship.class, new AABB(-200, 0, -200, 200, 400, 300));
	}

	private static Ship ship(ServerPlayer p) {
		return ships(p.level()).stream().findFirst().orElseThrow(() -> new AssertionError("No ship"));
	}

	private static Mob animal(ServerPlayer p, String type, double x, double z) {
		Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(type)).create(p.level(), EntitySpawnReason.COMMAND);
		mob.snapTo(x, Y, z, 0, 0);
		if (mob instanceof AbstractHorse horse) {
			horse.setTamed(true);
		}
		p.level().addFreshEntity(mob);
		return mob;
	}

	private static boolean click(ServerPlayer p, Entity entity) {
		return entity.interact(p, InteractionHand.MAIN_HAND, entity.position()).consumesAction();
	}

	private static void fill(ServerPlayer p, int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
		for (BlockPos b : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
			p.level().setBlock(b, block.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[ShipTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
