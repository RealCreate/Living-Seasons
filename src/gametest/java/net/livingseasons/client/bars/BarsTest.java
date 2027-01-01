package net.livingseasons.client.bars;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.band.BandConfig;
import net.livingseasons.bars.BarPayload;
import net.livingseasons.bosses.BossCalls;
import net.livingseasons.bosses.SeasonBoss;
import net.livingseasons.client.mixin.BossOverlayAccessor;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.end.CrystalColossus;
import net.livingseasons.end.Shardling;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.warband.Marauder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Properties;
import java.util.function.Predicate;

/** The boss bars on a real server with two players. LS_PART: looks, helpers or army. The keepers are in HallTest, the Ender Dragon in DragonFightTest. */
public class BarsTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		Properties properties = new Properties();
		properties.setProperty("level-seed", "4242");
		properties.setProperty("online-mode", "false");
		properties.setProperty("spawn-protection", "0");
		context.runOnClient(mc -> mc.options.renderDistance().set(6));
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> mc.options.guiScale().set(3));
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties); TestDedicatedServerConnection connection = server.connect()) {
			for (String c : List.of("gamerule send_command_feedback false", "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "weather clear", "time set 5000", "difficulty normal",
				"gamemode survival @a", "effect give @a resistance infinite 4 true", "effect give @a fire_resistance infinite 0 true", "execute in overworld run forceload add -32 -32 32 32", "fill -24 199 -24 24 199 24 stone", "tp @a 0 200 -14 0 5")) {
				server.runCommand(c);
			}
			context.waitTicks(200);
			if ("looks".matches(PART)) {
				looks(context, server);
			}
			if ("helpers".matches(PART)) {
				helpers(context, server);
			}
			if ("army".matches(PART)) {
				army(context, server);
			}
		} finally {
			SeasonsConfig.INSTANCE.bossBars = true;
		}
		System.out.println("[Bars] all passed");
	}

	private static String clan(String house, String words) {
		return "{\"translate\":\"livingseasons.army." + words + "\",\"with\":[{\"translate\":\"livingseasons.army." + house + "\"},\"2\",\"4\",\"85\"]";
	}

	private static void looks(ClientGameTestContext context, TestDedicatedServerContext server) {
		String[][] pictures = {
			{"thorn_stag", "{\"translate\":\"livingseasons.boss.rank\",\"with\":[{\"translate\":\"entity.livingseasons.thorn_stag\"},\"II\"]}"},
			{"elder_dragon_bloom", "{\"text\":\"Smokey\",\"extra\":[\" · \",{\"translate\":\"livingseasons.dragon.kind.bloom\"}]}"},
			{"elder_dragon_alpha", "{\"text\":\"Elder Dragon\",\"extra\":[\" · \",{\"translate\":\"livingseasons.elder.alpha\"}]}"},
			{"army_frost", clan("frost", "coming") + "}"},
			{"warlord_hollow", clan("hollow", "gate") + ",\"extra\":[{\"translate\":\"livingseasons.army.led\",\"fallback\":\"\"}]}"},
			{"keeper_closed", "{\"translate\":\"entity.livingseasons.keeper_closed\"}", "army_cinder", clan("cinder", "wave") + "}", "", "{\"text\":\"Raid\"}", "elder_dragon_sun", "{\"translate\":\"livingseasons.dragon.kind.sun\"}"},
		};
		for (String[] set : pictures) {
			for (int i = 0; i < set.length; i += 2) {
				server.runCommand("bossbar add ls:b" + i + " " + set[i + 1]);
				server.runCommand("bossbar set ls:b" + i + " value " + (80 - i * 8));
				server.runCommand("bossbar set ls:b" + i + " players @a");
				context.waitTicks(3);
			}
			context.waitTicks(20);
			context.runOnClient(mc -> {
				int i = 0;
				for (LerpingBossEvent bar : bars(mc)) {
					String look = BossBars.look(bar.getName());
					check(set[i].equals(look == null ? "" : look), set[i] + " looks like " + look);
					i += 2;
				}
				check(i == set.length, "bars are missing");
			});
			server.runCommand("bossbar set ls:b0 value 60");
			context.waitTicks(6);
			shot(context, "bars_look_" + set[0]);
			for (int i = 0; i < set.length; i += 2) {
				server.runCommand("bossbar remove ls:b" + i);
			}
			context.waitTicks(5);
		}
		server.runCommand("bossbar add ls:b0 {\"translate\":\"entity.livingseasons.thorn_stag\"}");
		server.runCommand("bossbar set ls:b0 players @a");
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.bossBars = false);
		context.waitTicks(10);
		shot(context, "bars_off");
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.bossBars = true);
		server.runCommand("bossbar remove ls:b0");
		System.out.println("[Bars] looks passed");
	}

	private static void helpers(ClientGameTestContext context, TestDedicatedServerContext server) {
		Bot friend = server.computeOnServer(s -> Bot.join(s, "Friend"));
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a resistance infinite 4 true");
		server.runCommand("tp Friend 6 200 -10");
		// The colossus: nothing hurts it until the last shardling is gone.
		server.runCommand("summon livingseasons:crystal_colossus 0 200 6");
		wait(context, mc -> bars(mc).size() == 1, "no bar for the colossus");
		context.waitTicks(20);
		check(context.computeOnClient(mc -> one(mc) == null || one(mc).groups().isEmpty()), "helpers before it has called any");
		server.runOnServer(s -> {
			CrystalColossus c = all(s, CrystalColossus.class).getFirst();
			c.setHealth(c.getMaxHealth() * 0.6f);
		});
		wait(context, mc -> one(mc) != null && one(mc).closed() && one(mc).groups().size() == 1, "the bar of the colossus does not close");
		int called = server.computeOnServer(s -> all(s, Shardling.class).size());
		check(context.computeOnClient(mc -> one(mc).groups().getFirst().alive()) == called && called >= 5, "not all shardlings have a mark");
		server.runOnServer(s -> all(s, Shardling.class).subList(0, 2).forEach(Entity::discard));
		wait(context, mc -> one(mc).groups().getFirst().alive() == called - 2 && one(mc).groups().getFirst().total() == called, "fallen shardlings keep their light");
		shot(context, "bars_colossus");
		// Whoever was away sees the marks again.
		server.runCommand("execute as @a[name=!Friend] run tp @s 0 200 600");
		wait(context, mc -> bars(mc).isEmpty(), "the bar stays with somebody far away");
		server.runCommand("execute as @a[name=!Friend] run tp @s 0 200 -14 0 5");
		wait(context, mc -> bars(mc).size() == 1 && one(mc) != null && one(mc).groups().size() == 1, "no marks after coming back");
		server.runOnServer(s -> all(s, Shardling.class).forEach(Entity::discard));
		wait(context, mc -> one(mc).groups().getFirst().alive() == 0, "the last shardling");
		wait(context, mc -> !one(mc).closed() && one(mc).groups().isEmpty(), "the marks of the fallen stay for ever");
		server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(p ->
			check(Deeds.count(p, "helpers_out/shardling") == 1, p.getPlainTextName() + " has " + Deeds.count(p, "helpers_out/shardling") + " calls beaten")));
		clear(context, server);
		System.out.println("[Bars] colossus passed");

		// Two season bosses at once, and none shows the helpers of the other.
		server.runCommand("summon livingseasons:thorn_stag -4 200 6");
		server.runCommand("summon livingseasons:hollow_reaper 6 200 8");
		wait(context, mc -> bars(mc).size() == 2, "two bosses, but not two bars");
		server.runOnServer(s -> {
			for (SeasonBoss boss : all(s, SeasonBoss.class)) {
				if (boss.kind.id.equals("thorn_stag")) {
					BossCalls.flowers(boss, 3);
				} else {
					BossCalls.turkeys(boss, 5);
				}
			}
		});
		wait(context, mc -> shows(mc, "thorn_stag", 0, 3, false) && shows(mc, "hollow_reaper", 1, 5, false), "flowers and turkeys");
		server.runOnServer(s -> BossCalls.cut(s.overworld(), all(s, SeasonBoss.class).stream().filter(b -> b.kind.id.equals("thorn_stag")).findFirst().orElseThrow()));
		wait(context, mc -> shows(mc, "thorn_stag", 0, 2, true), "a flower that was cut");
		shot(context, "bars_two_bosses");
		clear(context, server);
		server.runOnServer(s -> friend.leave());
		System.out.println("[Bars] season bosses passed");
	}

	private static void army(ClientGameTestContext context, TestDedicatedServerContext server) {
		BandConfig.INSTANCE.armyWarning = 4;
		server.runCommand("execute as @a run army call warlord");
		wait(context, mc -> bars(mc).size() == 1, "no bar for the army");
		check(context.computeOnClient(mc -> one(mc) == null || one(mc).groups().isEmpty()), "marks before the army is there");
		context.waitTicks(10);
		shot(context, "bars_army_coming");
		wait(context, mc -> one(mc) != null && !one(mc).groups().isEmpty(), "the raiders have no marks");
		for (int wave = 0; wave < 8 && !context.computeOnClient(mc -> bars(mc).isEmpty()); wave++) {
			int size = server.computeOnServer(s -> all(s, Marauder.class).size());
			int marks = context.computeOnClient(mc -> one(mc).groups().stream().mapToInt(BarPayload.Group::alive).sum());
			System.out.println("[Bars] wave " + wave + ": " + size + " raiders, " + marks + " marks, " + context.computeOnClient(mc -> one(mc).groups()));
			check(size == marks, size + " raiders, but " + marks + " marks");
			server.runOnServer(s -> all(s, Marauder.class).subList(0, size / 3).forEach(Entity::discard));
			wait(context, mc -> one(mc).groups().stream().mapToInt(BarPayload.Group::alive).sum() == size - size / 3, "fallen raiders");
			context.waitTicks(10);
			shot(context, "bars_army_" + wave);
			server.runOnServer(s -> all(s, Marauder.class).forEach(Entity::discard));
			wait(context, mc -> bars(mc).isEmpty() || one(mc).groups().stream().allMatch(g -> g.alive() == 0), "the last raiders");
			for (int i = 0; i < 60 && context.computeOnClient(mc -> !bars(mc).isEmpty() && one(mc).groups().stream().allMatch(g -> g.alive() == 0)); i++) {
				context.waitTicks(10);
			}
		}
		check(context.computeOnClient(mc -> bars(mc).isEmpty()), "the army does not end");
		server.runOnServer(s -> check(Deeds.count(s.getPlayerList().getPlayers().getFirst(), "helpers_out/warlord") == 1, "the warlord does not count"));
		System.out.println("[Bars] army passed");
	}

	// --- Helpers ---

	private static List<LerpingBossEvent> bars(Minecraft mc) {
		return List.copyOf(((BossOverlayAccessor) mc.gui.hud.getBossOverlay()).livingseasons$events().values());
	}

	/** What the first bar tells about helpers. */
	private static BarPayload one(Minecraft mc) {
		return bars(mc).isEmpty() ? null : BossBars.helpers(bars(mc).getFirst().getId());
	}

	private static boolean shows(Minecraft mc, String look, int helper, int alive, boolean fallen) {
		return bars(mc).stream().filter(b -> look.equals(BossBars.look(b.getName()))).map(b -> BossBars.helpers(b.getId()))
			.anyMatch(p -> p != null && p.groups().size() == 1 && p.groups().getFirst().helper() == helper && p.groups().getFirst().alive() >= alive
				&& (!fallen || p.groups().getFirst().total() > p.groups().getFirst().alive()));
	}

	private static <T extends Entity> List<T> all(MinecraftServer s, Class<T> type) {
		return List.copyOf(s.overworld().getEntitiesOfClass(type, new AABB(-300, -64, -300, 300, 320, 300), Entity::isAlive));
	}

	private static void clear(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runOnServer(s -> all(s, Entity.class).stream().filter(e -> !(e instanceof ServerPlayer)).forEach(Entity::discard));
		wait(context, mc -> bars(mc).isEmpty(), "bars stay");
	}

	private static void wait(ClientGameTestContext context, Predicate<Minecraft> until, String what) {
		try {
			context.waitFor(until::test, 200);
		} catch (AssertionError e) {
			throw new AssertionError(what + ": " + context.computeOnClient(mc -> bars(mc).stream().map(b -> b.getName().getString() + " " + BossBars.helpers(b.getId())).toList()), e);
		}
	}

	private static void shot(ClientGameTestContext context, String name) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1920, 1080));
	}

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError(what);
		}
	}
}
