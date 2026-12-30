package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * The ways from village to village, for whoever travels them. Everything here is looked up in the background, and only among the
 * roads that were planned already: where there is land, its roads are.
 */
public final class RoadTrips {
	/** How far the end of a road may be from the line of the road it joins. */
	private static final double JOINT = 8;

	private RoadTrips() {
	}

	/** A village at the end of a trip, known by the chunk it starts in. */
	public record Stop(int chunkX, int chunkZ, int x, int z, Holder<Biome> biome) {
		public boolean is(int cx, int cz) {
			return chunkX == cx && chunkZ == cz;
		}
	}

	/** The whole way from one village to another, about a block from point to point, also where it follows several roads. */
	public record Trip(Stop from, Stop to, float[] x, float[] z, short[] y, byte[] kind) {
		public int length() {
			return x.length;
		}

		/** Whether a point lies on the ground, and not on a bridge or in a mine. */
		public boolean onLand(int i) {
			return kind[i] == Road.GROUND;
		}

		public Trip back() {
			int n = x.length;
			float[] bx = new float[n];
			float[] bz = new float[n];
			short[] by = new short[n];
			byte[] bk = new byte[n];
			for (int i = 0; i < n; i++) {
				bx[i] = x[n - 1 - i];
				bz[i] = z[n - 1 - i];
				by[i] = y[n - 1 - i];
				bk[i] = kind[n - 1 - i];
			}
			return new Trip(to, from, bx, bz, by, bk);
		}

		/** The point closest to a place. */
		public int nearest(double px, double pz) {
			int best = 0;
			double least = Double.MAX_VALUE;
			for (int i = 0; i < x.length; i++) {
				double d = (x[i] - px) * (x[i] - px) + (z[i] - pz) * (z[i] - pz);
				if (d < least) {
					least = d;
					best = i;
				}
			}
			return best;
		}
	}

