package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.compat.Compat;
import net.livingseasons.worldgen.TerrainDensity;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Measures how steep hills and mountains are for some choices on the settings page, on a square 12 km wide, and checks that
 * gentle slopes are gentle, also under the highest mountains. Runs only when asked for: LS_ONLY=SlopeTest. LS_SEED picks the
 * seed, LS_X and LS_Z the middle, LS_SLOPE_STEP the blocks between two measured places and LS_SLOPES="slopes,mountains,build limit,look,rivers,relief;..." other
 * choices, where the numbers of the look, the rivers and the relief are those of {@link WorldSettings#slopeShapes},
 * {@link WorldSettings#riverShapes} and {@link WorldSettings#reliefShapes}.
 * LS_VIEW=1 also takes a picture of the suddenest rise in each.
 */
public class SlopeTest implements FabricClientGameTest {
	private static final int SIZE = 1000, STEP = Integer.parseInt(System.getenv().getOrDefault("LS_SLOPE_STEP", "12")), HILLS = 110;
	private static final int X = Integer.parseInt(System.getenv().getOrDefault("LS_X", "0")), Z = Integer.parseInt(System.getenv().getOrDefault("LS_Z", "0"));
	private static final String CHOICES = "1,1,511,3,2,1;0.7,1.4,1023,1,1,0;0.7,1.4,1023,3,2,1;0.7,1,511,3,2,1";

	/** @param usual rise per block in the middle of all hills, @param steep the share of them that rises more than 45 degrees */
	private record Slopes(double usual, double steep, int[] peak, int[] foot, int[] wall) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String given = System.getenv("LS_SLOPES");
		String[] choices = (given == null ? CHOICES : given).split(";");
		Slopes[] found = new Slopes[choices.length];
		try {
			for (int i = 0; i < choices.length; i++) {
				String[] c = choices[i].split(",");
				WorldSettings settings = new WorldSettings();
				settings.mountainSteepness = Double.parseDouble(c[0]);
				settings.mountainHeight = Double.parseDouble(c[1]);
				settings.worldTop = Integer.parseInt(c[2]);
				settings.slopeShapes = Integer.parseInt(c[3]);
				settings.riverShapes = Integer.parseInt(c[4]);
				settings.reliefShapes = Integer.parseInt(c[5]);
				// They are steep on purpose.
				settings.volcanoes = 0;
				settings.villageRoads = false;
				context.runOnClient(client -> WorldSettings.pick(settings));
				try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false)
						.adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
					Slopes slopes = sp.getServer().computeOnServer(SlopeTest::measure);
					found[i] = slopes;
					System.out.printf("[Slopes] %s: usual slope %.2f, %.0f%% steeper than 45 degrees, highest %s%n", choices[i], slopes.usual,
							100 * slopes.steep, Arrays.toString(slopes.peak));
					if (System.getenv("LS_VIEW") != null) {
						picture(context, sp, slopes, "slopes_" + i);
					}
				}
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		if (given == null) {
			Slopes normal = found[0], before = found[1], tall = found[2], gentle = found[3];
			check(tall.usual < 0.7 * before.usual && tall.steep < 0.5 * before.steep, "the highest mountains are not gentler than before");
			check(tall.steep < normal.steep, "gentle slopes under the highest mountains have more steep places than normal ones");
			check(gentle.usual < normal.usual && gentle.steep < 0.7 * normal.steep, "gentle slopes are not gentle");
			check(tall.peak[1] > 500, "the highest mountains became low");
		}
		check(new WorldSettings().slopeShapes == WorldSettings.SLOPE_SHAPES, "a new world does not get the newest slopes");
		try {
			Path older = Files.createTempFile("livingseasons", ".json");
			Files.writeString(older, "{\"worldTop\": 1023, \"mountainSteepness\": 0.7}");
			WorldSettings read = WorldSettings.read(older);
			Files.delete(older);
			check(read != null && read.slopeShapes == 1 && read.riverShapes == 1 && read.reliefShapes == 0, "an older world gets new slopes, rivers or hillsides");
		} catch (IOException e) {
			throw new AssertionError(e);
		}
		System.out.println("[Slopes] all passed");
	}

	private static Slopes measure(MinecraftServer server) {
		var level = server.overworld();
		var chunks = level.getChunkSource();
		TerrainDensity density = Compat.terrainDensity(chunks.getGenerator(), chunks.randomState());
		int bottom = level.getMinY(), top = level.getMaxY();
		int[][] h = new int[SIZE][SIZE];
		IntStream.range(0, 4).parallel().forEach(t -> {
			for (int i = t; i < SIZE; i += 4) {
				int near = 100;
				for (int j = 0; j < SIZE; j++) {
					near = density.ground(X + place(i), Z + place(j), near, bottom, top);
					h[i][j] = near;
				}
			}
		});
		double[] slopes = new double[SIZE * SIZE];
		int n = 0, steep = 0, pi = 1, pj = 1;
		for (int i = 1; i < SIZE - 1; i++) {
			for (int j = 1; j < SIZE - 1; j++) {
				if (h[i][j] > h[pi][pj]) {
					pi = i;
					pj = j;
				}
				if (h[i][j] > HILLS) {
					double slope = Math.hypot(h[i + 1][j] - h[i - 1][j], h[i][j + 1] - h[i][j - 1]) / (2 * STEP);
					slopes[n++] = slope;
					steep += slope > 1 ? 1 : 0;
				}
			}
		}
		Arrays.sort(slopes, 0, n);
		// The suddenest rise: from open lowland to the highest ground 300 blocks away.
		int far = 300 / STEP, rise = 0;
		int[] from = {pi, pj}, to = {pi, pj};
		for (int i = far; i < SIZE - far; i += 4) {
			for (int j = far; j < SIZE - far; j += 4) {
				if (h[i][j] < 66 || h[i][j] > 100 || Math.abs(h[i][j] - h[i + 2][j]) > 4 || Math.abs(h[i][j] - h[i][j + 2]) > 4) {
					continue;
				}
				for (int k = 0; k < 16; k++) {
					int i2 = i + (int) (far * Math.cos(k * Math.PI / 8)), j2 = j + (int) (far * Math.sin(k * Math.PI / 8));
					if (h[i2][j2] - h[i][j] > rise) {
						rise = h[i2][j2] - h[i][j];
						from = new int[] {i, j};
						to = new int[] {i2, j2};
					}
				}
			}
		}
		var biomes = TestCompat.biomes(level);
		Map<String, Integer> land = new TreeMap<>();
		for (int i = 0; i < SIZE; i += 8) {
			for (int j = 0; j < SIZE; j += 8) {
				land.merge(biomes.at(X + place(i) >> 2, h[i][j] >> 2, Z + place(j) >> 2).unwrapKey().map(k -> k.identifier().getPath()).orElse("?"), 1, Integer::sum);
			}
		}
		System.out.println("[Slopes] rises by " + rise + " within 300 blocks at most. Biomes: " + land.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(40)
				.map(e -> e.getKey() + " " + Math.round(1000f * 64 * e.getValue() / (SIZE * SIZE)) / 10f + "%").collect(Collectors.joining(", ")));
		return new Slopes(slopes[n / 2], (double) steep / n, new int[] {X + place(pi), h[pi][pj], Z + place(pj)}, new int[] {X + place(from[0]), h[from[0]][from[1]], Z + place(from[1])},
				new int[] {X + place(to[0]), h[to[0]][to[1]], Z + place(to[1])});
	}

	private static int place(int i) {
		return (i - SIZE / 2) * STEP;
	}

	private static void picture(ClientGameTestContext context, TestSingleplayerContext sp, Slopes slopes, String name) {
		var server = sp.getServer();
		for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
				"gamerule advance_weather false", "time set 4000", "weather clear", "season set summer 3"}) {
			server.runCommand(command);
		}
		int[] from = slopes.foot, to = slopes.wall;
		int y = from[1] + 45, r = 22;
		double dx = to[0] - from[0], dz = to[2] - from[2];
		server.runCommand("tp @a " + from[0] + " " + y + " " + from[2] + " " + Math.round(Math.toDegrees(Math.atan2(-dx, dz))) + " "
				+ Math.round(-0.45 * Math.toDegrees(Math.atan2(to[1] - y, Math.hypot(dx, dz)))));
		context.runOnClient(client -> client.options.renderDistance().set(r));
		TestCompat.waitFor(context, server, s -> {
			for (int i = -r + 2; i < r - 1; i += 3) {
				for (int j = -r + 2; j < r - 1; j += 3) {
					if (i * i + j * j < (r - 3) * (r - 3) && !s.overworld().getChunkSource().hasChunk((from[0] >> 4) + i, (from[2] >> 4) + j)) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 600);
		context.waitTicks(320);
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1708, 960));
	}

	private static void check(boolean ok, String problem) {
		if (!ok) {
			throw new AssertionError(problem);
		}
	}
}
