package net.livingseasons.test;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.yungs.Yungs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.loot.LootTable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Every structure from YUNG's mods appears in a new world with our terrain, whole and with loot, and none of them in a
 * world that was made before they were added. LS_SEED picks the seed, LS_YUNGS the structures (part of their names).
 */
public class YungsStructuresTest implements FabricClientGameTest {
	/** Blocks that only mean something while a structure is being placed. */
	private static final List<Block> MARKERS = List.of(Blocks.JIGSAW, Blocks.STRUCTURE_BLOCK, Blocks.STRUCTURE_VOID, Blocks.BARRIER);

	private record Found(String id, ResourceKey<Level> dimension, BlockPos at, BoundingBox box, List<BoundingBox> pieces) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242"), only = System.getenv().getOrDefault("LS_YUNGS", "");
		context.runOnClient(client -> {
			client.options.renderDistance().set(2);
			WorldSettings.pick(new WorldSettings());
		});
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			var server = sp.getServer();
			server.computeOnServer(YungsStructuresTest::savedSetting);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
					"gamerule spawn_mobs false", "time set 5000", "effect give @a night_vision infinite 0 true"}) {
				server.runCommand(command);
			}
			List<String> ids = server.computeOnServer(s -> s.registryAccess().lookupOrThrow(Registries.STRUCTURE).keySet().stream()
					.filter(id -> Yungs.ALL.contains(id.getNamespace())).map(Identifier::toString).sorted().toList());
			check(!ids.isEmpty(), "no structures at all");
			for (String id : ids) {
				if (Arrays.stream(only.split(",")).noneMatch(id::contains)) {
					continue;
				}
				Found found = server.computeOnServer(s -> find(s, id));
				if (found == null) {
					// The original leaves the first out as well, and mushroom fields are rare.
					check(id.equals("betterdungeons:small_nether_dungeon") || id.equals("bettermineshafts:mineshaft_mushroom"), "no " + id + " found");
					System.out.println("[Yungs] " + id + " is not around");
					continue;
				}
				BoundingBox box = found.box;
				String in = "execute in " + found.dimension.identifier() + " run ";
				server.runCommand(in + "tp @a " + box.minX() + " " + (box.maxY() + 40) + " " + box.minZ());
				int x0 = box.minX() >> 4, x1 = box.maxX() >> 4, z0 = box.minZ() >> 4, z1 = box.maxZ() >> 4;
				// At most 256 chunks for one command.
				for (int x = x0; x <= x1; x += 16) {
					for (int z = z0; z <= z1; z += 16) {
						server.runCommand(in + "forceload add " + (x << 4) + " " + (z << 4) + " " + (Math.min(x + 15, x1) << 4) + " " + (Math.min(z + 15, z1) << 4));
					}
				}
				TestCompat.waitFor(context, server, s -> {
					for (int x = x0; x <= x1; x++) {
						for (int z = z0; z <= z1; z++) {
							if (!s.getLevel(found.dimension).getChunkSource().hasChunk(x, z)) {
								return false;
							}
						}
					}
					return true;
				}, 20 * 600);
				List<double[]> views = server.computeOnServer(s -> inspect(s.getLevel(found.dimension), found));
				String name = id.replace(':', '_');
				for (int i = 0; i < views.size(); i++) {
					double[] v = views.get(i);
					server.runCommand(in + "tp @a " + v[0] + " " + v[1] + " " + v[2] + " " + v[3] + " " + v[4]);
					context.runOnClient(client -> client.options.renderDistance().set(5));
					context.waitTicks(80);
					context.takeScreenshot(TestScreenshotOptions.of("yungs_" + name + "_" + i).withSize(1280, 720));
				}
				context.runOnClient(client -> client.options.renderDistance().set(2));
				server.runCommand(in + "forceload remove all");
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		System.out.println("[Yungs] all passed");
	}

	private static Found find(MinecraftServer server, String id) {
		ResourceKey<Structure> key = ResourceKey.create(Registries.STRUCTURE, Identifier.parse(id));
		Holder<Structure> structure = server.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
		for (ServerLevel level : server.getAllLevels()) {
			var placements = level.getChunkSource().getGeneratorState().getPlacementsForStructure(structure);
			if (placements.isEmpty()) {
				continue;
			}
			// About 9600 blocks each way, counted in the steps that this kind is spread by.
			int steps = placements.getFirst() instanceof RandomSpreadStructurePlacement spread ? Math.max(1, 600 / spread.spacing()) : 100;
			long start = System.nanoTime();
			Pair<BlockPos, Holder<Structure>> at = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(structure), BlockPos.ZERO, steps, false);
			System.out.printf("[Yungs] looking for %s took %d ms%n", id, (System.nanoTime() - start) / 1_000_000);
			if (at == null) {
				continue;
			}
			var chunk = level.getChunk(at.getFirst().getX() >> 4, at.getFirst().getZ() >> 4, ChunkStatus.STRUCTURE_STARTS);
			var found = chunk.getStartForStructure(structure.value());
			check(found != null, id + " has no start where it was found");
			return new Found(id, level.dimension(), at.getFirst(), found.getBoundingBox(), found.getPieces().stream().map(StructurePiece::getBoundingBox).toList());
		}
		return null;
	}

	/** Counts what was built and checks its chests. Returns places to look at it from: x, y, z, yaw, pitch. */
	private static List<double[]> inspect(ServerLevel level, Found found) {
		Map<String, Integer> blocks = new TreeMap<>();
		int markers = 0, chests = 0, empty = 0, spawners = 0;
		List<BlockPos> sights = new ArrayList<>();
		LongOpenHashSet seen = new LongOpenHashSet();
		for (BoundingBox piece : found.pieces) for (BlockPos p : BlockPos.betweenClosed(piece.minX(), piece.minY(), piece.minZ(), piece.maxX(), piece.maxY(), piece.maxZ())) {
			if (!seen.add(p.asLong())) {
				continue; // pieces overlap
			}
			var state = level.getBlockState(p);
			if (!state.isAir()) {
				blocks.merge(state.getBlock().getDescriptionId().replace("block.minecraft.", ""), 1, Integer::sum);
			}
			if (MARKERS.contains(state.getBlock())) {
				markers++;
			}
			if (state.is(Blocks.SPAWNER)) {
				spawners++;
				sights.add(p.immutable());
			}
			if (level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity chest && chest.getLootTable() != null) {
				chests++;
				sights.add(p.immutable());
				if (level.getServer().reloadableRegistries().getLootTable(chest.getLootTable()) == LootTable.EMPTY) {
					empty++;
					System.out.println("[Yungs] no loot table " + chest.getLootTable().identifier() + " at " + p.toShortString());
				}
			}
		}
		System.out.printf("[Yungs] %s in %s at %s: %d pieces, y %d to %d, %d spawners, %d chests%n", found.id, level.dimension().identifier(),
				found.at.toShortString(), found.pieces.size(), found.box.minY(), found.box.maxY(), spawners, chests);
		System.out.println("[Yungs]   " + blocks.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(30)
				.map(e -> e.getKey() + " " + e.getValue()).toList());
		check(markers == 0, found.id + " still has " + markers + " blocks that should have been replaced");
		check(empty == 0, found.id + " has " + empty + " chests without loot");
		check(blocks.values().stream().mapToInt(i -> i).sum() > 50, found.id + " was not built");
		if (sights.isEmpty()) {
			found.pieces.stream().sorted(Comparator.comparingInt(b -> -b.getXSpan() * b.getYSpan() * b.getZSpan())).limit(4).forEach(b -> sights.add(b.getCenter()));
		}
		List<double[]> views = new ArrayList<>();
		for (int i = 0; i < 4 && i < sights.size(); i++) {
			views.add(view(level, sights.get(i * sights.size() / Math.min(4, sights.size()))));
		}
		return views;
	}

	/** The open spot from which most of the room around something can be seen. */
	private static double[] view(ServerLevel level, BlockPos target) {
		BlockPos best = target.above();
		double most = 0;
		for (BlockPos p : BlockPos.betweenClosed(target.offset(-12, -1, -12), target.offset(12, 6, 12))) {
			double distance = Math.sqrt(p.distSqr(target));
			if (distance <= most || !level.getBlockState(p).isAir()) {
				continue;
			}
			boolean open = true;
			for (double t = 1; t < distance - 1.5 && open; t += 0.5) {
				open = level.getBlockState(BlockPos.containing(p.getX() + 0.5 + (target.getX() - p.getX()) * t / distance,
						p.getY() + 0.5 + (target.getY() - p.getY()) * t / distance, p.getZ() + 0.5 + (target.getZ() - p.getZ()) * t / distance)).isAir();
			}
			if (open) {
				most = distance;
				best = p.immutable();
			}
		}
		double dx = target.getX() - best.getX(), dy = target.getY() - best.getY(), dz = target.getZ() - best.getZ();
		return new double[] {best.getX() + 0.5, best.getY() - 1.1, best.getZ() + 0.5, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)))};
	}

	private static Void savedSetting(MinecraftServer server) {
		WorldSettings saved = WorldSettings.read(server.getWorldPath(LevelResource.ROOT).resolve(WorldSettings.FILE));
		check(saved != null && saved.yungsStructures.equals(Yungs.ALL) && Yungs.ALL.stream().allMatch(Yungs::has), "a new world has none of the structures");
		try {
			Path older = Files.createTempFile("older", ".json");
			Files.writeString(older, "{\"worldTop\": 511, \"rockShapes\": 2, \"fallenPetals\": true}");
			WorldSettings read = WorldSettings.read(older);
			Files.delete(older);
			check(read != null && read.yungsStructures.isEmpty(), "an older world gets the structures");
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
		return null;
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError("[Yungs] " + message);
		}
	}
}
