package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Track;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;

/**
 * Chops real trees with the attack key held, like a player would: the client and server must agree on the chop time,
 * the whole tree must come down, a Master with Timber III must be much faster, and sneaking must break only one log.
 */
public class TreeFellingTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed("4242"))
			.create()) {
			var server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("gamerule random_tick_speed 0");
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("forceload add 0 0 48 16");
			server.runCommand("fill 0 " + (Y - 1) + " 0 48 " + (Y - 1) + " 12 grass_block");
			for (int x : new int[]{6, 22, 38}) {
				server.runCommand("place feature minecraft:oak " + x + " " + Y + " 6");
			}
			context.waitTicks(20);
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a resistance infinite 4 true");
			server.runCommand("effect give @a saturation infinite 4 true");

			server.runCommand("item replace entity @p weapon.mainhand with iron_axe");
			int logs1 = logs(server, 6);
			int ticksNovice = chop(context, sp, 6, false);
			context.takeScreenshot("felled_novice");
			int left1 = logs(server, 6);
			int leaves1 = leaves(server, 6);
			int axeProgress = server.computeOnServer(s -> Skills.ranks(s.getPlayerList().getPlayers().getFirst()).progress(Track.AXE));

			server.runCommand("ranks set @p axe 4");
			server.runCommand("item replace entity @p weapon.mainhand with iron_axe[enchantments={\"livingseasons:timber\":3}]");
			int logs2 = logs(server, 22);
			int ticksMaster = chop(context, sp, 22, false);
			int left2 = logs(server, 22);

			server.runCommand("item replace entity @p weapon.mainhand with iron_axe");
			int logs3 = logs(server, 38);
			int ticksSneak = chop(context, sp, 38, true);
			int left3 = logs(server, 38);

			String result = "Novice: tree of %d logs felled in %d ticks, %d logs and %d leaves left, axe progress %d | Master+Timber III: %d logs in %d ticks, %d left | Sneaking: %d logs, %d ticks, %d left"
				.formatted(logs1, ticksNovice, left1, leaves1, axeProgress, logs2, ticksMaster, left2, logs3, ticksSneak, left3);
			System.out.println("[TreeFellingTest] " + result);
			if (left1 != 0 || leaves1 != 0 || left2 != 0 || left3 != logs3 - 1 || axeProgress != 1 || ticksMaster * 3 * logs1 > ticksNovice * logs2) {
				throw new AssertionError(result);
			}
		}
	}

	/** Stand south of the trunk, hold attack on its bottom log until it breaks. Returns the ticks it took. */
	private static int chop(ClientGameTestContext context, TestSingleplayerContext sp, int x, boolean sneak) {
		var server = sp.getServer();
		// Leaves hanging low over the spot would force the player to crawl, so clear any there.
		server.runCommand("fill " + (x - 3) + " " + Y + " 8 " + (x + 3) + " " + (Y + 3) + " 10 air replace #minecraft:leaves");
		// Look north and down at the middle of the bottom log's front face: eyes are 1.62 above the feet,
		// the face is 2.5 blocks away, so pitch atan(1.12 / 2.5) = 24 degrees.
		server.runCommand("tp @a " + x + ".5 " + Y + " 9.5 180 24");
		BlockPos trunk = new BlockPos(x, Y, 6);
		context.waitTicks(15);
		if (sneak) {
			context.getInput().holdKey(o -> o.keyShift);
			context.waitTicks(5);
		}
		// The teleport's rotation reaches the client a few ticks late on some versions.
		for (int i = 0; i < 100 && !context.computeOnClient(mc -> mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b && b.getBlockPos().equals(trunk)); i++) {
			context.waitTick();
		}
		BlockPos aimed = context.computeOnClient(mc -> mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b ? b.getBlockPos().immutable() : null);
		if (!trunk.equals(aimed)) {
			throw new AssertionError("Aiming at " + aimed + " instead of the trunk " + trunk);
		}
		context.getInput().holdKey(o -> o.keyAttack);
		int ticks = 0;
		while (ticks < 1200 && server.computeOnServer(s -> s.overworld().getBlockState(trunk).is(BlockTags.LOGS))) {
			context.waitTick();
			ticks++;
		}
		context.getInput().releaseKey(o -> o.keyAttack);
		if (sneak) {
			context.getInput().releaseKey(o -> o.keyShift);
		}
		context.waitTicks(50);
		return ticks;
	}

	private static int leaves(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, int x) {
		return server.computeOnServer((MinecraftServer s) -> {
			int n = 0;
			for (BlockPos p : BlockPos.betweenClosed(x - 4, Y, 2, x + 4, Y + 12, 10)) {
				if (s.overworld().getBlockState(p).is(BlockTags.LEAVES)) {
					n++;
				}
			}
			return n;
		});
	}

	private static int logs(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, int x) {
		return server.computeOnServer((MinecraftServer s) -> {
			int n = 0;
			for (BlockPos p : BlockPos.betweenClosed(x - 4, Y, 2, x + 4, Y + 12, 10)) {
				if (s.overworld().getBlockState(p).is(BlockTags.LOGS)) {
					n++;
				}
			}
			return n;
		});
	}
}
