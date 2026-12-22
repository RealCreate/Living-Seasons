package net.livingseasons.deeds;

import com.mojang.serialization.Codec;

import java.util.HashMap;
import java.util.Map;

/** What one player has done so far, by name: "fell" 12, "fell@winter" 3, "fell/oak" 9, "max/y" 214. Saved with the player. */
public final class Tally {
	public static final Codec<Tally> CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT).xmap(Tally::new, t -> Map.copyOf(t.counts));

	private final Map<String, Integer> counts;

	public Tally() {
		this(Map.of());
	}

	private Tally(Map<String, Integer> counts) {
		this.counts = new HashMap<>(counts);
	}

	public int get(String stat) {
		return counts.getOrDefault(stat, 0);
	}

	void set(String stat, int value) {
		counts.put(stat, value);
	}
}
