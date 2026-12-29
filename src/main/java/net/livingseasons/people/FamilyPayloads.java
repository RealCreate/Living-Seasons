package net.livingseasons.people;

import net.livingseasons.LivingSeasons;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** What the server and the client tell each other about the families of a home village. */
public final class FamilyPayloads {
	private FamilyPayloads() {
	}

	/**
	 * Someone without a partner.
	 *
	 * @param fits     how well they and the one who was picked may suit each other, from 1 to 3, or 0 if they can't be introduced
	 * @param promised whom they will marry, or empty
	 * @param tired    they want to be left alone for a while
	 */
	public record Single(int id, boolean woman, String name, String family, Trait trait, int look, int mood, int fits, String promised, boolean tired) {
		static final StreamCodec<RegistryFriendlyByteBuf, Single> CODEC = StreamCodec.of((buf, s) -> {
			buf.writeVarInt(s.id);
			buf.writeBoolean(s.woman);
			buf.writeUtf(s.name);
			buf.writeUtf(s.family);
			buf.writeEnum(s.trait);
			buf.writeInt(s.look);
			buf.writeVarInt(s.mood);
			buf.writeByte(s.fits);
			buf.writeUtf(s.promised);
			buf.writeBoolean(s.tired);
		}, buf -> new Single(buf.readVarInt(), buf.readBoolean(), buf.readUtf(), buf.readUtf(), buf.readEnum(Trait.class), buf.readInt(), buf.readVarInt(), buf.readByte(), buf.readUtf(), buf.readBoolean()));
	}

	/**
	 * A child.
	 *
	 * @param job   what they learn, by its number, or -1 if nobody teaches them
	 * @param knows how much they have learned of it
	 * @param days  tenths of a day until they are grown up
	 */
	public record Pupil(int id, boolean girl, String name, String family, int look, int job, int knows, int days) {
		static final StreamCodec<RegistryFriendlyByteBuf, Pupil> CODEC = StreamCodec.of((buf, p) -> {
			buf.writeVarInt(p.id);
			buf.writeBoolean(p.girl);
			buf.writeUtf(p.name);
			buf.writeUtf(p.family);
			buf.writeInt(p.look);
			buf.writeByte(p.job);
			buf.writeVarInt(p.knows);
			buf.writeVarInt(p.days);
		}, buf -> new Pupil(buf.readVarInt(), buf.readBoolean(), buf.readUtf(), buf.readUtf(), buf.readInt(), buf.readByte(), buf.readVarInt(), buf.readVarInt()));
	}

	/**
	 * Server to client: the families of the village where the player lives.
	 *
	 * @param picked the one who shall meet someone, or -1
	 * @param news   how the last introduction went, or empty
	 */
	public record FamilyPage(String town, Customs.Day day, int mood, int couples, int waiting, boolean school, int picked, Component news, List<Single> singles, List<Pupil> pupils) implements CustomPacketPayload {
		public static final Type<FamilyPage> TYPE = new Type<>(LivingSeasons.id("family_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, FamilyPage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.town);
			buf.writeEnum(p.day);
			buf.writeVarInt(p.mood);
			buf.writeVarInt(p.couples);
			buf.writeVarInt(p.waiting);
			buf.writeBoolean(p.school);
			buf.writeInt(p.picked);
			ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, p.news);
			Single.CODEC.apply(ByteBufCodecs.list()).encode(buf, p.singles);
			Pupil.CODEC.apply(ByteBufCodecs.list()).encode(buf, p.pupils);
		}, buf -> new FamilyPage(buf.readUtf(), buf.readEnum(Customs.Day.class), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readInt(),
			ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), Single.CODEC.apply(ByteBufCodecs.list()).decode(buf), Pupil.CODEC.apply(ByteBufCodecs.list()).decode(buf)));

		@Override
		public Type<FamilyPage> type() {
			return TYPE;
		}
	}

	/** Client to server: open the page, or change something on it. What the numbers are depends on the wish. */
	public record FamilyAsk(Wish wish, int one, int other) implements CustomPacketPayload {
		public enum Wish {
			OPEN, PICK, INTRODUCE, DAY, LEARN
		}

		public static final Type<FamilyAsk> TYPE = new Type<>(LivingSeasons.id("family_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, FamilyAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeEnum(p.wish);
			buf.writeInt(p.one);
			buf.writeInt(p.other);
		}, buf -> new FamilyAsk(buf.readEnum(Wish.class), buf.readInt(), buf.readInt()));

		@Override
		public Type<FamilyAsk> type() {
			return TYPE;
		}
	}
}
