package net.livingseasons.carving;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.List;

/** What the server and the rune table's book tell each other. */
public final class CarvingPayloads {
	private CarvingPayloads() {
	}

	/** Server to client: open the book of the rune table, with the server's prices. */
	public record Open(BlockPos table, int dustPerRune, List<RuneConfig.Step> steps) implements CustomPacketPayload {
		public static final Type<Open> TYPE = new Type<>(LivingSeasons.id("carving_open"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.table);
			buf.writeVarInt(p.dustPerRune);
			buf.writeVarInt(p.steps.size());
			p.steps.forEach(s -> s.write(buf));
		}, buf -> {
			BlockPos table = buf.readBlockPos();
			int dust = buf.readVarInt();
			int n = buf.readVarInt();
			List<RuneConfig.Step> steps = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				steps.add(RuneConfig.Step.read(buf));
			}
			return new Open(table, dust, steps);
		});

		@Override
		public Type<Open> type() {
			return TYPE;
		}
	}

	/** Server to client: a rune was carved. The book flashes. */
	public record Done(int level) implements CustomPacketPayload {
		public static final Type<Done> TYPE = new Type<>(LivingSeasons.id("carving_done"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Done> CODEC = CustomPacketPayload.codec((p, buf) -> buf.writeVarInt(p.level), buf -> new Done(buf.readVarInt()));

		@Override
		public Type<Done> type() {
			return TYPE;
		}
	}

	/**
	 * Client to server: carve this rune into the item in this slot of my inventory up to a level, or scrape the rune off.
	 *
	 * @param level the level it has now, so that a second click on its way does nothing unexpected
	 * @param to    the level it should have, one or several steps higher, or 0 to scrape it off
	 */
	public record Carve(BlockPos table, int slot, Holder<Enchantment> rune, int level, int to) implements CustomPacketPayload {
		public static final Type<Carve> TYPE = new Type<>(LivingSeasons.id("carving_carve"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Carve> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.table);
			buf.writeVarInt(p.slot);
			Enchantment.STREAM_CODEC.encode(buf, p.rune);
			buf.writeVarInt(p.level);
			buf.writeVarInt(p.to);
		}, buf -> new Carve(buf.readBlockPos(), buf.readVarInt(), Enchantment.STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<Carve> type() {
			return TYPE;
		}
	}
}
