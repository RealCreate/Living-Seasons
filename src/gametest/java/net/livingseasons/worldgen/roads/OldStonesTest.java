package net.livingseasons.worldgen.roads;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.client.runes.TravelMapScreen;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RunestoneBlock;
import net.livingseasons.runes.Runestones;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Generates villages and road junctions of a new world and looks for the runestones that should stand there.
 * Runs only when asked for: LS_ONLY=OldStonesTest. LS_SEED picks the seed.
 */
public class OldStonesTest implements FabricClientGameTest {
	private static final int VILLAGES = 6;
	private static final int JUNCTIONS = 5;

	private record Found(int villages, int junctions, List<BlockPos> great, List<BlockPos> shrines) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		context.runOnClient(client -> WorldSettings.pick(new WorldSettings()));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			var server = sp.getServer();
			for (String command : new String[]{"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "gamemode spectator @a", "gamerule advance_time false",
					"gamerule advance_weather false", "time set 3000", "weather clear", "season set summer 3"}) {
				server.runCommand(command);
			}
			boolean dial = SeasonsConfig.INSTANCE.seasonDial;
			SeasonsConfig.INSTANCE.seasonDial = false;
			Found found = server.computeOnServer(OldStonesTest::look);
			System.out.printf("[OldStones] %d of %d villages have a stone, %d of %d junctions%n", found.great.size(), found.villages, found.shrines.size(), found.junctions);
			for (BlockPos pos : found.great) {
				System.out.println("[OldStones]   village " + pos.toShortString());
			}
			for (BlockPos pos : found.shrines) {
				System.out.println("[OldStones]   junction " + pos.toShortString());
			}
			List<BlockPos> all = new ArrayList<>(found.great.subList(0, Math.min(4, found.great.size())));
			all.addAll(found.shrines.subList(0, Math.min(4, found.shrines.size())));
			context.runOnClient(client -> client.options.renderDistance().set(5));
			for (int i = 0; i < all.size(); i++) {
				BlockPos at = all.get(i);
				server.runCommand(server.computeOnServer(one -> view(one.overworld(), at)));
				context.waitTicks(i == 0 ? 160 : 100);
				context.takeScreenshot(TestScreenshotOptions.of("old_stones_" + i).withSize(1280, 720));
			}
			int named = server.computeOnServer(s -> {
				Set<UUID> ids = new HashSet<>();
				Runestones.book(s).all().forEach(stone -> ids.add(stone.id()));
				var player = s.getPlayerList().getPlayers().getFirst();
				player.setAttached(Runestones.WOKEN, ids);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Runestones.TABLET));
				return ids.size();
			});
			if (named < all.size()) {
				throw new AssertionError("Only " + named + " stones wrote themselves into the book");
			}
			SeasonsConfig.INSTANCE.seasonDial = dial;
			server.runCommand("gamemode creative @a");
			context.waitTicks(5);
			server.runOnServer(s -> {
				var player = s.getPlayerList().getPlayers().getFirst();
				player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
			});
			context.waitFor(mc -> ClientCompat.screen(mc) instanceof TravelMapScreen, 100);
			context.waitTicks(80);
			context.takeScreenshot(TestScreenshotOptions.of("old_stones_map").withSize(1280, 720));
			context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
			if (found.great.size() < found.villages || found.shrines.size() * 2 < found.junctions) {
				throw new AssertionError("Too few runestones: " + found);
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
	}

	/** Stands the camera where nothing hides the stone. */
	private static String view(ServerLevel level, BlockPos at) {
		Vec3 stone = Vec3.atCenterOf(at.above());
		Vec3 best = null;
		double clear = -1;
		for (int turn = 0; turn < 16; turn++) {
			double angle = turn * Math.PI / 8;
			Vec3 eye = stone.add(Math.sin(angle) * 6.5, 2.2, Math.cos(angle) * 6.5);
			double free = 0;
			while (free < 1 && level.getBlockState(BlockPos.containing(stone.lerp(eye, free))).getBlock() instanceof RunestoneBlock
					|| free < 1.1 && level.getBlockState(BlockPos.containing(stone.lerp(eye, free))).isAir()) {
				free += 0.02;
			}
			if (free > clear) {
				clear = free;
				best = eye;
			}
		}
		return String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f", best.x, best.y - 1.6, best.z, stone.x, stone.y, stone.z);
	}

	private static Found look(MinecraftServer server) {
		ServerLevel level = server.overworld();
		RoadNetwork network = VillageRoads.network(level);
		List<Village> villages = new ArrayList<>(network.villagesWithin(0, 0, 2400));
		villages.sort(Comparator.comparingDouble(v -> v.distanceTo(0, 0)));
		villages = villages.subList(0, Math.min(VILLAGES, villages.size()));
		List<BlockPos> great = new ArrayList<>();
		Set<Road> roads = new HashSet<>();
		for (Village village : villages) {
			find(level, village.x, village.z, 2, RuneKind.GREAT, great);
			for (RoadNetwork.Link link : network.linksOf(village)) {
				network.road(link).ifPresent(roads::add);
			}
		}
		List<BlockPos> shrines = new ArrayList<>();
		int junctions = 0;
		for (Road road : roads) {
			for (int end : new int[]{0, road.length - 1}) {
				if (junctions < JUNCTIONS && OldStones.junction(network, road, end) != null) {
					junctions++;
					find(level, road.x[end], road.z[end], 1, RuneKind.WAYSHRINE, shrines);
				}
			}
		}
		return new Found(villages.size(), junctions, great, shrines);
	}

	private static void find(ServerLevel level, double x, double z, int reach, RuneKind kind, List<BlockPos> out) {
		int cx = (int) Math.floor(x) >> 4;
		int cz = (int) Math.floor(z) >> 4;
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				for (BlockPos pos : level.getChunk(cx + dx, cz + dz).getBlockEntitiesPos()) {
					if (level.getBlockState(pos).getBlock() instanceof RunestoneBlock stone && stone.kind == kind) {
						out.add(pos.immutable());
						return;
					}
				}
			}
		}
	}
}
