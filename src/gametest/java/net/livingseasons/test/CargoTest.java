package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.carts.Cage;
import net.livingseasons.carts.Cargo;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.Carts;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Dragons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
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
 * Animals, monsters and dragons on carts and in cages, in a real world: who may be loaded, that nobody gets hurt or lost,
 * three pairs of animals in front of the long wagon, and a cage under a flying dragon. LS_PART picks parts by name: looks,
 * bed, team, cage, fly, hang.
 */
public class CargoTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");
	private static final CartLook NORTH = new CartLook(CartTier.DRAGON_WAGON, Blocks.SPRUCE_PLANKS, CartLook.Roof.OPEN, CartLook.Pattern.STRIPES, DyeColor.RED, DyeColor.WHITE, CartLook.Lamp.LANTERN, CartLook.Metal.IRON);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if (PART.equals("photos")) {
			photos(context);
			return;
		}
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false",
				"time set 3000", "weather clear", "season set summer", "difficulty normal", "forceload add -48 -48 48 180",
				"fill -45 " + (Y - 1) + " -45 45 " + (Y - 1) + " 40 grass_block", "fill -45 " + (Y - 1) + " 41 45 " + (Y - 1) + " 130 grass_block", "tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(140);
			server.runCommand("clear @p");
			if ("looks".matches(PART)) {
				looks(context, server);
			}
			if ("team".matches(PART)) {
				team(context, server);
			}
			if ("cage".matches(PART)) {
				cage(context, server);
			}
			if ("fly".matches(PART)) {
				fly(context, server);
			}
			if ("bed".matches(PART)) {
				bed(context, server);
			}
		}
		if ("bed".matches(PART)) {
			relog(context, save);
		}
		if ("hang".matches(PART)) {
			hang(context, save);
		}
	}

	// --- Looks ---

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		CartLook tent = new CartLook(CartTier.DRAGON_WAGON, Blocks.DARK_OAK_PLANKS, CartLook.Roof.CLOTH, CartLook.Pattern.STRIPES, DyeColor.GREEN, DyeColor.WHITE, CartLook.Lamp.LANTERN, CartLook.Metal.GOLD);
		CartLook hall = new CartLook(CartTier.DRAGON_WAGON, Blocks.OAK_PLANKS, CartLook.Roof.WOOD, CartLook.Pattern.PLAIN, DyeColor.BLUE, DyeColor.YELLOW, CartLook.Lamp.SOUL, CartLook.Metal.COPPER);
		on(server, p -> {
			Cart one = Carts.spawn(p.level(), new Vec3(0, Y, 20), 180, NORTH);
			for (int i = 0; i < 6; i++) {
				check(one.harness(mob(p, "horse", 0, 12)), "Six horses must go in front, not " + i);
			}
			check(!one.harness(mob(p, "horse", 6, 12)), "There is no room for a seventh");
			check(one.stow(dragon(p, DragonKind.EMBER, 0.62f, 0, 26)), "A young dragon must fit");
			Cart two = Carts.spawn(p.level(), new Vec3(12, Y, 20), 180, tent);
			two.harness(mob(p, "horse", 12, 12));
			two.harness(mob(p, "mule", 12, 12));
			two.stow(mob(p, "cow", 12, 26));
			two.stow(mob(p, "cow", 12, 26));
			two.stow(mob(p, "pig", 12, 26));
			two.stow(mob(p, "sheep", 12, 26));
			Cart three = Carts.spawn(p.level(), new Vec3(-12, Y, 20), 180, hall);
			for (int i = 0; i < 4; i++) {
				three.harness(mob(p, i % 2 == 0 ? "horse" : "donkey", -12, 12));
			}
			Cart four = Carts.spawn(p.level(), new Vec3(24, Y, 20), 180, NORTH);
			for (int i = 0; i < 4; i++) {
				four.harness(mob(p, "horse", 24, 12));
			}
			check(four.stow(caged(p, dragon(p, DragonKind.FROST, 0.3f, 24, 26))) && four.stow(caged(p, mob(p, "husk", 24, 28))), "Two cages must fit");
			Carts.spawn(p.level(), new Vec3(-24, Y, 20), 180, NORTH);
			caged(p, mob(p, "husk", -30, 10));
			caged(p, mob(p, "creeper", -33, 10));
			caged(p, dragon(p, DragonKind.TIDE, 0.6f, -37, 10));
			p.level().addFreshEntity(at(Carts.CAGE.create(p.level(), EntitySpawnReason.COMMAND), -27, 10));
			return 0;
		});
		server.runCommand("gamemode spectator @p");
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(100);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		TestCompat.clearToasts(context);
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
		photo(context, server, "cargo_wagon_front", -4.6, 3, 9, 0, 1.1, 16.5);
		photo(context, server, "cargo_wagon_side", 7, 3.2, 16, 0, 1.2, 17);
		photo(context, server, "cargo_wagon_back", 4, 3.6, 27, 0, 1.2, 19);
		photo(context, server, "cargo_wagon_close", -2.6, 2.6, 14, 0, 1.7, 18.4);
		photo(context, server, "cargo_tent", 7.4, 3, 13.6, 12, 1.4, 19);
		photo(context, server, "cargo_tent_back", 15.5, 2.6, 26.5, 12, 1.4, 20);
		photo(context, server, "cargo_hall", -16.8, 3, 13.5, -12, 1.4, 19);
		photo(context, server, "cargo_cages", 28.6, 3, 18, 24, 1.6, 20.5);
		photo(context, server, "cargo_empty", -20.5, 4.4, 24.5, -24, 0.9, 19.5);
		photo(context, server, "cargo_cages_ground", -31.5, 2.2, 4.8, -32, 0.9, 10);
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
		server.runCommand("gamemode survival @p");
		clean(context, server);
	}

	/** Pictures of a dragon with a cage over real land. Only when asked for by name. */
	private static void photos(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 2500", "weather clear", "season set summer", "gamemode creative @p"}) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(12));
			context.getInput().resizeWindow(1280, 720);
			on(server, p -> {
				Vec3 at = p.position().add(0, 26, 0);
				p.teleportTo(at.x, at.y, at.z);
				Dragon d = dragon(p, DragonKind.EMBER, 2f, at.x, at.z);
				d.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				d.setOrderedToSit(false);
				d.setInSittingPose(false);
				Dragon small = dragon(p, DragonKind.FROST, 0.55f, at.x, at.z);
				Cage cage = caged(p, small);
				d.setPos(at);
				cage.setPos(at.add(0, -5, 0));
				p.startRiding(d, true, true);
				click(p, cage);
				check(cage.getVehicle() == d, "The cage must hang");
				return 0;
			});
			context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
			context.getInput().holdKeyFor(o -> o.keyJump, 20);
			context.waitTicks(300);
			context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
			TestCompat.clearToasts(context);
			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(30);
			for (int i = 0; i < 6; i++) {
				float turn = 55 + i * 50;
				int step = i;
				context.runOnClient(mc -> {
					mc.player.setYRot(mc.player.getYRot() + turn);
					mc.player.setXRot(18 + 6 * (step % 3));
				});
				context.waitTicks(1);
				context.takeScreenshot("cargo_photo_" + i);
				context.runOnClient(mc -> {
					mc.player.setYRot(mc.player.getYRot() - turn);
					mc.player.setXRot(0);
				});
				context.waitTicks(16);
			}
			context.getInput().releaseKey(o -> o.keyUp);
			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
		}
	}

	// --- The bed of a cart ---

	private static void bed(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.teleportTo(4, Y, 6);
			Cart cart = Carts.spawn(p.level(), new Vec3(0.5, Y, 6), 0, NORTH.withTier(CartTier.HANDCART));
			// One cow is all a handcart takes.
			Mob cow = mob(p, "cow", 3, 8);
			Mob second = mob(p, "cow", 3, 9);
			lead(p, cow);
			click(p, cart);
			check(cart.cargo().contains(cow) && Cargo.isCarried(cow) && !cow.isLeashed() && count(p) == 1, "The cow must be on the cart and the lead come back, " + cart.cargo() + ", " + count(p));
			lead(p, second);
			click(p, cart);
			check(cart.cargo().size() == 1 && second.isLeashed(), "There is no room for a second one");
			second.removeLeash();
			check(cart.riders().isEmpty() && cart.animals().isEmpty(), "A cow does not drive and does not pull");
			Mob big = dragon(p, DragonKind.VOID, 0.3f, 3, 12);
			lead(p, big);
			click(p, cart);
			check(cart.cargo().size() == 1 && !big.isPassenger(), "A dragon is too big for a handcart");
			cart.setLook(cart.look().withTier(CartTier.DRAGON_WAGON));
			click(p, cart);
			check(cart.cargo().contains(big), "But not for the long wagon");
			// A horse can stand on it as well as pull it.
			Mob horse = mob(p, "horse", 3, 4);
			lead(p, horse);
			p.setShiftKeyDown(true);
			click(p, cart);
			p.setShiftKeyDown(false);
			check(cart.cargo().contains(horse) && cart.animals().isEmpty(), "With sneaking a horse goes on the bed");
			horse.stopRiding();
			check(!cart.cargo().contains(horse) && horse.distanceTo(cart) > 1.5 && horse.onGround() | horse.getY() < Y + 0.1, "And gets off next to it, not at " + horse.position());
			lead(p, horse);
			click(p, cart);
			check(cart.animals().contains(horse) && cart.cargo().size() == 2, "Without it pulls, " + cart.animals());
			// Who does not come along.
			Mob wild = Dragons.spawnWild(p.level(), new Vec3(5, Y, 14), DragonKind.SUN, 0.3f, new BlockPos(5, Y, 14), 8);
			check(!shut(p, wild), "A wild dragon must not be caught");
			wild.discard();
			// Nothing hurts them, nobody goes for them, they stay calm.
			float health = cow.getHealth();
			cow.hurtServer(p.level(), p.damageSources().playerAttack(p), 5);
			cow.hurtServer(p.level(), p.damageSources().inWall(), 5);
			cow.hurtServer(p.level(), p.damageSources().explosion(null, null), 50);
			check(cow.getHealth() == health && !cow.canBeSeenAsEnemy() && !cow.isEffectiveAi(), "Nothing may hurt someone on a cart");
			for (int i = 0; i < 20; i++) {
				cart.hurtServer(p.level(), p.damageSources().playerAttack(p), 10);
			}
			check(cart.isAlive(), "A cart with animals on it must not break");
			// Heavy loads need many animals.
			double one = cart.topSpeed();
			for (int i = 0; i < 5; i++) {
				Mob more = mob(p, "horse", 0, 12);
				more.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(horse.getAttributeBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
				check(cart.harness(more), "Six in front");
			}
			log("It needs " + cart.needs() + " animals, one pulls it at " + one + ", six at " + cart.topSpeed());
			check(cart.topSpeed() > one * 1.8, "Six must be much faster than one");
			return 0;
		});
		context.waitTicks(40);
		check(context.computeOnClient(mc -> {
			Cart cart = mc.level.getEntitiesOfClass(Cart.class, mc.player.getBoundingBox().inflate(20)).getFirst();
			return cart.cargo().size() == 2 && cart.animals().size() == 6 && cart.riders().isEmpty();
		}), "The player's own game must know who pulls and who is carried");
		// Out of reach, until it is not loaded any more, and back.
		server.runCommand("forceload remove all");
		server.runCommand("forceload add 2990 2990 3010 3010");
		server.runCommand("fill 2990 " + (Y - 1) + " 2990 3010 " + (Y - 1) + " 3010 grass_block");
		server.runCommand("tp @p 3000.5 " + Y + " 3000.5 0 0");
		for (int i = 0; i < 80 && server.computeOnServer(s -> !carts(s.overworld()).isEmpty()); i++) {
			context.waitTicks(10);
		}
		check(server.computeOnServer(s -> carts(s.overworld()).isEmpty()), "The cart must be unloaded for this test");
		server.runCommand("tp @p 4 " + Y + " 6 90 20");
		for (int i = 0; i < 80 && server.computeOnServer(s -> carts(s.overworld()).isEmpty()); i++) {
			context.waitTicks(10);
		}
		context.waitTicks(20);
		on(server, p -> {
			Cart cart = carts(p.level()).getFirst();
			check(cart.cargo().size() == 2 && cart.animals().size() == 6, "All must be there after the land was unloaded: " + cart.getPassengers());
			check(cart.stow(caged(p, mob(p, "sheep", 4, 12))), "And a cage fits too");
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			click(p, cart);
			check(p.getVehicle() == cart && cart.getControllingPassenger() == p, "On the bench");
			return 0;
		});
		context.waitTicks(40);
	}

	private static void relog(ClientGameTestContext context, TestWorldSave save) {
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(60);
			on(server, p -> {
				check(p.getVehicle() instanceof Cart cart && cart.cargo().size() == 3 && cart.animals().size() == 6 && cart.getControllingPassenger() == p,
					"After leaving the game all must be on the cart, not " + p.getVehicle());
				return 0;
			});
			double from = on(server, p -> p.getVehicle().getZ());
			context.getInput().holdKeyFor(o -> o.keyUp, 60);
			check(on(server, p -> p.getVehicle().getZ()) > from + 5, "And it must drive on");
			context.waitTicks(30);
			on(server, p -> {
				Cart cart = (Cart) p.getVehicle();
				List<Entity> cargo = cart.cargo();
				Cage cage = (Cage) cargo.stream().filter(e -> e instanceof Cage).findFirst().orElseThrow();
				check(cage.occupant() != null, "The sheep must be in its cage");
				cart.unload();
				check(cart.cargo().isEmpty() && cart.animals().size() == 6, "All must get off");
				for (Entity e : cargo) {
					check(!e.isPassenger() && e.distanceTo(cart) < 12 && p.level().noBlockCollision(e, e.getBoundingBox()) && !e.getBoundingBox().intersects(cart.getBoundingBox()), "On free ground, not at " + e.position());
					check(!(e instanceof Mob mob) || mob.isEffectiveAi() && mob.getHealth() == mob.getMaxHealth(), "Awake and well");
				}
				return 0;
			});
			context.waitTicks(20);
			log("Nobody got lost");
		}
	}

	// --- Three pairs ---

	private static void team(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.teleportTo(3, Y, 3);
			Cart cart = Carts.spawn(p.level(), new Vec3(0.5, Y, 4), 0, NORTH);
			for (int i = 0; i < 6; i++) {
				Mob horse = mob(p, "horse", 0, 8);
				horse.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0.225);
				check(cart.harness(horse), "Six in front");
			}
			check(cart.stow(dragon(p, DragonKind.EMBER, 0.62f, 3, 0)), "The dragon must fit");
			// The quest line gives leads, and a click with one means something else.
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			check(click(p, cart) && p.getVehicle() == cart, "On the bench");
			return 0;
		});
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
		context.waitTicks(40);
		double from = on(server, p -> p.getVehicle().getZ());
		context.getInput().holdKeyFor(o -> o.keyUp, 100);
		log("Six horses and a dragon: " + (on(server, p -> p.getVehicle().getZ()) - from) + " blocks in 5 s");
		TestCompat.clearToasts(context);
		context.takeScreenshot("cargo_drive");
		context.waitTicks(20);
		// A full circle to the right.
		place(server, 0, 40, 0);
		context.waitTicks(20);
		double[] box = {1e9, -1e9, 1e9, -1e9};
		float before = on(server, p -> p.getVehicle().getYRot());
		context.getInput().holdKey(o -> o.keyUp);
		context.getInput().holdKey(o -> o.keyRight);
		float turned = 0;
		int ticks = 0;
		while (turned < 360 && ticks < 500) {
			context.waitTicks(2);
			ticks += 2;
			double[] now = on(server, p -> new double[]{p.getVehicle().getX(), p.getVehicle().getZ(), p.getVehicle().getYRot()});
			turned += net.minecraft.util.Mth.wrapDegrees((float) now[2] - before);
			before = (float) now[2];
			box = new double[]{Math.min(box[0], now[0]), Math.max(box[1], now[0]), Math.min(box[2], now[1]), Math.max(box[3], now[1])};
			if (ticks == 60) {
				context.takeScreenshot("cargo_turn");
			}
		}
		context.getInput().releaseKey(o -> o.keyUp);
		context.getInput().releaseKey(o -> o.keyRight);
		log("A circle took " + ticks + " ticks, " + (box[1] - box[0]) + " by " + (box[3] - box[2]));
		check(turned >= 360 && box[1] - box[0] < 16, "It must turn in a circle of 16 blocks");
		// A lane seven blocks wide with a corner: the pairs in front must find their way around it.
		on(server, p -> {
			fill(p, -4, Y, 40, -4, Y + 2, 70, Blocks.STONE_BRICKS);
			fill(p, 4, Y, 40, 4, Y + 2, 62, Blocks.STONE_BRICKS);
			fill(p, -30, Y, 70, 4, Y + 2, 70, Blocks.STONE_BRICKS);
			fill(p, 4, Y, 62, 30, Y + 2, 62, Blocks.STONE_BRICKS);
			fill(p, 4, Y, 70, 30, Y + 2, 70, Blocks.STONE_BRICKS);
			return 0;
		});
		place(server, 0, 45, 0);
		context.waitTicks(20);
		// As a careful driver would: ahead, and to the left as soon as the corner is there.
		boolean shot = false;
		for (int i = 0; i < 400 && on(server, p -> p.getVehicle().getX()) < 14; i++) {
			double[] now = on(server, p -> new double[]{p.getVehicle().getX(), p.getVehicle().getZ(), net.minecraft.util.Mth.wrapDegrees(p.getVehicle().getYRot())});
			double wanted = now[1] < 61 ? 0 : -90;
			double off = net.minecraft.util.Mth.wrapDegrees(wanted - now[2]);
			boolean left = off < -4;
			boolean right = off > 4;
			context.getInput().holdKey(o -> o.keyUp);
			if (left) {
				context.getInput().holdKeyFor(o -> o.keyLeft, 2);
			} else if (right) {
				context.getInput().holdKeyFor(o -> o.keyRight, 2);
			} else {
				context.waitTicks(2);
			}
			if (now[2] < -40 && !shot) {
				shot = true;
				context.takeScreenshot("cargo_corner");
			}
		}
		context.getInput().releaseKey(o -> o.keyUp);
		double[] end = on(server, p -> new double[]{p.getVehicle().getX(), p.getVehicle().getZ()});
		log("Behind the corner at " + end[0] + ", " + end[1]);
		check(end[0] >= 14, "Six horses must get around a corner in a lane of seven blocks, not stop at " + end[0] + ", " + end[1]);
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		clean(context, server);
	}

	// --- Cages ---

	private static void cage(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.teleportTo(3, Y, 3);
			Mob zombie = mob(p, "zombie", 3, 6);
			zombie.setNoAi(false);
			check(!shut(p, zombie) && zombie.isAlive() && !zombie.isPassenger(), "A strong zombie must not let itself be caught");
			zombie.setHealth(6);
			check(shut(p, zombie) && zombie.getVehicle() instanceof Cage, "A weak one must");
			check(p.getMainHandItem().getCount() == 2, "And that takes one cage");
			Cage cage = (Cage) zombie.getVehicle();
			check(cage.getBbWidth() < 1.2 && cage.getBbHeight() > zombie.getBbHeight(), "It must be as large as it needs to be");
			for (int i = 0; i < 20; i++) {
				cage.hurtServer(p.level(), p.damageSources().playerAttack(p), 10);
				zombie.hurtServer(p.level(), p.damageSources().playerAttack(p), 10);
			}
			check(cage.isAlive() && zombie.getHealth() == 6, "Neither the cage nor who is in it takes damage");
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
			check(click(p, cage) && cage.getLeashHolder() == p, "It can be pulled on a lead");
			return 0;
		});
		server.runCommand("tp @p 3 " + Y + " 16 0 0");
		on(server, p -> {
			cage(p).setPos(3, Y, 9);
			return 0;
		});
		context.waitTicks(60);
		on(server, p -> {
			Cage cage = cage(p);
			check(cage.isLeashed() && cage.distanceTo(p) < 6.2, "It must come along, not stay " + cage.distanceTo(p) + " away");
			check(cage.occupant() instanceof LivingEntity z && !z.isOnFire() && z.getHealth() == 6, "The sun must not burn it");
			Cart cart = Carts.spawn(p.level(), new Vec3(6.5, Y, 16), 0, NORTH.withTier(CartTier.WAGON));
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			click(p, cart);
			check(cage.getVehicle() == cart && cart.cargo().contains(cage) && p.getVehicle() == null, "A click on the cart must load it");
			p.setShiftKeyDown(true);
			click(p, cage);
			check(cage.getVehicle() == null && cage.occupant() != null && !cage.getBoundingBox().intersects(cart.getBoundingBox()), "Sneaking puts it down, still shut");
			Mob inside = cage.occupant();
			click(p, cage);
			check(inside.getVehicle() == null && inside.isEffectiveAi() && cage.occupant() == null, "And then opens it");
			inside.discard();
			click(p, cage);
			p.setShiftKeyDown(false);
			check(!cage.isAlive() && p.getInventory().contains(s -> s.is(Carts.CAGE_ITEM)), "And then takes it along");
			return 0;
		});
		clean(context, server);
	}

	// --- In the air ---

	private static void fly(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.teleportTo(3, Y, 3);
			p.getAbilities().invulnerable = true;
			Dragon d = dragon(p, DragonKind.VOID, 1.2f, 0.5, 6);
			d.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			d.setOrderedToSit(false);
			Cage heavy = caged(p, dragon(p, DragonKind.SUN, 1f, 9, 9));
			Cage light = caged(p, mob(p, "cow", 5, 9));
			p.startRiding(d, true, true);
			log("A dragon lifts " + Cargo.lifts(d) + ", a grown one in a cage is " + Cargo.weight(heavy) + ", a cow " + Cargo.weight(light));
			click(p, heavy);
			check(!heavy.isPassenger(), "A dragon as large as itself is too heavy");
			List.copyOf(heavy.getPassengers()).forEach(Entity::discard);
			heavy.discard();
			click(p, light);
			check(light.getVehicle() == d && Cage.under(d) == light && d.getControllingPassenger() == p, "The cow must be tied to the dragon, and the player still ride it");
			return 0;
		});
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
		context.waitTicks(40);
		TestCompat.clearToasts(context);
		context.takeScreenshot("cargo_fly_ground");
		on(server, p -> {
			Cage cage = cage(p);
			check(cage.isHung() && Math.abs(cage.getY() - Y) < 0.3, "It must stand next to the dragon, not at " + cage.position());
			return 0;
		});
		context.getInput().holdKeyFor(o -> o.keyJump, 50);
		context.waitTicks(20);
		context.takeScreenshot("cargo_fly_hover");
		on(server, p -> {
			Cage cage = cage(p);
			double under = p.getVehicle().getY() - cage.getY();
			check(cage.isHung() && under > 2.5 && under < 6 && cage.occupant().getHealth() == cage.occupant().getMaxHealth(), "It must hang under the dragon, not " + under);
			return 0;
		});
		double[] a = on(server, p -> new double[]{p.getVehicle().getX(), p.getVehicle().getZ()});
		context.getInput().holdKeyFor(o -> o.keyUp, 60);
		context.takeScreenshot("cargo_fly");
		double[] b = on(server, p -> new double[]{p.getVehicle().getX(), p.getVehicle().getZ(), cage(p).getX(), cage(p).getZ()});
		log("Flew " + Math.hypot(b[0] - a[0], b[1] - a[1]) + " blocks in 3 s, the cage is " + Math.hypot(b[2] - b[0], b[3] - b[1]) + " behind");
		photo(context, "cargo_fly_side", 90);
		context.waitTicks(30);
		// Down until the cage stands. The dragon does not have to land.
		for (int i = 0; i < 40 && on(server, p -> cage(p).isPassenger()); i++) {
			context.getInput().holdKeyFor(o -> o.keyShift, 3);
			context.waitTicks(6);
		}
		on(server, p -> {
			Cage cage = cage(p);
			check(!cage.isPassenger() && cage.occupant() != null && Math.abs(cage.getY() - Y) < 0.6, "The cage must stand on the ground, not at " + cage.position() + " on " + cage.getVehicle());
			check(p.getVehicle() instanceof Dragon, "And the player still sit on the dragon");
			check(cage.occupant().getHealth() == cage.occupant().getMaxHealth(), "And nobody got hurt");
			return 0;
		});
		context.waitTicks(10);
		context.takeScreenshot("cargo_fly_down");
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		clean(context, server);
		log("Flying with a cage works");
	}

	/** The player leaves the game in the air, with a cage under the dragon. */
	private static void hang(ClientGameTestContext context, TestWorldSave save) {
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(60);
			on(server, p -> {
				p.stopRiding();
				p.level().getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(60), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
				p.teleportTo(3, Y, 3);
				Dragon d = dragon(p, DragonKind.VOID, 1.2f, 0.5, 6);
				d.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				Cage cage = caged(p, mob(p, "cow", 5, 9));
				// On a lead it comes along as soon as the player rides off.
				cage.setLeashedTo(p, true);
				p.startRiding(d, true, true);
				return 0;
			});
			context.waitTicks(10);
			on(server, p -> {
				check(cage(p).isHung() && !cage(p).isLeashed() && count(p) > 0, "A cage on a lead must be tied to the dragon, and the lead come back");
				return 0;
			});
			context.getInput().holdKeyFor(o -> o.keyJump, 40);
		}
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(40);
			on(server, p -> {
				check(p.getVehicle() instanceof Dragon d && Cage.under(d) != null && Cage.under(d).occupant() != null && p.getY() > Y + 6, "All must hang in the air again, not " + p.getRootVehicle() + " with " + p.getRootVehicle().getPassengers());
				// If the dragon is gone, the cage falls and nobody is hurt.
				Cage cage = cage(p);
				p.stopRiding();
				cage.getVehicle().discard();
				return 0;
			});
			context.waitTicks(100);
			on(server, p -> {
				Cage cage = cage(p);
				check(!cage.isPassenger() && cage.onGround() && cage.occupant().getHealth() == cage.occupant().getMaxHealth(), "It must have landed safely, not be at " + cage.position());
				return 0;
			});
			log("The dragon still carries the cage after leaving the game");
		}
	}

	/** Looks at the rider's dragon from its side. */
	private static void photo(ClientGameTestContext context, String name, float turn) {
		context.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() + turn));
		context.waitTicks(2);
		context.takeScreenshot(name);
		context.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() - turn));
	}

	// --- Tools ---

	private static void photo(ClientGameTestContext context, TestServerContext server, String name, double x, double y, double z, double atX, double atY, double atZ) {
		double yaw = Math.toDegrees(Math.atan2(-(atX - x), atZ - z));
		double pitch = Math.toDegrees(Math.atan2(y - atY, Math.hypot(atX - x, atZ - z)));
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.2f %.2f", x, Y + y - 1.62, z, yaw, pitch));
		context.waitTicks(8);
		context.takeScreenshot(name);
	}

	private static void place(TestServerContext server, double x, double z, float yaw) {
		on(server, p -> {
			p.getVehicle().teleportTo(p.level(), x + 0.5, Y, z, java.util.Set.of(), yaw, 0, false);
			check(((Cart) p.getVehicle()).cargo().size() == 1 && ((Cart) p.getVehicle()).animals().size() == 6, "Everyone must come along and keep their place");
			return 0;
		});
	}

	private static <E extends Entity> E at(E entity, double x, double z) {
		entity.snapTo(x, Y, z, 180, 0);
		return entity;
	}

	private static Mob mob(ServerPlayer p, String type, double x, double z) {
		Mob mob = at((Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(type)).create(p.level(), EntitySpawnReason.COMMAND), x, z);
		if (mob instanceof AbstractHorse horse) {
			horse.setTamed(true);
		}
		p.level().addFreshEntity(mob);
		return mob;
	}

	private static Dragon dragon(ServerPlayer p, DragonKind kind, float growth, double x, double z) {
		Dragon d = at(Dragons.DRAGON.create(p.level(), EntitySpawnReason.COMMAND), x, z);
		d.setKind(kind);
		d.setGrowth(growth);
		d.tame(p);
		p.level().addFreshEntity(d);
		return d;
	}

	/** A cage around someone. */
	private static Cage caged(ServerPlayer p, Mob mob) {
		Cage cage = at(Carts.CAGE.create(p.level(), EntitySpawnReason.COMMAND), mob.getX(), mob.getZ());
		p.level().addFreshEntity(cage);
		check(cage.shutIn(mob), "It must fit into a cage: " + mob);
		return cage;
	}

	private static Cage cage(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Cage.class, p.getBoundingBox().inflate(60)).getFirst();
	}

	/** Clicks someone with one of three cages. */
	private static boolean shut(ServerPlayer p, Mob mob) {
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Carts.CAGE_ITEM, 3));
		p.interactOn(mob, InteractionHand.MAIN_HAND, mob.position());
		return Cargo.isCarried(mob);
	}

	private static void lead(ServerPlayer p, Mob mob) {
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		mob.setLeashedTo(p, true);
	}

	private static boolean click(ServerPlayer p, Entity entity) {
		return entity.interact(p, InteractionHand.MAIN_HAND, entity.position()).consumesAction();
	}

	private static int count(ServerPlayer p) {
		int n = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			n += p.getInventory().getItem(i).is(Items.LEAD) ? p.getInventory().getItem(i).getCount() : 0;
		}
		return n;
	}

	private static List<Cart> carts(net.minecraft.server.level.ServerLevel level) {
		return level.getEntitiesOfClass(Cart.class, new AABB(-200, 0, -200, 200, 400, 300));
	}

	private static void fill(ServerPlayer p, int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
		for (BlockPos b : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
			p.level().setBlock(b, block.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	private static void clean(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.stopRiding();
			p.connection.teleport(0.5, Y, 0.5, 0, 0);
			return 0;
		});
		server.runCommand("kill @e[type=!player]");
		server.runCommand("kill @e[type=!player]");
		server.runCommand("clear @p");
		context.waitTicks(10);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[CargoTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
