package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.yungs.Yungs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The wells, obelisks and swamp ruins: each kind once on a table in the sky, and the ones that grew by themselves in a
 * desert and a swamp. LS_SEED picks the seed.
 */
public class WildRuinsTest implements FabricClientGameTest {
	/** Blocks that stand for something else in the templates. */
	private static final List<Block> MARKERS = List.of(Blocks.STAINED_GLASS.gray(), Blocks.STAINED_GLASS.lightGray(), Blocks.STAINED_GLASS.brown(),
			Blocks.STAINED_GLASS.yellow(), Blocks.STRUCTURE_BLOCK, Blocks.STRUCTURE_VOID, Blocks.JIGSAW);
	private static final int TABLE = 26, ROW = 8, HIGH = 260;
	/** Chunks to each side that are searched in one biome. */
	private static final int AROUND = 15;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.runOnClient(client -> {
			client.options.renderDistance().set(2);
			WorldSettings.pick(new WorldSettings());
		});
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			TestServerContext server = sp.getServer();
			for (String command : new String[] {"gamerule send_command_feedback false", "gamemode spectator @a", "gamerule advance_time false",
					"gamerule spawn_mobs false", "time set 5000"}) {
				server.runCommand(command);
			}
			for (String[] where : new String[][] {{"minecraft:desert", "sandstone_wall|birch_fence|polished_blackstone_bricks|chiseled_sandstone"},
					{"minecraft:swamp", "mossy_stone_bricks|cracked_stone_bricks"}}) {
				wild(context, server, where[0], where[1]);
			}
			tables(context, server);
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		System.out.println("[Ruins] all passed");
	}

	private static void wild(ClientGameTestContext context, TestServerContext server, String biome, String sign) {
		BlockPos at = server.computeOnServer(s -> middle(s.overworld(), Identifier.parse(biome)));
		int cx = at.getX() >> 4, cz = at.getZ() >> 4;
		server.runCommand("tp @a " + at.getX() + " 200 " + at.getZ());
		for (int x = -AROUND; x <= AROUND; x += 16) {
			for (int z = -AROUND; z <= AROUND; z += 16) {
				server.runCommand("forceload add " + (cx + x << 4) + " " + (cz + z << 4) + " " + (cx + Math.min(x + 15, AROUND) << 4) + " " + (cz + Math.min(z + 15, AROUND) << 4));
			}
		}
		TestCompat.waitFor(context, server, s -> {
			for (int x = -AROUND; x <= AROUND; x++) {
				for (int z = -AROUND; z <= AROUND; z++) {
					if (!s.overworld().getChunkSource().hasChunk(cx + x, cz + z)) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 600);
		List<BlockPos> ruins = server.computeOnServer(s -> {
			List<BlockPos> out = new ArrayList<>();
			ServerLevel level = s.overworld();
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int x = cx - AROUND << 4; x <= (cx + AROUND << 4) + 15; x++) {
				for (int z = cz - AROUND << 4; z <= (cz + AROUND << 4) + 15; z++) {
					int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
					for (int y = top; y > top - 12; y--) {
						Block block = level.getBlockState(p.set(x, y, z)).getBlock();
						check(!MARKERS.contains(block), "a block that should have been replaced at " + p.toShortString());
						if (block.getDescriptionId().matches("block.minecraft.(" + sign + ")") && out.stream().noneMatch(o -> o.distManhattan(p) < 40)) {
							out.add(p.immutable());
						}
					}
				}
			}
			return out;
		});
		int right = server.computeOnServer(s -> (int) ChunkPos.rangeClosed(new ChunkPos(cx, cz), AROUND)
				.filter(c -> s.overworld().getBiome(new BlockPos(c.getMiddleBlockX(), at.getY(), c.getMiddleBlockZ())).is(Identifier.parse(biome))).count());
		System.out.println("[Ruins] " + right + " chunks around " + biome + " at " + at.toShortString() + ": " + ruins.stream().map(BlockPos::toShortString).toList());
		check(!ruins.isEmpty(), "no ruins in " + biome);
		context.runOnClient(client -> client.options.renderDistance().set(5));
		for (int i = 0; i < Math.min(6, ruins.size()); i++) {
			BlockPos r = ruins.get(i);
			server.runCommand("tp @a " + (r.getX() + 10) + " " + (r.getY() + 7) + " " + (r.getZ() + 10) + " 135 30");
			context.waitTicks(80);
			context.takeScreenshot(TestScreenshotOptions.of("yungs_ruin_" + biome.substring(10) + "_" + i).withSize(1280, 720));
		}
		context.runOnClient(client -> client.options.renderDistance().set(2));
		server.runCommand("forceload remove all");
	}

	/** The middle of the largest piece of a biome within 6400 blocks, going by one sample every 64 blocks. */
	private static BlockPos middle(ServerLevel level, Identifier biome) {
		int side = 201, near = 3;
		boolean[][] is = new boolean[side][side];
		TestCompat.Biomes biomes = TestCompat.biomes(level);
		for (int i = 0; i < side; i++) {
			for (int j = 0; j < side; j++) {
				is[i][j] = biomes.at((i - side / 2) * 16, 18, (j - side / 2) * 16).is(biome);
			}
		}
		int most = 0;
		BlockPos best = null;
		for (int i = near; i < side - near; i++) {
			for (int j = near; j < side - near; j++) {
				int count = 0;
				for (int k = 0; k < (2 * near + 1) * (2 * near + 1); k++) {
					count += is[i - near + k % (2 * near + 1)][j - near + k / (2 * near + 1)] ? 1 : 0;
				}
				if (count > most) {
					most = count;
					best = new BlockPos((i - side / 2) * 64, 72, (j - side / 2) * 64);
				}
			}
		}
		check(best != null, "no " + biome);
		return best;
	}

	private static void tables(ClientGameTestContext context, TestServerContext server) {
		int count = server.computeOnServer(s -> all(s).size());
		check(count == 62, count + " kinds instead of 62");
		int rows = (count + ROW - 1) / ROW;
		server.runCommand("tp @a " + TABLE * ROW / 2 + " " + (HIGH + 40) + " " + TABLE * rows / 2);
		server.runCommand("forceload add -16 -16 " + (TABLE * ROW + 16) + " " + (TABLE * rows + 16));
		TestCompat.waitFor(context, server, s -> s.overworld().getChunkSource().hasChunk(-1, -1) && s.overworld().getChunkSource().hasChunk(TABLE * ROW >> 4, TABLE * rows >> 4)
				&& s.overworld().getChunkSource().hasChunk(TABLE * ROW >> 4, -1) && s.overworld().getChunkSource().hasChunk(TABLE * ROW / 2 >> 4, TABLE * rows / 2 >> 4), 20 * 300);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			int i = 0;
			for (var ruin : all(s)) {
				BlockPos middle = new BlockPos(i % ROW * TABLE + TABLE / 2, HIGH, i / ROW * TABLE + TABLE / 2);
				i++;
				for (BlockPos p : BlockPos.betweenClosed(middle.offset(-11, -9, -11), middle.offset(11, 0, 11))) {
					// Glass under the sand, or it all falls as thousands of entities.
					level.setBlock(p, (p.getY() == HIGH - 9 ? Blocks.GLASS : Blocks.SAND).defaultBlockState(), 18);
				}
				check(ruin.getValue().place(level, level.getChunkSource().getGenerator(), RandomSource.create(i), middle.above(5)), ruin.getKey() + " was not placed");
				int built = 0;
				for (BlockPos p : BlockPos.betweenClosed(middle.offset(-11, -9, -11), middle.offset(11, 30, 11))) {
					Block block = level.getBlockState(p).getBlock();
					check(!MARKERS.contains(block), ruin.getKey() + " still has " + block);
					built += block != Blocks.SAND && block != Blocks.GLASS && block != Blocks.AIR ? 1 : 0;
					if (level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity chest && chest.getLootTable() != null) {
						check(s.reloadableRegistries().getLootTable(chest.getLootTable()) != LootTable.EMPTY, "no loot table " + chest.getLootTable().identifier());
					}
				}
				check(built > 5, ruin.getKey() + " is only " + built + " blocks");
			}
		});
		context.runOnClient(client -> client.options.renderDistance().set(5));
		for (int row = 0; row < rows; row += 2) {
			for (int side = 0; side < 2; side++) {
				server.runCommand("tp @a " + (TABLE * ROW * (1 + 2 * side) / 4) + " " + (HIGH + 32) + " " + (row * TABLE - 26) + " 0 38");
				context.waitTicks(100);
				context.takeScreenshot(TestScreenshotOptions.of("yungs_ruin_tables_" + row + "_" + side).withSize(1280, 720));
			}
		}
	}

	private static List<Map.Entry<Identifier, Feature>> all(MinecraftServer server) {
		return server.registryAccess().lookupOrThrow(Registries.FEATURE).entrySet().stream()
				.filter(e -> e.getKey().identifier().getNamespace().equals(Yungs.EXTRAS))
				.map(e -> Map.entry(e.getKey().identifier(), e.getValue())).sorted(Map.Entry.comparingByKey()).toList();
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError("[Ruins] " + message);
		}
	}
}
