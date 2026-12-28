package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.carving.FireOpal;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the volcanoes of a new world, draws their shape as a map, and photographs one: from far away, from above, at the crater
 * and at the foot. LS_VOLCANO picks which one by number, LS_SEED the seed, LS_VIEW=none only draws the maps. Then opens
 * the world again, where the volcano must be the same. Runs only when LS_ONLY names it.
 */
public class VolcanoTest implements FabricClientGameTest {
	private static final int STEP = 96, HALF = 9000;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"VolcanoTest".equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String seed = System.getenv("LS_SEED"), pick = System.getenv("LS_VOLCANO"), view = System.getenv("LS_VIEW");
		TestWorldSave save;
		int[] at;
		List<Integer> before;
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false)
				.adjustSettings(s -> s.setSeed(seed == null ? "4242" : seed)).create()) {
			var server = sp.getServer();
			List<int[]> all = server.computeOnServer(s -> find(s, "none".equals(view) ? 6 : 0));
			if (all.isEmpty()) {
				throw new AssertionError("no volcano within " + HALF + " blocks");
			}
			at = all.get(pick == null ? 0 : Integer.parseInt(pick));
			save = sp.getWorldSave();
			before = server.computeOnServer(s -> heights(s, at));
			if ("none".equals(view)) {
				return;
			}
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamemode spectator @a");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("season set summer 3");
			context.runOnClient(client -> client.options.vignette().set(false));
			int x = at[0], z = at[1], rim = at[2], foot = at[3];
			look(context, sp, view, x, rim + 95, z - 75, 0, 58, 8, "crater");
			// From the side where the lava leaves the crater.
			double side = Math.toRadians(server.computeOnServer(s -> lowSide(s, x, z)) + 32);
			look(context, sp, view, x + (int) (Math.cos(side) * 400), foot + 120, z + (int) (Math.sin(side) * 400), (float) Math.toDegrees(side) + 90, 7, 26, "from_far");
			look(context, sp, view, x - 250, rim + 150, z - 250, -45, 38, 24, "from_above");
			int ground = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.WORLD_SURFACE, x - 215, z - 150));
			look(context, sp, view, x - 215, ground + 6, z - 150, -55, -8, 14, "slope");
			int[] blocks = server.computeOnServer(s -> lava(s, x, z));
			System.out.printf("[Volcano] %d lava blocks in the crater, %d of them could run out%n", blocks[0], blocks[1]);
			List<BlockPos> opals = server.computeOnServer(s -> opals(s, x, z, rim));
			System.out.println("[Volcano] fire opals at " + opals);
			if (opals.size() < 4 || opals.size() > 6) {
				throw new AssertionError("a crater must hold four to six fire opals, all under lava: " + opals);
			}
			if (view == null) {
				BlockPos opal = opals.getFirst();
				server.runCommand("fill " + (opal.getX() - 9) + " " + (opal.getY() - 4) + " " + (opal.getZ() - 9) + " " + (opal.getX() + 9) + " " + (opal.getY() + 16) + " " + (opal.getZ() + 9) + " air replace lava");
				look(context, sp, view, opal.getX(), opal.getY() + 3, opal.getZ() - 5, 0, 40, 6, "opal");
			}
		}
		try (TestSingleplayerContext sp = save.open()) {
			if (!before.equals(sp.getServer().computeOnServer(s -> heights(s, at)))) {
				throw new AssertionError("the volcano changed when the world was opened again");
			}
			System.out.println("[Volcano] the same after opening the world again");
		}
	}

	/** Fire opals in the crater that lava covers. */
	private static List<BlockPos> opals(MinecraftServer server, int x, int z, int rim) {
		List<BlockPos> out = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(x - 60, rim - 70, z - 60, x + 60, rim + 5, z + 60)) {
			if (server.overworld().getBlockState(p).is(FireOpal.ORE) && server.overworld().getBlockState(p.above()).is(Blocks.LAVA)) {
				out.add(p.immutable());
			}
		}
		return out;
	}

	/** Ground heights on a grid over the volcano, straight from the terrain functions. */
	private static List<Integer> heights(MinecraftServer server, int[] at) {
		var level = server.overworld();
		List<Integer> out = new ArrayList<>();
		for (int x = -300; x <= 300; x += 40) {
			for (int z = -300; z <= 300; z += 40) {
				out.add(level.getChunkSource().getGenerator().getFirstFreeHeight(at[0] + x, at[1] + z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState()));
			}
		}
		return out;
	}

	/** x, z, rim and foot height of every volcano, nearest first; also draws the first few. */
	private static List<int[]> find(MinecraftServer server, int maps) {
		var level = server.overworld();
		var biomes = TestCompat.biomes(level);
		var generator = level.getChunkSource().getGenerator();
		var random = level.getChunkSource().randomState();
		List<int[]> cones = new ArrayList<>();
		for (int x = -HALF; x <= HALF; x += STEP) {
			for (int z = -HALF; z <= HALF; z += STEP) {
				if (!volcano(biomes, x, z)) {
					continue;
				}
				int px = x, pz = z;
				int[] cone = cones.stream().filter(c -> Math.hypot(c[0] / c[2] - px, c[1] / c[2] - pz) < 700).findFirst().orElse(null);
				if (cone == null) {
					cones.add(new int[] {x, z, 1});
				} else {
					cone[0] += x;
					cone[1] += z;
					cone[2]++;
				}
			}
		}
		cones.replaceAll(c -> new int[] {c[0] / c[2], c[1] / c[2]});
		cones.sort((a, b) -> Double.compare(Math.hypot(a[0], a[1]), Math.hypot(b[0], b[1])));
		List<int[]> out = new ArrayList<>();
		File folder = new File("screenshots");
		folder.mkdirs();
		for (int[] c : cones) {
			int size = 200, step = 5, rim = 0, foot = 999;
			int fine = out.size() < maps ? step : 80;
			BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
			int[][] h = new int[size][size];
			for (int i = 0; i < size; i += fine / step) {
				for (int j = 0; j < size; j += fine / step) {
					h[i][j] = generator.getFirstFreeHeight(c[0] + (i - size / 2) * step, c[1] + (j - size / 2) * step, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
					if (Math.hypot(i - size / 2, j - size / 2) < 60) {
						rim = Math.max(rim, h[i][j]);
						foot = Math.min(foot, Math.max(63, h[i][j]));
					}
				}
			}
			System.out.printf("[Volcano] %d at %d %d, rim about %d, foot %d, %s%n", out.size(), c[0], c[1], rim, foot,
					biomes.at((c[0] + 480) >> 2, 125, c[1] >> 2).unwrapKey().map(k -> k.identifier().toString()).orElse("?"));
			if (fine == step) {
				for (int i = 1; i < size; i++) {
					for (int j = 1; j < size; j++) {
						double light = Math.clamp(0.62 + (h[i][j] - h[i - 1][j] + h[i][j] - h[i][j - 1]) * 0.045, 0.15, 1);
						boolean cone = volcano(biomes, c[0] + (i - size / 2) * step, c[1] + (j - size / 2) * step);
						int base = h[i][j] < 63 ? 0x3060c0 : cone ? 0xd08060 : 0x90b070;
						image.setRGB(i, j, (int) ((base >> 16) * light) << 16 | (int) ((base >> 8 & 255) * light) << 8 | (int) ((base & 255) * light));
					}
				}
				try {
					ImageIO.write(image, "png", new File(folder, "volcano_" + out.size() + ".png"));
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
			}
			out.add(new int[] {c[0], c[1], rim, foot});
		}
		return out;
	}

	/** The direction, in degrees from east to south, in which the rim is lowest. */
	private static int lowSide(MinecraftServer server, int x, int z) {
		var level = server.overworld();
		int best = 0, lowest = Integer.MAX_VALUE;
		for (int a = 0; a < 360; a += 15) {
			int h = 0;
			for (int r = 36; r <= 60; r += 4) {
				h = Math.max(h, level.getChunkSource().getGenerator().getFirstFreeHeight(x + (int) (Math.cos(Math.toRadians(a)) * r), z + (int) (Math.sin(Math.toRadians(a)) * r),
						Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState()));
			}
			if (h < lowest) {
				lowest = h;
				best = a;
			}
		}
		return best;
	}

	private static boolean volcano(TestCompat.Biomes biomes, int x, int z) {
		return biomes.at(x >> 2, 125, z >> 2).unwrapKey().map(k -> k.identifier().toString().equals("livingseasons:volcano")).orElse(false);
	}

	private static void look(ClientGameTestContext context, TestSingleplayerContext sp, String view, int x, int y, int z, float yaw, float pitch, int distance, String name) {
		if (view == null || name.matches(view)) {
			WorldgenVisualTest.look(context, sp, x, y, z, yaw, pitch, name, distance);
		}
	}

	/** Lava in the crater lake, and how much of it has air beside or under it. */
	private static int[] lava(MinecraftServer server, int x, int z) {
		var level = server.overworld();
		int count = 0, loose = 0;
		for (int i = -45; i <= 45; i++) {
			for (int j = -45; j <= 45; j++) {
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x + i, z + j) - 1;
				for (int y = top; y > top - 30; y--) {
					BlockPos p = new BlockPos(x + i, y, z + j);
					if (!level.getBlockState(p).is(Blocks.LAVA)) {
						break;
					}
					count++;
					if (level.getBlockState(p.below()).isAir() || level.getBlockState(p.north()).isAir() || level.getBlockState(p.south()).isAir()
							|| level.getBlockState(p.east()).isAir() || level.getBlockState(p.west()).isAir()) {
						loose++;
					}
				}
			}
		}
		return new int[] {count, loose};
	}
}
