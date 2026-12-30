package net.livingseasons.carving;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the server and the rune mill's book tell each other. */
public final class MillPayloads {
	/** In place of a slot: every plain piece of armor that is carried. */
	public static final int ALL_PLAIN = -1;

	private MillPayloads() {
	}

	/** Server to client: open the book of the rune mill, with the server's numbers. */
	public record Open(BlockPos mill, Salvage.Rules rules) implements CustomPacketPayload {
		public static final Type<Open> TYPE = new Type<>(LivingSeasons.id("mill_open"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.mill);
			p.rules.write(buf);
		}, buf -> new Open(buf.readBlockPos(), Salvage.Rules.read(buf)));

		@Override
		public Type<Open> type() {
			return TYPE;
		}
	}

	/** Server to client: the mill has done its work. */
	public record Done() implements CustomPacketPayload {
		public static final Type<Done> TYPE = new Type<>(LivingSeasons.id("mill_done"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Done> CODEC = CustomPacketPayload.codec((p, buf) -> {
		}, buf -> new Done());

		@Override
		public Type<Done> type() {
			return TYPE;
		}
	}

	/**
	 * Client to server: take the armor in this slot of my inventory apart.
	 *
	 * @param slot  the slot, or {@link #ALL_PLAIN}, which always takes the first grind
	 * @param grind which of the grinds
	 * @param item  the number of the item that the player saw there, so that a late click never takes something else
	 */
	public record Mill(BlockPos mill, int slot, int grind, int item) implements CustomPacketPayload {
		public static final Type<Mill> TYPE = new Type<>(LivingSeasons.id("mill_grind"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Mill> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.mill);
			buf.writeVarInt(p.slot);
			buf.writeVarInt(p.grind);
			buf.writeVarInt(p.item);
		}, buf -> new Mill(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<Mill> type() {
			return TYPE;
		}
	}
}
