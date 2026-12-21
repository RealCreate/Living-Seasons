package net.livingseasons.season;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Persistent per-overworld season state, stored as a level attachment. */
public final class SeasonData {
	public static final Codec<SeasonData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("year_ticks").forGetter(d -> d.yearTicks),
			Codec.LONG.optionalFieldOf("last_clock", -1L).forGetter(d -> d.lastClock),
			Codec.FLOAT.optionalFieldOf("wind_angle", 0f).forGetter(d -> d.windAngle),
			Codec.FLOAT.optionalFieldOf("wind_strength", 0.3f).forGetter(d -> d.windStrength),
			Codec.LONG.listOf().optionalFieldOf("flooded", java.util.List.of()).forGetter(d -> java.util.List.copyOf(d.flooded))
		).apply(i, SeasonData::new));

	public long yearTicks;
	public long lastClock;
	public float windAngle;
	public float windStrength;
	/** Water blocks placed by spring floods, removed again as summer arrives. */
	public final it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet flooded = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet();

	public SeasonData() {
		// New worlds start in early spring.
		this(SeasonClock.TICKS_PER_DAY, -1L, 0f, 0.3f, java.util.List.of());
	}

	private SeasonData(long yearTicks, long lastClock, float windAngle, float windStrength, java.util.List<Long> flooded) {
		this.yearTicks = yearTicks;
		this.lastClock = lastClock;
		this.windAngle = windAngle;
		this.windStrength = windStrength;
		this.flooded.addAll(flooded);
	}
}
