package net.livingseasons.dragon;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.carts.Cage;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.Equippable;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Saddles that are made for dragons, in four looks and any color. They have bags, which keep what is in them wherever the
 * saddle goes, and a second seat from which a friend can use the breath and a companion can fight. The pictures and the
 * shape come from tools/dragon/build_saddles.py.
 */
public final class DragonSaddle {
	/** How a saddle looks, and the color of its cloth before anyone dyes it. */
	public enum Look {
		TRAVELER(0xA8432F), NORTHERN(0x4F6E8C), ROYAL(0x7A1FA0), VOIDFORGED(0x3A2A8C);

		public final String id = name().toLowerCase(Locale.ROOT);
		public final int cloth;

		Look(int cloth) {
			this.cloth = cloth;
		}
	}

	public static final int BAGS = 27;
	/** Where people sit, in blocks for a size of 1: how high, how far ahead of the middle of the body the one in front is, and how much higher and how far ahead the second one. */
	static final double SEAT = 0.525, FRONT = 0.68, SECOND_UP = 0.25, SECOND = 0.04;
	private static final double INVITE = 16;

	public static final Map<Look, Item> ITEMS;

	static {
		Map<Look, Item> items = new EnumMap<>(Look.class);
		for (Look look : Look.values()) {
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(look.id + "_dragon_saddle"));
			items.put(look, Registry.register(BuiltInRegistries.ITEM, key, new Saddle(look, new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.RARE).fireResistant()
				.component(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
				.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.SADDLE).setEquipSound(Saddleable.DEFAULT_EQUIP_SOUND).setAllowedEntities(Species.mounts())
					.setDispensable(false).setSwappable(false).setDamageOnHurt(false).setCanBeSheared(true).setShearingSound(SoundEvents.SADDLE_UNEQUIP).build()))));
		}
		ITEMS = Collections.unmodifiableMap(items);
	}

	private DragonSaddle() {
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> ITEMS.values().forEach(output::accept));
	}

	/** Null for anything that is no dragon saddle. */
	public static @Nullable Look look(ItemStack stack) {
		return stack.getItem() instanceof Saddle saddle ? saddle.look : null;
	}

	/** The color of the cloth. */
	public static int cloth(ItemStack stack) {
		Look look = look(stack);
		return DyedItemColor.getOrDefault(stack, 0xff000000 | (look == null ? 0xffffff : look.cloth));
	}

	/** Puts a saddle on, and gives back the one that was there. */
	static void put(Dragon dragon, ServerPlayer player, ItemStack stack) {
		ItemStack old = dragon.getItemBySlot(EquipmentSlot.SADDLE);
		ItemStack now = stack.copyWithCount(1);
		stack.consume(1, player);
		dragon.setItemSlot(EquipmentSlot.SADDLE, now);
		dragon.setGuaranteedDrop(EquipmentSlot.SADDLE);
		if (!old.isEmpty()) {
			player.getInventory().placeItemBackInInventory(old, net.minecraft.util.Prediction.SERVER_ONLY);
		}
		Deeds.event(player, "dragon_saddle", look(now).id, 1);
		if (now.has(DataComponents.DYED_COLOR)) {
			Deeds.add(player, "dragon_saddle_dyed", 1);
		}
	}

	// --- Bags ---

	static void open(Dragon dragon, ServerPlayer player) {
		if (!dragon.opensBags(player)) {
			return;
		}
		ItemStack saddle = dragon.getItemBySlot(EquipmentSlot.SADDLE);
		player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new Bags(id, inventory, dragon, saddle), Component.translatable("livingseasons.dragon_saddle.bags", dragon.getDisplayName())));
	}

	/** What may go into the bags: nothing that holds other things, or they could be put into each other without end. */
	static boolean fits(ItemStack stack) {
		return stack.getItem().canFitInsideContainerItems() && !stack.has(Dragons.SOUL);
	}

	/** The bags while they are open. The saddle itself always holds what is in them, so nothing is lost or doubled when it goes. */
	private static final class Bags extends AbstractContainerMenu {
		private final Dragon dragon;
		private final ItemStack saddle;

		Bags(int id, Inventory inventory, Dragon dragon, ItemStack saddle) {
			super(MenuType.GENERIC_9x3, id);
			this.dragon = dragon;
			this.saddle = saddle;
			NonNullList<ItemStack> items = NonNullList.withSize(BAGS, ItemStack.EMPTY);
			saddle.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
			SimpleContainer bags = new SimpleContainer(items.toArray(ItemStack[]::new)) {
				@Override
				public void setChanged() {
					super.setChanged();
					if (isWorn()) {
						saddle.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
					}
				}
			};
			for (int i = 0; i < BAGS; i++) {
				addSlot(new Slot(bags, i, 8 + i % 9 * 18, 18 + i / 9 * 18, Slot.Section.CONTAINER) {
					@Override
					public boolean mayPlace(ItemStack stack) {
						return isWorn() && fits(stack);
					}

					@Override
					public boolean mayPickup(Player player) {
						return isWorn();
					}
				});
			}
			addStandardInventorySlots(inventory, 8, 85);
			dragon.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8f, 0.8f);
		}

		private boolean isWorn() {
			return dragon.isAlive() && !dragon.isRemoved() && dragon.getItemBySlot(EquipmentSlot.SADDLE) == saddle;
		}

		@Override
		public boolean stillValid(Player player) {
			return isWorn() && dragon.isOwnedBy(player) && dragon.level() == player.level() && player.getEyePosition().distanceTo(dragon.position()) < 6.5 * dragon.size() + dragon.touchReach() + 4;
		}

		@Override
		public ItemStack quickMoveStack(Player player, int index) {
			Slot slot = slots.get(index);
			if (!slot.hasItem()) {
				return ItemStack.EMPTY;
			}
			ItemStack stack = slot.getItem(), before = stack.copy();
			if (index < BAGS ? !moveItemStackTo(stack, BAGS, slots.size(), true) : !moveItemStackTo(stack, 0, BAGS, false)) {
				return ItemStack.EMPTY;
			}
			if (stack.isEmpty()) {
				slot.setByPlayer(ItemStack.EMPTY);
			} else {
				slot.setChanged();
			}
			return before;
		}

		@Override
		public void removed(Player player) {
			super.removed(player);
			if (player instanceof ServerPlayer server && isWorn()) {
				int full = 0;
				for (int i = 0; i < BAGS; i++) {
					full += slots.get(i).hasItem() ? 1 : 0;
				}
				Deeds.max(server, "max/saddlebags", full);
			}
		}
	}

	// --- The second seat ---

	/** The nearest companion of the one in front takes the free seat behind. */
	static void invite(Dragon dragon, ServerPlayer pilot) {
		if (!dragon.hasDragonSaddle() || Cage.riders(dragon) != 1) {
			return;
		}
		dragon.level().getEntitiesOfClass(Ally.class, dragon.getBoundingBox().inflate(INVITE), ally -> ally.comesAlong(pilot)).stream()
			.min(Comparator.comparingDouble(dragon::distanceToSqr)).ifPresent(ally -> {
				if (ally.startRiding(dragon)) {
					Deeds.event(pilot, "dragon_companion", ally.role().name().toLowerCase(Locale.ROOT), 1);
				}
			});
	}

	/** Companions get off for a friend, and when the one in front does. */
	static void clear(Dragon dragon) {
		for (Entity passenger : java.util.List.copyOf(dragon.getPassengers())) {
			if (passenger instanceof Ally) {
				passenger.stopRiding();
			}
		}
	}

	private static final class Saddle extends Item {
		private final Look look;

		Saddle(Look look, Properties properties) {
			super(properties);
			this.look = look;
		}

		@Override
		public boolean canFitInsideContainerItems() {
			return false;
		}

		@Override
		public void onDestroyed(ItemEntity entity) {
			ItemContainerContents bags = entity.getItem().set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
			if (bags != null) {
				ItemUtils.onContainerDestroyed(entity, bags.nonEmptyItemCopyStream());
			}
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			lines.accept(Component.translatable("livingseasons.dragon_saddle.tip").withStyle(ChatFormatting.GRAY));
			lines.accept(Component.translatable("livingseasons.dragon_saddle.tip2").withStyle(ChatFormatting.GRAY));
		}
	}
}
