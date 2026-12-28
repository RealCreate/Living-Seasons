package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.world.Climate;
import net.livingseasons.world.SnowColumn;
import net.livingseasons.world.SnowSim;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/** In winter wheat ripens under a glass roof, but not outside, and the roof bears the snow. */
public class GreenhouseTest implements FabricClientGameTest {
	private static final int Y = 150, HALF = 3;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String command : new String[]{"gamemode creative @a", "gamerule advance_time false", "gamerule advance_weather false", "time set noon", "season set winter 4",
				"fill -10 " + Y + " -6 10 " + Y + " 6 stone", "tp @a 0.5 " + (Y + 3) + " -9.5 0 15"}) {
				server.runCommand(command);
			}
			context.waitTicks(40);
			// The greenhouse stands at x = -5, the same field without a roof at x = 5.
			for (int x : new int[]{-5, 5}) {
				int from = x - HALF, to = x + HALF;
				server.runCommand("fill " + from + " " + Y + " " + -HALF + " " + to + " " + Y + " " + HALF + " farmland[moisture=7]");
				server.runCommand("setblock " + x + " " + Y + " 0 water");
				if (x < 0) {
					server.runCommand("fill " + from + " " + (Y + 1) + " " + -HALF + " " + to + " " + (Y + 4) + " " + HALF + " glass hollow");
					server.runCommand("fill " + (from + 1) + " " + (Y + 1) + " " + (1 - HALF) + " " + (to - 1) + " " + (Y + 1) + " " + (HALF - 1) + " wheat");
				} else {
					server.runCommand("fill " + from + " " + (Y + 1) + " " + -HALF + " " + to + " " + (Y + 1) + " " + HALF + " wheat");
				}
			}
			context.waitTicks(40);
			String wrong = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				StringBuilder out = new StringBuilder();
				BlockPos in = new BlockPos(-4, Y + 1, 1), outside = new BlockPos(6, Y + 1, 1);
				if (!Climate.isFreezing(level, in) || !level.canSeeSky(in)) {
					out.append("the test needs frost, and glass that the sky shines through\n");
				}
				for (int i = 0; i < 1500; i++) {
					for (BlockPos p : new BlockPos[]{in, outside}) {
						BlockState crop = level.getBlockState(p);
						if (crop.is(Blocks.WHEAT)) {
							crop.randomTick(level, p, level.getRandom());
						}
					}
				}
				int inside = level.getBlockState(in).getValueOrElse(CropBlock.AGE, -1), bare = level.getBlockState(outside).getValueOrElse(CropBlock.AGE, -1);
				System.out.println("[Greenhouse] wheat under glass " + inside + ", outside " + bare);
				if (inside != 7) {
					out.append("wheat under glass only got to ").append(inside).append('\n');
				}
				if (bare > 0) {
					out.append("wheat outside grew to ").append(bare).append('\n');
				}
				// A whole winter of snow on the roof, and beside it on stone.
				for (int i = 0; i < 40; i++) {
					SnowSim.addLayers(level, SnowColumn.at(level, -5, 1), 1, SnowColumn.MAX_LAYERS);
					SnowSim.addLayers(level, SnowColumn.at(level, 0, 5), 1, SnowColumn.MAX_LAYERS);
				}
				int glass = SnowColumn.at(level, -5, 1).layers, stone = SnowColumn.at(level, 0, 5).layers;
				System.out.println("[Greenhouse] layers of snow on glass " + glass + ", on stone " + stone);
				if (!level.getBlockState(new BlockPos(-5, Y + 4, 1)).is(Blocks.GLASS) || glass < 1 || glass > 2 || stone < 8) {
					out.append("snow on the glass: ").append(glass).append(", on stone: ").append(stone).append('\n');
				}
				return out.toString();
			});
			context.waitTicks(40);
			context.takeScreenshot(TestScreenshotOptions.of("greenhouse").withSize(1280, 720));
			if (!wrong.isEmpty()) {
				throw new AssertionError(wrong);
			}
		}
	}
}
