package net.livingseasons.client.voice;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.music.Band;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.voice.VoiceBook;
import net.livingseasons.voice.VoiceBook.Moment;
import net.livingseasons.voice.VoicePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Speaks a moment of the story while the game goes on: the music goes down, the voice's own music comes up, then the voice with its
 * subtitles. Both follow the slider for Voice/Speech.
 */
public final class Narrator {
	/** The music begins this many ticks before the first word, and goes on this long after the last one. */
	private static final int BEFORE = 90, AFTER = 60;
	private static final float BED = 0.45f;

	private static @Nullable Moment now;
	private static int tick;
	private static @Nullable Sound voice, bed;

	private Narrator() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(VoicePayload.TYPE, (payload, context) -> tell(payload.moment()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(Narrator::stop));
		ClientTickEvents.END_CLIENT_TICK.register(Narrator::tick);
	}

	/** Tells this moment, instead of what is being told. */
	public static void tell(String id) {
		stop();
		Moment moment = VoiceBook.get(id);
		SeasonsConfig config = SeasonsConfig.INSTANCE;
		if (moment == null || !config.storyVoice && !config.storySubtitles) {
			return;
		}
		now = moment;
		// Without the voice there is nothing to wait for.
		tick = config.storyVoice ? 0 : BEFORE;
		if (config.storyVoice) {
			Band.hush(0.05f);
			bed = new Sound("music.story." + moment.bed(), 0, true);
			Minecraft.getInstance().getSoundManager().play(bed);
		}
	}

	public static void stop() {
		if (now != null) {
			Band.hush(1);
		}
		if (voice != null) {
			voice.end();
		}
		if (bed != null) {
			bed.end();
		}
		voice = bed = null;
		now = null;
	}

	/** The moment that is told now, or null. */
	public static @Nullable String telling() {
		return now == null ? null : now.id();
	}

	/** Seconds since the first word. */
	private static float second() {
		return (tick - BEFORE) / 20f;
	}

	private static void tick(Minecraft mc) {
		if (now == null || mc.isPaused()) {
			return;
		}
		if (mc.level == null) {
			stop();
			return;
		}
		tick++;
		if (tick == BEFORE && bed != null) {
			voice = new Sound("voice." + now.id(), 1, false);
			mc.getSoundManager().play(voice);
		}
		boolean over = second() > now.seconds();
		if (bed != null) {
			bed.toward(over ? 0 : BED, over ? BED / AFTER : BED / 40);
		}
		if (second() > now.seconds() + AFTER / 20f) {
			stop();
		}
	}

	// --- Subtitles ---

	public static void extract(GuiGraphicsExtractor g) {
		if (now == null || !SeasonsConfig.INSTANCE.storySubtitles) {
			return;
		}
		int say = now.at(second());
		if (say < 0) {
			return;
		}
		VoiceBook.Say spoken = now.says().get(say);
		float in = Math.clamp((second() - spoken.from()) * 4, 0, 1), out = Math.clamp((spoken.to() + 1.2f - second()) * 4, 0, 1);
		int alpha = (int) (255 * Math.min(in, out));
		if (alpha < 10) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		List<FormattedCharSequence> lines = font.split(now.text(say), Math.min(300, g.guiWidth() - 40));
		int w = lines.stream().mapToInt(font::width).max().orElse(0), middle = g.guiWidth() / 2;
		// Above the hotbar, the hearts and the line that the game itself writes there.
		int y = g.guiHeight() - 82 - lines.size() * 11;
		g.fill(middle - w / 2 - 6, y - 4, middle + w / 2 + 6, y + lines.size() * 11 + 1, ARGB.color(alpha * 5 / 10, 12, 10, 16));
		for (FormattedCharSequence line : lines) {
			g.text(font, line, middle - font.width(line) / 2, y, ARGB.color(alpha, 255, 236, 200), true);
			y += 11;
		}
	}

	/** Heard the same wherever one stands, and it can grow louder and fade. */
	private static final class Sound extends AbstractTickableSoundInstance {
		private float goal, step;

		Sound(String name, float volume, boolean looping) {
			super(SoundEvent.createVariableRangeEvent(LivingSeasons.id(name)), SoundSource.VOICE, SoundInstance.createUnseededRandom());
			this.volume = goal = volume;
			this.looping = looping;
			relative = true;
			attenuation = Attenuation.NONE;
		}

		void toward(float goal, float step) {
			this.goal = goal;
			this.step = step;
		}

		void end() {
			stop();
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			volume = volume < goal ? Math.min(goal, volume + step) : Math.max(goal, volume - step);
		}
	}
}
