package net.livingseasons.work;

import net.livingseasons.LivingSeasons;
import net.livingseasons.people.Step;
import net.livingseasons.worldgen.villages.Blueprint;
import net.livingseasons.worldgen.villages.Blueprint.Model;
import net.livingseasons.worldgen.villages.Blueprint.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;

/** What the server and the client tell each other about builders, what they build, and the border of a village. */
public final class BuildPayloads {
	private BuildPayloads() {
	}

	private static <T> void list(FriendlyByteBuf buf, List<T> list, java.util.function.BiConsumer<FriendlyByteBuf, T> one) {
		buf.writeVarInt(list.size());
		list.forEach(t -> one.accept(buf, t));
	}

	private static <T> List<T> list(FriendlyByteBuf buf, java.util.function.Function<FriendlyByteBuf, T> one) {
		int n = Math.min(buf.readVarInt(), 4096);
		List<T> out = new java.util.ArrayList<>();
		for (int i = 0; i < n; i++) {
			out.add(one.apply(buf));
		}
		return out;
	}

	private static void write(FriendlyByteBuf buf, BoundingBox box) {
		for (int n : new int[] {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()}) {
			buf.writeVarInt(n);
		}
	}

	private static BoundingBox box(FriendlyByteBuf buf) {
		int[] n = new int[6];
		for (int i = 0; i < 6; i++) {
			n[i] = buf.readVarInt();
		}
		return new BoundingBox(Math.min(n[0], n[3]), Math.min(n[1], n[4]), Math.min(n[2], n[5]), Math.max(n[0], n[3]), Math.max(n[1], n[4]), Math.max(n[2], n[5]));
	}

	private static void write(FriendlyByteBuf buf, Spot spot) {
		Blueprint.STREAM_CODEC.encode(buf, spot.print());
		buf.writeBlockPos(spot.origin());
		buf.writeEnum(spot.rotation());
	}

	private static Spot read(FriendlyByteBuf buf) {
		return new Spot(Blueprint.STREAM_CODEC.decode(buf), buf.readBlockPos(), buf.readEnum(Rotation.class));
	}

	/**
	 * Server to client: opens the builder's book.
	 *
	 * @param rank   how good the best builder of the village is, or -1 if it has none
	 * @param own    the style of the village
	 * @param styles all others that the player has seen
	 * @param cost   how much everything takes, compared with the usual
	 * @param all    whether nothing is locked
	 */
	public record PlansPage(String town, Step step, int rank, String own, List<String> styles, float cost, boolean all) implements CustomPacketPayload {
		public static final Type<PlansPage> TYPE = new Type<>(LivingSeasons.id("plans_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PlansPage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.town);
			buf.writeEnum(p.step);
			buf.writeVarInt(p.rank + 1);
			buf.writeUtf(p.own);
			list(buf, p.styles, (b, t) -> b.writeUtf(t));
			buf.writeFloat(p.cost);
			buf.writeBoolean(p.all);
		}, buf -> new PlansPage(buf.readUtf(), buf.readEnum(Step.class), buf.readVarInt() - 1, buf.readUtf(), list(buf, b -> b.readUtf()), buf.readFloat(), buf.readBoolean()));

		@Override
		public Type<PlansPage> type() {
			return TYPE;
		}
	}

