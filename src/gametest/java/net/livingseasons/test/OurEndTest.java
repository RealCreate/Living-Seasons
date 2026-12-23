package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.compat.EndLandFunction;
import net.livingseasons.end.EndItems;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.end.EndLand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Our End: how fast it generates, that every land has its biome, and pictures of each land from above and from the ground.
 * LS_LANDS=amber_grove,crystal_crags only looks at those.
 */
public class OurEndTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamemode spectator @a");
			context.runOnClient(client -> {
				client.options.vignette().set(false);
				client.gui.hud.toggle();
			});
			server.runCommand("execute in the_end run tp @a 0 100 0");
			String only = System.getenv("LS_LANDS");
			if (only == null) {
				long start = System.nanoTime();
				server.runCommand("execute in the_end run forceload add 1600 1600 1824 1824");
				TestCompat.waitFor(context, server, s -> end(s).getChunkSource().hasChunk(114, 114) && end(s).getChunkSource().hasChunk(100, 100), 20 * 300);
				System.out.printf("[OurEnd] 225 chunks generated in %.1f s%n", (System.nanoTime() - start) / 1e9);
				server.runCommand("execute in the_end run forceload remove all");
				server.runOnServer(s -> check(end(s).getBlockState(new BlockPos(0, 40, 20)).is(Blocks.END_STONE), "the dragon's island is gone"));
			}
			for (EndLand.Region region : EndLand.Region.values()) {
				String name = region.name().toLowerCase(Locale.ROOT);
				if (only != null && !Arrays.asList(only.split(",")).contains(name)) {
					continue;
				}
				int[] at = server.computeOnServer(s -> find(s, region));
				System.out.println("[OurEnd] " + name + " at " + at[0] + " " + at[1]);
				look(context, server, at[0], 150, at[1] - 75, 0, 28, name + "_above", 260);
				int y = server.computeOnServer(s -> {
					String biome = end(s).getBiome(new BlockPos(at[0], 80, at[1])).unwrapKey().orElseThrow().identifier().getPath();
					check(biome.equals(name) || region == EndLand.Region.HIGHLANDS && biome.equals("end_highlands"), name + " has the biome " + biome);
					return end(s).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at[0], at[1] - 14);
				});
				look(context, server, at[0], y + 3, at[1] - 14, 0, 4, name + "_ground", 40);
			}
		}
		if (System.getenv("LS_LANDS") == null || System.getenv("LS_LANDS").equals("none")) {
			gamesOwn(context);
		}
		System.out.println("[OurEnd] all passed");
	}

	/** The setting that keeps the game's own End. */
	private static void gamesOwn(ClientGameTestContext context) {
		context.runOnClient(client -> {
			WorldSettings settings = new WorldSettings();
			settings.end = WorldSettings.END_GAME;
			WorldSettings.pick(settings);
		});
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			sp.getServer().runOnServer(s -> {
				Set<String> biomes = new TreeSet<>(), blocks = new TreeSet<>();
				for (int cx = 90; cx < 98; cx++) {
					for (int cz = 90; cz < 98; cz++) {
						end(s).getChunk(cx, cz);
						for (int x = cx * 16; x < cx * 16 + 16; x += 3) {
							for (int y = 10; y < 120; y += 2) {
								blocks.add(BuiltInRegistries.BLOCK.getKey(end(s).getBlockState(new BlockPos(x, y, cz * 16 + 5)).getBlock()).toString());
							}
						}
						biomes.add(end(s).getBiome(new BlockPos(cx * 16, 60, cz * 16)).unwrapKey().orElseThrow().identifier().toString());
					}
				}
				System.out.println("[OurEnd] the game's own End has " + biomes + " " + blocks);
				check(biomes.stream().allMatch(b -> b.startsWith("minecraft:")) && blocks.stream().allMatch(b -> b.startsWith("minecraft:")) && blocks.size() > 1, "our End is there although it was turned off");
			});
			TestServerContext server = sp.getServer();
			server.runCommand("gamemode creative @a");
			server.runCommand("setblock 0 199 0 stone");
			server.runCommand("tp @a 0 200 0");
			context.waitTicks(40);
			for (int i = 0; i < 40; i++) {
				server.runCommand("loot spawn 4 199 0 loot minecraft:chests/end_city_treasure");
			}
			int amber = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(-30, 100, -30, 30, 260, 30)).stream()
				.filter(e -> e.getItem().is(EndItems.ENDER_AMBER)).mapToInt(e -> e.getItem().getCount()).sum());
			System.out.println("[OurEnd] amber in 40 chests of the game's own end cities: " + amber);
			check(amber > 3 && amber < 25, "ender amber in the game's own end cities");
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
	}

	/** The middle of a wide piece of ground of a land, close to where the End begins. */
	private static int[] find(MinecraftServer server, EndLand.Region region) {
		EndLand land = EndLandFunction.land(end(server).getChunkSource().randomState());
		for (int r = 1100; r < 5000; r += 40) {
			for (int a = 0; a < 64; a++) {
				int x = (int) (r * Math.cos(a * Math.PI / 32)), z = (int) (r * Math.sin(a * Math.PI / 32));
				boolean fits = true;
				for (int[] d : List.of(new int[]{0, 0}, new int[]{0, -14}, new int[]{40, 0}, new int[]{-40, 0}, new int[]{0, 50})) {
					EndLand.Column column = land.column(x + d[0], z + d[1]);
					fits &= column.region == region && (region == EndLand.Region.DRIFTING_ISLES || column.inland > 0.45);
				}
				if (fits) {
					return new int[]{x, z};
				}
			}
		}
		throw new AssertionError("[OurEnd] no " + region);
	}

	private static void look(ClientGameTestContext context, TestServerContext server, int x, int y, int z, int yaw, int pitch, String name, int wait) {
		server.runCommand("execute in the_end run tp @a " + x + " " + y + " " + z + " " + yaw + " " + pitch);
		context.waitTicks(wait);
		context.takeScreenshot(TestScreenshotOptions.of("end_" + name).withSize(1280, 720));
	}

	private static ServerLevel end(MinecraftServer server) {
		return server.getLevel(Level.END);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError("[OurEnd] " + message);
		}
	}
}
