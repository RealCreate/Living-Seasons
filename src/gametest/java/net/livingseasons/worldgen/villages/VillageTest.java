package net.livingseasons.worldgen.villages;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.villages.VillageLayout.Size;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Finds our own villages in a new world, counts what is in them and takes pictures: LS_ONLY=VillageTest, LS_HOUSE a pattern for the
 * styles to visit, LS_VISITS how many of each, LS_SIZE farmstead, hamlet, village, town or city.
 */
public class VillageTest implements FabricClientGameTest {
	private record Found(String style, BlockPos centre, List<StructurePiece> pieces) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String wanted = System.getenv().getOrDefault("LS_HOUSE", "plains|sakura");
		int visits = Integer.parseInt(System.getenv().getOrDefault("LS_VISITS", "1"));
		String size = System.getenv("LS_SIZE");
		VillageStructure.onlySize = size == null ? null : Size.valueOf(size.toUpperCase(Locale.ROOT));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			for (String command : List.of("gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false", "gamerule advance_weather false",
				"gamerule spawn_monsters false", "time set " + System.getenv().getOrDefault("LS_TIME", "2500"), "weather clear", "season set " + System.getenv().getOrDefault("LS_SEASON", "summer 3"),
				"effect give @a night_vision infinite 0 true")) {
				server.runCommand(command);
			}
			context.runOnClient(client -> {
				client.gui.hud.toggle();
				client.options.renderDistance().set(3);
				client.options.broadcastOptions();
			});
			List<Found> found = server.computeOnServer(s -> find(s.overworld(), wanted, visits));
			for (Found village : found) {
				visit(context, sp, village);
			}
		} finally {
			VillageStructure.onlySize = null;
		}
	}

	private static List<Found> find(ServerLevel level, String wanted, int visits) {
		var source = level.getChunkSource();
		var set = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).getValueOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, LivingSeasons.id("villages")));
		var placement = (RandomSpreadStructurePlacement) set.placement();
		Structure structure = set.structures().getFirst().structure().value();
		List<Found> found = new ArrayList<>();
		Map<String, Integer> styles = new TreeMap<>(), sizes = new TreeMap<>();
		Map<Long, Integer> rooms = new TreeMap<>();
		int cells = 0, villages = 0;
		long points = 0, plans = 0;
		int planned = 0, slowest = 0;
		for (int ring = 0; ring < 26 && (ring < 5 || found.size() < visits * wanted.split("\\|").length); ring++) {
			for (int cx = -ring; cx <= ring; cx++) {
				for (int cz = -ring; cz <= ring; cz++) {
					if (Math.max(Math.abs(cx), Math.abs(cz)) != ring) {
						continue;
					}
					cells++;
					ChunkPos chunk = placement.getPotentialStructureChunk(level.getSeed(), cx * placement.spacing(), cz * placement.spacing());
					long start = System.nanoTime();
					var stub = structure.findValidGenerationPoint(Compat.structureContext(level, source.getGenerator(), source.getGeneratorState(), structure, chunk));
					points += System.nanoTime() - start;
					if (stub.isEmpty()) {
						continue;
					}
					villages++;
					String style = VillageStyles.nameFor(Compat.biomeLookup(source.getGenerator(), source.randomState()).at(stub.get().position().getX() >> 2, stub.get().position().getY() >> 2, stub.get().position().getZ() >> 2));
					styles.merge(style, 1, Integer::sum);
					boolean visit = style.matches("(" + wanted + ")\\+?") && found.stream().filter(f -> f.style.equals(style)).count() < visits;
					if (visit || ring < 9) {
						start = System.nanoTime();
						List<StructurePiece> pieces = stub.get().getPiecesBuilder().build().pieces();
						int took = (int) ((System.nanoTime() - start) / 1000000);
						plans += took;
						slowest = Math.max(slowest, took);
						planned++;
						long houses = pieces.stream().filter(p -> p instanceof VillagePieces.House h && List.of("SMALL", "HOME", "LARGE", "HALL").contains(h.kind())).count();
						rooms.merge(houses, 1, Integer::sum);
						if (houses < 5) {
							System.out.printf("[Village] only %d houses: %s at %s%n", houses, style, stub.get().position().toShortString());
						}
						sizes.merge(pieces.size() / 10 * 10 + " parts", 1, Integer::sum);
						if (visit) {
							found.add(new Found(style, stub.get().position(), pieces));
						}
					}
				}
			}
		}
		System.out.printf("[Village] %d of %d places have a village, %.1f ms to look, %.1f ms to plan (at most %d), %s, %s%n", villages, cells, points / 1e6 / cells, (double) plans / Math.max(1, planned), slowest, styles, sizes);
		System.out.println("[Village] places by number of houses: " + rooms);
		return found;
	}

	private static void visit(ClientGameTestContext context, TestSingleplayerContext sp, Found village) {
		TestServerContext server = sp.getServer();
		int cx = village.centre.getX(), cz = village.centre.getZ(), y = village.centre.getY();
		server.runCommand("tp @a " + cx + " 250 " + cz);
		context.waitTicks(5);
		server.runCommand(String.format("forceload add %d %d %d %d", cx - 120, cz - 120, cx + 120, cz + 120));
		TestCompat.waitFor(context, server, s -> {
			for (int x = cx - 120 >> 4; x <= cx + 120 >> 4; x++) {
				for (int z = cz - 120 >> 4; z <= cz + 120 >> 4; z++) {
					if (s.overworld().getChunkSource().getChunkNow(x, z) == null) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 240);
		System.out.println("[Village] " + server.computeOnServer(s -> count(s.overworld(), village)));
		server.runOnServer(s -> changed(s.overworld(), village));
		context.runOnClient(client -> {
			client.options.renderDistance().set(10);
			client.options.broadcastOptions();
		});
		context.waitTicks(100);
		String name = village.style.replace("+", "_plenty") + "_" + cx + "_" + cz;
		shot(context, sp, name + "_air", cx - 62, y + 52, cz - 62, cx, y, cz);
		shot(context, sp, name + "_other", cx + 50, y + 30, cz + 50, cx, y, cz);
		shot(context, sp, name + "_square", cx - 13, y + 8, cz + 13, cx + 2, y + 2, cz - 2);
		VillagePieces.Heart heart = (VillagePieces.Heart) village.pieces.getFirst();
		int[] end = {cx + 40, cz};
		heart.eachEnd((x, z, out) -> {
			end[0] = x;
			end[1] = z;
		});
		int ey = server.computeOnServer(s -> s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, end[0], end[1]));
		shot(context, sp, name + "_street", end[0], ey + 3, end[1], cx, y + 3, cz);
		System.out.println("[Village] later " + server.computeOnServer(s -> count(s.overworld(), village)));
		server.runCommand(String.format("forceload remove %d %d %d %d", cx - 120, cz - 120, cx + 120, cz + 120));
		context.runOnClient(client -> {
			client.options.renderDistance().set(3);
			client.options.broadcastOptions();
		});
	}

	/** Compares every building with its plan, to find what else was put into it, and looks into its barrels and pots. */
	private static void changed(ServerLevel level, Found village) {
		Map<String, Integer> found = new TreeMap<>();
		Map<String, String> where = new TreeMap<>();
		Map<String, Integer> loot = new TreeMap<>();
		for (StructurePiece piece : village.pieces) {
			if (piece instanceof VillagePieces.House house) {
				house.expected((pos, state) -> {
					BlockState there = level.getBlockState(pos);
					if (there.getBlock() != state.getBlock() && !(there.isAir() && state.isAir())) {
						String key = house.kind() + ": " + id(state) + " became " + id(there);
						found.merge(key, 1, Integer::sum);
						where.putIfAbsent(key, pos.toShortString());
					}
					if (there.is(net.minecraft.world.level.block.Blocks.BARREL) || there.is(net.minecraft.world.level.block.Blocks.DECORATED_POT)) {
						var table = level.getBlockEntity(pos) instanceof net.minecraft.world.RandomizableContainer c ? c.getLootTable() : null;
						loot.merge(id(there) + " " + (table == null ? "without loot" : table.identifier().getPath()), 1, Integer::sum);
					}
				});
			}
		}
		System.out.println("[Changed] " + village.style + " at " + village.centre.toShortString() + ", loot " + loot);
		found.forEach((what, n) -> System.out.println("[Changed]   " + n + "x " + what + " at " + where.get(what)));
	}

	private static String id(BlockState state) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}

	private static String count(ServerLevel level, Found village) {
		int beds = 0, chests = 0, wet = 0, water = 0;
		Map<String, Integer> buildings = new TreeMap<>(), entities = new TreeMap<>();
		AABB all = new AABB(village.centre).inflate(110, 60, 110);
		Set<BlockPos> seen = new HashSet<>();
		for (StructurePiece piece : village.pieces) {
			if (piece instanceof VillagePieces.House house) {
				buildings.merge(house.kind(), 1, Integer::sum);
				var box = piece.getBoundingBox();
				for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
					BlockState state = level.getBlockState(pos);
					if (state.is(BlockTags.BEDS) && state.getValue(BedBlock.PART) == BedPart.HEAD && seen.add(pos.immutable())) {
						beds++;
					}
					chests += state.is(net.minecraft.world.level.block.Blocks.CHEST) ? 1 : 0;
				}
			}
		}
		for (Entity entity : level.getEntities((Entity) null, all, e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
			entities.merge(entity.typeHolder().unwrapKey().map(key -> key.identifier().getPath()).orElse("?"), 1, Integer::sum);
		}
		long homes = level.getPoiManager().getCountInRange(type -> type.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME), village.centre, 110, net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY);
		long jobs = level.getPoiManager().getCountInRange(type -> type.is(net.minecraft.tags.PoiTypeTags.ACQUIRABLE_JOB_SITE), village.centre, 110, net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY);
		return village.style + " at " + village.centre.toShortString() + ": " + beds + " beds (" + homes + " known), " + jobs + " workplaces, " + level.getPoiManager().getCountInRange(type -> type.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.MEETING), village.centre, 30, net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY) + " bells, " + chests + " chests, " + buildings + ", " + entities;
	}

	private static void shot(ClientGameTestContext context, TestSingleplayerContext sp, String name, double x, double y, double z, double atX, double atY, double atZ) {
		double yaw = Math.toDegrees(Math.atan2(-(atX - x), atZ - z));
		double pitch = Math.toDegrees(Math.atan2(y + 1.6 - atY, Math.hypot(atX - x, atZ - z)));
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.2f %.2f", x, y, z, yaw, pitch));
		context.waitTicks(70);
		context.takeScreenshot(TestScreenshotOptions.of("village_" + name).withSize(1600, 900));
	}
}
