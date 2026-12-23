package net.livingseasons.worldgen.trees;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.TreeFelling;
import net.livingseasons.skills.TreeShape;
import net.livingseasons.test.SmokeTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Fells one tree of every kind, the giants too: each must come down whole once Woodcutting allows it, and only one log at a
 * time before. Log houses stay up, also under a tree. With other mods loaded, their trees are felled as well.
 */
public class EveryTreeTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final int R = 72;

	private final List<String> failures = new ArrayList<>();
	private static volatile long tickStart, worstTick;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		ServerTickEvents.START_SERVER_TICK.register(s -> tickStart = System.nanoTime());
		ServerTickEvents.END_SERVER_TICK.register(s -> worstTick = Math.max(worstTick, System.nanoTime() - tickStart));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule random_tick_speed 0");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamerule show_advancement_messages false");
			server.runCommand("time set noon");
			server.runCommand("forceload add -80 -80 80 80");
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a resistance infinite 4 true");
			server.runCommand("tp @a 8.5 " + Y + " 30.5 180 -10");
			context.waitTicks(100);
			platform(server);
			server.runCommand("tp @a 8.5 " + Y + " 30.5 180 -10");

			// Too big, then just right.
			level(server, 1);
			plant(server, "great_oak", 7);
			int before = count(server);
			chop(server, foot(server));
			context.waitTicks(5);
			check(count(server) == before - 1, "great oak at level 1: " + before + " logs, " + count(server) + " left, expected one fewer");
			level(server, 40);
			fellAndCheck(context, server, "great oak at level 40", 0);

			prestige(server);
			for (String giant : List.of("giant_redwood", "world_oak", "world_kapok", "world_cherry", "world_willow")) {
				clear(server);
				plant(server, giant, 3);
				context.waitTicks(20);
				if (giant.equals("world_oak")) {
					server.runCommand("tp @a 8.5 " + (Y + 42) + " 80.5 180 8");
					server.runCommand("gamemode spectator @a");
					context.waitTicks(240);
					context.takeScreenshot("giant_standing");
					server.runCommand("gamemode survival @a");
					server.runCommand("tp @a 8.5 " + Y + " 30.5 180 -10");
				}
				fellAndCheck(context, server, giant, giant.equals("world_oak") ? 45 : 0);
			}
			for (String species : List.of("oak", "elder_oak", "kapok", "redwood", "mangrove", "palm", "tall_palm", "baobab", "pale_oak", "birch_clump",
				"krummholz", "juniper", "elder_willow", "swamp_cypress", "azalea", "red_poplar", "banyan", "snag", "dead_oak")) {
				clear(server);
				plant(server, species, 11);
				fellAndCheck(context, server, species, 0);
			}

			// The giant fungi of the Nether.
			for (String fungus : List.of("crimson", "warped")) {
				clear(server);
				server.runOnServer(s -> s.overworld().setBlockAndUpdate(new BlockPos(0, Y - 1, 0), BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(fungus + "_nylium")).defaultBlockState()));
				server.runCommand("place feature minecraft:" + fungus + "_fungus_planted 0 " + Y + " 0");
				fellAndCheck(context, server, fungus + " fungus", 0);
			}

			// Log houses: on their own, and with a tree growing against the wall.
			clear(server);
			house(server);
			checkHouse(server, "a log house");
			clear(server);
			house(server);
			plant(server, "oak", 5, 8, 0);
			checkHouse(server, "a log house under a tree");

			modded(context, server);

			clear(server);
		}
		if (!failures.isEmpty()) {
			throw new AssertionError(String.join("\n", failures));
		}
	}

	/** Trees of mods that happen to be loaded: every configured feature that puts a log on the platform. */
	private void modded(ClientGameTestContext context, TestServerContext server) {
		List<String> ids = server.computeOnServer(s -> s.registryAccess().lookupOrThrow(Registries.FEATURE).listElementIds().map(net.minecraft.resources.ResourceKey::identifier)
			.filter(id -> id.getNamespace().equals("biomesoplenty") && (id.getPath().contains("tree") || id.getPath().contains("bush"))).map(Object::toString).sorted().toList());
		for (String id : ids) {
			clear(server);
			server.runCommand("place feature " + id + " 0 " + Y + " 0");
			// Dead twigs of a few logs without leaves could be anything, so those stay log by log.
			if (count(server) >= 10 || count(server) >= 2 && leaves(server) >= 4) {
				fellAndCheck(context, server, id, 0);
			}
		}
	}

	private void fellAndCheck(ClientGameTestContext context, TestServerContext server, String name, int screenshotAt) {
		int before = count(server);
		BlockPos foot = foot(server);
		String found = server.computeOnServer(s -> {
			long t = System.nanoTime();
			TreeShape.Result r = TreeFelling.find(s.overworld(), foot, 40_000);
			return r.logs().length + " logs found in " + (System.nanoTime() - t) / 1000 / 1000f + " ms";
		});
		worstTick = 0;
		chop(server, foot);
		int ticks = 0;
		if (screenshotAt > 0) {
			server.runCommand("gamemode spectator @a");
			server.runCommand("tp @a 8.5 " + (Y + 42) + " 80.5 180 8");
			context.waitTicks(screenshotAt);
			context.takeScreenshot("giant_falling");
			ticks = screenshotAt;
		}
		while (ticks < 400 && (count(server) > 0 || leaves(server) > 0)) {
			context.waitTicks(10);
			ticks += 10;
		}
		int left = count(server), leaves = leaves(server);
		int items = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(-R, Y - 60, -R, R, Y + 200, R)).size());
		System.out.println("[EveryTreeTest] " + name + ": " + before + " logs, " + found + ", " + left + " logs and " + leaves + " leaves left after "
			+ ticks + " ticks, " + items + " item stacks, slowest tick " + worstTick / 1_000_000 + " ms");
		check(before > 1 && left == 0, name + ": " + left + " of " + before + " logs left");
		if (screenshotAt > 0) {
			context.takeScreenshot("giant_down");
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 8.5 " + Y + " 30.5 180 -10");
		}
	}

	private void checkHouse(TestServerContext server, String name) {
		int before = count(server);
		for (BlockPos p : List.of(new BlockPos(3, Y + 1, 0), new BlockPos(3, Y, 3), new BlockPos(0, Y, -3), new BlockPos(3, Y + 3, 1))) {
			chop(server, p);
		}
		int gone = before - count(server);
		System.out.println("[EveryTreeTest] " + name + ": " + before + " logs, 4 chopped, " + gone + " gone");
		check(gone == 4, name + ": chopped 4 logs, " + gone + " went");
	}

	private void check(boolean ok, String message) {
		if (!ok) {
			failures.add(message);
			System.out.println("[EveryTreeTest] FAILED " + message);
		}
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static void level(TestServerContext server, int level) {
		server.runCommand("skills set @p woodcutting " + level);
	}

	private static void prestige(TestServerContext server) {
		server.runOnServer(s -> Skills.set(player(s), Skills.data(player(s)).withPrestige(Skill.WOODCUTTING, 1)));
	}

	private static void chop(TestServerContext server, BlockPos pos) {
		server.runCommand("item replace entity @p weapon.mainhand with netherite_axe");
		server.runOnServer(s -> player(s).gameMode.destroyBlock(pos));
	}

	private static BlockPos foot(TestServerContext server) {
		return server.computeOnServer(s -> {
			for (int r = 0; r < 20; r++) {
				for (BlockPos p : BlockPos.betweenClosed(-r, Y, -r, r, Y, r)) {
					if (s.overworld().getBlockState(p).is(BlockTags.LOGS)) {
						return p.immutable();
					}
				}
			}
			return new BlockPos(0, Y, 0);
		});
	}

	private static void platform(TestServerContext server) {
		server.runOnServer(s -> {
			for (BlockPos p : BlockPos.betweenClosed(-R, Y - 6, -R, R, Y - 1, R)) {
				s.overworld().setBlock(p, (p.getY() == Y - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
			}
		});
		clear(server);
	}

	private static void clear(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockState air = Blocks.AIR.defaultBlockState();
			for (BlockPos p : BlockPos.betweenClosed(-R, Y, -R, R, Y + 180, R)) {
				if (!level.getBlockState(p).isAir()) {
					level.setBlock(p, air, 2 | 16);
				}
			}
			level.setBlock(new BlockPos(0, Y - 1, 0), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
			level.getEntitiesOfClass(ItemEntity.class, new AABB(-R, Y - 60, -R, R, Y + 200, R)).forEach(net.minecraft.world.entity.Entity::discard);
		});
	}

	private static void plant(TestServerContext server, String species, long seed) {
		plant(server, species, seed, 0, 0);
	}

	private static void plant(TestServerContext server, String species, long seed, int x, int z) {
		server.runOnServer(s -> {
			TreeSpecies kind = TreeSpecies.get(species);
			GrownTree tree = TreeGrower.grow(kind, seed, 1);
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int i = 0; i < tree.positions.length; i++) {
				long k = tree.positions[i];
				if (GrownTree.y(k) >= 0) {
					TreePlacer.block(s.overworld(), p.set(x + GrownTree.x(k), Y + GrownTree.y(k), z + GrownTree.z(k)), kind, tree.kinds[i], GrownTree.y(k));
				}
			}
		});
	}

	/** Seven by seven, all of logs, with a stepped roof. */
	private static void house(TestServerContext server) {
		server.runOnServer(s -> {
			for (int y = 0; y < 8; y++) {
				int half = y < 5 ? 3 : 7 - y;
				for (BlockPos p : BlockPos.betweenClosed(-half, Y + y, -half, half, Y + y, half)) {
					if (y >= 5 || Math.max(Math.abs(p.getX()), Math.abs(p.getZ())) == half) {
						s.overworld().setBlock(p, Blocks.OAK_LOG.defaultBlockState(), 2);
					}
				}
			}
		});
	}

	private static int count(TestServerContext server) {
		return count(server, true);
	}

	private static int leaves(TestServerContext server) {
		return count(server, false);
	}

	private static int count(TestServerContext server, boolean logs) {
		return server.computeOnServer(s -> {
			int n = 0;
			for (BlockPos p : BlockPos.betweenClosed(-R, Y, -R, R, Y + 180, R)) {
				BlockState state = s.overworld().getBlockState(p);
				if (!state.isAir() && (logs ? state.is(BlockTags.LOGS) : state.is(BlockTags.LEAVES) || state.is(BlockTags.WART_BLOCKS))) {
					n++;
				}
			}
			return n;
		});
	}
}
