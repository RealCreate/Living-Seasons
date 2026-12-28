package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.dragonarmor.DragonArmor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Looks for elytra where they used to be: in the frame of an end ship, and in every chest that a building can have. */
public class NoElytraTest implements FabricClientGameTest {
	private static final int CITIES = 8, ROLLS = 60;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamemode spectator @a");
			context.runOnClient(client -> client.options.renderDistance().set(2));
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				int tables = 0;
				for (var key : s.reloadableRegistries().lookup().lookupOrThrow(Registries.LOOT_TABLE).listElementIds().filter(k -> k.identifier().getPath().startsWith("chests/")).toList()) {
					var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
					var table = s.reloadableRegistries().getLootTable(key);
					for (int i = 0; i < ROLLS; i++) {
						if (table.getRandomItems(params).stream().anyMatch(stack -> stack.is(Items.ELYTRA))) {
							throw new AssertionError("An elytra in " + key.identifier());
						}
					}
					tables++;
				}
				System.out.println("[NoElytra] " + tables + " kinds of chests without one");
			});
			int scrolls = 0;
			for (int city = 0; city < CITIES && scrolls == 0; city++) {
				int n = city;
				BoundingBox box = server.computeOnServer(s -> city(s.getLevel(Level.END), n));
				server.runCommand("execute in the_end run tp @a " + box.getCenter().getX() + " 200 " + box.getCenter().getZ());
				forced(server, box, true);
				context.waitTicks(60);
				int[] found = server.computeOnServer(s -> {
					ServerLevel end = s.getLevel(Level.END);
					List<ItemFrame> frames = end.getEntitiesOfClass(ItemFrame.class, AABB.of(box).inflate(8));
					return new int[]{(int) frames.stream().filter(f -> f.getItem().is(Items.ELYTRA)).count(), (int) frames.stream().filter(f -> f.getItem().is(DragonArmor.SCROLL)).count()};
				});
				forced(server, box, false);
				System.out.println("[NoElytra] end city " + city + " at " + box.getCenter().toShortString() + ": " + found[0] + " elytra, " + found[1] + " scrolls in frames");
				if (found[0] > 0) {
					throw new AssertionError("An elytra hangs in an end ship");
				}
				scrolls += found[1];
			}
			if (scrolls == 0) {
				throw new AssertionError("No end ship found, nothing was tested");
			}
		}
	}

	private static void forced(TestServerContext server, BoundingBox box, boolean on) {
		server.runOnServer(s -> {
			for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
				for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
					s.getLevel(Level.END).setChunkForced(cx, cz, on);
				}
			}
		});
	}

	/** The end city nearest to one of some places far apart. */
	private static BoundingBox city(ServerLevel end, int n) {
		var key = ResourceKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace("end_city"));
		var kind = end.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
		double angle = n * Math.PI / 4;
		BlockPos from = BlockPos.containing(Math.cos(angle) * 3000, 100, Math.sin(angle) * 3000);
		var found = end.getChunkSource().getGenerator().findNearestMapStructure(end, HolderSet.direct(kind), from, 100, false);
		if (found == null) {
			throw new AssertionError("No end city near " + from.toShortString());
		}
		ChunkPos chunk = ChunkPos.containing(found.getFirst());
		StructureStart start = end.getChunk(chunk.x(), chunk.z()).getStartForStructure(kind.value());
		return start.getBoundingBox();
	}
}
