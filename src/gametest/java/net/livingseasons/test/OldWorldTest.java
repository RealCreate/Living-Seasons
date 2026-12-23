package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;

import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Checks that a world from an older version goes on as it was. Run it first on the old version with LS_ONLY=OldWorldTest
 * LS_OLD=make: that makes a world in /tmp/old-world and writes down its biomes and the blocks of some land nobody has been to.
 * Then run it on the new version with LS_OLD=check, which opens that world and compares.
 */
public class OldWorldTest implements FabricClientGameTest {
	private static final Path KEPT = Path.of("/tmp/old-world"), NOTES = Path.of("/tmp/old-world.txt");
	private static final int CHUNKS = 6;
	private static final int[][] PLACES = {{3000, 3000}, {-2500, 1800}, {800, -3600}};

	@Override
	public void runTest(ClientGameTestContext context) {
		String mode = System.getenv("LS_OLD");
		if (mode == null || SmokeTest.skip(this)) {
			return;
		}
		try {
			TestWorldSave save;
			try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
				save = sp.getWorldSave();
			}
			// On the new version this puts the old world in place of the one just made.
			if (mode.equals("make")) {
				copy(save.getSaveDirectory(), KEPT);
			} else {
				FileUtils.deleteDirectory(save.getSaveDirectory().toFile());
				copy(KEPT, save.getSaveDirectory());
			}
			List<String> now;
			try (TestSingleplayerContext sp = save.open()) {
				now = sp.getServer().computeOnServer(OldWorldTest::describe);
			}
			if (mode.equals("make")) {
				Files.write(NOTES, now);
				return;
			}
			List<String> before = Files.readAllLines(NOTES);
			int[] different = new int[2], total = new int[2];
			Map<String, Integer> kinds = new TreeMap<>();
			for (int i = 0; i < before.size(); i++) {
				int kind = before.get(i).startsWith("biome") ? 0 : 1;
				total[kind]++;
				if (!before.get(i).equals(now.get(i))) {
					different[kind]++;
					kinds.merge(before.get(i) + " > " + now.get(i), 1, Integer::sum);
				}
			}
			System.out.printf("[OldWorld] %d of %d biomes and %d of %d blocks differ%n", different[0], total[0], different[1], total[1]);
			kinds.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12).forEach(e -> System.out.println("[OldWorld] " + e.getValue() + " " + e.getKey()));
			// Even the same version differs by a quarter to half a percent: plants depend on the order in which chunks are made.
			if (different[0] > 0 || different[1] > total[1] / 100) {
				throw new AssertionError("an existing world changed");
			}
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static List<String> describe(MinecraftServer server) {
		var level = server.overworld();
		var biomes = TestCompat.biomes(level);
		List<String> out = new ArrayList<>();
		for (int i = 0; i < 160 * 160; i++) {
			int x = (i % 160 - 80) * 100, z = (i / 160 - 80) * 100;
			for (int y : new int[] {500, -20}) {
				out.add("biome " + biomes.at(x >> 2, y >> 2, z >> 2).unwrapKey().orElseThrow().identifier());
			}
		}
		for (int[] place : PLACES) {
			for (int cx = 0; cx < CHUNKS; cx++) {
				for (int cz = 0; cz < CHUNKS; cz++) {
					level.getChunk((place[0] >> 4) + cx, (place[1] >> 4) + cz);
				}
			}
			for (int x = 16; x < CHUNKS * 16 - 16; x++) {
				for (int z = 16; z < CHUNKS * 16 - 16; z++) {
					for (int y = 40; y < 200; y++) {
						var pos = new BlockPos((place[0] >> 4 << 4) + x, y, (place[1] >> 4 << 4) + z);
						out.add(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath());
					}
				}
			}
		}
		// The End as well: its map of biomes, and a piece of its islands.
		var end = server.getLevel(net.minecraft.world.level.Level.END);
		var lands = TestCompat.biomes(end);
		for (int i = 0; i < 100 * 100; i++) {
			out.add("biome " + lands.at((i % 100 - 50) * 100 >> 2, 16, (i / 100 - 50) * 100 >> 2).unwrapKey().orElseThrow().identifier());
		}
		for (int x = 1200; x < 1296; x++) {
			for (int z = 0; z < 96; z++) {
				for (int y = 30; y < 100; y++) {
					out.add(BuiltInRegistries.BLOCK.getKey(end.getBlockState(new BlockPos(x, y, z)).getBlock()).getPath());
				}
			}
		}
		return out;
	}

	private static void copy(Path from, Path to) throws IOException {
		try (var files = Files.walk(from)) {
			for (Path file : (Iterable<Path>) files::iterator) {
				Path target = to.resolve(from.relativize(file).toString());
				if (Files.isDirectory(file)) {
					Files.createDirectories(target);
				} else if (!file.endsWith("session.lock")) {
					Files.copy(file, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}
}
