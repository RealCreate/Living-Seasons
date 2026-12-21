package net.livingseasons.test;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.livingseasons.compat.Mobs;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Quick checks of the seasonal gameplay features in a real world. */
public class FeaturesTest implements FabricClientGameTest {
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
			TestServerContext server = sp.getServer();
			server.runCommand("difficulty normal");
			server.runCommand("gamemode spectator @a");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");

			// Spring twins: 12 pairs of cows bred in spring should give clearly more than 12 calves.
			server.runCommand("season set spring 3");
			// Entities only show up once their chunks are loaded, so stand there first.
			server.runCommand("tp @a 330 120 330");
			server.runCommand("forceload add 280 280 380 380");
			context.waitTicks(60);
			int calves = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos base = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(320, 0, 320));
				int before = level.getEntitiesOfClass(Animal.class, new AABB(base).inflate(40)).size();
				for (int i = 0; i < 12; i++) {
					Animal a = Mobs.<Animal>as(Mobs.COW).spawn(level, base.offset(i * 3, 0, 0), EntitySpawnReason.COMMAND);
					Animal b = Mobs.<Animal>as(Mobs.COW).spawn(level, base.offset(i * 3, 0, 1), EntitySpawnReason.COMMAND);
					a.spawnChildFromBreeding(level, b);
				}
				return level.getEntitiesOfClass(Animal.class, new AABB(base).inflate(40), Animal::isBaby).size();
			});
			log("spring calves from 12 pairs: " + calves);
			if (calves <= 12) {
				failures.add("no spring twins (" + calves + " calves)");
			}

			// Summer husks get stronger.
			server.runCommand("season set summer 3");
			boolean strong = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				Husk husk = Mobs.<Husk>as(Mobs.HUSK).spawn(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(330, 0, 330)),
					EntitySpawnReason.COMMAND);
				return husk != null && husk.hasEffect(MobEffects.STRENGTH);
			});
			log("summer husk strong: " + strong);
			if (!strong) {
				failures.add("summer husk not strengthened");
			}

			// Desert bloom in spring rain, jungle mud in the summer monsoon.
			countAfterWeather(context, server, ConventionalBiomeTags.IS_DESERT, "spring 3", Blocks.CACTUS_FLOWER, "desert bloom");
			countAfterWeather(context, server, ConventionalBiomeTags.IS_JUNGLE, "summer 3", Blocks.MUD, "jungle mud");
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("Feature checks failed: " + String.join("; ", failures));
		}
	}

	private void countAfterWeather(ClientGameTestContext context, TestServerContext server, TagKey<Biome> tag, String seasonDay, Block block,
		String name) {
		BlockPos pos = server.computeOnServer(s -> {
			Pair<BlockPos, Holder<Biome>> found = s.overworld().findClosestBiome3d(h -> h.is(tag), BlockPos.ZERO, 6400, 32, 64);
			return found == null ? null : found.getFirst();
		});
		if (pos == null) {
			failures.add(name + ": biome not found");
			return;
		}
		server.runCommand("season set " + seasonDay);
		server.runCommand("tp @a " + pos.getX() + " 150 " + pos.getZ());
		server.runCommand("forceload add " + (pos.getX() - 48) + " " + (pos.getZ() - 48) + " " + (pos.getX() + 48) + " " + (pos.getZ() + 48));
		server.runCommand("weather rain");
		server.runCommand("gamerule random_tick_speed 200");
		context.waitTicks(40);
		server.runCommand("tick sprint 1200");
		TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 60 * 10);
		server.runCommand("gamerule random_tick_speed 3");
		server.runCommand("weather clear");
		int count = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			int n = 0;
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			// Count over the whole simulated area around the player, not only the forceloaded middle.
			for (int x = pos.getX() - 128; x <= pos.getX() + 128; x++) {
				for (int z = pos.getZ() - 128; z <= pos.getZ() + 128; z++) {
					int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
					for (int y = top - 3; y <= top + 1; y++) {
						if (level.getBlockState(p.set(x, y, z)).is(block)) {
							n++;
						}
					}
				}
			}
			return n;
		});
		log(name + ": " + count + " blocks");
		String diag = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			int water = 0, ground = 0, leafTop = 0, inBiome = 0;
			for (int x = pos.getX() - 48; x <= pos.getX() + 48; x += 2) {
				for (int z = pos.getZ() - 48; z <= pos.getZ() + 48; z += 2) {
					BlockPos g = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
					var st = level.getBlockState(g.below());
					if (st.is(Blocks.WATER)) water++;
					if (st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT)) ground++;
					if (level.getBlockState(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, g).below()).is(net.minecraft.tags.BlockTags.LEAVES)) leafTop++;
					if (level.getBiome(g).is(tag)) inBiome++;
				}
			}
			return "water " + water + ", grass/dirt " + ground + ", leaf top " + leafTop + ", in biome " + inBiome + " of 2401, ticking " + level.isPositionEntityTicking(pos);
		});
		log("  diag " + name + ": " + diag);
		if (count == 0) {
			failures.add(name + ": none");
		}
	}

	private static void log(String s) {
		System.out.println("[LivingSeasonsTest] " + s);
	}
}
