package net.livingseasons.worldgen.nether;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Where fortresses will stand, worked out from the seed the same way as the game does it. The land asks first, so that every
 * fortress gets the place it belongs in: the middle of a lava lake or a soul sand valley.
 *
 * <p>The numbers are those of the structure sets betterfortresses:fortress and minecraft:nether_complexes.
 */
final class NetherForts {
	private static final int SPACING = 30, SEPARATION = 20, SALT = 784827271, KEEP_AWAY = 10;
	private static final int GAME_SPACING = 27, GAME_SEPARATION = 4, GAME_SALT = 30084232;

	/** The middle of the first piece, in blocks. */
	record Fort(int x, int z) {
	}

	private final long seed;
	private final boolean yungs;

	/** @param seed the world's seed; only its lower 48 bits matter */
	NetherForts(long seed, boolean yungs) {
		this.seed = seed;
		this.yungs = yungs;
	}

	private int[] spot(int gridX, int gridZ, int spacing, int separation, int salt) {
		Random random = new Random(gridX * 341873128712L + gridZ * 132897987541L + seed + salt);
		return new int[] {gridX * spacing + random.nextInt(spacing - separation), gridZ * spacing + random.nextInt(spacing - separation)};
	}

	/** Bastions, and where the game's own fortresses are in use, those too. Chunk positions. */
	private List<int[]> complexes(int chunkX, int chunkZ, int range) {
		List<int[]> out = new ArrayList<>();
		for (int gx = Math.floorDiv(chunkX - range, GAME_SPACING); gx <= Math.floorDiv(chunkX + range, GAME_SPACING); gx++) {
			for (int gz = Math.floorDiv(chunkZ - range, GAME_SPACING); gz <= Math.floorDiv(chunkZ + range, GAME_SPACING); gz++) {
				int[] at = spot(gx, gz, GAME_SPACING, GAME_SEPARATION, GAME_SALT);
				if (Math.abs(at[0] - chunkX) <= range && Math.abs(at[1] - chunkZ) <= range) {
					out.add(at);
				}
			}
		}
		return out;
	}

	private boolean gamePicksFortress(int[] at) {
		Random random = new Random(seed);
		long a = random.nextLong(), b = random.nextLong();
		return new Random(at[0] * a ^ at[1] * b ^ seed).nextInt(5) < 2;
	}

	/** All fortresses whose middle is at most this many blocks away, along either axis. */
	List<Fort> near(int x, int z, int range) {
		int cx = x >> 4, cz = z >> 4, r = (range >> 4) + 1;
		List<Fort> out = new ArrayList<>();
		if (!yungs) {
			for (int[] at : complexes(cx, cz, r)) {
				if (gamePicksFortress(at)) {
					out.add(new Fort(at[0] * 16 + 8, at[1] * 16 + 8));
				}
			}
			return out;
		}
		for (int gx = Math.floorDiv(cx - r, SPACING); gx <= Math.floorDiv(cx + r, SPACING); gx++) {
			for (int gz = Math.floorDiv(cz - r, SPACING); gz <= Math.floorDiv(cz + r, SPACING); gz++) {
				int[] at = spot(gx, gz, SPACING, SEPARATION, SALT);
				if (Math.abs(at[0] - cx) <= r && Math.abs(at[1] - cz) <= r && complexes(at[0], at[1], KEEP_AWAY).isEmpty()) {
					out.add(new Fort(at[0] * 16 + 8, at[1] * 16 + 8));
				}
			}
		}
		return out;
	}

	/** Whether a bastion may stand this close, in blocks. */
	boolean nearBastion(int x, int z, int range) {
		return !complexes(x >> 4, z >> 4, range >> 4).isEmpty();
	}
}
