package net.livingseasons.villagers;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/** What the server and the client tell each other about villages. */
public final class VillagePayloads {
	private VillagePayloads() {
	}

	/**
	 * Server to client: you walked into a village, or it thinks differently of you now.
	 *
	 * @param why    what changed it, empty when you just came in
	 * @param levels where the levels above the lowest begin
	 */
	public record News(String town, int before, int after, String why, int[] levels) implements CustomPacketPayload {
		public static final Type<News> TYPE = new Type<>(LivingSeasons.id("village_news"));
		public static final StreamCodec<RegistryFriendlyByteBuf, News> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.town);
			buf.writeVarInt(p.before);
			buf.writeVarInt(p.after);
			buf.writeUtf(p.why);
			buf.writeVarIntArray(p.levels);
		}, buf -> new News(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readVarIntArray()));

		@Override
		public Type<News> type() {
			return TYPE;
		}
	}

	/** Server to client: the trading screen that just opened belongs to this villager, who has something to ask of you. */
	public record Counter(int villager, String town, int points, int[] levels, boolean waiting) implements CustomPacketPayload {
		public static final Type<Counter> TYPE = new Type<>(LivingSeasons.id("village_counter"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Counter> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.villager);
			buf.writeUtf(p.town);
			buf.writeVarInt(p.points);
			buf.writeVarIntArray(p.levels);
			buf.writeBoolean(p.waiting);
		}, buf -> new Counter(buf.readVarInt(), buf.readUtf(), buf.readVarInt(), buf.readVarIntArray(), buf.readBoolean()));

		@Override
		public Type<Counter> type() {
			return TYPE;
		}
	}

	/** Server to client: open the quest book of a master, or show it anew. */
	public record Offers(int villager, String town, String townName, String job, int points, int[] levels, List<Quests.Offer> offers) implements CustomPacketPayload {
		public static final Type<Offers> TYPE = new Type<>(LivingSeasons.id("village_offers"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Offers> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.villager);
			buf.writeUtf(p.town);
			buf.writeUtf(p.townName);
			buf.writeUtf(p.job);
			buf.writeVarInt(p.points);
			buf.writeVarIntArray(p.levels);
			buf.writeVarInt(p.offers.size());
			p.offers.forEach(o -> o.write(buf));
		}, buf -> {
			int villager = buf.readVarInt();
			String town = buf.readUtf();
			String name = buf.readUtf();
			String job = buf.readUtf();
			int points = buf.readVarInt();
			int[] levels = buf.readVarIntArray();
			List<Quests.Offer> offers = new ArrayList<>();
			for (int n = buf.readVarInt(); n > 0; n--) {
				offers.add(Quests.Offer.read(buf));
			}
			return new Offers(villager, town, name, job, points, levels, offers);
		});

		@Override
		public Type<Offers> type() {
			return TYPE;
		}
	}

	public enum Wish {
		/** Show me your quests. */
		OPEN,
		/** Back to the trades. */
		TRADE,
		ACCEPT,
		HAND_IN,
		/** Forget about it. Needs no villager. */
		GIVE_UP
	}

	/**
	 * Client to server.
	 *
	 * @param quest which one, for the last three
	 */
	public record Ask(Wish wish, int villager, String quest) implements CustomPacketPayload {
		public static final Type<Ask> TYPE = new Type<>(LivingSeasons.id("village_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeEnum(p.wish);
			buf.writeVarInt(p.villager);
			buf.writeUtf(p.quest);
		}, buf -> new Ask(buf.readEnum(Wish.class), buf.readVarInt(), buf.readUtf()));

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}
}
