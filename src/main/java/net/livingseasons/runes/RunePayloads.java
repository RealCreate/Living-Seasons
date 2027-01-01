package net.livingseasons.runes;

import io.netty.buffer.ByteBuf;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Everything the server and the client tell each other about runestones. */
public final class RunePayloads {
	/** Stands for a rune tablet where the id of a stone is asked for. */
	public static final UUID TABLET = new UUID(0, 0);
	/** Stands for the book behind the B key. */
	public static final UUID BOOK = new UUID(0, 1);
	/** The Waymaker's Key: a door that others can use too, also to other dimensions. */
	public static final UUID KEY = new UUID(0, 2);

	private RunePayloads() {
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String id) {
		return new CustomPacketPayload.Type<>(LivingSeasons.id("rune_" + id));
	}

	/**
	 * A stone on the map.
	 *
	 * @param cost in levels, or {@link Runestones#TOO_FAR} or {@link Runestones#OTHER_WORLD} when the stone you stand at does not reach it
	 * @param mine whether the player may name it
	 */
	public record Entry(UUID id, String name, ResourceKey<Level> dimension, BlockPos pos, RuneKind kind, RuneRock rock, int cost, boolean mine) {
		private void write(RegistryFriendlyByteBuf buf) {
			UUIDUtil.STREAM_CODEC.encode(buf, id);
			buf.writeUtf(name);
			buf.writeResourceKey(dimension);
			buf.writeBlockPos(pos);
			buf.writeByte(kind.ordinal());
			buf.writeByte(rock.ordinal());
			buf.writeVarInt(cost + 2);
			buf.writeBoolean(mine);
		}

		private static Entry read(RegistryFriendlyByteBuf buf) {
			return new Entry(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(), buf.readResourceKey(Registries.DIMENSION), buf.readBlockPos(),
				RuneKind.values()[buf.readByte()], RuneRock.values()[buf.readByte()], buf.readVarInt() - 2, buf.readBoolean());
		}
	}

	/** Server to client: open the travel map, or refresh it if it is open. */
	public record OpenMap(UUID from, List<Entry> stones) implements CustomPacketPayload {
		public static final Type<OpenMap> TYPE = id("map");
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenMap> CODEC = CustomPacketPayload.codec((p, buf) -> {
			UUIDUtil.STREAM_CODEC.encode(buf, p.from);
			buf.writeVarInt(p.stones.size());
			p.stones.forEach(stone -> stone.write(buf));
		}, buf -> {
			UUID from = UUIDUtil.STREAM_CODEC.decode(buf);
			int n = buf.readVarInt();
			List<Entry> stones = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				stones.add(Entry.read(buf));
			}
			return new OpenMap(from, stones);
		});

