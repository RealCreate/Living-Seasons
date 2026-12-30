package net.livingseasons.storage;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tells players near a pipe what comes into it. Once a tick and all together, and nobody who is too far away to see it. */
public final class Flow {
	private static final double SEES = 48;

	/** @param parcel what is there now, or null amount 0 if it is gone */
	public record Step(BlockPos pipe, Parcel parcel) {
		static final StreamCodec<RegistryFriendlyByteBuf, Step> CODEC = StreamCodec.of(Step::write, Step::read);

		private static void write(RegistryFriendlyByteBuf buf, Step step) {
			Parcel p = step.parcel;
			buf.writeBlockPos(step.pipe);
			buf.writeVarInt(p.id);
			buf.writeVarLong(p.amount);
			if (p.amount <= 0) {
				return;
			}
			buf.writeByte((p.from == null ? 6 : p.from.get3DDataValue()) | (p.to == null ? 6 : p.to.get3DDataValue()) << 3 | (p.held ? 64 : 0));
			buf.writeByte(p.progress);
			buf.writeByte(p.speed);
			ItemVariant.PACKET_CODEC.encode(buf, p.item);
			if (p.item.isBlank()) {
				FluidVariant.PACKET_CODEC.encode(buf, p.fluid);
			}
		}

		private static Step read(RegistryFriendlyByteBuf buf) {
			BlockPos at = buf.readBlockPos();
			int id = buf.readVarInt();
			long amount = buf.readVarLong();
			if (amount <= 0) {
				Parcel p = Parcel.of(ItemVariant.blank(), 0);
				p.id = id;
				return new Step(at, p);
			}
			int sides = buf.readByte(), progress = buf.readByte(), speed = buf.readByte();
			ItemVariant item = ItemVariant.PACKET_CODEC.decode(buf);
			Parcel p = new Parcel(item, item.isBlank() ? FluidVariant.PACKET_CODEC.decode(buf) : FluidVariant.blank(), amount);
			p.id = id;
			p.from = (sides & 7) == 6 ? null : Direction.from3DDataValue(sides & 7);
			p.to = (sides >> 3 & 7) == 6 ? null : Direction.from3DDataValue(sides >> 3 & 7);
			p.held = (sides & 64) != 0;
			p.progress = progress;
			p.speed = speed;
			return new Step(at, p);
		}
	}

	public record Steps(List<Step> steps) implements CustomPacketPayload {
		public static final Type<Steps> TYPE = new Type<>(LivingSeasons.id("pipe_flow"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Steps> CODEC = Step.CODEC.apply(ByteBufCodecs.list()).map(Steps::new, Steps::steps);

		@Override
		public Type<Steps> type() {
			return TYPE;
		}
	}

	private static final Map<ServerLevel, List<Step>> NEW = new HashMap<>();

	private Flow() {
	}

	private static void add(PipeEntity pipe, Parcel p, long amount) {
		if (pipe.getLevel() instanceof ServerLevel level && !level.players().isEmpty()) {
			Parcel copy = new Parcel(p.item, p.fluid, amount);
			copy.id = p.id;
			copy.from = p.from;
			copy.to = p.to;
			copy.progress = Math.min(p.progress, p.speed);
			copy.speed = p.speed;
			copy.held = p.held;
			NEW.computeIfAbsent(level, k -> new ArrayList<>()).add(new Step(pipe.getBlockPos(), copy));
		}
	}

	static void moves(PipeEntity pipe, Parcel parcel) {
		add(pipe, parcel, parcel.amount);
	}

	static void gone(PipeEntity pipe, Parcel parcel) {
		add(pipe, parcel, 0);
	}

	static void send(ServerLevel level) {
		List<Step> all = NEW.remove(level);
		if (all == null) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			List<Step> near = all.stream().filter(s -> s.pipe.distToCenterSqr(player.position()) < SEES * SEES).toList();
			if (!near.isEmpty() && ServerPlayNetworking.canSend(player, Steps.TYPE)) {
				for (int i = 0; i < near.size(); i += 500) {
					ServerPlayNetworking.send(player, new Steps(List.copyOf(near.subList(i, Math.min(near.size(), i + 500)))));
				}
			}
		}
	}

	static void clear() {
		NEW.clear();
	}

	/** On the client: what the server told about a pipe. */
	public static void show(PipeEntity pipe, Parcel parcel) {
		pipe.parcels().removeIf(p -> p.id == parcel.id);
		if (parcel.amount > 0) {
			pipe.parcels().add(parcel);
		}
	}
}
