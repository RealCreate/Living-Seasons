package net.livingseasons.client.voice;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.LivingSeasons;
import net.livingseasons.caravans.CaravanTest;
import net.livingseasons.client.book.OpenBook;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.villagers.Towns;
import net.livingseasons.voice.VoiceBook;
import net.livingseasons.voice.Voices;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.locale.Language;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.Stats;

import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;

/**
 * The voice of the story on a real server with two players. Like MusicTest it needs a sound device, or ALSOFT_DRIVERS=null. The
 * times in the test are the real ones, so it takes a few minutes.
 */
public class VoiceTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if ("photos".equals(System.getenv("LS_PART"))) {
			photos(context);
			return;
		}
		sounds(context);
		Properties properties = new Properties();
		properties.setProperty("level-seed", "4242");
		properties.setProperty("online-mode", "false");
		properties.setProperty("spawn-protection", "0");
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
			try (TestDedicatedServerConnection connection = server.connect()) {
				for (String command : List.of("gamerule spawn_mobs false", "gamerule advance_time false", "time set 5000", "effect give @a resistance infinite 4 true")) {
					server.runCommand(command);
				}
				tells(context, "wake", 400);
				server.runCommand("gamemode creative @a");
				float loud = context.computeOnClient(mc -> mc.getMusicVolume());
				context.waitTicks(130);
				context.takeScreenshot("voice_subtitle");
				context.runOnClient(mc -> check(mc.getMusicVolume() < 0.5f * Math.max(loud, 0.2f), "the music does not go down"));
				System.out.println("[Voice] a new player is told how it began");

				// A second player, who hears nothing of mine.
				Bot friend = server.computeOnServer(s -> Bot.join(s, "Friend"));

				// The village waits until the voice is done.
				on(server, p -> Towns.found(p.level(), p.blockPosition(), 20));
				context.waitTicks(60);
				context.runOnClient(mc -> check("wake".equals(Narrator.telling()), "it interrupts itself"));
				silent(context);
				context.waitTicks(100);
				context.runOnClient(mc -> check(mc.getMusicVolume() > 0.9f * loud, "the music does not come back"));
				tells(context, "village", 600);
				System.out.println("[Voice] then the village");
				skip(context, server);

				// A hall is only talked about inside of it.
				on(server, p -> Deeds.event(p, "hall", "thorn", 1));
				context.waitTicks(200);
				context.runOnClient(mc -> check(Narrator.telling() == null, "it speaks of the hall outside of it: " + Narrator.telling()));

				// Not in the middle of a fight, except when it is won.
				server.runCommand("gamemode survival @a");
				server.runCommand("execute as @a[name=!Friend] at @s run summon zombie ~2 ~ ~ {NoAI:1b,PersistenceRequired:1b}");
				context.waitTicks(5);
				on(server, p -> Deeds.add(p, "runestones_woken", 1));
				for (int i = 0; i < 6; i++) {
					server.runCommand("execute as @a[name=!Friend] run damage @s 0.1 minecraft:mob_attack by @e[type=zombie,limit=1]");
					context.waitTicks(30);
					context.runOnClient(mc -> check(Narrator.telling() == null, "it speaks in a fight: " + Narrator.telling()));
				}
				on(server, p -> Deeds.event(p, "boss", "thorn_stag", 1));
				tells(context, "boss", 60);
				server.runCommand("kill @e[type=zombie]");
				skip(context, server);
				tells(context, "stone", 400);
				skip(context, server);
				System.out.println("[Voice] fights are left in peace");

				server.runCommand("execute as @a[name=!Friend] run army call");
				tells(context, "army", 20);
				server.runCommand("execute as @a[name=!Friend] run army stop");
				server.runCommand("gamemode creative @a");
				skip(context, server);
				server.runCommand("execute in minecraft:the_nether run tp @a[name=!Friend] 0 200 0");
				tells(context, "nether", 600);
				skip(context, server);
				server.runCommand("execute in minecraft:overworld run tp @a[name=!Friend] 0 200 0");
				System.out.println("[Voice] armies and the Nether");

				// Subtitles without the voice, and neither.
				context.runOnClient(mc -> {
					SeasonsConfig.INSTANCE.storyVoice = false;
					Narrator.tell("spring");
				});
				context.waitTicks(20);
				context.takeScreenshot("voice_only_subtitles");
				context.runOnClient(mc -> {
					check("spring".equals(Narrator.telling()), "no subtitles without the voice");
					SeasonsConfig.INSTANCE.storySubtitles = false;
					Narrator.tell("spring");
					check(Narrator.telling() == null, "it cannot be switched off");
					SeasonsConfig.INSTANCE.storyVoice = SeasonsConfig.INSTANCE.storySubtitles = true;
				});

				// In the book it can be heard again.
				context.waitTicks(20);
				context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(OpenBook.Part.STORY)));
				context.getInput().resizeWindow(1600, 900);
				context.waitTicks(60);
				context.takeScreenshot("voice_book");
				context.getInput().resizeWindow(854, 480);
				context.waitTicks(10);
				context.runOnClient(mc -> {
					String title = Language.getInstance().getOrDefault("livingseasons.voice.boss");
					var line = ClientCompat.screen(mc).children().stream().filter(c -> c instanceof AbstractButton b && b.getMessage().getString().equals(title)).findFirst();
					((AbstractButton) line.orElseThrow(() -> new AssertionError("the book has no line for it"))).onPress(new MouseButtonInfo(0, 0));
				});
				context.waitTicks(5);
				context.runOnClient(mc -> check("boss".equals(Narrator.telling()) && ClientCompat.screen(mc) == null, "the book does not tell it again"));
				context.runOnClient(mc -> Narrator.stop());

				server.runOnServer(s -> {
					check(!Voices.heard(friend.player(), "village") && Deeds.count(friend.player(), "voice") == 0, "the friend is told what I have done");
					ServerPlayer me = me(s.getPlayerList().getPlayers());
					check(Deeds.count(me, "kinds/voice") == 6, "it counts " + Deeds.count(me, "kinds/voice"));
					friend.leave();
				});
			}
			// Coming back: nothing is told twice.
			context.waitTicks(40);
			try (TestDedicatedServerConnection connection = server.connect()) {
				context.waitTicks(300);
				context.runOnClient(mc -> check(Narrator.telling() == null, "told again after coming back: " + Narrator.telling()));
				on(server, p -> check(Voices.heard(p, "wake") && Voices.heard(p, "army"), "what was heard is not saved"));
				context.runOnClient(mc -> check(Voices.heard(mc.player, "army"), "the book does not know what was heard"));

				// Someone with a long story behind them only hears how it began.
				on(server, p -> {
					p.getStats().setValue(p, Stats.CUSTOM.get(Stats.PLAY_TIME), 20 * 60 * 60);
					Voices.unheard(p);
				});
				tells(context, "wake", 100);
				on(server, p -> check(Voices.heard(p, "stone") && Voices.heard(p, "boss") && !Voices.heard(p, "end"), "an old player is told everything at once"));
			}
		} finally {
			SeasonsConfig.INSTANCE.storyVoice = SeasonsConfig.INSTANCE.storySubtitles = true;
		}
		System.out.println("[Voice] all passed");
	}

	/** Pictures for the guide, in a real village and out on the land. */
	private static void photos(ClientGameTestContext context) {
		WorldSettings settings = new WorldSettings();
		settings.villageRoads = true;
		WorldSettings.pick(settings);
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			var server = sp.getServer();
			for (String command : List.of("gamemode spectator @a", "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "voice @p forget")) {
				server.runCommand(command);
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(10));
			context.getInput().resizeWindow(1600, 900);
			Trip trip = CaravanTest.trip(context, server).back();
			String[][] scenes = {{"village", "spring 4", "2500", "0", "3", "0"}, {"winter", "winter 5", "11500", "40", "9", "1"}, {"army", "fall 5", "12400", "30", "6", "3"}};
			for (String[] scene : scenes) {
				server.runCommand("season set " + scene[1]);
				server.runCommand("time set " + scene[2]);
				double x = trip.from().x() + Integer.parseInt(scene[3]), y = trip.y()[0] + Integer.parseInt(scene[4]), z = trip.from().z() + Integer.parseInt(scene[3]);
				server.runCommand("tp @a " + x + " " + y + " " + z + (scene[3].equals("0") ? " 40 4" : " 135 12"));
				context.waitTicks(300);
				context.runOnClient(mc -> Narrator.tell(scene[0]));
				VoiceBook.Moment moment = VoiceBook.get(scene[0]);
				context.waitTicks(95 + (int) (moment.says().get(Integer.parseInt(scene[5])).from() * 20));
				TestCompat.clearToasts(context);
				context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
				context.waitTicks(8);
				context.takeScreenshot(TestScreenshotOptions.of("voice_photo_" + scene[0]).withSize(1600, 900));
				context.runOnClient(mc -> Narrator.stop());
			}
		}
	}

	/** Every moment has its words, its sound and its music. */
	private static void sounds(ClientGameTestContext context) {
		for (VoiceBook.Moment moment : VoiceBook.MOMENTS.values()) {
			context.runOnClient(mc -> {
				check(Language.getInstance().has("livingseasons.voice." + moment.id()), "no title for " + moment.id());
				for (int i = 1; i <= moment.says().size(); i++) {
					check(Language.getInstance().has("livingseasons.voice." + moment.id() + "." + i), "no words for " + moment.id() + " " + i);
				}
				check(mc.getSoundManager().getSoundEvent(LivingSeasons.id("music.story." + moment.bed())) != null, "no music for " + moment.id());
			});
			var sound = SimpleSoundInstance.forMusic(SoundEvent.createVariableRangeEvent(LivingSeasons.id("voice." + moment.id())));
			context.runOnClient(mc -> check(mc.getSoundManager().play(sound) != SoundEngine.PlayResult.NOT_STARTED, moment.id() + " does not start"));
			context.waitTicks(3);
			context.runOnClient(mc -> mc.getSoundManager().stop(sound));
		}
		System.out.println("[Voice] " + VoiceBook.MOMENTS.size() + " moments can be told");
	}

	private static void tells(ClientGameTestContext context, String id, int ticks) {
		try {
			context.waitFor(mc -> id.equals(Narrator.telling()), ticks);
		} catch (AssertionError e) {
			throw new AssertionError(id + " is not told, but " + context.computeOnClient(mc -> Narrator.telling()), e);
		}
	}

	private static void silent(ClientGameTestContext context) {
		context.waitFor(mc -> Narrator.telling() == null, 20 * 60);
	}

	/** Has heard enough of this one. */
	private static void skip(ClientGameTestContext context, TestDedicatedServerContext server) {
		context.runOnClient(mc -> Narrator.stop());
		on(server, Voices::hushed);
	}

	private static void on(TestDedicatedServerContext server, Consumer<ServerPlayer> what) {
		server.runOnServer(s -> what.accept(me(s.getPlayerList().getPlayers())));
	}

	private static ServerPlayer me(List<ServerPlayer> players) {
		return players.stream().filter(p -> !p.getPlainTextName().equals("Friend")).findFirst().orElseThrow();
	}

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError(what);
		}
	}
}
