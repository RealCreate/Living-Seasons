package net.livingseasons.test;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Surveys Living Worlds terrain: draws a height and biome map, finds a river cutting through
 * mountains and the highest peak, takes screenshots there, and times chunk generation.
 */
public class WorldgenVisualTest implements FabricClientGameTest {
	private static final String SEED = "4242";
	private static final int SIZE = 320;
	private static final int STEP = 32;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed(SEED))
			.create()) {
			var server = sp.getServer();
			server.runCommand("gamemode spectator @a");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("season set summer 3");

			int[] spots = server.computeOnServer(s -> {
				try {
					return survey(s);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			int rx = spots[0], rz = spots[1], ry = spots[2], px = spots[3], pz = spots[4], py = spots[5];

			// A river valley between mountains, seen from above the water, looking along it.
			look(context, sp, rx, ry + 40, rz, spots[6], 25, "river_through_mountains");
			look(context, sp, rx, ry + 6, rz, spots[6], 5, "river_level");
			// The highest peak, from a distance.
			look(context, sp, px - 40, py - 25, pz - 40, -45, -15, "highest_peak");
			look(context, sp, px, py + 40, pz, 0, 60, "peak_top");

			// Tree line-ups on a grass platform: three or four trees per screenshot, seen from 45 blocks away.
			String[][] rows = {
				{"douglas_fir", "alpine_spruce", "subalpine_fir"},
				{"lodgepole_pine", "ponderosa_pine", "paper_birch", "aspen"},
				{"maple", "red_maple", "cottonwood"},
				{"valley_oak", "mesquite", "canyon_acacia"}};
			for (int row = 0; row < rows.length; row++) {
				int bx = px + 300 + row * 200, by = 325, bz = pz;
				int span = 16 * rows[row].length;
				server.runCommand("forceload add " + (bx - 16) + " " + (bz - 60) + " " + (bx + span + 16) + " " + (bz + 16));
				context.waitTicks(40);
				server.runCommand("fill " + (bx - 8) + " " + (by + 1) + " " + (bz - 50) + " " + (bx + span) + " " + (by + 57) + " " + (bz + 10) + " air");
				server.runCommand("fill " + (bx - 8) + " " + by + " " + (bz - 50) + " " + (bx + span) + " " + by + " " + (bz + 10) + " grass_block");
				for (int t = 0; t < rows[row].length; t++) {
					server.runCommand("place feature livingseasons:" + rows[row][t] + " " + (bx + t * 16) + " " + (by + 1) + " " + bz);
				}
				look(context, sp, bx + 8 * (rows[row].length - 1), by + 12, bz - 45, 0, -8, "trees_" + String.join("_", rows[row]));
			}

			// Time how long 15x15 new chunks take to generate.
			int cx = (px >> 4) + 200, cz = (pz >> 4) + 200;
			long start = System.nanoTime();
			server.runCommand("forceload add " + (cx << 4) + " " + (cz << 4) + " " + ((cx + 14) << 4) + " " + ((cz + 14) << 4));
			server.waitFor(s -> s.overworld().getChunkSource().hasChunk(cx + 14, cz + 14) && s.overworld().getChunkSource().hasChunk(cx, cz), 20 * 300);
			System.out.printf("[LivingWorlds] 225 chunks generated in %.1f s%n", (System.nanoTime() - start) / 1e9);

			for (String cave : new String[] {"fungal_caves", "frost_caves", "underground_jungle"}) {
				server.runCommand("effect give @a night_vision infinite 0 true");
				int[] at = server.computeOnServer(s -> locate(s, cave, px, pz));
				if (at != null) {
					server.runCommand("forceload add " + at[0] + " " + at[2]);
					server.runCommand("tp @a " + at[0] + " " + at[1] + " " + at[2]);
					context.waitTicks(100);
					int[] air = server.computeOnServer(s -> openAir(s, at[0], at[1], at[2]));
					if (air != null) {
						look(context, sp, air[0], air[1], air[2], 30, 15, cave);
					}
				}
			}
		}
	}

	private static void look(ClientGameTestContext context, TestSingleplayerContext sp, int x, int y, int z, float yaw, float pitch, String name) {
		sp.getServer().runCommand("tp @a " + x + " " + y + " " + z + " " + yaw + " " + pitch);
		context.waitTicks(100);
		sp.getConnection().waitForChunksRender();
		context.waitTicks(60);
		context.takeScreenshot(name);
	}

	/** A spot in an open cave near a position: air with three more air blocks above and solid floor. */
	private static int[] openAir(MinecraftServer server, int x, int y, int z) {
		ServerLevel level = server.overworld();
		for (int r = 0; r < 24; r += 2) {
			for (int dx = -r; dx <= r; dx += 2) {
				for (int dz = -r; dz <= r; dz += 2) {
					for (int dy = -16; dy <= 16; dy++) {
						var pos = new net.minecraft.core.BlockPos(x + dx, y + dy, z + dz);
						if (level.getBlockState(pos.below()).isSolid() && level.getBlockState(pos).isAir()
								&& level.getBlockState(pos.above()).isAir() && level.getBlockState(pos.above(2)).isAir()
								&& level.getBlockState(pos.above(3)).isAir()) {
							return new int[] {pos.getX(), pos.getY() + 1, pos.getZ()};
						}
					}
				}
			}
		}
		System.out.println("[LivingWorlds] no open cave air near " + x + " " + y + " " + z);
		return null;
	}

	private static int[] locate(MinecraftServer server, String cave, int x, int z) {
		ServerLevel level = server.overworld();
		var gen = level.getChunkSource().getGenerator();
		var resolver = gen.getBiomeSource().createUncachedResolver(level.getChunkSource().randomState());
		for (int r = 0; r < 2000; r += 24) {
			for (int dx = -r; dx <= r; dx += 24) {
				for (int dz : new int[] {-r, r}) {
					for (int y = -40; y < 40; y += 8) {
						Holder<Biome> b = resolver.getNoiseBiome((x + dx) >> 2, y >> 2, (z + dz) >> 2);
						if (b.unwrapKey().map(k -> k.identifier().getPath().equals(cave)).orElse(false)) {
							return new int[] {x + dx, y, z + dz};
						}
					}
				}
			}
		}
		System.out.println("[LivingWorlds] no " + cave + " found");
		return null;
	}

	private static int[] survey(MinecraftServer server) throws Exception {
		ServerLevel level = server.overworld();
		var chunks = level.getChunkSource();
		var gen = chunks.getGenerator();
		var random = chunks.randomState();
		int sea = gen.getSeaLevel();
		var resolver = gen.getBiomeSource().createUncachedResolver(random);
		int half = SIZE * STEP / 2;
		int[][] h = new int[SIZE][SIZE];
		String[][] biome = new String[SIZE][SIZE];
		float[][] temp = new float[SIZE][SIZE];
		Map<String, Integer> counts = new HashMap<>();
		int maxH = -999, px = 0, pz = 0;
		for (int i = 0; i < SIZE; i++) {
			for (int j = 0; j < SIZE; j++) {
				int x = i * STEP - half, z = j * STEP - half;
				int y = gen.getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
				h[i][j] = y;
				Holder<Biome> holder = resolver.getNoiseBiome(x >> 2, Math.max(y, sea) >> 2, z >> 2);
				temp[i][j] = holder.value().getBaseTemperature();
				String b = holder.unwrapKey().map(k -> k.identifier().toString()).orElse("?");
				biome[i][j] = b;
				counts.merge(b, 1, Integer::sum);
				if (y > maxH) {
					maxH = y;
					px = x;
					pz = z;
				}
			}
		}
		// Best mountain river: a river cell with the tallest land within 10 cells on both sides.
		int best = -1, rx = 0, rz = 0, ry = sea, yaw = 0;
		for (int i = 4; i < SIZE - 4; i++) {
			for (int j = 4; j < SIZE - 4; j++) {
				if (!biome[i][j].endsWith("river")) {
					continue;
				}
				int a = Math.min(h[i - 4][j], h[i + 4][j]);
				int b = Math.min(h[i][j - 4], h[i][j + 4]);
				int score = Math.max(a, b);
				if (score > best) {
					best = score;
					rx = i * STEP - half;
					rz = j * STEP - half;
					ry = Math.max(h[i][j], sea);
					// Look along the river: across the axis whose banks are high.
					yaw = a > b ? 0 : 90;
				}
			}
		}
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < SIZE; i++) {
			for (int j = 0; j < SIZE; j++) {
				img.setRGB(i, j, color(biome[i][j], h[i][j], sea));
			}
		}
		// Climate map: blue = cold, green = temperate, red = hot; water dark.
		BufferedImage climate = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < SIZE; i++) {
			for (int j = 0; j < SIZE; j++) {
				float t = Math.max(0f, Math.min(1f, (temp[i][j] + 0.5f) / 2.5f));
				int r = (int) (255 * Math.max(0f, t * 2 - 1)), b = (int) (255 * Math.max(0f, 1 - t * 2)), g = 255 - r - b;
				boolean water = h[i][j] < sea - 1 || biome[i][j].contains("river");
				climate.setRGB(i, j, water ? 0x101830 : (r << 16) | (Math.max(0, g) << 8) | b);
			}
		}
		File out = new File("screenshots");
		out.mkdirs();
		ImageIO.write(img, "png", new File(out, "worldgen_map.png"));
		ImageIO.write(climate, "png", new File(out, "climate_map.png"));
		System.out.println("[LivingWorlds] highest point " + maxH + " at " + px + " " + pz);
		System.out.println("[LivingWorlds] best mountain river at " + rx + " " + rz + " banks " + best);
		counts.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue())
				.forEach(e -> System.out.println("[LivingWorlds] biome " + e.getKey() + " " + e.getValue()));
		return new int[] {rx, rz, ry, px, pz, maxH, yaw};
	}

	private static int color(String biome, int y, int sea) {
		int base;
		if (y < sea - 1 || biome.contains("river")) {
			base = biome.contains("river") ? 0x3070ff : 0x203890;
		} else if (biome.startsWith("livingseasons:")) {
			base = 0xff9020;
		} else if (biome.contains("peaks") || biome.contains("slopes") || biome.contains("glacier")) {
			base = 0xe0e0e8;
		} else if (biome.contains("desert") || biome.contains("badlands") || biome.contains("beach")) {
			base = 0xd8c070;
		} else if (biome.contains("snow") || biome.contains("frozen") || biome.contains("ice")) {
			base = 0xf0f8ff;
		} else {
			base = 0x50a040;
		}
		float shade = Math.max(0.35f, Math.min(1.2f, 0.45f + (y - sea) / 300f));
		int r = Math.min(255, (int) (((base >> 16) & 255) * shade));
		int g = Math.min(255, (int) (((base >> 8) & 255) * shade));
		int b = Math.min(255, (int) ((base & 255) * shade));
		return (r << 16) | (g << 8) | b;
	}
}
