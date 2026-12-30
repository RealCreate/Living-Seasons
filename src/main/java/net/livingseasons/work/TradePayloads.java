package net.livingseasons.work;

import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;

/** What the server and the client tell each other about the trade of a home village, and about its dragons. */
public final class TradePayloads {
	private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM = ByteBufCodecs.registry(Registries.ITEM);
	private static final StreamCodec<RegistryFriendlyByteBuf, Component> TEXT = ComponentSerialization.TRUSTED_STREAM_CODEC;

	private TradePayloads() {
	}

	/**
	 * Server to client: what can be sold and bought, and how the last trips went.
	 *
	 * @param store  whether there is a storehouse
	 * @param trader whether anyone does the job
	 */
	public record TradePage(String town, boolean store, boolean trader, List<Ware> wares, List<Component> news) implements CustomPacketPayload {
		/**
		 * @param per  how many are worth an emerald, or how many one buys
		 * @param much for what is sold, how much of it stays at home, or -1 if it is not sold. For what is bought, how much there should be, or 0.
		 * @param now  the price of today, in percent of the best
		 */
		public record Ware(Item item, boolean buy, int per, int have, int much, int now) {
			static final StreamCodec<RegistryFriendlyByteBuf, Ware> CODEC = StreamCodec.of((buf, w) -> {
				ITEM.encode(buf, w.item);
				buf.writeBoolean(w.buy);
				buf.writeVarInt(w.per);
				buf.writeVarInt(w.have);
				buf.writeVarInt(w.much + 1);
				buf.writeVarInt(w.now);
			}, buf -> new Ware(ITEM.decode(buf), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1, buf.readVarInt()));
		}

		public static final Type<TradePage> TYPE = new Type<>(LivingSeasons.id("trade_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, TradePage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.town);
			buf.writeBoolean(p.store);
			buf.writeBoolean(p.trader);
			Ware.CODEC.apply(ByteBufCodecs.list()).encode(buf, p.wares);
			TEXT.apply(ByteBufCodecs.list()).encode(buf, p.news);
		}, buf -> new TradePage(buf.readUtf(), buf.readBoolean(), buf.readBoolean(), Ware.CODEC.apply(ByteBufCodecs.list()).decode(buf), TEXT.apply(ByteBufCodecs.list()).decode(buf)));

		@Override
		public Type<TradePage> type() {
			return TYPE;
		}
	}

	/** Client to server. @param much as in {@link TradePage.Ware}, -1 to take it off the list, or -2 only to see the page */
	public record TradeAsk(Item item, boolean buy, int much) implements CustomPacketPayload {
		public static final Type<TradeAsk> TYPE = new Type<>(LivingSeasons.id("trade_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, TradeAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			ITEM.encode(buf, p.item);
			buf.writeBoolean(p.buy);
			buf.writeInt(p.much);
		}, buf -> new TradeAsk(ITEM.decode(buf), buf.readBoolean(), buf.readInt()));

		public TradeAsk() {
			this(Items.EMERALD, false, -2);
		}

		@Override
		public Type<TradeAsk> type() {
			return TYPE;
		}
	}

	/** Server to client: the dragons that stay at the roosts of a village. @param food how many plain meals there are in the storehouse */
	public record RoostPage(String town, boolean roost, boolean keeper, int food, List<Guest> dragons) implements CustomPacketPayload {
		/**
		 * @param diet   what it gets to eat: the number of a kind, or -1 for plain meat
		 * @param health in percent
		 * @param scales minutes until its scales are loose, or -1 if nobody brushes it
		 * @param mine   whether the player may choose its food
		 */
		public record Guest(int id, String name, String owner, DragonKind kind, float growth, int health, int scales, int diet, boolean mine) {
			static final StreamCodec<RegistryFriendlyByteBuf, Guest> CODEC = StreamCodec.of((buf, g) -> {
				buf.writeVarInt(g.id);
				buf.writeUtf(g.name);
				buf.writeUtf(g.owner);
				buf.writeEnum(g.kind);
				buf.writeFloat(g.growth);
				buf.writeVarInt(g.health);
				buf.writeVarInt(g.scales + 1);
				buf.writeVarInt(g.diet + 1);
				buf.writeBoolean(g.mine);
			}, buf -> new Guest(buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readEnum(DragonKind.class), buf.readFloat(), buf.readVarInt(), buf.readVarInt() - 1, buf.readVarInt() - 1, buf.readBoolean()));
		}

		public static final Type<RoostPage> TYPE = new Type<>(LivingSeasons.id("roost_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RoostPage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.town);
			buf.writeBoolean(p.roost);
			buf.writeBoolean(p.keeper);
			buf.writeVarInt(p.food);
			Guest.CODEC.apply(ByteBufCodecs.list()).encode(buf, p.dragons);
		}, buf -> new RoostPage(buf.readUtf(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), Guest.CODEC.apply(ByteBufCodecs.list()).decode(buf)));

		@Override
		public Type<RoostPage> type() {
			return TYPE;
		}
	}

	/** Client to server: what a dragon gets to eat. @param dragon -1 only to see the page */
	public record RoostAsk(int dragon, int diet) implements CustomPacketPayload {
		public static final Type<RoostAsk> TYPE = new Type<>(LivingSeasons.id("roost_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RoostAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeInt(p.dragon);
			buf.writeInt(p.diet);
		}, buf -> new RoostAsk(buf.readInt(), buf.readInt()));

		@Override
		public Type<RoostAsk> type() {
			return TYPE;
		}
	}
}
