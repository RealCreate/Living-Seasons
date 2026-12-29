package net.livingseasons.worldgen.rivers;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.LivingSeasons;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.rivers.RiverNetwork.Tunnel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Counts the caves in which rivers go through mountains, and goes through the nearest ones like a boat. LS_ONLY=RiverCaveTest,
 * LS_SEED the seed, LS_VISITS how many are visited, LS_SLOPES="slopes,mountains,build limit" other choices for the world.
 */
public class RiverCaveTest implements FabricClientGameTest {
	private static final int AROUND = 6000;

	/** @param camera places for pictures: x y z yaw pitch */
	private record Trip(int length, int covered, int lowest, int leaks, List<String> camera, List<BlockPos> way) {
		@Override
		public String toString() {
			return length + " long, " + covered + " under rock, " + lowest + " free above the water, " + leaks + " leaks, seen from " + camera;
		}

	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		int visits = Integer.parseInt(System.getenv().getOrDefault("LS_VISITS", "3"));
		WorldSettings settings = new WorldSettings();
		String[] choice = System.getenv().getOrDefault("LS_SLOPES", "1,1,511").split(",");
		settings.mountainSteepness = Double.parseDouble(choice[0]);
		settings.mountainHeight = Double.parseDouble(choice[1]);
		settings.worldTop = Integer.parseInt(choice[2]);
		settings.villageRoads = System.getenv("LS_ROADS") != null;
		List<String> wrong = new ArrayList<>();
		context.runOnClient(client -> WorldSettings.pick(settings));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false)
				.adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			var server = sp.getServer();
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
					"gamerule advance_weather false", "gamerule spawn_monsters false", "time set 4000", "weather clear", "season set summer 3"}) {
				server.runCommand(command);
			}
			List<Tunnel> found = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				RiverCaves caves = RiverCaves.of(level.getChunkSource().getGenerator(), level.getChunkSource().randomState());
				List<Tunnel> all = new ArrayList<>(caves.near(0, 0, AROUND));
				all.sort(Comparator.comparingDouble(t -> Math.hypot(t.x0(), t.z0())));
				return all;
			});
			System.out.printf("[Caves] %d within %d blocks, nearest %s, lengths %s%n", found.size(), AROUND, found.stream().limit(8).map(t -> (int) Math.hypot(t.x0(), t.z0()) + "").toList(),
					found.stream().map(Tunnel::length).sorted().toList());
			if (found.isEmpty()) {
				wrong.add("no caves at all");
			}
			context.runOnClient(client -> {
				client.gui.hud.toggle();
				client.options.renderDistance().set(10);
			});
			for (int i = 0; i < Math.min(visits, found.size()); i++) {
				Tunnel tunnel = found.get(i);
				server.runCommand("tp @a " + (tunnel.x0() + tunnel.x1()) / 2 + " 120 " + (tunnel.z0() + tunnel.z1()) / 2);
				List<ChunkPos> chunks = new ArrayList<>();
				for (int x = Math.min(tunnel.x0(), tunnel.x1()) - 80 >> 4; x <= Math.max(tunnel.x0(), tunnel.x1()) + 80 >> 4; x++) {
					for (int z = Math.min(tunnel.z0(), tunnel.z1()) - 80 >> 4; z <= Math.max(tunnel.z0(), tunnel.z1()) + 80 >> 4; z++) {
						chunks.add(new ChunkPos(x, z));
					}
				}
				server.runOnServer(s -> chunks.forEach(c -> s.overworld().setChunkForced(c.x(), c.z(), true)));
				TestCompat.waitFor(context, server, s -> chunks.stream().allMatch(c -> s.overworld().getChunkSource().getChunkNow(c.x(), c.z()) != null), 20 * 400);
				context.waitTicks(100);
				Trip trip = server.computeOnServer(s -> sail(s.overworld(), tunnel));
				System.out.printf("[Caves] %s: %s%n", tunnel, trip);
				if (trip.length < 0) {
					wrong.add("no boat gets through " + tunnel);
				} else if (trip.covered < 30) {
					wrong.add("hardly any roof over " + tunnel);
				}
				if (trip.leaks > 0) {
					wrong.add(trip.leaks + " leaks in " + tunnel);
				}
				if (i == 0 && trip.length > 0) {
					wrong.addAll(counts(context, server, tunnel, trip.way));
				}
				int n = 0;
				for (String camera : trip.camera) {
					server.runCommand("tp @a " + camera);
					context.waitTicks(140);
					context.takeScreenshot(TestScreenshotOptions.of("cave_" + i + "_" + n++).withSize(1280, 720));
				}
				server.runOnServer(s -> chunks.forEach(c -> s.overworld().setChunkForced(c.x(), c.z(), false)));
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		if (!wrong.isEmpty()) {
			throw new AssertionError(String.join("; ", wrong));
		}
		System.out.println("[Caves] all passed");
	}

	/** Sails through with a player on board, who must get the advancements for it. */
	private static List<String> counts(ClientGameTestContext context, TestServerContext server, Tunnel tunnel, List<BlockPos> way) {
		server.runCommand("gamemode creative @a");
		server.runOnServer(s -> {
			var player = s.getPlayerList().getPlayers().getFirst();
			player.dismountTo(way.getFirst().getX(), way.getFirst().getY() + 1, way.getFirst().getZ());
			var boat = EntityTypes.OAK_BOAT.create(player.level(), EntitySpawnReason.EVENT);
			boat.snapTo(way.getFirst().getX() + 0.5, way.getFirst().getY() + 1, way.getFirst().getZ() + 0.5);
			player.level().addFreshEntity(boat);
			player.startRiding(boat, true, true);
			s.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "season rivercave");
		});
		// On past the mouth, along the river.
		for (int i = 0; i < way.size() + 60; i += 12) {
			BlockPos last = way.getLast(), out = last.subtract(way.get(way.size() - 13));
			BlockPos p = i < way.size() ? way.get(i) : last.offset(out.multiply((i - way.size()) / 12 + 1));
			server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().getVehicle().setPos(p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5));
			context.waitTicks(20);
		}
		List<String> missing = server.computeOnServer(s -> {
			var player = s.getPlayerList().getPlayers().getFirst();
			List<String> not = new ArrayList<>();
			for (String id : tunnel.length() >= 300 ? List.of("river_cave", "river_through", "river_long") : List.of("river_cave", "river_through")) {
				if (!player.getAdvancements().getOrStartProgress(s.getAdvancements().get(LivingSeasons.id("lands/" + id))).isDone()) {
					not.add("no advancement " + id);
				}
			}
			player.stopRiding();
			return not;
		});
		server.runCommand("gamemode spectator @a");
		return missing;
	}

	/** The shortest way for a boat from one mouth to the other. */
	private static Trip sail(ServerLevel level, Tunnel t) {
		int sea = level.getSeaLevel();
		Map<Long, Long> from = new HashMap<>();
		ArrayDeque<BlockPos> open = new ArrayDeque<>();
		BlockPos start = water(level, t.x0(), t.z0(), sea), end = water(level, t.x1(), t.z1(), sea);
		if (start == null || end == null) {
			return new Trip(-1, 0, 0, 0, List.of(t.x0() + " 90 " + t.z0() + " 0 30", t.x1() + " 90 " + t.z1() + " 0 30"), List.of());
		}
		open.add(start);
		from.put(start.asLong(), start.asLong());
		int reach = t.length() + 120, leaks = 0;
		while (!open.isEmpty()) {
			BlockPos p = open.poll();
			for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				BlockPos q = p.offset(d[0], 0, d[1]);
				if (Math.abs(q.getX() - t.x0()) + Math.abs(q.getZ() - t.z0()) < 2 * reach && level.isLoaded(q) && !from.containsKey(q.asLong()) && fits(level, q)) {
					from.put(q.asLong(), p.asLong());
					open.add(q);
				}
			}
		}
		if (!from.containsKey(end.asLong())) {
			List<String> look = new ArrayList<>();
			from.keySet().stream().map(BlockPos::of).min(Comparator.comparingDouble(p -> p.distSqr(end))).ifPresent(p -> look.add(p.getX() + " " + (p.getY() + 2) + " " + p.getZ() + " " + yaw(p, end) + " 5"));
			look.add(t.x0() + " 95 " + t.z0() + " " + yaw(start, end) + " 35");
			return new Trip(-1, 0, 0, leaks, look, List.of());
		}
		List<BlockPos> way = new ArrayList<>();
		for (long at = end.asLong(); from.get(at) != at; at = from.get(at)) {
			way.add(BlockPos.of(at));
		}
		Collections.reverse(way);
		int covered = 0, lowest = 99, first = -1, last = -1;
		for (int i = 0; i < way.size(); i++) {
			BlockPos p = way.get(i);
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ()) > sea + 4) {
				covered++;
				first = first < 0 ? i : first;
				last = i;
				int up = 0;
				while (up < 30 && level.getBlockState(p.above(up + 1)).getCollisionShape(level, p).isEmpty()) {
					up++;
				}
				lowest = Math.min(lowest, up);
			}
			for (int y = sea - 12; y < sea + 25; y++) {
				BlockState state = level.getBlockState(p.atY(y));
				if (state.is(Blocks.LAVA) || state.is(Blocks.WATER) && !state.getFluidState().isSource()) {
					leaks++;
					break;
				}
			}
		}
		List<String> camera = new ArrayList<>();
		if (first >= 0) {
			camera.add(view(way, first - 38, first + 8, 7));
			camera.add(view(way, first - 14, first + 20, 3));
			camera.add(view(way, (first + last) / 2 - 12, (first + last) / 2 + 12, 3));
			camera.add(view(way, last - 25, last + 5, 3));
			camera.add(view(way, last + 45, last - 5, 12));
		}
		return new Trip(way.size(), covered, lowest, leaks, camera, way);
	}

	private static String view(List<BlockPos> way, int from, int to, int up) {
		BlockPos a = way.get(Math.clamp(from, 0, way.size() - 1)), b = way.get(Math.clamp(to, 0, way.size() - 1));
		return a.getX() + " " + (a.getY() + up) + " " + a.getZ() + " " + yaw(a, b) + " 0";
	}

	private static int yaw(BlockPos a, BlockPos b) {
		return (int) Math.toDegrees(Math.atan2(a.getX() - b.getX(), b.getZ() - a.getZ()));
	}

	private static BlockPos water(ServerLevel level, int x, int z, int sea) {
		return BlockPos.betweenClosedStream(x - 24, sea - 1, z - 24, x + 24, sea - 1, z + 24).map(BlockPos::immutable).filter(p -> level.isLoaded(p) && fits(level, p))
				.min(Comparator.comparingDouble(p -> p.distSqr(new BlockPos(x, sea - 1, z)))).orElse(null);
	}

	/** Whether a boat has room with its corner here: two blocks of water each way with air above. */
	private static boolean fits(ServerLevel level, BlockPos p) {
		for (int i = 0; i < 4; i++) {
			BlockPos q = p.offset(i & 1, 0, i >> 1);
			if (!level.getFluidState(q).isSource() || !level.getBlockState(q.above()).getCollisionShape(level, q).isEmpty() || !level.getBlockState(q.above(2)).getCollisionShape(level, q).isEmpty()) {
				return false;
			}
		}
		return true;
	}
}
