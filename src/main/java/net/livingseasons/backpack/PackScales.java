package net.livingseasons.backpack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/**
 * The scales of the seven kinds of dragons on a backpack, one of each at most. Each gives it a power of its own, which its
 * wearer can put to rest.
 *
 * @param sewn    a bit for each kind that is on it, in the order of {@link DragonKind}
 * @param resting a bit for each kind whose power rests
 */
public record PackScales(int sewn, int resting) {
	public static final PackScales NONE = new PackScales(0, 0);
	private static final int KINDS = DragonKind.values().length;
	public static final PackScales ALL = new PackScales((1 << KINDS) - 1, 0);
	private static final Codec<Integer> BITS = DragonKind.CODEC.listOf().xmap(PackScales::bits, PackScales::kinds);
	public static final Codec<PackScales> CODEC = RecordCodecBuilder.create(i -> i.group(
		BITS.optionalFieldOf("kinds", 0).forGetter(PackScales::sewn), BITS.optionalFieldOf("resting", 0).forGetter(PackScales::resting)).apply(i, PackScales::new));
	public static final StreamCodec<ByteBuf, PackScales> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PackScales::sewn, ByteBufCodecs.VAR_INT, PackScales::resting, PackScales::new);

	private static int bits(List<DragonKind> kinds) {
		int out = 0;
		for (DragonKind kind : kinds) {
			out |= 1 << kind.ordinal();
		}
		return out;
	}

	private static List<DragonKind> kinds(int bits) {
		List<DragonKind> out = new ArrayList<>();
		for (DragonKind kind : DragonKind.values()) {
			if ((bits >> kind.ordinal() & 1) != 0) {
				out.add(kind);
			}
		}
		return out;
	}

	public List<DragonKind> kinds() {
		return kinds(sewn);
	}

	public boolean has(DragonKind kind) {
		return (sewn >> kind.ordinal() & 1) != 0;
	}

	/** Whether the power of this kind is there and awake. */
	public boolean works(DragonKind kind) {
		return ((sewn & ~resting) >> kind.ordinal() & 1) != 0;
	}

	public int size() {
		return Integer.bitCount(sewn);
	}

	public boolean whole() {
		return size() == KINDS;
	}

	public PackScales with(DragonKind kind) {
		return new PackScales(sewn | 1 << kind.ordinal(), resting & ~(1 << kind.ordinal()));
	}

	PackScales turned(DragonKind kind) {
		return new PackScales(sewn, resting ^ 1 << kind.ordinal());
	}
}
