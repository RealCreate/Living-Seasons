package net.livingseasons.net;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> client: the player's body temperature and where it is heading, both from -1 (freezing)
 * to 1 (overheating), 0 is comfortable. Not sent at all on the "cozy" difficulty.
 */
public record BodyTemperaturePayload(float body, float target) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<BodyTemperaturePayload> TYPE = new CustomPacketPayload.Type<>(LivingSeasons.id("body_temperature"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BodyTemperaturePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.FLOAT, BodyTemperaturePayload::body,
		ByteBufCodecs.FLOAT, BodyTemperaturePayload::target,
		BodyTemperaturePayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
