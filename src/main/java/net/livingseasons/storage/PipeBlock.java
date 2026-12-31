package net.livingseasons.storage;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.livingseasons.work.Storehouse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A pipe. It reaches out to other pipes of its sort and to whatever holds things, unless that side is shut with a pipe key. */
public class PipeBlock extends Block implements EntityBlock, SimpleWaterloggedBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
	public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
	private static final VoxelShape[] SHAPES = new VoxelShape[64];

	static {
		VoxelShape core = Block.box(4.5, 4.5, 4.5, 11.5, 11.5, 11.5);
		VoxelShape[] arms = new VoxelShape[6];
		for (Direction side : Direction.values()) {
			double[] a = {5, 5, 5}, b = {11, 11, 11};
			int axis = side.getAxis().ordinal();
			if (side.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
				a[axis] = 11;
				b[axis] = 16;
			} else {
				a[axis] = 0;
				b[axis] = 5;
			}
			arms[side.ordinal()] = Block.box(a[0], a[1], a[2], b[0], b[1], b[2]);
		}
		for (int i = 0; i < 64; i++) {
			VoxelShape shape = core;
			for (Direction side : Direction.values()) {
				if ((i >> side.ordinal() & 1) != 0) {
					shape = Shapes.or(shape, arms[side.ordinal()]);
				}
			}
			SHAPES[i] = shape;
		}
	}

	/** Handed to the block states, which are made before the block knows what it is. */
	private static PipeKind making;

	public final PipeKind kind;

	private PipeBlock(PipeKind kind, Properties properties) {
		super(properties);
		this.kind = kind;
		BlockState state = stateDefinition.any().setValue(WATERLOGGED, false);
		for (Direction side : Direction.values()) {
			state = state.setValue(side(side), false);
		}
		registerDefaultState(kind.guides() ? state.setValue(FACING, Direction.UP) : state);
	}

	static PipeBlock make(PipeKind kind, Properties properties) {
		making = kind;
		return new PipeBlock(kind, properties);
	}

	static BooleanProperty side(Direction side) {
		return net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side);
	}

	static boolean open(BlockState state, Direction side) {
		return state.getValue(side(side));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		for (Direction side : Direction.values()) {
			builder.add(side(side));
		}
		builder.add(WATERLOGGED);
		if (making.guides()) {
			builder.add(FACING);
		}
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new PipeEntity(pos, state);
	}

	@SuppressWarnings("unchecked")
	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return type != Vaults.PIPE ? null : (BlockEntityTicker<T>) (level.isClientSide() ? (BlockEntityTicker<PipeEntity>) (l, p, s, pipe) -> pipe.clientTick() : (BlockEntityTicker<PipeEntity>) (l, p, s, pipe) -> pipe.serverTick((ServerLevel) l, s));
	}

	// --- Where it reaches ---

	/** Whether a pipe here would reach out to this side. */
	private boolean reaches(LevelReader level, BlockPos pos, Direction side) {
		if (level.getBlockEntity(pos) instanceof PipeEntity here && here.isShut(side)) {
			return false;
		}
		BlockPos next = pos.relative(side);
		BlockState there = level.getBlockState(next);
		if (there.getBlock() instanceof PipeBlock other) {
			return other.kind.fluid() == kind.fluid() && !(kind.destroys() && other.kind == kind) && !(level.getBlockEntity(next) instanceof PipeEntity pipe && pipe.isShut(side.getOpposite()));
		}
		if (kind.fluid()) {
			return kind == PipeKind.FLUID_PULL && there.getFluidState().isSource() && there.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock
				|| level instanceof Level l && FluidStorage.SIDED.find(l, next, side.getOpposite()) != null;
		}
		if (Vaults.isStation(there)) {
			return true;
		}
		if (kind == PipeKind.CRAFT && there.is(Blocks.CRAFTING_TABLE) || kind == PipeKind.STORAGE && Storehouse.isDesk(there)) {
			return true;
		}
		return level instanceof Level l && ItemStorage.SIDED.find(l, next, side.getOpposite()) != null;
	}

	BlockState shaped(BlockState state, LevelReader level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			state = state.setValue(side(side), reaches(level, pos, side));
		}
		return state;
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState state = shaped(defaultBlockState(), context.getLevel(), context.getClickedPos())
			.setValue(WATERLOGGED, context.getLevel().getFluidState(context.getClickedPos()).is(Fluids.WATER));
		return kind.guides() ? state.setValue(FACING, context.getClickedFace().getOpposite()) : state;
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos next, BlockState there, RandomSource random) {
		if (state.getValue(WATERLOGGED)) {
			ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
		}
		BlockState now = state.setValue(side(side), reaches(level, pos, side));
		if (now != state) {
			Nets.changed();
		}
		return now;
	}

	/** Some things only tell afterwards that they hold something, for example other mods' machines. */
	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, net.minecraft.world.level.redstone.@Nullable Orientation orientation, boolean moved) {
		super.neighborChanged(state, level, pos, block, orientation, moved);
		if (level instanceof ServerLevel) {
			BlockState now = shaped(state, level, pos);
			if (now != state) {
				level.setBlock(pos, now, Block.UPDATE_ALL);
				Nets.changed();
			}
		}
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
		super.onPlace(state, level, pos, old, moved);
		Nets.changed();
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(state, level, pos, moved);
		Nets.changed();
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack item) {
		super.setPlacedBy(level, pos, state, by, item);
		if (by instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof PipeEntity pipe) {
			pipe.belongsTo(player);
			Vaults.placed(player, "pipe/" + kind.name().toLowerCase(java.util.Locale.ROOT));
		}
	}

	// --- Hands ---

	/** The arm that was clicked, or the side of the middle. */
	static Direction clicked(BlockHitResult hit) {
		Vec3 at = hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));
		double x = Math.abs(at.x), y = Math.abs(at.y), z = Math.abs(at.z);
		if (Math.max(x, Math.max(y, z)) < 0.23) {
			return hit.getDirection();
		}
		return Direction.getApproximateNearest(at.x, at.y, at.z);
	}

	/** A pipe key shuts a side or opens it again. */
	InteractionResult turnKey(ServerLevel level, BlockPos pos, BlockState state, Direction side) {
		if (!(level.getBlockEntity(pos) instanceof PipeEntity pipe)) {
			return InteractionResult.PASS;
		}
		pipe.shut(side, !pipe.isShut(side));
		BlockState now = shaped(state, level, pos);
		level.setBlock(pos, now, Block.UPDATE_ALL);
		BlockPos next = pos.relative(side);
		if (level.getBlockState(next).getBlock() instanceof PipeBlock other) {
			// A side that both had shut opens from either.
			if (!pipe.isShut(side) && level.getBlockEntity(next) instanceof PipeEntity there && there.isShut(side.getOpposite())) {
				there.shut(side.getOpposite(), false);
				level.setBlock(pos, shaped(level.getBlockState(pos), level, pos), Block.UPDATE_ALL);
			}
			level.setBlock(next, other.shaped(level.getBlockState(next), level, next), Block.UPDATE_ALL);
		}
		Nets.changed();
		level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7f, pipe.isShut(side) ? 0.8f : 1.2f);
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (kind.guides()) {
			if (!level.isClientSide()) {
				Direction to = state.getValue(FACING);
				for (int i = 0; i < 6; i++) {
					to = Direction.from3DDataValue((to.get3DDataValue() + 1) % 6);
					if (open(state, to)) {
						break;
					}
				}
				level.setBlock(pos, state.setValue(FACING, to), Block.UPDATE_ALL);
				level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7f, 1.1f);
			}
			return InteractionResult.SUCCESS;
		}
		if (!kind.sorts() && !kind.filters() && kind != PipeKind.STOCK && kind != PipeKind.CRAFT && kind != PipeKind.REQUEST) {
			return InteractionResult.PASS;
		}
		if (player instanceof ServerPlayer p && !p.isSpectator() && level.getBlockEntity(pos) instanceof PipeEntity pipe) {
			if (!Vaults.may(p, pipe.owner())) {
				return InteractionResult.FAIL;
			}
			if (kind == PipeKind.REQUEST) {
				LedgerMenu.open(p, (ServerLevel) level, pos, pos, false);
			} else {
				PipeMenu.open(p, pipe);
			}
		}
		return InteractionResult.SUCCESS;
	}

	// --- Everything else ---

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		int i = 0;
		for (Direction side : Direction.values()) {
			i |= open(state, side) ? 1 << side.ordinal() : 0;
		}
		return SHAPES[i];
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return !state.getValue(WATERLOGGED);
	}

	@Override
	protected FluidState getFluidState(BlockState state) {
		return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource() : super.getFluidState(state);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		BlockState out = state;
		for (Direction side : Direction.values()) {
			out = out.setValue(side(rotation.rotate(side)), open(state, side));
		}
		return kind.guides() ? out.setValue(FACING, rotation.rotate(state.getValue(FACING))) : out;
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		BlockState out = state;
		for (Direction side : Direction.values()) {
			out = out.setValue(side(mirror.mirror(side)), open(state, side));
		}
		return kind.guides() ? out.setValue(FACING, mirror.mirror(state.getValue(FACING))) : out;
	}
}
