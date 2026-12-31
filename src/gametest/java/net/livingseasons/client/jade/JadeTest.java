package net.livingseasons.client.jade;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.DragonLifeTest;
import net.livingseasons.people.Folk;
import net.livingseasons.people.People;
import net.livingseasons.test.DragonTest;
import net.livingseasons.test.SmokeTest;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;

import java.util.function.Consumer;

import static net.livingseasons.test.DragonTest.on;

/** Pictures of our lines in Jade. Runs with LS_ONLY=JadeTest and Jade in -Dfabric.addMods=FOLDER. */
public class JadeTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this) || !FabricLoader.getInstance().isModLoaded("jade")) {
			return;
		}
		context.getInput().resizeWindow(960, 540);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule random_tick_speed 0", "gamerule send_command_feedback false",
				"gamerule mob_griefing false", "time set 4000", "weather clear", "season set summer", "gamemode creative @p", "tp @p 0.5 -60 0.5 0 12", "advancement grant @p everything"}) {
				server.runCommand(c);
			}
			context.waitTicks(100);
			mob(context, server, "dragon", p -> {
				Dragon d = DragonLifeTest.make(p, false, 0.4f, 0.5, -60, 4.5);
				d.setKind(DragonKind.FROST);
				DragonTest.still(d, 180);
			});
			mob(context, server, "elder_hidden", p -> {
				Dragon d = DragonLifeTest.make(p, true, 1, 0.5, -60, 5.5);
				d.setTame(false, true);
				d.setOwnerReference(null);
				DragonTest.still(d, 180);
			});
			server.runCommand("summon villager 0.5 -60 3.5 {NoAI:1b,Rotation:[180f,0f],VillagerData:{type:\"minecraft:plains\",profession:\"minecraft:librarian\",level:2},Xp:10}");
			on(server, p -> {
				People.settle(p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(9)), 0, Folk.values()[0], p.getRandom());
				return null;
			});
			shot(context, "villager");
			// Our boss bars take more room than Minecraft's, and Jade has to go below them too.
			server.runCommand("bossbar add ls:b {\"translate\":\"entity.livingseasons.thorn_stag\"}");
			server.runCommand("bossbar set ls:b players @a");
			shot(context, "villager_boss_bar");
			server.runCommand("bossbar remove ls:b");
			server.runCommand("kill @e[type=villager]");
			context.waitTicks(25);
			for (String[] crop : new String[][]{{"summer", "farmland", "wheat[age=3]"}, {"summer", "farmland", "carrots[age=3]"}, {"winter 5", "farmland", "carrots[age=3]"}, {"winter 5", "campfire", "livingseasons:waking_dragon_egg"}}) {
				server.runCommand("season set " + crop[0]);
				server.runCommand("setblock 0 -61 2 " + crop[1]);
				server.runCommand("setblock 0 -60 2 " + crop[2]);
				server.runCommand("tp @p 0.5 -60 0.5 0 40");
				shot(context, crop[2].replaceAll("^livingseasons:|\\[.*", "") + "_" + crop[0].substring(0, 6));
			}
		}
	}

	private static void mob(ClientGameTestContext context, TestServerContext server, String name, Consumer<ServerPlayer> make) {
		on(server, p -> {
			make.accept(p);
			return null;
		});
		shot(context, name);
		boolean there = context.computeOnClient(mc -> mc.crosshairPickEntity instanceof Dragon);
		if (!there) {
			throw new AssertionError(name + " is not in front of the player");
		}
		on(server, p -> {
			p.level().getEntitiesOfClass(Dragon.class, p.getBoundingBox().inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
			return null;
		});
		context.waitTicks(5);
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.waitTicks(25);
		context.takeScreenshot("jade_" + name);
	}
}
