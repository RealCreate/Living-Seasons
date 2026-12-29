package net.livingseasons.work;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** What the server and the client tell each other about the workers of a home village and its storehouse. */
public final class WorkPayloads {
	private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM = ByteBufCodecs.registry(Registries.ITEM);
	private static final StreamCodec<RegistryFriendlyByteBuf, Component> TEXT = ComponentSerialization.TRUSTED_STREAM_CODEC;

	private WorkPayloads() {
	}

	public record Stock(ItemStack one, int count) {
		static final StreamCodec<RegistryFriendlyByteBuf, Stock> CODEC = StreamCodec.of((buf, s) -> {
			ItemStack.STREAM_CODEC.encode(buf, s.one);
			buf.writeVarInt(s.count);
		}, buf -> new Stock(ItemStack.STREAM_CODEC.decode(buf), buf.readVarInt()));
	}

	/**
	 * Server to client: everything in the storehouse.
	 *
	 * @param free  empty places in its chests, of so many slots
	 * @param meals for how many days there is food, or -1 if nobody eats here
	 */
	public record StorePage(String town, List<Stock> stock, int free, int slots, int meals) implements CustomPacketPayload {
		public static final Type<StorePage> TYPE = new Type<>(LivingSeasons.id("store_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StorePage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.town);
			Stock.CODEC.apply(ByteBufCodecs.list()).encode(buf, p.stock);
			buf.writeVarInt(p.free);
			buf.writeVarInt(p.slots);
			buf.writeVarInt(p.meals);
		}, buf -> new StorePage(buf.readUtf(), Stock.CODEC.apply(ByteBufCodecs.list()).decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<StorePage> type() {
			return TYPE;
		}
	}

	/**
	 * Client to server.
	 *
	 * @param what  which thing to take
	 * @param count how many of it, or for {@link Wish#PUT} the place in the player's inventory
	 */
	public record StoreAsk(Wish wish, ItemStack what, int count) implements CustomPacketPayload {
		public enum Wish {
			OPEN, TAKE, PUT,
			/** Everything that the storehouse has already. */
			PUT_ALL
		}

		public static final Type<StoreAsk> TYPE = new Type<>(LivingSeasons.id("store_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StoreAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeEnum(p.wish);
			ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.what);
			buf.writeVarInt(p.count);
		}, buf -> new StoreAsk(buf.readEnum(Wish.class), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readVarInt()));

		@Override
		public Type<StoreAsk> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: what the village needs and who is on it.
	 *
	 * @param store whether there is a storehouse
	 * @param meals for how many days there is food
	 */
	public record BoardPage(String town, boolean store, int meals, List<Order> orders, List<Someone> workers) implements CustomPacketPayload {
		/**
		 * @param want how many should always be there, or 0
		 * @param job  who brings it
		 */
		public record Order(Item item, int have, int want, Job job) {
			static final StreamCodec<RegistryFriendlyByteBuf, Order> CODEC = StreamCodec.of((buf, o) -> {
				ITEM.encode(buf, o.item);
				buf.writeVarInt(o.have);
				buf.writeVarInt(o.want);
				buf.writeEnum(o.job);
			}, buf -> new Order(ITEM.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readEnum(Job.class)));
		}

		public record Someone(int id, String name, boolean woman, int look, Job job, Rank rank, Component doing) {
			static final StreamCodec<RegistryFriendlyByteBuf, Someone> CODEC = StreamCodec.of((buf, w) -> {
				buf.writeVarInt(w.id);
				buf.writeUtf(w.name);
				buf.writeBoolean(w.woman);
				buf.writeInt(w.look);
				buf.writeEnum(w.job);
				buf.writeEnum(w.rank);
				TEXT.encode(buf, w.doing);
			}, buf -> new Someone(buf.readVarInt(), buf.readUtf(), buf.readBoolean(), buf.readInt(), buf.readEnum(Job.class), buf.readEnum(Rank.class), TEXT.decode(buf)));
		}

		public static final Type<BoardPage> TYPE = new Type<>(LivingSeasons.id("board_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, BoardPage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeUtf(p.town);
			buf.writeBoolean(p.store);
			buf.writeVarInt(p.meals);
			Order.CODEC.apply(ByteBufCodecs.list()).encode(buf, p.orders);
			Someone.CODEC.apply(ByteBufCodecs.list()).encode(buf, p.workers);
		}, buf -> new BoardPage(buf.readUtf(), buf.readBoolean(), buf.readVarInt(), Order.CODEC.apply(ByteBufCodecs.list()).decode(buf), Someone.CODEC.apply(ByteBufCodecs.list()).decode(buf)));

		@Override
		public Type<BoardPage> type() {
			return TYPE;
		}
	}

	/** Client to server: always keep so many of something, or just show the board if the count is -1. */
	public record BoardAsk(Item item, int want) implements CustomPacketPayload {
		public static final Type<BoardAsk> TYPE = new Type<>(LivingSeasons.id("board_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, BoardAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			ITEM.encode(buf, p.item);
			buf.writeInt(p.want);
		}, buf -> new BoardAsk(ITEM.decode(buf), buf.readInt()));

		@Override
		public Type<BoardAsk> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: someone as a worker.
	 *
	 * @param hired whether they work for the village already
	 * @param price what it costs to hire them, in emeralds
	 * @param open  the jobs that a village of this size has, by their numbers
	 * @param gear  their tool, and then what they wear from head to feet
	 * @param xp    what they have learned in each job
	 * @param why   why they can't be hired, or empty
	 */
	public record WorkerPage(int villager, boolean hired, Job job, boolean hungry, int price, List<Integer> open, List<ItemStack> gear, List<Integer> xp, Component doing, String why) implements CustomPacketPayload {
		public static final Type<WorkerPage> TYPE = new Type<>(LivingSeasons.id("worker_page"));
		private static final StreamCodec<RegistryFriendlyByteBuf, List<Integer>> NUMBERS = ByteBufCodecs.VAR_INT.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list());
		public static final StreamCodec<RegistryFriendlyByteBuf, WorkerPage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.villager);
			buf.writeBoolean(p.hired);
			buf.writeEnum(p.job);
			buf.writeBoolean(p.hungry);
			buf.writeVarInt(p.price);
			NUMBERS.encode(buf, p.open);
			ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(buf, p.gear);
			NUMBERS.encode(buf, p.xp);
			TEXT.encode(buf, p.doing);
			buf.writeUtf(p.why);
		}, buf -> new WorkerPage(buf.readVarInt(), buf.readBoolean(), buf.readEnum(Job.class), buf.readBoolean(), buf.readVarInt(), NUMBERS.decode(buf), ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(buf),
			NUMBERS.decode(buf), TEXT.decode(buf), buf.readUtf()));

