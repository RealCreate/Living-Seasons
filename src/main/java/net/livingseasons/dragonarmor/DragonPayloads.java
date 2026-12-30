package net.livingseasons.dragonarmor;

import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import org.jspecify.annotations.Nullable;

public final class DragonPayloads {
	private DragonPayloads() {
	}

	/** Server to client: open the forge, with the server's prices. */
	public record Open(BlockPos forge, DragonConfig.Step[] scales, DragonConfig.Step wings, DragonConfig.Step[] shards, DragonConfig.Step[] elements, DragonConfig.Step elder, DragonConfig.Step[] dust,
		int fusionLevel, int splitLevel, int shardsPerScale, int grindLevel, int dustPerShard, float stepCost, float guardPerStep) implements CustomPacketPayload {
		public static final Type<Open> TYPE = new Type<>(LivingSeasons.id("dragon_forge_open"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.forge);
			write(buf, p.scales);
			write(buf, p.wings);
			write(buf, p.shards);
			write(buf, p.elements);
			write(buf, p.elder);
			write(buf, p.dust);
			buf.writeVarInt(p.fusionLevel).writeVarInt(p.splitLevel).writeVarInt(p.shardsPerScale).writeVarInt(p.grindLevel).writeVarInt(p.dustPerShard);
			buf.writeFloat(p.stepCost).writeFloat(p.guardPerStep);
		}, buf -> new Open(buf.readBlockPos(), read(buf, DragonGear.MAX), read(buf, 1)[0], read(buf, DragonGear.MAX), read(buf, DragonKind.values().length), read(buf, 1)[0], read(buf, DragonEssence.MAX),
			buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat()));

		private static void write(RegistryFriendlyByteBuf buf, DragonConfig.Step... steps) {
			for (DragonConfig.Step s : steps) {
				s.write(buf);
			}
		}

		private static DragonConfig.Step[] read(RegistryFriendlyByteBuf buf, int n) {
			DragonConfig.Step[] steps = new DragonConfig.Step[n];
			for (int i = 0; i < n; i++) {
				steps[i] = DragonConfig.Step.read(buf);
			}
			return steps;
		}

		/**
		 * What a step takes.
		 *
		 * @param second whether it would be the second kind of dust in a tool
		 */
		public DragonConfig.Step step(Work work, int level, int others) {
			return switch (work) {
				case SCALES -> scales[level - 1];
				case WINGS -> wings;
				case SHARDS -> shards[level - 1];
				case SPLIT -> new DragonConfig.Step(splitLevel, 1, 0, 0);
				case ELEMENT -> elements[level - 1];
				case ELDER -> elder;
				case GRIND -> new DragonConfig.Step(grindLevel, 1, 0, 0);
				case INFUSE -> {
					DragonConfig.Step step = dust[level - 1];
					yield others > 0 ? new DragonConfig.Step(Math.max(step.level(), Math.min(100, fusionLevel + 5 * (others - 1))), step.parts(), step.glue(), step.xp()) : step;
				}
				case SCRAPE -> new DragonConfig.Step(1, 0, 0, 0);
				// What else it takes is in Tempering.cost.
				case TEMPER -> new DragonConfig.Step(1, 0, 0, Tempering.xp(level));
			};
		}

		@Override
		public Type<Open> type() {
			return TYPE;
		}
	}

	/** Server to client: the work is done. The forge flares up. */
	public record Done(Work work) implements CustomPacketPayload {
		public static final Type<Done> TYPE = new Type<>(LivingSeasons.id("dragon_forge_done"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Done> CODEC = CustomPacketPayload.codec((p, buf) -> buf.writeEnum(p.work), buf -> new Done(buf.readEnum(Work.class)));

		@Override
		public Type<Done> type() {
			return TYPE;
		}
	}

	/**
	 * Client to server: do this work on the gear in this slot of my inventory.
	 *
	 * @param kind  the kind of dragon it is done with, or null
	 * @param level the level it would reach, so that a second click on its way does nothing unexpected. For what is split or
	 *              ground: how many of them.
	 */
	public record Graft(BlockPos forge, Work work, @Nullable DragonKind kind, int slot, int level) implements CustomPacketPayload {
		public static final Type<Graft> TYPE = new Type<>(LivingSeasons.id("dragon_forge_graft"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Graft> CODEC = CustomPacketPayload.codec((p, buf) -> {
			buf.writeBlockPos(p.forge);
			buf.writeEnum(p.work);
			buf.writeByte(p.kind == null ? -1 : p.kind.ordinal());
			buf.writeVarInt(p.slot);
			buf.writeVarInt(p.level);
		}, buf -> {
			BlockPos forge = buf.readBlockPos();
			Work work = buf.readEnum(Work.class);
			int kind = buf.readByte();
			return new Graft(forge, work, kind < 0 ? null : DragonKind.of(kind), buf.readVarInt(), buf.readVarInt());
		});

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
