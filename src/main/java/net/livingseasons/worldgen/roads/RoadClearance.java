package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.ChunkPos;

import java.util.List;

/**
 * Tells a tree that is about to grow which of its wood the roads would cut away again. The routes are known before
 * anything grows, so this also works for roads in the next chunk that are not drawn yet.
 */
public final class RoadClearance {
	private final RoadNetwork network;
	private final Long2ObjectOpenHashMap<List<Road>> roads = new Long2ObjectOpenHashMap<>();

	private RoadClearance(RoadNetwork network) {
		this.network = network;
	}

	/** For a tree that reaches some blocks to each side of a position, or null if no road comes near. */
	static RoadClearance around(RoadNetwork network, int x, int z, int reach) {
		RoadClearance out = new RoadClearance(network);
		boolean any = false;
		for (int cx = x - reach >> 4; cx <= x + reach >> 4; cx++) {
			for (int cz = z - reach >> 4; cz <= z + reach >> 4; cz++) {
				List<Road> near = network.near(cx, cz);
				out.roads.put(ChunkPos.pack(cx, cz), near);
				any |= !near.isEmpty();
			}
		}
		return any ? out : null;
	}

	/** Whether wood at this position would be removed to keep a road or bridge free, see {@link RoadBuilder#trim}. */
	public boolean cuts(int x, int y, int z) {
		List<Road> near = at(x, z);
		if (near.isEmpty()) {
			return false;
		}
		RoadBuilder.Spot spot = RoadBuilder.nearest(near, x >> 4, z >> 4, x, z);
		if (spot != null && RoadBuilder.trimmed(spot) && spot.road().kind[spot.index()] == Road.GROUND) {
			int up = y - RoadBuilder.height(network, near, x >> 4, z >> 4, spot, x, z);
			if (up >= 1 && up <= spot.road().headroom()) {
				return true;
			}
		}
		for (Road road : near) {
			for (Blueprint bridge : RoadBuilder.bridges(road, x >> 4, z >> 4, network)) {
				if (bridge.cuts(x, y, z)) {
					return true;
				}
			}
			for (Mine mine : RoadBuilder.mines(road, x >> 4, z >> 4, network)) {
				if (mine.cuts(x, y, z)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Whether wood that stands on the ground here would lose its footing: it would stand on the road itself, or on a
	 * slope that the road cuts away.
	 *
	 * @param ground height of the top block of the ground now
	 */
	public boolean undermines(int x, int ground, int z) {
		List<Road> near = at(x, z);
		RoadBuilder.Spot spot = near.isEmpty() ? null : RoadBuilder.nearest(near, x >> 4, z >> 4, x, z);
		if (spot == null || !RoadBuilder.planned(spot) || spot.road().kind[spot.index()] != Road.GROUND) {
			return false;
		}
		int y = RoadBuilder.height(network, near, x >> 4, z >> 4, spot, x, z);
		double beyond = RoadBuilder.beyond(network.seed(), spot);
		if (beyond <= 0 || RoadBuilder.trimmed(spot)) {
			return ground >= y;
		}
		return spot.distance() <= Road.REACH - 1 && ground > RoadBuilder.bank(y, beyond);
	}

	private List<Road> at(int x, int z) {
		return roads.getOrDefault(ChunkPos.pack(x >> 4, z >> 4), List.of());
	}
}
