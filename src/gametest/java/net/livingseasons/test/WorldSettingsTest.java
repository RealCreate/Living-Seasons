package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.worldgen.LivingWorlds;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.validation.DirectoryValidator;

import java.nio.file.Path;
import java.nio.file.Files;
import java.io.UncheckedIOException;
import java.io.IOException;
import java.util.List;

/**
 * A world keeps the terrain it was made with: old worlds never pick up a new terrain pack, and a world made with its
 * own settings has the same ground after it is closed and opened again, whatever is picked for the next world.
 */
public class WorldSettingsTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.otherWanted(this)) {
			return;
		}
		existingWorldsKeepTheirPacks();
		oldDefaults();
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
		other.worldTop = WorldSettings.TALLEST_TERRAIN_TOP;
		context.runOnClient(client -> WorldSettings.pick(other));
		try (TestSingleplayerContext sp = save.open()) {
			int[] after = sp.getServer().computeOnServer(WorldSettingsTest::ground);
			check(java.util.Arrays.equals(before, after), "the ground changed after opening the world again");
			check(WorldSettings.active().equals(small), "the world lost its settings");
		}
		context.runOnClient(client -> WorldSettings.pick(other));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			int[] tall = sp.getServer().computeOnServer(WorldSettingsTest::ground);
			check(tall[0] == 1088, "a world with limit 1023 is " + tall[0] + " blocks high");
			int highest = java.util.Arrays.stream(tall).skip(1).max().orElse(0), low = java.util.Arrays.stream(before).skip(1).max().orElse(0);
			System.out.println("[WorldSettings] highest ground at limit 319: " + low + ", at limit 1023: " + highest);
			check(low < 300 && highest > low, "mountains do not follow the build limit");
		}
		if (FabricLoader.getInstance().isModLoaded("biomesoplenty")) {
			onlyTheirBlocks(context);
		}
		System.out.println("[WorldSettings] all passed");
	}

	/** The defaults that an older version wrote name none of the newer choices. New worlds get those as we ship them; old worlds never do. */
	private static void oldDefaults() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve(WorldSettings.FILE);
		try {
			byte[] kept = Files.exists(file) ? Files.readAllBytes(file) : null;
			Files.writeString(file, "{\"riverWidth\": 2.0}");
			WorldSettings fresh = WorldSettings.defaults(), world = WorldSettings.read(file);
			if (kept == null) {
				Files.delete(file);
			} else {
				Files.write(file, kept);
			}
			check(fresh.riverWidth == 2 && fresh.volcanoes == 1 && fresh.rareBuildings == WorldSettings.RARE_BUILDINGS && !fresh.yungsStructures.isEmpty(), "defaults from an older version switch new things off");
			check(world.volcanoes == 0 && world.rareBuildings == 0 && world.yungsStructures.isEmpty(), "a world from an older version got new things");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** A world with the blocks of Biomes O' Plenty has none of its biomes, also after opening it again with other choices picked. */
	private static void onlyTheirBlocks(ClientGameTestContext context) {
		WorldSettings blocks = new WorldSettings();
		blocks.biomesOPlenty = WorldSettings.PLENTY_BLOCKS;
		context.runOnClient(client -> WorldSettings.pick(blocks));
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			save = sp.getWorldSave();
			check(sp.getServer().computeOnServer(WorldSettingsTest::theirBiomes) == 0, "biomes of Biomes O' Plenty in a world that only wants its blocks");
		}
		context.runOnClient(client -> WorldSettings.pick(new WorldSettings()));
		try (TestSingleplayerContext sp = save.open()) {
			check(sp.getServer().computeOnServer(WorldSettingsTest::theirBiomes) == 0 && WorldSettings.active().equals(blocks), "the choice was lost after opening the world again");
			System.out.println("[WorldSettings] only the blocks of Biomes O' Plenty: kept");
		}
		context.runOnClient(client -> WorldSettings.pick(null));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			check(sp.getServer().computeOnServer(WorldSettingsTest::theirBiomes) > 20, "no biomes of Biomes O' Plenty in a world that wants them");
		}
	}

	private static long theirBiomes(MinecraftServer server) {
		return server.overworld().getChunkSource().getGenerator().getBiomeSource().possibleBiomes().stream()
				.filter(b -> b.unwrapKey().orElseThrow().identifier().getNamespace().equals("biomesoplenty")).count();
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
		context.runOnClient(WorldSettingsTest::moveBuildLimit);
		context.runOnClient(WorldSettingsTest::moveBuildings);
		context.takeScreenshot("world_settings_typed");
		// Then the terrain loads again with it.
		context.clickScreenButton("gui.done");
		context.waitForScreen(CreateWorldScreen.class);
		context.runOnClient(client -> check(WorldSettings.picked().worldTop == 799 && WorldSettings.active().worldTop == 799 && WorldSettings.active().rareBuildings == 1,
				"the build limit or the number of buildings was not used"));
		context.runOnClient(client -> {
			WorldSettings.pick(null);
			net.livingseasons.client.compat.ClientCompat.screen(client).onClose();
		});
		context.waitTicks(5);
	}

	/** Drags the slider to both ends, then types heights that are allowed, need rounding, or make no sense. */
	private static void moveBuildLimit(Minecraft client) {
		AbstractSliderButton slider = widget(client, AbstractSliderButton.class);
		EditBox box = widget(client, EditBox.class);
		check(shown(slider).equals("511") && box.getValue().equals("511"), "the build limit starts at " + shown(slider));
		double y = slider.getY() + 10;
		MouseButtonEvent left = new MouseButtonEvent(slider.getX() + 1, y, new MouseButtonInfo(0, 0));
		slider.onClick(left, false);
		check(shown(slider).equals("319") && box.getValue().equals("319"), "the slider starts at " + shown(slider));
		slider.onClick(new MouseButtonEvent(slider.getRight() - 1, y, new MouseButtonInfo(0, 0)), false);
		check(shown(slider).equals("1023") && box.getValue().equals("1023"), "the slider ends at " + shown(slider));
		String[][] typed = {{"511", "511"}, {"400", "399"}, {"512", "511"}, {"", "511"}, {"abc", "511"}, {"5", "319"}, {"9999", "2031"}, {"800", "799"}};
		for (String[] t : typed) {
			box.setValue(t[0]);
			check(shown(slider).equals(t[1]), "typing '" + t[0] + "' gives " + shown(slider));
		}
		box.setFocused(true);
		box.setFocused(false);
		check(box.getValue().equals("799"), "the box still shows " + box.getValue() + " after leaving it");
	}

	/** The slider for rare buildings starts at twice as many, and can go to just as many as the plain game has. */
	private static void moveBuildings(Minecraft client) {
		AbstractSliderButton slider = net.livingseasons.client.compat.ClientCompat.screen(client).children().stream()
				.filter(AbstractSliderButton.class::isInstance).map(AbstractSliderButton.class::cast).skip(1).findFirst().orElseThrow();
		check(shown(slider).equals("2x"), "rare buildings start at " + shown(slider));
		String[] steps = {"0.5x", "Vanilla", "1.5x", "2x", "3x", "4x"};
		for (int i : new int[] {0, 5, 2, 1}) {
			// The handle is 8 wide, and its middle follows the mouse.
			double x = slider.getX() + 4 + (slider.getWidth() - 8) * i / 5.0;
			slider.onClick(new MouseButtonEvent(x, slider.getY() + 10, new MouseButtonInfo(0, 0)), false);
			check(shown(slider).equals(steps[i]), "step " + i + " of rare buildings is " + shown(slider));
		}
	}

	/** The number in "Build Limit: 511". */
	private static String shown(AbstractSliderButton slider) {
		String message = slider.getMessage().getString();
		return message.substring(message.lastIndexOf(' ') + 1);
	}

	private static <T> T widget(Minecraft client, Class<T> type) {
		for (var child : net.livingseasons.client.compat.ClientCompat.screen(client).children()) {
			if (type.isInstance(child)) {
				return type.cast(child);
			}
		}
		throw new AssertionError("no " + type.getSimpleName() + " on the settings page");
	}

	private static void check(boolean ok, String problem) {
		if (!ok) {
			throw new AssertionError(problem);
		}
	}
}
