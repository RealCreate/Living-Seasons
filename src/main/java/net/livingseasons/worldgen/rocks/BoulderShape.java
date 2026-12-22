package net.livingseasons.worldgen.rocks;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * The outline of a hand-made boulder. They are from Dannypan's boulder pack (CC BY 4.0, see CREDITS.txt next to the file),
 * packed by tools/worldgen/build_boulders.py. Worlds depend on them, so only add new ones.
 */
record BoulderShape(int width, int height, int length, byte[] bits) {
	private static final String FILE = "/data/livingseasons/boulders/shapes.bin.gz";
	private static final Map<Integer, BoulderShape> ALL = load();

	/** @param size 20, 30 or 40, about how many blocks the largest ones measure */
	static BoulderShape of(int size, int number) {
		BoulderShape shape = ALL.get(size * 100 + number);
		if (shape == null) {
			throw new IllegalArgumentException("No boulder " + number + " of size " + size);
		}
		return shape;
	}

	boolean full(int x, int y, int z) {
		if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= length) {
			return false;
		}
		int i = (y * length + z) * width + x;
		return (bits[i >> 3] >> (i & 7) & 1) != 0;
	}

	private static Map<Integer, BoulderShape> load() {
		Map<Integer, BoulderShape> out = new HashMap<>();
		try (InputStream file = BoulderShape.class.getResourceAsStream(FILE)) {
			if (file == null) {
				throw new IllegalStateException(FILE + " is missing");
			}
			DataInputStream in = new DataInputStream(new GZIPInputStream(file));
			for (int left = in.readUnsignedByte(); left > 0; left--) {
				int id = in.readUnsignedByte() * 100 + in.readUnsignedByte();
				int w = in.readUnsignedByte(), h = in.readUnsignedByte(), l = in.readUnsignedByte();
				out.put(id, new BoulderShape(w, h, l, in.readNBytes((w * h * l + 7) / 8)));
			}
		} catch (IOException e) {
			throw new IllegalStateException("Could not read " + FILE, e);
		}
		return out;
	}
}
