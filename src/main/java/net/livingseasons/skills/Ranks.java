package net.livingseasons.skills;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.HashMap;
import java.util.Map;

/** A player's mission progress on every track. Immutable: changes make a new copy, which the attachment syncs to that player. */
public record Ranks(Map<String, Integer> progress) {
	public static final Ranks EMPTY = new Ranks(Map.of());

	public static final Codec<Ranks> CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT).xmap(Ranks::new, Ranks::progress);
	public static final StreamCodec<RegistryFriendlyByteBuf, Ranks> STREAM_CODEC =
		ByteBufCodecs.<RegistryFriendlyByteBuf, String, Integer, Map<String, Integer>>map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT)
			.map(Ranks::new, Ranks::progress);

	public Ranks {
		progress = Map.copyOf(progress);
	}

	public int progress(Track track) {
		return progress.getOrDefault(track.id, 0);
	}

	public int rank(Track track) {
		return track.rankFor(progress(track));
	}

	public Ranks with(Track track, int value) {
		Map<String, Integer> copy = new HashMap<>(progress);
		copy.put(track.id, Math.max(0, value));
		return new Ranks(copy);
	}
}
