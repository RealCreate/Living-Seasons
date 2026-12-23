package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.Runestones;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static net.livingseasons.test.RunestoneTest.check;
import static net.livingseasons.test.RunestoneTest.log;
import static net.livingseasons.test.RunestoneTest.on;
import static net.livingseasons.test.RunestoneTest.place;
import static net.livingseasons.test.RunestoneTest.stoneAt;
import static net.livingseasons.test.RunestoneTest.use;
import static net.livingseasons.test.RunestoneTest.waitForMap;

/** The travel map in a real world with stones around the start: it opens, a stone is picked, and it takes you there. */
public class RunestoneMapTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("season set summer 3");
			server.runCommand("time set 3000");
			server.runCommand("gamemode survival @p");
			server.runCommand("effect give @p resistance infinite 5 true");
			server.runCommand("xp set @p 4 levels");
			int[][] spots = {{0, 0}, {620, -340}, {-500, 420}, {1300, 500}, {-1150, -620}, {300, 1250}, {2300, -900}, {-300, -1500}, {-2100, 800}};
			BlockPos home = on(server, p -> {
				Set<UUID> all = new HashSet<>();
				BlockPos first = null;
				for (int i = 0; i < spots.length; i++) {
					int x = p.getBlockX() + spots[i][0] + 3, z = p.getBlockZ() + spots[i][1];
					p.level().getChunk(x >> 4, z >> 4);
					BlockPos pos = new BlockPos(x, p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
					// A small clearing, or the stone could stand in a tree without room to land.
					for (BlockPos ground : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 3, 2))) {
						p.level().setBlockAndUpdate(ground, (ground.getY() < pos.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState());
					}
					place(p, pos, RuneKind.values()[i == 0 ? 1 : i % 3], RuneRock.values()[i % 5]);
					all.add(stoneAt(p.level(), pos));
					first = first == null ? pos : first;
				}
				p.setAttached(Runestones.WOKEN, all);
				return first;
			});
			context.waitTicks(20);
			server.runCommand("tp @p " + (home.getX() + 0.5) + " " + home.getY() + " " + (home.getZ() + 3.5) + " 180 0");
			context.waitTicks(20);
			on(server, p -> use(p, ItemStack.EMPTY, home, Direction.SOUTH));
			waitForMap(context);
			context.waitTicks(60);
			TestCompat.clearToasts(context);
			context.waitTicks(1);
			context.takeScreenshot("runes_map");
			for (int i = 0; i < 2; i++) {
				click(context, 276 + 40, 30 + 17 * 3 + 8);
				context.waitTicks(5);
				if (i == 0) {
					context.takeScreenshot("runes_map_picked");
				}
			}
			check(context.computeOnClient(mc -> ClientCompat.screen(mc)) == null, "A second click must travel");
			context.waitTicks(70);
			double moved = on(server, p -> Math.hypot(p.getX() - home.getX(), p.getZ() - home.getZ()));
			check(moved > 300, "The map did not take the player anywhere");
			// From further out, on a small window too.
			on(server, p -> {
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Runestones.TABLET));
				p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
				return 0;
			});
			waitForMap(context);
			click(context, 22 + 244 - 11, 30 + 168 - 11);
			context.waitTicks(60);
			context.takeScreenshot("runes_map_far");
			log("map: opened, picked and travelled " + Math.round(moved) + " blocks");
		}
	}

	/** Clicks a place in the coordinates of the map's sheet. */
	private static void click(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			var screen = ClientCompat.screen(mc);
			double scale = Math.min(1, Math.min((screen.width - 4) / 400.0, (screen.height - 4) / 228.0));
			double gui = mc.getWindow().getScreenWidth() / (double) screen.width;
			return new double[]{(Math.round((screen.width - 400 * scale) / 2) + x * scale) * gui, (Math.round((screen.height - 228 * scale) / 2) + y * scale) * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
	}
}