	/** Client to server: opens the book, or gives one to a player who has none. */
	public record PlansAsk() implements CustomPacketPayload {
		public static final Type<PlansAsk> TYPE = new Type<>(LivingSeasons.id("plans_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PlansAsk> CODEC = StreamCodec.unit(new PlansAsk());

		@Override
		public Type<PlansAsk> type() {
			return TYPE;
		}
	}

	/** Client to server: could this stand here, or, if it is meant, begin to build it. */
	public record Aim(Blueprint print, BlockPos at, Direction ahead, boolean build) implements CustomPacketPayload {
		public static final Type<Aim> TYPE = new Type<>(LivingSeasons.id("build_aim"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Aim> CODEC = CustomPacketPayload.codec((p, buf) -> {
			Blueprint.STREAM_CODEC.encode(buf, p.print);
			buf.writeBlockPos(p.at);
			buf.writeEnum(p.ahead);
			buf.writeBoolean(p.build);
		}, buf -> new Aim(Blueprint.STREAM_CODEC.decode(buf), buf.readBlockPos(), buf.readEnum(Direction.class), buf.readBoolean()));

		@Override
		public Type<Aim> type() {
			return TYPE;
		}
	}

	/** Server to client: where it would stand, and why it can't, or empty if it can. */
	public record Aimed(Spot spot, String refused, boolean begun) implements CustomPacketPayload {
		public static final Type<Aimed> TYPE = new Type<>(LivingSeasons.id("build_aimed"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Aimed> CODEC = CustomPacketPayload.codec((p, buf) -> {
			write(buf, p.spot);
			buf.writeUtf(p.refused);
			buf.writeBoolean(p.begun);
		}, buf -> new Aimed(read(buf), buf.readUtf(), buf.readBoolean()));

		@Override
		public Type<Aimed> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: a building site.
	 *
	 * @param done    how much of it stands, in percent
	 * @param given   what has been brought of each kind of material, and what it takes, and what the storehouse has
	 * @param workers who builds here
	 */
	public record SitePage(BlockPos chest, Blueprint print, int done, List<Need> given, List<String> workers) implements CustomPacketPayload {
		public record Need(int stuff, int have, int all, int store) {
		}

		public static final Type<SitePage> TYPE = new Type<>(LivingSeasons.id("site_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SitePage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.chest);
			Blueprint.STREAM_CODEC.encode(buf, p.print);
			buf.writeVarInt(p.done);
			list(buf, p.given, (b, n) -> {
				b.writeVarInt(n.stuff);
				b.writeVarInt(n.have);
				b.writeVarInt(n.all);
				b.writeVarInt(n.store);
			});
			list(buf, p.workers, (b, t) -> b.writeUtf(t));
		}, buf -> new SitePage(buf.readBlockPos(), Blueprint.STREAM_CODEC.decode(buf), buf.readVarInt(), list(buf, b -> new Need(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt())),
			list(buf, b -> b.readUtf())));

		@Override
		public Type<SitePage> type() {
			return TYPE;
		}
	}

	/** Client to server: gives what the player carries, or stops the building. */
	public record SiteAsk(BlockPos chest, Wish wish) implements CustomPacketPayload {
		public enum Wish {
			OPEN, GIVE, STOP
		}

		public static final Type<SiteAsk> TYPE = new Type<>(LivingSeasons.id("site_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SiteAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.chest);
			buf.writeEnum(p.wish);
		}, buf -> new SiteAsk(buf.readBlockPos(), buf.readEnum(Wish.class)));

		@Override
		public Type<SiteAsk> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: how a village grows.
	 *
	 * @param homes  how many homes there are, and how many the next step takes, or 0 for a city
	 * @param mood   the same for how happy its people are
	 * @param needs  buildings that the next step takes
	 * @param least  the land that the border has to go around
	 * @param widest how long each side may be
	 * @param houses what stands there, with what was built by the village's own builders first
	 * @param built  how many of these
	 * @param sites  what is being built
	 * @param map    the colors of the land, {@link #SIZE} by {@link #SIZE}
	 * @param scale  blocks for each of them
	 */
	public record GrowPage(String town, Step step, int homes, int homesWanted, int mood, int moodWanted, List<Need> needs, BoundingBox border, BoundingBox least, int widestX, int widestZ,
			List<BoundingBox> houses, int built, List<BoundingBox> sites, int mapX, int mapZ, int scale, byte[] map) implements CustomPacketPayload {
		public static final int SIZE = 128;

		public record Need(Model model, boolean there) {
		}

		public boolean isReady() {
			return homesWanted > 0 && homes >= homesWanted && mood >= moodWanted && needs.stream().allMatch(Need::there);
		}

		public static final Type<GrowPage> TYPE = new Type<>(LivingSeasons.id("grow_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, GrowPage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.town);
			buf.writeEnum(p.step);
			buf.writeVarInt(p.homes);
			buf.writeVarInt(p.homesWanted);
			buf.writeVarInt(p.mood);
			buf.writeVarInt(p.moodWanted);
			list(buf, p.needs, (b, n) -> {
				b.writeEnum(n.model);
				b.writeBoolean(n.there);
			});
			write(buf, p.border);
			write(buf, p.least);
			buf.writeVarInt(p.widestX);
			buf.writeVarInt(p.widestZ);
			list(buf, p.houses, BuildPayloads::write);
			buf.writeVarInt(p.built);
			list(buf, p.sites, BuildPayloads::write);
			buf.writeVarInt(p.mapX);
			buf.writeVarInt(p.mapZ);
			buf.writeVarInt(p.scale);
			buf.writeByteArray(p.map);
		}, buf -> new GrowPage(buf.readUtf(), buf.readEnum(Step.class), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), list(buf, b -> new Need(b.readEnum(Model.class), b.readBoolean())),
			box(buf), box(buf), buf.readVarInt(), buf.readVarInt(), list(buf, BuildPayloads::box), buf.readVarInt(), list(buf, BuildPayloads::box), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readByteArray()));

		@Override
		public Type<GrowPage> type() {
			return TYPE;
		}
	}

	/** Client to server: opens the page, takes the next step, or moves the border. */
	public record GrowAsk(Wish wish, int minX, int minZ, int maxX, int maxZ) implements CustomPacketPayload {
		public enum Wish {
			OPEN, UP, BORDER, SHOW
		}

		public static final Type<GrowAsk> TYPE = new Type<>(LivingSeasons.id("grow_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, GrowAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeEnum(p.wish);
			buf.writeInt(p.minX);
			buf.writeInt(p.minZ);
			buf.writeInt(p.maxX);
			buf.writeInt(p.maxZ);
		}, buf -> new GrowAsk(buf.readEnum(Wish.class), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt()));

		public GrowAsk(Wish wish) {
			this(wish, 0, 0, 0, 0);
		}

		@Override
		public Type<GrowAsk> type() {
			return TYPE;
		}
	}
}
