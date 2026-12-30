package net.livingseasons.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** The vault: a tall cabinet of oak and iron with room for ten coffers. */
public final class VaultBlock extends HorizontalDirectionalBlock implements EntityBlock {
	public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

	VaultBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, HALF);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockPos pos = context.getClickedPos();
		return context.getLevel().isInsideBuildHeight(pos.above()) && context.getLevel().getBlockState(pos.above()).canBeReplaced(context)
			? defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()) : null;
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack item) {
		super.setPlacedBy(level, pos, state, by, item);
		level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
		if (by instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof VaultEntity vault) {
			vault.belongsTo(player);
			Vaults.placed(player, "vault");
		}
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos next, BlockState there, RandomSource random) {
		boolean lower = state.getValue(HALF) == DoubleBlockHalf.LOWER;
		if (side == (lower ? Direction.UP : Direction.DOWN) && !(there.is(this) && there.getValue(HALF) != state.getValue(HALF))) {
			return Blocks.AIR.defaultBlockState();
		}
		return state;
	}

	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide() && player.preventsBlockDrops() && state.getValue(HALF) == DoubleBlockHalf.UPPER) {
			BlockState below = level.getBlockState(pos.below());
			if (below.is(this)) {
				// Otherwise the lower half would drop a vault in creative mode.
				level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
			}
		}
		return super.playerWillDestroy(level, pos, state, player);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer p && !p.isSpectator() && level.getBlockEntity(Vaults.base(state, pos)) instanceof VaultEntity vault && Vaults.may(p, vault.owner())) {
			p.openMenu(vault);
		}
		return InteractionResult.SUCCESS;
	}

	/** With a coffer in the hand, it goes straight into the first empty place. */
	@Override
	protected InteractionResult useItemOn(ItemStack item, BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
		if (CofferItem.tier(item) == null) {
			return super.useItemOn(item, state, level, pos, player, hand, hit);
		}
		if (player instanceof ServerPlayer p && level.getBlockEntity(Vaults.base(state, pos)) instanceof VaultEntity vault && Vaults.may(p, vault.owner())) {
			for (int i = 0; i < VaultEntity.PLACES; i++) {
				if (vault.getItem(i).isEmpty()) {
					vault.setItem(i, item.split(1));
					vault.filled(p);
					level.playSound(null, pos, net.minecraft.sounds.SoundEvents.CHEST_CLOSE, net.minecraft.sounds.SoundSource.BLOCKS, 0.6f, 1.3f);
					break;
				}
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new VaultEntity(pos, state) : null;
	}

	@SuppressWarnings("unchecked")
	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() || type != Vaults.VAULT_ENTITY ? null : (BlockEntityTicker<T>) (BlockEntityTicker<VaultEntity>) (l, p, s, vault) -> vault.tick((ServerLevel) l);
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction side) {
		return level.getBlockEntity(Vaults.base(state, pos)) instanceof VaultEntity vault ? vault.signal() : 0;
	}
}
