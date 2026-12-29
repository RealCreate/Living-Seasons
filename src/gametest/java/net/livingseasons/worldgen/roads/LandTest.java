package net.livingseasons.worldgen.roads;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Looks at places in a new world for what hangs in the air and for water that runs down open hillsides. LS_ONLY=LandTest, LS_SEED the seed,
 * LS_SPOTS="name x y z yaw pitch;..." the places (a picture of each), LS_AROUND how many chunks around each are searched.
 */
public class LandTest implements FabricClientGameTest {
	private static final String SEED = "-2605215076140353130";
	/** Where a road cuts through a hill in a jungle, and a jungle temple that stood in a village. */
	private static final String SPOTS = "cut 886 88 -259 83 -26;temple 570 104 -205 -70 20";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		int around = Integer.parseInt(System.getenv().getOrDefault("LS_AROUND", "4"));
		int floating = 0;
		context.runOnClient(client -> WorldSettings.pick(new WorldSettings()));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false)
				.adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", SEED))).create()) {
			var server = sp.getServer();
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
					"gamerule advance_weather false", "gamerule spawn_monsters false", "time set noon", "weather clear", "season set summer 3", "effect give @a night_vision infinite 0 true"}) {
				server.runCommand(command);
			}
			context.runOnClient(client -> {
				client.gui.hud.toggle();
				client.options.renderDistance().set(Math.max(6, around));
			});
			List<String> spots = new ArrayList<>(List.of(System.getenv().getOrDefault("LS_SPOTS", SPOTS).split(";")));
			int cuts = Integer.parseInt(System.getenv().getOrDefault("LS_CUTS", "0"));
			if (cuts > 0) {
				spots.addAll(server.computeOnServer(s -> cuts(s.overworld(), cuts)));
			}
			for (String spot : spots) {
				String[] at = spot.trim().split(" ");
				int cx = (int) Math.floor(Double.parseDouble(at[1])) >> 4, cz = (int) Math.floor(Double.parseDouble(at[3])) >> 4;
				server.runCommand("tp @a " + String.join(" ", List.of(at).subList(1, at.length)));
				TestCompat.waitFor(context, server, s -> {
					for (int x = cx - around - 1; x <= cx + around + 1; x++) {
						for (int z = cz - around - 1; z <= cz + around + 1; z++) {
							if (s.overworld().getChunkSource().getChunkNow(x, z) == null) {
								return false;
							}
						}
					}
					return true;
				}, 20 * 400);
				context.waitTicks(200);
				int here = server.computeOnServer(s -> search(s.overworld(), at[0], cx, cz, around));
				// In a jungle single leaves always hang beside their tree.
				floating += at[0].startsWith("cut") ? here : 0;
				context.takeScreenshot(TestScreenshotOptions.of("land_" + at[0]).withSize(1280, 720));
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		// A tree may lose a vine or a blade of grass its block in other ways.
		if (floating > 10) {
			throw new AssertionError(floating + " plants hang in the air");
		}
	}

	/** Where roads run deepest between walls that they cut. */
	private static List<String> cuts(ServerLevel level, int wanted) {
		RoadNetwork network = VillageRoads.network(level);
		record Cut(Road road, int at, int deep) {
		}
		Map<String, Cut> found = new TreeMap<>();
		for (Village village : network.villagesWithin(600, -200, Integer.parseInt(System.getenv().getOrDefault("LS_RADIUS", "900")))) {
			System.out.printf("[Land] village at %.0f %.0f%n", village.x, village.z);
			for (RoadNetwork.Link link : network.linksOf(village)) {
				network.road(link).ifPresent(road -> {
					for (int i = 40; i < road.length - 40; i += 4) {
						int deep = road.kind[i] == Road.GROUND ? network.ground((int) road.x[i], (int) road.z[i], road.y[i]) - road.y[i] : 0;
						Cut other = found.get(road.id + "/" + i / 60);
						if (deep >= 7 && (other == null || other.deep < deep)) {
							found.put(road.id + "/" + i / 60, new Cut(road, i, deep));
						}
					}
				});
			}
		}
		return found.values().stream().sorted((a, b) -> b.deep - a.deep).limit(wanted).map(c -> {
			double dx = c.road.x[c.at + 1] - c.road.x[c.at - 1], dz = c.road.z[c.at + 1] - c.road.z[c.at - 1];
			return "cut" + c.deep + " " + c.road.x[c.at] + " " + (c.road.y[c.at] + 2) + " " + c.road.z[c.at] + " " + Math.round(Math.toDegrees(Math.atan2(-dx, dz))) + " -15";
		}).toList();
	}

	private static int search(ServerLevel level, String name, int cx, int cz, int around) {
		int x0 = cx - around << 4, z0 = cz - around << 4, x1 = (cx + around << 4) + 15, z1 = (cz + around << 4) + 15;
		Map<String, Integer> kinds = new TreeMap<>();
		List<String> where = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		int floating = 0, outlets = 0;
		List<String> water = new ArrayList<>();
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				for (int y = 63; y <= top; y++) {
					BlockPos p = new BlockPos(x, y, z);
					BlockState state = level.getBlockState(p);
					if (state.isAir()) {
						continue;
					}
					if (state.getFluidState().isSource() && y > 64 && state.liquid()) {
						for (Direction side : Direction.Plane.HORIZONTAL) {
							BlockPos next = p.relative(side);
							if (!level.getFluidState(next).isSource() && !level.getBlockState(next).isSolid() && level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, next.getX(), next.getZ()) <= y + 1) {
								outlets++;
								water.add(p.toShortString());
								break;
							}
						}
						continue;
					}
					boolean loose = false;
					if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) {
						loose = !seen.contains(p) && !held(level, p, seen);
					} else if (state.getCollisionShape(level, p).isEmpty() && !state.liquid()) {
						loose = !state.canSurvive(level, p);
					}
					if (loose) {
						floating++;
						kinds.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), 1, Integer::sum);
						where.add(p.toShortString());
					}
				}
			}
		}
		System.out.println("[Land] at " + spotOf(cx, cz));
		System.out.printf("[Land] %s: %d hang in the air %s %s%n", name, floating, kinds, where.stream().limit(12).collect(Collectors.joining("; ")));
		System.out.printf("[Land] %s: %d springs on open land above the sea: %s%n", name, outlets, water.stream().limit(20).collect(Collectors.joining("; ")));
		return floating;
	}

	private static String spotOf(int cx, int cz) {
		return (cx << 4) + " " + (cz << 4);
	}

	/** Whether leaves and wood hang together with something that stands on the ground. Remembers what it saw. */
	private static boolean held(ServerLevel level, BlockPos start, Set<BlockPos> seen) {
		ArrayDeque<BlockPos> open = new ArrayDeque<>(List.of(start));
		seen.add(start);
		boolean held = false;
		int count = 0;
		while (!open.isEmpty() && count++ < 60000) {
			BlockPos p = open.poll();
			for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
				BlockState state = level.isLoaded(q) ? level.getBlockState(q) : null;
				if (state == null) {
					held = true;
				} else if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) {
					if (seen.add(q.immutable())) {
						open.add(q.immutable());
					}
				} else if (state.isSolidRender()) {
					held = true;
				}
			}
		}
		return held;
	}
}