		@Override
		public Type<WorkerPage> type() {
			return TYPE;
		}
	}

	/**
	 * Client to server.
	 *
	 * @param number the job for {@link Wish#HIRE}, the place in the player's inventory for {@link Wish#GIVE}, and what to take back for {@link Wish#TAKE}
	 */
	public record WorkerAsk(int villager, Wish wish, int number) implements CustomPacketPayload {
		public enum Wish {
			OPEN, HIRE, DISMISS, GIVE, TAKE
		}

		public static final Type<WorkerAsk> TYPE = new Type<>(LivingSeasons.id("worker_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WorkerAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.villager);
			buf.writeEnum(p.wish);
			buf.writeVarInt(p.number);
		}, buf -> new WorkerAsk(buf.readVarInt(), buf.readEnum(Wish.class), buf.readVarInt()));

		@Override
		public Type<WorkerAsk> type() {
			return TYPE;
		}
	}

	/** Server to client: a work post, with those who have this job. For a mine also how deep it is, and how many of its levels are done; else the depth is -1. */
	public record PostPage(BlockPos pos, Job job, int radius, boolean grow, int depth, int done, int levels, List<String> workers) implements CustomPacketPayload {
		public static final Type<PostPage> TYPE = new Type<>(LivingSeasons.id("post_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PostPage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.pos);
			buf.writeEnum(p.job);
			buf.writeVarInt(p.radius);
			buf.writeBoolean(p.grow);
			buf.writeVarInt(p.depth + 1);
			buf.writeVarInt(p.done);
			buf.writeVarInt(p.levels);
			ByteBufCodecs.STRING_UTF8.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list()).encode(buf, p.workers);
		}, buf -> new PostPage(buf.readBlockPos(), buf.readEnum(Job.class), buf.readVarInt(), buf.readBoolean(), buf.readVarInt() - 1, buf.readVarInt(), buf.readVarInt(), ByteBufCodecs.STRING_UTF8.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list()).decode(buf)));

		@Override
		public Type<PostPage> type() {
			return TYPE;
		}
	}

	/** Client to server: what a work post is for. */
	public record PostAsk(BlockPos pos, Job job, int radius, boolean grow) implements CustomPacketPayload {
		public static final Type<PostAsk> TYPE = new Type<>(LivingSeasons.id("post_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PostAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.pos);
			buf.writeEnum(p.job);
			buf.writeVarInt(p.radius);
			buf.writeBoolean(p.grow);
		}, buf -> new PostAsk(buf.readBlockPos(), buf.readEnum(Job.class), buf.readVarInt(), buf.readBoolean()));

		@Override
		public Type<PostAsk> type() {
			return TYPE;
		}
	}
}
