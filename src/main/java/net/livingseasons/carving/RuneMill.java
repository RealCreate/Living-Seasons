package net.livingseasons.carving;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.DragonGear;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.Repairable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/** The rune mill, which takes armor apart into its materials and its runes. What comes out is up to {@link Salvage}. */
public final class RuneMill extends HorizontalDirectionalBlock {
	private static final VoxelShape SHAPE = Shapes.or(Block.box(1, 0, 1, 15, 7, 15), Block.box(2, 7, 2, 14, 12, 14));
	private static final int REACH = 8;
	public static final Block BLOCK = make();

	private RuneMill(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	private static Block make() {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id("rune_mill"));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, new RuneMill(BlockBehaviour.Properties.of().setId(key).mapColor(MapColor.STONE)
			.strength(2.5f, 6f).requiresCorrectToolForDrops().lightLevel(s -> 5).noOcclusion().sound(BlockSoundSets.STONE)));
		ResourceKey<Item> item = ResourceKey.create(Registries.ITEM, key.identifier());
		Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
		return block;
	}

	static void init() {
		Salvage.init();
		PayloadTypeRegistry.clientboundPlay().register(MillPayloads.Open.TYPE, MillPayloads.Open.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MillPayloads.Done.TYPE, MillPayloads.Done.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MillPayloads.Mill.TYPE, MillPayloads.Mill.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(MillPayloads.Mill.TYPE, (payload, context) -> mill(context.player(), payload));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> output.accept(BLOCK));
	}

	// --- The block ---

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer sp && !sp.isSpectator() && ServerPlayNetworking.canSend(sp, MillPayloads.Open.TYPE)) {
			ServerPlayNetworking.send(sp, new MillPayloads.Open(pos, Salvage.Rules.current()));
		}
		return InteractionResult.SUCCESS;
	}

	// --- The work ---

	private static void mill(ServerPlayer player, MillPayloads.Mill ask) {
		BlockPos mill = ask.mill();
		Inventory inventory = player.getInventory();
		List<RuneConfig.Grind> grinds = RuneConfig.INSTANCE.mill;
		if (!player.isAlive() || player.isSpectator() || ask.grind() < 0 || ask.grind() >= grinds.size()
			|| player.distanceToSqr(mill.getX() + 0.5, mill.getY() + 0.5, mill.getZ() + 0.5) > REACH * REACH || !player.level().getBlockState(mill).is(BLOCK)) {
			return;
		}
		int done = 0;
		if (ask.slot() == MillPayloads.ALL_PLAIN) {
			for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
				if (Salvage.plain(inventory.getItem(i)) && grind(player, i, 0)) {
					done++;
				}
			}
		} else if (ask.slot() >= 0 && ask.slot() < Inventory.INVENTORY_SIZE && Item.getId(inventory.getItem(ask.slot()).getItem()) == ask.item() && grind(player, ask.slot(), ask.grind())) {
			// Only what is carried: nobody should grind the helmet on their head.
			done = 1;
		}
		if (done == 0) {
			return;
		}
		player.inventoryMenu.broadcastChanges();
		show(player.level(), mill, Math.min(4, done));
		if (ServerPlayNetworking.canSend(player, MillPayloads.Done.TYPE)) {
			ServerPlayNetworking.send(player, new MillPayloads.Done());
		}
	}

	/** Takes one piece apart, if it is armor and the grind can be paid. */
	private static boolean grind(ServerPlayer player, int slot, int which) {
		Inventory inventory = player.getInventory();
		RuneConfig.Grind grind = RuneConfig.INSTANCE.mill.get(which);
		ItemStack gear = inventory.getItem(slot);
		if (!Salvage.fits(gear)) {
			return false;
		}
		if (!player.isCreative() && grind.asks()) {
			if (Runes.count(inventory, Runes.material(grind.item())) < grind.amount()) {
				return false;
			}
			Carving.take(inventory, Runes.material(grind.item()), grind.amount());
		}
		List<ItemStack> made = Salvage.of(gear, Salvage.Rules.current(), grind);
		inventory.setItem(slot, ItemStack.EMPTY);
		int scrap = made.stream().filter(s -> s.is(DragonArmor.BATTLE_SCRAP)).mapToInt(ItemStack::getCount).sum();
		int runes = 0;
		for (ItemStack stack : made) {
			runes += stack.getItem() instanceof RuneItem ? stack.getCount() : 0;
			while (!stack.isEmpty()) {
				inventory.placeItemBackInInventory(stack.split(stack.getMaxStackSize()), Prediction.SERVER_ONLY);
			}
		}
		Deeds.event(player, "mill", kind(gear), 1);
		if (runes > 0) {
			Deeds.add(player, "mill_runes", runes);
		}
		if (scrap > 0) {
			Deeds.add(player, "battle_scrap", scrap);
		}
		if (DragonGear.of(gear).scales() > 0) {
			Deeds.add(player, "mill_scales", 1);
		}
		if (which == RuneConfig.INSTANCE.mill.size() - 1 && !gear.isDamaged()) {
			Deeds.add(player, "mill_whole", 1);
		}
		return true;
	}

	/** What a piece is made of, as advancements call it. */
	private static String kind(ItemStack gear) {
		String id = BuiltInRegistries.ITEM.getKey(gear.getItem()).getPath();
		if (id.startsWith("chainmail_")) {
			return "chainmail";
		}
		Repairable repairable = gear.get(DataComponents.REPAIRABLE);
		if (repairable != null) {
			for (var e : List.of(java.util.Map.entry("netherite", Items.NETHERITE_INGOT), java.util.Map.entry("diamond", Items.DIAMOND), java.util.Map.entry("gold", Items.GOLD_INGOT),
				java.util.Map.entry("iron", Items.IRON_INGOT), java.util.Map.entry("copper", Items.COPPER_INGOT), java.util.Map.entry("leather", Items.LEATHER))) {
				if (repairable.isValidRepairItem(new ItemStack(e.getValue()))) {
					return e.getKey();
				}
			}
		}
		return "other";
	}

	private static void show(ServerLevel level, BlockPos mill, int much) {
		double x = mill.getX() + 0.5;
		double y = mill.getY() + 0.85;
		double z = mill.getZ() + 0.5;
		level.sendParticles(ParticleTypes.CRIT, x, y, z, 14 * much, 0.3, 0.1, 0.3, 0.25);
		level.sendParticles(ParticleTypes.ENCHANT, x, y + 0.7, z, 20 * much, 0.3, 0.2, 0.3, 0.5);
		level.playSound(null, mill, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.8f, 0.7f);
		level.playSound(null, mill, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1f, 0.8f);
	}
}
