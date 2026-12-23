package net.livingseasons.villagers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** What every village a player has been to thinks of them. Never changes: every change makes a new one, so that it is saved and sent. */
public record Renown(Map<String, Entry> towns) {
	public static final Renown NONE = new Renown(Map.of());

	/**
	 * @param points   0 to 1000
	 * @param day      the day the two counters below are for
	 * @param traded   points from trades on that day
	 * @param defended points from monsters on that day
	 * @param gift     the day of the last gift
	 */
	public record Entry(String name, int points, long day, int traded, int defended, long gift) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("name").forGetter(Entry::name),
			Codec.INT.fieldOf("points").forGetter(Entry::points),
			Codec.LONG.optionalFieldOf("day", 0L).forGetter(Entry::day),
			Codec.INT.optionalFieldOf("traded", 0).forGetter(Entry::traded),
			Codec.INT.optionalFieldOf("defended", 0).forGetter(Entry::defended),
			Codec.LONG.optionalFieldOf("gift", 0L).forGetter(Entry::gift)
		).apply(i, Entry::new));

		public Standing standing() {
			return Standing.of(points);
		}

		Entry withPoints(int points) {
			return new Entry(name, Math.clamp(points, 0, Standing.MOST), day, traded, defended, gift);
		}

		Entry named(String name) {
			return new Entry(name, points, day, traded, defended, gift);
		}

		Entry onDay(long day) {
			return new Entry(name, points, day, 0, 0, gift);
		}

		Entry counted(int traded, int defended) {
			return new Entry(name, points, day, traded, defended, gift);
		}

		Entry gifted(long day) {
			return new Entry(name, points, this.day, traded, defended, day);
		}
	}

	static final Codec<Renown> CODEC = Codec.unboundedMap(Codec.STRING, Entry.CODEC).xmap(Renown::new, Renown::towns);

	/** The client only needs the names and the points. */
	static final StreamCodec<RegistryFriendlyByteBuf, Renown> STREAM_CODEC = StreamCodec.of((buf, r) -> {
		buf.writeVarInt(r.towns.size());
		r.towns.forEach((id, e) -> {
			buf.writeUtf(id);
			buf.writeUtf(e.name);
			buf.writeVarInt(e.points);
		});
	}, buf -> {
		Map<String, Entry> out = new LinkedHashMap<>();
		for (int n = buf.readVarInt(); n > 0; n--) {
			String id = buf.readUtf();
			out.put(id, new Entry(buf.readUtf(), buf.readVarInt(), 0, 0, 0, 0));
		}
		return new Renown(out);
	});

	public @Nullable Entry get(String town) {
		return towns.get(town);
	}

	Renown with(String town, Entry entry) {
		Map<String, Entry> out = new HashMap<>(towns);
		out.put(town, entry);
		return new Renown(Map.copyOf(out));
	}
}
