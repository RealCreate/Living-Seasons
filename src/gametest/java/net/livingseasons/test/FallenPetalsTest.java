package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Cherry trees in new worlds stand in a ring of pink petals that thins out with the distance from the trunk. Worlds made
 * with 1.4.1 or older do not get them. LS_SEED picks the seed, LS_BIOMES the biomes to look at.
 */
public class FallenPetalsTest implements FabricClientGameTest {
	/** Chunks looked at on each side of the middle. */
	private static final int CHUNKS = 7;
	private static final int FAR = 24;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242"), only = System.getenv().getOrDefault("LS_BIOMES", "lavender_fields,sakura_valley");
		context.runOnClient(client -> WorldSettings.pick(new WorldSettings()));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			var server = sp.getServer();
			server.computeOnServer(FallenPetalsTest::savedSetting);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
					"gamerule advance_weather false", "time set 5000", "weather clear", "season set spring 5"}) {
				server.runCommand(command);
			}
			for (String biome : only.split(",")) {
				context.runOnClient(client -> client.options.renderDistance().set(2));
				int[] at = server.computeOnServer(s -> WorldgenVisualTest.landscape(s, biome, 0, 0));
				check(at != null, "no " + biome + " found");
				int cx = at[0] >> 4, cz = at[2] >> 4;
				server.runCommand("forceload remove all");
				server.runCommand("forceload add " + ((cx - CHUNKS) << 4) + " " + ((cz - CHUNKS) << 4) + " " + ((cx + CHUNKS) << 4) + " " + ((cz + CHUNKS) << 4));
				TestCompat.waitFor(context, server, s -> {
					for (int i = -CHUNKS; i <= CHUNKS; i++) {
						for (int j = -CHUNKS; j <= CHUNKS; j++) {
							if (!s.overworld().getChunkSource().hasChunk(cx + i, cz + j)) {
								return false;
							}
						}
					}
					return true;
				}, 20 * 300);
				int[] tree = server.computeOnServer(s -> measure(s.overworld(), cx << 4, cz << 4, biome));
				server.runCommand("tp @a " + (tree[0] - 13) + " " + (tree[1] + 12) + " " + (tree[2] - 13) + " -45 35");
				context.runOnClient(client -> client.options.renderDistance().set(6));
				context.waitTicks(120);
				context.takeScreenshot(TestScreenshotOptions.of("petals_" + biome).withSize(1708, 960));
				server.runCommand("tp @a " + (tree[0] - 8) + " " + (tree[1] + 5) + " " + (tree[2] - 8) + " -45 22");
				context.waitTicks(50);
				context.takeScreenshot(TestScreenshotOptions.of("petals_near_" + biome).withSize(1708, 960));
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		System.out.println("[FallenPetals] all passed");
	}

	/** Counts petals by their distance from the nearest cherry trunk. Returns the trunk with the most petals around it. */
	private static int[] measure(ServerLevel level, int x0, int z0, String biome) {
		int half = (CHUNKS - 2) * 16;
		List<int[]> trunks = new ArrayList<>(), petals = new ArrayList<>();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int[] ground = new int[FAR + 1], amount = new int[FAR + 1], found = new int[FAR + 1];
		int homeless = 0;
		List<BlockPos> grass = new ArrayList<>();
		for (int x = x0 - half; x < x0 + half; x++) {
			for (int z = z0 - half; z < z0 + half; z++) {
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				// Down through limbs and leaves to the ground.
				while (y > level.getMinY() && !level.getBlockState(p.set(x, y - 1, z)).is(BlockTags.DIRT) && !level.getBlockState(p).is(BlockTags.GRASS_BLOCKS)
						&& !level.getBlockState(p).is(BlockTags.BASE_STONE_OVERWORLD)) {
					y--;
				}
				var at = level.getBlockState(p.set(x, y, z));
				if ((at.is(Blocks.CHERRY_LOG) || at.is(Blocks.CHERRY_WOOD))) {
					trunks.add(new int[] {x, y, z, 0});
				} else if (at.is(Blocks.PINK_PETALS)) {
					petals.add(new int[] {x, y, z, at.getValue(FlowerBedBlock.AMOUNT)});
					if (!at.canSurvive(level, p)) {
						homeless++;
						System.out.println("[FallenPetals] petals at " + x + " " + y + " " + z + " on " + level.getBlockState(p.below()));
					}
				} else if (level.getBlockState(p.set(x, y - 1, z)).is(BlockTags.GRASS_BLOCKS)) {
					grass.add(new BlockPos(x, y, z));
				}
			}
		}
		check(!trunks.isEmpty(), "no cherry trees in " + biome);
		for (int[] petal : petals) {
			int[] near = nearest(trunks, petal[0], petal[2]);
			near[3]++;
			int d = distance(near, petal[0], petal[2]);
			found[d]++;
			ground[d]++;
			amount[d] += petal[3];
		}
		for (BlockPos g : grass) {
			ground[distance(nearest(trunks, g.getX(), g.getZ()), g.getX(), g.getZ())]++;
		}
		StringBuilder line = new StringBuilder();
		for (int d = 1; d < FAR; d += 2) {
			int g = ground[d] + ground[d + 1], f = found[d] + found[d + 1];
			line.append(String.format(" %d:%d%%(%.1f)", d, g == 0 ? 0 : 100 * f / g, f == 0 ? 0 : (double) (amount[d] + amount[d + 1]) / f));
		}
		System.out.println("[FallenPetals] " + biome + " share of grass with petals by distance (petals each):" + line);
		check(homeless == 0, homeless + " petals without ground in " + biome);
		double near = share(found, ground, 1, 3), middle = share(found, ground, 5, 7), far = share(found, ground, 14, FAR - 1);
		check(near > 0.4, "too few petals at the trunks in " + biome + ": " + near);
		check(near > middle && middle > far, "petals do not thin out in " + biome + ": " + near + ", " + middle + ", " + far);
		int[] best = trunks.getFirst();
		for (int[] t : trunks) {
			if (t[3] > best[3]) {
				best = t;
			}
		}
		System.out.println("[FallenPetals] " + biome + " best tree at " + best[0] + " " + best[1] + " " + best[2]);
		return best;
	}

	private static double share(int[] found, int[] ground, int from, int to) {
		int f = 0, g = 0;
		for (int d = from; d <= to; d++) {
			f += found[d];
			g += ground[d];
		}
		return g == 0 ? 0 : (double) f / g;
	}

	private static int[] nearest(List<int[]> trunks, int x, int z) {
		int[] best = trunks.getFirst();
		long least = Long.MAX_VALUE;
		for (int[] t : trunks) {
			long dx = t[0] - x, dz = t[2] - z, d = dx * dx + dz * dz;
			if (d < least) {
				least = d;
				best = t;
			}
		}
		return best;
	}

	private static int distance(int[] trunk, int x, int z) {
		return Math.min(FAR, (int) Math.round(Math.hypot(trunk[0] - x, trunk[2] - z)));
	}

	/** A new world saves that it has petals, and a file without that line means a world from before them. */
	private static int savedSetting(MinecraftServer server) {
		WorldSettings saved = WorldSettings.read(server.getWorldPath(LevelResource.ROOT).resolve(WorldSettings.FILE));
		check(saved != null && saved.fallenPetals && WorldSettings.active().fallenPetals, "a new world has no petals");
		try {
			Path older = Files.createTempFile("livingseasons", ".json");
			Files.writeString(older, "{\"worldTop\": 511, \"rockShapes\": 2}");
			WorldSettings read = WorldSettings.read(older);
			Files.delete(older);
			check(read != null && !read.fallenPetals, "an older world gets petals");
		} catch (IOException e) {
			throw new AssertionError(e);
		}
		return 0;
	}

	private static void check(boolean ok, String problem) {
		if (!ok) {
			throw new AssertionError(problem);
		}
	}
}
