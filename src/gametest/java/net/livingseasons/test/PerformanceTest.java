package net.livingseasons.test;

import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordingFile;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Measures what the mod costs, see docs/performance.md. Runs only when asked for: LS_ONLY=PerformanceTest.
 * It times treasure maps, then lets each season run and reports how long ticks take and which of our methods the time goes to.
 */
public class PerformanceTest implements FabricClientGameTest {
	private static final int RADIUS = 8;
	private static final int TICKS = 400;
	private static final long[] TIMES = new long[1 << 16];
	private static final Instant[] STARTS = new Instant[TIMES.length];
	/** A tick longer than this, in nanoseconds, is felt as a stutter. */
	private static final long SLOW = 40_000_000;
	private static volatile int ticks;
	private static long started;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		ServerTickEvents.START_SERVER_TICK.register(s -> {
			STARTS[ticks & TIMES.length - 1] = Instant.now();
			started = System.nanoTime();
		});
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			TIMES[ticks & TIMES.length - 1] = System.nanoTime() - started;
			ticks++;
		});
		context.runOnClient(client -> client.options.renderDistance().set(2));
		TestWorldSave save;
		int[] at;
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed("4242"))
			.create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("gamemode creative @a");
			if (part("maps")) {
				maps(context, server);
			}
			if (!part("seasons") && !part("return")) {
				return;
			}
			at = server.computeOnServer(s -> WorldgenVisualTest.landscape(s, "maple_woods", 0, 0));
			int cx = at[0] >> 4, cz = at[2] >> 4;
			server.runCommand("tp @a " + at[0] + " 250 " + at[2]);
			load(context, server, cx, cz);
			for (String when : part("seasons") ? new String[] {"summer 4/clear", "fall 5/clear", "winter 3/thunder", "spring 2/clear"} : new String[0]) {
				server.runCommand("season set " + when.split("/")[0]);
				server.runCommand("weather " + when.split("/")[1]);
				context.waitTicks(5);
				measure(when, () -> sprint(context, server, TICKS));
			}
			if (!part("return")) {
				return;
			}
			server.runCommand("weather clear");
			server.runCommand("season set summer 4");
			// Without random ticks the land only changes by catching up, so two versions of the mod can be compared.
			server.runCommand("gamerule random_tick_speed 0");
			leave(context, server, at);
		}
		// Land that was last seen in another season catches up when it loads. This goes on while a player travels.
		for (String season : new String[] {"winter 3", "summer 4"}) {
			try (TestSingleplayerContext sp = save.open()) {
				TestServerContext server = sp.getServer();
				int cx = at[0] >> 4, cz = at[2] >> 4;
				server.runCommand("season set " + season);
				context.waitTicks(20);
				measure("land catches up to " + season, () -> {
					load(context, server, cx, cz);
					sprint(context, server, 120);
				});
				System.out.println("[Performance]   so far: " + server.computeOnServer(s -> surface(s.overworld(), cx, cz)));
				sprint(context, server, 300);
				System.out.println("[Performance]   in the end: " + server.computeOnServer(s -> surface(s.overworld(), cx, cz)));
				leave(context, server, at);
			}
		}
	}

	private static void leave(ClientGameTestContext context, TestServerContext server, int[] at) {
		server.runCommand("forceload remove all");
		server.runCommand("tp @a " + (at[0] + 2000) + " 250 " + at[2]);
		context.waitTicks(60);
	}

	/** Whether to run a part of the test: all of them, or the one in LS_PART. */
	private static boolean part(String name) {
		String only = System.getenv("LS_PART");
		return only == null || only.equals(name);
	}

	private static void maps(ClientGameTestContext context, TestServerContext server) {
		for (int[] at : new int[][] {{0, 0}, {3000, 1000}, {-2500, 4000}, {6000, -5000}}) {
			ItemStack map = server.computeOnServer(s -> treasureMap(s, at[0], at[1]));
			long start = System.nanoTime();
			TestCompat.waitFor(context, server, s -> drawn(map, s) > 0, 20 * 60);
			System.out.printf("[Performance]   coastlines after %.0f ms, colors %08x%n", (System.nanoTime() - start) / 1e6,
				server.computeOnServer(s -> Arrays.hashCode(MapItem.getSavedData(map, s.overworld()).colors)));
		}
		measure("searching for treasures", () -> {
			for (int i = 1; i <= 10; i++) {
				int x = 9000 * i;
				server.runOnServer(s -> treasureMap(s, x, -7000));
			}
		});
		context.waitTicks(40);
	}

	private static void load(ClientGameTestContext context, TestServerContext server, int cx, int cz) {
		server.runCommand("forceload add " + ((cx - RADIUS) << 4) + " " + ((cz - RADIUS) << 4) + " " + ((cx + RADIUS - 1) << 4) + " " + ((cz + RADIUS - 1) << 4));
		TestCompat.waitFor(context, server, s -> loaded(s.overworld(), cx, cz), 20 * 300);
	}

	/** What lies on the ground, and whether grass and tall plants fit the snow on them. */
	private static String surface(ServerLevel level, int cx, int cz) {
		int snow = 0, layers = 0, ice = 0, wrongGrass = 0, halfPlants = 0;
		for (BlockPos p : BlockPos.betweenClosed((cx - RADIUS) << 4, 0, (cz - RADIUS) << 4, ((cx + RADIUS) << 4) - 1, 0, ((cz + RADIUS) << 4) - 1)) {
			BlockPos base = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, p);
			BlockState on = level.getBlockState(base), ground = level.getBlockState(base.below());
			boolean white = on.is(BlockTags.SNOW);
			snow += white ? 1 : 0;
			layers += on.is(Blocks.SNOW) ? on.getValue(SnowLayerBlock.LAYERS) : 0;
			ice += ground.is(Blocks.ICE) || ground.is(ModBlocks.THIN_ICE) ? 1 : 0;
			wrongGrass += ground.hasProperty(BlockStateProperties.SNOWY) && ground.getValue(BlockStateProperties.SNOWY) != white ? 1 : 0;
			BlockState above = level.getBlockState(base.above());
			halfPlants += above.getBlock() instanceof DoublePlantBlock && above.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER && !on.is(above.getBlock()) ? 1 : 0;
		}
		return "snow on " + snow + " blocks, " + layers + " layers, ice on " + ice + ", grass that doesn't fit " + wrongGrass + ", half plants " + halfPlants;
	}

	private static void sprint(ClientGameTestContext context, TestServerContext server, int count) {
		server.runCommand("tick sprint " + count);
		TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 600);
	}

	private static boolean loaded(ServerLevel level, int cx, int cz) {
		for (int i = -RADIUS; i < RADIUS; i++) {
			for (int j = -RADIUS; j < RADIUS; j++) {
				if (!level.getChunkSource().hasChunk(cx + i, cz + j)) {
					return false;
				}
			}
		}
		return true;
	}

	/** What opening a chest with a treasure map in it does, step by step. */
	private static ItemStack treasureMap(MinecraftServer server, int x, int z) {
		ServerLevel level = server.overworld();
		long start = System.nanoTime();
		BlockPos found = level.findNearestMapStructure(StructureTags.ON_TREASURE_MAPS, new BlockPos(x, 64, z), 50, true);
		long searched = System.nanoTime();
		BlockPos center = found == null ? new BlockPos(x, 64, z) : found;
		ItemStack map = MapItem.create(level, center.getX(), center.getZ(), (byte) 2, true, true);
		long created = System.nanoTime();
		MapItem.renderBiomePreviewMap(level, map);
		long drawn = System.nanoTime();
		System.out.printf("[Performance] treasure map at %d %d: search %.0f ms (found %s), create %.0f ms, draw %.0f ms%n", x, z,
			(searched - start) / 1e6, found, (created - searched) / 1e6, (drawn - created) / 1e6);
		return map;
	}

	private static int drawn(ItemStack map, MinecraftServer server) {
		int count = 0;
		for (byte color : MapItem.getSavedData(map, server.overworld()).colors) {
			count += color != 0 ? 1 : 0;
		}
		return count;
	}

	private static void measure(String name, Runnable work) {
		try (Recording recording = new Recording()) {
			recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(10));
			recording.start();
			int first = ticks;
			work.run();
			int last = ticks;
			recording.stop();
			long[] times = new long[Math.min(last - first, TIMES.length)];
			TreeMap<Instant, Long> slow = new TreeMap<>();
			for (int i = 0; i < times.length; i++) {
				int at = first + i & TIMES.length - 1;
				times[i] = TIMES[at];
				if (times[i] > SLOW) {
					slow.put(STARTS[at], times[i]);
				}
			}
			Arrays.sort(times);
			System.out.printf("[Performance] %s: %d ticks, average %.2f ms, 99%% under %.2f ms, worst %.1f ms, %d slow%n", name, times.length,
				Arrays.stream(times).average().orElse(0) / 1e6, at(times, 0.99), at(times, 1), slow.size());
			Path file = Files.createTempFile("performance", ".jfr");
			recording.dump(file);
			List<RecordedEvent> samples = RecordingFile.readAllEvents(file).stream()
				.filter(e -> e.getEventType().getName().equals("jdk.ExecutionSample") && e.getThread("sampledThread") != null && e.getStackTrace() != null).toList();
			Files.delete(file);
			List<RecordedEvent> server = samples.stream().filter(e -> "Server thread".equals(e.getThread("sampledThread").getJavaName())).toList();
			report("server thread", server);
			report("slow ticks", server.stream().filter(e -> {
				var tick = slow.floorEntry(e.getStartTime());
				return tick != null && e.getStartTime().isBefore(tick.getKey().plusNanos(tick.getValue()));
			}).toList());
			report("other threads", samples.stream().filter(e -> !server.contains(e)).toList());
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private static double at(long[] sorted, double part) {
		return sorted.length == 0 ? 0 : sorted[(int) ((sorted.length - 1) * part)] / 1e6;
	}

	/** Which of our methods the time goes to: called by Minecraft ("from") and at work themselves ("in"), and what the rest is. */
	private static void report(String what, List<RecordedEvent> samples) {
		int ours = 0;
		Map<String, Integer> entry = new HashMap<>();
		Map<String, Integer> self = new HashMap<>();
		Map<String, Integer> called = new HashMap<>();
		Map<String, Integer> rest = new HashMap<>();
		for (RecordedEvent event : samples) {
			String outer = null, inner = null;
			Set<String> game = new HashSet<>();
			for (RecordedFrame frame : event.getStackTrace().getFrames()) {
				String type = frame.getMethod().getType().getName();
				String method = frame.getMethod().getName();
				String name = type.substring(type.lastIndexOf('.') + 1) + "." + method.substring(method.lastIndexOf('$') + 1);
				if (type.startsWith("net.livingseasons.") && !type.contains(".test.") || method.contains("livingseasons$")) {
					inner = inner == null ? name : inner;
					outer = name;
				} else if (type.startsWith("net.minecraft.") && outer == null) {
					game.add(name);
				}
			}
			if (outer != null) {
				ours++;
				entry.merge(outer, 1, Integer::sum);
				self.merge(inner, 1, Integer::sum);
				game.forEach(name -> called.merge(name, 1, Integer::sum));
			} else {
				game.forEach(name -> rest.merge(name, 1, Integer::sum));
			}
		}
		System.out.printf("[Performance]   %s: ours %.1f%% of %d samples%n", what, 100.0 * ours / Math.max(1, samples.size()), samples.size());
		print("from", entry, samples.size(), 8);
		print("in", self, samples.size(), 8);
		print("called by us", called, samples.size(), 16);
		print("Minecraft", rest, samples.size(), 16);
	}

	private static void print(String what, Map<String, Integer> counts, int all, int most) {
		StringBuilder line = new StringBuilder("[Performance]     " + what + ":");
		counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(most)
			.forEach(e -> line.append(String.format(" %s %.1f%%", e.getKey(), 100.0 * e.getValue() / all)));
		System.out.println(line);
	}
}
