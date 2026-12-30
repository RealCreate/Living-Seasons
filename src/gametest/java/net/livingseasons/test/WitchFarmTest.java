package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.Fights;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/** A witch farm at a real witch hut. The same hut is run twice: with the world's spawn point beside it, and far away. */
public class WitchFarmTest implements FabricClientGameTest {
	private static final int ROUNDS = 8, TICKS = 3000;
	/** Everything the game itself lets a witch drop. */
	private static final Set<String> USUAL = Set.of("glowstone_dust", "sugar", "redstone", "gunpowder", "stick", "spider_eye", "glass_bottle", "potion");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		// Only the hut's own surroundings, or most of the time goes to land that does not matter.
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(5);
			mc.options.simulationDistance().set(5);
		});
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
				"time set noon", "weather clear", "difficulty normal", "gamemode survival @p", "effect give @p resistance infinite 9 true",
				"effect give @p saturation infinite 9 true"}) {
				server.runCommand(c);
			}
			BoundingBox hut = hut(context, server);
			build(context, server, hut);
			server.runCommand("gamerule spawn_mobs true");
			server.runCommand("gamerule spawn_monsters false");
			server.runCommand("gamerule spawn_monsters true");
			server.runCommand("setworldspawn " + (hut.minX() + 60) + " 100 " + hut.minZ());
			int home = farm(context, server, hut, 0);
			server.runCommand("setworldspawn 0 100 0");
			int far = farm(context, server, hut, 20);
			log("witches in " + ROUNDS * TICKS + " spawning ticks: " + home + " at home, " + far + " at XX");
			check(home >= 10 && far >= home * 0.6 && far <= home * 1.7, "Witches must come as often far out");
		}
	}

	private static BoundingBox hut(ClientGameTestContext context, TestServerContext server) {
		BlockPos at = server.computeOnServer(s -> {
			var level = s.overworld();
			var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE,
				Identifier.fromNamespaceAndPath("betterwitchhuts", "witch_hut")));
			var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(structure), new BlockPos(42000, 64, 0), 60, false);
			check(found != null, "No witch hut found");
			return found.getFirst();
		});
		server.runCommand("tp @p " + at.getX() + " 200 " + at.getZ());
		server.runCommand("forceload add " + (at.getX() - 32) + " " + (at.getZ() - 32) + " " + (at.getX() + 32) + " " + (at.getZ() + 32));
		context.waitTicks(100);
		BoundingBox box = on(server, p -> {
			var level = p.level();
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					for (var start : net.livingseasons.compat.Compat.structuresAt(level.structureManager(), new net.minecraft.world.level.ChunkPos((at.getX() >> 4) + x, (at.getZ() >> 4) + z))) {
						if (level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure()).getPath().equals("witch_hut")) {
							return start.getPieces().getFirst().getBoundingBox();
						}
					}
				}
			}
			return null;
		});
		check(box != null, "The hut near " + at + " did not generate");
		log("hut " + box);
		return box;
	}

	/** Dark floors three blocks apart all through the hut, and high above it the place where the player waits. */
	private static void build(ClientGameTestContext context, TestServerContext server, BoundingBox b) {
		server.runCommand("fill " + (b.minX() - 2) + " " + (b.minY() - 1) + " " + (b.minZ() - 2) + " " + (b.maxX() + 2) + " " + (b.maxY() + 2) + " " + (b.maxZ() + 2) + " stone");
		for (int y = b.minY(); y + 2 <= b.maxY() + 1; y += 3) {
			server.runCommand("fill " + b.minX() + " " + y + " " + b.minZ() + " " + b.maxX() + " " + (y + 1) + " " + b.maxZ() + " air");
		}
		int x = b.minX() - 24, y = stand(b), z = b.minZ();
		server.runCommand("tp @p " + x + ".5 " + (y + 1) + " " + z + ".5 0 0");
		context.waitTicks(5);
		server.runCommand("fill " + (x - 6) + " " + (y - 1) + " " + (z - 6) + " " + (x + 6) + " " + (y - 1) + " " + (z + 8) + " glowstone");
		server.runCommand("fill " + (x - 1) + " " + y + " " + (z + 2) + " " + (x + 1) + " " + (y + 26) + " " + (z + 4) + " stone");
		server.runCommand("fill " + x + " " + y + " " + (z + 3) + " " + x + " " + (y + 26) + " " + (z + 3) + " air");
		server.runCommand("setblock " + x + " " + y + " " + (z + 2) + " air");
		server.runCommand("tp @p " + x + ".5 " + y + " " + z + ".5 0 0");
		context.waitTicks(20);
	}

	private static int stand(BoundingBox b) {
		return b.maxY() + 45;
	}

	private static int farm(ClientGameTestContext context, TestServerContext server, BoundingBox b, int danger) {
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(25);
		server.runCommand("kill @e[type=item]");
		on(server, p -> {
			net.livingseasons.dragon.StrongerWorldTest.setWins(p, Integer.parseInt(System.getenv().getOrDefault("LS_WINS", "0")));
			return 0;
		});
		int x = b.minX() - 24, y = stand(b), z = b.minZ(), witches = 0;
		check(on(server, p -> Danger.level(p.level(), p.blockPosition())) == danger, "The hut must be at danger " + danger);
		for (int round = 0; round < ROUNDS; round++) {
			// The game's own spawning, for as many ticks as the hut would need hours for in real time.
			witches += on(server, p -> {
				int n = 0;
				for (int tick = 0; tick < TICKS; tick++) {
					for (int cx = b.minX() >> 4; cx <= b.maxX() >> 4; cx++) {
						for (int cz = b.minZ() >> 4; cz <= b.maxZ() >> 4; cz++) {
							net.minecraft.world.level.NaturalSpawner.spawnCategoryForChunk(net.minecraft.world.entity.MobCategory.MONSTER, p.level(),
								p.level().getChunk(cx, cz), (type, world, pos, chunk) -> true, (mob, chunk) -> {
								});
						}
					}
					if (tick % 100 == 99) {
						for (Mob mob : p.level().getEntitiesOfClass(Mob.class, new AABB(p.blockPosition()).inflate(130), m -> m instanceof Enemy && m.getY() < y)) {
							if (name(mob).equals("witch") && b.isInside(mob.blockPosition())) {
								mob.teleportTo(x + 0.5, y + 22.5, z + 3.5);
								n++;
							} else {
								mob.discard();
							}
						}
					}
				}
				return n;
			});
			context.waitTicks(45);
			on(server, p -> {
				for (Mob mob : p.level().getEntitiesOfClass(Mob.class, new AABB(x, y, z + 3, x + 1, y + 3, z + 4), m -> m instanceof Enemy && m.isAlive())) {
					check(mob.getHealth() < 10, "The fall must hurt a witch badly, not leave " + mob.getHealth());
					mob.damageCooldownTime = 0;
					mob.hurtServer(p.level(), p.damageSources().playerAttack(p), 11);
					check(!mob.isAlive(), "One blow must kill a witch that fell, " + mob.getHealth() + " left");
					check(Fights.rewardLevel(mob) == -1, "No fight in a witch farm");
				}
				return 0;
			});
		}
		context.waitTicks(3);
		Map<String, Integer> drops = on(server, p -> {
			Map<String, Integer> out = new TreeMap<>();
			for (ItemEntity e : p.level().getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(8))) {
				out.merge(e.getItem().typeHolder().getRegisteredName().substring(10), e.getItem().getCount(), Integer::sum);
			}
			return out;
		});
		int items = drops.values().stream().mapToInt(i -> i).sum();
		log(String.format("danger %d: %d witches, %.1f items each, %s", danger, witches, items / (double) Math.max(1, witches), drops));
		check(USUAL.containsAll(drops.keySet()), "Only a witch's usual drops: " + drops);
		return witches;
	}

	private static String name(Mob mob) {
		return mob.typeHolder().getRegisteredName().substring(10);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[WitchFarmTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
