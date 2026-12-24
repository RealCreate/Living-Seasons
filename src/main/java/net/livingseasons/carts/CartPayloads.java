package net.livingseasons.carts;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the book of a cart asks the server for. It is always about the cart whose book is open. */
public final class CartPayloads {
	public static final int LONGEST_NAME = 32;

	private CartPayloads() {
	}

	public enum Ask {
		UPGRADE, UNHARNESS, UNLOAD
	}

	public record Work(int ask) implements CustomPacketPayload {
		public static final Type<Work> TYPE = new Type<>(LivingSeasons.id("cart_work"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Work> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Work::ask, Work::new);

		@Override
		public Type<Work> type() {
			return TYPE;
		}
	}

	public record Paint(CartLook look) implements CustomPacketPayload {
		public static final Type<Paint> TYPE = new Type<>(LivingSeasons.id("cart_paint"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Paint> CODEC = StreamCodec.composite(CartLook.STREAM_CODEC, Paint::look, Paint::new);

		@Override
		public Type<Paint> type() {
			return TYPE;
		}
	}

	public record Rename(String name) implements CustomPacketPayload {
		public static final Type<Rename> TYPE = new Type<>(LivingSeasons.id("cart_rename"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Rename> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(LONGEST_NAME), Rename::name, Rename::new);

		@Override
		public Type<Rename> type() {
			return TYPE;
		}
	}
}
