package net.livingseasons.dragon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** A dragon egg that lies warm. Its cracks glow more and more, and once it trembles, the first touch lets the dragon out. */
public class WakingEggBlock extends BaseEntityBlock {
	private static final VoxelShape SHAPE = Block.column(14, 0, 16);
	/** 0 to 3 while it wakes, 4 when it is ready. */
	public static final IntegerProperty CRACKS = IntegerProperty.create("cracks", 0, 4);
	public static final EnumProperty<DragonKind> KIND = EnumProperty.create("kind", DragonKind.class);
	public static final int READY = 4;

	public WakingEggBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(CRACKS, 0).setValue(KIND, DragonKind.VOID));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(CRACKS, KIND);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	/** Whether an egg on this place is kept warm from below. */
	public static boolean isWarm(LevelReader level, BlockPos egg) {
		BlockState below = level.getBlockState(egg.below());
		return below.is(Dragons.WARMS_EGGS) && below.getValueOrElse(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new WakingEggBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Dragons.EGG_ENTITY, WakingEggBlockEntity::tick);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
		super.setPlacedBy(level, pos, state, by, stack);
		DragonSoul soul = stack.get(Dragons.SOUL);
		if (soul != null && !level.isClientSide() && level.getBlockEntity(pos) instanceof WakingEggBlockEntity egg) {
			egg.setSoul(soul);
			level.setBlockAndUpdate(pos, state.setValue(KIND, soul.kind()));
		}
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof WakingEggBlockEntity egg) {
			egg.touch(server);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
		return List.of(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof WakingEggBlockEntity egg ? egg.item() : new ItemStack(Items.DRAGON_EGG));
	}

	@Override
	protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean data) {
		return level.getBlockEntity(pos) instanceof WakingEggBlockEntity egg ? egg.item() : new ItemStack(Items.DRAGON_EGG);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		int cracks = state.getValue(CRACKS);
		for (int i = 0; i <= cracks / 2; i++) {
			level.addParticle(new DustParticleOptions(state.getValue(KIND).color, 0.6f + 0.15f * cracks), pos.getX() + 0.1 + 0.8 * random.nextDouble(), pos.getY() + random.nextDouble(),
				pos.getZ() + 0.1 + 0.8 * random.nextDouble(), 0, 0.03, 0);
		}
	}
}
