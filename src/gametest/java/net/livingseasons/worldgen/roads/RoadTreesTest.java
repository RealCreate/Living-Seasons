package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Generates stretches of road through forests and checks that no tree trunk hangs in the air over them.
 * Runs only when asked for: LS_ONLY=RoadTreesTest. LS_SEED picks the seed, LS_POINTS how many blocks of road.
 * LS_WOODS=livingseasons:some_biome looks at a block of that forest instead, for wood that is not attached to anything.
 */
public class RoadTreesTest implements FabricClientGameTest {
	/** Wood this high straight up is a trunk, not a branch. */
	private static final int TRUNK = 3;
	private static final int STRETCH = 160;

	private record Found(int points, int trees, List<BlockPos> cut) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		int wanted = Integer.parseInt(System.getenv().getOrDefault("LS_POINTS", "1600"));
		context.runOnClient(client -> WorldSettings.pick(new WorldSettings()));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			var server = sp.getServer();
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
					"gamerule advance_weather false", "time set noon", "weather clear", "season set summer 3"}) {
				server.runCommand(command);
			}
			context.runOnClient(client -> client.options.renderDistance().set(2));
			if (System.getenv("LS_WOODS") != null) {
				int loose = server.computeOnServer(s -> loose(s.overworld(), System.getenv("LS_WOODS")));
				if (loose > 0) {
					throw new AssertionError(loose + " pieces of wood hang in the air");
				}
				return;
			}
			Found found = server.computeOnServer(s -> look(s, wanted));
			System.out.printf("[RoadTrees] %d blocks of road, %d trunks beside it, %d hanging over it%n", found.points, found.trees, found.cut.size());
			for (BlockPos at : found.cut) {
				System.out.println("[RoadTrees]   cut trunk at " + at.toShortString());
			}
			if (System.getenv("LS_VIEW") != null) {
				String[] at = System.getenv("LS_VIEW").split(",");
				for (int i = 0; i < at.length; i++) {
					server.runCommand("tp @a " + at[i]);
					context.runOnClient(client -> client.options.renderDistance().set(5));
					context.waitTicks(i == 0 ? 160 : 60);
					context.takeScreenshot(TestScreenshotOptions.of("road_trees_" + i).withSize(1280, 800));
				}
			}
			if (found.trees == 0) {
				throw new AssertionError("No trees beside the roads, nothing was tested");
			}
			if (!found.cut.isEmpty()) {
				throw new AssertionError(found.cut.size() + " trunks hang over a road, e.g. at " + found.cut.getFirst().toShortString());
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
	}

	private static Found look(MinecraftServer server, int wanted) {
		ServerLevel level = server.overworld();
		RoadNetwork network = VillageRoads.network(level);
		List<Road> roads = new ArrayList<>();
		for (Village village : network.villagesWithin(0, 0, 2400)) {
			for (RoadNetwork.Link link : network.linksOf(village)) {
				network.road(link).filter(road -> !roads.contains(road)).ifPresent(roads::add);
			}
		}
		int points = 0;
		int trees = 0;
		List<BlockPos> cut = new ArrayList<>();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (Road road : roads) {
			for (int from = 40; from + STRETCH < road.length - 40 && points < wanted; from += STRETCH * 2) {
				int mid = from + STRETCH / 2;
				if (!level.getBiome(new BlockPos((int) road.x[mid], road.y[mid], (int) road.z[mid])).is(BiomeTags.IS_FOREST)) {
					continue;
				}
				int first = from;
				// Chunks grow side by side on the worker threads when they are all asked for at once.
				IntStream.range(0, STRETCH).mapToObj(k -> new ChunkPos((int) Math.floor(road.x[first + k]) >> 4, (int) Math.floor(road.z[first + k]) >> 4))
					.distinct().forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), true));
				Set<Long> seen = new HashSet<>();
				for (int i = from; i < from + STRETCH; i++) {
					points++;
					if (road.kind[i] != Road.GROUND) {
						continue;
					}
					for (int dx = -5; dx <= 5; dx++) {
						for (int dz = -5; dz <= 5; dz++) {
							int x = (int) Math.floor(road.x[i]) + dx;
							int z = (int) Math.floor(road.z[i]) + dz;
							if (!seen.add(BlockPos.asLong(x, 0, z))) {
								continue;
							}
							level.getChunk(x >> 4, z >> 4);
							RoadBuilder.Spot spot = RoadBuilder.nearest(network.near(x >> 4, z >> 4), x >> 4, z >> 4, x, z);
							if (spot == null || spot.road().kind[spot.index()] != Road.GROUND) {
								continue;
							}
							int y = spot.road().y[spot.index()] + 5;
							boolean trunk = true;
							for (int up = 0; up < TRUNK; up++) {
								trunk &= level.getBlockState(p.set(x, y + up, z)).is(BlockTags.LOGS);
							}
							if (!trunk) {
								continue;
							}
							if (level.getBlockState(p.set(x, y - 1, z)).is(BlockTags.LOGS)) {
								trees++;
							} else if (spot.distance() <= 2.5 && level.getBlockState(p).isAir() && !porch(spot)) {
								cut.add(new BlockPos(x, y, z));
							}
						}
					}
				}
			}
		}
		return new Found(points, trees, cut);
	}

	/** Whether this is the middle post in the gable of a mine's porch, which stands on a beam. */
	private static boolean porch(RoadBuilder.Spot spot) {
		Road road = spot.road();
		int i = spot.index();
		boolean near = i + 5 < road.length && road.mine(i + 5) || i >= 5 && road.mine(i - 5);
		boolean under = i + 2 < road.length && road.mine(i + 2) || i >= 2 && road.mine(i - 2);
		return spot.distance() < 0.9 && near && !under;
	}

	/** Counts pieces of wood in a square of chunks that touch neither the ground nor the edge of the square. */
	private static int loose(ServerLevel level, String biome) {
		var found = level.findClosestBiome3d(b -> b.is(Identifier.parse(biome)), new BlockPos(0, 80, 0), 6400, 64, 64);
		if (found == null) {
			throw new AssertionError("No " + biome + " around spawn");
		}
		ChunkPos middle = ChunkPos.containing(found.getFirst());
		int half = 8;
		for (int cx = -half; cx < half; cx++) {
			for (int cz = -half; cz < half; cz++) {
				level.setChunkForced(middle.x() + cx, middle.z() + cz, true);
			}
		}
		int x0 = middle.x() - half << 4;
		int z0 = middle.z() - half << 4;
		int size = half * 32;
		LongOpenHashSet wood = new LongOpenHashSet();
		for (int cx = 0; cx < half * 2; cx++) {
			for (int cz = 0; cz < half * 2; cz++) {
				var chunk = level.getChunk((x0 >> 4) + cx, (z0 >> 4) + cz);
				BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
				for (int k = 0; k < 256; k++) {
					int x = x0 + cx * 16 + (k & 15);
					int z = z0 + cz * 16 + (k >> 4);
					for (int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z); y > 50; y--) {
						if (chunk.getBlockState(p.set(x, y, z)).is(BlockTags.LOGS)) {
							wood.add(p.asLong());
						}
					}
				}
			}
		}
		int all = wood.size();
		int pieces = 0;
		int loose = 0;
		LongArrayList open = new LongArrayList();
		while (!wood.isEmpty()) {
			long first = wood.iterator().nextLong();
			wood.remove(first);
			open.push(first);
			boolean held = false;
			int blocks = 0;
			while (!open.isEmpty()) {
				BlockPos at = BlockPos.of(open.popLong());
				blocks++;
				var below = level.getBlockState(at.below());
				held |= at.getX() <= x0 || at.getZ() <= z0 || at.getX() >= x0 + size - 1 || at.getZ() >= z0 + size - 1
					|| below.isSolidRender() && !below.is(BlockTags.LOGS) && !below.is(BlockTags.LEAVES);
				for (BlockPos next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
					if (wood.remove(next.asLong())) {
						open.push(next.asLong());
					}
				}
			}
			pieces++;
			if (!held) {
				loose++;
				System.out.println("[RoadTrees]   loose piece of " + blocks + " blocks at " + BlockPos.of(first).toShortString());
			}
		}
		System.out.printf("[RoadTrees] %s near %d %d: %d blocks of wood in %d pieces, %d loose%n", biome, x0, z0, all, pieces, loose);
		return loose;
	}
}
