package net.livingseasons.worldgen.volcano;

import net.minecraft.util.StringRepresentable;

/** What a volcano does to each function of the terrain. */
public final class VolcanoShape {
	/** The climate that only volcanoes have: no ordinary land is this hot. Must match VOLCANO_HEAT in biomes_v2.py. */
	private static final double CONE_HEAT = 2, FIELDS_HEAT = 1.7;

	public enum Part implements StringRepresentable {
		/** Height of the land, in vanilla's offset unit. */
		HEIGHT("height", -1.5, 3),
		/** Temperature, which decides the biome. */
		HEAT("heat", -2, 2),
		/** How closely the ground follows the height; loose ground would spoil the cone. */
		FIRMNESS("firmness", 0, 9),
		/** Small jagged peaks, of which a cone has none. */
		JAGGEDNESS("jaggedness", 0, 1),
		/** Nothing; only for finding the volcanoes. */
		LOOKUP("lookup", 0, 0);

		private final String name;
		public final double min, max;

		Part(String name, double min, double max) {
			this.name = name;
			this.min = min;
			this.max = max;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	private VolcanoShape() {
	}

	/** Block height of vanilla's offset. */
	public static double blocks(double offset) {
		return 128 + 128 * offset;
	}

	/** @param land block height of the land without the volcano */
	public static double change(Part part, Volcano volcano, int x, int z, double land, double value) {
		double t = volcano.part(x, z);
		if (t > Volcano.REACH) {
			return value;
		}
		switch (part) {
			case HEIGHT -> {
				double height = volcano.height(x, z, land);
				return height == land ? value : (height - 128) / 128;
			}
			case HEAT -> {
				return switch (volcano.zone(x, z, volcano.height(x, z, land))) {
					case CONE -> CONE_HEAT;
					case FIELDS -> FIELDS_HEAT;
					case NONE -> value;
				};
			}
			case LOOKUP -> {
				return value;
			}
			default -> {
				double much = Math.clamp((1.15 - t) * 5, 0, 1);
				return part == Part.FIRMNESS ? value + much * Math.max(0, 8 - value) : value * (1 - much);
			}
		}
	}
}
