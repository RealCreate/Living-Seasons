package net.livingseasons.test;

import com.yungnickyoung.minecraft.betterendisland.world.IBetterDragonFight;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.EndSpikeFeature;
import net.minecraft.world.phys.AABB;

import java.util.function.Predicate;

/**
 * The dragon fight on YUNG's island, from the closed tower to the open portal and once more after loading the world
 * again, and the plain fight in a world without the island.
 */
public class EndIslandTest implements FabricClientGameTest {
	private static final AABB ISLAND = new AABB(-120, 0, -120, 120, 200, 120);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.runOnClient(client -> client.options.renderDistance().set(7));
		try {
			TestWorldSave save;
			try (TestSingleplayerContext sp = world(context, true)) {
				save = sp.getWorldSave();
				better(context, sp.getServer());
			}
			try (TestSingleplayerContext sp = save.open()) {
				sp.getServer().runOnServer(s -> {
					check(fight(s).getNumTimesDragonKilled() == 1, "the world forgot that the dragon was killed");
					check(fight(s).hasDragonEverSpawned(), "the world forgot the first fight");
				});
				again(context, sp.getServer());
			}
			try (TestSingleplayerContext sp = world(context, false)) {
				plain(context, sp.getServer());
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		System.out.println("[EndIsland] all passed");
	}

	private static TestSingleplayerContext world(ClientGameTestContext context, boolean island) {
		context.runOnClient(client -> {
			WorldSettings settings = new WorldSettings();
			settings.setYungsStructures(island);
			WorldSettings.pick(settings);
		});
		return context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create();
	}

	/** Puts the player in the air near the island. */
	private static void enter(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		server.runCommand("gamerule spawn_mobs false");
		server.runCommand("effect give @a night_vision infinite 0 true");
		look(server, 60, 95, 0, 90, 20);
		wait(context, server, s -> end(s).getDragonFight() != null && !end(s).players().isEmpty(), 60);
	}

	private static void better(ClientGameTestContext context, TestServerContext server) {
		enter(context, server);
		wait(context, server, s -> end(s).getEntitiesOfClass(EndCrystal.class, ISLAND).size() == 4, 120);
		context.waitTicks(100);
		server.runOnServer(s -> {
			check(end(s).getDragons().isEmpty(), "the dragon came before anyone was near the tower");
			check(count(s, Blocks.OBSIDIAN) > 2000, "no pillars");
			check(count(s, Blocks.END_PORTAL) == 0, "the portal is open already");
		});
		picture(context, "tower");
		look(server, 0, 85, 20, 180, 10);
		wait(context, server, s -> fight(s).getDragonRespawnStage() != null, 20);
		wait(context, server, s -> !end(s).getDragons().isEmpty(), 90);
		look(server, 80, 110, 0, 90, 25);
		context.waitTicks(100);
		server.runOnServer(s -> check(crystals(s) == 10, crystals(s) + " crystals on the pillars instead of 10"));
		picture(context, "fight");
		kill(context, server);
		server.runOnServer(s -> {
			check(count(s, Blocks.DRAGON_EGG) == 1, "no egg");
			check(gateways(s) == 1, gateways(s) + " gateways instead of 1");
			check(fight(s).getNumTimesDragonKilled() == 1, "the win was not counted");
		});
		look(server, 25, 85, 0, 90, 25);
		picture(context, "portal");
	}

	/** Four crystals bring the dragon back, as in the plain game. */
	private static void again(ClientGameTestContext context, TestServerContext server) {
		enter(context, server);
		look(server, 40, 95, 0, 90, 20);
		context.waitTicks(100);
		BlockPos portal = server.computeOnServer(EndIslandTest::portal);
		for (int[] side : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
			server.runCommand("execute in the_end run summon end_crystal " + (portal.getX() + side[0]) + " " + (portal.getY() + 1) + " " + (portal.getZ() + side[1]));
		}
		server.runOnServer(s -> end(s).getDragonFight().tryRespawn());
		server.runOnServer(s -> check(fight(s).getDragonRespawnStage() != null, "four crystals did not call the dragon"));
		wait(context, server, s -> !end(s).getDragons().isEmpty(), 90);
		picture(context, "again");
		kill(context, server);
		server.runOnServer(s -> {
			check(fight(s).getNumTimesDragonKilled() == 2, "the second win was not counted");
			check(gateways(s) == 2, gateways(s) + " gateways instead of 2");
		});
	}

	private static void plain(ClientGameTestContext context, TestServerContext server) {
		enter(context, server);
		wait(context, server, s -> !end(s).getDragons().isEmpty(), 120);
		context.waitTicks(40);
		server.runOnServer(s -> {
			check(crystals(s) == 10, crystals(s) + " crystals in a world without the island");
			check(count(s, Blocks.END_STONE_BRICKS) == 0, "parts of the tower in a world without the island");
			EndSpikeFeature.EndSpike spike = EndSpikeFeature.getSpikesForLevel(end(s)).getFirst();
			check(Math.abs(Math.hypot(spike.getCenterX(), spike.getCenterZ()) - 42) < 2, "pillars moved in a world without the island");
		});
		picture(context, "plain");
	}

	private static void kill(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute in the_end run kill @e[type=ender_dragon]");
		wait(context, server, s -> end(s).getDragons().isEmpty() && count(s, Blocks.END_PORTAL) > 0, 60);
	}

	private static void look(TestServerContext server, int x, int y, int z, int yaw, int pitch) {
		server.runCommand("execute in the_end run tp @a " + x + " " + y + " " + z + " " + yaw + " " + pitch);
		server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(p -> {
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
		}));
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.waitTicks(60);
		context.takeScreenshot(TestScreenshotOptions.of("yungs_end_" + name).withSize(1280, 720));
	}

	private static void wait(ClientGameTestContext context, TestServerContext server, Predicate<MinecraftServer> until, int seconds) {
		TestCompat.waitFor(context, server, until::test, 20 * seconds);
	}

	private static ServerLevel end(MinecraftServer server) {
		return server.getLevel(Level.END);
	}

	private static IBetterDragonFight fight(MinecraftServer server) {
		return (IBetterDragonFight) end(server).getDragonFight();
	}

	private static int crystals(MinecraftServer server) {
		return EndSpikeFeature.getSpikesForLevel(end(server)).stream()
				.mapToInt(spike -> end(server).getEntitiesOfClass(EndCrystal.class, spike.getTopBoundingBox()).size()).sum();
	}

	private static int count(MinecraftServer server, Block block) {
		int count = 0;
		for (BlockPos p : BlockPos.betweenClosed(-66, 40, -66, 66, 120, 66)) {
			if (end(server).getBlockState(p).is(block)) {
				count++;
			}
		}
		return count;
	}

	private static BlockPos portal(MinecraftServer server) {
		for (BlockPos p : BlockPos.betweenClosed(-1, 40, 0, -1, 120, 0)) {
			if (end(server).getBlockState(p).is(Blocks.END_PORTAL)) {
				return p.east().immutable();
			}
		}
		throw new AssertionError("[EndIsland] no open portal");
	}

	private static int gateways(MinecraftServer server) {
		int count = 0;
		for (int i = 0; i < 20; i++) {
			double angle = 2 * (-Math.PI + Math.PI / 20 * i);
			if (end(server).getBlockState(BlockPos.containing(Math.floor(96 * Math.cos(angle)), 75, Math.floor(96 * Math.sin(angle)))).is(Blocks.END_GATEWAY)) {
				count++;
			}
		}
		return count;
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError("[EndIsland] " + message);
		}
	}
}
