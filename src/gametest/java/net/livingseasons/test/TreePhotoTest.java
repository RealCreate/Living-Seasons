package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.worldgen.trees.TreePlacer;
import net.livingseasons.worldgen.trees.TreeSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

/**
 * Grows three trees in open country and photographs them. LS_TREE names the kind, or several with commas, LS_BIOME where it stands, LS_SEED the
 * world, LS_SEASON the season. Runs only when LS_ONLY names it.
 */
public class TreePhotoTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"TreePhotoTest".equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String[] trees = env("LS_TREE", "cloud_tree").split(",");
		String biome = env("LS_BIOME", "plains");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(env("LS_SEED", "4242"))).create()) {
			var server = sp.getServer();
			context.runOnClient(client -> client.gui.hud.toggle());
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamemode spectator @a");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("time set 4000");
			server.runCommand("weather clear");
			server.runCommand("season set " + env("LS_SEASON", "spring 4"));
			int[] at = server.computeOnServer(s -> WorldgenVisualTest.landscape(s, biome, 0, 0));
			int x = at[0], z = at[2];
			// Load the land first, then grow the trees in it.
			server.runCommand("tp @a " + x + " " + (at[1] + 30) + " " + z);
			server.runCommand("forceload add " + (x - 64) + " " + (z - 64) + " " + (x + 64) + " " + (z + 64));
			TestCompat.waitFor(context, server, s -> {
				for (int i = -4; i <= 4; i++) {
					for (int j = -4; j <= 4; j++) {
						if (!s.overworld().getChunkSource().hasChunk((x >> 4) + i, (z >> 4) + j)) {
							return false;
						}
					}
				}
				return true;
			}, 20 * 120);
			int ground = server.computeOnServer(s -> grow(s, trees, x, z));
			WorldgenVisualTest.look(context, sp, x + 6, ground + 25, z - 56, 5, 0, trees[0] + "_far", 9);
			WorldgenVisualTest.look(context, sp, x - 14, ground + 3, z - 20, -35, -32, trees[0] + "_below", 6);
			WorldgenVisualTest.look(context, sp, x + 38, ground + 48, z - 38, 45, 30, trees[0] + "_above", 8);
		}
	}

	private static String env(String name, String fallback) {
		String value = System.getenv(name);
		return value == null ? fallback : value;
	}

	/** One tree in the middle and two behind it. Gives the ground height under the first. */
	private static int grow(MinecraftServer server, String[] trees, int x, int z) {
		var level = server.overworld();
		int first = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		int n = 0;
		for (int[] spot : new int[][] {{0, 0}, {-44, 34}, {40, 46}}) {
			String tree = trees[n++ % trees.length];
			var config = new TreePlacer.Config(List.of(new TreePlacer.Choice(TreeSpecies.get(tree), 1)), 0, 0, false, 0, List.of());
			boolean grown = false;
			for (int i = 0; i < 60 && !grown; i++) {
				int sx = x + spot[0] + i % 8, sz = z + spot[1] + i / 8;
				int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, sx, sz);
				while (level.getBlockState(new BlockPos(sx, y - 1, sz)).is(BlockTags.LOGS)) {
					y--;
				}
				grown = TreePlacer.place(level, RandomSource.create(sx * 31L + sz), new BlockPos(sx, y, sz), config);
				if (grown && n == 1) {
					first = y;
				}
			}
			System.out.println("[Tree] " + tree + (grown ? " grew" : " found no room") + " near " + (x + spot[0]) + " " + (z + spot[1]));
		}
		return first;
	}
}
