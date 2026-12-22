package net.livingseasons.worldgen.roads;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One finished road: a line of points about a block apart, each with the height of the road surface there.
 * The whole road is worked out once, so every chunk it crosses draws a matching piece.
 */
final class Road {
	/** On the ground, with banks cut or filled to meet the terrain. */
	static final byte GROUND = 0;
	/** On a bridge over water or a gap. */
	static final byte BRIDGE = 1;
	/** Through a hill. */
	static final byte TUNNEL = 2;

	/** Blocks on each side of the centre line that a road can change, banks included. */
	static final int REACH = 12;

	/** Tells roads apart when picking their looks. The same every time. */
	final int id;
	final int length;
	final float[] x;
	final float[] z;
	/** Height of the block you walk on. */
	final short[] y;
	/** Height of the natural ground or river bed under the centre line. */
	final short[] floor;
	final byte[] kind;
	/** For bridge points: the bridge's design, as {@link BridgeDesign} ordinal. */
	final byte[] look;
	/** True where a slab makes the step up to the next height walkable without jumping. */
	final boolean[] step;
	/** For bridge points: where the bridge starts and how long it is. */
	final int[] bridgeStart;
	final int[] bridgeLength;
	private final ConcurrentHashMap<Integer, Blueprint> bridges = new ConcurrentHashMap<>();
	private final Long2ObjectOpenHashMap<IntArrayList> byChunk = new Long2ObjectOpenHashMap<>();

	Road(float[] x, float[] z, short[] y, short[] floor, byte[] kind, byte[] look) {
		this.length = x.length;
		this.id = (int) Math.floor(x[0]) * 31 + (int) Math.floor(z[0]) + (int) Math.floor(x[length - 1]) * 17;
		this.x = x;
		this.z = z;
		this.y = y;
		this.floor = floor;
		this.kind = kind;
		this.look = look;
		this.step = new boolean[length];
		this.bridgeStart = new int[length];
		this.bridgeLength = new int[length];
		for (int i = 0; i + 1 < length; i++) {
			// The slab lies on the lower side. Two points deep where there is room, so no column misses it.
			if (y[i + 1] > y[i]) {
				step[i] = true;
				if (i > 1 && y[i - 1] == y[i] && y[i - 2] == y[i]) {
					step[i - 1] = true;
				}
			} else if (y[i + 1] < y[i]) {
				step[i + 1] = true;
				if (i + 3 < length && y[i + 2] == y[i + 1] && y[i + 3] == y[i + 1]) {
					step[i + 2] = true;
				}
			}
		}
		for (int i = 0; i < length; i++) {
			if (kind[i] == BRIDGE) {
				int end = i;
				while (end < length && kind[end] == BRIDGE) {
					end++;
				}
				for (int j = i; j < end; j++) {
					bridgeStart[j] = i;
					bridgeLength[j] = end - i;
				}
				i = end;
			}
		}
		for (int i = 0; i < length; i++) {
			int minX = (int) Math.floor(x[i] - REACH) >> 4;
			int maxX = (int) Math.floor(x[i] + REACH) >> 4;
			int minZ = (int) Math.floor(z[i] - REACH) >> 4;
			int maxZ = (int) Math.floor(z[i] + REACH) >> 4;
			for (int cx = minX; cx <= maxX; cx++) {
				for (int cz = minZ; cz <= maxZ; cz++) {
					byChunk.computeIfAbsent(ChunkPos.pack(cx, cz), k -> new IntArrayList()).add(i);
				}
			}
		}
	}

	/** The bridge that starts at a point, drawn the first time it is needed. */
	Blueprint bridge(int start, RoadNetwork network) {
		return bridges.computeIfAbsent(start, s -> BridgeDesign.draw(this, s, network));
	}

	/** Height of the highest whole block of a bridge's deck at one of its points. */
	int deck(int index, RoadNetwork network) {
		int start = bridgeStart[index];
		int end = start + bridgeLength[index] - 1;
		boolean back = x[end] < x[start] || z[end] < z[start];
		return bridge(start, network).base(back ? end - index : index - start);
	}

	/** The points that can affect a chunk, in order, or null if the road does not come near it. */
	@Nullable IntArrayList pointsNear(int chunkX, int chunkZ) {
		return byChunk.get(ChunkPos.pack(chunkX, chunkZ));
	}

	/** Every chunk the road can affect. */
	Iterable<Long> chunks() {
		return byChunk.keySet();
	}

	void write(DataOutputStream out) throws IOException {
		out.writeInt(length);
		for (int i = 0; i < length; i++) {
			out.writeFloat(x[i]);
			out.writeFloat(z[i]);
			out.writeShort(y[i]);
			out.writeShort(floor[i]);
			out.writeByte(kind[i]);
			out.writeByte(look[i]);
		}
	}

	static Road read(DataInputStream in) throws IOException {
		int n = in.readInt();
		if (n < 2 || n > 100_000) {
			throw new IOException("Bad road length " + n);
		}
		float[] x = new float[n];
		float[] z = new float[n];
		short[] y = new short[n];
		short[] floor = new short[n];
		byte[] kind = new byte[n];
		byte[] look = new byte[n];
		for (int i = 0; i < n; i++) {
			x[i] = in.readFloat();
			z[i] = in.readFloat();
			y[i] = in.readShort();
			floor[i] = in.readShort();
			kind[i] = in.readByte();
			look[i] = in.readByte();
			if (look[i] < 0 || look[i] >= BridgeDesign.values().length) {
				throw new IOException("Unknown bridge design " + look[i]);
			}
		}
		return new Road(x, z, y, floor, kind, look);
	}
}
