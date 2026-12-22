package net.livingseasons.deeds;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Server -> client: the leaderboard, best first. */
public record StandingsPayload(List<Standings.Entry> entries) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<StandingsPayload> TYPE = new CustomPacketPayload.Type<>(LivingSeasons.id("standings"));
	public static final StreamCodec<RegistryFriendlyByteBuf, StandingsPayload> CODEC = StreamCodec.composite(
		Standings.Entry.STREAM_CODEC.apply(ByteBufCodecs.list()), StandingsPayload::entries, StandingsPayload::new);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
