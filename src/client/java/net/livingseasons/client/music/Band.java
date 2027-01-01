package net.livingseasons.client.music;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.mixin.BossOverlayAccessor;
import net.livingseasons.client.mixin.MusicManagerAccessor;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.music.HeardPayload;
import net.livingseasons.music.MusicPayload;
import net.livingseasons.music.Songs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.Musics;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Says what Minecraft's own music player plays next. Battles come first, then a village one has just come to, then the land:
 * there our songs and Minecraft's take turns. Volume, pauses and the name of the song on screen stay Minecraft's.
 */
public final class Band {
	/** A village plays its song on arrival, but not again for this many ticks. */
	private static final int VILLAGE_REST = 20 * 60 * 15;
	private static final RandomSource RANDOM = RandomSource.create();

	/** Whether the next song for a land or the menu is ours. The very first one in the menu is the theme. */
	private static boolean ours = true;
	private static @Nullable String battle;
	private static String cue = "";
	private static int cueLeft, sinceVillage = VILLAGE_REST;
	private static boolean village;
	private static float hush = 1;

	private Band() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(MusicPayload.TYPE, (payload, context) -> {
			village = payload.village();
			if (!payload.cue().isEmpty()) {
				cue = payload.cue();
				cueLeft = 20 * 30;
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			village = false;
			battle = null;
			hush = 1;
			cue = "";
			sinceVillage = VILLAGE_REST;
		}));
		ClientTickEvents.END_CLIENT_TICK.register(Band::tick);
	}

	private static void tick(Minecraft mc) {
		battle = mc.player == null ? null : battle(mc);
		sinceVillage++;
		if (cueLeft > 0 && --cueLeft == 0) {
			cue = "";
		}
	}

	private static boolean on() {
		return SeasonsConfig.INSTANCE.ownMusic;
	}

	// --- What Minecraft asks ---

	/** @param vanilla what Minecraft would play here, null for nothing */
	public static @Nullable Music choose(Minecraft mc, @Nullable Music vanilla) {
		if (!on()) {
			return vanilla;
		}
		if (mc.player == null) {
			return vanilla == Musics.MENU ? turn(mc, vanilla, Songs.THEME) : vanilla;
		}
		if (battle != null) {
			return now(Songs.BATTLE + battle);
		}
		if (!cue.isEmpty()) {
			return now(cue);
		}
		if (vanilla == null || vanilla == Musics.CREDITS) {
			return vanilla;
		}
		if (village && mc.level.dimension() == Level.OVERWORLD) {
			return sinceVillage >= VILLAGE_REST ? new Music(sound(Songs.VILLAGE), 0, 60, false) : turn(mc, vanilla, Songs.VILLAGE);
		}
		return turn(mc, vanilla, Lands.of(mc.player));
	}

	/** All music, Minecraft's too, goes down to this part of its volume while somebody speaks, and back with 1. It goes on playing above 0.001. */
	public static void hush(float level) {
		hush = level;
	}

	public static float volume(Minecraft mc, float vanilla) {
		return level(mc, vanilla) * hush;
	}

	/** After a battle its song fades away. */
	private static float level(Minecraft mc, float vanilla) {
		if (!on() || mc.player == null) {
			return vanilla;
		}
		if (battle != null || !cue.isEmpty()) {
			return 1;
		}
		String now = playing(mc);
		return now == null ? vanilla : now.startsWith(Songs.BATTLE) ? 0 : now.equals(Songs.VICTORY) || now.equals(Songs.THEME) ? 1 : vanilla;
	}

	/** A song begins. */
	public static void begins(Minecraft mc, Music music) {
		String song = name(music.sound().value().location());
		if (song != null) {
			if (song.startsWith(Songs.BATTLE) || song.equals(cue)) {
				// These begin at once, also when the last song was just fading.
				((MusicManagerAccessor) mc.getMusicManager()).livingseasons$gain(1);
				mc.getSoundManager().updateCategoryVolume(SoundSource.MUSIC, 1);
			}
			if (song.equals(cue)) {
				cue = "";
			}
			if (song.equals(Songs.VILLAGE)) {
				sinceVillage = 0;
			}
			if (mc.player != null && ClientPlayNetworking.canSend(HeardPayload.TYPE)) {
				ClientPlayNetworking.send(new HeardPayload(song));
			}
		}
		// Half and half, but seldom the same twice in a row.
		ours = (song != null) == (RANDOM.nextInt(4) == 0);
	}

	// --- Music ---

	private static Holder<SoundEvent> sound(String song) {
		return Holder.direct(SoundEvent.createVariableRangeEvent(LivingSeasons.id("music." + song)));
	}

	private static Music now(String song) {
		return new Music(sound(song), 0, 0, true);
	}

	/** Minecraft's song or ours, with the same pauses. As long as one of the two plays it stays that one. */
	private static Music turn(Minecraft mc, Music vanilla, String song) {
		SoundInstance playing = ((MusicManagerAccessor) mc.getMusicManager()).livingseasons$current();
		boolean mine = playing == null ? ours : song.equals(name(playing.getIdentifier())) || !playing.getIdentifier().equals(vanilla.sound().value().location()) && ours;
		return mine ? new Music(sound(song), vanilla.minDelay(), vanilla.maxDelay(), vanilla.replaceCurrentMusic()) : vanilla;
	}

	/** Our song that plays now, or null. */
	public static @Nullable String playing(Minecraft mc) {
		SoundInstance playing = ((MusicManagerAccessor) mc.getMusicManager()).livingseasons$current();
		return playing == null ? null : name(playing.getIdentifier());
	}

	private static @Nullable String name(Identifier event) {
		return event.getNamespace().equals(LivingSeasons.MOD_ID) && event.getPath().startsWith("music.") ? event.getPath().substring(6) : null;
	}

	// --- Battles ---

	/** Whoever fights sees the boss bar, on every server, so the bars say which battle it is. */
	private static @Nullable String battle(Minecraft mc) {
		for (var bar : ((BossOverlayAccessor) mc.gui.hud.getBossOverlay()).livingseasons$events().values()) {
			Component name = bar.getName();
			if (says(name, key -> key.equals("livingseasons.army.coming"))) {
				continue;
			}
			if (says(name, key -> key.startsWith("livingseasons.army."))) {
				return says(name, key -> key.equals("livingseasons.army.led")) ? "warlord" : "army";
			}
			if (says(name, key -> key.startsWith("livingseasons.elder.") || key.startsWith("livingseasons.dragon.kind."))) {
				return "elder_dragon";
			}
			for (String foe : Songs.BATTLES) {
				if (says(name, key -> key.equals("entity.livingseasons." + foe) || key.equals("entity.minecraft." + foe))) {
					return foe;
				}
			}
		}
		return null;
	}

	/** Whether a text is made of such a translation, itself or inside. */
	private static boolean says(Component text, Predicate<String> key) {
		if (text.getContents() instanceof TranslatableContents words) {
			if (key.test(words.getKey())) {
				return true;
			}
			for (Object arg : words.getArgs()) {
				if (arg instanceof Component inner && says(inner, key)) {
					return true;
				}
			}
		}
		return text.getSiblings().stream().anyMatch(part -> says(part, key));
	}

	/** Under the ground, where no daylight comes. */
	static boolean deep(LocalPlayer player) {
		BlockPos eyes = BlockPos.containing(player.getEyePosition());
		return player.level().dimension() == Level.OVERWORLD && eyes.getY() < player.level().getSeaLevel() - 8 && player.level().getBrightness(LightLayer.SKY, eyes) == 0;
	}
}
