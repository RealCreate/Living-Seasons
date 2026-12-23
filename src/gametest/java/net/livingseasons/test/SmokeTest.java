package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.ArrayList;
import java.util.List;

/**
 * A quick check that the mod really works on this Minecraft version: every mixin finds its target,
 * and a short fall and winter leave leaf piles and snow. Run it alone with LS_SMOKE=1.
 */
public class SmokeTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private int x;
	private int z;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (skip(this)) {
			return;
		}
		// Applies every mixin now instead of when its class first loads, so a missing target fails here.
		MixinEnvironment.getCurrentEnvironment().audit();
		log("mixins: all applied");

		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed("4242"))
			.create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			// Living Worlds terrain loaded: taller world and our biomes registered.
			int height = server.computeOnServer(s -> s.overworld().getHeight());
			if (height != 576) {
				failures.add("Living Worlds: world height " + height + ", expected 576");
			}
			boolean biome = server.computeOnServer(s -> s.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME)
					.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
							net.livingseasons.LivingSeasons.id("maple_woods"))).isPresent());
			if (!biome) {
				failures.add("Living Worlds: biome livingseasons:maple_woods missing");
			}
			log("living worlds: height " + height + ", biomes " + (biome ? "registered" : "missing"));
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a resistance infinite 255 true");
			server.runCommand("effect give @a saturation infinite 255 true");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("time set noon");
			treasureMap(context, server);
			// A forest that loses its leaves in fall and gets snow in winter.
			int[] at = server.computeOnServer(s -> WorldgenVisualTest.landscape(s, "maple_woods", 0, 0));
			this.x = at[0];
			this.z = at[2];
			log("maple woods at " + x + " " + z);
			server.runCommand("forceload add " + (x - 32) + " " + (z - 32) + " " + (x + 32) + " " + (z + 32));
			server.runCommand("tp @a " + x + " 200 " + z);
			context.waitTicks(40);
			server.runCommand("tp @a " + x + " " + top(server, x, z) + " " + z + " 0 10");
			server.runCommand("season set fall 6");
			server.runCommand("gamerule random_tick_speed 60");
			sprint(context, server, 1200);
			count(server, ModBlocks.LEAF_PILE, "fall leaf piles");
			context.waitTicks(40);
			context.takeScreenshot("smoke_fall");

			server.runCommand("season set winter 2");
			server.runCommand("weather rain");
			sprint(context, server, 1200);
			server.runCommand("weather clear");
			count(server, Blocks.SNOW, "winter snow");
			server.runCommand("season");
			server.runCommand("season stats 32");
			server.runCommand("gamerule random_tick_speed 3");
			context.waitTicks(40);
			context.waitTicks(60);
			context.takeScreenshot("smoke_winter");
		}
		// Every world has to open again after it was closed.
		try (TestSingleplayerContext sp = save.open()) {
			int height = sp.getServer().computeOnServer(s -> s.overworld().getHeight());
			if (height != 576) {
				failures.add("reopened world has height " + height + ", expected 576");
			}
			log("world opened again");
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("Smoke test failed: " + String.join("; ", failures));
		}
	}

	/** The coastlines on a treasure map are drawn on other threads and appear a moment later. */
	private void treasureMap(ClientGameTestContext context, TestServerContext server) {
		ItemStack map = server.computeOnServer(s -> {
			ItemStack stack = MapItem.create(s.overworld(), 3000, 1000, (byte) 2, true, true);
			MapItem.renderBiomePreviewMap(s.overworld(), stack);
			return stack;
		});
		TestCompat.waitFor(context, server, s -> {
			for (byte color : MapItem.getSavedData(map, s.overworld()).colors) {
				if (color != 0) {
					return true;
				}
			}
			return false;
		}, 20 * 60);
		log("treasure map: coastlines drawn");
	}

	private static int top(TestServerContext server, int x, int z) {
		return server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
	}

	private static void sprint(ClientGameTestContext context, TestServerContext server, int ticks) {
		server.runCommand("tick sprint " + ticks);
		TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 60 * 10);
	}

	private void count(TestServerContext server, Block block, String name) {
		int n = server.computeOnServer(s -> {
			var level = s.overworld();
			int found = 0;
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int x = this.x - 32; x <= this.x + 32; x++) {
				for (int z = this.z - 32; z <= this.z + 32; z++) {
					int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
					for (int dy = -2; dy <= 1; dy++) {
						if (level.getBlockState(p.set(x, y + dy, z)).is(block)) {
							found++;
						}
					}
				}
			}
			return found;
		});
		log(name + ": " + n);
		if (n == 0) {
			failures.add("no " + name);
		}
	}

	/** LS_SMOKE=1 runs only the smoke test, LS_ONLY=ClimateTest only that one. */
	/** True when LS_ONLY asks for another test. */
	static boolean otherWanted(FabricClientGameTest test) {
		String only = System.getenv("LS_ONLY");
		return only != null && !only.equals(test.getClass().getSimpleName());
	}

	public static boolean skip(FabricClientGameTest test) {
		String only = System.getenv("LS_ONLY");
		return only != null ? !only.equals(test.getClass().getSimpleName()) : System.getenv("LS_SMOKE") != null && !(test instanceof SmokeTest);
	}

	private static void log(String s) {
		System.out.println("[LivingSeasonsTest] " + s);
	}
}
