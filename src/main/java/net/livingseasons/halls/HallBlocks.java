package net.livingseasons.halls;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Everything in the halls that no other place has. */
public final class HallBlocks {
	static final EnumProperty<House> HOUSE = EnumProperty.create("house", House.class);
	/** 0 to 3: spring, summer, fall and winter. */
	static final IntegerProperty SIGN = IntegerProperty.create("sign", 0, 3);
	static final BooleanProperty LIT = BlockStateProperties.LIT;

	/** For building: the carved stone of each house. */
	public static final Map<House, Block> CARVED = new EnumMap<>(House.class);
	public static final Block COFFER = register("hall_coffer", Coffer::new, stone().strength(3, 1200).noOcclusion().lightLevel(s -> 7).noLootTable(), false);
	public static final Block DIAL = register("rune_dial", Dial::new, stone().strength(-1, 3600000).noLootTable().lightLevel(s -> s.getValue(LIT) ? 14 : 5), false);
	public static final Block MURAL = register("rune_mural", Mural::new, stone().strength(4, 1200).lightLevel(s -> 11), true);
	public static final Block VENT = register("hall_vent", Vent::new, stone().strength(4, 1200).noLootTable().lightLevel(s -> 4), false);
	public static final Block BARS = register("hall_bars", Bars::new, stone().strength(-1, 3600000).noLootTable().noOcclusion().pushReaction(PushReaction.IMMOVEABLE), false);
	public static final Block LID = register("closed_gate", Lid::new, stone().strength(-1, 3600000).noLootTable().noOcclusion().lightLevel(s -> 6).pushReaction(PushReaction.IMMOVEABLE), false);
	public static final Block ICICLE = register("icicle", Icicle::new, BlockBehaviour.Properties.of().strength(0.2f).sound(BlockSoundSets.GLASS).noOcclusion().noCollision().noLootTable().pushReaction(PushReaction.POPPED), true);
	public static final BlockEntityType<CofferEntity> COFFER_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("hall_coffer"), FabricBlockEntityTypeBuilder.create(CofferEntity::new, COFFER).build());

	static {
		for (House house : House.values()) {
			CARVED.put(house, register("carved_" + house.id + "_stone", Block::new, stone().strength(2, 6).requiresCorrectToolForDrops().lightLevel(s -> 8), true));
		}
	}

	private HallBlocks() {
	}

	private static BlockBehaviour.Properties stone() {
		return BlockBehaviour.Properties.of().sound(BlockSoundSets.DEEPSLATE_TILES);
	}

	private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties, boolean building) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
		ResourceKey<Item> item = ResourceKey.create(Registries.ITEM, key.identifier());
		Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
		if (building) {
			CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(output -> output.accept(block));
		}
		return block;
	}

	static void init() {
	}

	static BlockState bars(House house, boolean alongZ) {
		return BARS.defaultBlockState().setValue(HOUSE, house).setValue(BlockStateProperties.HORIZONTAL_AXIS, alongZ ? Direction.Axis.Z : Direction.Axis.X);
	}

	static BlockState lid() {
		return LID.defaultBlockState();
	}

	static BlockState vent(House house) {
		return VENT.defaultBlockState().setValue(HOUSE, house);
	}

	static BlockState dial(int sign, boolean lit) {
		return DIAL.defaultBlockState().setValue(SIGN, sign).setValue(LIT, lit);
	}

	static BlockState mural(int sign) {
		return MURAL.defaultBlockState().setValue(SIGN, sign);
	}

	static BlockState coffer(House house, Direction facing) {
		return COFFER.defaultBlockState().setValue(HOUSE, house).setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
	}

	static List<Block> all() {
		List<Block> all = new ArrayList<>(List.of(COFFER, DIAL, MURAL, VENT, BARS, LID, ICICLE));
		all.addAll(CARVED.values());
		return all;
	}

	/** One of the four stones of a riddle. */
	private static final class Dial extends Block {
		Dial(Properties properties) {
			super(properties);
			registerDefaultState(stateDefinition.any().setValue(SIGN, 0).setValue(LIT, false));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(SIGN, LIT);
		}

		@Override
		protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
			if (level instanceof ServerLevel server && player instanceof ServerPlayer p) {
				Halls.touch(server, pos, state, p);
			}
			return InteractionResult.SUCCESS;
		}
	}

	private static final class Mural extends Block {
		Mural(Properties properties) {
			super(properties);
			registerDefaultState(stateDefinition.any().setValue(SIGN, 0));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(SIGN);
		}

		@Override
		public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
			return defaultBlockState();
		}

		/** Whoever took one home can turn it. */
		@Override
		protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
			if (!player.mayBuild() || level instanceof ServerLevel server && Halls.at(server, pos) != null) {
				return InteractionResult.PASS;
			}
			level.setBlock(pos, state.cycle(SIGN), 3);
			return InteractionResult.SUCCESS;
		}
	}

	private static final class Vent extends Block {
		Vent(Properties properties) {
			super(properties);
			registerDefaultState(stateDefinition.any().setValue(HOUSE, House.THORN));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(HOUSE);
		}
	}

	private static final class Bars extends Block {
		private static final VoxelShape X = Block.box(0, 0, 6, 16, 16, 10), Z = Block.box(6, 0, 0, 10, 16, 16);

		Bars(Properties properties) {
			super(properties);
			registerDefaultState(stateDefinition.any().setValue(HOUSE, House.THORN).setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(HOUSE, BlockStateProperties.HORIZONTAL_AXIS);
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return state.getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.X ? X : Z;
		}

		@Override
		protected BlockState rotate(BlockState state, Rotation turn) {
			return turn == Rotation.CLOCKWISE_90 || turn == Rotation.COUNTERCLOCKWISE_90 ? state.cycle(BlockStateProperties.HORIZONTAL_AXIS) : state;
		}

		@Override
		protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
			if (player instanceof ServerPlayer p) {
				p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("livingseasons.hall.barred"));
			}
			return InteractionResult.SUCCESS;
		}
	}

	/** Lies over the way down to the place where the stones were closed. Four seals open it. */
	private static final class Lid extends Block {
		private static final VoxelShape SHAPE = Block.box(0, 12, 0, 16, 16, 16);

		Lid(Properties properties) {
			super(properties);
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return SHAPE;
		}

		@Override
		protected InteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
			if (level instanceof ServerLevel server && player instanceof ServerPlayer p && hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
				Halls.unseal(server, pos, p, stack);
			}
			return InteractionResult.SUCCESS;
		}
	}

	private static final class Icicle extends Block {
		private static final VoxelShape SHAPE = Block.box(4, 2, 4, 12, 16, 12);

		Icicle(Properties properties) {
			super(properties);
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return SHAPE;
		}
	}

	private static final class Coffer extends Block implements EntityBlock {
		private static final VoxelShape X = Block.box(1, 0, 2, 15, 13, 14), Z = Block.box(2, 0, 1, 14, 13, 15);

		Coffer(Properties properties) {
			super(properties);
			registerDefaultState(stateDefinition.any().setValue(HOUSE, House.THORN).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(HOUSE, BlockStateProperties.HORIZONTAL_FACING);
		}

		@Override
		public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
			return new CofferEntity(pos, state);
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return state.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis() == Direction.Axis.Z ? X : Z;
		}

		@Override
		protected BlockState rotate(BlockState state, Rotation turn) {
			return state.setValue(BlockStateProperties.HORIZONTAL_FACING, turn.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
		}

		@Override
		protected BlockState mirror(BlockState state, Mirror mirror) {
			return state.rotate(mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
		}

		@Override
		protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
			if (player instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof CofferEntity coffer) {
				coffer.open(p);
			}
			return InteractionResult.SUCCESS;
		}
	}
}
