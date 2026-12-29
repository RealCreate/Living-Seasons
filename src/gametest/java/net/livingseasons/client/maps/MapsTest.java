package net.livingseasons.client.maps;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.Runestones;
import net.livingseasons.runes.StoneBook;
import net.livingseasons.test.RunestoneTest;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biomes;

import java.util.Arrays;
import java.util.stream.Collectors;

import static net.livingseasons.test.DragonTest.on;

/**
 * Season colors and runestones on the maps of other mods. Runs with LS_ONLY=MapsTest and either Xaero's two maps or
 * JourneyMap in -Dfabric.addMods=FOLDER.
 */
public class MapsTest implements FabricClientGameTest {
	private static final String[] TREES = {"oak", "birch", "cherry", "dark_oak", "spruce", "acacia"};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		boolean journey = FabricLoader.getInstance().isModLoaded("journeymap");
		if ("land".equals(System.getenv("LS_PART"))) {
			land(context, journey);
			return;
		}
		context.getInput().resizeWindow(960, 540);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule random_tick_speed 0", "gamerule send_command_feedback false",
				"time set 6000", "weather clear", "difficulty peaceful", "gamemode creative @p", "forceload add -40 -40 40 40", "tp @p 0.5 151 -8 0 0"}) {
				server.runCommand(c);
			}
			context.waitTicks(40);
			server.runCommand("fill -40 149 -40 40 149 40 grass_block");
			for (int i = 0; i < TREES.length; i++) {
				int x = 28 - i * 11;
				server.runCommand("fill " + (x - 4) + " 153 4 " + (x + 4) + " 153 12 " + TREES[i] + "_leaves[distance=1]");
			}
			on(server, p -> {
				for (int i = 0; i < 3; i++) {
					RunestoneTest.place(p, new BlockPos(-20 + i * 20, 150, -20), RuneKind.values()[i], RuneRock.values()[0]);
				}
				p.setAttached(Runestones.WOKEN, Runestones.book(p.level().getServer()).all().stream().map(StoneBook.Stone::id).collect(Collectors.toSet()));
				return null;
			});
			server.runCommand("tp @p 0.5 150 -4 180 0");
			String mod = journey ? "journey" : "xaero";
			for (String season : new String[]{"summer 3", "fall 4", "winter 5"}) {
				server.runCommand("season set " + season);
				if (journey) {
					remap(context);
				}
				context.waitTicks(100);
				if (journey || FabricLoader.getInstance().isModLoaded("xaeroworldmap")) {
					press(context, journey ? "key.journeymap.map_toggle_alt" : "gui.xaero_open_map");
				}
				context.waitTicks(100);
				context.takeScreenshot("map_" + mod + "_" + season.replace(" ", ""));
				context.setScreen(() -> null);
				context.waitTicks(20);
				context.takeScreenshot("minimap_" + mod + "_" + season.replace(" ", ""));
			}
		}
	}

	/** Pictures of the big map in a real world, through the seasons. It looks for the nearest forest of LS_SEED. */
	private static void land(ClientGameTestContext context, boolean journey) {
		context.getInput().resizeWindow(320, 180);
		context.runOnClient(mc -> {
			WorldSettings.pick(new WorldSettings());
			mc.options.renderDistance().set(8);
		});
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule show_advancement_messages false", "gamerule send_command_feedback false",
				"time set 6000", "weather clear", "season set summer 3", "gamemode spectator @p"}) {
				server.runCommand(c);
			}
			on(server, p -> {
				BlockPos forest = p.level().findClosestBiome3d(biome -> biome.is(Biomes.FOREST), p.blockPosition(), 6400, 32, 64).getFirst();
				p.teleportTo(forest.getX(), 200, forest.getZ());
				p.setXRot(-90);
				return null;
			});
			context.waitTicks(400);
			on(server, p -> {
				p.setAttached(Runestones.WOKEN, Runestones.book(p.level().getServer()).all().stream().map(StoneBook.Stone::id).collect(Collectors.toSet()));
				return null;
			});
			for (String season : new String[]{"summer 3", "fall 4", "winter 5"}) {
				server.runCommand("season set " + season);
				if (journey) {
					remap(context);
				}
				context.waitTicks(100);
				press(context, journey ? "key.journeymap.map_toggle_alt" : "gui.xaero_open_map");
				context.getInput().resizeWindow(1280, 720);
				context.waitTicks(100);
				context.takeScreenshot("land_" + (journey ? "journey" : "xaero") + "_" + season.replace(" ", ""));
				context.setScreen(() -> null);
				context.getInput().resizeWindow(320, 180);
			}
		}
	}

	/** JourneyMap draws the land around the player again every two minutes. The test does not wait for that. */
	private static void remap(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			try {
				Class.forName("journeymap.client.task.multi.MapPlayerTask").getMethod("forceNearbyRemap").invoke(null);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	private static void press(ClientGameTestContext context, String key) {
		KeyMapping mapping = context.computeOnClient(mc -> Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals(key)).findFirst()
			.orElseThrow(() -> new AssertionError("no key " + key + " in " + Arrays.stream(mc.options.keyMappings).map(KeyMapping::getName).toList())));
		context.getInput().pressKey(mapping);
	}
}
