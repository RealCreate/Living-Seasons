package net.livingseasons.dragon;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.runes.Runestones;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Spawner;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Spawn eggs for creative mode, one for each kind of dragon and one for the elder. What comes out is ready to work with:
 * grown, saddled and yours. A sneaking player gets a wild one instead, and an egg used on a dragon gives a hatchling.
 *
 * <p>The elder from an egg is not the one that the world remembers, so the story of the elder dragon stays as it is. It
 * is always tame: a wild one without its lair can't fight, and nobody would see it.
 */
public final class DragonSpawnEggItem extends SpawnEggItem {
	/** How far from its home a wild one attacks. */
	private static final int WILD_RADIUS = 30;
	private static final Map<DragonKind, DragonSpawnEggItem> EGGS = new EnumMap<>(DragonKind.class);
	private static @Nullable DragonSpawnEggItem elder;

	private static final Map<Species, DragonSpawnEggItem> WILD = new EnumMap<>(Species.class);

	/** Null for the elder dragon, and for those from the wild. */
	private final @Nullable DragonKind kind;
	private final @Nullable Species species;

	private DragonSpawnEggItem(@Nullable DragonKind kind, @Nullable Species species, Properties properties) {
		super(properties);
		this.kind = kind;
		this.species = species;
	}

	static void init() {
		for (DragonKind kind : DragonKind.values()) {
			CompoundTag data = new CompoundTag();
			data.putString("kind", kind.getSerializedName());
			data.putFloat("growth", Dragon.GROWN);
			EGGS.put(kind, register(kind.getSerializedName() + "_dragon_spawn_egg", kind, null, new Properties().component(DataComponents.ENTITY_DATA, TypedEntityData.of(Dragons.DRAGON, data))));
		}
		for (Species species : Species.values()) {
			WILD.put(species, register(species.id + "_spawn_egg", null, species, new Properties().spawns(species.type())));
		}
		elder = register("elder_dragon_spawn_egg", null, null, new Properties().spawns(Elder.DRAGON));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(output -> {
			EGGS.values().forEach(output::accept);
			WILD.values().forEach(output::accept);
			output.accept(elder);
		});
	}

