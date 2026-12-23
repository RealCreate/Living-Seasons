package net.livingseasons.worldgen.villages;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.RunestoneBlock;
import net.livingseasons.runes.Runestones;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.villages.HouseArchitect.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * A sketch of a small village on real land, for pictures: LS_ONLY=HamletTest, LS_STYLE slate, brick, plaster or mud, LS_BIOME a pattern
 * for the biome to stand in.
 */
public class HamletTest implements FabricClientGameTest {
	private record Lot(Kind kind, int x, int z, Direction front, boolean mirrored, int wide, int deep) {
	}

	private static final Lot[] LOTS = {
		new Lot(Kind.HALL, 1, 13, Direction.NORTH, false, 17, 9),
		new Lot(Kind.HOUSE, -17, 3, Direction.EAST, false, 9, 9),
		new Lot(Kind.COTTAGE, -13, -16, Direction.SOUTH, false, 9, 7),
		new Lot(Kind.HOUSE, 6, -16, Direction.SOUTH, true, 9, 9),
		new Lot(Kind.COTTAGE, 19, -5, Direction.WEST, true, 9, 7),
		new Lot(Kind.COTTAGE, 23, 13, Direction.WEST, false, 9, 7),
		new Lot(Kind.COTTAGE, -27, 20, Direction.EAST, true, 9, 7),
		new Lot(Kind.WELL, -3, -1, Direction.NORTH, false, 5, 5),
		new Lot(Kind.STALL, 7, -7, Direction.SOUTH, false, 5, 3),
		new Lot(Kind.STALL, 10, 5, Direction.WEST, false, 5, 3)};
	private static final int R = 44;

