package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * The climate follows real life: the open sea and temperate rivers stay liquid in mid winter, lakes, cold rivers and
 * polar seas freeze, the tropics never see snow and the tundra thaws in summer. Also photographs every
 * kind of leaves in every season.
 */
public class ClimateTest implements FabricClientGameTest {
	private static final String[] LEAVES = {"oak", "birch", "dark_oak", "cherry", "azalea", "flowering_azalea", "pale_oak",
		"red_poplar", "orange_poplar", "yellow_poplar", "spruce", "jungle", "acacia", "mangrove"};

	private final List<String> failures = new ArrayList<>();

	/** Ice, snow and open water around a spot, in percent of columns. */
	private record Cover(int ice, int snow, int water, int grass, float temperature) {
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

			if (System.getenv("LS_PLACES") == null) {
				leafWall(context, sp);
			}

			// Nobody has been to these places yet, so their chunks are generated in the middle of winter.
			server.runCommand("season set winter 4");
			expect(context, sp, "minecraft:ocean", c -> c.ice == 0 && c.water > 50, "no ice, open water");
			expect(context, sp, "minecraft:cold_ocean", c -> c.ice == 0 && c.water > 50, "no ice, open water");
			expect(context, sp, "minecraft:warm_ocean", c -> c.ice == 0 && c.snow == 0 && c.water > 50, "no ice, no snow");
			expect(context, sp, "minecraft:frozen_ocean", c -> c.ice > 20, "sea ice");
			expect(context, sp, "minecraft:swamp", c -> c.ice == 0, "no ice");
			expect(context, sp, "minecraft:jungle", c -> c.ice == 0 && c.snow == 0, "no ice, no snow");
			expect(context, sp, "minecraft:plains", c -> c.snow > 40, "snow");
			expect(context, sp, "minecraft:snowy_plains", c -> c.snow > 40, "snow");
			river(context, server);