	private static DragonSpawnEggItem register(String name, @Nullable DragonKind kind, @Nullable Species species, Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new DragonSpawnEggItem(kind, species, properties.setId(key)));
	}

	/** The egg that this dragon would come from, for the pick key. */
	static ItemStack of(Dragon dragon) {
		return new ItemStack(dragon instanceof ElderDragon ? elder : dragon instanceof Drake drake ? WILD.get(drake.species()) : EGGS.get(dragon.kind()));
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		// Dragons never leave the world by themselves, so a spawner would fill it with them.
		if (!(context.getPlayer() instanceof Player player) || level.getBlockEntity(pos) instanceof Spawner) {
			return InteractionResult.FAIL;
		}
		if (!(level instanceof ServerLevel server)) {
			return InteractionResult.SUCCESS;
		}
		BlockPos at = level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() ? pos : pos.relative(context.getClickedFace());
		return place(server, (ServerPlayer) player, context.getItemInHand(), at);
	}

	/** On water and lava. */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
		if (hit.getType() != HitResult.Type.BLOCK || !(level.getBlockState(hit.getBlockPos()).getBlock() instanceof LiquidBlock)) {
			return InteractionResult.PASS;
		}
		if (!(level instanceof ServerLevel server)) {
			return InteractionResult.SUCCESS;
		}
		return level.mayInteract(player, hit.getBlockPos()) ? place(server, (ServerPlayer) player, player.getItemInHand(hand), hit.getBlockPos().above()) : InteractionResult.FAIL;
	}

	private InteractionResult place(ServerLevel level, ServerPlayer player, ItemStack stack, BlockPos pos) {
		Dragon dragon = species != null ? species.type().create(level, EntitySpawnReason.SPAWN_ITEM_USE) : kind == null ? Elder.DRAGON.create(level, EntitySpawnReason.SPAWN_ITEM_USE) : Dragons.DRAGON.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
		if (dragon == null) {
			return InteractionResult.FAIL;
		}
		if (kind != null) {
			dragon.setKind(kind);
			dragon.setGrowth(Dragon.GROWN);
		} else if (dragon instanceof Drake drake) {
			drake.anyCoat();
		}
		// Right where the player clicked, or as close to it as something so large can stand.
		Vec3 at = Vec3.atBottomCenterOf(pos), ahead = Vec3.directionFromRotation(0, player.getYRot());
		turn(dragon, at, player);
		// Far enough away to see it: the wings and legs reach further than its box.
		double wide = 1.6 * dragon.size();
		for (int step = 1; step <= 10 && dragon.getBoundingBox().inflate(wide, 0, wide).intersects(player.getBoundingBox()); step++) {
			turn(dragon, at.add(ahead.scale(step)), player);
		}
		if (!level.noCollision(dragon)) {
			Vec3 room = Runestones.roomNear(level, pos, dragon);
			if (room != null) {
				turn(dragon, room, player);
			}
			// The nearest room may be above the roof, or in the next cave.
			if (room == null || !sees(player, dragon)) {
				player.sendSystemMessage(Component.translatable("livingseasons.dragon.spawn_egg.no_room"), true);
				return InteractionResult.FAIL;
			}
		}
		if (dragon instanceof ElderDragon old) {
			old.belongTo(player);
		} else if (player.isSecondaryUseActive()) {
			if (species == null) {
				dragon.setHome(dragon.blockPosition(), WILD_RADIUS);
			} else {
				dragon.setPersistenceRequired();
			}
		} else {
			own(dragon, player);
			dragon.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			dragon.setGuaranteedDrop(EquipmentSlot.SADDLE);
		}
		return release(level, player, stack, dragon);
	}

	private static boolean sees(Player player, Dragon dragon) {
		Vec3 eye = player.getEyePosition();
		return player.level().clip(new ClipContext(eye, dragon.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS
			|| player.level().clip(new ClipContext(eye, dragon.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
	}

	/** Used on a dragon: a small one beside it. */
	InteractionResult hatchling(Player player, Dragon beside, ItemStack stack) {
		if (kind == null && species == null) {
			return InteractionResult.PASS;
		}
		if (!(player instanceof ServerPlayer owner)) {
			return InteractionResult.SUCCESS;
		}
		ServerLevel level = owner.level();
		Dragon dragon = (species == null ? Dragons.DRAGON : species.type()).create(level, EntitySpawnReason.SPAWN_ITEM_USE);
		if (dragon == null) {
			return InteractionResult.FAIL;
		}
		if (kind != null) {
			dragon.setKind(kind);
		} else if (dragon instanceof Drake drake) {
			drake.anyCoat();
		}
		dragon.setGrowth(0);
		// Between the two, not under the belly of the large one.
		Vec3 way = player.position().subtract(beside.position()).horizontal();
		turn(dragon, beside.position().add(way.normalize().scale(Math.min(way.length(), beside.getBbWidth() / 2 + 0.6))), player);
		if (!level.noCollision(dragon)) {
			turn(dragon, beside.position(), player);
		}
		own(dragon, owner);
		return release(level, owner, stack, dragon);
	}

	/** Without the advancement for taming an animal, because nobody did. */
	private static void own(Dragon dragon, ServerPlayer player) {
		dragon.setTame(true, true);
		dragon.setOwner(player);
	}

	/** Shows the player its side. Its neck is so long that its head would end up behind them otherwise. */
	private static void turn(Dragon dragon, Vec3 pos, Player player) {
		float yaw = player.getYRot() + 90;
		dragon.snapTo(pos.x, pos.y, pos.z, yaw, 0);
		dragon.setYHeadRot(yaw);
		dragon.setYBodyRot(yaw);
	}

	private InteractionResult release(ServerLevel level, ServerPlayer player, ItemStack stack, Dragon dragon) {
		dragon.applyComponentsFromItemStack(stack); // the name of a renamed egg
		dragon.setHealth(dragon.getMaxHealth());
		if (!level.addFreshEntity(dragon)) {
			return InteractionResult.FAIL;
		}
		stack.consume(1, player);
		player.awardStat(Stats.ITEM_USED.get(this));
		level.gameEvent(player, GameEvent.ENTITY_PLACE, dragon.position());
		dragon.playAmbientSound();
		return InteractionResult.SUCCESS;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, display, lines, flag);
		for (String line : kind == null ? new String[]{"elder"} : new String[]{"yours", "wild", "small"}) {
			lines.accept(Component.translatable("livingseasons.dragon.spawn_egg." + line).withStyle(ChatFormatting.GRAY));
		}
	}
}
