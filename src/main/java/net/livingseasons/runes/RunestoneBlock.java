package net.livingseasons.runes;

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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A runestone, two or three blocks tall. The lowest block holds the block entity. */
public class RunestoneBlock extends BaseEntityBlock {
	public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
	public static final EnumProperty<Dress> DRESS = EnumProperty.create("dress", Dress.class);

	public final RuneKind kind;
	public final RuneRock rock;

	public RunestoneBlock(RuneKind kind, RuneRock rock, BlockBehaviour.Properties properties) {
		super(properties);
		this.kind = kind;
		this.rock = rock;
		registerDefaultState(stateDefinition.any().setValue(PART, 0).setValue(DRESS, Dress.NONE));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(PART, DRESS);
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return state.getValue(PART) == 0 ? new RunestoneBlockEntity(pos, state) : null;
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return createTickerHelper(type, Runestones.BLOCK_ENTITY, level.isClientSide() ? RunestoneBlockEntity::clientTick : RunestoneBlockEntity::serverTick);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return kind.shape(state.getValue(PART));
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	// --- Standing up and falling down ---

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockPos pos = context.getClickedPos();
		Level level = context.getLevel();
		for (int part = 1; part < kind.height; part++) {
			BlockPos above = pos.above(part);
			if (above.getY() > level.getMaxY() || !level.getBlockState(above).canBeReplaced(context)) {
				return null;
			}
		}
		return defaultBlockState();
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
		raise(level, pos, state);
		if (by instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof RunestoneBlockEntity stone) {
			stone.placedBy(player);
		}
	}

	/** Puts the upper blocks on top of the lowest one. */
	private void raise(Level level, BlockPos pos, BlockState state) {
		for (int part = 1; part < kind.height; part++) {
			level.setBlock(pos.above(part), state.setValue(PART, part), Block.UPDATE_ALL);
		}
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighbourPos,
			BlockState neighbour, RandomSource random) {
		int part = state.getValue(PART);
		boolean broken = direction == Direction.DOWN && part > 0 && !isPart(neighbour, part - 1)
			|| direction == Direction.UP && part < kind.height - 1 && !isPart(neighbour, part + 1);
		return broken ? Blocks.AIR.defaultBlockState() : super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbour, random);
	}

	private boolean isPart(BlockState state, int part) {
		return state.is(this) && state.getValue(PART) == part;
	}

	/** Only the lowest block drops the stone, also when another one was broken. It must not when the player gets no drops. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		int part = state.getValue(PART);
		if (!level.isClientSide() && part > 0 && (player.preventsBlockDrops() || !player.hasCorrectToolForDrops(state))) {
			BlockPos base = pos.below(part);
			if (isPart(level.getBlockState(base), 0)) {
				level.setBlock(base, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
			}
		}
		return super.playerWillDestroy(level, pos, state, player);
	}

	/** Changes what the season put on it, on all of its blocks. */
	void dress(Level level, BlockPos pos, Dress dress) {
		for (int part = 0; part < kind.height; part++) {
			BlockState state = level.getBlockState(pos.above(part));
			if (isPart(state, part) && state.getValue(DRESS) != dress) {
				level.setBlock(pos.above(part), state.setValue(DRESS, dress), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	// --- Use ---

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel && player instanceof ServerPlayer sp
				&& level.getBlockEntity(pos.below(state.getValue(PART))) instanceof RunestoneBlockEntity stone) {
			Runestones.touch(sp, stone);
		}
		return InteractionResult.SUCCESS;
	}
}
