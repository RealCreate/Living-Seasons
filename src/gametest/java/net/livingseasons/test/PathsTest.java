package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.skills.PathsScreen;
import net.livingseasons.client.skills.SkillsScreen;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.PathData;
import net.livingseasons.paths.PathGifts;
import net.livingseasons.paths.PathGoals;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.paths.PathQuests;
import net.livingseasons.paths.Paths;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.function.Function;

/** Paths: levels without end, the head start for old players, main path and perks, quests, gifts, and their page in the book. */
public class PathsTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		curve();
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
				"gamerule natural_health_regeneration false", "time set noon", "weather clear", "season set summer", "difficulty normal",
				"fill -16 " + (Y - 1) + " -16 16 " + (Y - 1) + " 16 stone", "tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(20);
			growing(server);
			quests(server);
			gifts(server);
			perks(context, server);
			trading(context, server);
			book(context, server);

			// For the next join: skills from before paths existed.
			on(server, p -> {
				p.removeAttached(Paths.DATA);
				p.removeAttached(PathQuests.LOG);
				Skills.set(p, SkillData.EMPTY.withPassed(Skill.MINING, 4).withPrestige(Skill.MINING, 1).withXp(Skill.MINING, 1000));
				return 0;
			});
		}
		try (TestSingleplayerContext sp = save.open()) {
			context.waitTicks(20);
			on(sp.getServer(), p -> {
				PathData d = Paths.data(p);
				check(d.xp(Path.SETTLER) == Leveling.totalXpFor(100) + 1000, "Old skills must count: " + d);
				check(d.waiting(Path.SETTLER) == 5 && d.waiting(Path.FIGHTER) == 0, "Five old gifts must wait, not " + d.waiting(Path.SETTLER));
				check(PathQuests.log(p).of(Path.TRADER).size() == 3, "Quests must be there");
				Paths.add(p, Path.TRADER, 500);
				return 0;
			});
		}
		try (TestSingleplayerContext sp = save.open()) {
			context.waitTicks(20);
			check(on(sp.getServer(), p -> Paths.data(p).xp(Path.TRADER)) == 500, "Paths must be saved, and the head start come only once");
		}
	}

	private static void curve() {
		for (int level : new int[]{1, 2, 3, 10, 57, 100, 1000, 20000}) {
			check(Path.levelFor(Path.total(level)) == level && Path.levelFor(Path.total(level + 1) - 1) == level, "Wrong curve at " + level);
			check(Path.total(level + 1) - Path.total(level) == Path.need(level), "Wrong step at " + level);
		}
		check(Path.FIGHTER.title(1).equals("Recruit") && Path.FIGHTER.title(50).equals("Legend") && Path.FIGHTER.title(75).equals("Legend III"), "Wrong titles");
		check(Path.FIGHTER.bonusAt(1) == 0 && Path.FIGHTER.bonusAt(5000) < Path.FIGHTER.bonus.most() && Path.FIGHTER.bonusAt(300) > Path.FIGHTER.bonusAt(299), "Wrong bonus");
		check(PathGoals.get("explorer/chests").text(1).equals("Open 1 chest") && PathGoals.get("trader/brew").text(4).equals("Brew 4 potions")
			&& PathGoals.get("explorer/places").text(2).equals("Find 2 new places"), "Wrong quest texts");
	}

	private static void growing(TestServerContext server) {
		on(server, p -> {
			check(PathQuests.log(p).open().size() == 15, "Three quests on each path");
			check(Paths.main(p) == null && Paths.title(p) == null, "No main path to begin with");
			long before = Paths.data(p).xp(Path.FIGHTER);
			Skills.addXp(p, Skill.SWORDS, 100);
			check(Paths.data(p).xp(Path.FIGHTER) - before == 100, "Skill XP must count");
			// A skill that waits for its trial takes nothing more, but its path does.
			Skills.set(p, SkillData.EMPTY.withXp(Skill.SWORDS, Leveling.totalXpFor(20)));
			int stuck = Skills.data(p).xp(Skill.SWORDS);
			Skills.addXp(p, Skill.SWORDS, 100);
			check(Skills.data(p).xp(Skill.SWORDS) == stuck && Paths.data(p).xp(Path.FIGHTER) - before == 200, "The path must go on");
			return 0;
		});
		server.runCommand("execute as @p run paths main fighter");
		on(server, p -> {
			long before = Paths.data(p).xp(Path.FIGHTER);
			long other = Paths.data(p).xp(Path.SETTLER);
			Skills.addXp(p, Skill.SWORDS, 100);
			Skills.addXp(p, Skill.MINING, 100);
			check(Paths.data(p).xp(Path.FIGHTER) - before == 150 && Paths.data(p).xp(Path.SETTLER) - other == 100, "The main path grows half as fast again, the others as before");
			check("Recruit".equals(Paths.title(p)) && p.getTabListDisplayName().getString().endsWith(", Recruit"), "The list of players must show the title");
			return 0;
		});
	}

	private static void quests(TestServerContext server) {
		on(server, p -> {
			// Whatever was drawn, doing it finishes it. Tries many, to see every kind of quest.
			for (Path path : Path.values()) {
				for (int round = 0; round < 40; round++) {
					PathQuests.Open quest = PathQuests.log(p).of(path).get(round % 3);
					PathGoals.Goal goal = quest.what();
					check(goal.path() == path && PathQuests.log(p).of(path).stream().map(PathQuests.Open::goal).distinct().count() == 3, "Three different quests of the path");
					String key = goal.keys().isEmpty() ? "" : goal.keys().iterator().next();
					PathQuests.happened(p, goal.event(), key, quest.amount() - quest.progress());
					check(PathQuests.log(p).of(path).get(round % 3).ready(), goal.id() + " must be done");
					long before = Paths.data(p).xp(path);
					run(p, "paths collect " + path.id + " " + (round % 3 + 1));
					check(Paths.data(p).xp(path) > before, goal.id() + " must pay");
					PathQuests.Open next = PathQuests.log(p).of(path).get(round % 3);
					check(!next.goal().equals(quest.goal()) && next.progress() == 0, "A new quest must come");
				}
			}
			PathQuests.Open open = PathQuests.log(p).of(Path.RIDER).get(0);
			if (!open.ready()) {
				run(p, "paths swap rider 1");
				PathQuests.Open swapped = PathQuests.log(p).of(Path.RIDER).get(0);
				check(!swapped.goal().equals(open.goal()), "Must swap");
				run(p, "paths swap rider 1");
				check(PathQuests.log(p).of(Path.RIDER).get(0).equals(swapped), "Only once a day");
			}
			return 0;
		});
		// Real things in the world.
		server.runCommand("item replace entity @p weapon.mainhand with iron_pickaxe");
		on(server, p -> {
			set(p, "settler/ores");
			p.level().setBlockAndUpdate(new BlockPos(0, Y, 3), Blocks.IRON_ORE.defaultBlockState());
			p.gameMode.destroyBlock(new BlockPos(0, Y, 3));
			check(progress(p) == 1, "Mining an ore must count");
			set(p, "fighter/undead");
			spawn(p, "husk").hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			check(progress(p) == 1, "Slaying a husk must count, once");
			spawn(p, "spider").hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			check(progress(p) == 1, "A spider is not undead");
			return 0;
		});
	}

	private static void gifts(TestServerContext server) {
		on(server, p -> {
			run(p, "paths set " + p.getScoreboardName() + " trader 1");
			run(p, "paths gifts trader");
			p.getInventory().clearContent();
			run(p, "paths set " + p.getScoreboardName() + " trader 10");
			check(Paths.data(p).waiting(Path.TRADER) == 9, "Nine gifts must wait, not " + Paths.data(p).waiting(Path.TRADER));
			run(p, "paths gifts trader");
			check(Paths.data(p).waiting(Path.TRADER) == 0 && p.getInventory().countItem(Items.DIAMOND) == 2, "Level 10 brings 2 diamonds");
			int before = p.getInventory().countItem(Items.DIAMOND);
			run(p, "paths gifts trader");
			check(p.getInventory().countItem(Items.DIAMOND) == before, "Only once");
			for (Path path : Path.values()) {
				for (int level = 2; level <= 300; level++) {
					for (ItemStack s : PathGifts.of(path, level, p.getUUID(), p.level().registryAccess())) {
						check(!s.isEmpty() && s.getCount() <= s.getMaxStackSize(), "Bad gift " + s + " at " + path + " " + level);
					}
				}
			}
			p.getInventory().clearContent();
			return 0;
		});
	}

	private static void main(ServerPlayer p, Path path, int level) {
		run(p, "paths main " + path.id);
		run(p, "paths set " + p.getScoreboardName() + " " + path.id + " " + level);
	}

	private static void perks(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(210); // until the Battle Rush of the quests is over
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			for (Path path : Path.values()) {
				run(p, "paths set " + p.getScoreboardName() + " " + path.id + " 1");
			}
			LivingEntity husk = spawn(p, "husk");
			float plain = Skills.modifyIncomingDamage(husk, p.damageSources().playerAttack(p), 10);
			main(p, Path.FIGHTER, 61);
			near(Skills.modifyIncomingDamage(husk, p.damageSources().playerAttack(p), 10) / plain, 1.125, "Half the bonus at level 61");
			for (int i = 0; i < 12; i++) {
				spawn(p, "husk").hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			}
			near(Skills.modifyIncomingDamage(husk, p.damageSources().playerAttack(p), 10) / plain, 1.125 * 1.2, "Battle Rush ends at 20%");
			check(p.getMaxHealth() == 26, "Champion's Heart gives 3 hearts, not " + p.getMaxHealth());
			p.setHealth(6);
			near(Skills.modifyIncomingDamage(p, p.damageSources().mobAttack(husk), 10), 8, "Last Stand");
			main(p, Path.SETTLER, 20);
			check(p.getMaxHealth() == 26 && Paths.has(p, PathPerk.LAST_STAND) && Paths.has(p, PathPerk.LONG_REACH) && !Paths.has(p, PathPerk.BOUNTIFUL_LAND), "Perks stay when the main path changes, and new ones come with levels");
			near(p.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), p.getAttributeBaseValue(Attributes.BLOCK_INTERACTION_RANGE) + 1, "Long Reach");
			run(p, "paths set " + p.getScoreboardName() + " fighter 39");
			check(p.getMaxHealth() == 20, "No Champion's Heart below level 40");
			p.setHealth(20);
			husk.discard();
			return 0;
		});
		// Digging has to be as fast on the screen as on the server.
		server.runCommand("item replace entity @p weapon.mainhand with iron_pickaxe");
		context.waitTicks(5);
		float there = on(server, p -> Blocks.STONE.defaultBlockState().getDestroyProgress(p, p.level(), new BlockPos(0, Y - 1, 0)));
		float here = context.computeOnClient(mc -> Blocks.STONE.defaultBlockState().getDestroyProgress(mc.player, mc.level, new BlockPos(0, Y - 1, 0)));
		near(here, there, "Tool speed on both sides");

		server.runCommand("summon horse 0.5 " + Y + " 0.5 {Tame:1b,equipment:{saddle:{id:\"saddle\"}},Health:10f,attributes:[{id:\"max_health\",base:20},{id:\"movement_speed\",base:0.2}]}");
		context.waitTicks(2);
		server.runCommand("execute as @p run ride @s mount @e[type=horse,limit=1]");
		on(server, p -> {
			main(p, Path.RIDER, 61);
			return 0;
		});
		context.waitTicks(90);
		on(server, p -> {
			LivingEntity horse = (LivingEntity) p.getVehicle();
			near(horse.getAttributeValue(Attributes.MOVEMENT_SPEED), 0.2 * 1.1, "Mount speed");
			check(horse.getHealth() >= 12, "Kind Hand must heal the horse: " + horse.getHealth());
			near(Skills.modifyIncomingDamage(horse, p.damageSources().generic(), 10), 7.5, "Steady Seat");
			p.stopRiding();
			horse.discard();
			return 0;
		});
	}

	private static void trading(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("summon wandering_trader 0.5 " + Y + " 2.5 {NoAI:1b}");
		on(server, p -> {
			main(p, Path.TRADER, 61);
			AbstractVillager trader = (AbstractVillager) find(p, "wandering_trader");
			trader.setTradingPlayer(p);
			set(p, "trader/spend");
			long before = Paths.data(p).xp(Path.TRADER);
			p.getInventory().clearContent();
			MerchantOffer offer = new MerchantOffer(new ItemCost(Items.EMERALD, 5), new ItemStack(Items.BREAD), 10000, 0, 0);
			for (int i = 0; i < 400; i++) {
				trader.notifyTrade(offer);
			}
			check(Paths.data(p).xp(Path.TRADER) - before == 400 * 21, "Every trade must count: " + (Paths.data(p).xp(Path.TRADER) - before));
			check(progress(p) > 0, "Emeralds spent must count");
			int tips = p.getInventory().countItem(Items.EMERALD);
			check(Math.abs(tips - 50) < 35, "About one trade in eight gives a tip at level 61, not " + tips + " in 400");
			trader.setTradingPlayer(null);
			trader.discard();
			p.getInventory().clearContent();
			return 0;
		});
		context.waitTicks(5);
	}

	// --- The book ---

	private static void book(ClientGameTestContext context, TestServerContext server) {
		String tooLong = context.computeOnClient(mc -> {
			StringBuilder out = new StringBuilder();
			for (PathGoals.Goal goal : PathGoals.all()) {
				for (int level : new int[]{1, 40, 120}) {
					for (int size = 0; size < 3; size++) {
						String text = goal.text(goal.amount(size, level));
						if (level >= goal.from() && mc.font.width(text) > 142) {
							out.append(text).append('\n');
						}
					}
				}
			}
			for (Path path : Path.values()) {
				for (int level = 1; level < 200; level += 10) {
					if (mc.font.width(path.title(level)) > 88) {
						out.append(path.title(level)).append('\n');
					}
				}
			}
			return out.toString();
		});
		check(tooLong.isEmpty(), "Too long for the book:\n" + tooLong);

		on(server, p -> {
			p.removeAttached(PathQuests.LOG);
			String me = p.getScoreboardName();
			int[] levels = {23, 14, 31, 8, 11};
			for (Path path : Path.values()) {
				run(p, "paths set " + me + " " + path.id + " " + levels[path.ordinal()]);
				run(p, "paths gifts " + path.id);
			}
			p.getInventory().clearContent();
			run(p, "paths main explorer");
			// Bars that are partly full.
			for (Path path : Path.values()) {
				Paths.add(p, path, 150 + 160 * path.ordinal());
			}
			run(p, "paths set " + me + " fighter 24");
			PathQuests.Open[] open = {
				new PathQuests.Open("fighter/slay", 0, 23, 21), new PathQuests.Open("fighter/far", 1, 23, 9), new PathQuests.Open("fighter/nether", 2, 23, 40),
				new PathQuests.Open("explorer/chests", 0, 14, 2), new PathQuests.Open("explorer/land", 1, 14, 11), new PathQuests.Open("explorer/places", 2, 14, 3),
				new PathQuests.Open("settler/harvest", 0, 31, 100), new PathQuests.Open("settler/ores", 1, 31, 12), new PathQuests.Open("settler/breed", 2, 31, 7),
				new PathQuests.Open("rider/tame", 0, 8, 0), new PathQuests.Open("rider/cart", 1, 8, 620), new PathQuests.Open("rider/saddle", 2, 8, 5),
				new PathQuests.Open("trader/carve", 0, 11, 1), new PathQuests.Open("trader/earn", 1, 11, 9), new PathQuests.Open("trader/caravan", 2, 11, 1)};
			p.setAttached(PathQuests.LOG, new PathQuests.Log(List.of(open), java.util.Map.of()));
			return 0;
		});
		context.waitTicks(10);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new SkillsScreen(null)));
		context.waitTicks(3);
		shot(context, "paths_from_skills");
		click(context, 20 + 112, 26);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof PathsScreen), "The heading must turn to the paths");
		for (Path path : Path.values()) {
			click(context, 100, 52 + path.ordinal() * 27);
			hover(context, 5, 5);
			shot(context, "paths_" + path.id);
		}
		click(context, 100, 52);
		hover(context, 217 + 139, 103);
		shot(context, "paths_tooltip_gift");
		hover(context, 217 + 17, 103);
		shot(context, "paths_tooltip_perk");
		hover(context, 28, 27);
		shot(context, "paths_tooltip_help");

		click(context, 217 + 139, 103);
		context.waitTicks(10);
		check(on(server, p -> Paths.data(p).waiting(Path.FIGHTER)) == 0, "A click must take the gift");
		click(context, 100, 189);
		context.waitTicks(10);
		check(on(server, Paths::main) == Path.FIGHTER, "The button must choose the main path");
		PathQuests.Open quest = on(server, p -> PathQuests.log(p).of(Path.FIGHTER).get(1));
		click(context, 217 + 80, 129 + 11 + 23 + 8);
		shot(context, "paths_swap_picked");
		context.waitTicks(5);
		check(on(server, p -> PathQuests.log(p).of(Path.FIGHTER).get(1)).equals(quest), "One click must not swap");
		click(context, 217 + 80, 129 + 11 + 23 + 8);
		context.waitTicks(10);
		check(!on(server, p -> PathQuests.log(p).of(Path.FIGHTER).get(1)).goal().equals(quest.goal()), "The second click must swap");
		click(context, 100, 52 + 27);
		click(context, 217 + 80, 129 + 11 + 8);
		context.waitTicks(10);
		check(!on(server, p -> PathQuests.log(p).of(Path.EXPLORER).getFirst()).goal().equals("explorer/chests") || !on(server, p -> PathQuests.log(p).of(Path.EXPLORER).getFirst()).ready(), "A click must take the reward");
		click(context, 20 + 53, 26);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof SkillsScreen), "And back to the skills");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	private static void shot(ClientGameTestContext context, String name) {
		TestCompat.clearToasts(context);
		context.takeScreenshot(name);
	}

	private static void hover(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			int w = mc.getWindow().getGuiScaledWidth();
			int h = mc.getWindow().getGuiScaledHeight();
			double scale = Math.min(1, Math.min((w - 4) / 400.0, (h - 4) / 228.0));
			double gui = mc.getWindow().getScreenWidth() / (double) w;
			return new double[]{((w - 400 * scale) / 2 + x * scale) * gui, ((h - 228 * scale) / 2 + y * scale) * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		hover(context, x, y);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	// --- Helpers ---

	/** Runs a command as the player, with the rights of an operator. */
	private static void run(ServerPlayer p, String command) {
		var server = p.level().getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(p).withPosition(p.position()).withSuppressedOutput(), command);
	}

	/** Makes one quest the first of its path, at level 1 and with nothing done. */
	private static void set(ServerPlayer p, String goal) {
		Path path = PathGoals.get(goal).path();
		PathQuests.Log log = PathQuests.log(p);
		var list = new java.util.ArrayList<>(log.open());
		list.set(path.ordinal() * 3, new PathQuests.Open(goal, 0, 1, 0));
		p.setAttached(PathQuests.LOG, new PathQuests.Log(list, log.swapped()));
		wanted = path;
	}

	private static Path wanted;

	private static int progress(ServerPlayer p) {
		return PathQuests.log(p).of(wanted).getFirst().progress();
	}

	private static LivingEntity spawn(ServerPlayer p, String type) {
		LivingEntity mob = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(type))
			.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		mob.snapTo(0.5, Y, 3.5);
		p.level().addFreshEntity(mob);
		return mob;
	}

	private static LivingEntity find(ServerPlayer p, String type) {
		return p.level().getEntitiesOfClass(LivingEntity.class, new AABB(-20, Y - 5, -20, 20, Y + 10, 20),
			e -> e.isAlive() && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(type)).getFirst();
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void near(double is, double wanted, String what) {
		check(Math.abs(is - wanted) < 0.01 * Math.max(1, wanted), what + ": " + is + " instead of " + wanted);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
