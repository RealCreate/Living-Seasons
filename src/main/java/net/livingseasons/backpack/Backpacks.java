package net.livingseasons.backpack;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Dragons;
import net.livingseasons.dragonarmor.Dragoncraft;
import net.livingseasons.skills.Skills;
import net.livingseasons.storage.FarLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.gamerules.GameRules;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Backpacks: worn in a place of their own, beside any armor and wings, and improved step by step up to the scales of the elder
 * dragon. Everything is kept in the item, wherever it goes. The pictures and the shapes come from
 * tools/dragon/build_backpacks.py.
 *
 * <p>Whatever else wants to put things into a backpack or take them out goes through {@link #insert} and {@link #change}.
 */
public final class Backpacks {
	public static final DataComponentType<PackScales> SCALES = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("backpack_scales"),
		DataComponentType.<PackScales>builder().persistent(PackScales.CODEC).networkSynchronized(PackScales.STREAM_CODEC).build());
	public static final Map<PackTier, Item> ITEMS;
	/** The backpack on a player's back. Known to the server only. */
	private static final AttachmentType<ItemStack> WORN = AttachmentRegistry.create(LivingSeasons.id("backpack"), b -> b.persistent(ItemStack.CODEC).copyOnDeath());
	/** What everyone sees of it. */
	private static final AttachmentType<PackLook> LOOK = AttachmentRegistry.create(LivingSeasons.id("backpack_look"), b -> b.syncWith(PackLook.STREAM_CODEC, AttachmentSyncPredicate.all()));
	public static final MenuType<PackMenu> MENU = Registry.register(BuiltInRegistries.MENU, LivingSeasons.id("backpack"), new ExtendedMenuType<>(PackMenu::new, ByteBufCodecs.VAR_INT));

	static {
		Map<PackTier, Item> items = new EnumMap<>(PackTier.class);
		for (PackTier tier : PackTier.values()) {
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(tier.id + "_backpack"));
			Item.Properties p = new Item.Properties().setId(key).stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
				.rarity(tier == PackTier.ELDER ? Rarity.EPIC : tier.fireproof() ? Rarity.RARE : tier == PackTier.TRAVELER ? Rarity.COMMON : Rarity.UNCOMMON);
			items.put(tier, Registry.register(BuiltInRegistries.ITEM, key, new BackpackItem(tier, tier.fireproof() ? p.fireResistant() : p)));
		}
		ITEMS = Collections.unmodifiableMap(items);
	}

	private Backpacks() {
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> ITEMS.values().forEach(output::accept));
		PayloadTypeRegistry.serverboundPlay().register(PackPayloads.Do.TYPE, PackPayloads.Do.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(PackPayloads.Do.TYPE, (payload, context) -> act(context.player(), payload));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				// Players who join or come back to life have the backpack, but nobody has been told how it looks.
				if (player.hasAttached(WORN) && !player.hasAttached(LOOK)) {
					show(player);
				}
				PackPowers.tick(player);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) {
				fall(player);
			}
		});
	}

	// --- What someone wears ---

	/** The backpack on a player's back, or an empty stack. Only the server knows it. */
	public static ItemStack worn(Player player) {
		return player.getAttachedOrElse(WORN, ItemStack.EMPTY);
	}

	/** What can be seen of it, on both sides. Null without one. */
	public static @Nullable PackLook look(Player player) {
		return player.getAttached(LOOK);
	}

	public static @Nullable PackTier tier(ItemStack stack) {
		return stack.getItem() instanceof BackpackItem item ? item.tier : null;
	}

	/** Whether the scales of this kind are on a player's back and awake. */
	static boolean works(ServerPlayer player, DragonKind kind) {
		return worn(player).getOrDefault(SCALES, PackScales.NONE).works(kind);
	}

	/** Puts a backpack on a player's back, or takes it off with an empty stack. Whatever was there is gone. */
	public static void wear(ServerPlayer player, ItemStack stack) {
		if (stack.isEmpty()) {
			player.removeAttached(WORN);
		} else {
			player.setAttached(WORN, stack);
		}
		show(player);
	}

	private static void show(ServerPlayer player) {
		ItemStack pack = worn(player);
		PackTier tier = tier(pack);
		if (tier == null) {
			player.removeAttached(LOOK);
			return;
		}
		PackLook look = PackLook.of(tier, pack);
		if (!look.equals(look(player))) {
			player.setAttached(LOOK, look);
		}
	}

	static void putOn(ServerPlayer player, InteractionHand hand) {
		ItemStack now = player.getItemInHand(hand);
		PackTier tier = tier(now);
		if (tier == null) {
			return;
		}
		ItemStack old = worn(player);
		player.setItemInHand(hand, old);
		wear(player, now);
		player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1f, 0.9f);
		reached(player, now, tier);
	}

	private static void reached(ServerPlayer player, ItemStack pack, PackTier tier) {
		Deeds.event(player, "backpack", tier.id, 1);
		Deeds.max(player, "max/backpack", tier.level());
		Deeds.max(player, "max/backpack_scales", pack.getOrDefault(SCALES, PackScales.NONE).size());
		if (pack.has(DataComponents.DYED_COLOR)) {
			Deeds.add(player, "backpack_dyed", 1);
		}
	}

	/** Whoever dies loses the backpack where they fell, with everything in it, unless it has the scales of a soul dragon. */
	private static void fall(ServerPlayer player) {
		ItemStack pack = worn(player);
		if (pack.isEmpty() || player.level().getGameRules().get(GameRules.KEEP_INVENTORY)) {
			return;
		}
		if (works(player, DragonKind.SOUL)) {
			Deeds.add(player, "backpack_kept", 1);
			return;
		}
		wear(player, ItemStack.EMPTY);
		ItemEntity lying = new ItemEntity(player.level(), player.getX(), player.getY() + 0.5, player.getZ(), pack);
		lying.setDefaultPickUpDelay();
		// It holds more than anything else that lies there, so it waits for you.
		lying.setUnlimitedLifetime();
		player.level().addFreshEntity(lying);
	}

	// --- What is in it ---

	/** What may go into a backpack: nothing that holds other things, or they could be put into each other without end. */
	public static boolean fits(ItemStack stack) {
		return stack.getItem().canFitInsideContainerItems() && !stack.has(Dragons.SOUL);
	}

	/** Changes what is in a backpack. The list has a place for every slot. Not while it is open: see {@link PackMenu}. */
	public static void change(ItemStack pack, Consumer<NonNullList<ItemStack>> how) {
		PackTier tier = tier(pack);
		if (tier == null) {
			return;
		}
		ItemContainerContents before = pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
		NonNullList<ItemStack> items = NonNullList.withSize(tier.slots, ItemStack.EMPTY);
		before.copyInto(items);
		how.accept(items);
		ItemContainerContents after = ItemContainerContents.fromItems(items);
		if (!after.equals(before)) {
			pack.set(DataComponents.CONTAINER, after);
		}
	}

	/** Puts something into a backpack and gives back what did not fit. */
	public static ItemStack insert(ItemStack pack, ItemStack stack) {
		ItemStack[] left = {stack};
		if (fits(stack)) {
			change(pack, items -> left[0] = insert(items, stack));
		}
		return left[0];
	}

	static ItemStack insert(NonNullList<ItemStack> items, ItemStack stack) {
		ItemStack left = stack.copy();
		for (ItemStack there : items) {
			if (!left.isEmpty() && ItemStack.isSameItemSameComponents(there, left)) {
				int n = Math.min(left.getCount(), there.getMaxStackSize() - there.getCount());
				if (n > 0) {
					there.grow(n);
					left.shrink(n);
				}
			}
		}
		for (int i = 0; i < items.size() && !left.isEmpty(); i++) {
			if (items.get(i).isEmpty()) {
				items.set(i, left.split(left.getMaxStackSize()));
			}
		}
		return left;
	}

	/** Whether at least one of these would still go into the backpack that a player wears. */
	static boolean takes(ServerPlayer player, ItemStack stack) {
		ItemStack pack = worn(player);
		PackTier tier = tier(pack);
		if (tier == null || !tier.catches() || !fits(stack)) {
			return false;
		}
		NonNullList<ItemStack> items = NonNullList.withSize(tier.slots, ItemStack.EMPTY);
		pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
		return insert(items, stack.copyWithCount(1)).isEmpty();
	}

	/** Puts equal things together, and then everything in the order of the game's own lists. */
	static void sort(SimpleContainer container) {
		NonNullList<ItemStack> packed = NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
		for (ItemStack stack : container.getItems()) {
			if (!stack.isEmpty()) {
				insert(packed, stack);
			}
		}
		List<ItemStack> sorted = new ArrayList<>(packed.stream().filter(s -> !s.isEmpty()).toList());
		sorted.sort(Comparator.<ItemStack>comparingInt(s -> BuiltInRegistries.ITEM.getId(s.getItem())).thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed()));
		for (int i = 0; i < container.getContainerSize(); i++) {
			container.getItems().set(i, i < sorted.size() ? sorted.get(i) : ItemStack.EMPTY);
		}
		container.setChanged();
	}

	// --- What its page asks for ---

	private static void act(ServerPlayer player, PackPayloads.Do ask) {
		if (!player.isAlive() || player.isSpectator()) {
			return;
		}
		if (ask.ask() == PackPayloads.Ask.OPEN) {
			open(player);
			return;
		}
		ItemStack pack = worn(player);
		if (!(player.containerMenu instanceof PackMenu menu) || tier(pack) == null) {
			return;
		}
		switch (ask.ask()) {
			case UPGRADE -> upgrade(player, pack, ask.about());
			case SEW -> sew(player, pack, DragonKind.of(ask.about()));
			case TURN -> turn(player, pack, DragonKind.of(ask.about()));
			case SORT -> menu.sort();
			case UNLOAD, REFILL -> FarLedger.ask(player, ask.ask() == PackPayloads.Ask.UNLOAD ? FarLedger.What.UNLOAD : FarLedger.What.REFILL, menu.load());
			case LEDGER -> FarLedger.ask(player, FarLedger.What.OPEN, null);
			case TAKE_OFF -> {
				player.closeContainer();
				wear(player, ItemStack.EMPTY);
				player.getInventory().placeItemBackInInventory(pack, Prediction.SERVER_ONLY);
				player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1f, 0.7f);
			}
			case OPEN -> {
			}
		}
	}

	public static void open(ServerPlayer player) {
		ItemStack pack = worn(player);
		PackTier tier = tier(pack);
		if (tier == null) {
			player.sendSystemMessage(Component.translatable("livingseasons.backpack.none"), true);
			return;
		}
		player.openMenu(new ExtendedMenuProvider<Integer>() {
			@Override
			public Integer getScreenOpeningData(ServerPlayer player) {
				return tier.ordinal();
			}

			@Override
			public Component getDisplayName() {
				return pack.getHoverName();
			}

			@Override
			public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
				return PackMenu.of(id, inventory, pack, tier);
			}
		});
		player.level().playSound(null, player.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.5f, 0.8f);
	}

	private static void upgrade(ServerPlayer player, ItemStack pack, int level) {
		PackTier tier = tier(pack), next = tier.next();
		PackWork work = PackWork.up(tier, Skills.data(player));
		if (next == null || next.level() != level || work == null || next == PackTier.ELDER && !pack.getOrDefault(SCALES, PackScales.NONE).whole()
			|| work.missing(player, PackWork.nearForge(player)) != null) {
			return;
		}
		// Closing gives back what is on the cursor. Then the new one takes over everything that is in the old one.
		player.closeContainer();
		work.pay(player);
		ItemStack better = pack.transmuteCopy(ITEMS.get(next), 1);
		wear(player, better);
		sparks(player, null, next.level());
		reached(player, better, next);
		if (next.scaled()) {
			Dragoncraft.xp(player, next == PackTier.ELDER ? 2000 : 250, true);
		}
		open(player);
	}

	private static void sew(ServerPlayer player, ItemStack pack, @Nullable DragonKind kind) {
		PackScales scales = pack.getOrDefault(SCALES, PackScales.NONE);
		if (kind == null || tier(pack) != PackTier.DRAGONSCALE || scales.has(kind)) {
			return;
		}
		PackWork work = PackWork.sew(scales, kind, Skills.data(player));
		if (work.missing(player, PackWork.nearForge(player)) != null) {
			return;
		}
		work.pay(player);
		pack.set(SCALES, scales.with(kind));
		show(player);
		sparks(player, kind, scales.size() + 1);
		Deeds.event(player, "backpack_scale", kind.getSerializedName(), 1);
		Deeds.max(player, "max/backpack_scales", scales.size() + 1);
		Dragoncraft.xp(player, 300, true);
	}

	private static void turn(ServerPlayer player, ItemStack pack, @Nullable DragonKind kind) {
		PackScales scales = pack.getOrDefault(SCALES, PackScales.NONE);
		if (kind != null && scales.has(kind)) {
			pack.set(SCALES, scales.turned(kind));
			show(player);
		}
	}

	/** Sparks and sounds for a piece of work, at the forge if there is one. */
	private static void sparks(ServerPlayer player, @Nullable DragonKind kind, int step) {
		BlockPos forge = PackWork.forge(player);
		double x = forge == null ? player.getX() : forge.getX() + 0.5, y = forge == null ? player.getY() + 1.2 : forge.getY() + 1.2, z = forge == null ? player.getZ() : forge.getZ() + 0.5;
		if (kind != null) {
			player.level().sendParticles(new DustParticleOptions(kind.color, 1.5f), x, y, z, 50, 0.3, 0.3, 0.3, 0);
		} else {
			player.level().sendParticles(step >= PackTier.DRAGONSCALE.level() ? ParticleTypes.END_ROD : ParticleTypes.CRIT, x, y, z, 12 * step, 0.35, 0.4, 0.35, 0.08);
		}
		player.level().playSound(null, player.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 1f, 0.8f);
		if (kind == null && step >= PackTier.DRAGONSCALE.level()) {
			player.level().playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.5f, 1.3f);
		}
	}
}
