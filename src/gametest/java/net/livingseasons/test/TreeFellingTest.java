package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.TreeFelling;
import net.livingseasons.skills.Trial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;

/**
 * Chops real trees with the attack key held, like a player would: the client and server must agree on the chop time,
 * the whole tree must come down, a Master must be much faster, and sneaking must break only one log.
 */
public class TreeFellingTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed("4242"))
			.create()) {
			var server = sp.getServer();
			// Cold hands would chop three times slower, wherever this seed puts the platform.
			String difficulty = server.computeOnServer(x -> {
				String before = net.livingseasons.config.SeasonsConfig.INSTANCE.difficulty;
				net.livingseasons.config.SeasonsConfig.INSTANCE.difficulty = "cozy";
				return before;
			});
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("gamerule random_tick_speed 0");
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("forceload add -24 -24 120 40");
			server.runCommand("fill -16 " + (Y - 1) + " -14 112 " + (Y - 1) + " 26 grass_block");
			for (int x : new int[]{6, 46, 86}) {
				server.runCommand("place feature minecraft:oak " + x + " " + Y + " 6");
			}
			for (int x : new int[]{6, 46, 86}) {
				// Leaves and roots around the trunk would be in the way, so clear any there.
				server.runCommand("fill " + (x - 3) + " " + Y + " 8 " + (x + 3) + " " + (Y + 3) + " 10 air replace #minecraft:leaves");
				server.runCommand("fill " + (x - 1) + " " + Y + " 7 " + (x + 1) + " " + (Y + 3) + " 10 air");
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
			int axeProgress = server.computeOnServer(s -> Skills.data(s.getPlayerList().getPlayers().getFirst()).xp(Skill.WOODCUTTING));

			server.runCommand("skills set @p woodcutting 100");
			server.runCommand("item replace entity @p weapon.mainhand with iron_axe");
			int logs2 = logs(server, 46);
			int ticksMaster = chop(context, sp, 46, false);
			int left2 = logs(server, 46);

			server.runCommand("item replace entity @p weapon.mainhand with iron_axe");
			int logs3 = logs(server, 86);
			int ticksSneak = chop(context, sp, 86, true);
			int left3 = logs(server, 86);

			String result = "Novice: tree of %d logs felled in %d ticks, %d logs and %d leaves left, woodcutting XP %d | Master: %d logs in %d ticks, %d left | Sneaking: %d logs, %d ticks, %d left"
				.formatted(logs1, ticksNovice, left1, leaves1, axeProgress, logs2, ticksMaster, left2, logs3, ticksSneak, left3);
			System.out.println("[TreeFellingTest] " + result);
			if (left1 != 0 || leaves1 != 0 || left2 != 0 || left3 != logs3 - 1 || axeProgress < Math.round(5 * TreeFelling.effort(logs1)) + 5
				|| ticksMaster * 5 * TreeFelling.effort(logs1) > ticksNovice * 2 * TreeFelling.effort(logs2)) {
				throw new AssertionError(result);
			}

			// Trials hold a skill at its cap until passed, then it levels on.
			String trialResult = server.computeOnServer(s -> {
				var player = s.getPlayerList().getPlayers().getFirst();
				Skills.addXp(player, Skill.MINING, 5000);
				int capped = Skills.data(player).level(Skill.MINING);
				for (int i = 0; i < 20; i++) {
					Skills.trialEvent(player, Skill.MINING, Trial.Kind.ORE_MINED, "iron", 1, 64);
				}
				int passed = Skills.data(player).passed(Skill.MINING);
				Skills.addXp(player, Skill.MINING, 5000);
				return capped + " " + passed + " " + Skills.data(player).level(Skill.MINING);
			});
			System.out.println("[TreeFellingTest] mining level at cap, trials passed, level after: " + trialResult);
			String[] parts = trialResult.split(" ");
			if (!parts[0].equals("20") || !parts[1].equals("1") || Integer.parseInt(parts[2]) <= 20) {
				throw new AssertionError("Trial gate: " + trialResult);
			}

			// Journeyman perk: choose it like a player would, then look at the skills screen.
			server.runCommand("skills set @p woodcutting 45");
			server.runCommand("execute as @p run skills perk woodcutting log_carrier");
			context.waitTicks(5);
			boolean perk = server.computeOnServer(s -> Skills.data(s.getPlayerList().getPlayers().getFirst()).has(Perk.LOG_CARRIER));
			if (!perk) {
				throw new AssertionError("Perk was not chosen");
			}
			context.runOnClient(mc -> net.livingseasons.client.compat.ClientCompat.setScreen(mc, new net.livingseasons.client.skills.SkillsScreen(null)));
			context.waitTicks(10);
			context.takeScreenshot("skills_screen");
			context.runOnClient(mc -> net.livingseasons.client.compat.ClientCompat.setScreen(mc, null));
			server.runOnServer(x -> net.livingseasons.config.SeasonsConfig.INSTANCE.difficulty = difficulty);
		}
	}

	/** Stand south of the trunk, hold attack on its bottom log until it breaks. Returns the ticks it took. */
	private static int chop(ClientGameTestContext context, TestSingleplayerContext sp, int x, boolean sneak) {
		var server = sp.getServer();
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
		while (ticks < 2400 && server.computeOnServer(s -> s.overworld().getBlockState(trunk).is(BlockTags.LOGS))) {
			context.waitTick();
			ticks++;
		}
		context.getInput().releaseKey(o -> o.keyAttack);
		if (sneak) {
			context.getInput().releaseKey(o -> o.keyShift);
		}
		context.waitTicks(100);
		return ticks;
	}

	private static int leaves(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, int x) {
		return server.computeOnServer((MinecraftServer s) -> {
			int n = 0;
			for (BlockPos p : BlockPos.betweenClosed(x - 16, Y, -10, x + 16, Y + 40, 22)) {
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
			for (BlockPos p : BlockPos.betweenClosed(x - 16, Y, -10, x + 16, Y + 40, 22)) {
				if (s.overworld().getBlockState(p).is(BlockTags.LOGS)) {
					n++;
				}
			}
			return n;
		});
	}
}
