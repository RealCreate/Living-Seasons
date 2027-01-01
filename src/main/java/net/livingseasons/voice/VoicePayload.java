package net.livingseasons.voice;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: this moment of the story is told now. */
public record VoicePayload(String moment) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<VoicePayload> TYPE = new CustomPacketPayload.Type<>(LivingSeasons.id("voice"));
	public static final StreamCodec<RegistryFriendlyByteBuf, VoicePayload> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), VoicePayload::moment, VoicePayload::new);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
