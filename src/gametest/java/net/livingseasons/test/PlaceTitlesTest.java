package net.livingseasons.test;

import com.yungnickyoung.minecraft.travelerstitles.TravelersTitlesClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.function.Predicate;

/** The names of biomes and dimensions that show when a player gets there. */
public class PlaceTitlesTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(4);
			mc.options.renderDistance().set(5);
			WorldSettings.pick(new WorldSettings());
		});
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			context.waitFor(shows("Overworld")::test, 100);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false", "time set 5000"}) {
				server.runCommand(command);
			}
			server.runOnServer(s -> s.registryAccess().lookupOrThrow(Registries.BIOME).keySet().stream()
					.filter(id -> id.getNamespace().equals("livingseasons"))
					.forEach(id -> check(Language.getInstance().has(Util.makeDescriptionId("biome", id)), id + " has no name")));

			visit(context, server, "livingseasons:lavender_fields", "Lavender Fields");
			visit(context, server, "livingseasons:redwood_forest", "Redwood Forest");
			context.waitTicks(100);
			check(context.computeOnClient(mc -> TravelersTitlesClient.TITLES.biomeTitleRenderer.titleTimer) == 0, "the title does not go away");

			context.runOnClient(mc -> SeasonsConfig.INSTANCE.placeTitles = false);
			server.runCommand("execute in the_nether run tp @a 0 90 0");
			context.waitTicks(80);
			check(context.computeOnClient(mc -> TravelersTitlesClient.TITLES.dimensionTitleRenderer.titleTimer) == 0, "the titles cannot be switched off");
			context.runOnClient(mc -> SeasonsConfig.INSTANCE.placeTitles = true);
			context.waitFor(shows("The Nether")::test, 200);
			picture(context, "nether");
			server.runCommand("execute in the_end run tp @a 60 90 0");
			context.waitFor(shows("The End")::test, 400);
			picture(context, "end");
		} finally {
			SeasonsConfig.INSTANCE.placeTitles = true;
			context.runOnClient(mc -> {
				WorldSettings.pick(null);
				mc.options.guiScale().set(0);
			});
			context.getInput().resizeWindow(854, 480);
		}
		System.out.println("[Titles] all passed");
	}

	private static void visit(ClientGameTestContext context, TestServerContext server, String biome, String name) {
		BlockPos at = server.computeOnServer(s -> {
			var found = s.overworld().findClosestBiome3d(b -> b.is(Identifier.parse(biome)), BlockPos.ZERO.atY(100), 9600, 64, 64);
			check(found != null, "no " + biome);
			return found.getFirst();
		});
		server.runCommand("tp @a " + at.getX() + " " + (at.getY() + 40) + " " + at.getZ() + " 0 25");
		context.waitFor(shows(name)::test, 1200);
		picture(context, biome.substring(biome.indexOf(':') + 1));
	}

	private static Predicate<Minecraft> shows(String name) {
		return mc -> {
			var titles = TravelersTitlesClient.TITLES;
			var title = titles.dimensionTitleRenderer.titleTimer > 0 ? titles.dimensionTitleRenderer : titles.biomeTitleRenderer;
			return title.titleTimer > 0 && title.displayedTitle != null && title.displayedTitle.getString().equals(name);
		};
	}

	private static void picture(ClientGameTestContext context, String name) {
		TestCompat.clearToasts(context);
		context.waitTicks(20);
		context.takeScreenshot("yungs_title_" + name);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError("[Titles] " + message);
		}
	}
}
