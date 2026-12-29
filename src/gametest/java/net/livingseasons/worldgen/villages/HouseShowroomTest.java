package net.livingseasons.worldgen.villages;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.worldgen.villages.Buildings.Design;
import net.livingseasons.worldgen.villages.Buildings.Kind;
import net.livingseasons.worldgen.villages.Homes.Trade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Draws every kind of building in every style many times and checks that people can live in it, then builds rows of them in a flat world
 * and takes pictures. Runs with LS_ONLY=HouseShowroomTest; LS_HOUSE is a pattern for the style, LS_KIND for the kind, LS_ROLL changes the dice,
 * LS_CLOSE=1 takes every building on its own, LS_INSIDE=1 looks into the houses.
 */
public class HouseShowroomTest implements FabricClientGameTest {
	private static final int GROUND = -61;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String only = System.getenv().getOrDefault("LS_HOUSE", ".*"), kinds = System.getenv().getOrDefault("LS_KIND", ".*");
		long roll = Long.parseLong(System.getenv().getOrDefault("LS_ROLL", "1"));
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			// Only a running world knows which blocks are logs and beds.
			check();
			TestServerContext server = sp.getServer();
			for (String command : List.of("gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false", "gamerule advance_weather false",
				"gamerule spawn_mobs false", "time set 3500", "weather clear", "season set summer 3")) {
				server.runCommand(command);
			}
			context.runOnClient(client -> client.gui.hud.toggle());
			// Where every building stands once, to look for what makes no sense.
			server.runCommand("forceload add -40 -60 40 40");
			context.waitTicks(40);
			for (String style : VillageStyles.names()) {
				if (style.matches(only)) {
					server.runOnServer(s -> odd(s.overworld(), style));
				}
			}
			System.out.println("[Odd] done");
			int row = 0;
			for (String style : VillageStyles.names()) {
				if (!style.matches(only)) {
					continue;
				}
				int z0 = ++row * 160;
				List<Design> designs = new ArrayList<>();
				Trade[] trades = Trade.values();
				for (Kind kind : new Kind[] {Kind.MINE, Kind.SMITHY, Kind.STORE, Kind.SMALL, Kind.SMALL, Kind.HOME, Kind.HOME, Kind.HOME, Kind.LARGE, Kind.LARGE, Kind.HALL, Kind.CHAPEL, Kind.TOWER, Kind.TOUCH, Kind.BARN, Kind.WELL,
					Kind.STALL, Kind.FIELD, Kind.PEN, Kind.DOCK, Kind.GATE, Kind.LAMP}) {
					if (kind.name().toLowerCase(Locale.ROOT).matches(kinds)) {
						int i = designs.size();
						designs.add(new Design(kind, kind == Kind.HALL ? Trade.MAPS : kind == Kind.CHAPEL ? Trade.CLERIC : i % 2 == 0 ? Trade.NONE : trades[1 + (int) ((i + roll) % (trades.length - 1))],
							style, roll * 7919 + i * 104729L + style.hashCode()));
					}
				}
				if (designs.isEmpty()) {
					continue;
				}
				// Two rows, the front ones low and the back ones tall.
				server.runCommand("tp @a 40 -40 " + (z0 - 30));
				context.waitTicks(40);
				int[] end = server.computeOnServer(s -> {
					int[] x = {0, 0};
					for (int i = 0; i < designs.size(); i++) {
						int line = i < 5 ? 0 : i < 11 ? 1 : 2;
						if (i == 5 || i == 11) {
							x[0] = 0;
						}
						HousePlan plan = Buildings.get(designs.get(i));
						int[] b = plan.bounds();
						place(s.overworld(), plan, new BlockPos(x[0] - b[0], GROUND + 1, z0 + line * 26 - b[2]), Rotation.NONE, false);
						x[0] += b[3] - b[0] + 4;
						x[1] = Math.max(x[1], x[0]);
					}
					return x;
				});
				context.waitTicks(20);
				if (System.getenv("LS_INSIDE") != null) {
					inside(context, sp, designs, style, z0);
					continue;
				}
				if (System.getenv("LS_CLOSE") != null) {
					close(context, sp, designs, style, z0);
					continue;
				}
				double w = Math.min(end[1], 90);
				shot(context, sp, style + "_1", w * 0.5, GROUND + 22, z0 - 26, w * 0.5, GROUND + 3, z0 + 10);
				shot(context, sp, style + "_2", w * 0.12, GROUND + 9, z0 - 16, w * 0.4, GROUND + 4, z0 + 8);
				shot(context, sp, style + "_3", w * 0.95, GROUND + 26, z0 + 60, w * 0.45, GROUND + 3, z0 + 24);
			}
		}
	}

	/** Every bed and workplace can be walked to from the front door. */
	private static void check() {
		int houses = 0, beds = 0, lost = 0, big = 0;
		List<String> bad = new ArrayList<>();
		Set<String> drawn = new HashSet<>();
		long start = System.nanoTime();
		for (String style : VillageStyles.names()) {
			for (Kind kind : Kind.values()) {
				for (int i = 0; i < 24; i++) {
					Trade trade = kind == Kind.SMALL || kind == Kind.HOME || kind == Kind.LARGE ? Trade.values()[i % Trade.values().length] : kind == Kind.HALL ? Trade.MAPS : kind == Kind.CHAPEL ? Trade.CLERIC : Trade.NONE;
					HousePlan plan;
					try {
						plan = Buildings.get(new Design(kind, trade, style, i * 7717L + 3));
					} catch (RuntimeException e) {
						StackTraceElement[] at = e.getStackTrace();
						bad.add(style + " " + kind + " fails: " + e + " " + java.util.Arrays.stream(at).filter(t -> t.getClassName().contains("villages")).limit(2).toList());
						continue;
					}
					int[] b = plan.bounds();
					big = Math.max(big, Math.max(b[3] - b[0], b[5] - b[2]) + 1);
					houses++;
					if (kind.ordinal() > Kind.CHAPEL.ordinal()) {
						continue;
					}
					List<BlockPos> goals = new ArrayList<>();
					boolean job = trade.block == null;
					for (var block : plan.blocks().entrySet()) {
						BlockState state = block.getValue();
						if (state.is(net.minecraft.tags.BlockTags.BEDS) && state.getValue(net.minecraft.world.level.block.BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD) {
							goals.add(block.getKey());
							beds++;
						}
						if (trade.block != null && state.is(trade.block)) {
							goals.add(block.getKey());
							job = true;
						}
					}
					Set<BlockPos> reached = walk(plan, b);
					long missing = goals.stream().filter(goal -> Direction.stream().noneMatch(to -> reached.contains(goal.relative(to)) || reached.contains(goal.relative(to).above()) || reached.contains(goal.relative(to).below()))).count();
					if (missing > 0 || goals.isEmpty() || !job) {
						lost++;
						if (drawn.add(style.replaceAll("^(?!bamboo|ice|steppe|redwood).*", "x") + kind) && drawn.size() < 14) {
							draw(plan, b, reached, goals, style + " " + kind + " " + trade + " " + i);
						}
						bad.add(style + " " + kind + " " + trade + " " + i + (missing > 0 ? " unreachable " + missing : job ? " no bed" : " no workplace"));
					}
				}
			}
		}
		System.out.printf("[Houses] %d drawn in %d ms, %d beds, widest %d, %d with something wrong%n", houses, (System.nanoTime() - start) / 1000000, beds, big, lost);
		bad.stream().map(s -> s.replaceAll(" \\d+ ", " ")).collect(java.util.stream.Collectors.groupingBy(s -> s, java.util.TreeMap::new, java.util.stream.Collectors.counting())).forEach((k, n) -> System.out.println("[Houses]   " + n + "x " + k));
	}

	/** Builds a style's houses one after the other and reports blocks that hang in the air, would fall off, or let the rain in. */
	private static void odd(ServerLevel level, String style) {
		Map<String, Integer> count = new java.util.TreeMap<>();
		Map<String, String> example = new java.util.TreeMap<>();
		for (Kind kind : Kind.values()) {
			for (int i = 0; i < 14; i++) {
				int dice = i;
				Trade trade = kind == Kind.SMALL || kind == Kind.HOME || kind == Kind.LARGE ? Trade.values()[i % Trade.values().length] : kind == Kind.HALL ? Trade.MAPS : kind == Kind.CHAPEL ? Trade.CLERIC : Trade.NONE;
				HousePlan plan = Buildings.get(new Design(kind, trade, style, i * 7717L + 3));
				BlockPos origin = new BlockPos(0, GROUND + 1, 0);
				place(level, plan, origin, Rotation.NONE, false);
				Set<String> once = new HashSet<>();
				java.util.function.BiConsumer<String, BlockPos> report = (what, pos) -> {
					String key = kind + " " + what;
					if (once.add(key)) {
						count.merge(key, 1, Integer::sum);
						example.putIfAbsent(key, trade + " " + dice + " at " + pos.toShortString());
					}
				};
				// Everything is joined to the ground somehow.
				Set<BlockPos> solid = new HashSet<>(), joined = new HashSet<>();
				List<BlockPos> next = new ArrayList<>();
				plan.blocks().forEach((pos, state) -> {
					BlockState there = level.getBlockState(origin.offset(pos));
					if (!there.isAir()) {
						solid.add(pos);
						if (pos.getY() <= 0) {
							joined.add(pos);
							next.add(pos);
						}
						if (!there.canSurvive(level, origin.offset(pos))) {
							report.accept("falls off: " + name(there), pos);
						}
					} else if (!state.isAir()) {
						report.accept("gone: " + name(state), pos);
					}
				});
				for (int n = 0; n < next.size(); n++) {
					// Corners count too, roofs often only meet there.
					for (BlockPos near : BlockPos.betweenClosed(next.get(n).offset(-1, -1, -1), next.get(n).offset(1, 1, 1))) {
						if (solid.contains(near) && joined.add(near.immutable())) {
							next.add(near.immutable());
						}
					}
				}
				for (BlockPos pos : solid) {
					if (!joined.contains(pos)) {
						report.accept("floats: " + name(plan.get(pos.getX(), pos.getY(), pos.getZ())), pos);
					}
				}
				// Air from outside does not get in where people live, except through doors.
				if (kind.ordinal() <= Kind.CHAPEL.ordinal()) {
					int[] b = plan.bounds();
					Map<BlockPos, BlockPos> from = new java.util.HashMap<>();
					BlockPos start = new BlockPos(b[0] - 1, b[4] + 1, b[2] - 1);
					from.put(start, start);
					next.clear();
					next.add(start);
					for (int n = 0; n < next.size(); n++) {
						for (Direction to : Direction.values()) {
							BlockPos at = next.get(n).relative(to);
							if (at.getX() < b[0] - 1 || at.getX() > b[3] + 1 || at.getY() < 1 || at.getY() > b[4] + 1 || at.getZ() < b[2] - 1 || at.getZ() > b[5] + 1 || from.containsKey(at)) {
								continue;
							}
							BlockState state = plan.get(at.getX(), at.getY(), at.getZ());
							if (state == null || state.isAir() || state.is(Blocks.BAMBOO) || state.is(net.minecraft.tags.BlockTags.FENCES)) {
								from.put(at, next.get(n));
								next.add(at);
							}
						}
					}
					for (BlockPos home : plan.dwellers.keySet()) {
						if (from.containsKey(home)) {
							// The way back out, up to where nothing is overhead any more.
							StringBuilder way = new StringBuilder();
							BlockPos at = home;
							for (int steps = 0; steps < 60 && !from.get(at).equals(at); steps++, at = from.get(at)) {
								way.append(at.toShortString().replace(" ", "")).append(' ');
							}
							if (once.add("sky")) {
								count.merge(kind + " open to the sky", 1, Integer::sum);
								example.putIfAbsent(kind + " open to the sky", trade + " " + dice + ": " + way);
							}
						}
					}
				}
				plan.blocks().keySet().forEach(pos -> level.setBlock(origin.offset(pos), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS));
			}
		}
		count.forEach((what, n) -> System.out.println("[Odd] " + style + " " + n + "x " + what + " (" + example.get(what) + ")"));
	}

	private static String name(BlockState state) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}

	/** Floor plans in letters, to see what is in the way: a dot was reached, a G could not be. */
	private static void draw(HousePlan plan, int[] b, Set<BlockPos> reached, List<BlockPos> goals, String name) {
		for (int y = 1; y <= 7; y++) {
			System.out.println("[Plan] " + name + ", height " + y);
			for (int z = b[5]; z >= b[2] - 1; z--) {
				StringBuilder line = new StringBuilder();
				for (int x = b[0] - 1; x <= b[3] + 1; x++) {
					BlockPos at = new BlockPos(x, y, z);
					BlockState state = plan.get(x, y, z);
					line.append(reached.contains(at) ? '.' : goals.contains(at) ? 'G' : state == null || state.isAir() ? ' '
						: net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("stairs") ? '/' : solid(state) ? '#' : '-');
				}
				System.out.println("[Plan] " + line);
			}
		}
	}

	private static boolean passable(HousePlan plan, BlockPos pos) {
		BlockState state = plan.get(pos.getX(), pos.getY(), pos.getZ());
		return state == null || state.isAir() || state.is(net.minecraft.tags.BlockTags.DOORS) || state.is(net.minecraft.tags.BlockTags.WOOL_CARPETS) || !solid(state);
	}

	private static boolean solid(BlockState state) {
		return !state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
	}

	private static boolean stands(HousePlan plan, BlockPos pos) {
		BlockState below = plan.get(pos.getX(), pos.getY() - 1, pos.getZ());
		return pos.getY() == 1 && below == null || below != null && solid(below) && !below.is(net.minecraft.tags.BlockTags.FENCES) && !below.is(net.minecraft.tags.BlockTags.DOORS);
	}

	/** Every place that a villager outside can walk to: a step up or down at a time, two blocks of room. */
	private static Set<BlockPos> walk(HousePlan plan, int[] b) {
		Set<BlockPos> seen = new HashSet<>();
		List<BlockPos> next = new ArrayList<>(List.of(new BlockPos(b[0] - 1, 1, b[2] - 1)));
		seen.add(next.getFirst());
		for (int i = 0; i < next.size(); i++) {
			for (Direction to : Direction.Plane.HORIZONTAL) {
				for (int up = -1; up <= 1; up++) {
					BlockPos at = next.get(i).relative(to).above(up);
					if (at.getX() < b[0] - 1 || at.getX() > b[3] + 1 || at.getZ() < b[2] - 1 || at.getZ() > b[5] + 1 || at.getY() < 0 || at.getY() > 14 || seen.contains(at)) {
						continue;
					}
					if (passable(plan, at) && passable(plan, at.above()) && stands(plan, at) && (up <= 0 || passable(plan, next.get(i).above(2))) && (up >= 0 || passable(plan, at.above(2)))) {
						seen.add(at);
						next.add(at);
					}
				}
			}
		}
		return seen;
	}

	static void place(ServerLevel level, HousePlan plan, BlockPos origin, Rotation rotation, boolean mirrored) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (BlockPos foot : plan.feet) {
			BlockPos at = origin.offset(HousePlan.turn(foot, rotation, mirrored));
			for (int y = at.getY() - 1; y > at.getY() - 14 && !level.getBlockState(pos.set(at.getX(), y, at.getZ())).isSolidRender(); y--) {
				level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		List<BlockPos> set = new ArrayList<>();
		plan.each(origin, rotation, mirrored, (at, state) -> {
			level.setBlock(at, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			set.add(at);
		});
		for (BlockPos at : set) {
			BlockState state = level.getBlockState(at);
			if (!state.isAir()) {
				level.setBlock(at, Block.updateFromNeighbourShapes(state, level, at), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	/** From just inside the front door of each house, upstairs too, and of the special place. */
	private static void inside(ClientGameTestContext context, TestSingleplayerContext sp, List<Design> designs, String style, int z0) {
		int x = 0;
		for (int i = 0; i < designs.size(); i++) {
			int line = i < 5 ? 0 : i < 11 ? 1 : 2;
			if (i == 5 || i == 11) {
				x = 0;
			}
			Design design = designs.get(i);
			HousePlan plan = Buildings.get(design);
			int[] b = plan.bounds();
			int ox = x - b[0], oz = z0 + line * 26 - b[2];
			x += b[3] - b[0] + 4;
			if (design.kind() == Kind.TOUCH) {
				// The mill from behind, from its door and up its ladder.
				shot(context, sp, style + "_mill_back", ox + 9, GROUND + 5, oz + 22, ox + 5, GROUND + 7, oz + 5);
				shot(context, sp, style + "_mill_in", ox + 5.5, GROUND + 1, oz + 2.4, ox + 5.5, GROUND + 2, oz + 8);
				shot(context, sp, style + "_mill_ladder", ox + 4, GROUND + 1, oz + 4, ox + 5.5, GROUND + 6, oz + 8.5);
			}
			if (design.kind().ordinal() > Kind.LARGE.ordinal()) {
				continue;
			}
			String name = style + "_in_" + i + "_" + design.kind() + "_" + design.trade();
			for (int floor : new int[] {1, 5}) {
				List<BlockPos> free = new ArrayList<>();
				for (int px = b[0]; px <= b[3]; px++) {
					for (int pz = b[2]; pz <= b[5]; pz++) {
						int gx = px, gz = pz;
						boolean roofed = java.util.stream.IntStream.range(floor + 2, b[4]).anyMatch(y -> !plan.open(gx, y, gz));
						if (roofed && plan.get(px, floor, pz) != null && plan.open(px, floor, pz) && plan.open(px, floor + 1, pz) && plan.get(px, floor - 1, pz) != null && !plan.open(px, floor - 1, pz)
							&& px > 0 && pz > 0) {
							free.add(new BlockPos(px, floor, pz));
						}
					}
				}
				if (free.size() < 4) {
					continue;
				}
				BlockPos from = free.getFirst(), to = free.getLast();
				shot(context, sp, name + "_" + floor, ox + from.getX() + 0.5, GROUND + 1 + floor, oz + from.getZ() + 0.5, ox + to.getX() + 0.5, GROUND + 1.6 + floor, oz + to.getZ() + 0.5);
			}
		}
	}

	/** Every building on its own: from the front, from behind and across each of its floors. */
	private static void close(ClientGameTestContext context, TestSingleplayerContext sp, List<Design> designs, String style, int z0) {
		int x = 0;
		for (int i = 0; i < designs.size(); i++) {
			int line = i < 5 ? 0 : i < 11 ? 1 : 2;
			if (i == 5 || i == 11) {
				x = 0;
			}
			Design design = designs.get(i);
			HousePlan plan = Buildings.get(design);
			int[] b = plan.bounds();
			int ox = x - b[0], oz = z0 + line * 26 - b[2];
			x += b[3] - b[0] + 4;
			String name = style + "_" + i + "_" + design.kind() + "_" + design.trade();
			double cx = ox + (b[0] + b[3]) / 2.0 + 0.5, cz = oz + (b[2] + b[5]) / 2.0 + 0.5, cy = GROUND + 1 + b[4] * 0.45;
			double far = Math.max(4, Math.max(b[3] - b[0], b[4]) * 0.75);
			shot(context, sp, name + "_a_front", cx - far * 0.6, cy + far * 0.35, oz + b[2] - far, cx, cy, cz);
			shot(context, sp, name + "_b_back", cx + far * 0.6, cy + far * 0.6, oz + b[5] + far, cx, cy, cz);
			int last = -9;
			for (int floor = 1; floor < b[4]; floor++) {
				List<BlockPos> free = new ArrayList<>();
				for (int px = b[0]; px <= b[3]; px++) {
					for (int pz = b[2]; pz <= b[5]; pz++) {
						int gx = px, gy = floor, gz = pz;
						boolean roofed = java.util.stream.IntStream.range(floor + 2, b[4] + 1).anyMatch(y -> !plan.open(gx, y, gz));
						boolean walled = Direction.Plane.HORIZONTAL.stream().allMatch(to -> java.util.stream.IntStream.range(1, 16).anyMatch(n -> !plan.open(gx + to.getStepX() * n, gy + 1, gz + to.getStepZ() * n)));
						if (roofed && walled && plan.open(px, floor, pz) && plan.open(px, floor + 1, pz) && !plan.open(px, floor - 1, pz) && solid(plan.get(px, floor - 1, pz))) {
							free.add(new BlockPos(px, floor, pz));
						}
					}
				}
				if (free.size() < 5 || floor < last + 3) {
					continue;
				}
				last = floor;
				BlockPos from = free.getFirst(), to = free.getFirst();
				for (BlockPos one : free) {
					for (BlockPos two : free) {
						if (one.distSqr(two) > from.distSqr(to)) {
							from = one;
							to = two;
						}
					}
				}
				shot(context, sp, name + "_in" + floor, ox + from.getX() + 0.5, GROUND + 1 + floor, oz + from.getZ() + 0.5, ox + to.getX() + 0.5, GROUND + 1.2 + floor, oz + to.getZ() + 0.5);
			}
		}
	}

	private static void shot(ClientGameTestContext context, TestSingleplayerContext sp, String name, double x, double y, double z, double atX, double atY, double atZ) {
		double yaw = Math.toDegrees(Math.atan2(-(atX - x), atZ - z));
		double pitch = Math.toDegrees(Math.atan2(y + 1.6 - atY, Math.hypot(atX - x, atZ - z)));
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.2f %.2f", x, y, z, yaw, pitch));
		context.waitTicks(System.getenv("LS_CLOSE") != null ? 12 : 30);
		context.takeScreenshot(TestScreenshotOptions.of("house_" + name).withSize(1280, 720));
	}
}
