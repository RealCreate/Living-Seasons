package net.livingseasons.music;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: whether the player is in a village, and a song that has to play now ("" for none). */
public record MusicPayload(boolean village, String cue) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<MusicPayload> TYPE = new CustomPacketPayload.Type<>(LivingSeasons.id("music"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MusicPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, MusicPayload::village,
		ByteBufCodecs.stringUtf8(32), MusicPayload::cue,
		MusicPayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
