package net.livingseasons.caravans;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a caravan remembers. It is saved with its cart.
 *
 * @param lands   where it has been, the last place first
 * @param part    what it is doing
 * @param until   when it sets off again, in game time
 * @param seen    when somebody was near for the last time, in game time
 * @param robbed  whether robbers have had their try on this trip
 * @param helpers how much every player has done for it on this trip
 */
public record Journey(Place from, Place to, List<Land> lands, Part part, long until, long seen, boolean robbed, Map<UUID, Integer> helpers) {
	/** A village, by the chunk it starts in and the middle of its square. */
	public record Place(int chunkX, int chunkZ, int x, int z, Land land) {
		static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("chunk_x").forGetter(Place::chunkX),
			Codec.INT.fieldOf("chunk_z").forGetter(Place::chunkZ),
			Codec.INT.fieldOf("x").forGetter(Place::x),
			Codec.INT.fieldOf("z").forGetter(Place::z),
			Land.CODEC.fieldOf("land").forGetter(Place::land)
		).apply(i, Place::new));
	}

	public enum Part {
		/** Out of the village, to where the road begins. */
		LEAVING,
		ROAD,
		/** From the end of the road to the square. */
		ENTERING,
		RESTING
	}

	static final Codec<Journey> CODEC = RecordCodecBuilder.create(i -> i.group(
		Place.CODEC.fieldOf("from").forGetter(Journey::from),
		Place.CODEC.fieldOf("to").forGetter(Journey::to),
		Land.CODEC.listOf().fieldOf("lands").forGetter(Journey::lands),
		Codec.intRange(0, Part.values().length - 1).xmap(n -> Part.values()[n], Part::ordinal).fieldOf("part").forGetter(Journey::part),
		Codec.LONG.fieldOf("until").forGetter(Journey::until),
		Codec.LONG.fieldOf("seen").forGetter(Journey::seen),
		Codec.BOOL.fieldOf("robbed").forGetter(Journey::robbed),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).fieldOf("helpers").forGetter(Journey::helpers)
	).apply(i, Journey::new));

	Journey at(Part part, long until) {
		return new Journey(from, to, lands, part, until, seen, robbed, helpers);
	}

	Journey seenAt(long now) {
		return new Journey(from, to, lands, part, until, now, robbed, helpers);
	}

	Journey robbedNow() {
		return new Journey(from, to, lands, part, until, seen, true, helpers);
	}

	Journey helpedBy(Map<UUID, Integer> helpers) {
		return new Journey(from, to, lands, part, until, seen, robbed, Map.copyOf(helpers));
	}

	Journey through(List<Land> lands) {
		return new Journey(from, to, List.copyOf(lands), part, until, seen, robbed, helpers);
	}

	/** The next trip. */
	Journey onTo(Place from, Place to) {
		return new Journey(from, to, lands, Part.LEAVING, 0, seen, false, Map.of());
	}
}
