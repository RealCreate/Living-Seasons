package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartMenu;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.Carts;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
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
 * Carts in a real world: harnessing, driving with the real keys, steps, walls and cliffs, carts in tow, the book, and
 * above all that nothing in a cart gets lost. LS_PART picks parts by name: drive, edge, guided, tow, load, looks.
 */
public class CartTest implements FabricClientGameTest {
	private static final int Y = 150;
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
				"time set 3000", "weather clear", "season set summer", "difficulty normal", "forceload add -32 -32 32 180",
				"fill -30 " + (Y - 1) + " -30 30 " + (Y - 1) + " 170 grass_block", "tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(140);
			server.runCommand("clear @p");
			if ("looks".matches(PART)) {
				looks(context, server);
			}
			if ("drive".matches(PART)) {
				drive(context, server);
				land(context, server);
			}
			if ("edge".matches(PART)) {
				edge(context, server);
			}
			if ("guided".matches(PART)) {
				guided(context, server);
			}
			if ("tow".matches(PART)) {
				tow(context, server);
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

	private static final CartLook[] LOOKS = {
		new CartLook(CartTier.HANDCART, Blocks.OAK_PLANKS, CartLook.Roof.OPEN, CartLook.Pattern.PLAIN, DyeColor.WHITE, DyeColor.RED, CartLook.Lamp.NONE, CartLook.Metal.IRON),
		new CartLook(CartTier.FARM_CART, Blocks.SPRUCE_PLANKS, CartLook.Roof.CLOTH, CartLook.Pattern.PLAIN, DyeColor.WHITE, DyeColor.RED, CartLook.Lamp.NONE, CartLook.Metal.IRON),
		new CartLook(CartTier.WAGON, Blocks.BIRCH_PLANKS, CartLook.Roof.CLOTH, CartLook.Pattern.STRIPES, DyeColor.GREEN, DyeColor.WHITE, CartLook.Lamp.LANTERN, CartLook.Metal.COPPER),
		new CartLook(CartTier.MERCHANT_WAGON, Blocks.DARK_OAK_PLANKS, CartLook.Roof.CLOTH, CartLook.Pattern.BANDS, DyeColor.RED, DyeColor.WHITE, CartLook.Lamp.LANTERN, CartLook.Metal.GOLD),
		new CartLook(CartTier.GRAND_WAGON, Blocks.CHERRY_PLANKS, CartLook.Roof.WOOD, CartLook.Pattern.CHECKS, DyeColor.PURPLE, DyeColor.YELLOW, CartLook.Lamp.SOUL, CartLook.Metal.NETHERITE)};
	private static final String[][] TEAMS = {{"donkey"}, {"mule"}, {"llama", "llama"}, {"horse", "horse"}, {"horse", "mule"}};

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		for (int i = 0; i < LOOKS.length; i++) {
			CartLook look = LOOKS[i];
			String[] team = TEAMS[i];
			double x = 24 - i * 12;
			on(server, p -> {
				Cart cart = Carts.spawn(p.level(), new Vec3(x, Y, 20), 180, look);
				check(cart != null, "The cart must be there");
				for (String animal : team) {
					check(cart.harness(animal(p, animal, x, 16)), "The " + animal + " must go in front");
				}
				for (int s = 0; s < cart.getContainerSize() * 2 / 3; s++) {
					cart.setItem(s, new ItemStack(Items.WHEAT, 5));
				}
				return 0;
			});
		}
		server.runCommand("gamemode spectator @p");
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(100);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		TestCompat.clearToasts(context);
		photo(context, server, "cart_all", 0, 9, -2, 0, 0, 20);
		for (int i = 0; i < LOOKS.length; i++) {
			double x = 24 - i * 12;
			String name = LOOKS[i].tier().name().toLowerCase(Locale.ROOT);
			photo(context, server, "cart_" + (i + 1) + "_" + name, x - 3.1, 2.1, 14.2, x, 1.2, 18.3);
			photo(context, server, "cart_" + (i + 1) + "_" + name + "_back", x + 2.7, 2.4, 24, x, 1.2, 19.3);
		}
		server.runCommand("gamemode survival @p");

		server.runCommand("tp @p 0 " + Y + " 23.5 180 0");
		context.waitTicks(5);
		// The book, first with a full load and some of what the next level takes.
		on(server, p -> {
			cart(p, CartTier.WAGON).setCustomName(net.minecraft.network.chat.Component.literal("Dusty Rose"));
			for (ItemStack stack : new ItemStack[]{new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.SPRUCE_PLANKS, 40), new ItemStack(Items.IRON_BLOCK, 4), new ItemStack(Items.LEATHER, 9), new ItemStack(Items.CHEST, 2)}) {
				p.getInventory().add(stack);
			}
			cart(p, CartTier.WAGON).openCustomInventoryScreen(p);
			return 0;
		});
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(20);
		TestCompat.clearToasts(context);
		context.waitTicks(1);
		context.takeScreenshot("cart_book_load");
		tab(context, 2);
		context.takeScreenshot("cart_book_workshop");
		tab(context, 3);
		context.takeScreenshot("cart_book_looks");
		on(server, p -> {
			p.getInventory().add(new ItemStack(Items.GOLD_INGOT, 12));
			p.getInventory().add(new ItemStack(Items.LEATHER, 9));
			return 0;
		});
		tab(context, 2);
		// Hovering the button shows the next level.
		int[] at = context.computeOnClient(mc -> new int[]{(mc.getWindow().getGuiScaledWidth() - 196) / 2 + 80, (mc.getWindow().getGuiScaledHeight() - 232) / 2 + 190, mc.getWindow().getGuiScale()});
		context.getInput().setCursorPos(at[0] * at[2], at[1] * at[2]);
		context.waitTicks(10);
		context.takeScreenshot("cart_book_workshop_next");
		context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(20);
		context.takeScreenshot("cart_book_workshop_done");
		on(server, p -> {
			Cart cart = cart(p, null);
			check(p.containerMenu instanceof CartMenu menu && menu.cart.tier() == CartTier.MERCHANT_WAGON && menu.size == 108, "The button must build level 4 and open the book anew");
			check(count(p, Items.IRON_BLOCK) == 0 && count(p, Items.GOLD_INGOT) == 0 && count(p, Items.LEATHER) == 2 && count(p, Items.CHEST) == 0
				&& count(p, Items.OAK_PLANKS) + count(p, Items.SPRUCE_PLANKS) == 40, "The materials must be taken, and no more");
			check(((CartMenu) p.containerMenu).cart.getItem(53).getCount() == 5, "The load must stay");
			p.closeContainer();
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
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.2f %.2f", x, Y + y - 1.62, z, yaw, pitch));
		context.waitTicks(8);
		context.takeScreenshot(name);
	}

	// --- Driving ---

	private static void drive(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			p.teleportTo(3, Y, 3);
			Cart cart = Carts.spawn(p.level(), new Vec3(0.5, Y, 4), 0, LOOKS[2].withTier(CartTier.WAGON));
			// Nobody gets anywhere without animals.
			check(click(p, cart) && p.getVehicle() == cart && cart.topSpeed() == 0, "One can sit on an empty cart, but it stays");
			p.stopRiding();
			Mob wild = animal(p, "horse", 2, 4);
			((AbstractHorse) wild).setTamed(false);
			wild.setLeashedTo(p, true);
			click(p, cart);
			check(cart.animals().isEmpty(), "A wild horse must not pull");
			((AbstractHorse) wild).setTamed(true);
			Mob second = animal(p, "horse", 3, 4);
			second.setLeashedTo(p, true);
			click(p, cart);
			check(cart.animals().size() == 2 && !wild.isLeashed() && !second.isLeashed() && count(p, Items.LEAD) == 2, "Both horses must be harnessed and the leads come back, " + cart.animals().size() + " " + count(p, Items.LEAD));
			check(!cart.harness(animal(p, "mule", 4, 4)), "There is no room for a third");
			return 0;
		});
		context.waitTicks(65);
		check(on(server, p -> click(p, cart(p, null)) && p.getVehicle() != null), "The player must sit on the bench");
		server.runCommand("kill @e[type=mule]");
		server.runCommand("attribute @e[type=horse,limit=1] movement_speed base set 0.225");
		server.runCommand("attribute @e[type=horse,limit=1,sort=furthest] movement_speed base set 0.225");
		context.waitTicks(20);
		double grass = go(context, server, 100);
		int xp = on(server, p -> Skills.data(p).xp(Skill.RIDING));
		on(server, p -> {
			for (BlockPos b : BlockPos.betweenClosed(-4, Y - 1, -10, 5, Y - 1, 150)) {
				p.level().setBlock(b, Blocks.PACKED_MUD.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			return 0;
		});
		double road = go(context, server, 100);
		log("Wagon in 5 s: " + grass + " blocks on grass, " + road + " on a road, XP " + xp);
		check(grass > 20 && road > grass * 1.12, "A road must be faster than grass");
		check(xp >= 0, "XP");
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
		context.waitTicks(5);
		TestCompat.clearToasts(context);
		context.takeScreenshot("cart_drive");
		// A full circle to the right, as wide as a road's bend at most.
		place(server, 0, 60, 0);
		context.waitTicks(20);
		double[] box = {1e9, -1e9, 1e9, -1e9};
		float before = on(server, p -> p.getVehicle().getYRot());
		context.getInput().holdKey(o -> o.keyUp);
		context.getInput().holdKey(o -> o.keyRight);
		float turned = 0;
		int ticks = 0;
		while (turned < 360 && ticks < 400) {
			context.waitTicks(2);
			ticks += 2;
			double[] now = on(server, p -> new double[]{p.getVehicle().getX(), p.getVehicle().getZ(), p.getVehicle().getYRot()});
			turned += net.minecraft.util.Mth.wrapDegrees((float) now[2] - before);
			before = (float) now[2];
			box = new double[]{Math.min(box[0], now[0]), Math.max(box[1], now[0]), Math.min(box[2], now[1]), Math.max(box[3], now[1])};
			if (ticks == 60) {
				context.takeScreenshot("cart_turn");
			}
		}
		context.getInput().releaseKey(o -> o.keyUp);
		context.getInput().releaseKey(o -> o.keyRight);
		log("A circle took " + ticks + " ticks, " + (box[1] - box[0]) + " by " + (box[3] - box[2]));
		check(turned >= 360 && box[1] - box[0] < 14, "It must turn in a circle of 14 blocks");
		// Backwards.
		double z = on(server, p -> p.getVehicle().getZ());
		place(server, 0, 60, 0);
		context.waitTicks(20);
		context.getInput().holdKeyFor(o -> o.keyDown, 60);
		double back = 60 - on(server, p -> p.getVehicle().getZ());
		check(back > 2 && back < 8, "It must back up slowly, went " + back);
		context.waitTicks(20);
	}

	/** Drives forward from the start for some time and says how far it went. */
	private static double go(ClientGameTestContext context, TestServerContext server, int ticks) {
		place(server, 0, 4, 0);
		context.waitTicks(25);
		double from = on(server, p -> p.getVehicle().getZ());
		context.getInput().holdKeyFor(o -> o.keyUp, ticks);
		double way = on(server, p -> p.getVehicle().getZ()) - from;
		context.waitTicks(30);
		return way;
	}

	/** Puts the cart that the player drives somewhere, as a runestone or a portal does. */
	private static void place(TestServerContext server, double x, double z, float yaw) {
		on(server, p -> {
			Entity cart = p.getVehicle();
			check(cart instanceof Cart, "The player must still be on the cart");
			List<Entity> all = List.copyOf(cart.getPassengers());
			cart.teleportTo(p.level(), x + 0.5, Y, z, java.util.Set.of(), yaw, 0, false);
			check(cart.getPassengers().containsAll(all), "Everyone must come along");
			return 0;
		});
	}

	/** Stairs of whole blocks up and down, a wall, a cliff and a river. */
	private static void land(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			fill(p, -4, Y, 20, 5, Y, 60, Blocks.STONE);
			fill(p, -4, Y + 1, 26, 5, Y + 1, 54, Blocks.STONE);
			fill(p, -4, Y + 2, 32, 5, Y + 2, 48, Blocks.STONE);
			return 0;
		});
		place(server, 0, 10, 0);
		context.waitTicks(20);
		context.getInput().holdKey(o -> o.keyUp);
		double top = 0;
		int ticks = 0;
		while (ticks < 400 && on(server, p -> p.getVehicle().getZ()) < 72) {
			context.waitTicks(2);
			ticks += 2;
			top = Math.max(top, on(server, p -> p.getVehicle().getY()));
			if (ticks == 50) {
				context.takeScreenshot("cart_climb");
			}
		}
		context.getInput().releaseKey(o -> o.keyUp);
		log("Over a hill of 3 blocks in " + ticks + " ticks, top " + top);
		check(ticks < 400 && Math.abs(top - Y - 3) < 0.3, "It must climb whole blocks, stopped at " + on(server, p -> p.getVehicle().getZ()));
		on(server, p -> {
			fill(p, -4, Y, 20, 5, Y + 2, 60, Blocks.AIR);
			fill(p, -8, Y, 30, 9, Y + 1, 30, Blocks.COBBLESTONE_WALL);
			return 0;
		});
		check(stopsBefore(context, server, "wall") < 29.8, "The horses must not go through a wall");
		on(server, p -> {
			fill(p, -8, Y, 30, 9, Y + 1, 30, Blocks.AIR);
			fill(p, -30, Y - 1, 30, 30, Y - 1, 40, Blocks.AIR);
			return 0;
		});
		check(stopsBefore(context, server, "cliff") < 29.6, "The horses must stop at a cliff");
		on(server, p -> {
			fill(p, -30, Y - 6, 29, 30, Y - 6, 41, Blocks.STONE);
			fill(p, -30, Y - 5, 29, 30, Y - 2, 29, Blocks.STONE);
			fill(p, -30, Y - 5, 41, 30, Y - 2, 41, Blocks.STONE);
			fill(p, -31, Y - 5, 29, -31, Y - 1, 41, Blocks.STONE);
			fill(p, 31, Y - 5, 29, 31, Y - 1, 41, Blocks.STONE);
			fill(p, -30, Y - 5, 30, 30, Y - 1, 40, Blocks.WATER);
			return 0;
		});
		place(server, 0, 14, 0);
		context.waitTicks(20);
		context.getInput().holdKey(o -> o.keyUp);
		ticks = 0;
		while (ticks < 600 && on(server, p -> p.getVehicle() == null ? 1000 : p.getVehicle().getZ()) < 52) {
			context.waitTicks(2);
			ticks += 2;
			if (ticks == 120) {
				context.takeScreenshot("cart_river");
			}
		}
		context.getInput().releaseKey(o -> o.keyUp);
		log("Across the river in " + ticks + " ticks" + on(server, p -> p.getVehicle() == null ? ", off the cart" : ", at " + p.getVehicle().position()));
		check(ticks < 600 && on(server, p -> p.getVehicle() instanceof Cart c && c.animals().size() == 2), "It must cross a river with everyone on it");
		on(server, p -> {
			fill(p, -30, Y - 5, 30, 30, Y - 1, 40, Blocks.STONE);
			return 0;
		});
		context.waitTicks(20);
		// Off the cart with the real key, standing next to it.
		context.getInput().holdKeyFor(o -> o.keyShift, 5);
		context.waitTicks(10);
		check(on(server, p -> p.getVehicle() == null && Math.abs(p.getY() - Y) < 0.1), "Sneaking must get you off, onto the ground");
		on(server, p -> {
			Cart cart = cart(p, null);
			Mob horse = cart.animals().getFirst();
			p.setShiftKeyDown(true);
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND, horse, null);
			p.setShiftKeyDown(false);
			check(cart.animals().size() == 1 && horse.getVehicle() == null, "Sneaking and clicking a horse must let it go");
			return 0;
		});
		context.waitTicks(10);
		clean(context, server);
	}

	private static double stopsBefore(ClientGameTestContext context, TestServerContext server, String what) {
		place(server, 0, 12, 0);
		context.waitTicks(20);
		context.getInput().holdKeyFor(o -> o.keyUp, 100);
		context.takeScreenshot("cart_" + what);
		double z = on(server, p -> ((Cart) p.getVehicle()).animals().getFirst().getZ());
		log("At the " + what + " the horses stopped at " + z);
		check(z > 25, "They must get close to the " + what);
		return z;
	}

	/** Fast horses reach land that the client doesn't have yet. The cart waits there, and goes on when it has come. */
	private static void edge(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.teleportTo(3, Y, 3);
			Cart cart = Carts.spawn(p.level(), new Vec3(0.5, Y, 4), 0, LOOKS[4]);
			for (int i = 0; i < 2; i++) {
				Mob horse = animal(p, "horse", 0, 4);
				horse.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0.6);
				cart.harness(horse);
			}
			check(click(p, cart), "On the bench");
			return 0;
		});
		context.waitTicks(20);
		var gone = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
		for (int x = -2; x <= 2; x++) {
			for (int z = 4; z <= 6; z++) {
				gone.add(new net.minecraft.world.level.ChunkPos(x, z));
			}
		}
		context.runOnClient(mc -> gone.forEach(mc.level.getChunkSource()::drop));
		context.getInput().holdKeyFor(o -> o.keyUp, 140);
		double z = on(server, p -> p.getVehicle().getZ());
		log("Land missing from z 64 on, the cart waits at " + z);
		check(z > 45 && z < 64, "It must wait at the edge of the land");
		// And if the land under the horses goes missing.
		var under = new net.minecraft.world.level.ChunkPos(0, 3);
		context.runOnClient(mc -> mc.level.getChunkSource().drop(under));
		context.getInput().holdKeyFor(o -> o.keyUp, 40);
		check(context.computeOnClient(mc -> mc.player.getVehicle().getPassengers().stream().allMatch(e -> Math.abs(e.getY() - Y) < 3)), "Nobody may fall out of the world");
		on(server, p -> {
			gone.add(under);
			gone.forEach(c -> p.connection.chunkSender.markChunkPendingToSend(p.level().getChunk(c.x(), c.z())));
			return 0;
		});
		context.waitTicks(20);
		context.getInput().holdKeyFor(o -> o.keyUp, 60);
		double on = on(server, p -> p.getVehicle().getZ());
		check(on > z + 15, "It must go on when the land is there, but is at " + on);
		clean(context, server);
	}

	/** A cart of someone else, sent from place to place. */
	private static void guided(ClientGameTestContext context, TestServerContext server) {
		Cart cart = on(server, p -> {
			p.connection.teleport(8, Y, 20, 90, 10);
			Cart c = Carts.spawn(p.level(), new Vec3(0.5, Y, 8), 0, LOOKS[3]);
			c.harness(animal(p, "trader_llama", 0, 8));
			c.harness(animal(p, "trader_llama", 0, 8));
			animal(p, "wandering_trader", 0, 8).startRiding(c, true, true);
			c.setGuided(true);
			c.setItem(0, new ItemStack(Items.EMERALD, 9));
			check(!click(p, c) || p.getVehicle() == null, "Nobody may take the trader's cart");
			c.driveTo(new Vec3(0.5, Y, 30), 0.7);
			return c;
		});
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		int ticks = 0;
		for (Vec3 to : new Vec3[]{null, new Vec3(-12, Y, 42), new Vec3(-12, Y, 60)}) {
			if (to != null) {
				server.computeOnServer(s -> {
					cart.driveTo(to, 0.7);
					return 0;
				});
			}
			while (ticks < 700 && !server.computeOnServer(s -> cart.arrived())) {
				context.waitTicks(5);
				ticks += 5;
				if (ticks == 50) {
					context.takeScreenshot("cart_trader");
				}
			}
		}
		log("The trader took " + ticks + " ticks");
		check(ticks < 700, "The trader must arrive");
		on(server, p -> {
			p.attack(cart);
			check(cart.isAlive() && cart.getPassengers().size() == 3, "The trader's cart must stay whole");
			return 0;
		});
		clean(context, server);
	}

	// --- In tow ---

	private static void tow(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.teleportTo(2.5, Y, 6);
			for (int i = 0; i < 3; i++) {
				Cart cart = Carts.spawn(p.level(), new Vec3(0.5, Y, 4 - i * 8), 0, LOOKS[i + 1]);
				for (String animal : TEAMS[i + 1]) {
					cart.harness(animal(p, animal, 0, 4 - i * 8));
				}
			}
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
			Cart first = cart(p, CartTier.FARM_CART);
			Cart second = cart(p, CartTier.WAGON);
			Cart third = cart(p, CartTier.MERCHANT_WAGON);
			click(p, second);
			check(second.leader() == p, "It must follow whoever clicks it with a lead");
			click(p, first);
			check(second.leader() == first && first.leader() == null, "A click on the next cart must hitch it on");
			click(p, third);
			click(p, second);
			check(third.leader() == second, "And one more");
			click(p, first);
			check(first.leader() == p, "The first follows the player");
			click(p, third);
			check(first.leader() == p, "A caravan must not go in a circle");
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			return 0;
		});
		context.runOnClient(mc -> mc.player.setYRot(0));
		context.getInput().holdKeyFor(o -> o.keyUp, 160);
		context.waitTicks(80);
		double[] at = trainAt(server);
		log("On foot: the player at " + at[0] + ", carts at " + at[1] + " " + at[2] + " " + at[3]);
		check(at[0] - at[1] < 9 && at[1] - at[2] < 11 && at[2] - at[3] < 11, "All three must keep up with a walk");
		// From the bench of the first, through a bend.
		on(server, p -> {
			Cart first = cart(p, CartTier.FARM_CART);
			click(p, first);
			check(p.getVehicle() == first, "On the bench of the first cart");
			return 0;
		});
		context.waitTicks(20);
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
		context.getInput().holdKeyFor(o -> o.keyUp, 80);
		context.getInput().holdKey(o -> o.keyUp);
		context.getInput().holdKeyFor(o -> o.keyRight, 26);
		TestCompat.clearToasts(context);
		context.takeScreenshot("cart_caravan");
		context.waitTicks(20);
		context.getInput().releaseKey(o -> o.keyUp);
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		context.waitTicks(60);
		on(server, p -> {
			Cart first = cart(p, CartTier.FARM_CART);
			Cart second = cart(p, CartTier.WAGON);
			Cart third = cart(p, CartTier.MERCHANT_WAGON);
			log("Driving: gaps " + first.distanceTo(second) + " and " + second.distanceTo(third));
			check(second.leader() == first && third.leader() == second && first.distanceTo(second) < 11 && second.distanceTo(third) < 11, "The caravan must stay together");
			p.stopRiding();
			// The leads stay with the player and a hitched cart is untied with one.
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
			p.teleportTo(second.getX() + 3, Y, second.getZ());
			click(p, second);
			check(!second.isInTow(), "A click with a lead must untie it");
			return 0;
		});
		clean(context, server);
	}

	private static double[] trainAt(TestServerContext server) {
		return on(server, p -> new double[]{p.getZ(), cart(p, CartTier.FARM_CART).getZ(), cart(p, CartTier.WAGON).getZ(), cart(p, CartTier.MERCHANT_WAGON).getZ()});
	}

	// --- The load ---

	private static void load(ClientGameTestContext context, TestServerContext server) {
		// From the crafted item to the best level, always full.
		on(server, p -> {
			p.teleportTo(3, Y, 3);
			Cart cart = Carts.spawn(p.level(), new Vec3(0.5, Y, 4), 0, CartLook.DEFAULT);
			while (cart.tier().next() != null) {
				full(cart);
				cart.openCustomInventoryScreen(p);
				check(p.containerMenu instanceof CartMenu menu && menu.size == cart.tier().slots, "The book must show every slot");
				check(!upgrade(p, cart), "Nothing is free");
				for (CartTier.Cost cost : cart.tier().next().costs) {
					for (int left = cost.count(); left > 0; left -= 64) {
						p.getInventory().add(new ItemStack(cost.item(), Math.min(64, left)));
					}
				}
				check(upgrade(p, cart), "With the materials it must work");
				check(p.getInventory().isEmpty(), "The price must be taken");
				check(kept(cart, cart.tier().ordinal() == 0 ? 0 : CartTier.values()[cart.tier().ordinal() - 1].slots), "The load must stay through a new level");
			}
			full(cart);
			p.closeContainer();
			// Hitting a full cart does nothing.
			for (int i = 0; i < 20; i++) {
				cart.hurtServer(p.level(), p.damageSources().playerAttack(p), 10);
			}
			cart.hurtServer(p.level(), p.damageSources().explosion(null, null), 100);
			cart.hurtServer(p.level(), p.damageSources().lava(), 100);
			check(cart.isAlive() && kept(cart, CartTier.MOST_SLOTS), "A full cart must not break");
			cart.harness(animal(p, "horse", 0, 4));
			cart.harness(animal(p, "llama", 0, 4));
			return 0;
		});
		// Out of reach, until it is not loaded any more, and back.
		server.runCommand("forceload remove all");
		server.runCommand("forceload add 2990 2990 3010 3010");
		server.runCommand("fill 2990 " + (Y - 1) + " 2990 3010 " + (Y - 1) + " 3010 grass_block");
		server.runCommand("tp @p 3000.5 " + Y + " 3000.5 0 0");
		for (int i = 0; i < 80 && server.computeOnServer(s -> !carts(s.overworld()).isEmpty()); i++) {
			context.waitTicks(10);
		}
		check(server.computeOnServer(s -> carts(s.overworld()).isEmpty()), "The cart must be unloaded for this test");
		server.runCommand("tp @p 3.5 " + Y + " 4 90 20");
		for (int i = 0; i < 80 && server.computeOnServer(s -> carts(s.overworld()).isEmpty()); i++) {
			context.waitTicks(10);
		}
		context.waitTicks(20);
		on(server, p -> {
			Cart cart = cart(p, CartTier.DRAGON_WAGON);
			check(kept(cart, CartTier.MOST_SLOTS) && cart.animals().size() == 2, "The load and the animals must be there after the land was unloaded");
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			click(p, cart);
			check(p.getVehicle() == cart, "On the bench");
			// And a second one in tow.
			Cart next = Carts.spawn(p.level(), new Vec3(0.5, Y, -5), 0, LOOKS[0]);
			next.harness(animal(p, "donkey", 0, -5));
			full(next);
			next.follow(cart);
			return 0;
		});
		context.waitTicks(40);
	}

	/** The player left the game on the bench. */
	private static void relog(ClientGameTestContext context, TestWorldSave save) {
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(60);
			on(server, p -> {
				check(p.getVehicle() instanceof Cart cart && cart.tier() == CartTier.DRAGON_WAGON, "The player must sit on the cart again, not on " + p.getVehicle());
				Cart cart = (Cart) p.getVehicle();
				check(kept(cart, CartTier.MOST_SLOTS) && cart.animals().size() == 2 && cart.getControllingPassenger() == p, "With the load, the animals and the reins");
				check(carts(p.level()).size() == 2, "There must be two carts, not " + carts(p.level()).size());
				Cart next = cart(p, CartTier.HANDCART);
				check(kept(next, 27) && next.leader() == cart && next.animals().size() == 1, "The second must still be hitched on");
				return 0;
			});
			double from = on(server, p -> p.getVehicle().getZ());
			context.getInput().holdKeyFor(o -> o.keyUp, 60);
			check(on(server, p -> p.getVehicle().getZ()) > from + 5, "And it must drive on");
			context.waitTicks(30);
			on(server, p -> {
				Cart cart = (Cart) p.getVehicle();
				p.stopRiding();
				p.getInventory().clearContent();
				cart.clearContent();
				cart.unharness();
				for (int i = 0; i < 20 && cart.isAlive(); i++) {
					cart.hurtServer(p.level(), p.damageSources().playerAttack(p), 10);
				}
				check(!cart.isAlive(), "An empty cart must break");
				var drops = p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, cart.getBoundingBox().inflate(4));
				check(drops.size() == 1 && Carts.ITEM == drops.getFirst().getItem().getItem()
					&& net.livingseasons.carts.CartItem.look(drops.getFirst().getItem()).tier() == CartTier.DRAGON_WAGON, "It must drop with its level, not " + drops);
				return 0;
			});
			log("Nothing got lost");
		}
	}

	private static boolean upgrade(ServerPlayer p, Cart cart) {
		CartTier before = cart.tier();
		// As the button of the book does it.
		try {
			var m = Carts.class.getDeclaredMethod("upgrade", ServerPlayer.class, Cart.class);
			m.setAccessible(true);
			m.invoke(null, p, cart);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
		return cart.tier() != before;
	}

	private static void full(Cart cart) {
		for (int i = 0; i < cart.getContainerSize(); i++) {
			cart.setItem(i, new ItemStack(i % 2 == 0 ? Items.DIAMOND : Items.EMERALD, i % 64 + 1));
		}
	}

	private static boolean kept(Cart cart, int slots) {
		for (int i = 0; i < slots; i++) {
			ItemStack stack = cart.getItem(i);
			if (!stack.is(i % 2 == 0 ? Items.DIAMOND : Items.EMERALD) || stack.getCount() != i % 64 + 1) {
				return false;
			}
		}
		return true;
	}

	// --- Tools ---

	private static void clean(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.stopRiding();
			carts(p.level()).forEach(c -> {
				c.clearContent();
				List.copyOf(c.getPassengers()).forEach(Entity::discard);
				c.discard();
			});
			p.connection.teleport(0.5, Y, 0.5, 0, 0);
			return 0;
		});
		server.runCommand("kill @e[type=!player]");
		server.runCommand("clear @p");
		context.waitTicks(10);
	}

	private static List<Cart> carts(net.minecraft.server.level.ServerLevel level) {
		return level.getEntitiesOfClass(Cart.class, new AABB(-200, 0, -200, 200, 400, 300));
	}

	/** The cart of a level, or any if null. */
	private static Cart cart(ServerPlayer p, CartTier tier) {
		return carts(p.level()).stream().filter(c -> tier == null || c.tier() == tier).findFirst().orElseThrow(() -> new AssertionError("No cart of level " + tier));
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

	private static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
		int n = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			n += p.getInventory().getItem(i).is(item) ? p.getInventory().getItem(i).getCount() : 0;
		}
		return n;
	}

	private static void fill(ServerPlayer p, int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
		for (BlockPos b : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
			p.level().setBlock(b, block.defaultBlockState(), Block.UPDATE_CLIENTS | (block == Blocks.COBBLESTONE_WALL ? Block.UPDATE_NEIGHBORS : 0));
		}
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[CartTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
