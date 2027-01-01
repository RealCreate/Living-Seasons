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
		if ("cold".matches(WildTest.SCENES)) {
			cold();
		}
		if ("river".matches(WildTest.SCENES)) {
			river();
		}
		if ("warm".matches(WildTest.SCENES) || "mangrove".matches(WildTest.SCENES)) {
			warm();
		}
		if ("high".matches(WildTest.SCENES) || "peaks".matches(WildTest.SCENES)) {
			high();
		}
		if ("sea".matches(WildTest.SCENES)) {
			sea();
		}
		if ("woods".matches(WildTest.SCENES)) {
			woods();
		}
	}

	/** Who comes to snow, ice and cold shores, how long it takes them, and whether they are all right there. */
	private void cold() {
		java.util.Set<String> met = new java.util.TreeSet<>();
		for (var biome : java.util.List.of(net.minecraft.world.level.biome.Biomes.SNOWY_BEACH, net.minecraft.world.level.biome.Biomes.FROZEN_OCEAN, net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS, net.minecraft.world.level.biome.Biomes.SNOWY_TAIGA, net.minecraft.world.level.biome.Biomes.TAIGA)) {
			String name = biome.identifier().getPath();
			var found = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(biome), p.blockPosition(), 6000, 32, 64));
			if (found == null) {
				WildTest.log("no " + name);
				continue;
			}
			server.runCommand("gamemode creative @a");
			go(found.getFirst());
			context.waitTicks(100);
			for (String season : new String[]{"summer", "winter"}) {
				server.runCommand("kill @e[type=!player]");
				context.waitTicks(40);
				server.runCommand("season set " + season + " 3");
				server.runCommand("time set 1500");
				WildTest.on(server, p -> {
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
					long start = System.nanoTime();
					Map<String, Integer> first = new TreeMap<>();
					for (int i = 0; i < 60; i++) {
						WildSpawns.someone(p.level(), p);
						if (i == 19) {
							first.putAll(count(p.level()));
						}
					}
					Map<String, Integer> who = count(p.level());
					int all = who.values().stream().mapToInt(i -> i).sum();
					WildTest.log("%s, %s: after a minute %s, after three %s, %.2f ms a try".formatted(name, season, first, who, (System.nanoTime() - start) / 6e7));
					WildTest.check(all <= 34, "too many: " + all);
					who.keySet().forEach(n -> met.add(n.split(" ")[0]));
					return 0;
				});
				int before = WildTest.on(server, p -> count(p.level()).values().stream().mapToInt(i -> i).sum());
				context.waitTicks(400);
				WildTest.on(server, p -> {
					int hurt = 0, all = 0;
					for (var e : p.level().getAllEntities()) {
						if (e instanceof WildAnimal a) {
							all++;
							hurt += a.getHealth() < a.getMaxHealth() ? 1 : 0;
						}
					}
					WildTest.log("  twenty seconds later " + all + " of " + before + ", hurt " + hurt);
					WildTest.check(all >= before - 2 && hurt <= 2, "they do not do well");
					return 0;
				});
			}
			context.takeScreenshot("wild_cold_" + name);
		}
		WildTest.log("met " + met);
		for (String n : new String[]{"moose", "penguin", "seal", "puffin", "arctic_hare", "snowy_owl"}) {
			WildTest.check(met.contains(n), "never met: " + n);
		}
	}

	/** Who lives in swamps and at rivers. */
	private void river() {
		java.util.Set<String> met = new java.util.TreeSet<>();
		for (var biome : java.util.List.of(net.minecraft.world.level.biome.Biomes.SWAMP, net.minecraft.world.level.biome.Biomes.MANGROVE_SWAMP, net.minecraft.world.level.biome.Biomes.RIVER, net.minecraft.world.level.biome.Biomes.JUNGLE)) {
			String name = biome.identifier().getPath();
			var found = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(biome), p.blockPosition(), 6000, 32, 64));
			if (found == null) {
				WildTest.log("no " + name);
				continue;
			}
			server.runCommand("gamemode creative @a");
			go(found.getFirst());
			context.waitTicks(100);
			for (String season : new String[]{"summer", "winter"}) {
				server.runCommand("kill @e[type=!player]");
				context.waitTicks(40);
				server.runCommand("season set " + season + " 3");
				server.runCommand("time set 1500");
				WildTest.on(server, p -> {
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
					long start = System.nanoTime();
					for (int i = 0; i < 60; i++) {
						WildSpawns.someone(p.level(), p);
					}
					Map<String, Integer> who = count(p.level());
					int all = who.values().stream().mapToInt(i -> i).sum();
					WildTest.log("%s, %s: after three minutes %s, %.2f ms a try".formatted(name, season, who, (System.nanoTime() - start) / 6e7));
					WildTest.check(all <= 34, "too many: " + all);
					who.keySet().forEach(n -> met.add(n.split(" ")[0]));
					return 0;
				});
				int before = WildTest.on(server, p -> count(p.level()).values().stream().mapToInt(i -> i).sum());
				context.waitTicks(400);
				WildTest.on(server, p -> {
					int hurt = 0, all = 0;
					for (var e : p.level().getAllEntities()) {
						if (e instanceof WildAnimal a) {
							all++;
							hurt += a.getHealth() < a.getMaxHealth() ? 1 : 0;
						}
					}
					WildTest.log("  twenty seconds later " + all + " of " + before + ", hurt " + hurt);
					WildTest.check(all >= before - 3 && hurt <= 2, "they do not do well");
					return 0;
				});
			}
			context.takeScreenshot("wild_river_" + name);
		}
		WildTest.log("met " + met);
		for (String n : new String[]{"crocodile", "otter", "beaver", "duck", "swan", "heron", "kingfisher"}) {
			WildTest.check(met.contains(n), "never met: " + n);
		}
	}

	/** Who lives where it is warm. */
	private void warm() {
		java.util.Set<String> met = new java.util.TreeSet<>();
		for (var biome : java.util.List.of(net.minecraft.world.level.biome.Biomes.SAVANNA, net.minecraft.world.level.biome.Biomes.SAVANNA_PLATEAU, net.minecraft.world.level.biome.Biomes.JUNGLE, net.minecraft.world.level.biome.Biomes.SPARSE_JUNGLE, net.minecraft.world.level.biome.Biomes.MANGROVE_SWAMP)) {
			String name = biome.identifier().getPath();
			if (!"warm".matches(WildTest.SCENES) && !name.startsWith("mangrove")) {
				continue;
			}
			var found = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(biome), p.blockPosition(), 6000, 32, 64));
			if (found == null) {
				WildTest.log("no " + name);
				continue;
			}
			server.runCommand("gamemode creative @a");
			go(found.getFirst());
			context.waitTicks(100);
			for (String season : new String[]{"summer", "winter", "spring"}) {
				server.runCommand("kill @e[type=!player]");
				context.waitTicks(40);
				server.runCommand("season set " + season + " 3");
				server.runCommand("time set 1500");
				WildTest.on(server, p -> {
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
					long start = System.nanoTime();
					for (int i = 0; i < 60; i++) {
						WildSpawns.someone(p.level(), p);
					}
					Map<String, Integer> who = count(p.level());
					int all = who.values().stream().mapToInt(i -> i).sum();
					WildTest.log("%s, %s: after three minutes %s, %.2f ms a try".formatted(name, season, who, (System.nanoTime() - start) / 6e7));
					WildTest.check(all <= 34, "too many: " + all);
					who.keySet().forEach(n -> met.add(n.split(" ")[0]));
					return 0;
				});
				int before = WildTest.on(server, p -> count(p.level()).values().stream().mapToInt(i -> i).sum());
				context.waitTicks(400);
				WildTest.on(server, p -> {
					int hurt = 0, all = 0;
					for (var e : p.level().getAllEntities()) {
						if (e instanceof WildAnimal a) {
							all++;
							hurt += a.getHealth() < a.getMaxHealth() ? 1 : 0;
						}
					}
					WildTest.log("  twenty seconds later " + all + " of " + before + ", hurt " + hurt);
					WildTest.check(all >= before - 3 && hurt <= 2, "they do not do well");
					return 0;
				});
			}
			context.takeScreenshot("wild_warm_land_" + name);
		}
		WildTest.log("met " + met);
		for (String n : "warm".matches(WildTest.SCENES) ? new String[]{"elephant", "giraffe", "zebra", "lion", "rhino", "flamingo", "toucan", "peacock"} : new String[]{"flamingo"}) {
			WildTest.check(met.contains(n), "never met: " + n);
		}
	}

	/** Who comes to the woods and the mountains. Fall is looked at by night. */
	private void high() {
		java.util.Set<String> met = new java.util.TreeSet<>();
		for (var biome : java.util.List.of(net.minecraft.world.level.biome.Biomes.FOREST, net.minecraft.world.level.biome.Biomes.DARK_FOREST, net.minecraft.world.level.biome.Biomes.TAIGA, net.minecraft.world.level.biome.Biomes.WINDSWEPT_HILLS, net.minecraft.world.level.biome.Biomes.GROVE, net.minecraft.world.level.biome.Biomes.STONY_PEAKS, net.minecraft.world.level.biome.Biomes.SNOWY_TAIGA)) {
			String name = biome.identifier().getPath();
			if ("high".matches(WildTest.SCENES) != (name.endsWith("forest") || name.equals("taiga"))) {
				continue; // in two halves, because it takes long
			}
			var found = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(biome), p.blockPosition(), 6000, 32, 64));
			if (found == null) {
				WildTest.log("no " + name);
				continue;
			}
			server.runCommand("gamemode creative @a");
			go(found.getFirst());
			context.waitTicks(100);
			for (String season : new String[]{"summer", "winter", "spring", "fall"}) {
				server.runCommand("kill @e[type=!player]");
				context.waitTicks(40);
				server.runCommand("season set " + season + " 3");
				server.runCommand("time set " + (season.equals("fall") ? 15000 : 1500));
				WildTest.on(server, p -> {
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
					long start = System.nanoTime();
					for (int i = 0; i < 60; i++) {
						WildSpawns.someone(p.level(), p);
					}
					Map<String, Integer> who = count(p.level());
					int all = who.values().stream().mapToInt(i -> i).sum();
					WildTest.log("%s, %s: after three minutes %s, %.2f ms a try".formatted(name, season, who, (System.nanoTime() - start) / 6e7));
					WildTest.check(all <= 34, "too many: " + all);
					who.keySet().forEach(n -> met.add(n.split(" ")[0]));
					return 0;
				});
				int before = WildTest.on(server, p -> count(p.level()).values().stream().mapToInt(i -> i).sum());
				context.waitTicks(400);
				WildTest.on(server, p -> {
					int hurt = 0, all = 0;
					for (var e : p.level().getAllEntities()) {
						if (e instanceof WildAnimal a) {
							all++;
							hurt += a.getHealth() < a.getMaxHealth() ? 1 : 0;
						}
					}
					WildTest.log("  twenty seconds later " + all + " of " + before + ", hurt " + hurt);
					WildTest.check(all >= before - 3 && hurt <= 2, "they do not do well");
					return 0;
				});
			}
			context.takeScreenshot("wild_high_land_" + name);
		}
		WildTest.log("met " + met);
		for (String n : "high".matches(WildTest.SCENES) ? new String[]{"eagle", "woodpecker", "badger", "raccoon", "lynx", "boar"} : new String[]{"eagle", "lynx"}) {
			WildTest.check(met.contains(n), "never met: " + n);
		}
	}

	/** Who lives in which sea. */
	private void sea() {
		java.util.Set<String> met = new java.util.TreeSet<>();
		for (var biome : java.util.List.of(net.minecraft.world.level.biome.Biomes.WARM_OCEAN, net.minecraft.world.level.biome.Biomes.DEEP_LUKEWARM_OCEAN, net.minecraft.world.level.biome.Biomes.DEEP_OCEAN, net.minecraft.world.level.biome.Biomes.DEEP_COLD_OCEAN, net.minecraft.world.level.biome.Biomes.FROZEN_OCEAN)) {
			String name = biome.identifier().getPath();
			var found = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(biome), p.blockPosition(), 6000, 32, 64));
			if (found == null) {
				WildTest.log("no " + name);
				continue;
			}
			server.runCommand("gamemode creative @a");
			go(found.getFirst());
			context.waitTicks(100);
			for (String season : new String[]{"summer", "winter"}) {
				server.runCommand("kill @e[type=!player]");
				context.waitTicks(40);
				server.runCommand("season set " + season + " 3");
				server.runCommand("time set 1500");
				WildTest.on(server, p -> {
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
					long start = System.nanoTime();
					for (int i = 0; i < 60; i++) {
						WildSpawns.sea(p.level(), p);
					}
					Map<String, Integer> who = count(p.level());
					int all = who.values().stream().mapToInt(i -> i).sum();
					WildTest.log("%s, %s: after three minutes %s, %.2f ms a try".formatted(name, season, who, (System.nanoTime() - start) / 6e7));
					WildTest.check(all <= 20, "too many: " + all);
					who.keySet().forEach(n -> met.add(n.split(" ")[0]));
					p.level().getEntitiesOfClass(SeaAnimal.class, p.getBoundingBox().inflate(150)).forEach(a -> WildTest.check(SeaAnimal.water(p.level(), a.getBlockX(), a.getBlockZ()) != null, "not in the water: " + a));
					return 0;
				});
				int before = WildTest.on(server, p -> count(p.level()).values().stream().mapToInt(i -> i).sum());
				context.waitTicks(400);
				WildTest.on(server, p -> {
					int hurt = 0, all = 0;
					for (var e : p.level().getAllEntities()) {
						if (e instanceof WildAnimal a) {
							all++;
							if (a instanceof SeaAnimal && !a.isInWater() && !(a instanceof Whale w && w.stage() == Whale.Stage.AIR)) {
								WildTest.log("  on land: " + a);
								hurt++;
							}
							hurt += a.getHealth() < a.getMaxHealth() ? 1 : 0;
						}
					}
					WildTest.log("  twenty seconds later " + all + " of " + before + ", hurt " + hurt);
					WildTest.check(all >= before - 3 && hurt <= 2, "they do not do well");
					return 0;
				});
			}
			context.takeScreenshot("wild_sea_" + name);
		}
		WildTest.log("met " + met);
		for (String n : WildAnimals.SEA.stream().map(net.minecraft.world.entity.EntityType::toShortString).toList()) {
			WildTest.check(met.contains(n), "never met: " + n);
		}
	}

	private void woods() {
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

	static Map<String, Integer> count(ServerLevel level) {
		Map<String, Integer> who = new TreeMap<>();
		for (var e : level.getAllEntities()) {
			if (e instanceof WildAnimal a) {
				String n = a.getType().toShortString() + (a.isBaby() ? " young" : a instanceof Songbird s ? " " + Songbird.Kind.values()[s.kind()].id : a instanceof Penguin q ? " " + Penguin.COATS.get(q.coat()) : a instanceof Bear b && b.isAsleep() ? " asleep" : "");
				who.merge(n, 1, Integer::sum);
			}
		}
		return who;
	}
}
