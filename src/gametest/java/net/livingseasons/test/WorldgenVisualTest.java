package net.livingseasons.test;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Surveys Living Worlds terrain: draws a height and biome map, finds a river cutting through
 * mountains and the highest peak, takes screenshots there, and times chunk generation (only that with LS_SPEED=1).
 * LS_TOP=1023 does it all under another build limit, LS_PLENTY=2 with the blocks of Biomes O' Plenty but not its biomes.
 */
public class WorldgenVisualTest implements FabricClientGameTest {
	private static final String SEED = "4242";
	private static final int SIZE = 192;
	private static final int STEP = 80;
	/** How far the pictures see, in chunks. */
	private static int distance = 7;
	private static final String[] LANDSCAPES = {"elder_grove", "redwood_forest", "kapok_jungle", "sakura_valley", "willow_marsh",
		"beech_forest", "maple_woods", "larch_forest", "old_growth_birch_forest", "frost_fir_forest", "baobab_savanna", "stone_pine_hills",
		"karst_jungle", "red_canyons", "painted_dunes", "frozen_spires", "heather_moor", "palm_beach", "pale_garden", "mangrove_swamp"};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String top = System.getenv("LS_TOP"), plenty = System.getenv("LS_PLENTY");
		if (top != null || plenty != null) {
			WorldSettings settings = new WorldSettings();
			if (top != null) {
				settings.worldTop = WorldSettings.nearestTop(Integer.parseInt(top));
			}
			if (plenty != null) {
				settings.biomesOPlenty = Integer.parseInt(plenty);
			}
			context.runOnClient(client -> WorldSettings.pick(settings));
		}
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed(SEED))
			.create()) {
			var server = sp.getServer();
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamemode spectator @a");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			context.runOnClient(client -> client.options.vignette().set(false));
			String season = System.getenv("LS_SEASON");
			server.runCommand("season set " + (season == null ? "summer 3" : season));

			System.out.println("[LivingWorlds] biomes of Biomes O' Plenty in this world: " + server.computeOnServer(s -> s.overworld().getChunkSource()
					.getGenerator().getBiomeSource().possibleBiomes().stream().filter(b -> b.unwrapKey().orElseThrow().identifier().getNamespace().equals("biomesoplenty")).count()));
			// LS_BIOMES=elder_grove,desert only looks at those, LS_SEASON="fall 5" picks the season, LS_TIME=18000 the time.
			String only = System.getenv("LS_BIOMES");
			if (only != null) {
				landscapes(context, sp, only.split(","), 0, 0);
				return;
			}

			// Time how long 15x15 new chunks take to generate.
			int cx = 1000, cz = 1000;
			long start = System.nanoTime();
			server.runCommand("forceload add " + (cx << 4) + " " + (cz << 4) + " " + ((cx + 14) << 4) + " " + ((cz + 14) << 4));
			TestCompat.waitFor(context, server, s -> s.overworld().getChunkSource().hasChunk(cx + 14, cz + 14) && s.overworld().getChunkSource().hasChunk(cx, cz), 20 * 300);
			System.out.printf("[LivingWorlds] 225 chunks generated in %.1f s%n", (System.nanoTime() - start) / 1e9);
			if (System.getenv("LS_SPEED") != null) {
				return;
			}

			int[] spots = server.computeOnServer(s -> {
				try {
					return survey(s);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			int rx = spots[0], rz = spots[1], ry = spots[2], px = spots[3], pz = spots[4], py = spots[5];

			// A river valley between mountains, seen from above the water, looking along it.
			distance = 13;
			look(context, sp, rx, ry + 70, rz, spots[6], 15, "river_through_mountains");
			look(context, sp, rx, ry + 8, rz, spots[6], 0, "river_level");
			// The highest peak, from a distance.
			look(context, sp, px - 170, py - 30, pz - 170, -45, 8, "highest_peak");
			look(context, sp, px - 60, py + 30, pz - 60, -45, 30, "peak_top");
			distance = 7;

			landscapes(context, sp, LANDSCAPES, px, pz);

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

	/** One look into each forest and landscape, from above and from inside. */
	private static void landscapes(ClientGameTestContext context, TestSingleplayerContext sp, String[] biomes, int px, int pz) {
		var server = sp.getServer();
		context.runOnClient(client -> client.gui.hud.toggle());
		String time = System.getenv("LS_TIME");
		if (time != null) {
			server.runCommand("time set " + time);
		}
		for (String biome : biomes) {
			int[] at = server.computeOnServer(s -> landscape(s, biome, px, pz));
			if (at != null) {
				System.out.println("[LivingWorlds] " + biome + " at " + at[0] + " " + at[1] + " " + at[2]);
				look(context, sp, at[0], at[1] + 62, at[2] - 40, at[3], 25, "above_" + biome);
				int[] clear = server.computeOnServer(s -> clearing(s, at[0], at[2] - 12));
				look(context, sp, clear[0], clear[1] + 2, clear[2], at[3], 0, "inside_" + biome);
			}
		}
	}

	/** A spot to stand near x, z with nothing right in front of the eyes, looking south: x, ground, z. */
	private static int[] clearing(MinecraftServer server, int x, int z) {
		ServerLevel level = server.overworld();
		for (int i = 0; i < 400; i++) {
			int px = x + i % 20 * 2 - 20, pz = z + i / 20 * 2 - 20;
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
			boolean clear = true;
			for (int d = 0; d < 9 && clear; d++) {
				clear = level.getBlockState(new net.minecraft.core.BlockPos(px, y + 2, pz + d)).isAir() && level.getBlockState(new net.minecraft.core.BlockPos(px, y + 3, pz + d)).isAir();
			}
			if (clear) {
				return new int[] {px, y, pz};
			}
		}
		return new int[] {x, level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), z};
	}

	/**
	 * Takes a picture. Every tick of a client test also draws a frame, which is slow without a graphics card, so the land is made
	 * first while the client sees next to nothing, and only then drawn.
	 */
	static void look(ClientGameTestContext context, TestSingleplayerContext sp, int x, int y, int z, float yaw, float pitch, String name, int chunks) {
		distance = chunks;
		look(context, sp, x, y, z, yaw, pitch, name);
	}

	private static void look(ClientGameTestContext context, TestSingleplayerContext sp, int x, int y, int z, float yaw, float pitch, String name) {
		var server = sp.getServer();
		see(context, 2);
		context.waitTicks(2);
		int cx = x >> 4, cz = z >> 4, r = distance;
		server.runCommand("forceload remove all");
		// One command may load 16 by 16 chunks at most.
		for (int i = -r; i < r; i += 16) {
			for (int j = -r; j < r; j += 16) {
				server.runCommand("forceload add " + ((cx + i) << 4) + " " + ((cz + j) << 4) + " " + ((cx + Math.min(i + 15, r - 1)) << 4) + " " + ((cz + Math.min(j + 15, r - 1)) << 4));
			}
		}
		server.runCommand("tp @a " + x + " " + y + " " + z + " " + yaw + " " + pitch);
		TestCompat.waitFor(context, server, s -> {
			for (int i = -r; i < r; i++) {
				for (int j = -r; j < r; j++) {
					if (!s.overworld().getChunkSource().hasChunk(cx + i, cz + j)) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 300);
		see(context, r);
		// Seasons keep changing leaves, so the client never runs out of chunks to redraw. A fixed wait is enough to draw them all.
		long start = System.nanoTime();
		context.waitTicks(40);
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1708, 960));
		System.out.printf("[LivingWorlds] %s drawn in %.1f s%n", name, (System.nanoTime() - start) / 1e9);
	}

	private static void see(ClientGameTestContext context, int chunks) {
		context.runOnClient(client -> {
			client.options.renderDistance().set(chunks);
			client.options.broadcastOptions();
		});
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

	/** The nearest spot well inside a biome, and the way the land falls from there. */
	static int[] landscape(MinecraftServer server, String biome, int x, int z) {
		ServerLevel level = server.overworld();
		var resolver = TestCompat.biomes(level);
		var chunks = level.getChunkSource();
		var random = chunks.randomState();
		for (int r = 0; r < 20000; r += 64) {
			for (int k = -r; k <= r; k += 64) {
				for (int[] at : new int[][] {{x + k, z - r}, {x + k, z + r}, {x - r, z + k}, {x + r, z + k}}) {
					boolean inside = true;
					for (int[] d : new int[][] {{0, 0}, {48, 0}, {-48, 0}, {0, 48}, {0, -48}}) {
						// High in the air it has the biome of the ground below, and no caves.
						inside = resolver.at((at[0] + d[0]) >> 2, 500 >> 2, (at[1] + d[1]) >> 2).unwrapKey()
								.map(b -> b.identifier().getPath().equals(biome)).orElse(false);
						if (!inside) {
							break;
						}
					}
					if (inside) {
						int y = chunks.getGenerator().getFirstFreeHeight(at[0], at[1], Heightmap.Types.WORLD_SURFACE_WG, level, random);
						return new int[] {at[0], y, at[1], 0};
					}
				}
			}
		}
		System.out.println("[LivingWorlds] no " + biome + " found");
		return null;
	}

	private static int[] locate(MinecraftServer server, String cave, int x, int z) {
		ServerLevel level = server.overworld();
		var gen = level.getChunkSource().getGenerator();
		var resolver = TestCompat.biomes(level);
		for (int r = 0; r < 2000; r += 24) {
			for (int dx = -r; dx <= r; dx += 24) {
				for (int dz : new int[] {-r, r}) {
					for (int y = -40; y < 40; y += 8) {
						Holder<Biome> b = resolver.at((x + dx) >> 2, y >> 2, (z + dz) >> 2);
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
		var resolver = TestCompat.biomes(level);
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
				Holder<Biome> holder = resolver.at(x >> 2, Math.max(y, sea) >> 2, z >> 2);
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
				int a = Math.min(h[i - 2][j], h[i + 2][j]);
				int b = Math.min(h[i][j - 2], h[i][j + 2]);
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
