package net.livingseasons.robbers;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class RobberPayloads {
	private RobberPayloads() {
	}

	/**
	 * Server to client: someone is free and asks where to go.
	 *
	 * @param town the village they come from, or empty if this player was never there
	 * @param home the village where the player lives, or empty
	 */
	public record Page(int villager, String town, String home) implements CustomPacketPayload {
		public static final Type<Page> TYPE = new Type<>(LivingSeasons.id("rescue_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Page> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.villager);
			buf.writeUtf(p.town);
			buf.writeUtf(p.home);
		}, buf -> new Page(buf.readVarInt(), buf.readUtf(), buf.readUtf()));

		@Override
		public Type<Page> type() {
			return TYPE;
		}
	}

	/** Client to server: where they go. With us is the village where the player lives. */
	public record Answer(int villager, boolean withUs) implements CustomPacketPayload {
		public static final Type<Answer> TYPE = new Type<>(LivingSeasons.id("rescue_answer"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.villager);
			buf.writeBoolean(p.withUs);
		}, buf -> new Answer(buf.readVarInt(), buf.readBoolean()));

		@Override
		public Type<Answer> type() {
			return TYPE;
		}
	}
}
