package net.livingseasons.worldgen.nether;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.runes.RunestoneBlock;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;

/**
 * Our Nether in a new world: every biome lies where the shape of the land expects it, the roof is flat with free space above,
 * every fortress stands in a valley or a lake, and ruins have their runestones. Then takes pictures.
 * LS_SEED picks the seed, LS_VIEW is a pattern for the pictures, LS_FAR how far they see (8 chunks at most, more cannot be kept loaded), LS_CHECK=0 skips the checks,
 * LS_VIEWS is how many pictures each biome gets.
 */
public class NetherTest implements FabricClientGameTest {
	private static final int FAR = Integer.parseInt(System.getenv().getOrDefault("LS_FAR", "8"));
	private static final int VIEWS = Integer.parseInt(System.getenv().getOrDefault("LS_VIEWS", "1"));
	private static final String IN = "execute in minecraft:the_nether run ";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242"), view = System.getenv().getOrDefault("LS_VIEW", ".*");
		context.runOnClient(client -> {
			client.options.renderDistance().set(2);
			WorldSettings.pick(new WorldSettings());
		});
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			var server = sp.getServer();
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule spawn_mobs false", "gamerule advance_time false"}) {
				server.runCommand(command);
			}
			if (!"0".equals(System.getenv("LS_CHECK"))) {
				server.runOnServer(s -> {
					biomes(s);
					fortresses(s);
					land(s);
					ruins(s);
				});
			}
			context.runOnClient(client -> client.gui.hud.toggle());
			for (NetherKind kind : NetherKind.values()) {
				String name = kind.name().toLowerCase();
				if (name.matches(view)) {
					List<double[]> all = server.computeOnServer(s -> sights(land(s.getLevel(Level.NETHER)), biomeAt(s), kind.biome));
					for (int i = 0; i < all.size(); i++) {
						look(context, sp, all.get(i), "nether_" + name + (i == 0 ? "" : "_" + (i + 1)));
					}
				}
			}
			for (String guest : server.computeOnServer(s -> s.getLevel(Level.NETHER).getChunkSource().getGenerator().getBiomeSource().possibleBiomes().stream()
					.map(b -> b.getRegisteredName()).filter(n -> n.startsWith("biomesoplenty:")).sorted().toList())) {
				String name = "guest_" + guest.substring(guest.indexOf(':') + 1);
				if (name.matches(view)) {
					for (double[] at : server.computeOnServer(s -> sights(land(s.getLevel(Level.NETHER)), biomeAt(s), guest))) {
						look(context, sp, at, "nether_" + name);
					}
				}
			}
			if ("ruin".matches(view)) {
				double[] at = server.computeOnServer(s -> {
					NetherLand land = land(s.getLevel(Level.NETHER));
					int[] ruin = ruin(land);
					return seen(land, ruin[0], ruin[1] + 3, ruin[2], 22, 10);
				});
				look(context, sp, at, "nether_ruin");
			}
			for (boolean valley : new boolean[] {true, false}) {
				String name = valley ? "fortress_valley" : "fortress_lake";
				if (name.matches(view)) {
					double[] at = server.computeOnServer(s -> {
						NetherLand land = land(s.getLevel(Level.NETHER));
						return land.forts.near(0, 0, 3000).stream().filter(f -> valley == (land.column(f.x(), f.z()).lake() < 0.5))
								.min(java.util.Comparator.comparingDouble(f -> Math.hypot(f.x(), f.z()))).map(f -> seen(land, f.x(), 72, f.z(), 92, 2)).orElse(null);
					});
					if (at != null) {
						look(context, sp, at, "nether_" + name);
					}
				}
			}
			context.runOnClient(client -> client.gui.hud.toggle());
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		if (!"0".equals(System.getenv("LS_CHECK"))) {
			plain(context, seed);
		}
		System.out.println("[Nether] all passed");
	}

	/** Whoever picks the game's own Nether gets exactly that, also after the world is opened again. */
	private static void plain(ClientGameTestContext context, String seed) {
		context.runOnClient(client -> {
			WorldSettings settings = new WorldSettings();
			settings.nether = WorldSettings.NETHER_GAME;
			WorldSettings.pick(settings);
		});
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			save = sp.getWorldSave();
			sp.getServer().runOnServer(NetherTest::games);
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		try (TestSingleplayerContext sp = save.open()) {
			sp.getServer().runOnServer(NetherTest::games);
		}
		System.out.println("[Nether] the game's own Nether can still be picked");
	}

	private static void games(MinecraftServer server) {
		ServerLevel nether = server.getLevel(Level.NETHER);
		var generator = nether.getChunkSource().getGenerator();
		check(NetherPlacer.land(generator, nether.getSeed()) == null, "our Nether although the game's was picked");
		check(generator.getBiomeSource().possibleBiomes().stream().allMatch(b -> b.getRegisteredName().startsWith("minecraft:")), "our biomes in the game's Nether");
		nether.getChunk(5, 5);
	}

	static NetherLand land(ServerLevel nether) {
		NetherLand land = NetherPlacer.land(nether.getChunkSource().getGenerator(), nether.getSeed());
		check(land != null, "a new world does not have our Nether");
		return land;
	}

	/** The biome map and the rules that decorations go by must agree. */
	private static void biomes(MinecraftServer server) {
		ServerLevel nether = server.getLevel(Level.NETHER);
		NetherLand land = land(nether);
		var source = nether.getChunkSource().getGenerator().getBiomeSource();
		var resolver = source.createUncachedResolver(nether.getChunkSource().randomState());
		boolean guests = source.possibleBiomes().stream().anyMatch(b -> b.getRegisteredName().startsWith("biomesoplenty:"));
		Map<String, Integer> count = new TreeMap<>();
		int wrong = 0, all = 0;
		for (int x = -3000; x < 3000; x += 60) {
			for (int z = -3000; z < 3000; z += 60) {
				String name = resolver.getNoiseBiome(x >> 2, 16, z >> 2).getRegisteredName();
				NetherKind kind = NetherKind.of(land.column(x & ~3, z & ~3), guests);
				if (kind == null ? !name.startsWith("biomesoplenty:") : !name.equals(kind.biome)) {
					wrong++;
				}
				check(!name.contains("visceral"), "the flesh biome must stay out");
				count.merge(name, 1, Integer::sum);
				all++;
			}
		}
		int total = all;
		count.forEach((name, n) -> System.out.printf("[Nether] %.1f%% %s%n", 100.0 * n / total, name));
		check(wrong * 200 < all, wrong + " of " + all + " places have another biome than the decorations expect");
		check(count.size() == source.possibleBiomes().size(), "only " + count.size() + " of " + source.possibleBiomes().size() + " biomes are around");
	}

	/** Fortresses stand exactly where the land made room for them. */
	private static void fortresses(MinecraftServer server) {
		ServerLevel nether = server.getLevel(Level.NETHER);
		NetherLand land = land(nether);
		var source = nether.getChunkSource();
		var fortress = server.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, Identifier.parse("betterfortresses:fortress")));
		int lakes = 0, valleys = 0;
		var spots = land.forts.near(0, 0, 4000);
		var placement = source.getGeneratorState().getPlacementsForStructure(fortress).getFirst();
		int real = 0;
		for (int x = -250; x <= 250; x++) {
			for (int z = -250; z <= 250; z++) {
				if (placement.isStructureChunk(source.getGeneratorState(), x, z)) {
					int bx = x * 16 + 8, bz = z * 16 + 8;
					real++;
					check(spots.stream().anyMatch(f -> f.x() == bx && f.z() == bz), "no place was made for the fortress at " + bx + " " + bz);
					check(land.column(bx, bz).fort() == 1, "a fortress at the edge of its place");
				}
			}
		}
		for (var f : spots) {
			NetherLand.Column c = land.column(f.x(), f.z());
			NetherKind kind = NetherKind.of(c, false);
			check(kind == NetherKind.MOLTEN_SEA || kind == NetherKind.SOUL_SAND_VALLEY, "a fortress in " + kind);
			if (kind == NetherKind.MOLTEN_SEA) {
				lakes++;
			} else {
				valleys++;
			}
		}
		System.out.printf("[Nether] %d fortresses within 4000 blocks: %d in lava lakes, %d in soul sand valleys%n", real, lakes, valleys);
		check(real > 20 && lakes > 5 && valleys > 5, "too few fortresses");
		long start = System.nanoTime();
		var found = source.getGenerator().findNearestMapStructure(nether, HolderSet.direct(fortress), BlockPos.ZERO, 50, false);
		check(found != null, "/locate finds no fortress");
		System.out.printf("[Nether] /locate finds one at %s in %d ms%n", found.getFirst().toShortString(), (System.nanoTime() - start) / 1_000_000);
	}

	/** Makes a few chunks: how long that takes, whether the shape is as announced, and the roof. */
	private static void land(MinecraftServer server) {
		ServerLevel nether = server.getLevel(Level.NETHER);
		NetherLand land = land(nether);
		long start = System.nanoTime();
		int chunks = 0, wrong = 0, all = 0;
		for (int cx = 40; cx < 52; cx++) {
			for (int cz = 40; cz < 52; cz++) {
				var chunk = nether.getChunk(cx, cz);
				chunks++;
				for (int x = 1; x < 16; x += 5) {
					for (int z = 1; z < 16; z += 5) {
						int bx = cx * 16 + x, bz = cz * 16 + z;
						BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
						check(chunk.getBlockState(p.set(bx, 127, bz)).is(Blocks.BEDROCK) && chunk.getBlockState(p.set(bx, 0, bz)).is(Blocks.BEDROCK), "no bedrock at " + bx + " " + bz);
						for (int y = 128; y < 256; y++) {
							check(chunk.getBlockState(p.set(bx, y, bz)).isAir(), "something on the roof at " + p);
						}
						for (int y = 36; y < 118; y += 3) {
							boolean rock = !chunk.getBlockState(p.set(bx, y, bz)).isAir();
							wrong += rock != land.solid(bx, y, bz) ? 1 : 0;
							all++;
						}
					}
				}
			}
		}
		System.out.printf("[Nether] %d chunks took %.1f ms each; %.1f%% of blocks differ from the plan (plants, caves, buildings)%n", chunks, (System.nanoTime() - start) / 1e6 / chunks, 100.0 * wrong / all);
		check(wrong * 6 < all, "the land is not the planned one");
	}

	private static int[] ruin(NetherLand land) {
		int[] best = null;
		for (int sx = -3; sx < 3; sx++) {
			for (int sz = -3; sz < 3; sz++) {
				int[] at = NetherRuins.find(land, sx, sz);
				if (at != null && !NetherKind.of(land.column(at[0], at[2]), false).biome.endsWith("forest") && (best == null || Math.hypot(at[0], at[2]) < Math.hypot(best[0], best[2]))) {
					best = at;
				}
			}
		}
		check(best != null, "no ruins at all");
		return best;
	}

	private static void ruins(MinecraftServer server) {
		ServerLevel nether = server.getLevel(Level.NETHER);
		NetherLand land = land(nether);
		int found = 0, all = 0;
		for (int sx = -8; sx < 8; sx++) {
			for (int sz = -8; sz < 8; sz++) {
				all++;
				found += NetherRuins.find(land, sx, sz) != null ? 1 : 0;
			}
		}
		int[] at = ruin(land);
		boolean stone = nether.getBlockState(new BlockPos(at[0], at[1] + 2, at[2])).getBlock() instanceof RunestoneBlock;
		System.out.printf("[Nether] ruins in %d of %d squares, the first at %d %d %d%n", found, all, at[0], at[1], at[2]);
		check(stone, "no runestone in the ruin, but " + nether.getBlockState(new BlockPos(at[0], at[1] + 2, at[2])));
		check(nether.getBlockEntity(new BlockPos(at[0], at[1] + 2, at[2])) != null, "the runestone keeps no data");
	}

	/** Free blocks in one direction, at most 110. */
	private static int open(NetherLand land, double x, double y, double z, double yaw, double pitch) {
		double dx = -Math.sin(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch)), dy = -Math.sin(Math.toRadians(pitch)), dz = Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
		int t = 0;
		while (t < 110 && !land.solid((int) Math.floor(x + dx * t), (int) (y + dy * t), (int) Math.floor(z + dz * t))) {
			t++;
		}
		return t;
	}

	private static BiFunction<Integer, Integer, String> biomeAt(MinecraftServer server) {
		var source = server.getLevel(Level.NETHER).getChunkSource();
		var resolver = source.getGenerator().getBiomeSource().createUncachedResolver(source.randomState());
		return (x, z) -> resolver.getNoiseBiome(x >> 2, 16, z >> 2).getRegisteredName();
	}

	/** Where most of one biome can be seen, the best first: x, y, z, yaw, pitch. */
	private static List<double[]> sights(NetherLand land, BiFunction<Integer, Integer, String> biomes, String biome) {
		List<double[]> all = new ArrayList<>();
		int tried = 0;
		for (int r = 0; r < 2400 && tried < 90; r += 40) {
			for (int a = 0; a < Math.max(1, r / 8) && tried < 90; a++) {
				double angle = a * Math.PI * 2 / Math.max(1, r / 8);
				int x = (int) (Math.cos(angle) * r), z = (int) (Math.sin(angle) * r);
				NetherLand.Column c = land.column(x, z);
				if (!biomes.apply(x, z).equals(biome) || c.fort() > 0) {
					continue;
				}
				int ground = Math.max(land.ground(x, z, 20), NetherLand.LAVA);
				if (land.solid(x, ground + 13, z) || land.solid(x, ground + 17, z)) {
					continue;
				}
				tried++;
				double[] best = null;
				double most = 0;
				for (int yaw = 0; yaw < 360; yaw += 30) {
					double score = 0;
					for (int side = -30; side <= 30; side += 15) {
						int far = open(land, x, ground + 13, z, yaw + side, 6);
						for (int t = 10; t < far; t += 10) {
							double rad = Math.toRadians(yaw + side);
							score += biomes.apply((int) (x - Math.sin(rad) * t), (int) (z + Math.cos(rad) * t)).equals(biome) ? 1 : 0.1;
						}
					}
					if (score > most) {
						most = score;
						best = new double[] {x, ground + 13, z, yaw, 10, score};
					}
				}
				if (best != null) {
					all.add(best);
				}
			}
		}
		all.sort((a, b) -> Double.compare(b[5], a[5]));
		List<double[]> apart = new ArrayList<>();
		for (double[] at : all) {
			if (apart.size() < VIEWS && apart.stream().allMatch(o -> Math.hypot(o[0] - at[0], o[2] - at[2]) > 100)) {
				apart.add(at);
			}
		}
		return apart;
	}

	/** The best side to look at one spot from. */
	private static double[] seen(NetherLand land, int x, int y, int z, int away, int up) {
		double[] best = null;
		int most = -1;
		for (int a = 0; a < 360; a += 10) {
			double cx = x + Math.cos(Math.toRadians(a)) * away, cz = z + Math.sin(Math.toRadians(a)) * away;
			double yaw = Math.toDegrees(Math.atan2(-(x - cx), z - cz)), pitch = Math.toDegrees(Math.atan2(up, away));
			int far = open(land, cx, y + up, cz, yaw, pitch);
			if (far > most) {
				most = far;
				best = new double[] {cx, y + up, cz, yaw, pitch};
			}
		}
		return best;
	}

	static void look(ClientGameTestContext context, TestSingleplayerContext sp, double[] at, String name) {
		var server = sp.getServer();
		int cx = (int) Math.floor(at[0]) >> 4, cz = (int) Math.floor(at[2]) >> 4;
		far(context, 2);
		server.runCommand(IN + "forceload remove all");
		server.runCommand(IN + "forceload add " + (cx - FAR << 4) + " " + (cz - FAR << 4) + " " + (cx + FAR - 1 << 4) + " " + (cz + FAR - 1 << 4));
		server.runCommand(String.format(java.util.Locale.ROOT, IN + "tp @a %.2f %.2f %.2f %.1f %.1f", at[0], at[1], at[2], at[3], at[4]));
		TestCompat.waitFor(context, server, s -> {
			for (int i = -FAR; i < FAR; i++) {
				for (int j = -FAR; j < FAR; j++) {
					if (!s.getLevel(Level.NETHER).getChunkSource().hasChunk(cx + i, cz + j)) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 300);
		far(context, FAR);
		context.waitTicks(60);
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1600, 900));
		System.out.printf("[Nether] %s seen from %.0f %.0f %.0f%n", name, at[0], at[1], at[2]);
	}

	private static void far(ClientGameTestContext context, int chunks) {
		context.runOnClient(client -> {
			client.options.renderDistance().set(chunks);
			client.options.broadcastOptions();
		});
	}

	static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError("[Nether] " + message);
		}
	}
}
