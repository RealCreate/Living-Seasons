package net.livingseasons.dragonarmor;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Trial;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Dragon armor: scales of the Ender Dragon, grafted onto the armor you have with a glue from the End. It keeps its runes and
 * gets abilities. Above them go the scales of the seven kinds of dragons that players raise, and those of the elder dragon.
 * Wings grow only from a chestplate with scales, and shards of scales go only on the wings. Dust of the seven kinds goes into
 * tools and weapons, see {@link DragonTools}.
 */
public final class DragonArmor {
	public static final DataComponentType<DragonGear> GEAR = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("dragon_gear"),
		DataComponentType.<DragonGear>builder().persistent(DragonGear.CODEC).networkSynchronized(DragonGear.STREAM_CODEC).build());
	public static final DataComponentType<DragonEssence> ESSENCE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("dragon_essence"),
		DataComponentType.<DragonEssence>builder().persistent(DragonEssence.CODEC).networkSynchronized(DragonEssence.STREAM_CODEC).build());
	public static final Item SCALE = item("dragon_scale", p -> new Item(p.rarity(Rarity.RARE).fireResistant()));
	public static final Item SHARD = item("dragon_shard", p -> new Item(p.rarity(Rarity.RARE).fireResistant()));
	public static final Item WINGS = item("dragon_wings", p -> new Item(p.rarity(Rarity.EPIC).stacksTo(1).fireResistant()));
	/** What the seven kinds of dragons that players raise give, whole, split and ground. */
	public static final Map<DragonKind, Item> SCALES = each("scale", Rarity.UNCOMMON);
	public static final Map<DragonKind, Item> SHARDS = each("shard", Rarity.UNCOMMON);
	public static final Map<DragonKind, Item> DUSTS = each("dust", Rarity.UNCOMMON);
	public static final Item ELDER_SCALE = item("elder_scale", p -> new Item(p.rarity(Rarity.EPIC).fireResistant()));
	/** What netherite armor that was won in a fight leaves at the rune mill. It pays for the steps of armor. */
	public static final Item BATTLE_SCRAP = item("battle_scrap", p -> new Item(p.rarity(Rarity.UNCOMMON).fireResistant()));
	public static final Item SCROLL = item("dragon_scroll", p -> new DragonScrollItem(p.rarity(Rarity.RARE).stacksTo(1)));
	public static final Block FORGE;

	private static final int REACH = 8;

	static {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id("dragon_forge"));
		FORGE = Registry.register(BuiltInRegistries.BLOCK, key, new DragonForgeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(5f, 1200f)
			.requiresCorrectToolForDrops().lightLevel(s -> 9).noOcclusion().sound(net.minecraft.world.level.block.sounds.BlockSoundSets.NETHERITE_BLOCK).setId(key)));
		item("dragon_forge", p -> new BlockItem(FORGE, p.rarity(Rarity.RARE).useBlockDescriptionPrefix()));
	}

	private DragonArmor() {
	}

	private static Item item(String name, Function<Item.Properties, Item> make) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, make.apply(new Item.Properties().setId(key)));
	}

	/** An item for each kind of dragon, such as ember_scale. */
	private static Map<DragonKind, Item> each(String what, Rarity rarity) {
		Map<DragonKind, Item> out = new EnumMap<>(DragonKind.class);
		for (DragonKind kind : DragonKind.values()) {
			out.put(kind, item(kind.getSerializedName() + "_" + what, p -> new Item(p.rarity(rarity).fireResistant())));
		}
		return Collections.unmodifiableMap(out);
	}

	/** What holds scales on armor: Ender Amber, which is found by exploring the End. */
	public static Item glue() {
		return BuiltInRegistries.ITEM.getOptional(LivingSeasons.id("ender_amber")).orElse(Items.DRAGON_BREATH);
	}

	public static void init() {
		DragonConfig.load();
		PayloadTypeRegistry.clientboundPlay().register(DragonPayloads.Open.TYPE, DragonPayloads.Open.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(DragonPayloads.Done.TYPE, DragonPayloads.Done.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(DragonPayloads.Graft.TYPE, DragonPayloads.Graft.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(DragonPayloads.Beat.TYPE, DragonPayloads.Beat.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(DragonPayloads.Graft.TYPE, (payload, context) -> graft(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(DragonPayloads.Beat.TYPE, (payload, context) -> DragonWings.beat(context.player(), payload.takeOff()));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> {
			output.accept(SCALE);
			output.accept(SHARD);
			for (Map<DragonKind, Item> items : List.of(SCALES, SHARDS, DUSTS)) {
				items.values().forEach(output::accept);
			}
			output.accept(ELDER_SCALE);
			output.accept(BATTLE_SCRAP);
			output.accept(WINGS);
			output.accept(SCROLL);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> output.accept(FORGE));
		Tempering.init();
		DragonPowers.init();
		DragonTools.init();
		DragonWings.init();
		DragonSpoils.init();
	}

	// --- The forge ---

	static DragonPayloads.Open prices(BlockPos forge) {
		DragonConfig c = DragonConfig.INSTANCE;
		return new DragonPayloads.Open(forge, c.scales, c.wings, c.shards, c.elements, c.elder, c.dust, c.fusionLevel, c.splitLevel, c.shardsPerScale, c.grindLevel, c.dustPerShard, c.stepCost, c.guardPerStep);
	}

	static void open(ServerPlayer player, BlockPos forge) {
		if (!Dragoncraft.knows(Skills.data(player)) && !player.isCreative()) {
			player.sendSystemMessage(Component.translatable("livingseasons.dragoncraft.unknown").withStyle(ChatFormatting.LIGHT_PURPLE), true);
			player.level().playSound(null, forge, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4f, 0.6f);
		} else if (ServerPlayNetworking.canSend(player, DragonPayloads.Open.TYPE)) {
			ServerPlayNetworking.send(player, prices(forge));
		}
	}

	/** Only plain things are taken: a renamed one may mean something to somebody. */
	public static Predicate<ItemStack> plain(Item item) {
		return s -> s.is(item) && s.getComponentsPatch().isEmpty();
	}

	/** What a kind of work uses up besides glue. */
	public static Item part(Work work, @Nullable DragonKind kind) {
		return switch (work) {
			case SCALES -> SCALE;
			case SPLIT -> kind == null ? SCALE : SCALES.get(kind);
			case WINGS -> WINGS;
			case SHARDS -> SHARD;
			case ELEMENT -> SCALES.get(kind);
			case ELDER -> ELDER_SCALE;
			case GRIND -> SHARDS.get(kind);
			case INFUSE, SCRAPE -> DUSTS.get(kind);
			case TEMPER -> BATTLE_SCRAP;
		};
	}

	/** How many other kinds are in this tool already if this one is new to it, or 0. */
	public static int others(ItemStack stack, @Nullable DragonKind kind) {
		DragonEssence essence = DragonEssence.of(stack);
		return kind == null || essence.has(kind) ? 0 : essence.size();
	}

	/** Does a piece of work if everything it takes is there. */
	private static void graft(ServerPlayer player, DragonPayloads.Graft ask) {
		BlockPos forge = ask.forge();
		Inventory inventory = player.getInventory();
		Work work = ask.work();
		DragonKind kind = ask.kind();
		if (!player.isAlive() || player.isSpectator() || player.distanceToSqr(forge.getX() + 0.5, forge.getY() + 0.5, forge.getZ() + 0.5) > REACH * REACH
			|| !player.level().getBlockState(forge).is(FORGE) || work.needsKind() && kind == null) {
			return;
		}
		if (work.isMill()) {
			mill(player, forge, work, kind, ask.level());
			return;
		}
		if (ask.slot() < 0 || ask.slot() >= inventory.getContainerSize()) {
			return;
		}
		ItemStack gear = inventory.getItem(ask.slot());
		if (work.next(gear, kind) == 0 || work.next(gear, kind) != ask.level() || !work.ready(gear, kind)) {
			return;
		}
		SkillData data = Skills.data(player);
		if (!player.isCreative()) {
			DragonConfig.Step step = prices(forge).step(work, ask.level(), work == Work.INFUSE ? others(gear, kind) : 0);
			DragonConfig.Step price = Dragoncraft.price(step, work, data);
			List<Tempering.Cost> more = work == Work.TEMPER ? Tempering.cost(ask.level(), DragonGear.slot(gear), DragonConfig.INSTANCE.stepCost) : List.of();
			if (more.stream().anyMatch(c -> count(inventory, plain(c.item())) < c.count())) {
				return;
			}
			Predicate<ItemStack> parts = plain(part(work, kind));
			Predicate<ItemStack> glue = plain(glue());
			if (!Dragoncraft.open(data, step) || count(inventory, parts) < price.parts() || count(inventory, glue) < price.glue() || player.experienceLevel < price.xp()) {
				return;
			}
			take(inventory, parts, price.parts());
			take(inventory, glue, price.glue());
			more.forEach(c -> take(inventory, plain(c.item()), c.count()));
			player.giveExperienceLevels(-price.xp());
		}
		apply(gear, work, kind);
		inventory.setChanged();
		player.inventoryMenu.broadcastChanges();
		DragonPowers.refresh(player);
		done(player, work);
		if (work == Work.SCRAPE) {
			player.level().playSound(null, forge, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.7f, 1.2f);
			return;
		}

		Dragoncraft.xp(player, worth(work, ask.level()), true);
		if (work == Work.SCALES) {
			Dragoncraft.event(player, Trial.Kind.GRAFT, String.valueOf(DragonGear.slot(gear)), 1);
		}
		Deeds.event(player, "dragoncraft", work == Work.ELDER && DragonGear.slot(gear) == null ? "elder_tool" : work.name().toLowerCase(Locale.ROOT), 1);
		DragonEssence essence = DragonEssence.of(gear);
		if (work == Work.ELEMENT) {
			Deeds.max(player, "max/dragon_kinds", essence.size());
		} else if (work == Work.TEMPER) {
			Tempering.count(player, ask.level());
		} else if (work == Work.INFUSE) {
			Deeds.max(player, "max/dragon_dust", ask.level());
			Deeds.max(player, "max/dragon_dusts", essence.size());
			if (essence.fusion() != null) {
				Deeds.event(player, "dragon_fusion", essence.fusion(), 1);
			}
		}
		show(player, forge, work, kind, ask.level());
	}

	private static void done(ServerPlayer player, Work work) {
		if (ServerPlayNetworking.canSend(player, DragonPayloads.Done.TYPE)) {
			ServerPlayNetworking.send(player, new DragonPayloads.Done(work));
		}
	}

	/** Splits scales or grinds shards, as many as were asked for and are there. */
	private static void mill(ServerPlayer player, BlockPos forge, Work work, @Nullable DragonKind kind, int times) {
		Inventory inventory = player.getInventory();
		Predicate<ItemStack> parts = plain(part(work, kind));
		times = Math.min(Math.clamp(times, 0, 64), player.isCreative() ? 64 : count(inventory, parts));
		if (times == 0 || !player.isCreative() && !Dragoncraft.open(Skills.data(player), prices(forge).step(work, 1, 0))) {
			return;
		}
		if (!player.isCreative()) {
			take(inventory, parts, times);
		}
		Item made = work == Work.GRIND ? DUSTS.get(kind) : kind == null ? SHARD : SHARDS.get(kind);
		for (int left = times * (work == Work.GRIND ? DragonConfig.INSTANCE.dustPerShard : DragonConfig.INSTANCE.shardsPerScale); left > 0; left -= 64) {
			inventory.placeItemBackInInventory(new ItemStack(made, Math.min(64, left)), Prediction.SERVER_ONLY);
		}
		player.inventoryMenu.broadcastChanges();
		Dragoncraft.xp(player, worth(work, 1) * times, true);
		Deeds.event(player, "dragoncraft", work.name().toLowerCase(Locale.ROOT), times);
		show(player, forge, work, kind, 1);
		done(player, work);
	}

	/** Does the work on a piece of gear, without asking for anything. */
	public static void apply(ItemStack stack, Work work, @Nullable DragonKind kind) {
		DragonGear gear = DragonGear.of(stack);
		DragonEssence essence = DragonEssence.of(stack);
		switch (work) {
			case SCALES -> stack.set(GEAR, new DragonGear(gear.scales() + 1, gear.wings(), gear.shards()));
			case WINGS -> {
				stack.set(GEAR, new DragonGear(gear.scales(), true, gear.shards()));
				stack.set(DataComponents.GLIDER, Unit.INSTANCE);
			}
			case SHARDS -> stack.set(GEAR, new DragonGear(gear.scales(), gear.wings(), gear.shards() + 1));
			case ELEMENT -> stack.set(ESSENCE, essence.with(kind, 1));
			case ELDER -> {
				stack.set(ESSENCE, new DragonEssence(essence.packed(), true));
				stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
				stack.setDamageValue(0);
			}
			case INFUSE -> stack.set(ESSENCE, essence.with(kind, essence.level(kind) + 1));
			case SCRAPE -> {
				DragonEssence left = essence.with(kind, 0);
				if (left.isEmpty()) {
					stack.remove(ESSENCE);
				} else {
					stack.set(ESSENCE, left);
				}
			}
			case TEMPER -> stack.set(Tempering.STEPS, Tempering.steps(stack) + 1);
			case SPLIT, GRIND -> {
			}
		}
	}

	/** Dragoncraft XP for a piece of work. */
	static int worth(Work work, int level) {
		return switch (work) {
			case SCALES -> level == 1 ? 50 : level == 2 ? 250 : 800;
			case WINGS -> 600;
			case SHARDS -> 300 * level;
			case SPLIT -> 10;
			case GRIND -> 3;
			case ELEMENT -> 200 + 100 * level;
			case ELDER -> 2000;
			case INFUSE -> level == 1 ? 150 : level == 2 ? 400 : 1000;
			case SCRAPE -> 0;
			case TEMPER -> 40 + 10 * Math.min(level, 50);
		};
	}

	private static void show(ServerPlayer player, BlockPos forge, Work work, @Nullable DragonKind kind, int step) {
		ServerLevel level = player.level();
		double x = forge.getX() + 0.5;
		double y = forge.getY() + 1.1;
		double z = forge.getZ() + 0.5;
		if (kind != null) {
			level.sendParticles(new DustParticleOptions(kind.color, 1.3f), x, y + 0.2, z, work.isMill() ? 12 : 40, 0.25, 0.25, 0.25, 0);
		}
		if (work.isMill()) {
			level.playSound(null, forge, work == Work.GRIND ? SoundEvents.GRINDSTONE_USE : SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, work == Work.GRIND ? 0.5f : 1f, work == Work.GRIND ? 1.4f : 0.7f);
			return;
		}
		level.playSound(null, forge, work == Work.INFUSE ? SoundEvents.ANVIL_USE : SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1f, 0.7f);
		if (work == Work.ELDER) {
			for (DragonKind each : DragonKind.values()) {
				level.sendParticles(new DustParticleOptions(each.color, 1.8f), x, y + 0.5, z, 30, 0.5, 0.6, 0.5, 0);
			}
			level.playSound(null, forge, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1f, 0.7f);
		} else if (work == Work.ELEMENT) {
			step = 1;
		} else if (work == Work.TEMPER) {
			boolean look = step % Tempering.LOOK == 0;
			step = look ? 3 : 1;
			if (look) {
				level.playSound(null, forge, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.6f, 1f);
			}
		}
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 40 + 20 * step, 0.2, 0.3, 0.2, 0.15);
		level.sendParticles(ParticleTypes.END_ROD, x, y, z, 6 * step, 0.2, 0.2, 0.2, 0.06);
		level.playSound(null, forge, work == Work.WINGS || work == Work.ELDER ? SoundEvents.ENDER_DRAGON_GROWL : SoundEvents.ENDER_DRAGON_FLAP, SoundSource.BLOCKS, 0.4f, 1.4f);
	}

	static int count(Inventory inventory, Predicate<ItemStack> what) {
		return net.livingseasons.carving.Runes.count(inventory, what);
	}

	private static void take(Inventory inventory, Predicate<ItemStack> what, int n) {
		for (int i = 0; i < inventory.getContainerSize() && n > 0; i++) {
			ItemStack s = inventory.getItem(i);
			if (what.test(s)) {
				int taken = Math.min(n, s.getCount());
				s.shrink(taken);
				n -= taken;
			}
		}
	}
}
