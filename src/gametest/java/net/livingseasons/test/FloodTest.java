package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.world.FloodRepair;
import net.livingseasons.world.SeasonServer;
import net.livingseasons.world.WaterSim;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;

/** Spring floods where a river meets the sea: the banks go under, but no water may pile up on top of the water. */
public class FloodTest implements FabricClientGameTest {
	private static final int RANGE = 64;

	private final List<String> failures = new ArrayList<>();

	/** Water one block above the sea: sources on top of other water, water on land, and all sources the flood knows of. */
	private record Raised(int onWater, int onLand, int tracked) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed("4242"))
			.create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamemode spectator @a");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("time set noon");
			context.runOnClient(client -> client.options.renderDistance().set(6));
			BlockPos mouth = server.computeOnServer(s -> riverMouth(s.overworld()));
			if (mouth == null) {
				throw new AssertionError("no river mouth found");
			}
			log("river mouth at " + mouth.toShortString());
			server.runCommand("season set spring 1");
			server.runCommand("tp @a " + mouth.getX() + " " + (mouth.getY() + 22) + " " + (mouth.getZ() - 40) + " 0 30");
			server.runCommand("forceload add " + (mouth.getX() - RANGE) + " " + (mouth.getZ() - RANGE) + " " + (mouth.getX() + RANGE) + " "
				+ (mouth.getZ() + RANGE));
			context.waitTicks(100);

			server.runCommand("gamerule random_tick_speed 200");
			sprint(context, server, 600);
			server.runCommand("gamerule random_tick_speed 0");
			context.waitTicks(40);
			Raised spring = server.computeOnServer(s -> raised(s.overworld(), mouth));
			log("spring: " + spring);
			context.takeScreenshot(TestScreenshotOptions.of("flood_spring").withSize(1708, 960));
			if (spring.onWater > 0) {
				failures.add(spring.onWater + " blocks of flood water on top of the water");
			}
			repair(context, server, mouth);
			banks(context, server);
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("Flood checks failed: " + String.join("; ", failures));
		}
	}

	/** Along a river through plains the low land beside it does go under, and dries again in summer. */
	private void banks(ClientGameTestContext context, TestServerContext server) {
		BlockPos river = server.computeOnServer(s -> s.overworld().findClosestBiome3d(h -> h.is(BiomeTags.IS_RIVER),
			new BlockPos(0, 62, 2000), 1600, 32, 64).getFirst().atY(s.overworld().getSeaLevel() - 1));
		server.runCommand("tp @a " + river.getX() + " " + (river.getY() + 30) + " " + (river.getZ() - 40) + " 0 35");
		server.runCommand("forceload remove all");
		server.runCommand("forceload add " + (river.getX() - RANGE) + " " + (river.getZ() - RANGE) + " " + (river.getX() + RANGE) + " "
			+ (river.getZ() + RANGE));
		context.waitTicks(200);
		server.runCommand("gamerule random_tick_speed 200");
		sprint(context, server, 300);
		server.runCommand("gamerule random_tick_speed 0");
		context.waitTicks(20);
		Raised spring = server.computeOnServer(s -> raised(s.overworld(), river));
		log("river at " + river.toShortString() + " in spring: " + spring);
		context.takeScreenshot(TestScreenshotOptions.of("flood_banks").withSize(1708, 960));
		if (spring.onLand == 0) {
			failures.add("the river did not flood its banks");
		}
		if (spring.onWater > 0) {
			failures.add(spring.onWater + " blocks of flood water on top of the river");
		}

		int onIce = server.computeOnServer(s -> floodedIce(s.overworld(), river));
		if (onIce != 0) {
			failures.add("the flood went onto river ice, which thaws under it (" + onIce + ")");
		}

		server.runCommand("season set summer 2");
		sprint(context, server, 900);
		Raised summer = server.computeOnServer(s -> raised(s.overworld(), river));
		log("river in summer: " + summer);
		if (summer.onLand > 0 || summer.onWater > 0) {
			failures.add("floods left behind in summer: " + summer);
		}
	}

	/** Freezes one block of the river and floods from right beside it. Returns 1 if the ice went under, -1 if there was no river. */
	private static int floodedIce(ServerLevel level, BlockPos river) {
		for (BlockPos p : BlockPos.betweenClosed(river.offset(-40, 0, -40), river.offset(40, 0, 40))) {
			BlockPos ice = p.east();
			if (!level.getFluidState(p).isSourceOfType(Fluids.WATER) || !level.getFluidState(ice).isSourceOfType(Fluids.WATER)
				|| !level.getBiome(p).is(BiomeTags.IS_RIVER) || !level.getBlockState(ice.above()).isAir()) {
				continue;
			}
			level.setBlockAndUpdate(ice, ModBlocks.THIN_ICE.defaultBlockState());
			for (int i = 0; i < 200; i++) {
				WaterSim.flood(level, SeasonServer.data(level), p, level.getBiome(p), level.getRandom());
			}
			boolean flooded = !level.getFluidState(ice.above()).isEmpty();
			level.setBlockAndUpdate(ice, Blocks.WATER.defaultBlockState());
			return flooded ? 1 : 0;
		}
		return -1;
	}

	/** A world played with 1.3.0: water piled up on the sea goes when its chunks load, a pool somebody built stays. */
	private void repair(ClientGameTestContext context, TestServerContext server, BlockPos mouth) {
		BlockPos pool = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			int y = level.getSeaLevel();
			BlockPos built = null;
			for (int x = mouth.getX() - 40; x <= mouth.getX() + 40; x++) {
				for (int z = mouth.getZ() - 40; z <= mouth.getZ() + 40; z++) {
					BlockPos pos = new BlockPos(x, y, z);
					if (!level.getBlockState(pos).isAir() || !level.getFluidState(pos.below()).isSourceOfType(Fluids.WATER)) {
						continue;
					}
					boolean large = Math.abs(x - mouth.getX()) < 12 && Math.abs(z - mouth.getZ()) < 12;
					if (large || x % 16 == 0 && z % 16 == 0) {
						level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
						if (large && x % 5 == 0 && z % 5 == 0) {
							level.setBlockAndUpdate(pos.above(), Blocks.WATER.defaultBlockState());
						}
					} else if (built == null && openSea(level, pos)) {
						built = pos;
					}
				}
			}
			if (built != null) {
				for (BlockPos p : BlockPos.betweenClosed(built.offset(-2, 0, -2), built.offset(2, 0, 2))) {
					boolean wall = Math.abs(p.getX() - built.getX()) == 2 || Math.abs(p.getZ() - built.getZ()) == 2;
					level.setBlockAndUpdate(p, (wall ? Blocks.GLASS : Blocks.WATER).defaultBlockState());
				}
			}
			return built;
		});
		context.waitTicks(60);
		log("before the repair: " + server.computeOnServer(s -> raised(s.overworld(), mouth)));
		context.takeScreenshot(TestScreenshotOptions.of("flood_before_repair").withSize(1708, 960));
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (int x = (mouth.getX() >> 4) - 6; x <= (mouth.getX() >> 4) + 6; x++) {
				for (int z = (mouth.getZ() >> 4) - 6; z <= (mouth.getZ() >> 4) + 6; z++) {
					var chunk = level.getChunkSource().getChunkNow(x, z);
					if (chunk != null) {
						chunk.removeAttached(SeasonServer.FLOOD_CHECKED);
						FloodRepair.onChunkLoad(level, chunk, false);
					}
				}
			}
		});
		context.waitTicks(300);
		Raised after = server.computeOnServer(s -> raised(s.overworld(), mouth));
		log("after the repair: " + after + ", pool at " + pool);
		context.takeScreenshot(TestScreenshotOptions.of("flood_after_repair").withSize(1708, 960));
		if (pool == null) {
			failures.add("no room for the pool");
		} else if (after.onWater != 9) {
			failures.add("the repair left " + after.onWater + " blocks, expected only the 9 in the pool");
		}
	}

	/** Room for a small pool, away from the rest of the raised water. */
	private static boolean openSea(ServerLevel level, BlockPos pos) {
		for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, 0, -3), pos.offset(3, 0, 3))) {
			if (!level.getBlockState(p).isAir() || !level.getFluidState(p.below()).isSourceOfType(Fluids.WATER)
				|| p.getX() % 16 == 0 && p.getZ() % 16 == 0) {
				return false;
			}
		}
		return true;
	}

	/** A spot in a river with open sea nearby, found from the biomes alone. */
	private static BlockPos riverMouth(ServerLevel level) {
		TestCompat.Biomes biomes = TestCompat.biomes(level);
		int y = level.getSeaLevel() - 1;
		for (int r = 0; r <= 4000; r += 32) {
			for (int x = -r; x <= r; x += 32) {
				for (int z = -r; z <= r; z += Math.abs(x) == r ? 32 : Math.max(32, 2 * r)) {
					if (biomes.at(x >> 2, y >> 2, z >> 2).is(BiomeTags.IS_RIVER) && biomes.at((x + 40) >> 2, y >> 2, z >> 2).is(BiomeTags.IS_OCEAN)) {
						return new BlockPos(x + 16, y, z);
					}
				}
			}
		}
		return null;
	}

	private static Raised raised(ServerLevel level, BlockPos center) {
		int onWater = 0;
		int onLand = 0;
		int y = level.getSeaLevel();
		for (int x = center.getX() - RANGE; x <= center.getX() + RANGE; x++) {
			for (int z = center.getZ() - RANGE; z <= center.getZ() + RANGE; z++) {
				BlockPos pos = new BlockPos(x, y, z);
				FluidState fluid = level.getFluidState(pos);
				if (!level.getBlockState(pos).is(Blocks.WATER)) {
					continue;
				}
				if (!level.getFluidState(pos.below()).is(Fluids.WATER)) {
					onLand++;
				} else if (fluid.isSourceOfType(Fluids.WATER)) {
					onWater++;
					if (onWater <= 5) {
						log("water on water at " + pos.toShortString() + ", below " + level.getBlockState(pos.below()) + ", above "
							+ level.getBlockState(pos.above()) + ", flood " + SeasonServer.data(level).flooded.contains(pos.asLong()));
					}
				}
			}
		}
		return new Raised(onWater, onLand, SeasonServer.data(level).flooded.size());
	}

	private static void sprint(ClientGameTestContext context, TestServerContext server, int ticks) {
		server.runCommand("tick sprint " + ticks);
		TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 60 * 10);
	}

	private static void log(String s) {
		System.out.println("[LivingSeasonsTest] " + s);
	}
}
