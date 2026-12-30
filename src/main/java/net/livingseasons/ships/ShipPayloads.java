package net.livingseasons.ships;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/** What players ask the server for. All but the last two are about the ship whose book is open. */
public final class ShipPayloads {
	public static final int LONGEST_NAME = 32;

	private ShipPayloads() {
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(LivingSeasons.id("ship_" + name));
	}

	public enum Ask {
		UPGRADE, UNLOAD
	}

	public record Work(int ask) implements CustomPacketPayload {
		public static final Type<Work> TYPE = ShipPayloads.type("work");
		public static final StreamCodec<RegistryFriendlyByteBuf, Work> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Work::ask, Work::new);

		@Override
		public Type<Work> type() {
			return TYPE;
		}
	}

	public record Paint(ShipLook look) implements CustomPacketPayload {
		public static final Type<Paint> TYPE = ShipPayloads.type("paint");
		public static final StreamCodec<RegistryFriendlyByteBuf, Paint> CODEC = StreamCodec.composite(ShipLook.STREAM_CODEC, Paint::look, Paint::new);

		@Override
		public Type<Paint> type() {
			return TYPE;
		}
	}

	public record Rename(String name) implements CustomPacketPayload {
		public static final Type<Rename> TYPE = ShipPayloads.type("rename");
		public static final StreamCodec<RegistryFriendlyByteBuf, Rename> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(LONGEST_NAME), Rename::name, Rename::new);

		@Override
		public Type<Rename> type() {
			return TYPE;
		}
	}

	/** Takes someone into the crew, or out of it. */
	public record Enlist(UUID who) implements CustomPacketPayload {
		public static final Type<Enlist> TYPE = ShipPayloads.type("enlist");
		public static final StreamCodec<RegistryFriendlyByteBuf, Enlist> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Enlist::who, Enlist::new);

		@Override
		public Type<Enlist> type() {
			return TYPE;
		}
	}

	/** A click on a part of a ship that is outside the box the game knows of. */
	public record Touch(int ship, boolean hit) implements CustomPacketPayload {
		public static final Type<Touch> TYPE = ShipPayloads.type("touch");
		public static final StreamCodec<RegistryFriendlyByteBuf, Touch> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Touch::ship, ByteBufCodecs.BOOL, Touch::hit, Touch::new);

		@Override
		public Type<Touch> type() {
			return TYPE;
		}
	}

	/** Fires the cannon on the side that the player looks to. */
	public record Fire() implements CustomPacketPayload {
		public static final Type<Fire> TYPE = ShipPayloads.type("fire");
		public static final StreamCodec<RegistryFriendlyByteBuf, Fire> CODEC = StreamCodec.unit(new Fire());

		@Override
		public Type<Fire> type() {
			return TYPE;
		}
	}
}
