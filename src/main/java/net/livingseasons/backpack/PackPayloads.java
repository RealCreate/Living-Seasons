package net.livingseasons.backpack;

import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class PackPayloads {
	private PackPayloads() {
	}

	public enum Ask {
		/** Open the backpack that I wear. The others are about the one that is open. */
		OPEN, UPGRADE, SEW, TURN, SORT, TAKE_OFF,
		/** Everything into the storage, every stack filled up out of it, and the ledger itself. */
		UNLOAD, REFILL, LEDGER
	}

	/**
	 * Client to server.
	 *
	 * @param about for {@link Ask#SEW} and {@link Ask#TURN} the kind of dragon. For {@link Ask#UPGRADE} the level that it would
	 *              reach, so that a second click on its way does nothing unexpected
	 */
	public record Do(Ask ask, int about) implements CustomPacketPayload {
		public static final Type<Do> TYPE = new Type<>(LivingSeasons.id("backpack"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Do> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT.map(i -> Ask.values()[Math.clamp(i, 0, Ask.values().length - 1)], Ask::ordinal), Do::ask, ByteBufCodecs.VAR_INT, Do::about, Do::new);

		public static Do of(Ask ask) {
			return new Do(ask, 0);
		}

		public static Do of(Ask ask, DragonKind kind) {
			return new Do(ask, kind.ordinal());
		}

		@Override
		public Type<Do> type() {
			return TYPE;
		}
	}
}
