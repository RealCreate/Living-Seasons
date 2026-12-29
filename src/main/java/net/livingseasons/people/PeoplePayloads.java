package net.livingseasons.people;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** What the server and the client tell each other about the people of a village. */
public final class PeoplePayloads {
	private static final StreamCodec<RegistryFriendlyByteBuf, List<String>> NAMES = ByteBufCodecs.STRING_UTF8.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list());

	private PeoplePayloads() {
	}

	/** Server to client: the trading screen that just opened belongs to someone who has a name. */
	public record Counter(int villager) implements CustomPacketPayload {
		public static final Type<Counter> TYPE = new Type<>(LivingSeasons.id("person_counter"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Counter> CODEC = CustomPacketPayload.codec((p, buf) -> buf.writeVarInt(p.villager), buf -> new Counter(buf.readVarInt()));

		@Override
		public Type<Counter> type() {
			return TYPE;
		}
	}

	/** Whether someone belongs to the village of the player who talks with them. */
	public enum Belongs {
		/** The player doesn't live here. */
		NO_MATTER,
		YES, NO
	}

	/**
	 * Server to client: open the page of someone, or show it anew.
	 *
	 * @param line  what they say
	 * @param wish  what they would like to have, or nothing
	 * @param trade whether they have something to trade
	 */
	public record Page(int villager, String town, Component line, ItemStack wish, List<String> children, boolean trade, boolean quests, Belongs belongs) implements CustomPacketPayload {
		public static final Type<Page> TYPE = new Type<>(LivingSeasons.id("person_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Page> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.villager);
			buf.writeUtf(p.town);
			ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, p.line);
			ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.wish);
			NAMES.encode(buf, p.children);
			buf.writeBoolean(p.trade);
			buf.writeBoolean(p.quests);
			buf.writeEnum(p.belongs);
		}, buf -> new Page(buf.readVarInt(), buf.readUtf(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), NAMES.decode(buf),
			buf.readBoolean(), buf.readBoolean(), buf.readEnum(Belongs.class)));

		@Override
		public Type<Page> type() {
			return TYPE;
		}
	}

	public enum Choice {
		OPEN, CHAT, JOKE, NEWS, GIVE, TRADE, QUESTS, JOIN, LEAVE, LIVE, SPLIT
	}

	/** Client to server: what the player says to someone. */
	public record Say(int villager, Choice choice) implements CustomPacketPayload {
		public static final Type<Say> TYPE = new Type<>(LivingSeasons.id("person_say"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Say> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.villager);
			buf.writeEnum(p.choice);
		}, buf -> new Say(buf.readVarInt(), buf.readEnum(Choice.class)));

		@Override
		public Type<Say> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: a village as a place to live.
	 *
	 * @param town      empty if there is none here
	 * @param home      the name of the village where the player lives, or empty
	 * @param mayor     whom to ask about living here, or empty
	 * @param residents the players who live in this one
	 */
	public record HomePage(String town, Step step, int homes, May may, String home, String mayor, List<String> residents, List<Dweller> people) implements CustomPacketPayload {
		public enum May {
			MOVE_IN, MOVE_HERE, LIVES_HERE, NEEDS_FRIEND, NEEDS_HERO, NOT_HERE
		}

		/** @param listed whether they belong to the village of the players here */
		public record Dweller(boolean woman, boolean child, String name, String family, String job, int mood, int look, boolean listed, boolean rests) {
			static final StreamCodec<RegistryFriendlyByteBuf, Dweller> CODEC = StreamCodec.of((buf, d) -> {
				buf.writeBoolean(d.woman);
				buf.writeBoolean(d.child);
				buf.writeUtf(d.name);
				buf.writeUtf(d.family);
				buf.writeUtf(d.job);
				buf.writeVarInt(d.mood);
				buf.writeInt(d.look);
				buf.writeBoolean(d.listed);
				buf.writeBoolean(d.rests);
			}, buf -> new Dweller(buf.readBoolean(), buf.readBoolean(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readInt(), buf.readBoolean(), buf.readBoolean()));
		}

		public static final Type<HomePage> TYPE = new Type<>(LivingSeasons.id("home_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, HomePage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.town);
			buf.writeEnum(p.step);
			buf.writeVarInt(p.homes);
			buf.writeEnum(p.may);
			buf.writeUtf(p.home);
			buf.writeUtf(p.mayor);
			NAMES.encode(buf, p.residents);
			Dweller.CODEC.apply(ByteBufCodecs.list()).encode(buf, p.people);
		}, buf -> new HomePage(buf.readUtf(), buf.readEnum(Step.class), buf.readVarInt(), buf.readEnum(May.class), buf.readUtf(), buf.readUtf(), NAMES.decode(buf),
			Dweller.CODEC.apply(ByteBufCodecs.list()).decode(buf)));

		@Override
		public Type<HomePage> type() {
			return TYPE;
		}
	}

	/** Client to server. */
	public record HomeAsk(Wish wish) implements CustomPacketPayload {
		public enum Wish {
			OPEN, MOVE_IN, MOVE_OUT, FIND_MAYOR
		}

		public static final Type<HomeAsk> TYPE = new Type<>(LivingSeasons.id("home_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, HomeAsk> CODEC = CustomPacketPayload.codec((p, buf) -> buf.writeEnum(p.wish), buf -> new HomeAsk(buf.readEnum(Wish.class)));

		@Override
		public Type<HomeAsk> type() {
			return TYPE;
		}
	}
}
