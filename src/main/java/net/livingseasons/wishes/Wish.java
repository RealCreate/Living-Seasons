package net.livingseasons.wishes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Optional;
import java.util.UUID;

/**
 * The dragon that a player is looking for, on behalf of a village. Never changes: every change makes a new one, so that it is
 * saved and sent.
 *
 * @param certain whether the village wished for this very breed, or for any
 * @param where   the nest, and once it is led where it was seen last
 * @param trust   from 0 to {@link #TRUSTS}
 */
public record Wish(String town, String townName, BlockPos center, String breed, boolean certain, BlockPos where, int trust, Optional<UUID> dragon) {
	/** So much trust and it comes along. */
	public static final int TRUSTS = 6;

	static final Codec<Wish> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("town").forGetter(Wish::town),
		Codec.STRING.fieldOf("name").forGetter(Wish::townName),
		BlockPos.CODEC.fieldOf("center").forGetter(Wish::center),
		Codec.STRING.fieldOf("breed").forGetter(Wish::breed),
		Codec.BOOL.fieldOf("certain").forGetter(Wish::certain),
		BlockPos.CODEC.fieldOf("where").forGetter(Wish::where),
		Codec.INT.optionalFieldOf("trust", 0).forGetter(Wish::trust),
		UUIDUtil.CODEC.optionalFieldOf("dragon").forGetter(Wish::dragon)
	).apply(i, Wish::new));
	static final StreamCodec<RegistryFriendlyByteBuf, Wish> STREAM_CODEC = StreamCodec.of((buf, w) -> {
		buf.writeUtf(w.town);
		buf.writeUtf(w.townName);
		buf.writeBlockPos(w.center);
		buf.writeUtf(w.breed);
		buf.writeBoolean(w.certain);
		buf.writeBlockPos(w.where);
		buf.writeVarInt(w.trust);
		buf.writeBoolean(w.dragon.isPresent());
	}, buf -> new Wish(buf.readUtf(), buf.readUtf(), buf.readBlockPos(), buf.readUtf(), buf.readBoolean(), buf.readBlockPos(), buf.readVarInt(), buf.readBoolean() ? Optional.of(net.minecraft.util.Util.NIL_UUID) : Optional.empty()));

	/** It comes along already. */
	public boolean isLed() {
		return trust >= TRUSTS;
	}

	/** Somebody has seen it. */
	public boolean isFound() {
		return dragon.isPresent();
	}

	Wish at(BlockPos where) {
		return new Wish(town, townName, center, breed, certain, where, trust, dragon);
	}

	Wish trusting(int trust) {
		return new Wish(town, townName, center, breed, certain, where, Math.clamp(trust, 0, TRUSTS), dragon);
	}

	Wish with(Optional<UUID> dragon) {
		return new Wish(town, townName, center, breed, certain, where, trust, dragon);
	}
}
