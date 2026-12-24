package net.livingseasons.worldgen.roads;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Plans every village road around spawn, draws them on a map, checks that they can be walked from end to end, and
 * takes screenshots of a village exit, bridges, a tunnel and a climb.
 * It sits in the mod's own package so it can look at the planned roads directly.
 */
public class RoadsVisualTest implements FabricClientGameTest {
	private static final int RADIUS = number("LS_RADIUS", 2400);
	/** The middle of the part of the world to look at. */
	private static final int CENTRE_X = number("LS_X", 0);
	private static final int CENTRE_Z = number("LS_Z", 0);
	private static final int STEP = 12;

	private record View(String name, Road road, int index) {
	}

	private static int number(String name, int normally) {
		return Integer.parseInt(System.getenv().getOrDefault(name, "" + normally));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("LS_SMOKE") != null && !getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		List<String> failures = new ArrayList<>();
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		if (System.getenv().getOrDefault("LS_VIEW", "choices").equals("choices")) {
			choices(context, seed, failures);
		}
		pickRoads(true);
		VillageRoads.newLayout = number("LS_LAYOUT", VillageRoads.newLayout);
		if (System.getenv("LS_GENTLE") != null) {
			// The gentlest and highest mountains that the settings page offers.
			WorldSettings gentle = new WorldSettings();
			gentle.mountainSteepness = 0.7;
			gentle.mountainHeight = 1.4;
			gentle.worldTop = 1023;
			context.runOnClient(client -> WorldSettings.pick(gentle));
		}
		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(s -> s.setSeed(seed))
			.create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamemode spectator @a");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("season set " + System.getenv().getOrDefault("LS_SEASON", "summer 3"));

			if (System.getenv("LS_SHAPES") != null) {
				server.runOnServer(s -> net.livingseasons.worldgen.WorldSettings.active().groundShapes = number("LS_SHAPES", 0));
			}
			List<View> views = server.computeOnServer(s -> survey(s, failures));
			// Places given as "name x y z yaw pitch; ...", for a look at a spot someone wrote about.
			for (String spot : System.getenv().getOrDefault("LS_SPOTS", "").split(";")) {
				String[] at = spot.trim().split(" ", 2);
				if (at.length == 2) {
					server.runCommand("tp @a " + at[1]);
					context.waitTicks(100);
					TestCompat.waitForChunksRender(sp);
					context.takeScreenshot("spot_" + at[0]);
				}
			}
			if (System.getenv("LS_VILLAGES") != null) {
				for (String at : server.computeOnServer(s -> foreignVillages(s.overworld()))) {
					String[] spot = at.split(" ", 2);
					server.runCommand("tp @a " + spot[1]);
					context.waitTicks(100);
					TestCompat.waitForChunksRender(sp);
					context.takeScreenshot("village_" + spot[0]);
				}
			}
			if (System.getenv("LS_CART") != null) {
				server.runOnServer(s -> drive(s.overworld(), number("LS_CART", 0), failures));
			}
			if (System.getenv("LS_ENDS") != null) {
				ends(context, sp);
			}
			for (View view : views) {
				if (System.getenv("LS_VIEW") != null && !view.name.matches(System.getenv("LS_VIEW"))) {
					continue;
				}
				Road road = view.road;
				int i = view.index;
				boolean gate = view.name.equals("village_gate");
				int back = gate ? i + 30 : Math.max(0, i - (view.name.equals("tunnel") ? 9 : 22));
				double dx = road.x[i] - road.x[back];
				double dz = road.z[i] - road.z[back];
				float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
				int x = (int) road.x[i];
				int z = (int) road.z[i];
				server.runCommand("tp @a " + road.x[back] + " " + (road.y[back] + 2.2) + " " + road.z[back] + " " + yaw + " 8");
				context.waitTicks(100);
				TestCompat.waitForChunksRender(sp);
				context.takeScreenshot("road_" + view.name);
				if (gate || view.name.equals("tunnel") || view.name.endsWith("_mine")) {
					server.computeOnServer(s -> {
						walk(s.overworld(), view, failures);
						barrels(s.overworld(), view, failures);
						return null;
					});
					// A cart in one of the niches near by, seen from the middle of the mine.
					String cart = !view.name.endsWith("_mine") ? "" : server.computeOnServer(s -> {
						for (net.minecraft.world.entity.Entity e : s.overworld().getAllEntities()) {
							if (e instanceof net.minecraft.world.entity.vehicle.minecart.AbstractMinecart) {
								for (int k = road.mineStart[i]; k < road.mineStart[i] + road.mineLength[i]; k++) {
									if (Math.hypot(road.x[k] - e.getX(), road.z[k] - e.getZ()) < 3.6 && Math.abs(road.y[k] + 1 - e.getY()) < 1.2) {
										double bx = road.x[Math.max(0, k - 5)];
										double bz = road.z[Math.max(0, k - 5)];
										return bx + " " + (road.y[k] + 1.6) + " " + bz + " " + Math.toDegrees(Math.atan2(-(e.getX() - bx), e.getZ() - bz)) + " 14";
									}
								}
							}
						}
						return "";
					});
					if (!cart.isEmpty()) {
						server.runCommand("tp @a " + cart);
						context.waitTicks(60);
						TestCompat.waitForChunksRender(sp);
						context.takeScreenshot("road_" + view.name + "_cart");
					}
					continue;
				}
				if (view.name.endsWith("_gate")) {
					server.runCommand("tp @a " + road.x[i - 11] + " " + (road.y[i - 11] + 3) + " " + road.z[i - 11] + " " + (yaw + 12) + " 0");
					context.waitTicks(40);
					TestCompat.waitForChunksRender(sp);
					context.takeScreenshot("road_" + view.name + "_close");
				}
				// From the side and above.
				double size = Math.max(1, Math.hypot(dx, dz));
				double sx = x - dz / size * 34;
				double sz = z + dx / size * 34;
				float sideYaw = (float) Math.toDegrees(Math.atan2(-(x - sx), z - sz));
				server.runCommand("tp @a " + sx + " " + (road.y[i] + 22) + " " + sz + " " + sideYaw + " 30");
				context.waitTicks(80);
				TestCompat.waitForChunksRender(sp);
				context.takeScreenshot("road_" + view.name + "_above");
				if (view.name.endsWith("_bridge")) {
					// To see what holds the bridge up.
					String spot = server.computeOnServer(sv -> sideView(sv.overworld(), road, i));
					server.runCommand("tp @a " + spot);
					context.waitTicks(40);
					TestCompat.waitForChunksRender(sp);
					context.takeScreenshot("road_" + view.name + "_side");
				}
				server.computeOnServer(s -> {
					walk(s.overworld(), view, failures);
					return null;
				});
			}
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("Roads test failed: " + String.join("; ", failures));
		}
	}

	/** What is different from the roads of the first layout, or nothing: only the closest villages are linked, there are no mines, and saved roads stay. */
	private static String firstLayout(RoadNetwork network, RoadNetwork.Link saved, float[] route) {
		if (!Arrays.equals(route, network.road(saved).orElseThrow().x)) {
			return "a saved road moved";
		}
		List<Village> all = network.villagesWithin(0, 0, 4200);
		int links = 0;
		for (Village a : all) {
			if (a.distanceTo(0, 0) > 2400) {
				continue;
			}
			Set<String> found = new HashSet<>();
			for (RoadNetwork.Link link : network.linksOf(a)) {
				found.add(link.name());
				if (link.a().distanceTo(link.b().x, link.b().z) < 700) {
					Road road = network.road(link).orElse(null);
					for (int i = 0; road != null && i < road.length; i++) {
						if (road.mine(i)) {
							return "a mine on " + link.name();
						}
					}
				}
			}
			for (Village b : all) {
				double distance = a.distanceTo(b.x, b.z);
				boolean linked = a != b && distance <= 1400 && all.stream().noneMatch(c -> c != a && c != b && c.distanceTo(a.x, a.z) < distance && c.distanceTo(b.x, b.z) < distance);
				boolean is = found.contains(new RoadNetwork.Link(a, b).name()) || found.contains(new RoadNetwork.Link(b, a).name());
				if (linked != is) {
					return (is ? "a new link " : "a lost link ") + new RoadNetwork.Link(a, b).name();
				}
				links += linked ? 1 : 0;
			}
		}
		log("a world with the first layout keeps its %d links", links / 2);
		return links == 0 ? "no links at all" : "";
	}

	/** Sets the switch on the world settings page for the next world. */
	private static void pickRoads(boolean roads) {
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = roads;
		WorldSettings.pick(settings);
	}

	private static List<Path> files(Path folder) throws IOException {
		try (var files = Files.list(folder)) {
			return files.toList();
		}
	}

	/** A world keeps the choice it was made with, a world from before roads gets none, and saved roads are used again. */
	private static void choices(ClientGameTestContext context, String seed, List<String> failures) {
		pickRoads(false);
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			if (VillageRoads.enabled()) {
				failures.add("roads are on in a world created without them");
			}
		}
		TestWorldSave save;
		RoadNetwork.Link link;
		float[] route;
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			if (!VillageRoads.enabled()) {
				failures.add("roads are off in a new world");
				return;
			}
			save = sp.getWorldSave();
			link = sp.getServer().computeOnServer(RoadsVisualTest::anyRoad);
			route = sp.getServer().computeOnServer(s -> VillageRoads.network(s.overworld()).road(link).orElseThrow().x);
		}
		Path folder = save.getSaveDirectory().resolve("livingseasons");
		try {
			pickRoads(false);
			try (TestSingleplayerContext sp = save.open()) {
				if (!VillageRoads.enabled()) {
					failures.add("an existing world lost its roads");
				} else if (!sp.getServer().computeOnServer(s -> Arrays.equals(route, VillageRoads.network(s.overworld()).road(link).orElseThrow().x))) {
					failures.add("a saved road moved");
				}
			}
			if (!Files.exists(folder.resolve("roads").resolve(link.name() + ".road"))) {
				failures.add("the road was not saved");
			}
			// A world from 1.2.1 or 1.3.0. The other roads around spawn were planned and saved with today's layout, mines included.
			for (Path road : files(folder.resolve("roads"))) {
				if (!road.getFileName().toString().equals(link.name() + ".road")) {
					Files.delete(road);
				}
			}
			Files.writeString(folder.resolve("roads.json"), "{\"enabled\": true, \"layout\": 1}");
			try (TestSingleplayerContext sp = save.open()) {
				String wrong = sp.getServer().computeOnServer(s -> firstLayout(VillageRoads.network(s.overworld()), link, route));
				if (!wrong.isEmpty()) {
					failures.add("an older world changed: " + wrong);
				}
			}
			Files.delete(folder.resolve("roads.json"));
			pickRoads(true);
			try (TestSingleplayerContext sp = save.open()) {
				if (VillageRoads.enabled() || Files.exists(folder.resolve("roads.json"))) {
					failures.add("a world from before roads got roads");
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		log("choices: %s", failures.isEmpty() ? "all kept" : failures);
	}

	private static RoadNetwork.Link anyRoad(MinecraftServer server) {
		RoadNetwork network = VillageRoads.network(server.overworld());
		for (Village village : network.villagesWithin(0, 0, RADIUS)) {
			for (RoadNetwork.Link link : network.linksOf(village)) {
				if (network.road(link).isPresent()) {
					return link;
				}
			}
		}
		throw new AssertionError("no road around spawn");
	}

	/** Where to stand to walk over a bridge, and then the center of the village its road leaves from: x, y, z, x, y, z, x, z. */
	public static double[] overABridge(MinecraftServer server) {
		RoadNetwork network = VillageRoads.network(server.overworld());
		for (Village village : network.villagesWithin(0, 0, RADIUS)) {
			for (RoadNetwork.Link link : network.linksOf(village)) {
				Road road = network.road(link).orElse(null);
				for (int i = 0; road != null && i < road.length - 6; i++) {
					if (road.kind[i] == Road.BRIDGE && road.bridgeLength[i] >= 8 && road.kind[i + 6] == Road.BRIDGE) {
						return new double[]{road.x[i], road.y[i], road.z[i], road.x[i + 6], road.y[i + 6], road.z[i + 6], village.x, village.z};
					}
				}
			}
		}
		throw new AssertionError("no bridge around spawn");
	}

	private static List<View> survey(MinecraftServer server, List<String> failures) {
		ServerLevel level = server.overworld();
		RoadNetwork network = VillageRoads.network(level);
		List<View> views = new ArrayList<>();
		if (network == null) {
			failures.add("roads are off in a new world");
			return views;
		}
		long start = System.nanoTime();
		List<Village> villages = network.villagesWithin(CENTRE_X, CENTRE_Z, RADIUS);
		log("%d villages within %d blocks, found in %d ms", villages.size(), RADIUS, (System.nanoTime() - start) / 1_000_000);
		Set<String> seen = new HashSet<>();
		List<Road> roads = new ArrayList<>();
		int links = 0;
		start = System.nanoTime();
		int[] quick = new int[300];
		for (int i = 0; i < quick.length; i++) {
			quick[i] = network.ground(i * 36, i * 52, i == 0 ? network.maxY() : quick[i - 1]);
		}
		long quickTime = System.nanoTime() - start;
		start = System.nanoTime();
		int far = 0;
		int sum = 0;
		for (int i = 0; i < quick.length; i++) {
			int off = Math.abs(quick[i] - network.exactGround(i * 36, i * 52));
			far += off > 4 ? 1 : 0;
			sum += off;
		}
		log("300 ground heights in %d ms, exact ones in %d ms. Off by %.2f blocks on average, %d by more than 4", quickTime / 1_000_000,
			(System.nanoTime() - start) / 1_000_000, sum / (double) quick.length, far);
		if (far > quick.length / 20) {
			failures.add("quick ground heights are wrong in " + far + " of " + quick.length + " places");
		}
		// A place far from what is known already, as when someone travels there.
		start = System.nanoTime();
		network.near(500, 500);
		log("the roads at a new place took %d ms", (System.nanoTime() - start) / 1_000_000);
		start = System.nanoTime();
		villages.stream().flatMap(v -> network.linksOf(v).stream()).distinct().toList().parallelStream().forEach(network::road);
		for (Village village : villages) {
			for (RoadNetwork.Link link : network.linksOf(village)) {
				if (!seen.add(link.name())) {
					continue;
				}
				links++;
				long t = System.nanoTime();
				Road road = network.road(link).orElse(null);
				long ms = (System.nanoTime() - t) / 1_000_000;
				double straight = link.a().distanceTo(link.b().x, link.b().z);
				if (road == null) {
					log("%s: %.0f blocks apart, no road (%d ms)", link.name(), straight, ms);
					continue;
				}
				roads.add(road);
				int bridge = 0;
				int tunnel = 0;
				int longest = 0;
				int climb = 0;
				for (int i = 0; i < road.length; i++) {
					bridge += road.kind[i] == Road.BRIDGE ? 1 : 0;
					tunnel += road.kind[i] == Road.TUNNEL ? 1 : 0;
					longest = Math.max(longest, road.bridgeLength[i]);
					climb += i > 0 && road.y[i] != road.y[i - 1] ? 1 : 0;
				}
				log("%s: %.0f blocks apart, road %d, bridges %d (longest %d), tunnels %d, steps %d (%d ms) from %.0f %.0f to %.0f %.0f", link.name(), straight,
					road.length, bridge, longest, tunnel, climb, ms, road.x[0], road.z[0], road.x[road.length - 1], road.z[road.length - 1]);
			}
		}
		log("%d roads for %d links, planned in %d ms", roads.size(), links, (System.nanoTime() - start) / 1_000_000);
		nodes(network, villages);
		if (roads.isEmpty()) {
			failures.add("no roads around spawn");
			return views;
		}
		int close = 0;
		int points = 0;
		for (Road road : roads) {
			for (int i = 0; i < road.length; i++) {
				if ((road.kind[i] == Road.BRIDGE && i + 1 < road.length && road.kind[i + 1] == Road.BRIDGE || road.mine(i) && i + 1 < road.length && road.mine(i + 1))
						&& Math.abs(Math.abs(road.x[i + 1] - road.x[i]) + Math.abs(road.z[i + 1] - road.z[i]) - 1) > 0.01) {
					failures.add("a bridge or mine bends at " + road.x[i] + " " + road.z[i]);
				}
			}
			for (int i = 0; i < road.length; i += 4) {
				points++;
				// None grow in water.
				if (road.floor[i] >= network.seaLevel() && !road.mine(i) && network.giantTreeNear(road.x[i], road.z[i], 8)) {
					close++;
					log("  may meet a giant tree at %.0f %d %.0f, ground %d, kind %d, %d of %d", road.x[i], road.y[i], road.z[i], road.floor[i], road.kind[i], i, road.length);
				}
			}
		}
		crossings(roads);
		log("roads add up to %08x", roads.stream().mapToInt(r -> Arrays.hashCode(r.x) * 31 + Arrays.hashCode(r.z) * 17 + Arrays.hashCode(r.y) * 7 + Arrays.hashCode(r.kind) * 3 + Arrays.hashCode(r.look)).sum());
		log("%d of %d road points are where a giant tree's trunk may stand", close, points);
		if (close > 0) {
			failures.add(close + " road points run through giant trees");
		}
		if (System.getenv("LS_ROADMAP") != null) {
			map(network, roads);
		}

		Road first = roads.getFirst();
		views.add(new View("village_exit", first, 30));
		views.add(new View("village_gate", first, 5));
		for (Road road : roads) {
			for (int i = 0; i < road.length; i++) {
				if (road.kind[i] == Road.BRIDGE && road.bridgeStart[i] == i && road.look[i] == BridgeDesign.SMALL.ordinal()) {
					int lowest = road.y[i];
					for (int j = i; j < i + road.bridgeLength[i]; j++) {
						lowest = Math.min(lowest, network.exactGround((int) Math.floor(road.x[j]), (int) Math.floor(road.z[j])));
					}
					log("  small bridge at %.0f %d %.0f, %d long, over ground at %d", road.x[i], road.y[i], road.z[i], road.bridgeLength[i], lowest);
				}
			}
		}
		for (BridgeDesign design : BridgeDesign.values()) {
			log("%d %s bridges", roads.stream().mapToLong(r -> java.util.stream.IntStream.range(0, r.length)
				.filter(i -> r.kind[i] == Road.BRIDGE && r.bridgeStart[i] == i && r.look[i] == design.ordinal()).count()).sum(), design);
			pick(views, roads, design.name().toLowerCase(java.util.Locale.ROOT) + "_bridge", (r, i) -> r.kind[i] == Road.BRIDGE && i == r.bridgeStart[i] + r.bridgeLength[i] / 2
				&& r.look[i] == design.ordinal() ? r.bridgeLength[i] : -1);
		}
		pick(views, roads, "tunnel", (r, i) -> r.kind[i] == Road.TUNNEL && r.kind[i - 1] != Road.TUNNEL ? r.floor[i + 5] - r.y[i + 5] : -1);
		for (MineDesign design : MineDesign.values()) {
			log("%d %s mines, longest %d", roads.stream().mapToLong(r -> java.util.stream.IntStream.range(0, r.length)
				.filter(i -> r.mine(i) && r.mineStart[i] == i && r.look[i] == design.ordinal() + 1).count()).sum(), design,
				roads.stream().flatMapToInt(r -> java.util.stream.IntStream.range(0, r.length).filter(i -> r.mine(i) && r.look[i] == design.ordinal() + 1).map(i -> r.mineLength[i])).max().orElse(0));
			String name = design.name().toLowerCase(java.util.Locale.ROOT);
			pick(views, roads, name + "_mine", (r, i) -> r.mine(i) && r.look[i] == design.ordinal() + 1 && i == r.mineStart[i] + r.mineLength[i] / 2 ? r.mineLength[i] : -1);
			pick(views, roads, name + "_gate", (r, i) -> i > 30 && r.mine(i) && r.look[i] == design.ordinal() + 1 && i == r.mineStart[i] ? r.mineLength[i] : -1);
		}
		// Where a road ends on another one that leads to the same village.
		int forks = 0;
		for (Road road : roads) {
			if (road.beyondEnd > 60 && road.length > 80 && forks < 4) {
				views.add(new View("fork" + ++forks, road, road.length - 12));
			}
		}
		log("%d roads join another one on the way", roads.stream().filter(r -> r.beyondStart > 0 || r.beyondEnd > 0).count());
		// Where another road joins at a different height.
		pick(views, roads, "meeting", (r, i) -> {
			int most = 0;
			for (Road other : r.kind[i] != Road.GROUND ? List.<Road>of() : roads) {
				it.unimi.dsi.fastutil.ints.IntArrayList near = other == r ? null : other.pointsNear((int) Math.floor(r.x[i]) >> 4, (int) Math.floor(r.z[i]) >> 4);
				for (int k = 0; near != null && k < near.size(); k++) {
					int j = near.getInt(k);
					int apart = Math.abs(r.y[i] - other.y[j]);
					if (apart <= 5 && other.kind[j] == Road.GROUND && j >= 26 && j < other.length - 26 && Math.hypot(r.x[i] - other.x[j], r.z[i] - other.z[j]) < 1.5) {
						most = Math.max(most, apart);
					}
				}
			}
			return most;
		});
		pick(views, roads, "desert", (r, i) -> i % 40 == 0 && r.kind[i] == Road.GROUND && r.fromVillage(i) > 60 && network.biome(r, i).is(net.minecraft.world.level.biome.Biomes.DESERT) ? 1 : -1);
		pick(views, roads, "beach", (r, i) -> i % 40 == 0 && r.kind[i] == Road.GROUND && r.fromVillage(i) > 60 && network.biome(r, i).is(net.minecraft.tags.BiomeTags.IS_BEACH) ? 1 : -1);
		int inside = 0;
		String built = "";
		for (Road road : roads) {
			for (int i = 20; i < road.length - 20; i += 4) {
				double x = road.x[i];
				double z = road.z[i];
				if (!road.mine(i) && network.sitesNear(x, z).stream().anyMatch(site -> site.covers(x, z, 0))) {
					inside++;
					built = Math.round(x) + " " + road.y[i] + " " + Math.round(z);
				}
			}
		}
		foretold(level, network, roads, failures);
		log("%d road points run through buildings of other structures %s", inside, built);
		pick(views, roads, "climb", (r, i) -> r.kind[i] == Road.GROUND ? Math.abs(r.y[Math.min(r.length - 1, i + 20)] - r.y[Math.max(0, i - 20)]) : -1);
		pick(views, roads, "middle", (r, i) -> r.kind[i] == Road.GROUND && i == r.length / 2 ? r.length : -1);
		return views;
	}

	/** Counts the places where one road meets another at a different height, away from the villages. */
	private static void crossings(List<Road> roads) {
		int meet = 0;
		int uneven = 0;
		for (int p = 0; p < roads.size(); p++) {
			for (int q = p + 1; q < roads.size(); q++) {
				Road r = roads.get(p);
				Road o = roads.get(q);
				int last = -100;
				for (int i = 26; i < r.length - 26; i += 2) {
					for (int j = 26; j < o.length - 26; j += 2) {
						if (i - last > 40 && Math.abs(r.x[i] - o.x[j]) < 2 && Math.abs(r.z[i] - o.z[j]) < 2) {
							last = i;
							meet++;
							int apart = Math.abs(r.y[i] - o.y[j]);
							if (apart > 0) {
								uneven++;
								log("  roads meet %d apart at %.0f %d %.0f, kinds %d and %d", apart, r.x[i], r.y[i], r.z[i], r.kind[i], o.kind[j]);
							}
						}
					}
				}
			}
		}
		int clashes = 0;
		for (int p = 0; p < roads.size(); p++) {
			clashes += roads.get(p).clashes(roads.subList(0, p)).size();
		}
		log("%d places where a bridge or mine runs into another road", clashes);
		log("roads meet in %d places away from villages, %d of them uneven", meet, uneven);
	}

	/** Where to stand for the clearest look at a bridge from the side: position, yaw and pitch. */
	private static String sideView(ServerLevel level, Road road, int middle) {
		int from = Math.max(1, Math.max(road.bridgeStart[middle], middle - 24));
		int to = Math.min(road.length - 2, Math.min(road.bridgeStart[middle] + road.bridgeLength[middle] - 1, middle + 24));
		double dx = road.x[to] - road.x[from];
		double dz = road.z[to] - road.z[from];
		double size = Math.max(1, Math.hypot(dx, dz));
		double best = -1;
		String answer = "";
		for (int side = -1; side <= 1; side += 2) {
			for (int away = 14; away <= 38; away += 6) {
				for (int up = -8; up <= 10; up += 3) {
					for (int shift = -16; shift <= 16; shift += 16) {
						double x = road.x[middle] - dz / size * away * side + dx / size * shift;
						double z = road.z[middle] + dx / size * away * side + dz / size * shift;
						double y = road.y[middle] + up;
						double seen = level.getBlockState(BlockPos.containing(x, y + 1.6, z)).isAir() ? 0 : -1000;
						for (int i = from; i <= to; i += 3) {
							boolean clear = true;
							for (double t = 0.02; t < 0.86 && clear; t += 0.03) {
								clear = level.getBlockState(BlockPos.containing(x + (road.x[i] - x) * t, y + 1.6 + (road.y[i] - y - 1.6) * t, z + (road.z[i] - z) * t)).isAir();
							}
							seen += clear ? 1 : 0;
						}
						seen += up < 4 ? 0.5 : 0;
						seen -= Math.abs(away - 26) / 40.0;
						if (seen > best) {
							best = seen;
							float yaw = (float) Math.toDegrees(Math.atan2(-(road.x[middle] - x), road.z[middle] - z));
							double pitch = Math.toDegrees(Math.atan2(y + 1.6 - road.y[middle], Math.hypot(road.x[middle] - x, road.z[middle] - z)));
							answer = x + " " + y + " " + z + " " + yaw + " " + pitch;
						}
					}
				}
			}
		}
		return answer.isEmpty() ? road.x[middle] + " " + (road.y[middle] + 20) + " " + road.z[middle] + " 0 60" : answer;
	}

	private interface Score {
		int of(Road road, int index);
	}

	private static void pick(List<View> views, List<Road> roads, String name, Score score) {
		View best = null;
		int bestScore = 0;
		for (Road road : roads) {
			for (int i = 30; i < road.length - 30; i++) {
				int s = score.of(road, i);
				if (s > bestScore) {
					bestScore = s;
					best = new View(name, road, i);
				}
			}
		}
		if (best == null) {
			log("nothing to show for %s", name);
		} else {
			log("%s at %.0f %d %.0f", name, best.road.x[best.index], best.road.y[best.index], best.road.z[best.index]);
			views.add(best);
		}
	}

	/** Which villages other mods add, where, and how many roads they get. LS_VILLAGES is how many of them to show, LS_TOWERS a structure set to show too. */
	private static List<String> foreignVillages(ServerLevel level) {
		RoadNetwork network = VillageRoads.network(level);
		List<String> spots = new ArrayList<>();
		Set<String> kinds = new HashSet<>();
		for (Village village : network.villagesWithin(CENTRE_X, CENTRE_Z, RADIUS)) {
			var chunk = level.getChunk(village.chunkX, village.chunkZ, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS);
			var structures = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
			String kind = chunk.getAllStarts().entrySet().stream().filter(e -> !e.getValue().getPieces().isEmpty()).map(e -> String.valueOf(structures.getKey(e.getKey())))
				.filter(id -> id.contains("village")).findFirst().orElse("MISSING");
			int ground = network.exactGround((int) village.x, (int) village.z);
			long roads = network.linksOf(village).stream().filter(link -> network.road(link).isPresent()).count();
			String biome = net.livingseasons.compat.Compat.biomeLookup(level.getChunkSource().getGenerator(), level.getChunkSource().randomState()).at((int) village.x >> 2, ground >> 2, (int) village.z >> 2)
				.unwrapKey().map(key -> key.identifier().toString()).orElse("?");
			log("village %s at %.0f %d %.0f in %s with %d of %d roads", kind, village.x, ground, village.z, biome, roads, network.linksOf(village).size());
			if (!kind.startsWith("minecraft:") && kinds.add(kind) && kinds.size() <= Integer.parseInt(System.getenv("LS_VILLAGES"))) {
				spots.add(String.format(java.util.Locale.ROOT, "%s %.0f %d %.0f 180 30", kind.replaceAll(".*village_", ""), village.x, ground + 38, village.z + 62));
			}
		}
		// And their other buildings, which are rarer.
		String towers = System.getenv("LS_TOWERS");
		if (towers == null) {
			return spots;
		}
		var state = level.getChunkSource().getGeneratorState();
		var structures = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
		var set = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET).stream()
			.filter(one -> towers.equals(name(level, one))).findFirst().orElseThrow();
		var placement = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) set.placement();
		int foretold = 0;
		int all = 0;
		for (int cellX = -14; cellX < 14; cellX++) {
			for (int cellZ = -14; cellZ < 14; cellZ++) {
				var chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), cellX * placement.spacing(), cellZ * placement.spacing());
				if (!placement.isStructureChunk(state, chunk.x(), chunk.z())) {
					continue;
				}
				for (var start : level.getChunk(chunk.x(), chunk.z(), net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getAllStarts().values()) {
					String kind = String.valueOf(structures.getKey(start.getStructure()));
					if (start.getPieces().isEmpty() || set.structures().stream().noneMatch(entry -> entry.structure().value() == start.getStructure())) {
						continue;
					}
					var box = start.getBoundingBox();
					var centre = box.getCenter();
					all++;
					boolean known = network.sitesNear(centre.getX(), centre.getZ()).stream().anyMatch(site -> site.covers(centre.getX(), centre.getZ(), 24));
					foretold += known ? 1 : 0;
					log("tower %s in %s at %d %d %d, %s", kind, net.livingseasons.compat.Compat.biomeLookup(level.getChunkSource().getGenerator(), state.randomState()).at(centre.getX() >> 2, box.maxY() >> 2, centre.getZ() >> 2).getRegisteredName(), centre.getX(), box.minY(), centre.getZ(), known ? "foretold" : "NOT FORETOLD");
					if (kinds.add(kind) && spots.size() < Integer.parseInt(System.getenv("LS_VILLAGES"))) {
						spots.add(String.format(java.util.Locale.ROOT, "%s %d %d %d 180 25", kind.replaceAll(".*[:/]", ""), centre.getX(), box.minY() + 32, box.maxZ() + 36));
					}
				}
			}
		}
		log("%d of %d towers are foretold", foretold, all);
		return spots;
	}

	/** Buildings that the roads avoid must really stand where they were expected. */
	private static void foretold(ServerLevel level, RoadNetwork network, List<Road> roads, List<String> failures) {
		Set<RoadNetwork.Site> seen = new HashSet<>();
		int right = 0;
		for (Road road : roads) {
			for (int i = 0; i < road.length && seen.size() < 8; i += 40) {
				for (RoadNetwork.Site site : network.sitesNear(road.x[i], road.z[i])) {
					if (seen.add(site)) {
						var box = site.pieces().getFirst();
						var chunk = new net.minecraft.world.level.ChunkPos(box.minX() + box.maxX() >> 5, box.minZ() + box.maxZ() >> 5);
						level.getChunk(chunk.x(), chunk.z(), net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_REFERENCES);
						right += net.livingseasons.compat.Compat.structuresAt(level.structureManager(), chunk).stream().flatMap(start -> start.getPieces().stream())
							.anyMatch(piece -> piece.getBoundingBox().minX() == box.minX() && piece.getBoundingBox().maxZ() == box.maxZ()) ? 1 : 0;
					}
				}
			}
		}
		log("%d of %d foretold buildings are there", right, seen.size());
		if (right < seen.size()) {
			failures.add("buildings are not where they were foretold");
		}
	}

	/** Every barrel in a mine holds something for whoever opens it. */
	private static void barrels(ServerLevel level, View view, List<String> failures) {
		int full = 0;
		int empty = 0;
		Set<BlockPos> seen = new HashSet<>();
		for (int i = view.road.mineStart[view.index]; view.road.mine(view.index) && i < view.road.mineStart[view.index] + view.road.mineLength[view.index]; i += 3) {
			for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(view.road.x[i] - 9, view.road.y[i], view.road.z[i] - 9), BlockPos.containing(view.road.x[i] + 9, view.road.y[i] + 4, view.road.z[i] + 9))) {
				if (level.getBlockState(p).is(Blocks.BARREL) && seen.add(p.immutable())) {
					boolean loot = level.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity barrel && barrel.getLootTable() != null;
					full += loot ? 1 : 0;
					empty += loot ? 0 : 1;
				}
			}
		}
		log("%s: %d barrels with loot, %d without", view.name, full, empty);
		if (empty > 0) {
			failures.add(empty + " barrels without loot in " + view.name);
		}
	}

	/** Walks the centre line around a view: there must be floor to stand on, room to stand, and no step over half a block. */
	private static void walk(ServerLevel level, View view, List<String> failures) {
		Road road = view.road;
		RoadNetwork network = VillageRoads.network(level);
		double previous = Double.NaN;
		int bad = 0;
		int steps = 0;
		int checked = 0;
		String example = "";
		// Four samples a block: a player on a diagonal also touches the blocks in between.
		int reach = Math.max(40, road.mine(view.index) ? road.mineLength[view.index] / 2 + 20 : 0);
		for (int k = 4 * Math.max(26, view.index - reach); k < 4 * Math.min(road.length - 26, view.index + reach); k++) {
			int i = k / 4;
			float t = k % 4 / 4f;
			int x = (int) Math.floor(road.x[i] + (road.x[i + 1] - road.x[i]) * t);
			int z = (int) Math.floor(road.z[i] + (road.z[i + 1] - road.z[i]) * t);
			double feet = Double.NaN;
			int deck = road.kind[i] == Road.BRIDGE ? road.deck(i, network) : road.y[i];
			// Where two roads meet, the ground is a little higher or lower than planned.
			int off = road.kind[i] == Road.GROUND ? 3 : 1;
			for (int y = deck + off; y >= deck - off; y--) {
				BlockPos p = new BlockPos(x, y, z);
				if (y > deck + 1 && !level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) {
					continue;
				}
				if (level.getBlockState(p).is(Blocks.SNOW)) {
					// Fallen snow is the weather's doing, not the road's.
					continue;
				}
				var shape = level.getBlockState(p).getCollisionShape(level, p);
				if (!shape.isEmpty()) {
					feet = y + shape.max(net.minecraft.core.Direction.Axis.Y);
					break;
				}
			}
			checked++;
			if (Double.isNaN(feet)) {
				bad++;
				example = x + " " + deck + " " + z + " no floor, kind " + road.kind[i];
				if (bad <= 6) {
					StringBuilder column = new StringBuilder();
					for (int up = -6; up <= 5; up++) {
						column.append(' ').append(level.getBlockState(new BlockPos(x, deck + up, z)).getBlock().getDescriptionId().replace("block.minecraft.", ""));
					}
					for (Road other : network.near(x >> 4, z >> 4)) {
						int close = 0;
						for (int j = 1; j < other.length; j++) {
							if (Math.hypot(other.x[j] - x, other.z[j] - z) < Math.hypot(other.x[close] - x, other.z[close] - z)) {
								close = j;
							}
						}
						column.append(" | road ").append(other.id).append(other == road ? " (this)" : "").append(" point ").append(close).append(" of ").append(other.length)
							.append(" at ").append(Math.round(other.x[close])).append(' ').append(other.y[close]).append(' ').append(Math.round(other.z[close]))
							.append(" kind ").append(other.kind[close]);
						for (int j = 0; j < other.length; j++) {
							if (other.kind[j] == Road.BRIDGE && (j == 0 || other.kind[j - 1] != Road.BRIDGE) && Math.hypot(other.x[j] - x, other.z[j] - z) < 80) {
								Blueprint bridge = other.bridge(other.bridgeStart[j], network);
								column.append(" bridge ").append(j).append(" at ").append(Math.round(other.x[j])).append(' ').append(other.y[j]).append(' ').append(Math.round(other.z[j]))
									.append(" design ").append(other.look[j]).append(" long ").append(bridge.length);
							}
						}
					}
					log("  no floor at %d of %d: %s,%s", i, road.length, example, column);
				}
				previous = feet;
				continue;
			}
			BlockPos head = BlockPos.containing(x + 0.5, feet + 1.2, z + 0.5);
			BlockState at = level.getBlockState(head);
			if (Double.isNaN(feet) || !at.getCollisionShape(level, head).isEmpty()) {
				bad++;
				example = x + " " + road.y[i] + " " + z + " " + at + " kind " + road.kind[i];
				if (bad <= 12) {
					log("  blocked at %d of %d: %s", i, road.length, example + " feet " + feet + " floor " + road.floor[i]);
				}
			} else if (!Double.isNaN(previous) && Math.abs(feet - previous) > 0.6) {
				steps++;
				example = x + " " + road.y[i] + " " + z + " step " + (feet - previous) + " kind " + road.kind[i];
				StringBuilder around = new StringBuilder();
				for (int j = i - 4; j <= i + 4; j++) {
					around.append(' ').append(road.y[j]).append(road.step[j] ? "s" : "").append('k').append(road.kind[j]);
				}
				for (int up = -2; up <= 2; up++) {
					around.append(' ').append(level.getBlockState(new BlockPos(x, road.y[i] + up, z)).getBlock().getDescriptionId().replace("block.minecraft.", ""));
				}
				log("  jump at %d: %s,%s", i, example, around);
			}
			previous = feet;
		}
		log("%s: walked %d spots, %d blocked, %d jumps %s", view.name, checked, bad, steps, example);
		if (bad + steps > 2) {
			failures.add(view.name + ": " + bad + " blocked, " + steps + " jumps, e.g. " + example);
		}
	}

	/** The largest cart: half its width, its height, and half the length of its body. */
	private static final double CART = 1.2;
	private static final double CART_HEIGHT = 3.3;
	private static final int CART_LENGTH = 2;

	/** Takes a box as large as the largest cart along the roads nearest to the middle, LS_CART of them, and two of them side by side. */
	private static void drive(ServerLevel level, int most, List<String> failures) {
		RoadNetwork network = VillageRoads.network(level);
		List<Road> roads = network.villagesWithin(CENTRE_X, CENTRE_Z, RADIUS).stream()
			.sorted(java.util.Comparator.comparingDouble(v -> v.distanceTo(CENTRE_X, CENTRE_Z)))
			.flatMap(v -> network.linksOf(v).stream()).distinct().flatMap(link -> network.road(link).stream()).distinct().limit(most).toList();
		int[] total = new int[6];
		for (Road road : roads) {
			for (long chunk : road.chunks()) {
				level.getChunk(net.minecraft.world.level.ChunkPos.getX(chunk), net.minecraft.world.level.ChunkPos.getZ(chunk));
			}
			int lanes = 11;
			double[][] floors = new double[road.length][lanes];
			for (int i = 0; i < road.length; i++) {
				double[] ahead = heading(road, i, 2);
				for (int lane = 0; lane < lanes; lane++) {
					double side = (lane - 5) * 0.48;
					floors[i][lane] = floor(level, road, network, i, road.x[i] - ahead[1] * side, road.z[i] + ahead[0] * side);
				}
			}
			int[] shown = new int[6];
			for (int i = CART_LENGTH; i < road.length - CART_LENGTH; i++) {
				// 0: streets, 1 to 3: road, bridge, mine.
				boolean street = road.fromVillage(i) < 26;
				String where = street ? "street" : road.mine(i) ? "mine" : road.kind[i] == Road.BRIDGE ? "bridge " + BridgeDesign.values()[road.look[i]] : "road";
				String wrong = "";
				for (int cart = -1; cart <= 1; cart++) {
					int from = cart == 0 ? 3 : cart < 0 ? 0 : 5;
					int to = cart == 0 ? 7 : cart < 0 ? 5 : 10;
					double highest = -999;
					double step = 0;
					for (int lane = from; lane <= to; lane++) {
						for (int k = i - CART_LENGTH; k <= i + CART_LENGTH; k++) {
							highest = Math.max(highest, floors[k][lane]);
						}
						step = Math.max(step, Math.abs(floors[i][lane] - floors[i - 1][lane]));
					}
					int kind = -1;
					if (step > 1.1) {
						kind = cart == 0 ? 0 : 1;
						wrong = "step of " + step;
					} else {
						double[] ahead = heading(road, i, 2);
						for (int lane = from; lane <= to && kind < 0; lane++) {
							double side = (lane - 5) * 0.48;
							int x = (int) Math.floor(road.x[i] - ahead[1] * side);
							int z = (int) Math.floor(road.z[i] + ahead[0] * side);
							for (int y = (int) Math.floor(highest + 0.01); y <= (int) Math.floor(highest + CART_HEIGHT) && kind < 0; y++) {
								BlockPos p = new BlockPos(x, y, z);
								var shape = level.getBlockState(p).getCollisionShape(level, p);
								if (!shape.isEmpty() && y + shape.max(net.minecraft.core.Direction.Axis.Y) > highest + 0.01 && y + shape.min(net.minecraft.core.Direction.Axis.Y) < highest + CART_HEIGHT) {
									kind = cart == 0 ? 2 : 3;
									wrong = level.getBlockState(p).getBlock().getDescriptionId().replace("block.minecraft.", "") + " " + (y - highest) + " up, lane " + (lane - 5);
								}
							}
						}
					}
					if (kind >= 0) {
						if (street) {
							total[5]++;
							break;
						}
						total[kind]++;
						if (shown[kind]++ < 3) {
							log("  %s %s for %s at %d of %d, %.0f %d %.0f: %s", where, kind < 2 ? "steps" : "is blocked", cart == 0 ? "a cart" : "two carts", i, road.length, road.x[i], road.y[i], road.z[i], wrong);
						}
						if (cart == 0 && kind == 0 || step > 1.6 && shown[kind] < 5) {
							StringBuilder around = new StringBuilder("village " + road.fromVillage(i));
							for (int j = Math.max(0, i - 6); j <= Math.min(road.length - 1, i + 6); j++) {
								around.append(' ').append(road.y[j]).append(road.step[j] ? "s" : "").append('k').append(road.kind[j]).append('f').append(road.floor[j]).append('/').append(floors[j][0]).append('/').append(floors[j][5]).append('/').append(floors[j][10]);
							}
							for (Road other : network.near((int) road.x[i] >> 4, (int) road.z[i] >> 4)) {
								int close = 0;
								for (int j = 1; j < other.length; j++) {
									close = Math.hypot(other.x[j] - road.x[i], other.z[j] - road.z[i]) < Math.hypot(other.x[close] - road.x[i], other.z[close] - road.z[i]) ? j : close;
								}
								around.append(String.format(" | %s %.1f away at %d, point %d of %d kind %d", other == road ? "this" : "other", Math.hypot(other.x[close] - road.x[i], other.z[close] - road.z[i]), other.y[close], close, other.length, other.kind[close]));
							}
							for (int lane = 0; lane < lanes; lane += 5) {
								double[] ahead = heading(road, i, 2);
								double side = (lane - 5) * 0.48;
								BlockPos on = BlockPos.containing(road.x[i] - ahead[1] * side, floors[i][lane] - 0.1, road.z[i] + ahead[0] * side);
								around.append(" | ").append(level.getBlockState(on).getBlock().getDescriptionId().replace("block.minecraft.", ""));
							}
							var names = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
							for (var start : net.livingseasons.compat.Compat.structuresAt(level.structureManager(), new net.minecraft.world.level.ChunkPos((int) Math.floor(road.x[i]) >> 4, (int) Math.floor(road.z[i]) >> 4))) {
								for (var piece : start.getPieces()) {
									var box = piece.getBoundingBox();
									if (box.maxX() >= road.x[i] - 4 && box.minX() <= road.x[i] + 4 && box.maxZ() >= road.z[i] - 4 && box.minZ() <= road.z[i] + 4 && box.maxY() >= road.y[i] - 6) {
										around.append(" | ").append(names.getKey(start.getStructure())).append(' ').append(box.minY()).append(" to ").append(box.maxY()).append(' ').append(piece.getClass().getSimpleName());
									}
								}
							}
							log("    %s", around);
						}
						if (cart != 0) {
							break;
						}
					}
				}
				if (!street && i > 8 && i < road.length - 8 && road.kind[i] == Road.GROUND) {
					double[] before = heading(road, i - 4, 2);
					double[] after = heading(road, i + 4, 2);
					double turn = Math.acos(Math.clamp(before[0] * after[0] + before[1] * after[1], -1, 1));
					if (turn > 8 / 6.0) {
						total[4]++;
						if (shown[4]++ < 2) {
							log("  tight bend at %d of %d, %.0f %d %.0f: %.0f degrees in 8 blocks", i, road.length, road.x[i], road.y[i], road.z[i], Math.toDegrees(turn));
							StringBuilder around = new StringBuilder();
							for (int j = Math.max(0, i - 14); j <= Math.min(road.length - 1, i + 14); j++) {
								around.append(String.format(" %.1f,%.1f,%d,%d", road.x[j], road.z[j], road.y[j], road.kind[j]));
							}
							log("    bend%s, joined %d %d", around, road.beyondStart, road.beyondEnd);
						}
					}
				}
			}
		}
		int length = roads.stream().mapToInt(road -> road.length).sum();
		log("a cart on %d roads, %d blocks: %d steps and %d blocked; two side by side: %d steps and %d blocked; %d in tight bends; %d in village streets", roads.size(), length,
			total[0], total[2], total[1], total[3], total[4], total[5]);
		if (total[0] + total[2] > 0) {
			failures.add("a cart cannot get through everywhere");
		}
	}

	private static double[] heading(Road road, int i, int span) {
		int before = Math.max(0, i - span);
		int after = Math.min(road.length - 1, i + span);
		double dx = road.x[after] - road.x[before];
		double dz = road.z[after] - road.z[before];
		double size = Math.max(0.01, Math.hypot(dx, dz));
		return new double[] {dx / size, dz / size};
	}

	/** Top of what a wheel stands on. */
	private static double floor(ServerLevel level, Road road, RoadNetwork network, int i, double x, double z) {
		int deck = road.kind[i] == Road.BRIDGE ? road.deck(i, network) : road.y[i];
		for (int y = deck + 3; y >= deck - 6; y--) {
			BlockPos p = BlockPos.containing(x, y, z);
			BlockState state = level.getBlockState(p);
			var shape = state.getCollisionShape(level, p);
			if (!shape.isEmpty() && !state.is(Blocks.SNOW)) {
				double top = y + shape.max(net.minecraft.core.Direction.Axis.Y);
				BlockPos above = p.above();
				// Overhead, not underfoot.
				if (y > deck + 1 && level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty() || !level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
					continue;
				}
				return top;
			}
		}
		return deck - 6;
	}

	private record End(Road road, boolean start, int steep) {
		int at(int i) {
			return start ? i : road.length - 1 - i;
		}
	}

	/** Looks at the steepest places where roads enter villages, LS_ENDS of them. LS_LAYOUT=6 with LS_SHAPES=1 shows them as up to 1.15.0. */
	private static void ends(ClientGameTestContext context, TestSingleplayerContext sp) {
		TestServerContext server = sp.getServer();
		List<End> ends = server.computeOnServer(s -> {
			RoadNetwork network = VillageRoads.network(s.overworld());
			List<End> all = new ArrayList<>();
			List<Road> seen = new ArrayList<>();
			for (Village village : network.villagesWithin(CENTRE_X, CENTRE_Z, RADIUS)) {
				for (RoadNetwork.Link link : network.linksOf(village)) {
					Road road = network.road(link).orElse(null);
					if (road == null || road.length < 80 || seen.contains(road)) {
						continue;
					}
					seen.add(road);
					for (boolean start : new boolean[] {true, false}) {
						int beyond = start ? road.beyondStart : road.beyondEnd;
						int low = 1000, high = -1000;
						Village own = start ? link.a() : link.b();
						int cx = (int) road.x[start ? 0 : road.length - 1], cz = (int) road.z[start ? 0 : road.length - 1];
						if (beyond > 0 || !own.covers(cx, cz, 12)) {
							continue;
						}
						for (int dx = -16; dx <= 16; dx += 8) {
							for (int dz = -16; dz <= 16; dz += 8) {
								int y = network.exactGround(cx + dx, cz + dz);
								low = Math.min(low, y);
								high = Math.max(high, y);
							}
						}
						all.add(new End(road, start, high - low));
					}
				}
			}
			all.sort(java.util.Comparator.comparingInt((End e) -> -e.steep).thenComparing(e -> e.road.x[e.at(0)]));
			return all.subList(0, Math.min(all.size(), number("LS_ENDS", 6)));
		});
		int[] sum = new int[4];
		for (int n = 0; n < ends.size(); n++) {
			End end = ends.get(n);
			Road road = end.road;
			int from = end.at(0), out = end.at(26);
			double yaw = Math.toDegrees(Math.atan2(-(road.x[from] - road.x[out]), road.z[from] - road.z[out]));
			server.runCommand("tp @a " + road.x[out] + " " + (Math.max(road.y[from], road.y[out]) + 8) + " " + road.z[out] + " " + yaw + " 20");
			context.waitTicks(60);
			TestCompat.waitForChunksRender(sp);
			context.takeScreenshot("end_" + n);
			int[] found = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				int jumps = 0, walls = 0, worst = 0, before = Integer.MIN_VALUE;
				for (int i = 0; i < 30; i++) {
					int k = end.at(i);
					if (road.kind[k] != Road.GROUND) {
						continue;
					}
					int x = (int) Math.floor(road.x[k]), z = (int) Math.floor(road.z[k]);
					int y = surface(level, x, z);
					if (before != Integer.MIN_VALUE && Math.abs(y - before) > 1) {
						jumps++;
					}
					before = y;
					int j = end.at(i + 1);
					double dx = road.x[j] - road.x[k], dz = road.z[j] - road.z[k], length = Math.max(0.1, Math.hypot(dx, dz));
					for (int side : new int[] {-6, 6}) {
						int off = Math.abs(surface(level, (int) Math.floor(road.x[k] - dz / length * side), (int) Math.floor(road.z[k] + dx / length * side)) - road.y[k]);
						worst = Math.max(worst, off);
						walls += off > 5 ? 1 : 0;
					}
				}
				return new int[] {jumps, walls, worst};
			});
			log("end %d at %.0f %d %.0f, land differs by %d: %d jumps on the road, %d of 60 places beside it more than 5 off, worst %d", n, road.x[from], road.y[from],
				road.z[from], end.steep, found[0], found[1], found[2]);
			sum[0] += found[0];
			sum[1] += found[1];
			sum[2]++;
		}
		log("%d ends: %d jumps, %d places beside roads more than 5 off", sum[2], sum[0], sum[1]);
	}

	private static int surface(ServerLevel level, int x, int z) {
		int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
		while (y > level.getMinY() && (level.getBlockState(pos.setY(y)).is(net.minecraft.tags.BlockTags.LOGS) || !level.getBlockState(pos).isSolid())) {
			y--;
		}
		return y;
	}

	/** Villages are the nodes of the network: counts how many other villages each one has a road to. */
	private static void nodes(RoadNetwork network, List<Village> villages) {
		int[] count = new int[3];
		for (Village village : villages) {
			List<RoadNetwork.Link> links = network.linksOf(village);
			int roads = (int) links.stream().filter(link -> network.road(link).isPresent()).count();
			count[Math.min(roads, 2)]++;
			if (roads < 2) {
				log("  %d roads at the village at %.0f %.0f, height %d, links: %s", roads, village.x, village.z,
					network.ground((int) village.x, (int) village.z, network.maxY()),
					links.stream().map(link -> "%.0f%s".formatted(link.a().distanceTo(link.b().x, link.b().z), network.road(link).isPresent() ? "" : " failed")).toList());
			}
		}
		log("villages without a road: %d, with one: %d, with two or more: %d", count[0], count[1], count[2]);
	}

	private static void map(RoadNetwork network, List<Road> roads) {
		int size = 2 * RADIUS / STEP;
		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
		java.util.stream.IntStream.range(0, size).parallel().forEach(i -> {
			int h = network.maxY();
			for (int j = 0; j < size; j++) {
				h = network.ground(CENTRE_X + i * STEP - RADIUS, CENTRE_Z + j * STEP - RADIUS, h);
				int sea = network.seaLevel();
				int v = Math.clamp(90 + (h - sea) * 3 / 4, 0, 255);
				img.setRGB(i, j, h < sea - 1 ? 0x2850a0 : v << 16 | Math.min(255, v + 25) << 8 | v);
			}
		});
		BufferedImage big = new BufferedImage(size * 3, size * 3, BufferedImage.TYPE_INT_RGB);
		var g = big.createGraphics();
		g.drawImage(img, 0, 0, size * 3, size * 3, null);
		g.dispose();
		for (Road road : roads) {
			for (int i = 0; i < road.length; i++) {
				dot(big, road.x[i], road.z[i], 1, road.kind[i] == Road.BRIDGE ? 0xffe000 : road.kind[i] == Road.TUNNEL ? 0xff00ff : 0xd03000);
			}
		}
		// The picture is square, so its corners show villages outside the circle too.
		for (Village v : network.villagesWithin(CENTRE_X, CENTRE_Z, RADIUS * 1.5)) {
			dot(big, v.x, v.z, 6, 0xffffff);
		}
		try {
			new File("screenshots").mkdirs();
			ImageIO.write(big, "png", new File("screenshots", "road_map.png"));
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static void dot(BufferedImage img, double x, double z, int r, int color) {
		int px = (int) ((x - CENTRE_X + RADIUS) * 3 / STEP);
		int pz = (int) ((z - CENTRE_Z + RADIUS) * 3 / STEP);
		for (int i = px - r; i <= px + r; i++) {
			for (int j = pz - r; j <= pz + r; j++) {
				if (i >= 0 && j >= 0 && i < img.getWidth() && j < img.getHeight()) {
					img.setRGB(i, j, color);
				}
			}
		}
	}

	private static void log(String format, Object... args) {
		System.out.printf("[Roads] " + format + "%n", args);
	}

	private static String name(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.levelgen.structure.StructureSet set) {
		return String.valueOf(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET).getKey(set));
	}
}
