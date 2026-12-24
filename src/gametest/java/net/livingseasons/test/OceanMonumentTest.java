package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.compat.Compat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Measures how ocean monuments lie in the sea: how far apart they are and how much land reaches into them. Runs only with
 * LS_ONLY=OceanMonumentTest. LS_SEED picks the seed, LS_RADIUS how many chunks to look each way, LS_VISITS how many of those with the
 * most land to take pictures of, LS_AT=x,z a place to take pictures of instead, LS_SHAPES=2 how new land looks in worlds from before 1.40.3,
 * LS_GAME=1 the game's own monuments instead of YUNG's.
 */
public class OceanMonumentTest implements FabricClientGameTest {
	private static final int STEPS = 10;
	private static final boolean GAME = "1".equals(System.getenv("LS_GAME"));

	/** @param land how much of the monument's own space above its lowest floor is land, 0 to 1 */
	private record Monument(ChunkPos chunk, BoundingBox box, int lowest, int middle, int highest, double land, double nearest) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"OceanMonumentTest".equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242"), at = System.getenv("LS_AT");
		int visits = Integer.parseInt(System.getenv().getOrDefault("LS_VISITS", "0"));
		WorldSettings settings = new WorldSettings();
		settings.setYungsStructures(!GAME);
		context.runOnClient(client -> WorldSettings.pick(settings));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			var server = sp.getServer();
			if (System.getenv("LS_SHAPES") != null) {
				server.runOnServer(s -> WorldSettings.active().groundShapes = Integer.parseInt(System.getenv("LS_SHAPES")));
			}
			List<Monument> all = server.computeOnServer(OceanMonumentTest::find);
			if (at == null && (all.isEmpty() || all.stream().anyMatch(m -> m.nearest < 300 || m.land > 0.25))) {
				throw new AssertionError("[Monument] too close together, in the land, or none at all");
			}
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
				"time set noon", "weather clear", "effect give @a night_vision infinite 0 true"}) {
				server.runCommand(command);
			}
			if (at != null) {
				String[] xz = at.split(",");
				look(context, sp, Integer.parseInt(xz[0]), Integer.parseInt(xz[1]), "at");
				return;
			}
			all.sort(Comparator.comparingDouble(m -> -m.land));
			for (int i = 0; i < Math.min(visits, all.size()); i++) {
				look(context, sp, all.get(i).box.getCenter().getX(), all.get(i).box.getCenter().getZ(), "" + i);
			}
		}
	}

	private static List<Monument> find(MinecraftServer server) {
		ServerLevel level = server.overworld();
		var generator = level.getChunkSource().getGenerator();
		var state = level.getChunkSource().getGeneratorState();
		var random = level.getChunkSource().randomState();
		Identifier id = Identifier.parse(GAME ? "minecraft:monument" : "betteroceanmonuments:ocean_monument");
		Identifier set = Identifier.parse(GAME ? "minecraft:ocean_monuments" : "betteroceanmonuments:ocean_monument");
		Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(id);
		var placement = (RandomSpreadStructurePlacement) level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).getValue(set).placement();
		int radius = Integer.parseInt(System.getenv().getOrDefault("LS_RADIUS", "400"));
		List<ChunkPos> chunks = new ArrayList<>();
		List<BoundingBox> boxes = new ArrayList<>();
		long start = System.nanoTime();
		int tried = 0;
		for (int x = -radius; x < radius; x += placement.spacing()) {
			for (int z = -radius; z < radius; z += placement.spacing()) {
				ChunkPos chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), x, z);
				tried++;
				structure.findValidGenerationPoint(Compat.structureContext(level, generator, state, structure, chunk)).ifPresent(stub -> {
					chunks.add(chunk);
					boxes.add(stub.getPiecesBuilder().getBoundingBox());
				});
			}
		}
		System.out.printf("[Monument] spacing %d separation %d, tried %d, made %d, %.1f ms each%n", placement.spacing(), placement.separation(), tried, chunks.size(),
				(System.nanoTime() - start) / 1e6 / tried);
		List<Monument> all = new ArrayList<>();
		for (int i = 0; i < chunks.size(); i++) {
			ChunkPos chunk = chunks.get(i);
			BoundingBox box = boxes.get(i);
			int[] heights = new int[STEPS * STEPS];
			double inside = 0;
			for (int j = 0; j < heights.length; j++) {
				int x = box.minX() + box.getXSpan() * (j % STEPS) / (STEPS - 1), z = box.minZ() + box.getZSpan() * (j / STEPS) / (STEPS - 1);
				heights[j] = generator.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
				inside += Math.clamp((heights[j] - box.minY()) / (double) box.getYSpan(), 0, 1) / heights.length;
			}
			Arrays.sort(heights);
			double nearest = chunks.stream().filter(c -> c != chunk).mapToDouble(c -> 16 * Math.hypot(c.x() - chunk.x(), c.z() - chunk.z())).min().orElse(1e6);
			Monument m = new Monument(chunk, box, heights[0], heights[heights.length / 2], heights[heights.length - 1], inside, nearest);
			all.add(m);
			System.out.printf(Locale.ROOT, "[Monument] %d %d box %dx%dx%d y %d to %d, floor %d / %d / %d, land inside %.0f%%, nearest other %.0f%n", box.getCenter().getX(),
					box.getCenter().getZ(), box.getXSpan(), box.getYSpan(), box.getZSpan(), box.minY(), box.maxY(), m.lowest, m.middle, m.highest, inside * 100, nearest);
		}
		return all;
	}

	private static void look(ClientGameTestContext context, TestSingleplayerContext sp, int x, int z, String name) {
		int r = 7;
		context.runOnClient(client -> {
			client.options.renderDistance().set(2);
			client.options.broadcastOptions();
		});
		sp.getServer().runCommand("forceload remove all");
		sp.getServer().runCommand("forceload add " + (x - r * 16) + " " + (z - r * 16) + " " + (x + r * 16) + " " + (z + r * 16));
		TestCompat.waitFor(context, sp.getServer(), s -> {
			for (int cx = (x >> 4) - r; cx <= (x >> 4) + r; cx++) {
				for (int cz = (z >> 4) - r; cz <= (z >> 4) + r; cz++) {
					if (s.overworld().getChunkSource().getChunkNow(cx, cz) == null) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 300);
		int above = sp.getServer().computeOnServer(s -> {
			var level = s.overworld();
			int count = 0;
			for (var p : net.minecraft.core.BlockPos.betweenClosed(x - 64, level.getSeaLevel(), z - 64, x + 64, level.getSeaLevel() + 30, z + 64)) {
				count += net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).getPath().matches(".*prismarine.*|.*copper.*|sea_lantern") ? 1 : 0;
			}
			return count;
		});
		String quarters = sp.getServer().computeOnServer(s -> {
			int[] count = new int[4];
			for (var p : net.minecraft.core.BlockPos.betweenClosed(x - 64, 15, z - 64, x + 64, s.overworld().getSeaLevel(), z + 64)) {
				count[(p.getX() < x ? 0 : 1) + (p.getZ() < z ? 0 : 2)] += net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.overworld().getBlockState(p).getBlock()).getPath().contains("prismarine") ? 1 : 0;
			}
			return Arrays.toString(count);
		});
		System.out.println("[Monument] " + name + ": prismarine in each quarter: " + quarters);
		System.out.println("[Monument] " + name + ": blocks above the sea: " + above);
		if (above > 0) {
			throw new AssertionError("[Monument] rises out of the sea at " + x + " " + z);
		}
		int dry = sp.getServer().computeOnServer(s -> {
			var level = s.overworld();
			var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
			int count = 0;
			for (int px = x - r * 16; px < x + r * 16; px++) {
				for (int pz = z - r * 16; pz < z + r * 16; pz++) {
					for (int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, px, pz); y < level.getSeaLevel(); y++) {
						if (level.getBlockState(pos.set(px, y, pz)).isAir()) {
							if (count++ < 10) {
								System.out.println("[Monument] air at " + pos.toShortString() + " in " + level.getBiome(pos).getRegisteredName() + " over " + level.getBlockState(pos.below()));
							}
						}
					}
				}
			}
			return count;
		});
		System.out.println("[Monument] " + name + ": holes in the sea: " + dry);
		// Shipwrecks, and caves and mineshafts that open into the sea, have some of their own. A lowered floor without water has many more.
		if (dry > 1000) {
			throw new AssertionError("[Monument] " + dry + " blocks of air in the sea around " + x + " " + z);
		}
		// Without the sea there is something to see.
		sp.getServer().runOnServer(s -> {
			var level = s.overworld();
			var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
			var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
			for (int px = x - r * 16; px < x + r * 16; px++) {
				for (int pz = z - r * 16; pz < z + r * 16; pz++) {
					for (int y = level.getSeaLevel(); y > 0; y--) {
						var block = level.getBlockState(pos.set(px, y, pz));
						if (!block.getFluidState().isEmpty() && !block.isSolidRender()) {
							level.setBlock(pos, air, 2 | 16);
						}
					}
				}
			}
		});
		context.runOnClient(client -> {
			client.options.renderDistance().set(16);
			client.options.broadcastOptions();
		});
		double[][] views = {{-80, 105, -80}, {80, 105, 80}, {-80, 105, 80}, {80, 105, -80}};
		for (int i = 0; i < views.length; i++) {
			double[] v = views[i];
			double yaw = Math.toDegrees(Math.atan2(v[0], -v[2])), pitch = Math.toDegrees(Math.atan2(v[1] - 45, Math.hypot(v[0], v[2])));
			sp.getServer().runCommand(String.format(Locale.ROOT, "tp @a %.1f %.1f %.1f %.1f %.1f", x + v[0], v[1], z + v[2], yaw, pitch));
			context.waitTicks(20);
			// All of the land has to have arrived and be drawn, or the picture shows half a monument.
			context.waitFor(client -> {
				for (int cx = (x >> 4) - r; cx <= (x >> 4) + r; cx++) {
					for (int cz = (z >> 4) - r; cz <= (z >> 4) + r; cz++) {
						if (!client.level.getChunkSource().hasChunk(cx, cz)) {
							return false;
						}
					}
				}
				return true;
			}, 20 * 120);
			context.waitTicks(200);
			context.takeScreenshot(TestScreenshotOptions.of("monument_" + name + "_" + i).withSize(1708, 960));
		}
	}
}