	/** Whether a road is known to run through one of the chunks around. Never waits. */
	public static boolean roadNear(ServerLevel level, int chunkX, int chunkZ, int chunks) {
		RoadNetwork roads = VillageRoads.network(level);
		if (roads == null) {
			return false;
		}
		for (int dx = -chunks; dx <= chunks; dx++) {
			for (int dz = -chunks; dz <= chunks; dz++) {
				for (Road road : roads.known(chunkX + dx, chunkZ + dz)) {
					if (road.pointsNear(chunkX + dx, chunkZ + dz) != null) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** Where roads that are known by now cross the edge of a square of land, at the height of the road. Never waits. */
	public static List<net.minecraft.core.BlockPos> crossings(ServerLevel level, net.minecraft.world.level.levelgen.structure.BoundingBox land) {
		RoadNetwork roads = VillageRoads.network(level);
		if (roads == null) {
			return List.of();
		}
		Set<Road> near = new java.util.LinkedHashSet<>();
		for (int cx = land.minX() - 1 >> 4; cx <= land.maxX() + 1 >> 4; cx++) {
			for (int cz = land.minZ() - 1 >> 4; cz <= land.maxZ() + 1 >> 4; cz++) {
				near.addAll(roads.known(cx, cz));
			}
		}
		List<net.minecraft.core.BlockPos> out = new ArrayList<>();
		for (Road road : near) {
			boolean before = false;
			for (int i = 0; i < road.length; i++) {
				boolean in = road.x[i] >= land.minX() && road.x[i] <= land.maxX() + 1 && road.z[i] >= land.minZ() && road.z[i] <= land.maxZ() + 1;
				if (i > 0 && in != before && road.kind[i] != Road.TUNNEL) {
					out.add(new net.minecraft.core.BlockPos((int) Math.floor(road.x[i]), road.y[i], (int) Math.floor(road.z[i])));
				}
				before = in;
			}
		}
		return out;
	}

	/** Every trip that comes within some blocks of a place, each in one direction only. */
	public static CompletableFuture<List<Trip>> passing(ServerLevel level, double x, double z, double within) {
		RoadNetwork roads = VillageRoads.network(level);
		return roads == null ? CompletableFuture.completedFuture(List.of()) : roads.later(() -> {
			List<Trip> out = new ArrayList<>();
			for (RoadNetwork.Link link : roads.linksNear(x, z, within)) {
				Trip trip = trip(roads, link);
				if (trip != null) {
					int i = trip.nearest(x, z);
					if (Math.hypot(trip.x[i] - x, trip.z[i] - z) <= within) {
						out.add(trip);
					}
				}
			}
			return out;
		});
	}

	/** Every trip that starts in a village. */
	public static CompletableFuture<List<Trip>> from(ServerLevel level, int chunkX, int chunkZ, int x, int z) {
		RoadNetwork roads = VillageRoads.network(level);
		return roads == null ? CompletableFuture.completedFuture(List.of()) : roads.later(() -> {
			List<Trip> out = new ArrayList<>();
			for (Village village : roads.villagesWithin(x, z, 200)) {
				if (village.chunkX != chunkX || village.chunkZ != chunkZ) {
					continue;
				}
				for (RoadNetwork.Link link : roads.linksOf(village)) {
					Trip trip = trip(roads, link);
					if (trip != null) {
						out.add(trip.from.is(chunkX, chunkZ) ? trip : trip.back());
					}
				}
			}
			return out;
		});
	}

	private static @Nullable Trip trip(RoadNetwork roads, RoadNetwork.Link link) {
		Road road = roads.ready(link);
		if (road == null || road.length < 40) {
			return null;
		}
		List<float[]> before = beyond(roads, road, true, link.a());
		List<float[]> after = beyond(roads, road, false, link.b());
		if (before == null || after == null) {
			return null;
		}
		List<float[]> all = new ArrayList<>(before.reversed());
		for (int i = 0; i < road.length; i++) {
			all.add(point(road, i));
		}
		all.addAll(after);
		int n = all.size();
		float[] x = new float[n];
		float[] z = new float[n];
		short[] y = new short[n];
		byte[] kind = new byte[n];
		for (int i = 0; i < n; i++) {
			float[] p = all.get(i);
			x[i] = p[0];
			z[i] = p[1];
			y[i] = (short) p[2];
			kind[i] = (byte) p[3];
		}
		return new Trip(stop(roads, link.a(), y[0]), stop(roads, link.b(), y[n - 1]), x, z, y, kind);
	}

	private static float[] point(Road road, int i) {
		return new float[]{road.x[i], road.z[i], road.y[i], road.kind[i]};
	}

	private static Stop stop(RoadNetwork roads, Village village, int y) {
		int x = (int) Math.floor(village.x);
		int z = (int) Math.floor(village.z);
		return new Stop(village.chunkX, village.chunkZ, x, z, roads.biomeAt(x, y, z));
	}

	/** Where an end of a road joins another one: the points along the others from there to the village. Null if they don't connect. */
	private static @Nullable List<float[]> beyond(RoadNetwork roads, Road road, boolean start, Village to) {
		List<float[]> out = new ArrayList<>();
		Set<Road> been = new HashSet<>();
		been.add(road);
		int left = start ? road.beyondStart : road.beyondEnd;
		double x = road.x[start ? 0 : road.length - 1];
		double z = road.z[start ? 0 : road.length - 1];
		while (left > 0) {
			Road next = null;
			int at = 0;
			boolean down = false;
			double least = Double.MAX_VALUE;
			for (RoadNetwork.Link link : roads.linksOf(to)) {
				Road other = roads.ready(link);
				if (other == null || been.contains(other)) {
					continue;
				}
				IntArrayList points = other.pointsNear((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
				RoadNetwork.Way way = new RoadNetwork.Way(link, other);
				for (int k = 0; points != null && k < points.size(); k++) {
					int i = points.getInt(k);
					double gap = Math.hypot(other.x[i] - x, other.z[i] - z);
					if (gap <= JOINT && gap + Math.abs(way.left(i, to) - left) * 0.1 < least) {
						least = gap + Math.abs(way.left(i, to) - left) * 0.1;
						next = other;
						at = i;
						down = way.left(0, to) < way.left(other.length - 1, to);
					}
				}
			}
			if (next == null) {
				return null;
			}
			been.add(next);
			for (int i = at; i >= 0 && i < next.length; i += down ? -1 : 1) {
				out.add(point(next, i));
			}
			left = down ? next.beyondStart : next.beyondEnd;
			x = next.x[down ? 0 : next.length - 1];
			z = next.z[down ? 0 : next.length - 1];
		}
		return out;
	}
}
