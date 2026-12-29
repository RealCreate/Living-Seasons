package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.book.Waypoints;
import net.livingseasons.client.book.OpenBook;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RunePayloads;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.Runestones;
import net.livingseasons.runes.StoneBook;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static net.livingseasons.test.RunestoneTest.check;
import static net.livingseasons.test.RunestoneTest.log;
import static net.livingseasons.test.RunestoneTest.on;
import static net.livingseasons.test.RunestoneTest.use;

/** Only a Great Runestone leads to other dimensions. All other ways to travel stay where they are. */
public class RunestoneWorldsTest implements FabricClientGameTest {
	private static final int Y = 90;
	private static final BlockPos SMALL = new BlockPos(0, Y, 0);
	private static final BlockPos GREAT = new BlockPos(5, Y, 0);
	private static final BlockPos SHRINE = new BlockPos(-5, Y, 0);
	/** On the server thread only. */
	private static final Map<String, UUID> STONES = new HashMap<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("effect give @p resistance infinite 5 true");
			for (String world : new String[]{"overworld", "the_nether", "the_end"}) {
				server.runCommand("execute in " + world + " run forceload add -16 -16 16 16");
			}
			context.waitTicks(100);
			on(server, p -> {
				for (ResourceKey<Level> world : java.util.List.of(Level.OVERWORLD, Level.NETHER, Level.END)) {
					ServerLevel level = p.level().getServer().getLevel(world);
					for (BlockPos pos : BlockPos.betweenClosed(-9, Y - 1, -5, 9, Y + 4, 6)) {
						level.setBlockAndUpdate(pos, (pos.getY() < Y ? Blocks.STONE : Blocks.AIR).defaultBlockState());
					}
					for (RuneKind kind : RuneKind.values()) {
						BlockPos pos = kind == RuneKind.GREAT ? GREAT : kind == RuneKind.WAYSHRINE ? SHRINE : SMALL;
						var block = Runestones.BLOCKS.get(kind).get(RuneRock.STONE);
						level.setBlockAndUpdate(pos, block.defaultBlockState());
						// By nobody, because a player places stones only where they are.
						block.setPlacedBy(level, pos, block.defaultBlockState(), null, new ItemStack(block));
					}
				}
				return 0;
			});
			context.waitTicks(10);
			on(server, p -> {
				Set<UUID> all = new HashSet<>();
				for (StoneBook.Stone stone : Runestones.book(p.level().getServer()).all()) {
					all.add(stone.id());
					STONES.put(key(stone.dimension(), stone.kind()), stone.id());
				}
				check(STONES.size() == 9, "Only these stones stand: " + STONES.keySet());
				p.setAttached(Runestones.WOKEN, all);
				return 0;
			});
			stand(context, server, "overworld");

			// What each kind says about its reach.
			on(server, p -> {
				for (RuneKind kind : RuneKind.values()) {
					StoneBook.Stone far = stone(p, Level.NETHER, RuneKind.RUNESTONE);
					int cost = Runestones.cost(p, kind, far);
					check(kind == RuneKind.GREAT ? cost > 0 : cost == Runestones.OTHER_WORLD, kind + " to another dimension costs " + cost);
					check(Runestones.cost(p, kind, stone(p, Level.OVERWORLD, RuneKind.GREAT)) > 0, kind + " must reach the stone beside it");
				}
				check(Runestones.cost(p, null, stone(p, Level.NETHER, RuneKind.GREAT)) == Runestones.OTHER_WORLD, "A tablet must stay in its dimension");
				return 0;
			});