	private final int[] land = new int[(2 * R + 1) * (2 * R + 1)];
	private int cx, cz;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String named = System.getenv().getOrDefault("LS_STYLE", "brick");
		HouseStyle style = switch (named) {
			case "slate" -> HouseStyle.SLATE;
			case "plaster" -> HouseStyle.PLASTER;
			case "mud" -> HouseStyle.MUD;
			default -> HouseStyle.BRICK;
		};
		String biome = System.getenv().getOrDefault("LS_BIOME", ".*(plains|meadow).*");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			for (String command : List.of("gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false", "gamerule advance_weather false",
				"time set " + System.getenv().getOrDefault("LS_TIME", "2500"), "weather clear", "season set " + System.getenv().getOrDefault("LS_SEASON", "summer 3"), "effect give @a night_vision infinite 0 true")) {
				server.runCommand(command);
			}
			context.runOnClient(client -> {
				client.gui.hud.toggle();
				client.options.renderDistance().set(2);
				client.options.broadcastOptions();
			});
			int[] at = server.computeOnServer(s -> find(s.overworld(), biome));
			cx = at[0];
			cz = at[1];
			System.out.printf("[Hamlet] %s at %d %d%n", named, cx, cz);
			server.runCommand("tp @a " + cx + " 180 " + cz);
			server.runCommand(String.format("forceload add %d %d %d %d", cx - 100, cz - 100, cx + 100, cz + 100));
			TestCompat.waitFor(context, server, s -> {
				for (int x = cx - 100 >> 4; x <= cx + 100 >> 4; x++) {
					for (int z = cz - 100 >> 4; z <= cz + 100 >> 4; z++) {
						if (s.overworld().getChunkSource().getChunkNow(x, z) == null) {
							return false;
						}
					}
				}
				return true;
			}, 20 * 200);
			int y = server.computeOnServer(s -> build(s.overworld(), style));
			context.runOnClient(client -> {
				client.options.renderDistance().set(8);
				client.options.broadcastOptions();
			});
			context.waitTicks(60);
			shot(context, sp, named + "_air", cx - 28, y + 22, cz - 33, cx + 1, y + 1, cz + 1);
			shot(context, sp, named + "_square", cx + 14, y + 10, cz - 12, cx - 3, y + 3, cz + 4);
			shot(context, sp, named + "_street", cx + 34, y + 5, cz + 4, cx - 2, y + 5, cz - 1);
			shot(context, sp, named + "_side", cx + 37, y + 15, cz - 28, cx + 2, y + 2, cz);
			for (String command : List.of("effect clear @a", "time set 13100")) {
				server.runCommand(command);
			}
			context.waitTicks(20);
			shot(context, sp, named + "_evening", cx - 36, y + 9, cz - 10, cx, y + 5, cz + 3);
		}
	}

	/** A gentle hillside in the open. */
	private static int[] find(ServerLevel level, String biome) {
		var source = level.getChunkSource();
		int[] best = null;
		double least = 1e9;
		for (int ring = 0; ring < 80 && (least > 6 || ring < 12); ring++) {
			for (int gx = -ring; gx <= ring; gx++) {
				for (int gz = -ring; gz <= ring; gz += Math.abs(gx) == ring ? 1 : Math.max(1, 2 * ring)) {
					int x = gx * 80, z = gz * 80;
					int y = source.getGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState());
					if (y < level.getSeaLevel() + 2 || !net.livingseasons.compat.Compat.biomeLookup(source.getGenerator(), source.randomState()).at(x >> 2, y + 1 >> 2, z >> 2).getRegisteredName().matches(biome)) {
						continue;
					}
					int low = y, high = y;
					for (int dx = -30; dx <= 30; dx += 15) {
						for (int dz = -30; dz <= 30; dz += 15) {
							int h = source.getGenerator().getFirstOccupiedHeight(x + dx, z + dz, Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState());
							low = Math.min(low, h);
							high = Math.max(high, h);
						}
					}
					double score = Math.abs(high - low - 8) + (low < level.getSeaLevel() + 1 ? 20 : 0) + ring * 0.1;
					if (score < least) {
						least = score;
						best = new int[] {x, z};
					}
				}
			}
		}
		if (best == null) {
			throw new AssertionError("no place for a village");
		}
		return best;
	}

	private int land(int x, int z) {
		return land[Math.clamp(x + R, 0, 2 * R) * (2 * R + 1) + Math.clamp(z + R, 0, 2 * R)];
	}

	private static BlockPos corner(Lot lot) {
		// The middle of the front stands at x z.
		return new BlockPos(lot.x, 0, lot.z).subtract(HousePlan.turn(new BlockPos(lot.wide / 2, 0, 0), turn(lot), lot.mirrored));
	}

	private static Rotation turn(Lot lot) {
		return switch (lot.front) {
			case SOUTH -> Rotation.CLOCKWISE_180;
			case EAST -> Rotation.CLOCKWISE_90;
			case WEST -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	private int build(ServerLevel level, HouseStyle style) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		// Clear trees, and learn how the land lies.
		for (int x = -R; x <= R; x++) {
			for (int z = -R; z <= R; z++) {
				int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, cx + x, cz + z);
				BlockState state;
				while (!(state = level.getBlockState(pos.set(cx + x, y, cz + z))).isSolidRender() || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) {
					if (Math.hypot(x, z) < R - 4 && !state.isAir() && state.getFluidState().isEmpty()) {
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
					}
					y--;
				}
				land[(x + R) * (2 * R + 1) + z + R] = y;
			}
		}
		HousePlan dice = new HousePlan(77);
		int square = land(0, 0);
		int[] floors = new int[LOTS.length];
		List<HousePlan> plans = new ArrayList<>();
		List<int[]> built = new ArrayList<>();
		for (int i = 0; i < LOTS.length; i++) {
			Lot lot = LOTS[i];
			HousePlan plan = HouseArchitect.draw(lot.kind == Kind.HOUSE && style == HouseStyle.MUD ? Kind.TERRACE : lot.kind, style.variant(new double[] {0.5, 0.1, 0.8, 0.6, 0.2, 0.5, 0.75, 0.5, 0.5, 0.5}[i]), 31L * i + 5);
			plans.add(plan);
			BlockPos corner = corner(lot);
			int[] heights = plan.feet.stream().map(f -> HousePlan.turn(f, turn(lot), lot.mirrored)).mapToInt(f -> land(corner.getX() + f.getX(), corner.getZ() + f.getZ())).sorted().toArray();
			floors[i] = heights[heights.length / 2];
			for (BlockPos foot : plan.feet) {
				BlockPos at = corner.offset(HousePlan.turn(foot, turn(lot), lot.mirrored));
				built.add(new int[] {at.getX(), at.getZ(), floors[i]});
			}
		}
		// Slope the land to the houses.
		int[] shaped = land.clone();
		for (int x = -R; x <= R; x++) {
			for (int z = -R; z <= R; z++) {
				double near = 1e9, sum = 0, weights = 0;
				for (int[] b : built) {
					double d = Math.hypot(b[0] - x, b[1] - z);
					near = Math.min(near, d);
					double w = 1 / Math.pow(d + 0.01, 4);
					sum += w * b[2];
					weights += w;
				}
				double free = near < 1 ? 0 : 0.8 * near * near / (near + 7), aim = sum / weights, off = land(x, z) - aim;
				shaped[(x + R) * (2 * R + 1) + z + R] = near > 24 ? land(x, z) : (int) Math.round(aim + Math.clamp(off, -free, free));
			}
		}
		for (int x = -R; x <= R; x++) {
			for (int z = -R; z <= R; z++) {
				int from = land(x, z), to = shaped[(x + R) * (2 * R + 1) + z + R];
				BlockState top = level.getBlockState(pos.set(cx + x, from, cz + z)), under = level.getBlockState(pos.setY(from - 1));
				for (int y = Math.min(from, to) - 2; y <= Math.max(from, to) + 1; y++) {
					if (y <= to || y <= from) {
						level.setBlock(pos.set(cx + x, y, cz + z), y > to ? Blocks.AIR.defaultBlockState() : y == to ? top : under, 2 | 16);
					}
				}
			}
		}
		System.arraycopy(shaped, 0, land, 0, land.length);

		// Paths from every door to the square, and one out of the village.
		for (int x = -9; x <= 11; x++) {
			for (int z = -8; z <= 8; z++) {
				double r = Math.hypot((x - 1) / 10.0, z / 8.5) + dice.roll(x, 0, z, 1) * 0.12;
				if (r < 1) {
					pave(level, dice, x, z, style, r < 0.85 ? 1 : 0.6);
				}
			}
		}
		for (Lot lot : LOTS) {
			if (lot.kind.ordinal() < 4) {
				int out = lot.kind == Kind.COTTAGE ? 3 : 2, door = lot.kind == Kind.COTTAGE ? lot.mirrored ? -2 : 2 : lot.kind == Kind.HALL ? 1 : 0;
				Direction right = lot.front.getClockWise();
				path(level, dice, style, lot.x + lot.front.getStepX() * out - right.getStepX() * door, lot.z + lot.front.getStepZ() * out - right.getStepZ() * door, 0, 0);
			}
		}
		path(level, dice, style, -43, -6, -8, -1);
		path(level, dice, style, 43, 3, 9, 1);

		for (int i = 0; i < LOTS.length; i++) {
			BlockPos corner = corner(LOTS[i]).offset(cx, floors[i], cz);
			HouseShowroomTest.place(level, plans.get(i), corner, turn(LOTS[i]), LOTS[i].mirrored);
		}
		garden(level, dice, style, -14, 16, 8, 6);
		garden(level, dice, style, 19, -20, 8, 6);
		garden(level, dice, style, -31, -22, 8, 6);
		garden(level, dice, style, -4, -34, 8, 6);
		garden(level, dice, style, 6, 27, 8, 6);
		for (int[] lamp : new int[][] {{-10, -6}, {12, -3}, {-9, 9}, {13, 9}, {-22, -7}, {32, 0}}) {
			lamp(level, style, lamp[0], lamp[1]);
		}
		runestone(level, 4, 1);
		bench(level, style, -6, 5);
		bench(level, style, 2, -7);
		for (int[] villager : new int[][] {{0, 5}, {6, -4}, {-7, -3}, {8, 2}, {-14, -9}, {14, 0}}) {
			var one = net.minecraft.world.entity.EntityTypes.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			if (one != null) {
				one.snapTo(cx + villager[0] + 0.5, top(level, villager[0], villager[1]) + 1, cz + villager[1] + 0.5, 0, 0);
				level.addFreshEntity(one);
			}
		}
		return square;
	}

	private int top(ServerLevel level, int x, int z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + x, cz + z) - 1;
	}

	private boolean free(ServerLevel level, int x, int z) {
		BlockPos at = new BlockPos(cx + x, land(x, z) + 1, cz + z);
		return level.getBlockState(at).canBeReplaced() && level.getBlockState(at.above(2)).isAir();
	}

	private void pave(ServerLevel level, HousePlan dice, int x, int z, HouseStyle style, double share) {
		double roll = dice.patch(x, 0, z, 60);
		if (dice.roll(x, 0, z, 61) > share) {
			return;
		}
		boolean square = Math.hypot((x - 1) / 10.0, z / 8.5) < 1;
		Block stone = style == HouseStyle.MUD ? Blocks.MUD_BRICKS : style == HouseStyle.PLASTER ? Blocks.POLISHED_DIORITE : Blocks.STONE_BRICKS;
		BlockState state = square ? (roll < 0.35 ? style.foot().at(0.7) : roll < 0.75 ? stone.defaultBlockState() : Blocks.GRAVEL.defaultBlockState())
			: roll < 0.3 ? Blocks.GRAVEL.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState();
		level.setBlock(new BlockPos(cx + x, land(x, z), cz + z), state, 2 | 16);
	}

	private void path(ServerLevel level, HousePlan dice, HouseStyle style, double x0, double z0, double x1, double z1) {
		double length = Math.hypot(x1 - x0, z1 - z0);
		for (double t = 0; t <= length; t += 0.5) {
			double bend = Math.sin(t / length * Math.PI) * 2.5 * Math.sin(x0 + z0);
			double x = x0 + (x1 - x0) * t / length - (z1 - z0) / length * bend, z = z0 + (z1 - z0) * t / length + (x1 - x0) / length * bend;
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					int px = (int) Math.floor(x) + dx, pz = (int) Math.floor(z) + dz;
					double d = Math.hypot(px + 0.5 - x, pz + 0.5 - z);
					if (d < 1.7 && Math.abs(px) <= R && Math.abs(pz) <= R) {
						pave(level, dice, px, pz, style, d < 1.1 ? 1 : 0.65);
					}
				}
			}
		}
	}

	private void garden(ServerLevel level, HousePlan dice, HouseStyle style, int x0, int z0, int wide, int deep) {
		Block[] crops = {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS};
		int[] heights = new int[(wide + 1) * (deep + 1)];
		for (int x = 0; x <= wide; x++) {
			for (int z = 0; z <= deep; z++) {
				heights[x * (deep + 1) + z] = land(x0 + x, z0 + z);
				if (!free(level, x0 + x, z0 + z)) {
					return;
				}
			}
		}
		Arrays.sort(heights);
		int y = heights[heights.length / 2];
		for (int x = 0; x <= wide; x++) {
			for (int z = 0; z <= deep; z++) {
				BlockPos at = new BlockPos(cx + x0 + x, y, cz + z0 + z);
				boolean edge = x == 0 || z == 0 || x == wide || z == deep;
				for (int up = 1; up < 4; up++) {
					level.setBlock(at.above(up), Blocks.AIR.defaultBlockState(), 2 | 16);
				}
				for (int down = 1; down < 5 && !level.getBlockState(at.below(down)).isSolidRender(); down++) {
					level.setBlock(at.below(down), Blocks.DIRT.defaultBlockState(), 2 | 16);
				}
				if (edge) {
					level.setBlock(at, style.foot().at(dice.patch(x0 + x, 0, z0 + z, 63)), 2 | 16);
					boolean gate = z == 0 && x == wide / 2;
					level.setBlock(at.above(), gate ? Blocks.AIR.defaultBlockState() : (x + z) % 5 == 0 ? Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)
						: style.fence().defaultBlockState(), 3);
				} else if (x == wide / 2) {
					level.setBlock(at, Blocks.WATER.defaultBlockState(), 2);
				} else {
					level.setBlock(at, Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmlandBlock.MOISTURE, 7), 2);
					BlockState crop = crops[(z + x0 & 0xff) % 4].defaultBlockState();
					level.setBlock(at.above(), crop.hasProperty(CropBlock.AGE) ? crop.setValue(CropBlock.AGE, 4 + (int) (dice.roll(x, 0, z, 64) * 4)) : crop, 2);
				}
			}
		}
	}

	private void lamp(ServerLevel level, HouseStyle style, int x, int z) {
		if (!free(level, x, z)) {
			return;
		}
		BlockPos at = new BlockPos(cx + x, land(x, z), cz + z);
		level.setBlock(at.above(), style.chimneyWall().defaultBlockState(), 3);
		for (int up = 2; up <= 4; up++) {
			level.setBlock(at.above(up), style.fence().defaultBlockState(), 3);
		}
		Direction side = x < 0 ? Direction.EAST : Direction.WEST;
		level.setBlock(at.above(4).relative(side), style.fence().defaultBlockState(), 3);
		level.setBlock(at.above(4), Block.updateFromNeighbourShapes(level.getBlockState(at.above(4)), level, at.above(4)), 3);
		level.setBlock(at.above(3).relative(side), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 3);
	}

	private void bench(ServerLevel level, HouseStyle style, int x, int z) {
		for (int i = 0; i < 3; i++) {
			if (free(level, x + i, z)) {
				level.setBlock(new BlockPos(cx + x + i, land(x + 1, z) + 1, cz + z), HousePlan.stair(style.plankStairs(), z > 0 ? Direction.SOUTH : Direction.NORTH, false), 3);
			}
		}
	}

	private void runestone(ServerLevel level, int x, int z) {
		BlockPos at = new BlockPos(cx + x, land(x, z) + 1, cz + z);
		RuneRock rock = RuneRock.of(level.getBiome(at), 0.3);
		BlockState stone = Runestones.BLOCKS.get(RuneKind.GREAT).get(rock).defaultBlockState();
		for (int part = 0; part < RuneKind.GREAT.height; part++) {
			level.setBlock(at.above(part), stone.setValue(RunestoneBlock.PART, part), 2);
		}
	}

	private static void shot(ClientGameTestContext context, TestSingleplayerContext sp, String name, double x, double y, double z, double atX, double atY, double atZ) {
		double yaw = Math.toDegrees(Math.atan2(-(atX - x), atZ - z)), pitch = Math.toDegrees(Math.atan2(y + 1.6 - atY, Math.hypot(atX - x, atZ - z)));
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.2f %.2f", x, y, z, yaw, pitch));
		// Leaves keep changing, so the chunks are never all drawn.
		context.waitTicks(60);
		context.takeScreenshot(TestScreenshotOptions.of("hamlet_" + name).withSize(1920, 1080));
	}
}
