package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.worldgen.LivingWorlds;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.validation.DirectoryValidator;

import java.util.List;

/**
 * A world keeps the terrain it was made with: old worlds never pick up a new terrain pack, and a world made with its
 * own settings has the same ground after it is closed and opened again, whatever is picked for the next world.
 */
public class WorldSettingsTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		existingWorldsKeepTheirPacks();
		settingsScreen(context);

		WorldSettings small = new WorldSettings();
		small.worldTop = WorldSettings.VANILLA_TOP;
		small.riverWidth = 2;
		small.biomeSize = 0.55;
		small.caveSize = 1.8;
		small.mountainHeight = 1.4;
		small.daysPerSeason = 14;
		context.runOnClient(client -> WorldSettings.pick(small));
		TestWorldSave save;
		int[] before;
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			save = sp.getWorldSave();
			before = sp.getServer().computeOnServer(WorldSettingsTest::ground);
			check(before[0] == 384, "a world limited to 319 is " + before[0] + " blocks high");
			check(sp.getServer().computeOnServer(s -> net.livingseasons.config.SeasonsConfig.INSTANCE.daysPerSeason) == 14, "season length not used");
		}
		WorldSettings other = new WorldSettings();
		other.worldTop = WorldSettings.EXTREME_TOP;
		context.runOnClient(client -> WorldSettings.pick(other));
		try (TestSingleplayerContext sp = save.open()) {
			int[] after = sp.getServer().computeOnServer(WorldSettingsTest::ground);
			check(java.util.Arrays.equals(before, after), "the ground changed after opening the world again");
			check(WorldSettings.active().equals(small), "the world lost its settings");
		}
		context.runOnClient(client -> WorldSettings.pick(other));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			int[] tall = sp.getServer().computeOnServer(WorldSettingsTest::ground);
			check(tall[0] == 768, "a world with limit 703 is " + tall[0] + " blocks high");
			int highest = java.util.Arrays.stream(tall).skip(1).max().orElse(0), low = java.util.Arrays.stream(before).skip(1).max().orElse(0);
			System.out.println("[WorldSettings] highest ground at limit 319: " + low + ", at limit 703: " + highest);
			check(low < 300 && highest > low, "mountains do not follow the build limit");
		}
		System.out.println("[WorldSettings] all passed");
	}

	/** World height, then the ground height on a grid 16 km wide. */
	private static int[] ground(MinecraftServer server) {
		var level = server.overworld();
		var chunks = level.getChunkSource();
		int[] out = new int[1 + 40 * 40];
		out[0] = level.getHeight();
		for (int i = 0; i < 1600; i++) {
			out[i + 1] = chunks.getGenerator().getFirstFreeHeight((i % 40 - 20) * 400, (i / 40 - 20) * 400, Heightmap.Types.OCEAN_FLOOR_WG, level, chunks.randomState());
		}
		return out;
	}

	private static void existingWorldsKeepTheirPacks() {
		// A world from before our terrain, one from 1.2.0, and a new one.
		List<String> plain = selected(List.of("vanilla"), false), old = selected(List.of("vanilla", LivingWorlds.OLD_PACK), false);
		List<String> fresh = selected(List.of("vanilla"), true);
		check(!plain.contains(LivingWorlds.PACK) && !plain.contains(LivingWorlds.OLD_PACK), "an existing world got new terrain: " + plain);
		check(old.contains(LivingWorlds.OLD_PACK) && !old.contains(LivingWorlds.PACK), "a 1.2.0 world changed its terrain: " + old);
		check(fresh.contains(LivingWorlds.PACK) && !fresh.contains(LivingWorlds.OLD_PACK), "a new world has the wrong terrain: " + fresh);
	}

	private static List<String> selected(List<String> enabled, boolean newWorld) {
		PackRepository packs = ServerPacksSource.createPackRepository(FabricLoader.getInstance().getGameDir().resolve("no-datapacks"), new DirectoryValidator(path -> true));
		WorldDataConfiguration config = new WorldDataConfiguration(new DataPackConfig(enabled, List.of()), FeatureFlags.DEFAULT_FLAGS);
		return MinecraftServer.configurePackRepository(packs, config, newWorld, false).dataPacks().getEnabled();
	}

	private static void settingsScreen(ClientGameTestContext context) {
		context.runOnClient(client -> CreateWorldScreen.openFresh(client, () -> {
		}));
		context.waitForScreen(CreateWorldScreen.class);
		context.runOnClient(client -> {
			for (var child : List.copyOf(net.livingseasons.client.compat.ClientCompat.screen(client).children())) {
				if (child instanceof net.minecraft.client.gui.components.tabs.TabNavigationBar tabs) {
					tabs.selectTab(1, false);
				}
			}
		});
		context.waitTicks(5);
		context.takeScreenshot("create_world_tab");
		context.clickScreenButton("selectWorld.customizeType");
		context.waitTicks(5);
		context.takeScreenshot("world_settings");
		context.runOnClient(client -> check(net.livingseasons.client.compat.ClientCompat.screen(client)
				instanceof net.livingseasons.client.worldgen.WorldSettingsScreen, "the settings page did not open"));
		// Build limit: from 511 to 703, then load the terrain again with it.
		context.runOnClient(client -> pressBuildLimit(client));
		context.clickScreenButton("gui.done");
		context.waitForScreen(CreateWorldScreen.class);
		context.runOnClient(client -> check(WorldSettings.picked().worldTop == WorldSettings.EXTREME_TOP && WorldSettings.active().worldTop == WorldSettings.EXTREME_TOP,
				"the picked build limit was not used"));
		context.runOnClient(client -> {
			WorldSettings.pick(null);
			net.livingseasons.client.compat.ClientCompat.screen(client).onClose();
		});
		context.waitTicks(5);
	}

	private static void pressBuildLimit(net.minecraft.client.Minecraft client) {
		for (var child : List.copyOf(net.livingseasons.client.compat.ClientCompat.screen(client).children())) {
			if (child instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().startsWith("Build Limit")) {
				b.onPress(null);
				return;
			}
		}
		throw new AssertionError("no Build Limit button");
	}

	private static void check(boolean ok, String problem) {
		if (!ok) {
			throw new AssertionError(problem);
		}
	}
}
