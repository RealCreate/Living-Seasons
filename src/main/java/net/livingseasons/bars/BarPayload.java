package net.livingseasons.bars;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.UUID;

/** Server -> client: the helpers of the boss with this bar, and whether nothing hurts it while they stand. */
public record BarPayload(UUID bar, boolean closed, List<Group> groups) implements CustomPacketPayload {
	/** So many of one kind, of which so many still stand. */
	public record Group(int helper, int alive, int total) {
		static final StreamCodec<io.netty.buffer.ByteBuf, Group> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Group::helper, ByteBufCodecs.VAR_INT, Group::alive, ByteBufCodecs.VAR_INT, Group::total, Group::new);
	}

	public static final CustomPacketPayload.Type<BarPayload> TYPE = new CustomPacketPayload.Type<>(LivingSeasons.id("boss_bar"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BarPayload> CODEC = StreamCodec.composite(
		UUIDUtil.STREAM_CODEC, BarPayload::bar,
		ByteBufCodecs.BOOL, BarPayload::closed,
		Group.CODEC.apply(ByteBufCodecs.list(16)), BarPayload::groups,
		BarPayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
