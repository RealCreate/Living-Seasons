package net.livingseasons.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.Dragons;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Far away storage: vaults with coffers in them, pipes that carry things, and a ledger where everything can be found. The pictures,
 * shapes and recipes come from tools/storage/build_storage.py.
 *
 * <p>{@link Nets} finds what hangs together, {@link Net} is all of that as one storage, and {@link PipeEntity} moves what is on its way.
 */
public final class Vaults {
	/**
	 * What a coffer item knows.
	 *
	 * @param id    the number of its contents, see {@link Coffer}
	 * @param count how many things were in it when it was last taken out, only to be read
	 * @param kinds how many different ones
	 */
	public record Seal(UUID id, long count, int kinds) {
		static final Codec<Seal> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Seal::id), Codec.LONG.optionalFieldOf("count", 0L).forGetter(Seal::count), Codec.INT.optionalFieldOf("kinds", 0).forGetter(Seal::kinds)).apply(i, Seal::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Seal> STREAM_CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, Seal::id, ByteBufCodecs.VAR_LONG, Seal::count, ByteBufCodecs.VAR_INT, Seal::kinds, Seal::new);
	}

	public static final DataComponentType<Seal> SEAL = component("coffer", Seal.CODEC, Seal.STREAM_CODEC);
	public static final DataComponentType<Filter> FILTER = component("filter", Filter.CODEC, Filter.STREAM_CODEC);
	public static final DataComponentType<Pattern> PATTERN = component("pattern", Pattern.CODEC, Pattern.STREAM_CODEC);
	public static final DataComponentType<CaskEntity.Fill> FILL = component("cask", CaskEntity.Fill.CODEC, CaskEntity.Fill.STREAM_CODEC);

	public static final Map<PipeKind, PipeBlock> PIPES;
	public static final Map<CofferTier, Item> COFFERS;
	public static final Block VAULT = block("vault", VaultBlock::new, wood().strength(3f, 12f).noOcclusion());
	public static final Block LEDGER = block("ledger", LedgerBlock::new, wood().strength(2.5f).noOcclusion().lightLevel(s -> 5));
	public static final Block GATE = block("rune_gate", p -> new RuneGateBlock(false, p), stone().lightLevel(s -> 7));
	public static final Block GREAT_GATE = block("great_rune_gate", p -> new RuneGateBlock(true, p), stone().lightLevel(s -> 9));
	public static final Block CASK = block("cask", CaskBlock::new, wood().strength(2f).noOcclusion());
	public static final Item KEY = item("pipe_key", PipeKeyItem::new, new Item.Properties().stacksTo(1));
	public static final Item SCROLL = item("recipe_scroll", ScrollItem::new, new Item.Properties().stacksTo(16));

	static {
		Map<PipeKind, PipeBlock> pipes = new EnumMap<>(PipeKind.class);
		for (PipeKind kind : PipeKind.values()) {
			BlockBehaviour.Properties p = switch (kind.group) {
				case PLAIN, FLUID -> wood().strength(0.4f);
				case RUNE -> stone().strength(0.6f).lightLevel(s -> 3);
			};
			pipes.put(kind, (PipeBlock) block(kind.id, q -> PipeBlock.make(kind, q), p.noOcclusion().isRedstoneConductor((s, l, b) -> false)));
		}
		PIPES = Collections.unmodifiableMap(pipes);
		Map<CofferTier, Item> coffers = new EnumMap<>(CofferTier.class);
		for (CofferTier tier : CofferTier.values()) {
			Item.Properties p = new Item.Properties().stacksTo(1).rarity(tier == CofferTier.ELDER ? Rarity.EPIC : tier.level() > 3 ? Rarity.RARE : tier.level() > 1 ? Rarity.UNCOMMON : Rarity.COMMON);
			// What is in it can't burn: it would be a lot to lose to one spark.
			coffers.put(tier, item(tier.id + "_coffer", q -> new CofferItem(tier, q), p.fireResistant()));
		}
		COFFERS = Collections.unmodifiableMap(coffers);
	}

	public static final BlockEntityType<PipeEntity> PIPE = entity("pipe", PipeEntity::new, PIPES.values().toArray(Block[]::new));
	public static final BlockEntityType<VaultEntity> VAULT_ENTITY = entity("vault", VaultEntity::new, VAULT);
	public static final BlockEntityType<LedgerEntity> LEDGER_ENTITY = entity("ledger", LedgerEntity::new, LEDGER);
	public static final BlockEntityType<RuneGateEntity> GATE_ENTITY = entity("rune_gate", RuneGateEntity::new, GATE, GREAT_GATE);
	public static final BlockEntityType<CaskEntity> CASK_ENTITY = entity("cask", CaskEntity::new, CASK);

	public static final MenuType<PipeMenu> PIPE_MENU = Registry.register(BuiltInRegistries.MENU, LivingSeasons.id("pipe"), new ExtendedMenuType<>(PipeMenu::new, PipeMenu.Opening.CODEC));
	public static final MenuType<VaultMenu> VAULT_MENU = Registry.register(BuiltInRegistries.MENU, LivingSeasons.id("vault"), new ExtendedMenuType<>(VaultMenu::new, BlockPos.STREAM_CODEC));
	public static final MenuType<LedgerMenu> LEDGER_MENU = Registry.register(BuiltInRegistries.MENU, LivingSeasons.id("ledger"), new ExtendedMenuType<>(LedgerMenu::new, ByteBufCodecs.BOOL));

	/** The ledger that a player used last. Their backpack opens it from afar. */
	static final AttachmentType<GlobalPos> MINE = AttachmentRegistry.create(LivingSeasons.id("ledger"), b -> b.persistent(GlobalPos.CODEC).copyOnDeath().syncWith(GlobalPos.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	private Vaults() {
	}

	/** Whether a player has used a ledger, so that a backpack can reach it. Known on both sides. */
	public static boolean hasLedger(net.minecraft.world.entity.player.Player player) {
		return player.hasAttached(MINE);
	}

	private static BlockBehaviour.Properties wood() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).sound(BlockSoundSets.WOOD);
	}

	private static BlockBehaviour.Properties stone() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(2.5f, 12f).sound(BlockSoundSets.DEEPSLATE);
	}

	private static <T> DataComponentType<T> component(String name, Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> stream) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id(name), DataComponentType.<T>builder().persistent(codec).networkSynchronized(stream).cacheEncoding().build());
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> make, BlockBehaviour.Properties p) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, make.apply(p.setId(key)));
		item(name, q -> new Told(block, q), new Item.Properties().useBlockDescriptionPrefix());
		return block;
	}

	/** What it does stands below its name. */
	private static final class Told extends BlockItem {
		Told(Block block, Properties properties) {
			super(block, properties);
		}

		@SuppressWarnings("deprecation")
		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			super.appendHoverText(stack, context, display, lines, flag);
			lines.accept(Component.translatable("livingseasons.storage.what." + BuiltInRegistries.ITEM.getKey(this).getPath()).withStyle(ChatFormatting.GRAY));
			CaskEntity.Fill fill = stack.get(FILL);
			if (fill != null) {
				lines.accept(Component.translatable("livingseasons.storage.cask", FluidVariantAttributes.getName(fill.fluid()), fill.amount() / FluidConstants.BUCKET).withStyle(ChatFormatting.GOLD));
			}
		}
	}

	private static Item item(String name, Function<Item.Properties, Item> make, Item.Properties p) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, make.apply(p.setId(key)));
	}

	private static <T extends net.minecraft.world.level.block.entity.BlockEntity> BlockEntityType<T> entity(String name, FabricBlockEntityTypeBuilder.Factory<T> make, Block... blocks) {
		return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id(name), FabricBlockEntityTypeBuilder.create(make, blocks).build());
	}

	public static void init() {
		StoragePayloads.init();
		ItemStorage.SIDED.registerForBlockEntity((pipe, side) -> pipe.itemInlet(), PIPE);
		FluidStorage.SIDED.registerForBlockEntity((pipe, side) -> pipe.fluidInlet(), PIPE);
		ItemStorage.SIDED.registerForBlockEntity((ledger, side) -> ledger.inlet, LEDGER_ENTITY);
		ItemStorage.SIDED.registerForBlocks((level, pos, state, entity, side) -> level.getBlockEntity(base(state, pos)) instanceof VaultEntity vault ? vault.inlet : null, VAULT);
		FluidStorage.SIDED.registerForBlockEntity((cask, side) -> cask.tank, CASK_ENTITY);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			output.accept(VAULT);
			COFFERS.values().forEach(output::accept);
			output.accept(LEDGER);
			output.accept(SCROLL);
			output.accept(KEY);
			PIPES.values().forEach(output::accept);
			output.accept(GATE);
			output.accept(GREAT_GATE);
			output.accept(CASK);
		});
		ServerTickEvents.END_LEVEL_TICK.register(Flow::send);
		ServerTickEvents.END_SERVER_TICK.register(FarLedger::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			Nets.clear();
			Flow.clear();
			FarLedger.clear();
		});
		// A vault holds more than any chest, so only those with a key can take it down.
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> {
			if (player instanceof ServerPlayer p && isStation(state) && level.getBlockEntity(base(state, pos)) instanceof Owned owned) {
				return may(p, owned.owner());
			}
			return true;
		});
	}

	/** Vaults, ledgers and rune gates: what a network is made of besides pipes. */
	static boolean isStation(BlockState state) {
		return state.is(VAULT) || state.is(LEDGER) || state.getBlock() instanceof RuneGateBlock;
	}

	/** Where the one thing is that a block belongs to. Only a vault has two of them. */
	static BlockPos base(BlockState state, BlockPos pos) {
		return state.is(VAULT) && state.getValue(VaultBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
	}

	static List<BlockPos> parts(BlockState state, BlockPos base) {
		return state.is(VAULT) ? List.of(base, base.above()) : List.of(base);
	}

	/** What may go into a coffer. */
	static boolean fits(ItemVariant what) {
		return what.getComponents().get(Dragons.SOUL) == null;
	}

	/** Whether a player may use what belongs to someone, and tells them if not. */
	static boolean may(ServerPlayer player, @Nullable UUID owner) {
		if (Keys.of(player.level().getServer()).allows(owner, player.getUUID()) || player.isCreative() && player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
			return true;
		}
		player.sendSystemMessage(Component.translatable("livingseasons.storage.no_key"), true);
		return false;
	}

	static void placed(ServerPlayer player, String what) {
		Deeds.event(player, "storage", what, 1);
	}
}
