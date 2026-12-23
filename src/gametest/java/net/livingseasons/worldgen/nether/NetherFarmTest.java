package net.livingseasons.worldgen.nether;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;

/**
 * The classic farms of the Nether in our land: wither skeletons and blazes on nether bricks in a fortress, one in a soul sand
 * valley and one in a lava lake, and zombified piglins on platforms above the roof, over every biome of ours.
 */
public class NetherFarmTest implements FabricClientGameTest {
	private static final String IN = "execute in minecraft:the_nether run ";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		context.runOnClient(client -> {
			client.options.renderDistance().set(2);
			WorldSettings.pick(new WorldSettings());
		});
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			TestServerContext server = sp.getServer();
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode creative @a", "gamerule spawn_mobs false", "difficulty normal", "gamerule advance_time false"}) {
				server.runCommand(command);
			}
			context.runOnClient(client -> client.options.renderDistance().set(8));
			for (boolean valley : new boolean[] {true, false}) {
				String where = valley ? "soul sand valley" : "lava lake";
				Map<String, Integer> got = fortress(context, server, valley);
				System.out.println("[NetherFarm] fortress in a " + where + ": " + got);
				NetherTest.check(got.getOrDefault("wither_skeleton", 0) >= 10, "too few wither skeletons in a " + where);
				NetherTest.check(got.getOrDefault("blaze", 0) >= 5, "too few blazes in a " + where);
			}
			for (NetherKind kind : NetherKind.values()) {
				Map<String, Integer> got = roof(context, server, kind);
				System.out.println("[NetherFarm] roof above " + kind.name().toLowerCase() + ": " + got);
				boolean game = kind.biome.startsWith("minecraft:") && kind != NetherKind.NETHER_WASTES && kind != NetherKind.CRIMSON_FOREST;
				// The game itself has no zombified piglins in valleys, warped forests and deltas.
				NetherTest.check(game || got.getOrDefault("zombified_piglin", 0) >= 5, "too few piglins above " + kind);
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		System.out.println("[NetherFarm] all passed");
	}

	private static Map<String, Integer> fortress(ClientGameTestContext context, TestServerContext server, boolean valley) {
		int[] box = server.computeOnServer(s -> {
			ServerLevel nether = s.getLevel(Level.NETHER);
			NetherLand land = NetherTest.land(nether);
			var f = land.forts.near(0, 0, 3000).stream().filter(o -> valley == (land.column(o.x(), o.z()).lake() < 0.5))
					.min(Comparator.comparingDouble(o -> Math.hypot(o.x(), o.z()))).orElseThrow();
			var structure = s.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, Identifier.parse("betterfortresses:fortress"))).value();
			var start = nether.getChunk(f.x() >> 4, f.z() >> 4).getStartForStructure(structure);
			NetherTest.check(start != null && !start.getPieces().isEmpty(), "no fortress at " + f);
			var b = start.getBoundingBox();
			System.out.println("[NetherFarm] the fortress is " + b);
			return new int[] {f.x(), f.z(), b.minY(), b.maxY()};
		});
		int x = box[0], z = box[1], y = Math.min(box[3] - 10, 88);
		load(context, server, x, z, y + 1, x + 44);
		// Three floors of nether bricks where fortress and rock stood, as players build them.
		server.runCommand(IN + "fill " + (x - 20) + " " + (y - 1) + " " + (z - 20) + " " + (x + 20) + " " + (y + 9) + " " + (z + 20) + " air");
		for (int floor = 0; floor < 3; floor++) {
			server.runCommand(IN + "fill " + (x - 20) + " " + (y - 1 + floor * 4) + " " + (z - 20) + " " + (x + 20) + " " + (y - 1 + floor * 4) + " " + (z + 20) + " nether_bricks");
		}
		NetherTest.check(server.computeOnServer(s -> s.getLevel(Level.NETHER).getBlockState(new BlockPos(x, y - 1, z)).is(Blocks.NETHER_BRICKS)), "the farm was not built");
		return count(context, server, new AABB(x - 21, y - 1, z - 21, x + 21, y + 11, z + 21), 8);
	}

	/** Three magma floors so high that nothing can spawn in the land below. */
	private static Map<String, Integer> roof(ClientGameTestContext context, TestServerContext server, NetherKind kind) {
		int[] at = server.computeOnServer(s -> {
			NetherLand land = NetherTest.land(s.getLevel(Level.NETHER));
			for (int r = 0; r < 6000; r += 48) {
				for (int a = 0; a < 16; a++) {
					int x = (int) (Math.cos(a * Math.PI / 8) * r), z = (int) (Math.sin(a * Math.PI / 8) * r);
					boolean same = true;
					for (int i = -16; i <= 16 && same; i += 8) {
						for (int j = -16; j <= 16 && same; j += 8) {
							same = NetherKind.of(land.column(x + i & ~3, z + j & ~3), false) == kind;
						}
					}
					if (same) {
						return new int[] {x, z};
					}
				}
			}
			return null;
		});
		NetherTest.check(at != null, "no wide " + kind);
		int x = at[0], z = at[1];
		load(context, server, x, z, 251, x);
		for (int floor = 0; floor < 3; floor++) {
			server.runCommand(IN + "fill " + (x - 16) + " " + (211 + floor * 4) + " " + (z - 16) + " " + (x + 16) + " " + (211 + floor * 4) + " " + (z + 16) + " magma_block");
		}
		return count(context, server, new AABB(x - 17, 211, z - 17, x + 17, 225, z + 17), 4);
	}

	private static void load(ClientGameTestContext context, TestServerContext server, int x, int z, int y, int stand) {
		server.runCommand(IN + "forceload remove all");
		server.runCommand(IN + "forceload add " + (x - 32) + " " + (z - 32) + " " + (x + 48) + " " + (z + 32));
		server.runCommand(IN + "tp @a " + stand + ".5 " + y + " " + z + ".5");
		TestCompat.waitFor(context, server, s -> {
			for (int i = -32; i <= 48; i += 16) {
				for (int j = -32; j <= 32; j += 16) {
					if (!s.getLevel(Level.NETHER).getChunkSource().hasChunk(x + i >> 4, z + j >> 4)) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 120);
		server.runCommand(IN + "fill " + (stand - 1) + " " + (y - 1) + " " + (z - 1) + " " + (stand + 1) + " " + (y + 2) + " " + (z + 1) + " glass hollow");
		server.runCommand(IN + "tp @a " + stand + ".5 " + y + " " + z + ".5");
	}

	/** What spawns in a box, taken away every five seconds like in a farm. */
	private static Map<String, Integer> count(ClientGameTestContext context, TestServerContext server, AABB box, int rounds) {
		server.runCommand("gamerule spawn_mobs true");
		server.runCommand("gamerule spawn_monsters false");
		server.runCommand("gamerule spawn_monsters true");
		Map<String, Integer> all = new TreeMap<>();
		for (int round = 0; round < rounds; round++) {
			server.runCommand("tick sprint 100");
			TestCompat.waitFor(context, server, s -> !s.tickRateManager().isSprinting(), 20 * 60);
			server.computeOnServer(s -> {
				for (Mob mob : s.getLevel(Level.NETHER).getEntitiesOfClass(Mob.class, new AABB(box.getCenter(), box.getCenter()).inflate(200), m -> true)) {
					if (box.contains(mob.position())) {
						all.merge(mob.typeHolder().getRegisteredName().replace("minecraft:", ""), 1, Integer::sum);
					}
					mob.discard();
				}
				return 0;
			});
		}
		server.runCommand("gamerule spawn_mobs false");
		return all;
	}
}
