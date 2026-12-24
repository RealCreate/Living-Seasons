package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Role;
import net.livingseasons.client.book.OpenBook;
import net.livingseasons.client.book.OpenBook.Part;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.Runestones;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static net.livingseasons.test.RunestoneTest.check;
import static net.livingseasons.test.RunestoneTest.log;
import static net.livingseasons.test.RunestoneTest.on;
import static net.livingseasons.test.RunestoneTest.place;
import static net.livingseasons.test.RunestoneTest.stoneAt;

/**
 * The open book (B): the key opens it, a page turns, a click on the bent page hits what is drawn there, recipes are discovered, and
 * its map travels only for someone with enough Exploration, for a price, and then rests.
 */
public class BookTest implements FabricClientGameTest {
	private static final int[][] STONES = {{420, -260}, {-380, 340}, {900, 420}, {-820, -520}, {260, 880}, {1700, -700}, {-300, -1100}, {-1500, 640}, {60, 40}};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.getInput().resizeWindow(1920, 1080);
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("season set summer 3");
			server.runCommand("time set 3000");
			server.runCommand("gamemode survival @p");
			server.runCommand("effect give @p resistance infinite 5 true");
			server.runCommand("xp set @p 30 levels");
			server.runCommand("story chapter @p 4");
			for (String page : new String[]{"fire", "year", "stones", "road"}) {
				server.runCommand("lore @p find " + page);
			}
			on(server, p -> {
				Set<UUID> all = new HashSet<>();
				for (int i = 0; i < STONES.length; i++) {
					int x = p.getBlockX() + STONES[i][0], z = p.getBlockZ() + STONES[i][1];
					p.level().getChunk(x >> 4, z >> 4);
					BlockPos pos = new BlockPos(x, p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
					// A small clearing, or the stone could stand in a tree without room to land.
					for (BlockPos ground : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 3, 2))) {
						p.level().setBlockAndUpdate(ground, (ground.getY() < pos.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState());
					}
					place(p, pos, RuneKind.values()[i % 3], RuneRock.values()[i % 5]);
					all.add(stoneAt(p.level(), pos));
				}
				p.setAttached(Runestones.WOKEN, all);
				level(p, 12);
				Bands.join(p, Role.ROWAN, null);
				Bands.join(p, Role.TOLK, null);
				Bands.join(p, Role.WREN, null);
				Bands.join(p, Role.FOOTMAN, null);
				Bands.join(p, Role.ARCHER, null);
				check(!knows(p, "cage") && !knows(p, "cart"), "Nothing is discovered at first");
				p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.LEAD));
				p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.ENDER_PEARL));
				p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.ENDER_EYE));
				return 0;
			});
			context.waitTicks(100);
			check(on(server, p -> knows(p, "cage") && knows(p, "cart") && !knows(p, "star_lamp")), "A lead and an eye discover the cage and the cart");
			TestCompat.clearToasts(context);

			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitTicks(40);
			check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof OpenBook), "B must open the book");
			for (Part part : Part.values()) {
				context.runOnClient(mc -> book(mc).turnTo(part));
				context.waitTicks(40);
				context.takeScreenshot("book_" + part.name().toLowerCase(Locale.ROOT));
				int spreads = context.computeOnClient(mc -> book(mc).spreadsOf(part));
				for (int i = 1; i < Math.min(spreads, part == Part.STORY ? 4 : 8); i++) {
					context.getInput().pressKey(InputConstants.KEY_RIGHT);
					context.waitTicks(16);
					context.takeScreenshot("book_" + part.name().toLowerCase(Locale.ROOT) + "_" + (i + 1));
				}
			}

			travel(context, server);

			for (int ms : new int[]{110, 230, 330}) {
				context.runOnClient(mc -> {
					ClientCompat.setScreen(mc, new OpenBook(Part.JOURNEY));
				});
				context.waitTicks(12);
				context.runOnClient(mc -> {
					book(mc).turnTo(Part.STORY);
					book(mc).freeze(ms);
				});
				context.waitTicks(2);
				context.takeScreenshot("book_turning_" + ms);
			}
			for (int[] size : new int[][]{{854, 480}, {1280, 720}, {2560, 1440}}) {
				context.getInput().resizeWindow(size[0], size[1]);
				context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(Part.JOURNEY)));
				context.waitTicks(20);
				context.takeScreenshot("book_size_" + size[1]);
			}
			context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		}
	}

	private static void travel(ClientGameTestContext context, TestServerContext server) {
		double[] start = on(server, p -> new double[]{p.getX(), p.getZ()});
		context.runOnClient(mc -> book(mc).turnTo(Part.MAP));
		context.waitTicks(40);
		// The third stone of the list, then the place where the button would be.
		click(context, false, 80, 46 + 2 * 16 + 8);
		context.waitTicks(3);
		click(context, false, 91, 187);
		context.waitTicks(60);
		check(moved(server, start) < 5, "Without the skill the book must not travel");
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof OpenBook), "The book must stay open");

		on(server, p -> {
			level(p, 40);
			return 0;
		});
		context.waitTicks(10);
		context.takeScreenshot("book_map_unlocked");
		int before = on(server, p -> p.experienceLevel);
		click(context, false, 91, 187);
		context.waitTicks(3);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc)) == null, "The travel button must close the book");
		context.waitTicks(110);
		double way = moved(server, start);
		check(way > 200, "The book did not take the player anywhere");
		int paid = before - on(server, p -> p.experienceLevel);
		check(paid > 0, "The trip must cost levels");
		check(on(server, p -> p.getCooldowns().isOnCooldown(new ItemStack(Runestones.TABLET))), "The book must rest together with the tablet");
		log("book: travelled " + Math.round(way) + " blocks for " + paid + " levels");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(Part.MAP)));
		context.waitTicks(40);
		context.takeScreenshot("book_map_resting");
		double[] there = on(server, p -> new double[]{p.getX(), p.getZ()});
		click(context, false, 80, 34 + 2 * 18 + 9);
		click(context, false, 91, 183);
		context.waitTicks(60);
		check(moved(server, there) < 5, "A resting book must not travel");
	}

	static double moved(TestServerContext server, double[] from) {
		return on(server, p -> Math.hypot(p.getX() - from[0], p.getZ() - from[1]));
	}

	static void level(ServerPlayer player, int exploration) {
		Skills.set(player, SkillData.EMPTY.withPassed(Skill.EXPLORATION, 4).withXp(Skill.EXPLORATION, Leveling.totalXpFor(exploration)));
	}

	private static boolean knows(ServerPlayer player, String recipe) {
		return player.getRecipeBook().contains(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("livingseasons", recipe)));
	}

	static OpenBook book(net.minecraft.client.Minecraft mc) {
		return (OpenBook) ClientCompat.screen(mc);
	}

	/** Clicks a place on one of the two pages. */
	static void click(ClientGameTestContext context, boolean left, int x, int y) {
		click(context, left, x, y, InputConstants.MOUSE_BUTTON_LEFT);
	}

	static void click(ClientGameTestContext context, boolean left, float x, float y, int button) {
		double[] at = context.computeOnClient(mc -> {
			double[] place = book(mc).screenPlace(left, x, y);
			double gui = mc.getWindow().getScreenWidth() / (double) ClientCompat.screen(mc).width;
			return new double[]{place[0] * gui, place[1] * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTick();
		context.getInput().pressMouse(button);
		context.waitTick();
	}
}
