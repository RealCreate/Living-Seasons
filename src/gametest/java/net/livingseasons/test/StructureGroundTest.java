package net.livingseasons.test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.ground.GroundShape;
import net.livingseasons.worldgen.ground.Site;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/**
 * Looks at the land around large structures, and checks that no cliff is left at their edge. Vanilla has hardly any, so give it a
 * mod that does: JAVA_TOOL_OPTIONS=-Dfabric.addMods=folder. Runs only with LS_ONLY=StructureGroundTest. LS_GROUND is a pattern for
 * the structures to visit, LS_VISITS how many of each (0 only lists them), LS_SHAPES=0 (or 1, for villages) shows the older land for comparison, and
 * LS_CELLS how far to look.
 */
public class StructureGroundTest implements FabricClientGameTest {
	/** One structure: its height and the untouched land around it. */
	private record Place(String name, Site site, int minX, int minZ, int maxX, int maxZ, int top, int highest, int highX, int highZ, int lowest) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		checkOlderWorlds();
		boolean shaped = System.getenv("LS_SHAPES") == null;
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = "1".equals(System.getenv("LS_ROADS"));
		context.runOnClient(client -> WorldSettings.pick(settings));
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		int visits = Integer.parseInt(System.getenv().getOrDefault("LS_VISITS", "1"));
		List<String> failures = new ArrayList<>();
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			var server = sp.getServer();
			if (!shaped) {
				// A new world always starts with the newest, so only what is made from here on looks like before.
				server.runOnServer(s -> WorldSettings.active().groundShapes = Integer.parseInt(System.getenv("LS_SHAPES")));
			}
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
				"gamerule advance_weather false", "time set noon", "weather clear", "season set summer 3", "kill @e[type=!player]", "effect give @a night_vision infinite 0 true"}) {
				server.runCommand(command);
			}
			see(context, 2);
			Map<String, List<Place>> places = server.computeOnServer(StructureGroundTest::find);
			for (Map.Entry<String, List<Place>> entry : places.entrySet()) {
				List<Place> list = entry.getValue();
				list.sort(Comparator.comparingInt(p -> p.site == null ? 9999 : p.name.contains("village") ? p.lowest - p.highest : p.site.ground - p.highest));
				for (int i = 0; i < Math.min(visits, list.size()); i++) {
					if (list.get(i).site != null && i >= Integer.parseInt(System.getenv().getOrDefault("LS_FROM", "0"))) {
						visit(context, sp, list.get(i), entry.getKey() + (i == 0 ? "" : "_" + i) + (shaped ? "" : "_before"), shaped ? failures : null);
					}
				}
			}
		}
		if (!failures.isEmpty()) {
			throw new AssertionError(String.join("\n", failures));
		}
	}

	/** The land of worlds from before this must not change. */
	private static void checkOlderWorlds() {
		try {
			java.nio.file.Path file = java.nio.file.Files.createTempFile("world", ".json");
			java.nio.file.Files.writeString(file, "{\"rockShapes\": 2}");
			int older = WorldSettings.read(file).groundShapes;
			new WorldSettings().write(file);
			int newer = WorldSettings.read(file).groundShapes;
			java.nio.file.Files.delete(file);
			if (older != 0 || newer != WorldSettings.GROUND_SHAPES) {
				throw new AssertionError("older worlds get ground shape " + older + ", new ones " + newer);
			}
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static Map<String, List<Place>> find(MinecraftServer server) {
		ServerLevel level = server.overworld();
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		RandomState random = level.getChunkSource().randomState();
		var state = level.getChunkSource().getGeneratorState();
		var names = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		String wanted = System.getenv().getOrDefault("LS_GROUND", ".*");
		int cells = Integer.parseInt(System.getenv().getOrDefault("LS_CELLS", "2"));
		Map<String, List<Place>> out = new TreeMap<>();
		for (Holder<StructureSet> set : state.possibleStructureSets()) {
			if (!(set.value().placement() instanceof RandomSpreadStructurePlacement placement)
				|| set.value().structures().stream().noneMatch(e -> name(names, e.structure().value()).matches(wanted))) {
				continue;
			}
			for (int cx = -cells; cx < cells; cx++) {
				for (int cz = -cells; cz < cells; cz++) {
					ChunkPos chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), cx * placement.spacing(), cz * placement.spacing());
					if (!placement.isStructureChunk(state, chunk.x(), chunk.z())) {
						continue;
					}
					ChunkAccess at = level.getChunkSource().getChunk(chunk.x(), chunk.z(), ChunkStatus.STRUCTURE_STARTS, true);
					for (Map.Entry<Structure, StructureStart> entry : at.getAllStarts().entrySet()) {
						String name = name(names, entry.getKey());
						if (entry.getValue().getPieces().isEmpty() || !name.matches(wanted) || entry.getKey().step() == GenerationStep.Decoration.UNDERGROUND_STRUCTURES) {
							continue;
						}
						long begin = System.nanoTime();
						Site site = GroundShape.site(level, generator, random, entry.getValue());
						double took = (System.nanoTime() - begin) / 1e6;
						var box = entry.getValue().getBoundingBox();
						int high = -1000, low = 1000, hx = 0, hz = 0;
						for (int i = 0; i < 24; i++) {
							double angle = Math.PI * i / 12, far = 24;
							int x = (int) Math.round(Math.clamp(box.getCenter().getX() + Math.cos(angle) * 999, box.minX() - far, box.maxX() + far));
							int z = (int) Math.round(Math.clamp(box.getCenter().getZ() + Math.sin(angle) * 999, box.minZ() - far, box.maxZ() + far));
							if (i % 6 != 0) {
								x = (int) (box.getCenter().getX() + Math.cos(angle) * (box.getXSpan() / 2.0 + far));
								z = (int) (box.getCenter().getZ() + Math.sin(angle) * (box.getZSpan() / 2.0 + far));
							}
							int y = generator.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
							low = Math.min(low, y);
							if (y > high) {
								high = y;
								hx = x;
								hz = z;
							}
						}
						System.out.printf("[Ground] %s at %d %d, box %dx%dx%d from y %d, %s, land around %d to %d, %.0f ms%n", name, box.minX(), box.minZ(),
							box.getXSpan(), box.getYSpan(), box.getZSpan(), box.minY(), site == null ? "left alone" : "ground " + site.ground + " reach " + site.reach,
							low, high, took);
						out.computeIfAbsent(name, n -> new ArrayList<>()).add(new Place(name, site, box.minX(), box.minZ(), box.maxX(), box.maxZ(), box.maxY(), high, hx, hz, low));
					}
				}
			}
		}
		return out;
	}

	private static String name(net.minecraft.core.Registry<Structure> names, Structure structure) {
		return names.getKey(structure).getPath();
	}

	private static void visit(ClientGameTestContext context, TestSingleplayerContext sp, Place place, String name, List<String> failures) {
		var server = sp.getServer();
		int margin = 48, x0 = (place.minX - margin) >> 4, x1 = (place.maxX + margin) >> 4, z0 = (place.minZ - margin) >> 4, z1 = (place.maxZ + margin) >> 4;
		see(context, 2);
		server.runCommand("forceload remove all");
		for (int x = x0; x <= x1; x += 8) {
			for (int z = z0; z <= z1; z += 8) {
				server.runCommand("forceload add " + (x << 4) + " " + (z << 4) + " " + (Math.min(x + 7, x1) << 4) + " " + (Math.min(z + 7, z1) << 4));
			}
		}
		if (place.name.contains("village")) {
			village(context, sp, x0, x1, z0, z1, place, name, failures);
			return;
		}
		int cx = (place.minX + place.maxX) / 2, cz = (place.minZ + place.maxZ) / 2, ground = place.site.ground;
		double away = Math.max(place.maxX - place.minX, place.maxZ - place.minZ) / 2.0 + 45;
		double dx = place.highX - cx, dz = place.highZ - cz, length = Math.max(1, Math.hypot(dx, dz));
		dx /= length;
		dz /= length;
		// From the low side towards the hill, and from above the hill down on the edge.
		shot(context, sp, x0, x1, z0, z1, cx - dx * away, Math.max(place.top, ground + 40) + 10, cz - dz * away, cx, ground, cz, name + "_front");
		shot(context, sp, x0, x1, z0, z1, cx + dx * away * 1.05 - dz * 30, Math.max(place.highest, ground + 25) + 30, cz + dz * away * 1.05 + dx * 30,
			place.highX * 0.75 + cx * 0.25, ground, place.highZ * 0.75 + cz * 0.25, name + "_edge");
		// From just above the floor along the side where the hill is.
		boolean alongX = Math.abs(dz) > Math.abs(dx);
		double sideX = alongX ? place.minX + 6 : dx > 0 ? place.maxX - 1 : place.minX + 1, sideZ = !alongX ? place.minZ + 6 : dz > 0 ? place.maxZ - 1 : place.minZ + 1;
		shot(context, sp, x0, x1, z0, z1, sideX, ground + 16, sideZ, alongX ? place.maxX : sideX + dx * 12, ground + 10, alongX ? sideZ + dz * 12 : place.maxZ, name + "_gap");
		int[] steps = server.computeOnServer(s -> cliffs(s.overworld(), place));
		System.out.printf("[Ground] %s: of %d places along the edge, %d are next to a wall of land more than 8 high, highest %d%n", name, steps[0], steps[1], steps[2]);
		if (failures != null && steps[1] > steps[0] / 50) {
			failures.add(name + " still has walls along " + steps[1] + " of " + steps[0] + " places, up to " + steps[2] + " high");
		}
	}

	/** Looks at the houses with the steepest land around them. The trees go first, or there is nothing to see. */
	private static void village(ClientGameTestContext context, TestSingleplayerContext sp, int x0, int x1, int z0, int z1, Place place, String name,
			List<String> failures) {
		var server = sp.getServer();
		load(context, sp, x0, x1, z0, z1);
		int[] steps = server.computeOnServer(s -> cliffs(s.overworld(), place));
		System.out.printf("[Ground] %s: of %d places along the edge, %d are next to a wall of land more than 8 high, highest %d; steps of 3 or more by the houses: %d%n",
			name, steps[0], steps[1], steps[2], steps[3]);
		// Some villages grow right beside a ravine, which is dug after the land is shaped.
		if (failures != null && steps[1] > steps[0] / 25) {
			failures.add(name + " still has walls along " + steps[1] + " of " + steps[0] + " places, up to " + steps[2] + " high");
		}
		List<int[]> steep = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			ChunkGenerator generator = level.getChunkSource().getGenerator();
			List<int[]> all = new ArrayList<>();
			for (int[] edge : place.site.edge()) {
				for (int[] out : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					int x = edge[0] + out[0] * 7, z = edge[1] + out[1] * 7;
					if ((edge[0] + edge[1]) % 3 == 0 && !place.site.fills(edge[0] + out[0], edge[1] + out[1]) && !place.site.fills(x, z)) {
						int off = generator.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState()) - edge[2];
						all.add(new int[] {edge[0], edge[1], edge[2], out[0], out[1], off});
					}
				}
			}
			all.sort(Comparator.comparingInt(e -> -Math.abs(e[5])));
			var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
			var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
			for (int x = x0 << 4; x <= (x1 << 4) + 15; x++) {
				for (int z = z0 << 4; z <= (z1 << 4) + 15; z++) {
					for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z); y > level.getSeaLevel(); y--) {
						var state = level.getBlockState(pos.set(x, y, z));
						if (state.is(net.minecraft.tags.BlockTags.LEAVES) || state.is(net.minecraft.tags.BlockTags.LOGS) && !place.site.fills(x, z)) {
							level.setBlock(pos, air, 2 | 16);
						} else if (state.isSolidRender()) {
							break;
						}
					}
				}
			}
			List<int[]> picked = new ArrayList<>();
			for (int[] e : all) {
				if (picked.size() < 3 && picked.stream().allMatch(o -> Math.hypot(o[0] - e[0], o[1] - e[1]) > 24)) {
					picked.add(e);
				}
			}
			return picked;
		});
		for (int i = 0; i < steep.size(); i++) {
			int[] e = steep.get(i);
			System.out.printf("[Ground] %s view %d at %d %d %d, land 7 blocks out %d off%n", name, i, e[0], e[2], e[1], e[5]);
			// Along the wall, a little outside, so that both the house and the land beside it show.
			int up = Math.max(e[5], 0) + 12;
			shot(context, sp, x0, x1, z0, z1, e[0] + e[3] * 10 + e[4] * 24, e[2] + up, e[1] + e[4] * 10 + e[3] * 24, e[0] + e[3] * 3, e[2] + 2, e[1] + e[4] * 3, name + "_house" + i);
		}
	}

	/** Compares the height of the land three blocks outside the structure with that of its floor. */
	private static int[] cliffs(ServerLevel level, Place place) {
		int all = 0, high = 0, highest = 0, steps = 0;
		var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
		for (int[] edge : place.site.edge()) {
			for (int[] out : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				int before = edge[2];
				for (int far = 1; far <= 8 && !place.site.fills(edge[0] + out[0] * far, edge[1] + out[1] * far); far++) {
					int y = land(level, pos, edge[0] + out[0] * far, edge[1] + out[1] * far);
					if (Math.abs(y - before) >= 3) {
						steps++;
					}
					before = y;
				}
				int x = edge[0] + out[0] * 3, z = edge[1] + out[1] * 3;
				if (place.site.fills(edge[0] + out[0], edge[1] + out[1]) || place.site.fills(x, z)) {
					continue;
				}
				int y = land(level, pos, x, z);
				all++;
				int wall = Math.abs(y - edge[2]);
				highest = Math.max(highest, wall);
				if (wall > 8) {
					high++;
				}
			}
		}
		return new int[] {all, high, highest, steps};
	}

	private static int land(ServerLevel level, net.minecraft.core.BlockPos.MutableBlockPos pos, int x, int z) {
		int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
		pos.set(x, y, z);
		// Trees do not count as land.
		while (y > level.getMinY() && (level.getBlockState(pos.setY(y)).is(net.minecraft.tags.BlockTags.LOGS)
			|| level.getBlockState(pos).is(net.minecraft.tags.BlockTags.LEAVES) || !level.getBlockState(pos).isSolidRender())) {
			y--;
		}
		return y;
	}

	private static void shot(ClientGameTestContext context, TestSingleplayerContext sp, int x0, int x1, int z0, int z1, double x, double y, double z,
			double tx, double ty, double tz, String name) {
		double flat = Math.hypot(tx - x, tz - z);
		double yaw = Math.toDegrees(Math.atan2(-(tx - x), tz - z)), pitch = Math.toDegrees(Math.atan2(y - ty, flat));
		see(context, 2);
		sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @a %.1f %.1f %.1f %.1f %.1f", x, y, z, yaw, pitch));
		load(context, sp, x0, x1, z0, z1);
		see(context, Math.max(x1 - x0, z1 - z0) + 1);
		context.waitTicks(40);
		context.takeScreenshot(TestScreenshotOptions.of("ground_" + name).withSize(1708, 960));
		see(context, 2);
	}

	private static void load(ClientGameTestContext context, TestSingleplayerContext sp, int x0, int x1, int z0, int z1) {
		TestCompat.waitFor(context, sp.getServer(), s -> {
			for (int cx = x0; cx <= x1; cx++) {
				for (int cz = z0; cz <= z1; cz++) {
					if (s.overworld().getChunkSource().getChunkNow(cx, cz) == null) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 300);
	}

	private static void see(ClientGameTestContext context, int chunks) {
		context.runOnClient(client -> {
			client.options.renderDistance().set(Math.min(chunks, 16));
			client.options.broadcastOptions();
		});
	}
}
