package net.livingseasons.block;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Fallen leaves, 1-8 layers like snow. Wind drifts them against walls. You sink into them
 * (they barely have collision) and they soften falls. They rot away in spring and summer.
 */
public class LeafPileBlock extends Block {
	public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
	private static final VoxelShape[] SHAPES = Block.boxes(8, height -> Block.column(16.0, 0.0, height * 2));

	public LeafPileBlock(BlockBehaviour.Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(LAYERS, 1));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES[state.getValue(LAYERS)];
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		// Deep piles: you sink in to about a quarter of the depth.
		return SHAPES[state.getValue(LAYERS) / 4];
	}

	@Override
	protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
		return SHAPES[state.getValue(LAYERS)];
	}

	@Override
	protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES[state.getValue(LAYERS)];
	}

	@Override
	protected boolean useShapeForLightOcclusion(BlockState state) {
		return true;
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockPos below = pos.below();
		BlockState belowState = level.getBlockState(below);
		if (belowState.is(this)) {
			return belowState.getValue(LAYERS) == 8;
		}
		return Block.isFaceFull(belowState.getCollisionShape(level, below), Direction.UP);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
		BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
		return !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbourState, random);
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
		// A deep enough pile catches you completely.
		double factor = Math.max(0.0, 1.0 - state.getValue(LAYERS) / 6.0);
		super.fallOn(level, state, pos, entity, fallDistance * factor);
		if (fallDistance >= 10 && state.getValue(LAYERS) >= 6 && entity instanceof ServerPlayer player && player.isAlive()) {
			Deeds.add(player, "leaf_landing", 1);
		}
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		Season season = SeasonClock.season();
		boolean rotting = season == Season.SPRING || season == Season.SUMMER;
		if (rotting && random.nextInt(4) == 0) {
			int layers = state.getValue(LAYERS);
			if (layers <= 1) {
				level.removeBlock(pos, false);
			} else {
				level.setBlock(pos, state.setValue(LAYERS, layers - 1), Block.UPDATE_ALL);
			}
		}
	}

	@Override
	protected boolean canBeReplaced(BlockState state, net.minecraft.world.item.context.BlockPlaceContext context) {
		return state.getValue(LAYERS) <= 2 && !context.getItemInHand().is(this.asItem());
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LAYERS);
	}
}