			server.runCommand("season set summer 4");
			expect(context, sp, "minecraft:snowy_plains", c -> c.snow == 0 && c.ice == 0 && c.grass > 50, "thawed, green");
			expect(context, sp, "minecraft:frozen_ocean", c -> c.ice > 5, "sea ice");
			expect(context, sp, "minecraft:snowy_slopes", c -> c.snow > 20, "snow");
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("Climate checks failed: " + String.join("; ", failures));
		}
	}

	/** One round crown of every kind of leaves, up in the air in front of the camera. */
	private void leafWall(ClientGameTestContext context, TestSingleplayerContext sp) {
		TestServerContext server = sp.getServer();
		BlockPos at = find(server, "minecraft:forest");
		if (at == null) {
			failures.add("no forest");
			return;
		}
		int x0 = at.getX();
		int z0 = at.getZ();
		int y = 140; // well above the trees, but not so high that the mountain climate takes over
		server.runCommand("tp @a " + (x0 + 24) + " " + (y + 5) + " " + (z0 - 27) + " 0 8");
		context.waitTicks(100);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (int i = 0; i < LEAVES.length; i++) {
				var block = BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(LEAVES[i] + "_leaves"));
				if (block.isEmpty()) {
					continue;
				}
				BlockPos c = new BlockPos(x0 + (i % 7) * 8, y + (i < 7 ? 8 : 0), z0);
				BlockState leaf = block.get().defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
				for (BlockPos p : BlockPos.betweenClosed(c.offset(-3, -3, -3), c.offset(3, 3, 3))) {
					if (p.distSqr(c) <= 11) {
						level.setBlock(p, leaf, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					}
				}
				level.setBlock(c, Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		});
		String[] when = {"spring 3", "summer 3", "fall 1", "fall 3", "fall 5", "fall 7", "winter 4"};
		for (String day : when) {
			server.runCommand("season set " + day);
			context.waitTicks(30);
			TestCompat.waitForChunksRender(sp);
			context.waitTicks(20);
			context.takeScreenshot("leaves_" + day.replace(' ', '_'));
		}
	}

	private static BlockPos find(TestServerContext server, String biome) {
		return server.computeOnServer(s -> {
			var found = s.overworld().findClosestBiome3d(h -> h.is(Identifier.parse(biome)), new BlockPos(0, 64, 0), 6400, 32, 64);
			return found == null ? null : found.getFirst();
		});
	}

	private void expect(ClientGameTestContext context, TestSingleplayerContext sp, String biome, java.util.function.Predicate<Cover> check, String wanted) {
		// LS_PLACES=plains,swamp checks only those biomes.
		String places = System.getenv("LS_PLACES");
		if (places != null && !List.of(places.split(",")).contains(biome.substring(10))) {
			return;
		}
		TestServerContext server = sp.getServer();
		BlockPos pos = find(server, biome);
		if (pos == null) {
			log(biome + ": not found near spawn, skipped");
			return;
		}
		server.runCommand("tp @a " + pos.getX() + " 130 " + pos.getZ() + " 0 35");
		context.waitTicks(100);
		server.runCommand("weather rain");
		server.runCommand("gamerule random_tick_speed 60");
		server.runCommand("tick sprint 400");
		TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 60 * 5);
		server.runCommand("gamerule random_tick_speed 3");
		server.runCommand("weather clear");
		Cover c = server.computeOnServer(s -> cover(s.overworld(), pos, biome));
		boolean ok = check.test(c);
		log(biome + " ice is in: " + server.computeOnServer(s -> iceBiomes(s.overworld(), pos)));
		log(server.computeOnServer(s -> net.livingseasons.season.SeasonClock.season().id()) + " " + biome + ": " + c + " wanted " + wanted + (ok ? "" : "  <-- FAILED"));
		if (!ok) {
			failures.add(biome + " wanted " + wanted + " got " + c);
		}
		TestCompat.waitForChunksRender(sp);
		context.waitTicks(40);
		context.takeScreenshot("climate_" + server.computeOnServer(s -> net.livingseasons.season.SeasonClock.season().id()) + "_" + biome.substring(10));
	}

	/** Which biomes the ice around here is in, for the log. */
	private static String iceBiomes(ServerLevel level, BlockPos center) {
		var count = new java.util.TreeMap<String, Integer>();
		for (int x = center.getX() - 80; x <= center.getX() + 80; x++) {
			for (int z = center.getZ() - 80; z <= center.getZ() + 80; z++) {
				BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
				BlockState below = level.getBlockState(top.below());
				if (below.is(Blocks.ICE) || below.is(ModBlocks.THIN_ICE)) {
					count.merge(level.getBiome(top).unwrapKey().orElseThrow().identifier().getPath(), 1, Integer::sum);
				}
			}
		}
		return count.toString();
	}

	private static Cover cover(ServerLevel level, BlockPos center, String biome) {
		int columns = 0, ice = 0, snow = 0, water = 0, grass = 0;
		for (int x = center.getX() - 48; x <= center.getX() + 48; x++) {
			for (int z = center.getZ() - 48; z <= center.getZ() + 48; z++) {
				BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
				if (!counts(level, top, center, biome)) {
					continue;
				}
				columns++;
				BlockState below = level.getBlockState(top.below());
				if (below.is(Blocks.ICE) || below.is(ModBlocks.THIN_ICE)) ice++;
				if (below.is(Blocks.WATER)) water++;
				if (below.is(Blocks.GRASS_BLOCK)) grass++;
				if (level.getBlockState(top).is(Blocks.SNOW) || below.is(Blocks.SNOW)) snow++;
			}
		}
		int n = Math.max(1, columns);
		return new Cover(ice * 100 / n, snow * 100 / n, water * 100 / n, grass * 100 / n, Climate.temperature(level, new BlockPos(center.getX(), 64, center.getZ())));
	}

	/** Well inside the biome, as at its edge a neighbour's snow reaches in. For a river, the stretch through the same climate. */
	private static boolean counts(ServerLevel level, BlockPos pos, BlockPos center, String biome) {
		Identifier id = Identifier.parse(biome);
		if (!level.getBiome(pos).is(id)) {
			return false;
		}
		if (biome.equals("minecraft:river")) {
			return Climate.zone(level, pos) == Climate.zone(level, center);
		}
		return level.getBiome(pos.offset(8, 0, 0)).is(id) && level.getBiome(pos.offset(-8, 0, 0)).is(id)
			&& level.getBiome(pos.offset(0, 0, 8)).is(id) && level.getBiome(pos.offset(0, 0, -8)).is(id);
	}

	/** Mid winter: every river column near a few rivers follows the land it runs through. */
	private void river(ClientGameTestContext context, TestServerContext server) {
		for (int[] from : new int[][]{{0, 0}, {3000, 0}, {-3000, 0}, {0, 3000}, {0, -3000}}) {
			BlockPos pos = server.computeOnServer(s -> {
				var found = s.overworld().findClosestBiome3d(h -> h.is(Identifier.parse("minecraft:river")), new BlockPos(from[0], 64, from[1]), 3000, 32, 64);
				return found == null ? null : found.getFirst();
			});
			if (pos == null) {
				continue;
			}
			server.runCommand("tp @a " + pos.getX() + " 130 " + pos.getZ());
			context.waitTicks(200);
			String land = server.computeOnServer(s -> Climate.localBiome(s.overworld(), pos).unwrapKey().orElseThrow().identifier()
				+ " " + Climate.zone(s.overworld(), pos));
			boolean freezes = server.computeOnServer(s -> Climate.zone(s.overworld(), pos).riversFreeze());
			Cover c = server.computeOnServer(s -> cover(s.overworld(), pos, "minecraft:river"));
			log("river at " + pos.toShortString() + " through " + land + ": " + c);
			if (!freezes && c.ice > 10) {
				failures.add("river through " + land + " froze: " + c);
			}
		}
	}

	private static void log(String s) {
		System.out.println("[LivingSeasonsTest] " + s);
	}
}
