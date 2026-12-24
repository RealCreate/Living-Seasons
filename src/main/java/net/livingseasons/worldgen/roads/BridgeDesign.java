package net.livingseasons.worldgen.roads;

import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;

/** What a bridge looks like. Picked once for the whole bridge from the biome, its length and the drop below it, then saved with the road. */
enum BridgeDesign {
	/** A few boards or slabs over a brook. */
	SMALL,
	/** Heavy timber on tall posts with beams and braces. */
	TIMBER,
	/** Timber with hedges in planters, lantern posts and glow berries. */
	FLOWERS,
	/** Timber with a stepped roof and flower boxes. */
	COVERED,
	/** A stone deck on pairs of columns. */
	COLUMNS,
	/** A round-backed bridge of mixed stone on buttresses. */
	ARCH,
	/** An old round-backed bridge with a pierced parapet, taken over by leaves. */
	OVERGROWN,
	/** Level, with battlements on corbelled piers. */
	BATTLEMENT,
	/** Long and level, with low arches, turrets on the piers and stone rails. */
	VIADUCT,
	/** Tall, slim stone arches for valleys. */
	AQUEDUCT,
	/** Round arches with lantern towers, joined by hanging railings. */
	GRAND,
	/** A hanging bridge between two timber towers. */
	ROPE;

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
		boolean towers = !network.climbs() || towersFit(road, start, end);
		if (length < 11) {
			return SMALL;
		}
		Holder<Biome> biome = network.bridgeBiome(road, start);
		boolean dry = biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS) || biome.value().getBaseTemperature() >= 1.5f;
		boolean wild = biome.is(BiomeTags.IS_JUNGLE);
		boolean cold = biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || biome.value().getBaseTemperature() < 0.3f;
		boolean level = road.y[start] == road.y[end];

		if (drop >= 13 && wet * 2 < length || drop >= 22) {
			// Ravines and steep valleys.
			boolean ropeFits = towers && length >= 22 && length <= 90;
			return ropeFits && roll < (wild ? 0.75 : 0.5) ? ROPE : AQUEDUCT;
		}
		if (length >= 60) {
			// Wide rivers and arms of the sea.
			return pick(roll, 45, TIMBER, 25, GRAND, 30, VIADUCT);
		}
		if (length >= 32) {
			return dry ? pick(roll, 30, VIADUCT, 25, BATTLEMENT, 20, TIMBER, 25, ARCH)
				: wild ? pick(roll, 35, OVERGROWN, 25, towers ? ROPE : FLOWERS, 20, TIMBER, 20, FLOWERS)
				: cold ? pick(roll, 25, TIMBER, 25, BATTLEMENT, 20, GRAND, 15, VIADUCT, 15, ARCH)
				: pick(roll, 18, GRAND, 18, VIADUCT, 16, ARCH, 16, OVERGROWN, 12, BATTLEMENT, 12, FLOWERS, 8, TIMBER);
		}
		return dry ? pick(roll, 35, ARCH, 30, COLUMNS, 20, BATTLEMENT, 15, FLOWERS)
			: wild ? pick(roll, 45, OVERGROWN, 40, FLOWERS, 15, COLUMNS)
			: cold ? pick(roll, 35, level ? COVERED : COLUMNS, 25, ARCH, 20, BATTLEMENT, 20, COLUMNS)
			: pick(roll, 24, FLOWERS, 20, level ? COVERED : FLOWERS, 22, ARCH, 20, OVERGROWN, 14, COLUMNS);
	}

	/** Whether the road leaves both ends so straight that it does not run into the struts of a {@link #ROPE} tower. */
	private static boolean towersFit(Road road, int start, int end) {
		boolean alongX = Math.abs(road.x[end] - road.x[start]) > Math.abs(road.z[end] - road.z[start]);
		for (int away = 1; away <= 12; away++) {
			for (int i : new int[] {start - away, end + away}) {
				if (i < 0 || i >= road.length) {
					continue;
				}
				double aside = alongX ? Math.abs(road.z[i] - road.z[start]) : Math.abs(road.x[i] - road.x[start]);
				if (aside > 0.8) {
					return false;
				}
			}
		}
		return true;
	}

	/** Works out every block of the bridge that starts at a point of the road. */
	static Blueprint draw(Road road, int start, RoadNetwork network) {
		int length = road.bridgeLength[start];
		int end = start + length - 1;
		int x1 = (int) Math.floor(road.x[start]);
		int z1 = (int) Math.floor(road.z[start]);
		int x2 = (int) Math.floor(road.x[end]);
		int z2 = (int) Math.floor(road.z[end]);
		// Drawn from the west or north end, whichever way the road runs.
		boolean back = x2 < x1 || z2 < z1;
		int[] floor = new int[length];
		for (int a = 0; a < length; a++) {
			floor[a] = road.floor[back ? end - a : start + a];
		}
		Holder<Biome> biome = network.bridgeBiome(road, start);
		return BridgeArchitect.draw(road.half, values()[road.look[start]], Masonry.in(biome, roll(network.seed(), road, start, 33)),
			Timber.in(biome, roll(network.seed(), road, start, 32), network.everyWood()), Math.min(x1, x2), Math.min(z1, z2), x1 != x2,
			road.y[back ? end : start], road.y[back ? start : end], floor, network.seaLevel() - 1, network.seed());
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
