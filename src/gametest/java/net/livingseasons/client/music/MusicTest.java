package net.livingseasons.client.music;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandConfig;
import net.livingseasons.client.mixin.BossOverlayAccessor;
import net.livingseasons.client.mixin.MusicManagerAccessor;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.music.Songs;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.villagers.Towns;
import net.minecraft.client.MusicToastDisplayState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.TreeMap;

/**
 * Our music on a real server with two players. The songs have to start for real, so the machine needs a sound device; without one
 * ALSOFT_DRIVERS=null makes a silent one.
 */
public class MusicTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.waitFor(mc -> Songs.THEME.equals(Band.playing(mc)), 1200);
		System.out.println("[Music] the menu begins with the theme");
		context.runOnClient(mc -> {
			mc.options.musicToast().set(MusicToastDisplayState.PAUSE_AND_TOAST);
			mc.getMusicManager().showNowPlayingToastIfNeeded();
			mc.gui.toastManager().showNowPlayingToast();
		});
		context.waitTicks(30);
		context.takeScreenshot("music_theme");
		songs(context);
		Properties properties = new Properties();
		properties.setProperty("level-seed", "4242");
		properties.setProperty("online-mode", "false");
		properties.setProperty("spawn-protection", "0");
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties); TestDedicatedServerConnection connection = server.connect()) {
			for (String command : List.of("gamemode creative @a", "gamerule spawn_mobs false", "gamerule advance_time false", "time set 5000", "tp @a 0 200 0")) {
				server.runCommand(command);
			}
			context.runOnClient(mc -> {
				StringBuilder lands = new StringBuilder();
				TreeMap<String, List<String>> table = new TreeMap<>();
				mc.level.registryAccess().lookupOrThrow(Registries.BIOME).listElements().forEach(b -> table.computeIfAbsent(Lands.of(b), k -> new ArrayList<>()).add(b.key().identifier().getPath()));
				table.forEach((land, biomes) -> {
					check(Songs.LANDS.contains(land), "no songs for " + land);
					lands.append("\n  ").append(land).append(": ").append(String.join(", ", biomes));
				});
				System.out.println("[Music] lands" + lands);
			});
			Bot friend = server.computeOnServer(s -> Bot.join(s, "Friend"));

			// The bars of the real ones: whatever they are called, their song has to be found.
			for (String foe : Songs.BATTLES.subList(0, 9)) {
				server.runCommand("summon livingseasons:" + foe + " 0 200 6 {NoAI:1b}");
				if (foe.startsWith("keeper")) {
					context.waitTicks(40);
				}
				boolean bar = false;
				for (int i = 0; i < 40 && !bar; i++) {
					context.waitTick();
					bar = context.computeOnClient(mc -> !((BossOverlayAccessor) mc.gui.hud.getBossOverlay()).livingseasons$events().isEmpty());
				}
				if (!bar) { // some only show it in their own place
					server.runCommand("bossbar add ls:test {\"translate\":\"entity.livingseasons." + foe + "\"}");
					server.runCommand("bossbar set ls:test players @a[name=!Friend]");
				}
				plays(context, Songs.BATTLE + foe);
				System.out.println("[Music] " + foe + (bar ? " by its own bar" : " by a bar with its name"));
				server.runCommand("bossbar remove ls:test");
				server.runCommand("kill @e[type=!player]");
				fades(context, Songs.BATTLE + foe);
			}
			server.runCommand("summon livingseasons:crystal_colossus 0 200 6 {NoAI:1b}");
			plays(context, Songs.BATTLE + "crystal_colossus");
			server.runOnServer(s -> Songs.onDeed(friend.player(), "boss", "thorn_stag"));
			context.waitTicks(10);
			plays(context, Songs.BATTLE + "crystal_colossus");
			// Whoever has won hears it, and the song comes at once.
			server.runOnServer(s -> Songs.onDeed(me(s.getPlayerList().getPlayers()), "kill", "crystal_colossus"));
			server.runCommand("kill @e[type=!player]");
			plays(context, Songs.VICTORY);
			context.runOnClient(mc -> mc.getMusicManager().stopPlaying());

			String[] bars = {"ender_dragon", "{\"translate\":\"entity.minecraft.ender_dragon\"}",
				"elder_dragon", "{\"text\":\"Smokey\",\"extra\":[\" · \",{\"translate\":\"livingseasons.dragon.kind.void\"}]}",
				"elder_dragon", "{\"text\":\"Smokey\",\"extra\":[\" · \",{\"translate\":\"livingseasons.elder.alpha\"}]}",
				"thorn_stag", "{\"translate\":\"livingseasons.boss.rank\",\"with\":[{\"translate\":\"entity.livingseasons.thorn_stag\"},\"II\"]}"};
			for (int i = 0; i < bars.length; i += 2) {
				server.runCommand("bossbar add ls:test " + bars[i + 1]);
				server.runCommand("bossbar set ls:test players @a[name=!Friend]");
				plays(context, Songs.BATTLE + bars[i]);
				server.runCommand("bossbar remove ls:test");
				context.runOnClient(mc -> mc.getMusicManager().stopPlaying());
			}
			int warning = BandConfig.INSTANCE.armyWarning;
			BandConfig.INSTANCE.armyWarning = 4;
			army(context, server, false);
			army(context, server, true);
			BandConfig.INSTANCE.armyWarning = warning;

			// A village: its song on arrival, for the one who is there, and not again right after.
			context.runOnClient(mc -> mc.getMusicManager().stopPlaying());
			server.runOnServer(s -> Towns.found(s.overworld(), me(s.getPlayerList().getPlayers()).blockPosition(), 20));
			plays(context, Songs.VILLAGE);
			context.runOnClient(mc -> {
				mc.getMusicManager().stopPlaying();
				check(mc.getSituationalMusic().maxDelay() > 60, "the village song comes again at once");
			});
			server.runCommand("tp @a 400 200 400");
			context.waitTicks(60);

			// On the land both take turns, and nothing cuts a song off.
			int[] count = new int[2];
			context.runOnClient(mc -> {
				for (int i = 0; i < 400; i++) {
					var next = mc.getSituationalMusic();
					Band.begins(mc, next);
					count[next.sound().value().location().getNamespace().equals(LivingSeasons.MOD_ID) ? 0 : 1]++;
					check(!next.replaceCurrentMusic(), "a song for a land cuts off another");
				}
			});
			System.out.println("[Music] ours " + count[0] + ", Minecraft's " + count[1]);
			check(count[0] > 150 && count[1] > 150, "they do not take turns");
			context.runOnClient(mc -> {
				SeasonsConfig.INSTANCE.ownMusic = false;
				for (int i = 0; i < 20; i++) {
					check(!mc.getSituationalMusic().sound().value().location().getNamespace().equals(LivingSeasons.MOD_ID), "it cannot be switched off");
				}
				SeasonsConfig.INSTANCE.ownMusic = true;
			});

			// Quieter while somebody speaks, and it goes on.
			server.runCommand("bossbar add ls:test {\"translate\":\"entity.livingseasons.thorn_stag\"}");
			server.runCommand("bossbar set ls:test players @a[name=!Friend]");
			plays(context, Songs.BATTLE + "thorn_stag");
			context.runOnClient(mc -> Band.hush(0.05f));
			context.waitTicks(300);
			context.runOnClient(mc -> check(mc.getMusicVolume() < 0.06f && (Songs.BATTLE + "thorn_stag").equals(Band.playing(mc)), "hushed music stops"));
			context.runOnClient(mc -> Band.hush(1));
			server.runCommand("bossbar remove ls:test");

			server.runOnServer(s -> {
				ServerPlayer p = me(s.getPlayerList().getPlayers());
				System.out.println("[Music] heard: battles " + Deeds.count(p, "kinds/song_battle") + ", lands " + Deeds.count(p, "kinds/song_land") + ", village " + Deeds.count(p, "song/village"));
				check(Deeds.count(p, "kinds/song_battle") == Songs.BATTLES.size(), "battle songs do not count");
				check(Deeds.count(p, "song/village") > 0 && Deeds.count(p, "kinds/song_land") > 0, "songs do not count");
				check(Deeds.count(friend.player(), "song_battle") == 0, "the friend is told of songs that they do not hear");
				friend.leave();
			});
		} finally {
			SeasonsConfig.INSTANCE.ownMusic = true;
		}
		System.out.println("[Music] all passed");
	}

	/** Every song is there, can be played and has a name. */
	private static void songs(ClientGameTestContext context) {
		var ids = context.computeOnClient(mc -> mc.getSoundManager().getAvailableSounds().stream()
			.filter(id -> id.getNamespace().equals(LivingSeasons.MOD_ID) && id.getPath().startsWith("music.")).toList());
		for (var id : ids) {
			var sound = SimpleSoundInstance.forMusic(SoundEvent.createVariableRangeEvent(id));
			context.runOnClient(mc -> check(mc.getSoundManager().play(sound) != SoundEngine.PlayResult.NOT_STARTED, id + " does not start"));
			context.waitTicks(3);
			context.runOnClient(mc -> mc.getSoundManager().stop(sound));
			context.waitTicks(2);
		}
		context.runOnClient(mc -> {
			for (String land : Songs.LANDS) {
				check(mc.getSoundManager().getSoundEvent(LivingSeasons.id("music." + land)) != null, "nothing for " + land);
			}
			for (String foe : Songs.BATTLES) {
				check(mc.getSoundManager().getSoundEvent(LivingSeasons.id("music." + Songs.BATTLE + foe)) != null, "nothing for " + foe);
			}
		});
		System.out.println("[Music] " + ids.size() + " kinds of music start");
	}

	private static void army(ClientGameTestContext context, TestDedicatedServerContext server, boolean warlord) {
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a resistance infinite 4 true");
		server.runCommand("execute as @a[name=!Friend] at @s run fill ~-3 199 ~-3 ~3 199 ~3 stone");
		server.runCommand("execute as @a[name=!Friend] run army call" + (warlord ? " warlord" : ""));
		context.waitFor(mc -> !((BossOverlayAccessor) mc.gui.hud.getBossOverlay()).livingseasons$events().isEmpty(), 100);
		context.waitTicks(5);
		context.runOnClient(mc -> check(!(Songs.BATTLE + "army").equals(Band.playing(mc)), "the march plays before the army is there"));
		context.waitFor(mc -> (Songs.BATTLE + (warlord ? "warlord" : "army")).equals(Band.playing(mc)), 20 * 90);
		System.out.println("[Music] " + (warlord ? "warlord" : "army") + ": " + context.computeOnClient(mc -> ((BossOverlayAccessor) mc.gui.hud.getBossOverlay()).livingseasons$events().values().iterator().next().getName().getString()));
		server.runCommand("execute as @a[name=!Friend] run army stop");
		server.runCommand("kill @e[type=!player]");
		context.waitFor(mc -> ((BossOverlayAccessor) mc.gui.hud.getBossOverlay()).livingseasons$events().isEmpty(), 200);
		context.waitTicks(5);
		context.waitTicks(5);
		context.runOnClient(mc -> mc.getMusicManager().stopPlaying());
	}

	private static ServerPlayer me(List<ServerPlayer> players) {
		return players.stream().filter(p -> !p.getPlainTextName().equals("Friend")).findFirst().orElseThrow();
	}

	private static void plays(ClientGameTestContext context, String song) {
		try {
			context.waitFor(mc -> song.equals(Band.playing(mc)), 120);
		} catch (AssertionError e) {
			throw new AssertionError(song + " does not play, but " + context.computeOnClient(Band::playing), e);
		}
		context.runOnClient(mc -> {
			String key = mc.getMusicManager().getCurrentMusicTranslationKey().replace('/', '.');
			check(Language.getInstance().has(key), "no name for " + key);
		});
	}

	private static void fades(ClientGameTestContext context, String song) {
		context.waitTicks(20);
		context.runOnClient(mc -> check(mc.getMusicVolume() == 0 || !song.equals(Band.playing(mc)), song + " does not fade"));
		context.runOnClient(mc -> mc.getMusicManager().stopPlaying());
	}

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError(what);
		}
	}
}
