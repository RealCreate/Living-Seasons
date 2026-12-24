package net.livingseasons.worldgen.roads;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Dragons;
import net.livingseasons.carts.Carts;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The biggest cart, with two horses, over every bridge and along a whole road between two villages with its bridges and
 * mines. LS_PART picks bridges or road, LS_SEED and LS_LAYOUT the world of the road.
 */
public class CartRoadsTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");
	/** LS_LONG=1 drives the long wagon with three pairs of horses. */
	private static final boolean LONG = System.getenv("LS_LONG") != null;
	private static final CartLook LOOK = new CartLook(LONG ? CartTier.DRAGON_WAGON : CartTier.GRAND_WAGON, Blocks.SPRUCE_PLANKS, LONG ? CartLook.Roof.OPEN : CartLook.Roof.CLOTH, CartLook.Pattern.BANDS, DyeColor.RED, DyeColor.WHITE, CartLook.Lamp.LANTERN, LONG ? CartLook.Metal.IRON : CartLook.Metal.GOLD);

	private final List<String> failures = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if ("bridges".matches(PART)) {
			bridges(context);
		}
		if ("road".matches(PART)) {
			road(context);
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("Carts on roads failed: " + String.join("; ", failures));
		}
	}

	private static void calm(TestServerContext server) {
		for (String c : List.of("gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
			"time set noon", "weather clear", "season set summer 3")) {
			server.runCommand(c);
		}
	}

	private static Cart wagon(ServerLevel level, Vec3 at, float yaw) {
		Cart cart = Carts.spawn(level, at, yaw, LOOK);
		for (int i = 0; i < LOOK.tier().animals; i++) {
			Mob horse = EntityTypes.HORSE.create(level, EntitySpawnReason.COMMAND);
			horse.snapTo(at);
			level.addFreshEntity(horse);
			cart.harness(horse);
		}
		if (LONG) {
			Dragon dragon = Dragons.DRAGON.create(level, EntitySpawnReason.COMMAND);
			dragon.setKind(DragonKind.TIDE);
			dragon.setGrowth(0.62f);
			dragon.snapTo(at);
			level.addFreshEntity(dragon);
			cart.stow(dragon);
		}
		cart.setGuided(true);
		return cart;
	}

	private void bridges(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			calm(server);
			BridgeShowroomTest.Show[] shows = BridgeShowroomTest.SHOWS;
			int bank = BridgeShowroomTest.BANK;
			List<Cart> carts = new ArrayList<>();
			for (int k = 0; k < shows.length; k++) {
				int z = k * 160;
				server.runCommand("forceload add -30 " + (z - 28) + " 90 " + (z + 28));
				context.waitTicks(10);
				BridgeShowroomTest.Show show = shows[k];
				carts.add(server.computeOnServer(s -> {
					BridgeShowroomTest.build(s.overworld(), show, z, 1, failures);
					Cart cart = wagon(s.overworld(), new Vec3(-16, bank + 1, z + 0.5), -90);
					cart.driveTo(new Vec3(show.length() + 14, bank + 1 + show.rise(), z + 0.5), 1);
					return cart;
				}));
				if (k == 6) {
					double half = show.length() / 2.0;
					server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %d 180 14", half, bank + 4, z + 13));
					TestCompat.waitForChunksRender(sp);
					for (int i = 0; i < 40 && server.computeOnServer(s -> carts.getLast().getX()) < half; i++) {
						context.waitTicks(5);
					}
					context.takeScreenshot("cart_bridge");
				}
			}
			for (int i = 0; i < 60 && server.computeOnServer(s -> carts.stream().anyMatch(c -> !c.arrived())); i++) {
				context.waitTicks(10);
			}
			server.computeOnServer(s -> {
				for (int k = 0; k < shows.length; k++) {
					Cart cart = carts.get(k);
					String name = shows[k].design().name();
					System.out.printf("[CartRoadsTest] %s: %s at %s, %d animals%n", name, cart.arrived() ? "crossed" : "STUCK", cart.position(), cart.animals().size());
					if (!cart.arrived() || Math.abs(cart.getY() - bank - 1 - shows[k].rise()) > 0.6) {
						failures.add(name + " at " + cart.position());
					}
				}
				return null;
			});
		}
	}

	private void road(ClientGameTestContext context) {
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = true;
		WorldSettings.pick(settings);
		VillageRoads.newLayout = Integer.parseInt(System.getenv().getOrDefault("LS_LAYOUT", "" + VillageRoads.newLayout));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			calm(server);
			Road road = server.computeOnServer(s -> pick(VillageRoads.network(s.overworld())));
			int start = Integer.parseInt(System.getenv().getOrDefault("LS_FROM", "12"));
			boolean film = System.getenv("LS_FILM") != null;
			if (film) {
				while (!road.mine(start)) {
					start++;
				}
				start -= 34;
			}
			int first = start;
			int end = Math.min(road.length - 12, Integer.parseInt(System.getenv().getOrDefault("LS_TO", "9999")));
			System.out.printf("[CartRoadsTest] a road of %d from %.0f %.0f%n", road.length, road.x[0], road.z[0]);
			server.runCommand(String.format(Locale.ROOT, "tp @a %.1f %.1f %.1f", road.x[start], road.y[start] + 12.0, road.z[start]));
			// A small picture of near land only, so that a whole road takes a few minutes.
			context.runOnClient(mc -> mc.options.renderDistance().set(6));
			context.getInput().resizeWindow(427, 240);
			context.waitTicks(100);
			Cart cart = server.computeOnServer(s -> wagon(s.overworld(), new Vec3(road.x[first], road.y[first] + 1.2, road.z[first]), yaw(road, first, first + 6)));
			context.waitTicks(20);
			if (film) {
				film(context, server, road, cart, first);
				return;
			}
			// The land has to be there before the cart is, or it waits at the edge of it.
			for (int i = start; i < end; i += 48) {
				int part = i;
				server.computeOnServer(s -> {
					for (int j = part; j < Math.min(end, part + 48); j += 4) {
						for (int dx = -1; dx <= 1; dx++) {
							for (int dz = -1; dz <= 1; dz++) {
								int cx = ((int) Math.floor(road.x[j]) >> 4) + dx;
								int cz = ((int) Math.floor(road.z[j]) >> 4) + dz;
								s.overworld().setChunkForced(cx, cz, true);
								s.overworld().getChunk(cx, cz);
							}
						}
					}
					return null;
				});
				context.waitTicks(2);
			}
			System.out.println("[CartRoadsTest] the land is ready");
			int k = start;
			int waited = 0;
			boolean bridge = false;
			boolean mine = false;
			boolean open = false;
			for (int t = 0; k < end; t++) {
				int from = k;
				k = server.computeOnServer(s -> {
					int next = from;
					while (next < end && Math.hypot(road.x[next] - cart.getX(), road.z[next] - cart.getZ()) < 6.5) {
						next++;
					}
					cart.driveTo(new Vec3(road.x[Math.min(next, end)], road.y[Math.min(next, end)] + 1, road.z[Math.min(next, end)]), 1);
					return next;
				});
				waited = k == from ? waited + 5 : 0;
				if (waited > 60) {
					String where = server.computeOnServer(s -> cart.position() + " steer " + cart.steer + " yaw " + cart.getYRot() + inTheWay(s.overworld(), cart));
					System.out.printf("[CartRoadsTest] STUCK at %d of %d, %s%n", k, end, where);
					failures.add("stuck at " + where + (road.mine(k) ? " in a mine" : ""));
					look(server, cart, 7, 3);
					context.waitTicks(20);
					context.getInput().resizeWindow(854, 480);
					context.waitTicks(20);
					context.takeScreenshot("cart_stuck_" + k);
					context.getInput().resizeWindow(427, 240);
					if (failures.size() > 8) {
						return;
					}
					int to = Math.min(end, k + 8);
					server.computeOnServer(s -> cart.teleportTo(s.overworld(), road.x[to], road.y[to] + 1.2, road.z[to], java.util.Set.of(), yaw(road, to, Math.min(road.length - 1, to + 5)), 0, false));
					k = to;
					waited = 0;
				}
				if (t % 3 == 0) {
					look(server, cart, 9, road.mine(k) ? 2.2 : 5);
				}
				context.waitTicks(5);
				boolean onBridge = road.kind[k] == Road.BRIDGE;
				if (onBridge && !bridge || road.mine(k) && !mine || !open && t == 20) {
					look(server, cart, 9, road.mine(k) ? 2.2 : 5);
					context.waitTicks(4);
					context.getInput().resizeWindow(854, 480);
					context.waitTicks(20);
					context.takeScreenshot("cart_road_" + (onBridge ? "bridge" : road.mine(k) ? "mine" : "open"));
					context.getInput().resizeWindow(427, 240);
					bridge |= onBridge;
					mine |= road.mine(k);
					open |= t >= 20;
				}
			}
			System.out.printf("[CartRoadsTest] arrived, bridge %b, mine %b%n", bridge, mine);
		}
	}

	/** A picture every other tick of the way into a mine, to put together as a film. */
	private static void film(ClientGameTestContext context, TestServerContext server, Road road, Cart cart, int first) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		context.getInput().resizeWindow(854, 480);
		look(server, cart, 7, 4);
		context.waitTicks(300);
		int[] k = {first};
		for (int f = 0; f < 90; f++) {
			String at = server.computeOnServer(s -> {
				while (Math.hypot(road.x[k[0]] - cart.getX(), road.z[k[0]] - cart.getZ()) < 6.5) {
					k[0]++;
				}
				cart.driveTo(new Vec3(road.x[k[0]], road.y[k[0]] + 1, road.z[k[0]]), 0.8);
				// Past the driver's shoulder and slowly round to the back.
				double side = Math.max(0, 5 - cart.position().distanceTo(new Vec3(road.x[first], road.y[first], road.z[first])) * 0.2);
				Vec3 p = cart.position().add(new Vec3(side, 3.2, -8 + side * 0.6).yRot(-cart.getYRot() * (float) Math.PI / 180));
				Vec3 to = cart.position().add(new Vec3(0, 1.6, 2).yRot(-cart.getYRot() * (float) Math.PI / 180)).subtract(p);
				return String.format(Locale.ROOT, "tp @a %.3f %.3f %.3f %.2f %.2f", p.x, p.y - 1.62 + 1.2, p.z, Math.toDegrees(Math.atan2(-to.x, to.z)), Math.toDegrees(Math.atan2(-to.y + 1.2, to.horizontalDistance())));
			});
			server.runCommand(at);
			context.waitTicks(2);
			context.takeScreenshot(String.format("film_%03d", f));
		}
	}

	/** Every block close in front of the cart and its horses, to see what stopped them. */
	private static String inTheWay(ServerLevel level, Cart cart) {
		StringBuilder text = new StringBuilder();
		Vec3 ahead = new Vec3(0, 0, 0.6).yRot(-cart.getYRot() * (float) Math.PI / 180);
		List<net.minecraft.world.phys.AABB> boxes = new ArrayList<>();
		boxes.add(cart.getBoundingBox().move(ahead).move(0, 0.55, 0));
		cart.animals().forEach(h -> boxes.add(new net.minecraft.world.phys.AABB(h.position(), h.position()).inflate(0.3, 0, 0.3).expandTowards(0, 1.6, 0).move(ahead).move(0, 0.55, 0)));
		for (var box : boxes) {
			text.append(" |");
			for (var pos : net.minecraft.core.BlockPos.betweenClosed(box)) {
				for (var part : level.getBlockState(pos).getCollisionShape(level, pos).toAabbs()) {
					if (part.move(pos).intersects(box)) {
						text.append(' ').append(level.getBlockState(pos).getBlock().getName().getString()).append(pos.toShortString()).append(part);
						break;
					}
				}
			}
		}
		return text.toString();
	}

	/** Behind the cart. */
	private static void look(TestServerContext server, Cart cart, double back, double up) {
		String at = server.computeOnServer(s -> {
			Vec3 p = cart.position().add(new Vec3(0, up, -back).yRot(-cart.getYRot() * (float) Math.PI / 180));
			return String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f %.1f", p.x, p.y, p.z, cart.getYRot(), up > 3 ? 18.0 : 5.0);
		});
		server.runCommand(at);
	}

	private static float yaw(Road road, int a, int b) {
		return (float) Math.toDegrees(Math.atan2(-(road.x[b] - road.x[a]), road.z[b] - road.z[a]));
	}

	/** The shortest road near by that has both a bridge and a mine. */
	private static Road pick(RoadNetwork network) {
		Road best = null;
		int most = -1;
		for (Village a : network.villagesWithin(0, 0, 2400)) {
			for (RoadNetwork.Link link : network.linksOf(a)) {
				Road road = network.road(link).orElse(null);
				if (road == null || road.length > 900) {
					continue;
				}
				int has = 0;
				for (int i = 0; i < road.length; i++) {
					has |= road.mine(i) ? 2 : road.kind[i] == Road.BRIDGE ? 1 : 0;
				}
				int score = has * 10000 - road.length;
				if (best == null || score > most) {
					best = road;
					most = score;
				}
			}
		}
		if (best == null) {
			throw new AssertionError("No road");
		}
		return best;
	}
}
