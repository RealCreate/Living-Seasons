package net.livingseasons.band;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the server and the client tell each other about bands and the quest line. */
public final class BandPayloads {
	private BandPayloads() {
	}

	/** Server to client: open the book of the quest line and the band. */
	public record Open() implements CustomPacketPayload {
		public static final Type<Open> TYPE = new Type<>(LivingSeasons.id("band_open"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.unit(new Open());

		@Override
		public Type<Open> type() {
			return TYPE;
		}
	}

	/** Server to client: something of the quest line, or an army, on a card at the edge. The texts are translation keys. */
	public record News(String title, String text, String name, Sign sign) implements CustomPacketPayload {
		public enum Sign {
			STORY, DONE, FRIEND, ARMY
		}

		public static final Type<News> TYPE = new Type<>(LivingSeasons.id("band_news"));
		public static final StreamCodec<RegistryFriendlyByteBuf, News> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.title);
			buf.writeUtf(p.text);
			buf.writeUtf(p.name);
			buf.writeEnum(p.sign);
		}, buf -> new News(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readEnum(Sign.class)));

		@Override
		public Type<News> type() {
			return TYPE;
		}
	}

	/** Client to server: an order for one member, or for all of them with 0. */
	public record Tell(int member, Command command) implements CustomPacketPayload {
		public enum Command {
			FOLLOW, HOLD, REST, CHARGE,
			/** A soldier goes home for good. */
			DISMISS
		}

		public static final Type<Tell> TYPE = new Type<>(LivingSeasons.id("band_tell"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Tell> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.member);
			buf.writeEnum(p.command);
		}, buf -> new Tell(buf.readVarInt(), buf.readEnum(Command.class)));

		@Override
		public Type<Tell> type() {
			return TYPE;
		}
	}
}
