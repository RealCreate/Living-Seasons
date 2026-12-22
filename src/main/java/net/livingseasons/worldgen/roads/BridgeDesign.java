package net.livingseasons.worldgen.roads;

import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;

/** What a bridge looks like. Picked once for the whole bridge from the biome, its length and the drop below it, then saved with the road. */
enum BridgeDesign {
	/** Wood all the way down: posts with beams and braces under the deck. */
	TIMBER(8),
	/** Timber with flowering planters and glow berries along the rail. */
	FLOWERS(8),
	/** Timber with a roof. */
	COVERED(8),
	/** A wooden deck on stone pillars. */
	PILLARS(13),
	/** A flat stone deck on slender columns. */
	COLUMNS(10),
	/** Low stone arches with buttresses. */
	STONE(16),
	/** Stone arches with lantern towers, joined by hanging railings. */
	GRAND(18),
	/** Tall, slim stone arches for valleys. */
	AQUEDUCT(22),
	/** A rope bridge between two wooden towers, sagging in the middle, with nothing underneath. */
	ROPE(0);

	/** Blocks between supports, about. */
	final int spacing;

	BridgeDesign(int spacing) {
		this.spacing = spacing;
	}

	boolean isStone() {
		return this == COLUMNS || this == STONE || this == GRAND || this == AQUEDUCT;
	}

	/** Picks a design for every bridge of a new road. */
	static void choose(Road road, RoadNetwork network) {
		for (int i = 0; i < road.length; i++) {
			if (road.kind[i] == Road.BRIDGE && road.bridgeStart[i] == i) {
				BridgeDesign design = choose(road, i, network);
				for (int j = i; j < i + road.bridgeLength[i]; j++) {
					road.look[j] = (byte) design.ordinal();
				}
			}
		}
	}

	private static BridgeDesign choose(Road road, int start, RoadNetwork network) {
		int length = road.bridgeLength[start];
		int end = start + length - 1;
		int drop = 0;
		int wet = 0;
		for (int i = start; i <= end; i++) {
			drop = Math.max(drop, road.y[i] - Math.max(road.floor[i], network.seaLevel() - 1));
			wet += road.floor[i] < network.seaLevel() - 1 ? 1 : 0;
		}
		double roll = roll(network.seed(), road, start, 31);
		if (length < 10) {
			return roll < 0.65 ? TIMBER : COLUMNS;
		}
		boolean straight = Math.hypot(road.x[end] - road.x[start], road.z[end] - road.z[start]) > (length - 1) * 0.985;
		Holder<Biome> biome = network.bridgeBiome(road, start);
		boolean dry = biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS) || biome.value().getBaseTemperature() >= 1.5f;
		boolean wild = biome.is(BiomeTags.IS_JUNGLE);
		boolean cold = biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || biome.value().getBaseTemperature() < 0.3f;
		boolean ropeFits = straight && length >= 18 && length <= 100;
		boolean overLand = wet * 2 < length;

		if (drop >= 14 && overLand || drop >= 24) {
			// Ravines and steep valleys.
			double rope = !ropeFits ? 0 : wild ? 0.75 : dry ? 0.4 : 0.5;
			return roll < rope ? ROPE : length >= 24 || drop >= 24 ? AQUEDUCT : COLUMNS;
		}
		if (length >= 60) {
			// Wide rivers and arms of the sea.
			return pick(roll, dry ? 25 : 40, TIMBER, 20, PILLARS, 20, GRAND, 20, STONE);
		}
		if (length >= 28) {
			if (wild && ropeFits) {
				return pick(roll, 40, ROPE, 25, TIMBER, 35, STONE);
			}
			return dry ? pick(roll, 40, STONE, 25, COLUMNS, 20, TIMBER, 15, PILLARS)
				: cold ? pick(roll, 35, TIMBER, 25, PILLARS, 15, COLUMNS, 15, STONE, 10, GRAND)
				: pick(roll, 30, STONE, 15, COLUMNS, 15, TIMBER, 15, PILLARS, 15, FLOWERS, 10, GRAND);
		}
		return dry ? pick(roll, 35, STONE, 25, COLUMNS, 40, TIMBER)
			: wild ? pick(roll, 40, FLOWERS, 30, STONE, 30, TIMBER)
			: cold ? pick(roll, 40, COVERED, 35, TIMBER, 25, STONE)
			: pick(roll, 25, FLOWERS, 20, COVERED, 25, STONE, 15, COLUMNS, 15, TIMBER);
	}

	/** Pairs of weight and design. */
	private static BridgeDesign pick(double roll, Object... choices) {
		double total = 0;
		for (int i = 0; i < choices.length; i += 2) {
			total += (Integer) choices[i];
		}
		double at = roll * total;
		for (int i = 0; i < choices.length; i += 2) {
			at -= (Integer) choices[i];
			if (at < 0) {
				return (BridgeDesign) choices[i + 1];
			}
		}
		return (BridgeDesign) choices[choices.length - 1];
	}

	/** A random number from 0 to 1 that is the same for the whole bridge. */
	static double roll(long seed, Road road, int index, int salt) {
		int start = road.bridgeStart[index];
		return RoadBuilder.hash(seed, (int) Math.floor(road.x[start]), (int) Math.floor(road.z[start]), salt);
	}
}
