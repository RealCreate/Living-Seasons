package net.livingseasons.test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Rocks in the sea: generates a stretch of ocean, checks that no grass grows under water and takes pictures of the first
 * stacks. Also checks that worlds from 1.3.1 and older keep their old rocks. LS_ROCKS=1 shows those old rocks instead, LS_SEED picks the seed.
 */
public class SeaStackTest implements FabricClientGameTest {
	private static final int CHUNKS = 28;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		WorldSettings settings = new WorldSettings();
		check(settings.rockShapes == WorldSettings.ROCK_SHAPES, "a new world does not get the newest rocks");
		boolean old = "1".equals(System.getenv("LS_ROCKS"));
		settings.boulders = 3;
		settings.villageRoads = false;
		context.runOnClient(client -> WorldSettings.pick(settings));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			var server = sp.getServer();
			server.computeOnServer(SeaStackTest::savedShapes);
			if (old) {
				WorldSettings.active().rockShapes = 1;
			}
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
					"gamerule advance_weather false", "time set 3000", "weather clear", "season set summer 3"}) {
				server.runCommand(command);
			}
			context.runOnClient(client -> client.options.renderDistance().set(2));
			int[] ocean = server.computeOnServer(SeaStackTest::ocean);
			int cx = (ocean[0] >> 4) - CHUNKS / 2, cz = (ocean[1] >> 4) - CHUNKS / 2;
			// A command may only load 256 chunks.
			for (int i = 0; i < CHUNKS; i += 14) {
				for (int j = 0; j < CHUNKS; j += 14) {
					server.runCommand("forceload add " + ((cx + i) << 4) + " " + ((cz + j) << 4) + " " + ((cx + i + 13) << 4) + " " + ((cz + j + 13) << 4));
				}
			}
			TestCompat.waitFor(context, server, s -> {
				for (int i = 0; i < CHUNKS * CHUNKS; i++) {
					if (!s.overworld().getChunkSource().hasChunk(cx + i % CHUNKS, cz + i / CHUNKS)) {
						return false;
					}
				}
				return true;
			}, 20 * 300);
			List<int[]> stacks = server.computeOnServer(s -> stacks(s.overworld(), cx << 4, cz << 4));
			int drowned = server.computeOnServer(s -> drownedGrass(s.overworld(), cx << 4, cz << 4));
			System.out.printf("[SeaStacks] %d stacks near %d %d, %d grass blocks under water%n", stacks.size(), ocean[0], ocean[1], drowned);
			check(!stacks.isEmpty(), "no rocks in the sea");
			check(old || drowned == 0, drowned + " grass blocks under water");
			if (!old) {
				net.livingseasons.worldgen.rocks.RockChecks.nothingFloats();
			}
			int n = 0;
			for (int[] at : stacks.subList(0, Math.min(6, stacks.size()))) {
				server.runCommand("tp @a " + (at[0] - 24) + " " + 78 + " " + (at[1] - 24) + " -45 22");
				context.runOnClient(client -> client.options.renderDistance().set(6));
				context.runOnClient(client -> client.options.fov().set(80));
				context.waitTicks(n == 0 ? 160 : 50);
				context.takeScreenshot(TestScreenshotOptions.of((old ? "old_" : "") + "sea_stack_" + n++).withSize(1280, 800));
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		System.out.println("[SeaStacks] all passed");
	}

	/** The world's own file names its rocks, and a file without that line means the rocks of 1.3.1 and older. */
	private static int savedShapes(MinecraftServer server) {
		Path file = server.getWorldPath(LevelResource.ROOT).resolve(WorldSettings.FILE);
		WorldSettings saved = WorldSettings.read(file);
		check(saved != null && saved.rockShapes == WorldSettings.ROCK_SHAPES, "the world did not save its rocks");
		check(WorldSettings.active().rockShapes == WorldSettings.ROCK_SHAPES, "the new world runs with old rocks");
		try {
			Path older = Files.createTempFile("livingseasons", ".json");
			Files.writeString(older, "{\"worldTop\": 511, \"boulders\": 1.0}");
			WorldSettings read = WorldSettings.read(older);
			Files.delete(older);
			check(read != null && read.rockShapes == 1, "an older world gets new rocks");
		} catch (IOException e) {
			throw new AssertionError(e);
		}
		return 0;
	}

	/** The nearest middle of a sea with stacks: ocean biomes all around, though not the frozen, warm or deep ones. */
	private static int[] ocean(MinecraftServer server) {
		var biomes = TestCompat.biomes(server.overworld());
		for (int r = 0; r < 16000; r += 160) {
			for (int k = -r; k <= r; k += 160) {
				for (int[] at : new int[][] {{k, -r}, {k, r}, {-r, k}, {r, k}}) {
					boolean inside = true;
					for (int[] d : new int[][] {{0, 0}, {170, 0}, {-170, 0}, {0, 170}, {0, -170}, {120, 120}, {-120, -120}}) {
						String biome = biomes.at((at[0] + d[0]) >> 2, 15, (at[1] + d[1]) >> 2).unwrapKey().map(b -> b.identifier().getPath()).orElse("");
						inside &= biome.equals("ocean") || biome.equals("lukewarm_ocean") || biome.equals("cold_ocean");
					}
					if (inside) {
						return at;
					}
				}
			}
		}
		throw new AssertionError("no ocean found");
	}

	/** Middles of rocks that stand at least four blocks out of the water, no two within 40 blocks. */
	private static List<int[]> stacks(ServerLevel level, int x0, int z0) {
		List<int[]> out = new ArrayList<>();
		var biomes = TestCompat.biomes(level);
		for (int x = 0; x < CHUNKS * 16; x += 3) {
			for (int z = 0; z < CHUNKS * 16; z += 3) {
				int px = x0 + x, pz = z0 + z;
				if (level.getHeight(Heightmap.Types.OCEAN_FLOOR, px, pz) >= level.getSeaLevel() + 4
						&& biomes.at(px >> 2, 15, pz >> 2).unwrapKey().map(b -> b.identifier().getPath().contains("ocean")).orElse(false)
						&& out.stream().noneMatch(o -> Math.abs(o[0] - px) + Math.abs(o[1] - pz) < 40)) {
					out.add(new int[] {px + 3, pz});
				}
			}
		}
		return out;
	}

	private static int drownedGrass(ServerLevel level, int x0, int z0) {
		int count = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = x0; x < x0 + CHUNKS * 16; x++) {
			for (int z = z0; z < z0 + CHUNKS * 16; z++) {
				int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
				if (floor <= level.getSeaLevel() && level.getBlockState(p.set(x, floor - 1, z)).is(Blocks.GRASS_BLOCK)
						&& !level.getFluidState(p.set(x, floor, z)).isEmpty()) {
					count++;
				}
			}
		}
		return count;
	}

	private static void check(boolean ok, String problem) {
		if (!ok) {
			throw new AssertionError(problem);
		}
	}
}
