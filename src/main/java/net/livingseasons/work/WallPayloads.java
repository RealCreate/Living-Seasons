package net.livingseasons.work;

import net.livingseasons.LivingSeasons;
import net.livingseasons.work.BuildPayloads.GrowPage;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/** What the server and the client tell each other about the wall of a village. */
public final class WallPayloads {
	private WallPayloads() {
	}

	/**
	 * Server to client: the wall of a village.
	 *
	 * @param grow    the map, as on the page about growing
	 * @param kind    what stands or is being built, or -1
	 * @param done    how much of it stands, in percent
	 * @param stale   whether the border has moved away from it, or it is still being taken down somewhere
	 * @param ring    the land inside it
	 * @param gates   its gates
	 * @param choices every kind there is
	 * @param rank    how good the best builder is, or -1
	 * @param waits   wood and stone and iron that is missing for it
	 * @param bows    how many defenders have a bow, how many a sword, and how many soldiers of the player could be posted
	 */
	public record WallPage(GrowPage grow, int kind, int done, boolean stale, BoundingBox ring, List<GateInfo> gates, List<Choice> choices, int rank, List<Need> waits, int bows, int swords, int soldiers) implements CustomPacketPayload {
		/** @param health in percent, 0 when it is broken, -1 when it doesn't stand yet */
		public record GateInfo(int x, int z, int health) {
		}

		/** @param refused why not, or empty */
		public record Choice(String name, int step, int rank, int wood, int stone, String refused) {
		}

		public record Need(int stuff, int much) {
		}

		public static final Type<WallPage> TYPE = new Type<>(LivingSeasons.id("wall_page"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WallPage> CODEC = CustomPacketPayload.codec((p, buf) -> {
			GrowPage.CODEC.encode(buf, p.grow);
			buf.writeVarInt(p.kind + 1);
			buf.writeVarInt(p.done);
			buf.writeBoolean(p.stale);
			for (int n : new int[] {p.ring.minX(), p.ring.minZ(), p.ring.maxX(), p.ring.maxZ()}) {
				buf.writeVarInt(n);
			}
			buf.writeVarInt(p.gates.size());
			p.gates.forEach(g -> {
				buf.writeVarInt(g.x);
				buf.writeVarInt(g.z);
				buf.writeVarInt(g.health + 1);
			});
			buf.writeVarInt(p.choices.size());
			p.choices.forEach(c -> {
				buf.writeUtf(c.name);
				buf.writeVarInt(c.step);
				buf.writeVarInt(c.rank);
				buf.writeVarInt(c.wood);
				buf.writeVarInt(c.stone);
				buf.writeUtf(c.refused);
			});
			buf.writeVarInt(p.rank + 1);
			buf.writeVarInt(p.waits.size());
			p.waits.forEach(n -> {
				buf.writeVarInt(n.stuff);
				buf.writeVarInt(n.much);
			});
			buf.writeVarInt(p.bows);
			buf.writeVarInt(p.swords);
			buf.writeVarInt(p.soldiers);
		}, WallPage::read);

		private static WallPage read(RegistryFriendlyByteBuf buf) {
			GrowPage grow = GrowPage.CODEC.decode(buf);
			int kind = buf.readVarInt() - 1, done = buf.readVarInt();
			boolean stale = buf.readBoolean();
			int x0 = buf.readVarInt(), z0 = buf.readVarInt(), x1 = buf.readVarInt(), z1 = buf.readVarInt();
			List<GateInfo> gates = new ArrayList<>();
			for (int n = Math.min(64, buf.readVarInt()); n > 0; n--) {
				gates.add(new GateInfo(buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1));
			}
			List<Choice> choices = new ArrayList<>();
			for (int n = Math.min(16, buf.readVarInt()); n > 0; n--) {
				choices.add(new Choice(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf()));
			}
			int rank = buf.readVarInt() - 1;
			List<Need> waits = new ArrayList<>();
			for (int n = Math.min(16, buf.readVarInt()); n > 0; n--) {
				waits.add(new Need(buf.readVarInt(), buf.readVarInt()));
			}
			return new WallPage(grow, kind, done, stale, new BoundingBox(x0, 0, z0, x1, 0, z1), gates, choices, rank, waits, buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
		}

		@Override
		public Type<WallPage> type() {
			return TYPE;
		}
	}

	/** Client to server. BUILD and KEEP bring the kind, GATE a place on the map. */
	public record WallAsk(Wish wish, int kind, int x, int z) implements CustomPacketPayload {
		public enum Wish {
			OPEN,
			/** A new wall along the border. What stood before is taken down and used again. */
			BUILD,
			/** The same, but what stood before stays as an inner wall. */
			KEEP,
			/** One more gate, or one less. */
			GATE,
			/** All of it goes. */
			DOWN,
			/** Gives material that the player carries. */
			GIVE,
			/** Sends the soldiers of the player to the wall, or calls them back. */
			SOLDIERS
		}

		public static final Type<WallAsk> TYPE = new Type<>(LivingSeasons.id("wall_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WallAsk> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeEnum(p.wish);
			buf.writeVarInt(p.kind);
			buf.writeInt(p.x);
			buf.writeInt(p.z);
		}, buf -> new WallAsk(buf.readEnum(Wish.class), buf.readVarInt(), buf.readInt(), buf.readInt()));

		public WallAsk(Wish wish) {
			this(wish, 0, 0, 0);
		}

		public WallAsk(Wish wish, int kind) {
			this(wish, kind, 0, 0);
		}

		@Override
		public Type<WallAsk> type() {
			return TYPE;
		}
	}
}
