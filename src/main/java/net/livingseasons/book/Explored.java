package net.livingseasons.book;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.skills.Exploring;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

/**
 * The land each player has seen, in every dimension: what lies within sight of where they went. The maps show this and nothing else.
 * It is kept as one bit for every 32 by 32 blocks, 256 of them together.
 */
public final class Explored {
	/** Blocks along one side of what one bit stands for, as a power of two. */
	private static final int GRAIN = 5;
	/** How far a player sees, in blocks. */
	public static final int SIGHT = 176;
	private static final int WORDS = 4;

	private static final AttachmentType<Map<ResourceKey<Level>, Land>> LAND = AttachmentRegistry.create(LivingSeasons.id("map_land"),
		b -> b.persistent(Codec.unboundedMap(Level.RESOURCE_KEY_CODEC, Land.CODEC).xmap(HashMap::new, Map::copyOf)).copyOnDeath());

	private Explored() {
	}

	/** What one player has seen of one dimension. */
	public static final class Land {
		/** Where the player was last, then for every piece of land its place and its bits. */
		static final Codec<Land> CODEC = Codec.LONG_STREAM.xmap(numbers -> new Land(numbers.toArray()), Land::numbers);

		private final Map<Long, long[]> pieces = new HashMap<>();
		/** The chunk where the player was last. */
		private long last = Long.MIN_VALUE;

		private Land() {
		}

		private Land(long[] numbers) {
			last = numbers.length > 0 ? numbers[0] : last;
			for (int i = 1; i + WORDS < numbers.length; i += WORDS + 1) {
				pieces.put(numbers[i], Arrays.copyOfRange(numbers, i + 1, i + 1 + WORDS));
			}
		}

		private LongStream numbers() {
			return LongStream.concat(LongStream.of(last), pieces.entrySet().stream().flatMapToLong(piece -> LongStream.concat(LongStream.of(piece.getKey()), Arrays.stream(piece.getValue()))));
		}

		private static long piece(int cellX, int cellZ) {
			return (long) (cellX >> 4) << 32 | cellZ >> 4 & 0xFFFFFFFFL;
		}

		private static int bit(int cellX, int cellZ) {
			return (cellZ & 15) << 4 | cellX & 15;
		}

		/** Whether a block lies in land that was seen. */
		public boolean has(int x, int z) {
			int cellX = x >> GRAIN, cellZ = z >> GRAIN;
			long[] bits = pieces.get(piece(cellX, cellZ));
			int bit = bit(cellX, cellZ);
			return bits != null && (bits[bit >> 6] & 1L << (bit & 63)) != 0;
		}

		/** Adds all land around a place. Returns whether any of it was new. */
		private boolean see(double x, double z, int sight) {
			boolean fresh = false;
			for (int cellZ = Mth.floor(z - sight) >> GRAIN; cellZ <= Mth.floor(z + sight) >> GRAIN; cellZ++) {
				for (int cellX = Mth.floor(x - sight) >> GRAIN; cellX <= Mth.floor(x + sight) >> GRAIN; cellX++) {
					double dx = (cellX + 0.5) * (1 << GRAIN) - x, dz = (cellZ + 0.5) * (1 << GRAIN) - z;
					if (dx * dx + dz * dz <= sight * sight) {
						long[] bits = pieces.computeIfAbsent(piece(cellX, cellZ), key -> new long[WORDS]);
						int bit = bit(cellX, cellZ);
						fresh |= (bits[bit >> 6] & 1L << (bit & 63)) == 0;
						bits[bit >> 6] |= 1L << (bit & 63);
					}
				}
			}
			return fresh;
		}

		private Land copy() {
			Land out = new Land();
			pieces.forEach((piece, bits) -> out.pieces.put(piece, bits.clone()));
			return out;
		}
	}

	/** What a player has seen of a dimension by now. It does not change any more, so other threads may ask it. */
	public static Land of(ServerPlayer player, ResourceKey<Level> dimension) {
		Land land = all(player).get(dimension);
		return land == null ? new Land() : land.copy();
	}

	/** How many pieces of 32 by 32 blocks a player has seen, in all dimensions. */
	public static int seen(ServerPlayer player) {
		return all(player).values().stream().flatMap(land -> land.pieces.values().stream()).flatMapToLong(Arrays::stream).mapToInt(Long::bitCount).sum();
	}

	public static boolean has(ServerPlayer player, ResourceKey<Level> dimension, int x, int z) {
		Land land = all(player).get(dimension);
		return land != null && land.has(x, z);
	}

	private static Map<ResourceKey<Level>, Land> all(ServerPlayer player) {
		Map<ResourceKey<Level>, Land> all = player.getAttached(LAND);
		if (all == null) {
			all = new HashMap<>();
			// Before this map there was only the coarser memory of the Exploration skill. It counts too.
			for (ServerLevel level : player.level().getServer().getAllLevels()) {
				Land land = new Land();
				Exploring.eachStretch(player, level.dimension(), (x, z) -> {
					land.see(x, z, SIGHT + 40);
					land.last = chunk(x, z);
				});
				if (!land.pieces.isEmpty()) {
					all.put(level.dimension(), land);
				}
			}
			player.setAttached(LAND, all);
		}
		return all;
	}

	private static long chunk(int x, int z) {
		return (long) (x >> 4) << 32 | z >> 4 & 0xFFFFFFFFL;
	}

	/** Every dimension the player has been to, and where in it they were last. */
	public static List<GlobalPos> places(ServerPlayer player) {
		List<GlobalPos> out = new ArrayList<>();
		all(player).forEach((dimension, land) -> out.add(GlobalPos.of(dimension, new BlockPos((int) (land.last >> 32) * 16 + 8, 0, (int) land.last * 16 + 8))));
		return out;
	}

	/** One look around. */
	public static void look(ServerPlayer player) {
		if (player.isSpectator()) {
			return;
		}
		Map<ResourceKey<Level>, Land> all = all(player);
		Land land = all.computeIfAbsent(player.level().dimension(), key -> new Land());
		long here = chunk(player.getBlockX(), player.getBlockZ());
		if (here != land.last) {
			land.last = here;
			if (land.see(player.getX(), player.getZ(), SIGHT)) {
				player.setAttached(LAND, all); // marks it for saving
			}
		}
	}
}
