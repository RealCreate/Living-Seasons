package net.livingseasons.wild;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.livingseasons.villagers.Towns;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Map;
import java.util.TreeMap;

/** Who comes in a real forest in every season, and whether storks find a roof in a real village. */
final class Land {
	private final ClientGameTestContext context;
	private final TestServerContext server;

	Land(ClientGameTestContext context, TestServerContext server) {
		this.context = context;
		this.server = server;
	}

	void run() {
		BlockPos wood = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(BiomeTags.IS_FOREST), p.blockPosition(), 3000, 32, 64).getFirst());
		go(wood);
		context.waitTicks(200);
		for (String season : new String[]{"spring", "summer", "fall", "winter"}) {
			for (int time : new int[]{1500, 15000}) {
				server.runCommand("kill @e[type=!player]");
				server.runCommand("season set " + season + " 3");
				server.runCommand("time set " + time);
				WildTest.on(server, p -> {
					p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
					long start = System.nanoTime();
					// Three minutes' worth of tries at once.
					ServerLevel level = p.level();
					for (int i = 0; i < 60; i++) {
						WildSpawns.someone(level, p);
					}
					double ms = (System.nanoTime() - start) / 1e6;
					Map<String, Integer> who = count(level);
					int all = who.values().stream().mapToInt(i -> i).sum();
					WildTest.log(season + " " + time + ": " + who + ", " + String.format("%.2f ms a try", ms / 60));
					WildTest.check(all <= 34, "too many: " + all);
					WildTest.check(level.getAllEntities() != null && WildAnimals.DEER.getCategory() == MobCategory.MISC, "counted by the game");
					return 0;
				});
				context.waitTicks(100);
			}
		}
		// How long all of them take in a tick of the server.
		server.runCommand("season set summer 3");
		context.waitTicks(200);
		BlockPos village = WildTest.on(server, p -> p.level().findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 60, false));
		WildTest.check(village != null, "no village");
		server.runCommand("season set spring 3");
		server.runCommand("time set 3000");
		go(village);
		for (int t = 0; t < 1600; t += 20) {
			context.waitTicks(20);
			if (WildTest.on(server, p -> nest(p) != null)) {
				break;
			}
		}
		StorkNest nest = WildTest.on(server, Land::nest);
		WildTest.check(nest != null, "no nest");
		WildTest.log("nest at " + nest.blockPosition() + " in " + WildTest.on(server, p -> Towns.at(p.level(), nest.blockPosition()).id()) + " on " + WildTest.on(server, p -> p.level().getBlockState(nest.blockPosition().below())));
		for (int t = 0; t < 2400; t += 20) {
			context.waitTicks(20);
			if (WildTest.on(server, p -> p.level().getEntitiesOfClass(Stork.class, nest.getBoundingBox().inflate(2), Stork::isHome).size() > 0)) {
				break;
			}
		}
		WildTest.log("storks " + WildTest.on(server, p -> count(p.level())));
		server.runCommand("tp @p %d %d %d facing %d %d %d".formatted(nest.getBlockX() + 9, nest.getBlockY() + 3, nest.getBlockZ() + 9, nest.getBlockX(), nest.getBlockY(), nest.getBlockZ()));
		context.waitTicks(40);
		context.takeScreenshot("wild_village");
	}

	private static StorkNest nest(ServerPlayer p) {
		return p.level().getEntitiesOfClass(StorkNest.class, p.getBoundingBox().inflate(150)).stream().findFirst().orElse(null);
	}

	private void go(BlockPos at) {
		WildTest.on(server, p -> {
			p.level().getChunk(at);
			int y = p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
			p.teleportTo(p.level(), at.getX() + 0.5, y + 12, at.getZ() + 0.5, java.util.Set.of(), 0, 30, true);
			return 0;
		});
		context.waitTicks(100);
	}

	private static Map<String, Integer> count(ServerLevel level) {
		Map<String, Integer> who = new TreeMap<>();
		for (var e : level.getAllEntities()) {
			if (e instanceof WildAnimal a) {
				String n = a.getType().toShortString() + (a.isBaby() ? " young" : a instanceof Songbird s ? " " + Songbird.Kind.values()[s.kind()].id : a instanceof Bear b && b.isAsleep() ? " asleep" : "");
				who.merge(n, 1, Integer::sum);
			}
		}
		return who;
	}
}
