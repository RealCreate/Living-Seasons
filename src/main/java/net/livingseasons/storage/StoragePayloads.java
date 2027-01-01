package net.livingseasons.storage;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What the pages of the storage and the server tell each other. */
public final class StoragePayloads {
	private StoragePayloads() {
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(LivingSeasons.id("storage_" + name));
	}

	/**
	 * A line of the ledger.
	 *
	 * @param id    its number as long as the page is open
	 * @param what  the thing, only the first time
	 * @param count how many there are. 0 if there are none
	 * @param makes whether it can be made
	 */
	public record Line(int id, Optional<ItemVariant> what, long count, boolean makes) {
		static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Line::id, ItemVariant.PACKET_CODEC.apply(ByteBufCodecs::optional), Line::what,
			ByteBufCodecs.VAR_LONG, Line::count, ByteBufCodecs.BOOL, Line::makes, Line::new);
	}

	/** Server to client: what is new in the ledger. */
	public record Lines(int menu, List<Line> lines) implements CustomPacketPayload {
		public static final Type<Lines> TYPE = StoragePayloads.type("lines");
		static final StreamCodec<RegistryFriendlyByteBuf, Lines> CODEC = StreamCodec.composite(ByteBufCodecs.CONTAINER_ID, Lines::menu, Line.CODEC.apply(ByteBufCodecs.list()), Lines::lines, Lines::new);

		@Override
		public Type<Lines> type() {
			return TYPE;
		}
	}

	/** An order that is being made. */
	public record Order(UUID id, ItemVariant what, long count, long left, boolean stuck) {
		static final StreamCodec<RegistryFriendlyByteBuf, Order> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Order::id, ItemVariant.PACKET_CODEC, Order::what,
			ByteBufCodecs.VAR_LONG, Order::count, ByteBufCodecs.VAR_LONG, Order::left, ByteBufCodecs.BOOL, Order::stuck, Order::new);
	}

	/** Someone who has a key, or could be given one. */
	public record Friend(UUID id, String name, boolean key) {
		static final StreamCodec<RegistryFriendlyByteBuf, Friend> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Friend::id, ByteBufCodecs.STRING_UTF8, Friend::name, ByteBufCodecs.BOOL, Friend::key, Friend::new);
	}

	/** Server to client: everything on the ledger's page besides the things themselves. */
	public record State(int menu, long used, long room, int coffers, int chests, boolean mine, List<Order> orders, List<Friend> friends) implements CustomPacketPayload {
		public static final Type<State> TYPE = StoragePayloads.type("state");
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.CONTAINER_ID, State::menu, ByteBufCodecs.VAR_LONG, State::used, ByteBufCodecs.VAR_LONG, State::room,
			ByteBufCodecs.VAR_INT, State::coffers, ByteBufCodecs.VAR_INT, State::chests, ByteBufCodecs.BOOL, State::mine, Order.CODEC.apply(ByteBufCodecs.list()), State::orders,
			Friend.CODEC.apply(ByteBufCodecs.list()), State::friends, State::new);

		@Override
		public Type<State> type() {
			return TYPE;
		}
	}

	/** Something that an order takes. */
	public record Need(ItemVariant what, long count, boolean lacks) {
		static final StreamCodec<RegistryFriendlyByteBuf, Need> CODEC = StreamCodec.composite(ItemVariant.PACKET_CODEC, Need::what, ByteBufCodecs.VAR_LONG, Need::count, ByteBufCodecs.BOOL, Need::lacks, Need::new);
	}

	/** Server to client: what an order would take. */
	public record Planned(int menu, int id, long count, boolean works, List<Need> needs) implements CustomPacketPayload {
		public static final Type<Planned> TYPE = StoragePayloads.type("planned");
		static final StreamCodec<RegistryFriendlyByteBuf, Planned> CODEC = StreamCodec.composite(ByteBufCodecs.CONTAINER_ID, Planned::menu, ByteBufCodecs.VAR_INT, Planned::id, ByteBufCodecs.VAR_LONG, Planned::count,
			ByteBufCodecs.BOOL, Planned::works, Need.CODEC.apply(ByteBufCodecs.list()), Planned::needs, Planned::new);

		@Override
		public Type<Planned> type() {
			return TYPE;
		}
	}

	public enum Ask {
		/** Take something into the hand: a stack, half of one, or a single one. */
		STACK, HALF, ONE,
		/** Straight into the inventory, or on its way to the request pipe. */
		QUICK,
		/** Put away what is in the hand, or one of it. */
		PUT, PUT_ONE,
		/** Put away what lies in the crafting grid. */
		CLEAR,
		/** Write what lies in the grid on a scroll, for a crafting table or for a furnace. */
		WRITE, WRITE_SMELT,
		/** What would it take to make so many? And: make them. */
		PLAN, ORDER
	}

	/** Client to server: a click in the ledger. */
	public record Do(int menu, Ask ask, int id, long count) implements CustomPacketPayload {
		public static final Type<Do> TYPE = StoragePayloads.type("do");
		static final StreamCodec<RegistryFriendlyByteBuf, Do> CODEC = StreamCodec.composite(ByteBufCodecs.CONTAINER_ID, Do::menu,
			ByteBufCodecs.VAR_INT.map(i -> Ask.values()[Math.clamp(i, 0, Ask.values().length - 1)], Ask::ordinal), Do::ask, ByteBufCodecs.VAR_INT, Do::id, ByteBufCodecs.VAR_LONG, Do::count, Do::new);

		@Override
		public Type<Do> type() {
			return TYPE;
		}
	}

	/** Client to server: call off an order, or give someone a key or take it back. */
	public record About(int menu, UUID id, boolean order, boolean on) implements CustomPacketPayload {
		public static final Type<About> TYPE = StoragePayloads.type("about");
		static final StreamCodec<RegistryFriendlyByteBuf, About> CODEC = StreamCodec.composite(ByteBufCodecs.CONTAINER_ID, About::menu, UUIDUtil.STREAM_CODEC, About::id, ByteBufCodecs.BOOL, About::order, ByteBufCodecs.BOOL, About::on, About::new);

		@Override
		public Type<About> type() {
			return TYPE;
		}
	}

	/** Client to server: lay a recipe into the crafting grid, once or as often as it goes. */
	public record Lay(int menu, List<ItemVariant> grid, boolean most) implements CustomPacketPayload {
		public static final Type<Lay> TYPE = StoragePayloads.type("lay");
		static final StreamCodec<RegistryFriendlyByteBuf, Lay> CODEC = StreamCodec.composite(ByteBufCodecs.CONTAINER_ID, Lay::menu, ItemVariant.PACKET_CODEC.apply(ByteBufCodecs.list(9)), Lay::grid, ByteBufCodecs.BOOL, Lay::most, Lay::new);

		@Override
		public Type<Lay> type() {
			return TYPE;
		}
	}

	/** Another rune gate that one could be tied to. */
	public record End(GlobalPos at, String name, boolean great, boolean fits, boolean tied) {
		static final StreamCodec<RegistryFriendlyByteBuf, End> CODEC = StreamCodec.composite(GlobalPos.STREAM_CODEC, End::at, ByteBufCodecs.STRING_UTF8, End::name, ByteBufCodecs.BOOL, End::great, ByteBufCodecs.BOOL, End::fits,
			ByteBufCodecs.BOOL, End::tied, End::new);
	}

	/** Server to client: opens the page of a rune gate. */
	public record Gates(GlobalPos at, String name, Optional<GlobalPos> other, List<End> ends) implements CustomPacketPayload {
		public static final Type<Gates> TYPE = StoragePayloads.type("gates");
		static final StreamCodec<RegistryFriendlyByteBuf, Gates> CODEC = StreamCodec.composite(GlobalPos.STREAM_CODEC, Gates::at, ByteBufCodecs.STRING_UTF8, Gates::name, GlobalPos.STREAM_CODEC.apply(ByteBufCodecs::optional), Gates::other,
			End.CODEC.apply(ByteBufCodecs.list()), Gates::ends, Gates::new);

		@Override
		public Type<Gates> type() {
			return TYPE;
		}
	}

	/** Client to server: ties a gate to another, or to none. */
	public record Tie(GlobalPos at, Optional<GlobalPos> to) implements CustomPacketPayload {
		public static final Type<Tie> TYPE = StoragePayloads.type("tie");
		static final StreamCodec<RegistryFriendlyByteBuf, Tie> CODEC = StreamCodec.composite(GlobalPos.STREAM_CODEC, Tie::at, GlobalPos.STREAM_CODEC.apply(ByteBufCodecs::optional), Tie::to, Tie::new);

		@Override
		public Type<Tie> type() {
			return TYPE;
		}
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Flow.Steps.TYPE, Flow.Steps.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Lines.TYPE, Lines.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Planned.TYPE, Planned.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Gates.TYPE, Gates.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Do.TYPE, Do.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(About.TYPE, About.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Lay.TYPE, Lay.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Tie.TYPE, Tie.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Do.TYPE, (p, context) -> {
			if (context.player().containerMenu instanceof LedgerMenu menu && menu.containerId == p.menu && menu.stillValid(context.player())) {
				menu.act(p);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(About.TYPE, (p, context) -> {
			if (context.player().containerMenu instanceof LedgerMenu menu && menu.containerId == p.menu && menu.stillValid(context.player())) {
				menu.about(p);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(Lay.TYPE, (p, context) -> {
			if (context.player().containerMenu instanceof LedgerMenu menu && menu.containerId == p.menu && menu.stillValid(context.player())) {
				menu.lay(p.grid, p.most);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(Tie.TYPE, (p, context) -> tie(context.player(), p));
	}

	private static void tie(ServerPlayer player, Tie ask) {
		if (!player.isAlive() || player.isSpectator() || player.level().dimension() != ask.at.dimension() || player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(ask.at.pos())) > 64
			|| !(player.level().getBlockEntity(ask.at.pos()) instanceof RuneGateEntity gate) || !Vaults.may(player, gate.owner())) {
			return;
		}
		GateBook book = GateBook.of(player.level().getServer());
		GateBook.Gate here = book.get(ask.at), there = ask.to.map(book::get).orElse(null);
		if (here == null || there != null && !there.owner().equals(here.owner())) {
			return;
		}
		if (there == null) {
			book.untie(ask.at);
		} else if (book.tie(ask.at, there.at())) {
			Vaults.placed(player, there.at().dimension() == ask.at.dimension() ? "tied" : "tied_worlds");
		}
		gate.show(player);
	}
}
