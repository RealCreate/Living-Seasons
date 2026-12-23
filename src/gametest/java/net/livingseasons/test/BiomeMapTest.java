package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Draws where the biomes of a new world lie, without generating it, and measures how well neighbours go together: the share
 * of land borders where the climate jumps. LS_SEED picks the seed, LS_Y the height. Runs only when LS_ONLY names it.
 */
public class BiomeMapTest implements FabricClientGameTest {
	private static final int SIZE = 512, STEP = 32;
	/** A bigger difference in temperature than this between neighbours looks wrong, like jungle next to taiga. */
	private static final float JUMP = 0.5f;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"BiomeMapTest".equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String seed = System.getenv("LS_SEED");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false)
				.adjustSettings(s -> s.setSeed(seed == null ? "4242" : seed)).create()) {
			sp.getServer().runOnServer(server -> {
				try {
					draw(server);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
		}
	}

	private static void draw(MinecraftServer server) throws Exception {
		var biomes = TestCompat.biomes(server.overworld());
		int half = SIZE * STEP / 2;
		// High in the air it has the same biomes as the ground below, and no caves.
		String height = System.getenv("LS_Y");
		int y = height == null ? 500 : Integer.parseInt(height);
		@SuppressWarnings("unchecked")
		Holder<Biome>[][] map = new Holder[SIZE][SIZE];
		BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
		Map<String, Integer> counts = new TreeMap<>();
		for (int i = 0; i < SIZE; i++) {
			for (int j = 0; j < SIZE; j++) {
				int x = i * STEP - half, z = j * STEP - half;
				map[i][j] = biomes.at(x >> 2, y >> 2, z >> 2);
				String name = name(map[i][j]);
				counts.merge(name, 1, Integer::sum);
				image.setRGB(i, j, color(name, map[i][j].value().getBaseTemperature()));
			}
		}
		int borders = 0, jumps = 0;
		Map<String, Integer> worst = new TreeMap<>();
		for (int i = 1; i < SIZE; i++) {
			for (int j = 1; j < SIZE; j++) {
				for (Holder<Biome> other : List.of(map[i - 1][j], map[i][j - 1])) {
					String a = name(map[i][j]), b = name(other);
					if (a.equals(b) || water(a) || water(b)) {
						continue;
					}
					borders++;
					if (Math.abs(map[i][j].value().getBaseTemperature() - other.value().getBaseTemperature()) > JUMP) {
						jumps++;
						worst.merge(a.compareTo(b) < 0 ? a + " | " + b : b + " | " + a, 1, Integer::sum);
					}
				}
			}
		}
		File out = new File("screenshots");
		out.mkdirs();
		ImageIO.write(image, "png", new File(out, "biome_map.png"));
		System.out.printf("[BiomeMap] %d kinds, %d borders, %.1f%% with a climate jump%n", counts.size(), borders, 100.0 * jumps / Math.max(1, borders));
		counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
				.forEach(e -> System.out.printf("[BiomeMap] %.2f%% %s%n", 100.0 * e.getValue() / (SIZE * SIZE), e.getKey()));
		worst.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(15)
				.forEach(e -> System.out.println("[BiomeMap] jump " + e.getValue() + " " + e.getKey()));
	}

	private static String name(Holder<Biome> biome) {
		return biome.unwrapKey().map(k -> k.identifier().toString()).orElse("?");
	}

	private static boolean water(String name) {
		return name.contains("ocean") || name.contains("river") || name.contains("beach") || name.contains("shore");
	}

	/** Blue is cold, green mild, red hot; each biome gets its own shade of it. */
	private static int color(String name, float temperature) {
		if (name.contains("ocean") || name.contains("river")) {
			return name.contains("river") ? 0x3070ff : 0x182850;
		}
		float t = Math.clamp((temperature + 0.3f) / 1.6f, 0f, 1f);
		int shade = name.hashCode();
		float light = 0.55f + (shade & 63) / 140f, strong = 0.45f + (shade >> 8 & 63) / 130f;
		return java.awt.Color.HSBtoRGB(0.62f * (1 - t) + ((shade >> 16 & 31) - 16) / 400f, strong, light) & 0xffffff;
	}
}
