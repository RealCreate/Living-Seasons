package net.livingseasons.challenges;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.challenges.Challenge.Slot;
import net.livingseasons.challenges.ChallengeLog.Open;
import net.livingseasons.client.book.OpenBook;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.danger.Fights;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.Paths;
import net.livingseasons.season.Season;
import net.livingseasons.test.SmokeTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Season challenges: three in every season, others next year, what counts for them, what they pay, the swap, and their pages in the book. */
public class ChallengesTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		list();
		context.getInput().resizeWindow(1920, 1080);
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set noon", "weather clear",
				"season set spring", "difficulty normal", "fill -16 " + (Y - 1) + " -16 16 " + (Y - 1) + " 16 stone", "tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(110);
			context.takeScreenshot("challenges_card");
			years(context, server);
			everyOne(server);
			world(server);
			rewards(context, server);
			book(context, server);
		}
		try (TestSingleplayerContext sp = save.open()) {
			context.waitTicks(110);
			on(sp.getServer(), p -> {
				ChallengeLog log = Challenges.log(p);
				check(log.which() == Season.WINTER && log.full() == 1 && log.isFull(), "Must be saved: " + log);
				return 0;
			});
		}
	}

	private static void list() {
		Language words = Language.getInstance();
		for (Season season : Season.values()) {
			for (Slot slot : Slot.values()) {
				check(Challenge.all().stream().filter(c -> c.season() == season && c.slot() == slot).count() == 4, "Four for " + season + " " + slot);
			}
		}
		for (Challenge c : Challenge.all()) {
			check(words.has(c.text()), "No text for " + c.id());
			check(c.amount(0) >= 2 || c.unit() == Challenge.Unit.TIME, c.id() + " reads as one thing");
			check(c.amount(2) >= c.amount(1) && c.amount(1) > c.amount(0), c.id() + " must grow");
		}
	}

	/** Eight years: always three, and nothing comes back for four years. */
	private static void years(ClientGameTestContext context, TestServerContext server) {
		List<Set<String>> seen = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			seen.add(new HashSet<>());
		}
		for (int year = 0; year < 4; year++) {
			for (Season season : Season.values()) {
				server.runCommand("season set " + season.id());
				context.waitTicks(21);
				on(server, p -> {
					ChallengeLog log = Challenges.log(p);
					check(log.which() == season && log.open().size() == 3 && log.rank() == 0, "Three for " + season + ": " + log);
					for (Open open : log.open()) {
						check(seen.get(season.ordinal()).add(open.id()), open.id() + " came back too soon");
						check(open.what().season() == season, open.id() + " in " + season);
					}
					return 0;
				});
			}
		}
		check(seen.stream().allMatch(s -> s.size() == 12), "All of them must come up");
	}

	private static void put(ServerPlayer p, Challenge c) {
		ChallengeLog log = Challenges.log(p);
		p.setAttached(Challenges.LOG, new ChallengeLog(log.season(), log.name(), 0, List.of(new Open(c.id(), 0, List.of())), false, 0, 0, 0));
	}

	private static int progress(ServerPlayer p) {
		return Challenges.log(p).open().getFirst().progress();
	}

	/** Each can be finished with what it asks for, and not with less. */
	private static void everyOne(TestServerContext server) {
		on(server, p -> {
			for (Challenge c : Challenge.all()) {
				put(p, c);
				int amount = c.amount(0);
				String key = c.keys().isEmpty() ? "a" : c.keys().iterator().next();
				for (int i = 1; i <= amount; i++) {
					check(!Challenges.log(p).open().getFirst().isDone(0), c.id() + " too early");
					Challenges.happened(p, c.stat(), key, 1);
					if (c.unit() == Challenge.Unit.KINDS) {
						Challenges.happened(p, c.stat(), key, 1);
						check(progress(p) == i, c.id() + " must not count the same twice");
						key = "kind" + i;
					}
				}
				check(Challenges.log(p).isFull() && Challenges.log(p).done() == 1, c.id() + " must be done: " + Challenges.log(p));
				if (!c.keys().isEmpty()) {
					put(p, c);
					Challenges.happened(p, c.stat(), "chicken", 5);
					check(progress(p) == 0, c.id() + " counts anything");
				}
			}
			p.getInventory().clearContent();
			return 0;
		});
	}

	private static LivingEntity spawn(ServerPlayer p, String type) {
		LivingEntity e = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(type)).create(p.level(), EntitySpawnReason.COMMAND);
		e.snapTo(3.5, Y, 3.5);
		p.level().addFreshEntity(e);
		return e;
	}

	/** Real things in the world. */
	private static void world(TestServerContext server) {
		server.runCommand("item replace entity @p weapon.mainhand with iron_pickaxe");
		on(server, p -> {
			put(p, Challenge.get("winter/ores"));
			p.level().setBlockAndUpdate(new BlockPos(0, Y, 3), Blocks.IRON_ORE.defaultBlockState());
			p.gameMode.destroyBlock(new BlockPos(0, Y, 3));
			check(progress(p) == 1, "Mining an ore must count once, not " + progress(p));
			put(p, Challenge.get("winter/undead"));
			LivingEntity farmed = spawn(p, "zombie");
			Fights.setFought(farmed, -1);
			farmed.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			check(progress(p) == 0, "A zombie in a farm must not count");
			LivingEntity fought = spawn(p, "zombie");
			Fights.setFought(fought, 0);
			fought.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			check(progress(p) == 1, "A zombie in a real fight must count once, not " + progress(p));
			put(p, Challenge.get("fall/trees"));
			Deeds.event(p, "fell", "oak", 1);
			check(progress(p) == 1, "A tree must count once, not " + progress(p));
			put(p, Challenge.get("fall/rain"));
			Deeds.add(p, "rain", 1);
			check(progress(p) == 1, "Rain must count once");
			return 0;
		});
	}

	private static void rewards(ClientGameTestContext context, TestServerContext server) {
		// All those challenges brought the player far along the paths. Back to the beginning, for the smallest rewards.
		on(server, p -> {
			check(Paths.data(p).level(Path.EXPLORER) > 1, "Challenges must bring path XP");
			for (Path path : Path.values()) {
				run(p, "paths set " + p.getScoreboardName() + " " + path.id + " 1");
			}
			p.removeAttached(Deeds.TALLY); // or the fiftieth would bring diamonds of its own
			return 0;
		});
		server.runCommand("season set summer");
		context.waitTicks(21);
		server.runCommand("season set winter");
		context.waitTicks(21);
		on(server, p -> {
			p.getInventory().clearContent();
			ChallengeLog log = Challenges.log(p);
			check(Challenges.swap(p, 1), "Must swap");
			check(!Challenges.log(p).open().get(1).id().equals(log.open().get(1).id()) && !Challenges.swap(p, 0), "Another one, and only once a season");
			run(p, "challenges finish 1");
			check(p.getInventory().countItem(Items.EMERALD) == 6 && p.getInventory().countItem(Items.GOLDEN_CARROT) == 6, "The first must pay: " + p.getInventory().countItem(Items.EMERALD));
			check(Deeds.count(p, "challenge") > 0 && p.getInventory().countItem(Items.DIAMOND) == 0, "Nothing big yet");
			return 0;
		});
	}

	private static void book(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			ChallengeLog log = Challenges.log(p);
			Open open = log.open().get(1);
			p.setAttached(Challenges.LOG, log.with(1, new Open(open.id(), open.what().amount(0) / 2, List.of())));
			return 0;
		});
		context.waitTicks(120);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(OpenBook.Part.JOURNEY)));
		context.waitTicks(40);
		context.getInput().scroll(-1);
		context.waitTicks(40);
		on(server, p -> {
			ChallengeLog log = Challenges.log(p);
			p.setAttached(Challenges.LOG, new ChallengeLog(log.season(), log.name(), 0, log.open(), false, 7, 0, 0)); // may be swapped again
			return 0;
		});
		context.runOnClient(mc -> mc.gui.toastManager().clear());
		context.waitTicks(5);
		context.takeScreenshot("challenges_book");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		on(server, p -> {
			run(p, "challenges finish 2");
			run(p, "challenges finish 3");
			check(p.getInventory().countItem(Items.DIAMOND) == 2 && p.getInventory().countItem(Items.EMERALD) == 18, "All three must pay more");
			check(Challenges.log(p).full() == 1 && Deeds.count(p, "challenge_season@winter") == 1, "A full season must count");
			run(p, "challenges finish 3");
			check(p.getInventory().countItem(Items.DIAMOND) == 2, "Only once");
			return 0;
		});
		context.waitTicks(30);
		context.takeScreenshot("challenges_done");
	}

	private static void run(ServerPlayer p, String command) {
		var server = p.level().getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(p).withPosition(p.position()).withSuppressedOutput(), command);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> work) {
		return server.computeOnServer(s -> work.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError(what);
		}
	}
}
