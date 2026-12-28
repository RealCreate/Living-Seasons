package net.livingseasons.net;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: the settings of the server that a player's own game has to know, as JSON. Sent on join. */
public record RulesPayload(String json) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<RulesPayload> TYPE = new CustomPacketPayload.Type<>(LivingSeasons.id("rules"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RulesPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(1 << 18), RulesPayload::json,
		RulesPayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
