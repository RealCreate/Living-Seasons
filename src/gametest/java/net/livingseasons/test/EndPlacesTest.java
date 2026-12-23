package net.livingseasons.test;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.end.EndBlocks;
import net.livingseasons.end.EndItems;
import net.livingseasons.end.Endling;
import net.livingseasons.runes.RunestoneBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Finds every kind of building of the End, looks at it and counts what has to be in it. LS_PLACES=end_village only looks at those. */
public class EndPlacesTest implements FabricClientGameTest {
	private static final List<String> PLACES = List.of("end_village", "star_observatory", "dragon_bones", "crystal_sanctum", "dragon_nest", "sky_ruins", "wayside_shrine");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String only = System.getenv("LS_PLACES");
		String seed = System.getenv("LS_SEED") == null ? "4242" : System.getenv("LS_SEED");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("gamemode spectator @a");
			context.runOnClient(client -> {
				client.options.vignette().set(false);
				client.gui.hud.toggle();
			});
			server.runCommand("execute in the_end run tp @a 1200 100 0");
			for (String name : PLACES) {
				if (only != null && !Arrays.asList(only.split(",")).contains(name)) {
					continue;
				}
				long start = System.nanoTime();
				BlockPos at = server.computeOnServer(s -> locate(s, name));
				System.out.printf("[EndPlaces] %s at %s, found in %.1f s%n", name, at.toShortString(), (System.nanoTime() - start) / 1e9);
				BoundingBox box = server.computeOnServer(s -> start(s, name, at).getBoundingBox());
				BlockPos middle = box.getCenter();
				int far = name.equals("end_village") ? 44 : Math.max(18, Math.max(box.getXSpan(), box.getZSpan()) / 2 + 8);
				server.runCommand("execute in the_end run tp @a " + middle.getX() + " " + (box.maxY() + far / 2) + " " + (middle.getZ() - far) + " 0 38");
				context.waitTicks(200);
				shoot(context, name + "_1");
				int near = name.equals("end_village") ? 22 : far * 2 / 3, up = name.equals("end_village") ? at.getY() + 20 : middle.getY() + 9;
				server.runCommand("execute in the_end run tp @a " + (middle.getX() + near) + " " + up + " " + (middle.getZ() + near) + " 135 " + (name.equals("end_village") ? 24 : 8));
				context.waitTicks(60);
				shoot(context, name + "_2");
				server.runOnServer(s -> count(s, name, box));
				if (name.equals("end_village")) {
					server.runCommand("execute in the_end run tp @a " + server.computeOnServer(s -> square(end(s), box)));
					context.waitTicks(40);
					shoot(context, name + "_3");
					BlockPos forge = server.computeOnServer(s -> BlockPos.betweenClosedStream(box).filter(p -> end(s).getBlockState(p).is(DragonArmor.FORGE)).findFirst().map(BlockPos::immutable).orElse(null));
					check(forge != null, "the dragonsmith has no forge");
					server.runCommand("execute in the_end run tp @a " + (forge.getX() + 2) + " " + (forge.getY() + 1) + " " + (forge.getZ() + 2) + " facing " + forge.getX() + " " + forge.getY() + " " + forge.getZ());
					context.waitTicks(20);
					shoot(context, name + "_forge");
					server.runCommand("execute in the_end run tp @a " + (forge.getX() - 2) + " " + (forge.getY() + 1) + " " + (forge.getZ() - 2) + " facing " + forge.getX() + " " + forge.getY() + " " + forge.getZ());
					context.waitTicks(20);
					shoot(context, name + "_forge_2");
					List<BlockPos> people = server.computeOnServer(s -> end(s).getEntitiesOfClass(Endling.class, AABB.of(box)).stream().map(Endling::blockPosition).toList());
					for (int i = 0; i < Math.min(5, people.size()); i++) {
						BlockPos p = people.get(i);
						server.runCommand("execute in the_end run tp @a " + p.getX() + " " + (p.getY() + 1) + " " + p.getZ() + " facing entity @e[type=livingseasons:endling,sort=nearest,limit=1]");
						server.runCommand("execute in the_end positioned " + p.getX() + " " + p.getY() + " " + p.getZ() + " as @e[type=livingseasons:endling,sort=nearest,limit=1] at @s run tp @a ~2 ~0.6 ~-2 45 12");
						context.waitTicks(10);
						shoot(context, name + "_inside_" + i);
					}
				}
			}
		}
		System.out.println("[EndPlaces] all passed");
	}

	private static BlockPos locate(MinecraftServer server, String name) {
		Holder<Structure> holder = holder(server, name);
		Pair<BlockPos, Holder<Structure>> found = end(server).getChunkSource().getGenerator().findNearestMapStructure(end(server), HolderSet.direct(holder), new BlockPos(1200, 70, 0), 20, false);
		check(found != null, "no " + name + " anywhere near");
		// Its chunk has a start, which knows the real height.
		BlockPos at = found.getFirst();
		StructureStart start = start(server, name, at);
		check(start != null, name + " has no start at " + at);
		return start.getPieces().getLast().getBoundingBox().getCenter().atY(start.getPieces().stream().mapToInt(p -> p.getBoundingBox().minY() + 15).min().orElse(70));
	}

	private static Holder<Structure> holder(MinecraftServer server, String name) {
		return server.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, LivingSeasons.id(name)));
	}

	private static StructureStart start(MinecraftServer server, String name, BlockPos at) {
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				StructureStart start = end(server).getChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz).getStartForStructure(holder(server, name).value());
				if (start != null && !start.getPieces().isEmpty()) {
					return start;
				}
			}
		}
		return null;
	}

	/** A place to stand in the square, from where one sees its stone. */
	private static String square(ServerLevel level, BoundingBox box) {
		for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			if (level.getBlockState(p).getBlock() instanceof RunestoneBlock) {
				return (p.getX() + 1) + " " + (p.getY() + 3) + " " + (p.getZ() - 13) + " 6 2";
			}
		}
		throw new AssertionError("[EndPlaces] no stone in the square");
	}

	private static void count(MinecraftServer server, String name, BoundingBox box) {
		ServerLevel level = end(server);
		int chests = 0, stones = 0, altars = 0, amber = 0;
		Set<Block> kinds = new HashSet<>();
		for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			var state = level.getBlockState(p);
			kinds.add(state.getBlock());
			if (state.getBlock() instanceof RunestoneBlock && state.getValue(RunestoneBlock.PART) == 0) {
				stones++;
			}
			if (state.is(EndBlocks.STAR_ALTAR)) {
				altars++;
			}
			if (level.getBlockEntity(p) instanceof ChestBlockEntity chest) {
				chests++;
				chest.unpackLootTable(null);
				check(!chest.isEmpty(), name + " has an empty chest at " + p);
				for (int i = 0; i < chest.getContainerSize(); i++) {
					if (chest.getItem(i).is(EndItems.ENDER_AMBER)) {
						amber += chest.getItem(i).getCount();
					}
				}
			}
		}
		int people = level.getEntitiesOfClass(Endling.class, AABB.of(box)).size();
		System.out.println("[EndPlaces] " + name + " " + box + " chests " + chests + " amber " + amber + " runestones " + stones + " altars " + altars + " people " + people + " kinds of blocks " + kinds.size());
		switch (name) {
			case "end_village" -> check(people >= 4 && stones == 1 && chests >= 4, "the village misses something");
			case "dragon_nest" -> check(chests == 1 && amber > 0 && !level.getEntitiesOfClass(net.livingseasons.dragon.Dragon.class, AABB.of(box).inflate(80)).isEmpty(), "the nest misses its dragon or its treasure");
			case "wayside_shrine" -> check(stones == 1, "the shrine has no stone");
			case "crystal_sanctum" -> check(altars == 1 && chests == 2, "the sanctum misses something");
			default -> check(chests >= 1, name + " has no chest");
		}
	}

	private static void shoot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of("place_" + name).withSize(1280, 720));
	}

	private static ServerLevel end(MinecraftServer server) {
		return server.getLevel(Level.END);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError("[EndPlaces] " + message);
		}
	}
}
