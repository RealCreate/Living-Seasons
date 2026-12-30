package net.livingseasons.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.SingleFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class CaskEntity extends BlockEntity {
	/** What is in a cask that is carried around. */
	public record Fill(FluidVariant fluid, long amount) {
		static final Codec<Fill> CODEC = RecordCodecBuilder.create(i -> i.group(
			FluidVariant.CODEC.fieldOf("fluid").forGetter(Fill::fluid), Codec.LONG.fieldOf("amount").forGetter(Fill::amount)).apply(i, Fill::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Fill> STREAM_CODEC = StreamCodec.composite(FluidVariant.PACKET_CODEC, Fill::fluid, ByteBufCodecs.VAR_LONG, Fill::amount, Fill::new);
	}

	public static final long ROOM = 16 * FluidConstants.BUCKET;

	public final SingleFluidStorage tank = SingleFluidStorage.withFixedCapacity(ROOM, this::poured);

	public CaskEntity(BlockPos pos, BlockState state) {
		super(Vaults.CASK_ENTITY, pos, state);
	}

	private void poured() {
		setChanged();
		if (level != null && !level.isClientSide()) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		tank.readValue(input);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		tank.writeValue(output);
	}

	@Override
	protected void applyImplicitComponents(DataComponentGetter components) {
		super.applyImplicitComponents(components);
		Fill fill = components.get(Vaults.FILL);
		if (fill != null) {
			tank.variant = fill.fluid;
			tank.amount = Math.min(ROOM, fill.amount);
		}
	}

	@Override
	protected void collectImplicitComponents(DataComponentMap.Builder components) {
		super.collectImplicitComponents(components);
		if (tank.amount > 0) {
			components.set(Vaults.FILL, new Fill(tank.variant, tank.amount));
		}
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		return saveCustomOnly(registries);
	}
}
