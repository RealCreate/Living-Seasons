package net.livingseasons.caravans;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: a caravan comes by.
 *
 * @param from     the land it comes from
 * @param fromTown the village there, or empty if this world has not heard its name yet
 */
public record CaravanNews(Land from, String fromTown, Land to, String toTown) implements CustomPacketPayload {
	public static final Type<CaravanNews> TYPE = new Type<>(LivingSeasons.id("caravan_news"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CaravanNews> CODEC = CustomPacketPayload.codec((p, buf) -> {
		buf.writeEnum(p.from);
		buf.writeUtf(p.fromTown);
		buf.writeEnum(p.to);
		buf.writeUtf(p.toTown);
	}, buf -> new CaravanNews(buf.readEnum(Land.class), buf.readUtf(), buf.readEnum(Land.class), buf.readUtf()));

	@Override
	public Type<CaravanNews> type() {
		return TYPE;
	}
}
