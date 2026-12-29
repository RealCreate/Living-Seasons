package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.DragonLifeTest;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.Runestones;
import net.livingseasons.runes.StoneBook;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;

import java.nio.file.Files;
import java.nio.file.Path;

import static net.livingseasons.test.DragonTest.on;

/**
 * Pictures of all that could look wrong with another renderer: fall leaves, bare trees, grass, runes, armor, flames, both breaths.
 * Runs with LS_ONLY=RenderersTest. Put Sodium, or Sodium and Iris, in -Dfabric.addMods=FOLDER, and a shader pack in LS_SHADER=FILE.zip.
 * LS_PART=glow takes only the runes and the armor.
 */
public class RenderersTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		context.getInput().resizeWindow(960, 540);
		shaders(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule random_tick_speed 0", "gamerule send_command_feedback false",
				"gamerule mob_griefing false", "time set 4000", "weather clear", "difficulty peaceful", "gamemode spectator @p", "forceload add -40 -40 40 40", "tp @p 0.5 160 -8 0 0"}) {
				server.runCommand(c);
			}
			context.waitTicks(40);
			server.runCommand("fill -30 149 -12 30 149 30 grass_block");
			String[] trees = {"oak", "birch", "cherry", "dark_oak", "spruce", "acacia"};
			for (int i = 0; i < trees.length; i++) {
				int x = 15 - i * 6;
				server.runCommand("fill " + (x - 2) + " 153 10 " + (x + 2) + " 156 14 " + trees[i] + "_leaves[distance=1]");
				server.runCommand("fill " + x + " 150 12 " + x + " 155 12 " + trees[i] + "_log");
			}
			server.runCommand("fill -14 150 5 14 150 5 short_grass");
			boolean glow = "glow".equals(System.getenv("LS_PART"));
			for (String season : glow ? new String[0] : new String[]{"summer 3", "fall 4", "winter 5"}) {
				server.runCommand("season set " + season);
				server.runCommand("tp @p 0.5 153 -5 0 0");
				context.waitTicks(60);
				DragonTest.clear(context, "render_" + season.replace(" ", ""));
			}
			server.runCommand("season set fall 4");
			server.runCommand("time set 18000");
			on(server, p -> {
				RunestoneTest.place(p, new BlockPos(3, Y, 6), RuneKind.values()[0], RuneRock.values()[0]);
				RunestoneTest.place(p, new BlockPos(-3, Y, 6), RuneKind.values()[1], RuneRock.values()[0]);
				p.setAttached(Runestones.WOKEN, Runestones.book(p.level().getServer()).all().stream().map(StoneBook.Stone::id).collect(java.util.stream.Collectors.toSet()));
				return null;
			});
			DragonArmorTest.stands(server, new DragonKind[][]{{DragonKind.EMBER}, {DragonKind.FROST}, DragonKind.values()}, 1, 0);
			// Runes only light up for someone who is really there.
			server.runCommand("gamemode creative @p");
			server.runCommand("tp @p 0.5 150 1.5 0 0");
			context.waitTicks(40);
			DragonTest.clear(context, "render_glow");
			server.runCommand("kill @e[type=armor_stand]");
			for (boolean elder : glow ? new boolean[0] : new boolean[]{false, true}) {
				on(server, p -> {
					p.setGameMode(GameType.SPECTATOR);
					Dragon d = DragonLifeTest.make(p, elder, 1.4f, elder ? 26 : 16, 165, 0.5);
					DragonTest.still(d, 90);
					d.setFlying(true);
					return null;
				});
				server.runCommand("tp @p 0.5 168 -38 0 0");
				context.waitTicks(25);
				on(server, p -> p.level().getEntitiesOfClass(Dragon.class, p.getBoundingBox().inflate(200), Entity::isAlive).getFirst().breathe());
				context.waitTicks(elder ? 55 : 25);
				DragonTest.clear(context, elder ? "render_elder_beam" : "render_breath");
				on(server, p -> {
					p.level().getEntitiesOfClass(Dragon.class, p.getBoundingBox().inflate(200)).forEach(Entity::discard);
					return null;
				});
			}
		}
	}

	/** Iris has no code in this project, so its files are written the way it reads them, and then it starts again. */
	private static void shaders(ClientGameTestContext context) {
		String pack = System.getenv("LS_SHADER");
		if (pack == null || !FabricLoader.getInstance().isModLoaded("iris")) {
			return;
		}
		context.runOnClient(mc -> {
			try {
				Path game = FabricLoader.getInstance().getGameDir();
				Files.createDirectories(game.resolve("shaderpacks"));
				Path name = Path.of(pack).getFileName();
				Files.copy(Path.of(pack), game.resolve("shaderpacks").resolve(name.toString()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				Files.writeString(FabricLoader.getInstance().getConfigDir().resolve("iris.properties"), "enableShaders=true\nshaderPack=" + name + "\n");
				Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
				Object config = iris.getMethod("getIrisConfig").invoke(null);
				config.getClass().getMethod("load").invoke(config);
				iris.getMethod("reload").invoke(null);
			} catch (ReflectiveOperationException | java.io.IOException e) {
				throw new AssertionError("Iris did not take the shader pack", e);
			}
		});
	}
}