			// The small stones, the tablet and the book lead nowhere else, whatever the client asks for.
			for (RuneKind kind : new RuneKind[]{RuneKind.RUNESTONE, RuneKind.WAYSHRINE}) {
				refused(context, server, id(server, Level.OVERWORLD, kind), id(server, Level.NETHER, RuneKind.GREAT), kind.id);
			}
			on(server, p -> {
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Runestones.TABLET));
				BookTest.level(p, 80);
				return 0;
			});
			context.waitTicks(5);
			refused(context, server, RunePayloads.TABLET, id(server, Level.NETHER, RuneKind.GREAT), "tablet");
			refused(context, server, RunePayloads.BOOK, id(server, Level.NETHER, RuneKind.GREAT), "book");
			UUID mark = new UUID(9, 9);
			context.runOnClient(mc -> ClientPlayNetworking.send(new Waypoints.Put(new Waypoints.Waypoint(mark, "Nether hall", 1, Level.NETHER, SMALL.offset(3, 0, 3), true))));
			context.waitTicks(5);
			refused(context, server, RunePayloads.BOOK, mark, "book to a waypoint");

			// What the maps say.
			on(server, p -> {
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				return use(p, ItemStack.EMPTY, SMALL, Direction.SOUTH);
			});
			map(context, "worlds_map_small");
			on(server, p -> use(p, ItemStack.EMPTY, GREAT, Direction.SOUTH));
			map(context, "worlds_map_great");
			context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(OpenBook.Part.MAP)));
			context.waitTicks(50);
			// The tab of the Nether, then its first stone.
			BookTest.click(context, true, 91, 34 + 146 + 10);
			context.waitTicks(20);
			BookTest.click(context, false, 60, 46 + 8);
			context.waitTicks(10);
			TestCompat.clearToasts(context);
			context.waitTick();
			context.takeScreenshot("worlds_book");
			context.runOnClient(mc -> ClientCompat.setScreen(mc, null));

			// A round through all three with great stones, also to a small stone.
			cross(context, server, Level.OVERWORLD, Level.NETHER, RuneKind.RUNESTONE);
			check(!deed(server, "runestone_worlds"), "One world is not three");
			check(deed(server, "runestone_cross"), "The first crossing must count");
			refused(context, server, id(server, Level.NETHER, RuneKind.RUNESTONE), id(server, Level.OVERWORLD, RuneKind.GREAT), "runestone in the Nether");
			cross(context, server, Level.NETHER, Level.END, RuneKind.GREAT);
			cross(context, server, Level.END, Level.OVERWORLD, RuneKind.WAYSHRINE);
			check(deed(server, "runestone_worlds"), "All three worlds must count");
			log("only great runestones cross dimensions");
		}
	}

	private static String key(ResourceKey<Level> world, RuneKind kind) {
		return world.identifier().getPath() + "/" + kind.id;
	}

	private static UUID id(TestServerContext server, ResourceKey<Level> world, RuneKind kind) {
		return on(server, p -> STONES.get(key(world, kind)));
	}

	private static StoneBook.Stone stone(ServerPlayer p, ResourceKey<Level> world, RuneKind kind) {
		return Runestones.book(p.level().getServer()).get(STONES.get(key(world, kind)));
	}

	private static boolean deed(TestServerContext server, String name) {
		return on(server, p -> p.getAdvancements().getOrStartProgress(p.level().getServer().getAdvancements().get(LivingSeasons.id("places/" + name))).isDone());
	}

	private static void stand(ClientGameTestContext context, TestServerContext server, String world) {
		server.runCommand("execute in " + world + " run tp @p 0.5 " + Y + " 3.5 180 0");
		server.runCommand("gamemode survival @p");
		server.runCommand("xp set @p 40 levels");
		context.waitTicks(40);
	}

	private static void send(ClientGameTestContext context, UUID from, UUID to) {
		context.runOnClient(mc -> ClientPlayNetworking.send(new RunePayloads.Travel(from, to)));
		context.waitTicks(80);
	}

	private static void refused(ClientGameTestContext context, TestServerContext server, UUID from, UUID to, String what) {
		ResourceKey<Level> before = on(server, p -> p.level().dimension());
		int levels = on(server, p -> p.experienceLevel);
		send(context, from, to);
		check(on(server, p -> p.level().dimension()) == before, "Left the dimension by " + what);
		check(on(server, p -> p.experienceLevel) >= levels, "Paid for no trip by " + what);
	}

	private static void cross(ClientGameTestContext context, TestServerContext server, ResourceKey<Level> from, ResourceKey<Level> to, RuneKind goal) {
		stand(context, server, from.identifier().getPath());
		send(context, id(server, from, RuneKind.GREAT), id(server, to, goal));
		check(on(server, p -> p.level().dimension()) == to, "A great runestone must lead from " + from + " to " + to);
		check(on(server, p -> p.experienceLevel) < 40, "The trip must cost levels");
	}

	/** Opens the tab of the Nether, picks a stone there and takes a picture. */
	private static void map(ClientGameTestContext context, String name) {
		RunestoneTest.waitForMap(context);
		context.waitTicks(20);
		double[] tab = context.computeOnClient(mc -> {
			var screen = ClientCompat.screen(mc);
			double gui = mc.getWindow().getScreenWidth() / (double) screen.width;
			for (var child : screen.children()) {
				if (child instanceof AbstractWidget widget && widget.getMessage().getString().contains("Nether")) {
					return new double[]{(widget.getX() + widget.getWidth() / 2.0) * gui, (widget.getY() + widget.getHeight() / 2.0) * gui};
				}
			}
			throw new AssertionError("No tab for the Nether");
		});
		context.getInput().setCursorPos(tab[0], tab[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(20);
		RunestoneMapTest.click(context, 276 + 40, 30 + 8);
		context.waitTicks(10);
		TestCompat.clearToasts(context);
		context.waitTick();
		context.takeScreenshot(name);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}
}
