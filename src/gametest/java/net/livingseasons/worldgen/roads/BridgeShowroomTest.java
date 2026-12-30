package net.livingseasons.worldgen.roads;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds every bridge design over a river or ravine in an empty world, checks that each can be walked without jumping,
 * and photographs it. LS_BRIDGE picks designs by name, LS_WOOD=cherry,mangrove the wood of each, LS_ROLL changes the random details,
 * LS_HALF=2 draws them as narrow as in worlds from before there were carts.
 */
public class BridgeShowroomTest implements FabricClientGameTest {
	static final int BANK = 90;
	private static final int HALF = Integer.parseInt(System.getenv().getOrDefault("LS_HALF", "" + Road.WIDE));

	record Show(BridgeDesign design, Masonry stone, Timber wood, int length, int deep, int rise) {
	}

	static final Show[] SHOWS = {
		new Show(BridgeDesign.SMALL, Masonry.STONE, Timber.OAK, 8, 4, 0),
		new Show(BridgeDesign.TIMBER, Masonry.STONE, Timber.SPRUCE, 42, 10, 0),
		new Show(BridgeDesign.FLOWERS, Masonry.STONE, Timber.OAK, 30, 8, 0),
		new Show(BridgeDesign.COVERED, Masonry.STONE, Timber.SPRUCE, 24, 7, 0),
		new Show(BridgeDesign.COLUMNS, Masonry.MUD, Timber.OAK, 26, 9, 0),
		new Show(BridgeDesign.ARCH, Masonry.STONE, Timber.OAK, 34, 9, 0),
		new Show(BridgeDesign.OVERGROWN, Masonry.MOSSY, Timber.OAK, 32, 8, 0),
		new Show(BridgeDesign.BATTLEMENT, Masonry.TUFF, Timber.OAK, 36, 10, 2),
		new Show(BridgeDesign.VIADUCT, Masonry.SLATE, Timber.OAK, 56, 11, 0),
		new Show(BridgeDesign.AQUEDUCT, Masonry.TUFF, Timber.OAK, 62, 32, 3),
		new Show(BridgeDesign.GRAND, Masonry.STONE, Timber.OAK, 60, 11, 0),
		new Show(BridgeDesign.ROPE, Masonry.STONE, Timber.OAK, 46, 36, 2)};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		List<String> failures = new ArrayList<>();
		long roll = Long.parseLong(System.getenv().getOrDefault("LS_ROLL", "1"));
		String only = System.getenv().getOrDefault("LS_BRIDGE", ".*");
		String[] woods = System.getenv("LS_WOOD") == null ? null : System.getenv("LS_WOOD").split(",");
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String command : List.of("gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false", "gamerule advance_weather false", "time set 4200",
				"weather clear", "season set summer 3")) {
				server.runCommand(command);
			}
			for (int k = 0; k < SHOWS.length; k++) {
				Show show = SHOWS[k];
				String name = show.design.name().toLowerCase(Locale.ROOT);
				if (woods != null) {
					Timber wood = Timber.valueOf(woods[k % woods.length].toUpperCase(Locale.ROOT));
					if (!wood.here) {
						failures.add(wood + " is not there");
					}
					show = new Show(show.design, show.stone, wood, show.length, show.deep, show.rise);
				}
				Show built = show;
				if (!name.matches(only)) {
					continue;
				}
				int z = k * 160;
				server.runCommand("tp @a 0 " + (BANK + 30) + " " + z);
				context.waitTicks(20);
				server.computeOnServer(s -> {
					build(s.overworld(), built, z, roll, failures);
					return null;
				});
				double half = show.length / 2.0;
				double away = 9 + show.length * 0.3;
				double low = show.deep > 20 ? 6 : 0;
				shot(context, sp, name + "_1", half + away * 0.55, BANK + 1 + away * 0.18 - low, z + away, half - 1, BANK + 1 - low, z);
				shot(context, sp, name + "_2", half - 8, BANK + 5, z + 11.5, half + 1, BANK + 1, z);
				shot(context, sp, name + "_3", -5, BANK + 3, z + 0.5, half, BANK + 1.5, z + 0.5);
				// Up at the arches from just above the water.
				shot(context, sp, name + "_under", half * 0.8, BANK - 1.5 - low, z + 12, half * 0.45, BANK + 2 - low * 0.5, z);
				// Straight at the middle arch.
				shot(context, sp, name + "_side", half - 0.5, BANK - 2 - low, z + 15, half - 0.5, BANK - 0.5 - low * 0.5, z);
				if (show.design == BridgeDesign.ROPE) {
					// Over the shoulder of the near tower, with the whole bridge in view.
					shot(context, sp, name + "_4", -10, BANK + 10, z + 13, half * 0.55, BANK + 5, z);
				}
			}
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("Bridge test failed: " + String.join("; ", failures));
		}
	}

	private static void shot(ClientGameTestContext context, TestSingleplayerContext sp, String name, double x, double y, double z, double atX, double atY, double atZ) {
		double yaw = Math.toDegrees(Math.atan2(-(atX - x), atZ - z));
		double pitch = Math.toDegrees(Math.atan2(y + 1.6 - atY, Math.hypot(atX - x, atZ - z)));
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.2f %.2f", x, y, z, yaw, pitch));
		context.waitTicks(12);
		TestCompat.waitForChunksRender(sp);
		context.takeScreenshot("bridge_" + name);
	}

	static void build(ServerLevel level, Show show, int z0, long roll, List<String> failures) {
		int length = show.length;
		int[] floor = new int[length];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int water = show.deep > 20 ? BANK - show.deep + 3 : BANK - 2;
		for (int a = -26; a < length + 26; a++) {
			double t = Math.clamp((a + 0.5) / length, 0, 1);
			double steep = show.deep > 20 ? 6 : 2.5;
			double bed = show.deep * (1 - Math.pow(Math.abs(2 * t - 1), steep));
			int bank = a * 2 < length ? BANK : BANK + show.rise;
			for (int z = -26; z <= 26; z++) {
				int ground = bank - (int) Math.round(bed + (bed > 1 && bed < show.deep - 1 ? RoadBuilder.hash(5, a / 3, z / 3, 1) * 2 - 1 : 0));
				if (z == 0 && a >= 0 && a < length) {
					floor[a] = ground;
				}
				for (int y = BANK - show.deep - 3; y <= Math.max(ground, water); y++) {
					BlockState state = y > ground ? Blocks.WATER.defaultBlockState() : y == ground && ground >= water ? Blocks.GRASS_BLOCK.defaultBlockState()
						: y > ground - 3 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
					level.setBlock(pos.set(a, y, z0 + z), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
		}
		Blueprint bridge = BridgeArchitect.draw(HALF, show.design, show.stone, show.wood, 0, z0, true, BANK, BANK + show.rise, floor, water, roll);
		for (int cx = -2; cx <= (length + 16) >> 4; cx++) {
			for (int cz = (z0 >> 4) - 1; cz <= (z0 >> 4) + 1; cz++) {
				bridge.build(new RoadBuilder(null, level, level.getChunk(cx, cz), level.structureManager()), cx, cz);
			}
		}
		for (int x = -14; x < length + 14; x++) {
			for (int z = z0 - 8; z <= z0 + 8; z++) {
				for (int y = BANK - show.deep; y < BANK + 24; y++) {
					BlockState state = level.getBlockState(pos.set(x, y, z));
					if (!state.isAir() && !state.is(Blocks.WATER)) {
						level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					}
				}
			}
		}
		walk(level, show, bridge, z0, failures);
	}

	/** Goes along every lane from bank to bank, with room for a loaded cart above it on the wide ones. */
	private static void walk(ServerLevel level, Show show, Blueprint bridge, int z0, List<String> failures) {
		int bad = 0;
		String example = "";
		for (int lane = -HALF; lane <= HALF; lane++) {
			double previous = BANK + 1;
			for (int a = -1; a <= show.length; a++) {
				int deck = bridge.base(a);
				double feet = Double.NaN;
				for (int y = deck + 1; y >= deck - 1; y--) {
					BlockPos p = new BlockPos(a, y, z0 + lane);
					var shape = level.getBlockState(p).getCollisionShape(level, p);
					if (!shape.isEmpty()) {
						feet = y + shape.max(Direction.Axis.Y);
						break;
					}
				}
				boolean room = true;
				for (double up = 0.55; up < (HALF == Road.WIDE && Math.abs(lane) < HALF ? 3.5 : 2); up += 0.5) {
					BlockPos p = BlockPos.containing(a + 0.5, feet + up, z0 + lane + 0.5);
					room &= level.getBlockState(p).getCollisionShape(level, p).isEmpty();
				}
				if (Double.isNaN(feet) || !room || Math.abs(feet - previous) > 0.6) {
					bad++;
					example = "at " + a + " lane " + lane + " feet " + feet + " before " + previous + " room " + room;
				}
				previous = feet;
			}
		}
		System.out.printf("[Bridges] %s: %d bad spots %s%n", show.design, bad, example);
		if (bad > 0) {
			failures.add(show.design + ": " + example);
		}
	}
}
