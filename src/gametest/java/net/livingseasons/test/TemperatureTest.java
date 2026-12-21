package net.livingseasons.test;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.survival.BodyTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * Puts a survival player in different biomes, seasons and times of day, lets the body temperature
 * settle and checks it lands where it should. Also screenshots the thermometer.
 */
public class TemperatureTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.smokeOnly()) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed("4242"))
			.create()) {
			var server = sp.getServer();
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a resistance infinite 255 true");
			server.runCommand("effect give @a saturation infinite 255 true");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("weather clear");

			check(context, sp, Biomes.DESERT, "summer", 4, "noon", false, 0.5f, 1f, "desert_summer_noon");
			check(context, sp, Biomes.DESERT, "summer", 4, "midnight", false, -1f, 0.1f, "desert_summer_night");
			check(context, sp, Biomes.DESERT, "winter", 4, "noon", false, -0.2f, 0.6f, "desert_winter_noon");
			check(context, sp, Biomes.PLAINS, "spring", 4, "noon", false, -0.3f, 0.3f, "plains_spring_noon");
			check(context, sp, Biomes.SNOWY_TAIGA, "winter", 4, "midnight", false, -1f, -0.6f, "taiga_winter_night");
			check(context, sp, Biomes.SNOWY_TAIGA, "winter", 4, "midnight", true, -0.45f, 1f, "taiga_winter_campfire");
			check(context, sp, Biomes.JUNGLE, "summer", 4, "noon", false, 0.05f, 0.8f, "jungle_summer_noon");
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("Temperature out of range: " + String.join("; ", failures));
		}
	}

	private void check(ClientGameTestContext context, TestSingleplayerContext sp, ResourceKey<Biome> biome, String season, int day,
		String time, boolean campfire, float min, float max, String name) {
		var server = sp.getServer();
		BlockPos pos = server.computeOnServer(s -> {
			var level = s.overworld();
			Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(h -> h.is(biome), BlockPos.ZERO, 6400, 32, 64);
			if (found == null) {
				return null;
			}
			BlockPos origin = found.getFirst();
			// The 3D search can hit the biome below the surface; walk outward until the surface itself matches,
			// with the same biome on every side so the player does not stand on an edge.
			for (int r = 0; r <= 160; r += 8) {
				for (int dx = -r; dx <= r; dx += 8) {
					for (int dz = -r; dz <= r; dz += 8) {
						if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
						BlockPos col = origin.offset(dx, 0, dz);
						level.getChunk(col);
						BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, col);
						boolean ok = true;
						for (int[] o : new int[][] {{0, 0}, {12, 0}, {-12, 0}, {0, 12}, {0, -12}}) {
							BlockPos q = top.offset(o[0], 1, o[1]);
							level.getChunk(q);
							if (!level.getBiome(q).is(biome)) { ok = false; break; }
						}
						if (ok && level.getFluidState(top.below()).isEmpty()) return top;
					}
				}
			}
			return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, origin);
		});
		if (pos == null) {
			failures.add(name + ": biome not found");
			return;
		}
		server.runCommand("difficulty peaceful");
		server.runCommand("season set " + season + " " + day);
		server.runCommand("time set " + time);
		server.runCommand("tp @a " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " 0 20");
		if (campfire) {
			server.runCommand("setblock " + (pos.getX() + 2) + " " + pos.getY() + " " + pos.getZ() + " campfire");
		}
		// Let the body settle: run the game fast for two minutes of game time.
		server.runCommand("tick sprint 2400");
		TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 60 * 10);
		// Put the player back on the spot in case something pushed them, then let the body settle there.
		server.runCommand("tp @a " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " 0 20");
		server.runCommand("tick sprint 1200");
		TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 60 * 10);
		context.waitTicks(40);
		float[] r = server.computeOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().get(0);
			var lvl = p.level();
			BlockPos eyes = BlockPos.containing(p.getEyePosition());
			System.out.printf("[LivingSeasonsTest]   diag: pos %s, eyes y %d, surface %d, climate %.2f, raw offset %.2f, dark %s, raining %s%n",
				p.blockPosition().toShortString(), eyes.getY(),
				lvl.getHeight(Heightmap.Types.MOTION_BLOCKING, eyes.getX(), eyes.getZ()),
				net.livingseasons.world.Climate.temperature(lvl, p.blockPosition()), net.livingseasons.season.SeasonClock.rawOffset(),
				lvl.isDarkOutside(), lvl.isRaining());
			return new float[] {BodyTemperature.body(p), BodyTemperature.feelsLike(p.level(), p)};
		});
		System.out.printf("[LivingSeasonsTest] %s at %s: body %.2f, feels like %.2f (expected %.2f..%.2f)%n",
			name, pos.toShortString(), r[0], r[1], min, max);
		if (r[0] < min || r[0] > max) {
			failures.add(String.format("%s body %.2f not in %.2f..%.2f", name, r[0], min, max));
		}
		TestCompat.waitForChunksRender(sp);
		context.takeScreenshot("temp_" + name);
	}
}
