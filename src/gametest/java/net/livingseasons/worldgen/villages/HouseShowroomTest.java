package net.livingseasons.worldgen.villages;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.test.TestCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Builds our own houses in a flat world and takes pictures of them. Runs only with LS_ONLY=HouseShowroomTest; LS_HOUSE is a pattern like slate_house. */
public class HouseShowroomTest implements FabricClientGameTest {
	private static final int GROUND = -61;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String only = System.getenv().getOrDefault("LS_HOUSE", ".*");
		Map<String, HouseStyle> styles = new java.util.TreeMap<>(Map.of("slate", HouseStyle.SLATE, "brick", HouseStyle.BRICK, "plaster", HouseStyle.PLASTER, "mud", HouseStyle.MUD));
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String command : List.of("gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false", "gamerule advance_weather false",
				"gamerule spawn_mobs false", "time set 3500", "weather clear", "season set summer 3")) {
				server.runCommand(command);
			}
			context.runOnClient(client -> client.gui.hud.toggle());
			int k = 0;
			for (var style : styles.entrySet()) {
				for (HouseArchitect.Kind kind : HouseArchitect.Kind.values()) {
					String name = style.getKey() + "_" + kind.name().toLowerCase(Locale.ROOT);
					int x0 = ++k * 64;
					if (!name.matches(only)) {
						continue;
					}
					server.runCommand("tp @a " + x0 + " -40 -20");
					context.waitTicks(20);
					server.computeOnServer(s -> {
						place(s.overworld(), HouseArchitect.draw(kind, style.getValue(), k(name)), new BlockPos(x0, GROUND + 1, 0), Rotation.NONE, false);
						return null;
					});
					double far = kind == HouseArchitect.Kind.HALL ? 1.35 : kind == HouseArchitect.Kind.WELL || kind == HouseArchitect.Kind.STALL ? 0.5 : 1;
					double mid = kind == HouseArchitect.Kind.HALL ? 7 : kind == HouseArchitect.Kind.HOUSE ? 6 : 4;
					shot(context, sp, name + "_front", x0 + mid - 7 * far, GROUND + 5 * far, -11 * far, x0 + mid, GROUND + 6 * far, 3);
					shot(context, sp, name + "_back", x0 + mid + 10 * far, GROUND + 7 * far, 8 + 9 * far, x0 + mid, GROUND + 5 * far, 4);
					if (kind.ordinal() < 4) {
						shot(context, sp, name + "_inside", x0 + 7, GROUND + 2.2, 1.6, x0 + 2.5, GROUND + 2, 6);
					}
				}
			}
		}
	}

	private static long k(String name) {
		return name.hashCode() * 31L + Long.parseLong(System.getenv().getOrDefault("LS_ROLL", "1"));
	}

	static void place(ServerLevel level, HousePlan plan, BlockPos origin, Rotation rotation, boolean mirrored) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (BlockPos foot : plan.feet) {
			BlockPos at = origin.offset(HousePlan.turn(foot, rotation, mirrored));
			for (int y = at.getY() - 1; y > at.getY() - 14 && !level.getBlockState(pos.set(at.getX(), y, at.getZ())).isSolidRender(); y--) {
				level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		java.util.List<BlockPos> set = new java.util.ArrayList<>();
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

	private static void shot(ClientGameTestContext context, TestSingleplayerContext sp, String name, double x, double y, double z, double atX, double atY, double atZ) {
		double yaw = Math.toDegrees(Math.atan2(-(atX - x), atZ - z));
		double pitch = Math.toDegrees(Math.atan2(y + 1.6 - atY, Math.hypot(atX - x, atZ - z)));
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.2f %.2f", x, y, z, yaw, pitch));
		context.waitTicks(12);
		TestCompat.waitForChunksRender(sp);
		context.takeScreenshot(TestScreenshotOptions.of("house_" + name).withSize(1280, 720));
	}
}
