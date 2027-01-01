package net.livingseasons.music;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: one of our songs has begun, for the advancements. */
public record HeardPayload(String song) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<HeardPayload> TYPE = new CustomPacketPayload.Type<>(LivingSeasons.id("heard"));
	public static final StreamCodec<RegistryFriendlyByteBuf, HeardPayload> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), HeardPayload::song, HeardPayload::new);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
