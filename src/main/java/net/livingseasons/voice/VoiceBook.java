package net.livingseasons.voice;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** What the voice says and when: livingseasons.voices.json, which tools/voices/build.py writes. In the order of the story. */
public final class VoiceBook {
	/** One sentence of a subtitle, in seconds from the first word of the moment. */
	public record Say(float from, float to) {
	}

	/**
	 * @param id  in the language file, the sounds and the saved game: never rename one
	 * @param bed the music under it: wonder, sorrow, threat or dragon
	 */
	public record Moment(String id, String bed, float seconds, List<Say> says) {
		public Component title() {
			return Component.translatable("livingseasons.voice." + id);
		}

		public Component text(int say) {
			return Component.translatable("livingseasons.voice." + id + "." + (say + 1));
		}

		/** The sentence that is on screen now, or -1. It stays a moment longer than it is spoken, unless the next one comes. */
		public int at(float second) {
			int now = -1;
			for (int i = 0; i < says.size() && second >= says.get(i).from; i++) {
				now = i;
			}
			return now >= 0 && second > says.get(now).to + 1.2f ? -1 : now;
		}
	}

	public static final Map<String, Moment> MOMENTS = read();

	private VoiceBook() {
	}

	public static @Nullable Moment get(String id) {
		return MOMENTS.get(id);
	}

	private static Map<String, Moment> read() {
		Map<String, Moment> all = new LinkedHashMap<>();
		try (Reader in = new InputStreamReader(Objects.requireNonNull(VoiceBook.class.getResourceAsStream("/livingseasons.voices.json")), StandardCharsets.UTF_8)) {
			for (Map.Entry<String, JsonElement> entry : JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
				JsonObject moment = entry.getValue().getAsJsonObject();
				List<Say> says = new ArrayList<>();
				moment.getAsJsonArray("says").forEach(s -> says.add(new Say(s.getAsJsonArray().get(0).getAsFloat(), s.getAsJsonArray().get(1).getAsFloat())));
				all.put(entry.getKey(), new Moment(entry.getKey(), moment.get("bed").getAsString(), moment.get("seconds").getAsFloat(), List.copyOf(says)));
			}
		} catch (IOException e) {
			throw new IllegalStateException("The voices cannot be read", e);
		}
		return all;
	}
}