		@Override
		public Type<OpenMap> type() {
			return TYPE;
		}
	}

	/** Server to client: every stone this player has woken, for the maps of other mods. The costs mean nothing here. */
	public record Known(List<Entry> stones) implements CustomPacketPayload {
		public static final Type<Known> TYPE = id("known");
		public static final StreamCodec<RegistryFriendlyByteBuf, Known> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeVarInt(p.stones.size());
			p.stones.forEach(stone -> stone.write(buf));
		}, buf -> {
			int n = buf.readVarInt();
			List<Entry> stones = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				stones.add(Entry.read(buf));
			}
			return new Known(stones);
		});

		@Override
		public Type<Known> type() {
			return TYPE;
		}
	}

	/** Client to server: take me there. */
	public record Travel(UUID from, UUID to) implements CustomPacketPayload {
		public static final Type<Travel> TYPE = id("travel");
		public static final StreamCodec<RegistryFriendlyByteBuf, Travel> CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, Travel::from, UUIDUtil.STREAM_CODEC, Travel::to, Travel::new);

		@Override
		public Type<Travel> type() {
			return TYPE;
		}
	}

	/** Client to server: give the stone I stand at another name. */
	public record Rename(UUID stone, String name) implements CustomPacketPayload {
		public static final Type<Rename> TYPE = id("rename");
		public static final StreamCodec<RegistryFriendlyByteBuf, Rename> CODEC = CustomPacketPayload.codec((p, buf) -> {
			UUIDUtil.STREAM_CODEC.encode(buf, p.stone);
			buf.writeUtf(p.name, 64);
		}, buf -> new Rename(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(64)));

		@Override
		public Type<Rename> type() {
			return TYPE;
		}
	}

	/** Client to server: draw me the land around here. */
	public record AskLand(ResourceKey<Level> dimension, int centerX, int centerZ, int blocksPerCell) implements CustomPacketPayload {
		public static final Type<AskLand> TYPE = id("ask_land");

		/** Whole steps only, or the land would jump by a part of a cell each time it is drawn again. */
		public static AskLand around(ResourceKey<Level> dimension, double x, double z, int blocksPerCell) {
			int step = blocksPerCell * LandSketch.STEP;
			return new AskLand(dimension, (int) Math.round(x / step) * step, (int) Math.round(z / step) * step, blocksPerCell);
		}

		public static final StreamCodec<RegistryFriendlyByteBuf, AskLand> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeResourceKey(p.dimension);
			buf.writeVarInt(p.centerX);
			buf.writeVarInt(p.centerZ);
			buf.writeVarInt(p.blocksPerCell);
		}, buf -> new AskLand(buf.readResourceKey(Registries.DIMENSION), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<AskLand> type() {
			return TYPE;
		}
	}

	/** A village on the map. */
	public record Village(String name, int x, int z) {
		static final StreamCodec<ByteBuf, List<Village>> LIST = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Village::name, ByteBufCodecs.VAR_INT, Village::x, ByteBufCodecs.VAR_INT, Village::z, Village::new)
			.apply(ByteBufCodecs.list(Land.MOST_VILLAGES));
	}

	/** Server to client: the land, one byte for each cell of the map, how high it is, and its villages, see {@link LandSketch}. */
	public record Land(ResourceKey<Level> dimension, int centerX, int centerZ, int blocksPerCell, byte[] cells, byte[] heights, List<Village> villages) implements CustomPacketPayload {
		public static final int MOST_VILLAGES = 200;
		public static final Type<Land> TYPE = id("land");
		public static final StreamCodec<RegistryFriendlyByteBuf, Land> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeResourceKey(p.dimension);
			buf.writeVarInt(p.centerX);
			buf.writeVarInt(p.centerZ);
			buf.writeVarInt(p.blocksPerCell);
			buf.writeByteArray(p.cells);
			buf.writeByteArray(p.heights);
			Village.LIST.encode(buf, p.villages);
		}, buf -> new Land(buf.readResourceKey(Registries.DIMENSION), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readByteArray(LandSketch.WIDTH * LandSketch.HEIGHT),
			buf.readByteArray(2 * LandSketch.HEIGHTS_WIDE * LandSketch.HEIGHTS_DOWN), Village.LIST.decode(buf)));

		@Override
		public Type<Land> type() {
			return TYPE;
		}
	}

	/** Something to see around a stone or a player. */
	public enum Show {
		WAKE, DEPART, STOP, ARRIVE
	}

	/** Server to client. The entity counts for all but WAKE. The height is that of the stone for WAKE, and {@link #VANISHED} or 0 for ARRIVE. */
	public record Effect(Show show, Vec3 at, int entity, int height) implements CustomPacketPayload {
		/** For ARRIVE: the place that someone left, not the one where they appear. */
		public static final int VANISHED = 1;
		public static final Type<Effect> TYPE = id("effect");
		public static final StreamCodec<RegistryFriendlyByteBuf, Effect> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeByte(p.show.ordinal());
			buf.writeDouble(p.at.x);
			buf.writeDouble(p.at.y);
			buf.writeDouble(p.at.z);
			buf.writeVarInt(p.entity);
			buf.writeByte(p.height);
		}, buf -> new Effect(Show.values()[buf.readByte()], new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readVarInt(), buf.readByte()));

		@Override
		public Type<Effect> type() {
			return TYPE;
		}
	}
}
