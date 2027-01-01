package net.livingseasons.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** A stone with a rune in it. Two of them join what is at either end, however far apart. Great ones reach into other worlds. */
public final class RuneGateBlock extends Block implements EntityBlock {
	public final boolean great;

	RuneGateBlock(boolean great, Properties properties) {
		super(properties);
		this.great = great;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new RuneGateEntity(pos, state);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack item) {
		super.setPlacedBy(level, pos, state, by, item);
		if (by instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof RuneGateEntity gate) {
			gate.placedBy(player, great);
			Vaults.placed(player, great ? "great_gate" : "gate");
		}
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer p && !p.isSpectator() && level.getBlockEntity(pos) instanceof RuneGateEntity gate && Vaults.may(p, gate.owner())) {
			gate.show(p);
		}
		return InteractionResult.SUCCESS;
	}

	@SuppressWarnings("unchecked")
	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() || type != Vaults.GATE_ENTITY ? null : (BlockEntityTicker<T>) (BlockEntityTicker<RuneGateEntity>) (l, p, s, gate) -> gate.tick((ServerLevel) l);
	}
}
