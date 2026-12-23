package net.livingseasons.dragonarmor;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.function.IntFunction;

public final class DragonPayloads {
	private DragonPayloads() {
	}

	/** Server to client: open the book of the dragon forge, with the server's prices. */
	public record Open(BlockPos forge, DragonConfig.Step[] scales, DragonConfig.Step wings, DragonConfig.Step[] shards, int splitLevel, int shardsPerScale) implements CustomPacketPayload {
		public static final Type<Open> TYPE = new Type<>(LivingSeasons.id("dragon_forge_open"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.forge);
			for (DragonConfig.Step s : p.scales) {
				s.write(buf);
			}
			p.wings.write(buf);
			for (DragonConfig.Step s : p.shards) {
				s.write(buf);
			}
			buf.writeVarInt(p.splitLevel);
			buf.writeVarInt(p.shardsPerScale);
		}, buf -> {
			IntFunction<DragonConfig.Step[]> three = n -> {
				DragonConfig.Step[] steps = new DragonConfig.Step[n];
				for (int i = 0; i < n; i++) {
					steps[i] = DragonConfig.Step.read(buf);
				}
				return steps;
			};
			return new Open(buf.readBlockPos(), three.apply(DragonGear.MAX), DragonConfig.Step.read(buf), three.apply(DragonGear.MAX), buf.readVarInt(), buf.readVarInt());
		});

		/** What a step takes. */
		public DragonConfig.Step step(Work work, int level) {
			return switch (work) {
				case SCALES -> scales[level - 1];
				case WINGS -> wings;
				case SHARDS -> shards[level - 1];
				case SPLIT -> new DragonConfig.Step(splitLevel, 1, 0, 0);
			};
		}

		@Override
		public Type<Open> type() {
			return TYPE;
		}
	}

	/** Server to client: the work is done. The book flashes. */
	public record Done(Work work) implements CustomPacketPayload {
		public static final Type<Done> TYPE = new Type<>(LivingSeasons.id("dragon_forge_done"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Done> CODEC = CustomPacketPayload.codec((p, buf) -> buf.writeEnum(p.work), buf -> new Done(buf.readEnum(Work.class)));

		@Override
		public Type<Done> type() {
			return TYPE;
		}
	}

	/**
	 * Client to server: do this work on the armor in this slot of my inventory.
	 *
	 * @param level the level it would reach, so that a second click on its way does nothing unexpected
	 */
	public record Graft(BlockPos forge, Work work, int slot, int level) implements CustomPacketPayload {
		public static final Type<Graft> TYPE = new Type<>(LivingSeasons.id("dragon_forge_graft"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Graft> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.forge);
			buf.writeEnum(p.work);
			buf.writeVarInt(p.slot);
			buf.writeVarInt(p.level);
		}, buf -> new Graft(buf.readBlockPos(), buf.readEnum(Work.class), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<Graft> type() {
			return TYPE;
		}
	}

	/** Client to server: I beat my wings, in the air or to take off. The client has moved already. */
	public record Beat(boolean takeOff) implements CustomPacketPayload {
		public static final Type<Beat> TYPE = new Type<>(LivingSeasons.id("dragon_wingbeat"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Beat> CODEC = CustomPacketPayload.codec((p, buf) -> buf.writeBoolean(p.takeOff), buf -> new Beat(buf.readBoolean()));

		@Override
		public Type<Beat> type() {
			return TYPE;
		}
	}
}
