package net.livingseasons.carts;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityDataRegistry;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Carts and caravans: a cart that horses, donkeys, mules and llamas pull, with six levels, a big load and its own looks.
 *
 * <p>For caravans that drive themselves: {@link #spawn} one, {@link Cart#harness} its animals, seat the driver with
 * {@code driver.startRiding(cart, true, true)}, keep players off with {@link Cart#setGuided} (unless {@link #GUESTS} lets them ride along), and send it from bend to bend
 * with {@link Cart#driveTo}. More carts go behind it with {@link Cart#follow}.
 */
public final class Carts {
	/** Animals that can pull a cart. */
	public static final TagKey<EntityType<?>> PULLERS = TagKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("pulls_carts"));
	/** Ground that carts are faster on. */
	public static final TagKey<Block> ROADS = TagKey.create(Registries.BLOCK, LivingSeasons.id("cart_roads"));

	private static final ResourceKey<EntityType<?>> CART_KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("cart"));
	private static final ResourceKey<EntityType<?>> CAGE_KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("cage"));
	private static final ResourceKey<Item> CAGE_ITEM_KEY = ResourceKey.create(Registries.ITEM, LivingSeasons.id("cage"));
	private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, LivingSeasons.id("cart"));

	public static final EntityType<Cart> CART = Registry.register(BuiltInRegistries.ENTITY_TYPE, CART_KEY, EntityType.Builder.<Cart>of(Cart::new, MobCategory.MISC)
		.noLootTable().fireImmune().sized(2f, 2.1f).clientTrackingRange(10).updateInterval(2).build(CART_KEY));
	public static final DataComponentType<CartLook> LOOK = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("cart"),
		DataComponentType.<CartLook>builder().persistent(CartLook.CODEC).networkSynchronized(CartLook.STREAM_CODEC).build());
	public static final CartItem ITEM = Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, new CartItem(new Item.Properties().setId(ITEM_KEY).stacksTo(1)));
	public static final EntityType<Cage> CAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE, CAGE_KEY, EntityType.Builder.<Cage>of(Cage::new, MobCategory.MISC)
		.noLootTable().fireImmune().sized(1.1f, 1.3f).clientTrackingRange(10).updateInterval(2).build(CAGE_KEY));
	public static final CageItem CAGE_ITEM = Registry.register(BuiltInRegistries.ITEM, CAGE_ITEM_KEY, new CageItem(new Item.Properties().setId(CAGE_ITEM_KEY).stacksTo(16)));
	public static final MenuType<CartMenu> MENU = Registry.register(BuiltInRegistries.MENU, LivingSeasons.id("cart"),
		new ExtendedMenuType<>(CartMenu::new, CartMenu.Opening.CODEC));

	/** The answer of {@link Guests} that lets someone on. */
	public static final Component WELCOME = Component.empty();

	/** Asked when a player wants to ride along on a cart that other code drives. */
	@FunctionalInterface
	public interface Guests {
		/** @return {@link #WELCOME}, why not, or null if this is not its cart */
		@Nullable Component asks(Cart cart, ServerPlayer player);
	}

	public static final Event<Guests> GUESTS = EventFactory.createArrayBacked(Guests.class, all -> (cart, player) -> {
		for (Guests one : all) {
			Component answer = one.asks(cart, player);
			if (answer != null) {
				return answer;
			}
		}
		return null;
	});

	/** Told when a guest has sat down. */
	@FunctionalInterface
	public interface Aboard {
		void sits(Cart cart, ServerPlayer player);
	}

	public static final Event<Aboard> ABOARD = EventFactory.createArrayBacked(Aboard.class, all -> (cart, player) -> {
		for (Aboard one : all) {
			one.sits(cart, player);
		}
	});

	private Carts() {
	}

	/** Before the first cart is made. */
	public static void init() {
		Cargo.init();
		FabricEntityDataRegistry.register(LivingSeasons.id("cart_look"), Cart.LOOK_SERIALIZER);
		PayloadTypeRegistry.serverboundPlay().register(CartPayloads.Work.TYPE, CartPayloads.Work.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CartPayloads.Paint.TYPE, CartPayloads.Paint.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CartPayloads.Rename.TYPE, CartPayloads.Rename.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(CartPayloads.Work.TYPE, (payload, context) -> {
			Cart cart = open(context.player());
			if (cart == null) {
				return;
			}
			if (payload.ask() == CartPayloads.Ask.UPGRADE.ordinal()) {
				upgrade(context.player(), cart);
			} else if (payload.ask() == CartPayloads.Ask.UNHARNESS.ordinal()) {
				cart.unharness();
			} else if (payload.ask() == CartPayloads.Ask.UNLOAD.ordinal()) {
				cart.unload();
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(CartPayloads.Paint.TYPE, (payload, context) -> {
			Cart cart = open(context.player());
			if (cart != null && payload.look().tier() == cart.tier() && payload.look().allowed()) {
				cart.setLook(payload.look());
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(CartPayloads.Rename.TYPE, (payload, context) -> {
			Cart cart = open(context.player());
			if (cart != null) {
				String name = StringUtil.filterText(payload.name()).trim();
				cart.setCustomName(name.isEmpty() ? null : Component.literal(name));
			}
		});
		// A click on an animal in front of a cart is meant for the cart. Food, name tags and the like still reach the animal.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player.isSpectator() || entity instanceof Cage || entity.getVehicle() == null) {
				return InteractionResult.PASS;
			}
			if (entity.getVehicle() instanceof Cage cage) {
				// Through the bars you can feed and trade, but everything else is meant for the cage.
				return player.getItemInHand(hand).isEmpty() || player.isSecondaryUseActive() || player.isPassenger() ? cage.interact(player, hand, entity.position()) : InteractionResult.PASS;
			}
			if (!(entity.getVehicle() instanceof Cart cart) || !Cart.isPulling(entity) && !Cargo.isStowed(entity)) {
				return InteractionResult.PASS;
			}
			if (hand != InteractionHand.MAIN_HAND) {
				return InteractionResult.FAIL;
			}
			if (cart.isGuided()) {
				return cart.interact(player, hand, entity.position()) == InteractionResult.PASS ? InteractionResult.FAIL : InteractionResult.SUCCESS;
			}
			if (!player.getItemInHand(hand).isEmpty()) {
				return InteractionResult.PASS;
			}
			if (player.isSecondaryUseActive()) {
				if (!level.isClientSide()) {
					entity.stopRiding();
				}
				return InteractionResult.SUCCESS;
			}
			return cart.interact(player, hand, entity.position());
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			CartLook look = CartLook.DEFAULT;
			for (CartTier tier : CartTier.values()) {
				look = look.withTier(tier);
				ItemStack stack = new ItemStack(ITEM);
				stack.set(LOOK, look);
				output.accept(stack);
			}
			output.accept(CAGE_ITEM);
		});
	}

	/** The cart whose book this player has open. */
	private static @Nullable Cart open(ServerPlayer player) {
		return player.containerMenu instanceof CartMenu menu && menu.cart != null && menu.stillValid(player) && !player.isSpectator() ? menu.cart : null;
	}

	/** Takes the materials and brings the cart up a level. What it carries stays where it is. */
	static boolean upgrade(ServerPlayer player, Cart cart) {
		CartTier next = cart.tier().next();
		if (next == null) {
			return false;
		}
		if (!player.isCreative()) {
			for (CartTier.Cost cost : next.costs) {
				if (cost.owned(player) < cost.count()) {
					return false;
				}
			}
			next.costs.forEach(cost -> cost.take(player));
		}
		cart.setLook(cart.look().withTier(next));
		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, cart.getX(), cart.getY() + 1, cart.getZ(), 24, 1, 0.6, 1, 0);
		cart.playSound(SoundEvents.SMITHING_TABLE_USE, 1, 0.9f);
		// The new level has more slots, so the book opens anew.
		cart.openCustomInventoryScreen(player);
		return true;
	}

	/** Puts a cart into the world. */
	public static @Nullable Cart spawn(ServerLevel level, Vec3 pos, float yaw, CartLook look) {
		Cart cart = CART.create(level, EntitySpawnReason.EVENT);
		if (cart == null) {
			return null;
		}
		cart.setLook(look);
		cart.snapTo(pos.x, pos.y, pos.z, yaw, 0);
		return level.addFreshEntity(cart) ? cart : null;
	}
}
