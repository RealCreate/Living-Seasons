package net.livingseasons.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.Carts;
import net.livingseasons.carts.Gait;
import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;

/**
 * How the animals in front of a cart move, and several players on one cart. LS_PART picks parts by name: legs, riders, and
 * photo, only by its name, for pictures of teams on level land, on a slope and in a bend. film, only by its name, saves every tick of three scenes.
 */
public class CartTeamTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final String PART = System.getenv().getOrDefault("LS_PART", "legs|riders");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false",
				"time set 3000", "weather clear", "season set summer", "difficulty normal", "forceload add -32 -32 32 180",
				"fill -30 " + (Y - 1) + " -30 30 " + (Y - 1) + " 170 grass_block", "tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(100);
			if ("legs".matches(PART)) {
				legs(context, server);
			}
			if ("riders".matches(PART)) {
				riders(context, server);
			}
			if ("film".matches(PART)) {
				film(context, server);
			}
			if ("photo".matches(PART)) {
				photos(context, server);
			}
		}
	}

	private static CartLook look(CartTier tier, CartLook.Roof roof) {
		return new CartLook(tier, Blocks.CHERRY_PLANKS, roof, CartLook.Pattern.STRIPES, DyeColor.RED, DyeColor.WHITE, CartLook.Lamp.LANTERN, CartLook.Metal.IRON);
	}

	private static Cart cart(TestServerContext server, CartTier tier, double x, double z, float yaw, boolean saddles, String... team) {
		return on(server, p -> {
			Cart cart = Carts.spawn(p.level(), new Vec3(x, Y, z), yaw, look(tier, CartLook.Roof.OPEN));
			for (String type : team) {
				Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(type)).create(p.level(), EntitySpawnReason.COMMAND);
				mob.snapTo(x, Y, z, 0, 0);
				if (mob instanceof AbstractHorse horse) {
					horse.setTamed(true);
					horse.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0.225);
					if (saddles) {
						horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
					}
				}
				p.level().addFreshEntity(mob);
				check(cart.harness(mob), type + " must go in front");
			}
			return cart;
		});
	}

	// --- Legs ---

	/** What is drawn: legs that swing while the cart drives, and rest when it stands. */
	private static void legs(ClientGameTestContext context, TestServerContext server) {
		cart(server, CartTier.DRAGON_WAGON, 0.5, 4, 0, true, "horse", "horse", "mule", "donkey", "llama", "llama");
		on(server, p -> p.startRiding(cart(p), true, true));
		context.waitTicks(30);
		float[] still = strides(context);
		context.getInput().holdKey(o -> o.keyUp);
		context.waitTicks(12);
		float early = context.computeOnClient(mc -> gait(mc.player.getVehicle(), 0).lean(1));
		float crack = context.computeOnClient(mc -> ((Cart) mc.player.getVehicle()).crack(1));
		context.waitTicks(48);
		float[] walking = strides(context);
		float[] first = phases(context);
		context.waitTicks(5);
		float[] then = phases(context);
		log("Strides " + java.util.Arrays.toString(still) + " standing, " + java.util.Arrays.toString(walking) + " driving, lean at the start " + early + ", crack " + crack);
		for (int i = 0; i < 6; i++) {
			check(still[i] < 0.02, "Standing legs must rest");
			check(walking[i] > (i > 3 ? 0.4 : 0.7), "Legs must swing while the cart drives, animal " + i + " " + walking[i]);
			check(then[i] - first[i] > 3 && then[i] - first[i] < 9, "They must step forward, animal " + i + " " + (then[i] - first[i]));
		}
		check(early > 0.2, "They must lean into it when they set off, " + early);
		check(Math.abs(first[0] - first[1]) > 0.5, "Two of a pair must not step together");
		context.getInput().releaseKey(o -> o.keyUp);
		context.waitTicks(10);
		float brake = context.computeOnClient(mc -> gait(mc.player.getVehicle(), 0).lean(1));
		check(brake < 0, "They must hold back when it brakes, " + brake);
		context.waitTicks(60);
		for (float s : strides(context)) {
			check(s < 0.03, "And stand again");
		}
		// Backwards the legs go the other way.
		context.getInput().holdKey(o -> o.keyDown);
		context.waitTicks(20);
		first = phases(context);
		context.waitTicks(10);
		then = phases(context);
		context.getInput().releaseKey(o -> o.keyDown);
		check(then[0] < first[0], "Backwards they must step back");
		clean(context, server);
	}

	private static Gait gait(Entity cart, int i) {
		return ((Cart) cart).gait(((Cart) cart).animals().get(i));
	}

	private static float[] strides(ClientGameTestContext context) {
		return drawn(context, s -> s.walkAnimationSpeed);
	}

	private static float[] phases(ClientGameTestContext context) {
		return drawn(context, s -> s.walkAnimationPos);
	}

	/** From the state that the game draws an animal from. */
	private static float[] drawn(ClientGameTestContext context, Function<LivingEntityRenderState, Float> what) {
		return context.computeOnClient(mc -> {
			List<Mob> animals = ((Cart) mc.player.getVehicle()).animals();
			float[] out = new float[animals.size()];
			for (int i = 0; i < out.length; i++) {
				out[i] = what.apply((LivingEntityRenderState) mc.getEntityRenderDispatcher().extractEntity(animals.get(i), 1));
			}
			return out;
		});
	}

	// --- Riders ---

	/** Another player, whose game is not there. For the server and for everyone who sees them they are like any other. */
	public static ServerPlayer join(MinecraftServer server, String name, Vec3 at) {
		GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name);
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		player.teleportTo(at.x, at.y, at.z);
		player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		return player;
	}

	private static List<ServerPlayer> join(TestServerContext server, int count) {
		return server.computeOnServer(s -> {
			List<ServerPlayer> out = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				out.add(join(s, "Rider" + i, new Vec3(3, Y, 3)));
			}
			return out;
		});
	}

	private static void riders(ClientGameTestContext context, TestServerContext server) {
		List<ServerPlayer> others = join(server, 8);
		CartTier[] tiers = CartTier.values();
		for (CartTier tier : tiers) {
			cart(server, tier, 0.5, 4, 0, false, "horse");
			on(server, p -> {
				Cart cart = cart(p);
				check(click(p, cart) && p.getVehicle() == cart, "The first player must get on");
				for (int i = 0; i < others.size(); i++) {
					boolean room = i + 1 < tier.seats;
					ServerPlayer other = others.get(i);
					click(other, cart);
					check((other.getVehicle() == cart) == room, tier + " has " + tier.seats + " seats, but player " + (i + 2) + (room ? " found none" : " got on"));
					other.closeContainer();
				}
				check(cart.getControllingPassenger() == p, "The first player drives");
				return 0;
			});
			context.waitTicks(10);
			context.runOnClient(mc -> {
				Cart cart = (Cart) mc.player.getVehicle();
				check(cart.riders().size() == tier.seats && cart.riders().getFirst() == mc.player, "The client must see everyone on it");
				List<Entity> riders = cart.riders();
				for (int i = 0; i < riders.size(); i++) {
					for (int j = 0; j < i; j++) {
						check(riders.get(i).position().distanceTo(riders.get(j).position()) > 0.55, "No two may share a seat");
					}
				}
			});
			double from = on(server, p -> p.getVehicle().getZ());
			context.getInput().holdKeyFor(o -> o.keyUp, 40);
			check(on(server, p -> p.getVehicle().getZ()) > from + 3, "It must drive with everyone on it");
			if (tier.seats > 1) {
				// The driver gets off, and the next one has the reins.
				on(server, p -> {
					Cart cart = cart(p);
					p.stopRiding();
					check(cart.getControllingPassenger() == others.getFirst(), "The next player must take the reins");
					click(p, cart);
					check(p.getVehicle() == cart && cart.riders().size() == tier.seats, "And the seat that is free now can be taken");
					return 0;
				});
			}
			if (tier.bed > 0) {
				// An animal needs the room between the load.
				on(server, p -> {
					Cart cart = cart(p);
					p.stopRiding();
					others.forEach(Entity::stopRiding);
					int cows = 0;
					while (cows < 9 && cart.stow(mob(p, "cow"))) {
						cows++;
					}
					click(p, cart);
					others.forEach(o -> {
						click(o, cart);
						o.closeContainer();
					});
					// Behind the last cow there may be room for one more row.
					int left = cows * 1.17 + 0.9 <= tier.length + 0.35 ? 2 : 0;
					check(cows > 0 && cart.riders().size() == tier.seats - tier.bed + left, tier + " with " + cows + " cows has room for " + cart.riders().size());
					cart.unload();
					others.forEach(o -> {
						click(o, cart);
						o.closeContainer();
					});
					check(cart.riders().size() == tier.seats, "And all of them without");
					int more = 0;
					while (more < 9 && cart.stow(mob(p, "cow"))) {
						more++;
					}
					check(more < cows || left > 0 && more == cows, "People take room from cows: " + more + " of " + cows);
					return 0;
				});
			}
			log(tier + ": " + tier.seats + " players");
			clean(context, server);
		}
		// Someone who is no player sits on the bench, and a player still drives.
		cart(server, CartTier.WAGON, 0.5, 4, 0, false, "horse", "horse");
		on(server, p -> {
			Cart cart = cart(p);
			mob(p, "villager").startRiding(cart, true, true);
			click(p, cart);
			click(others.getFirst(), cart);
			check(cart.getControllingPassenger() == p, "The player drives, not the villager");
			p.stopRiding();
			check(cart.getControllingPassenger() == others.getFirst(), "And then the other player");
			return 0;
		});
		clean(context, server);
		server.computeOnServer(s -> {
			others.forEach(s.getPlayerList()::remove);
			return 0;
		});
	}

	// --- Pictures ---

	private static void photos(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		server.runCommand("gamemode spectator @p");
		List<ServerPlayer> others = join(server, 7);
		hill(server);
		team(context, server, others, "team6", CartTier.DRAGON_WAGON, 7, true, "horse", "horse", "horse", "horse", "horse", "horse");
		team(context, server, others, "team2", CartTier.GRAND_WAGON, 6, false, "horse", "horse");
		team(context, server, others, "llamas", CartTier.WAGON, 4, false, "llama", "llama");
		team(context, server, others, "single", CartTier.FARM_CART, 1, false, "donkey");
		server.computeOnServer(s -> {
			others.forEach(s.getPlayerList()::remove);
			return 0;
		});
	}

	/** Whole steps, like a road that climbs. */
	private static void hill(TestServerContext server) {
		on(server, p -> {
			for (int z = 40; z < 80; z++) {
				int high = Math.min((z - 40) / 3, 6);
				for (BlockPos b : BlockPos.betweenClosed(-6, Y, z, 7, Y + high - 1, z)) {
					p.level().setBlock(b, high == 0 ? Blocks.AIR.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
			return 0;
		});
	}

	private static void film(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(960, 540);
		server.runCommand("gamemode spectator @p");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		hill(server);
		server.runCommand("fill -2 " + (Y - 1) + " -10 3 " + (Y - 1) + " 40 dirt_path");
		List<ServerPlayer> others = join(server, 5);
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
		String scene = System.getenv().getOrDefault("LS_TEAM", "a");
		Cart cart = cart(server, scene.equals("a") ? CartTier.GRAND_WAGON : CartTier.DRAGON_WAGON, 0.5, scene.equals("b") ? 27 : 4, 0, false,
			scene.equals("a") ? new String[]{"horse", "horse"} : new String[]{"horse", "horse", "horse", "horse", "horse", "horse"});
		on(server, p -> {
			others.forEach(o -> o.startRiding(cart, true, true));
			cart.setGuided(true);
			return 0;
		});
		context.waitTicks(80);
		for (int i = 0; i < 130; i++) {
			if (i == 12) {
				drive(server, cart, scene.equals("c") ? 30 : 0.5, scene.equals("c") ? 26 : 100);
			}
			context.waitTick();
			switch (scene) {
				case "a" -> look(context, server, cart, String.format("film_a_%03d", i), 3.6, 2.1, 5.6);
				case "b" -> look(context, server, cart, String.format("film_b_%03d", i), 7.5, 2.8, 5);
				default -> look(context, server, cart, String.format("film_c_%03d", i), -4.5, 5.5, 1);
			}
		}
	}

	private static void team(ClientGameTestContext context, TestServerContext server, List<ServerPlayer> others, String name, CartTier tier, int crew, boolean saddles, String... team) {
		if (!name.matches(System.getenv().getOrDefault("LS_TEAM", ".*"))) {
			return;
		}
		Cart cart = cart(server, tier, 0.5, 8, 0, saddles, team);
		on(server, p -> {
			for (int i = 0; i < crew; i++) {
				others.get(i).startRiding(cart, true, true);
			}
			// A server drives it, because the game of the other player is not there.
			cart.setGuided(true);
			return 0;
		});
		context.waitTicks(40);
		look(context, server, cart, name + "_stand", 5, 2.6, 6);
		look(context, server, cart, name + "_stand_side", 6, 1.8, 2);
		drive(server, cart, 0.5, 100);
		context.waitTicks(25);
		look(context, server, cart, name + "_go", 5, 2.4, 6.5);
		look(context, server, cart, name + "_seat", 0.6, 3.4, -3.5);
		for (int i = 0; i < 200 && on(server, p -> cart.getZ()) < 48; i++) {
			context.waitTicks(2);
		}
		look(context, server, cart, name + "_climb", 7, 2.2, 3);
		look(context, server, cart, name + "_climb_near", 3.6, 1.8, 6.5);
		on(server, p -> {
			cart.teleportTo(p.level(), 0.5, Y, 8, java.util.Set.of(), 0, 0, false);
			return 0;
		});
		drive(server, cart, 24, 24);
		context.waitTicks(28);
		look(context, server, cart, name + "_bend", -4, 6, 4);
		clean(context, server);
	}

	private static void drive(TestServerContext server, Cart cart, double x, double z) {
		on(server, p -> {
			cart.driveTo(new Vec3(x, Y, z), 0.9);
			return 0;
		});
	}

	/** From a place beside the cart, turned with it, at the animals. */
	private static void look(ClientGameTestContext context, TestServerContext server, Cart cart, String name, double side, double up, double ahead) {
		int id = cart.getId();
		// The camera is set in the client, so that it goes with the cart.
		context.runOnClient(mc -> {
			Cart c = (Cart) mc.level.getEntity(id);
			Vec3 at = c.position().add(new Vec3(side, up, ahead).yRot((float) Math.toRadians(-c.getYRot())));
			Vec3 to = c.position().add(new Vec3(0, 1.1, Math.max(ahead > 0 ? 3 : 8, ahead - 3)).yRot((float) Math.toRadians(-c.getYRot())));
			Vec3 way = to.subtract(at);
			mc.player.snapTo(at.x, at.y - mc.player.getEyeHeight(), at.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) Math.toDegrees(-Math.atan2(way.y, way.horizontalDistance())));
		});
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		TestCompat.clearToasts(context);
		context.takeScreenshot("cart_" + name);
	}

	// --- Tools ---

	private static Mob mob(ServerPlayer p, String type) {
		Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(type)).create(p.level(), EntitySpawnReason.COMMAND);
		mob.snapTo(4, Y, 4, 0, 0);
		p.level().addFreshEntity(mob);
		return mob;
	}

	private static Cart cart(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Cart.class, new AABB(-200, 0, -200, 200, 400, 300)).getFirst();
	}

	private static boolean click(ServerPlayer p, Entity entity) {
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		return entity.interact(p, InteractionHand.MAIN_HAND, entity.position()).consumesAction();
	}

	private static void clean(ClientGameTestContext context, TestServerContext server) {
		server.computeOnServer(s -> {
			s.getPlayerList().getPlayers().forEach(p -> {
				p.stopRiding();
				p.closeContainer();
			});
			return 0;
		});
		on(server, p -> {
			p.level().getEntitiesOfClass(Cart.class, new AABB(-200, 0, -200, 200, 400, 300)).forEach(Entity::discard);
			p.connection.teleport(0.5, Y, 0.5, 0, 0);
			return 0;
		});
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(10);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[CartTeamTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
