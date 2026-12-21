package net.livingseasons.net;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: the season clock, wind and storm state. Sent on join and every few seconds. */
public record SeasonSyncPayload(long yearTicks, int daysPerSeason, float windAngle, float windStrength, boolean stormy)
	implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SeasonSyncPayload> TYPE = new CustomPacketPayload.Type<>(LivingSeasons.id("sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SeasonSyncPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_LONG, SeasonSyncPayload::yearTicks,
		ByteBufCodecs.VAR_INT, SeasonSyncPayload::daysPerSeason,
		ByteBufCodecs.FLOAT, SeasonSyncPayload::windAngle,
		ByteBufCodecs.FLOAT, SeasonSyncPayload::windStrength,
		ByteBufCodecs.BOOL, SeasonSyncPayload::stormy,
		SeasonSyncPayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
