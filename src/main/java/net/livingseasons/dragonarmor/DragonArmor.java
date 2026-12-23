package net.livingseasons.dragonarmor;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Trial;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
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

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Dragon armor: scales of the Ender Dragon, grafted onto the armor you have with a glue from the End. It keeps its runes and
 * gets abilities. Wings grow only from a chestplate with scales, and shards of scales go only on the wings.
 */
public final class DragonArmor {
	public static final DataComponentType<DragonGear> GEAR = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("dragon_gear"),
		DataComponentType.<DragonGear>builder().persistent(DragonGear.CODEC).networkSynchronized(DragonGear.STREAM_CODEC).build());
	public static final Item SCALE = item("dragon_scale", p -> new Item(p.rarity(Rarity.RARE).fireResistant()));
	public static final Item SHARD = item("dragon_shard", p -> new Item(p.rarity(Rarity.RARE).fireResistant()));
	public static final Item WINGS = item("dragon_wings", p -> new Item(p.rarity(Rarity.EPIC).stacksTo(1).fireResistant()));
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
			output.accept(WINGS);
			output.accept(SCROLL);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> output.accept(FORGE));
		DragonPowers.init();
		DragonWings.init();
		DragonSpoils.init();
	}

	// --- The forge ---

	static DragonPayloads.Open prices(BlockPos forge) {
		DragonConfig c = DragonConfig.INSTANCE;
		return new DragonPayloads.Open(forge, c.scales, c.wings, c.shards, c.splitLevel, c.shardsPerScale);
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
	public static Item part(Work work) {
		return switch (work) {
			case SCALES, SPLIT -> SCALE;
			case WINGS -> WINGS;
			case SHARDS -> SHARD;
		};
	}

	/** Does a piece of work if everything it takes is there. */
	private static void graft(ServerPlayer player, DragonPayloads.Graft ask) {
		BlockPos forge = ask.forge();
		Inventory inventory = player.getInventory();
		if (!player.isAlive() || player.isSpectator() || player.distanceToSqr(forge.getX() + 0.5, forge.getY() + 0.5, forge.getZ() + 0.5) > REACH * REACH
			|| !player.level().getBlockState(forge).is(FORGE)) {
			return;
		}
		Work work = ask.work();
		ItemStack armor = ItemStack.EMPTY;
		if (work != Work.SPLIT) {
			if (ask.slot() < 0 || ask.slot() >= inventory.getContainerSize()) {
				return;
			}
			armor = inventory.getItem(ask.slot());
			if (work.next(armor) == 0 || work.next(armor) != ask.level() || !work.ready(armor)) {
				return;
			}
		}
		SkillData data = Skills.data(player);
		DragonConfig.Step step = prices(forge).step(work, ask.level());
		if (!player.isCreative()) {
			DragonConfig.Step price = Dragoncraft.price(step, work, data);
			Predicate<ItemStack> parts = plain(part(work));
			Predicate<ItemStack> glue = plain(glue());
			if (!Dragoncraft.open(data, step) || count(inventory, parts) < price.parts() || count(inventory, glue) < price.glue() || player.experienceLevel < price.xp()) {
				return;
			}
			take(inventory, parts, price.parts());
			take(inventory, glue, price.glue());
			player.giveExperienceLevels(-price.xp());
		}
		if (work == Work.SPLIT) {
			ItemStack shards = new ItemStack(SHARD, DragonConfig.INSTANCE.shardsPerScale);
			player.getInventory().placeItemBackInInventory(shards, Prediction.SERVER_ONLY);
		} else {
			apply(armor, work);
		}
		inventory.setChanged();
		player.inventoryMenu.broadcastChanges();
		DragonPowers.refresh(player);

		Dragoncraft.xp(player, worth(work, ask.level()), true);
		if (work == Work.SCALES) {
			Dragoncraft.event(player, Trial.Kind.GRAFT, String.valueOf(DragonGear.slot(armor)), 1);
		}
		Deeds.event(player, "dragoncraft", work.name().toLowerCase(java.util.Locale.ROOT), 1);
		show(player, forge, work, ask.level());
		if (ServerPlayNetworking.canSend(player, DragonPayloads.Done.TYPE)) {
			ServerPlayNetworking.send(player, new DragonPayloads.Done(work));
		}
	}

	/** Puts the next level of scales, the wings or the next level of shards on a piece of armor. */
	public static void apply(ItemStack armor, Work work) {
		DragonGear gear = DragonGear.of(armor);
		armor.set(GEAR, switch (work) {
			case SCALES -> new DragonGear(gear.scales() + 1, gear.wings(), gear.shards());
			case WINGS -> new DragonGear(gear.scales(), true, gear.shards());
			case SHARDS -> new DragonGear(gear.scales(), gear.wings(), gear.shards() + 1);
			case SPLIT -> gear;
		});
		if (work == Work.WINGS) {
			armor.set(DataComponents.GLIDER, Unit.INSTANCE);
		}
	}

	/** Dragoncraft XP for a piece of work. */
	static int worth(Work work, int level) {
		return switch (work) {
			case SCALES -> level == 1 ? 50 : level == 2 ? 250 : 800;
			case WINGS -> 600;
			case SHARDS -> 300 * level;
			case SPLIT -> 10;
		};
	}

	private static void show(ServerPlayer player, BlockPos forge, Work work, int step) {
		ServerLevel level = player.level();
		double x = forge.getX() + 0.5;
		double y = forge.getY() + 1.1;
		double z = forge.getZ() + 0.5;
		level.playSound(null, forge, work == Work.SPLIT ? SoundEvents.AMETHYST_BLOCK_RESONATE : SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1f, 0.7f);
		if (work != Work.SPLIT) {
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 40 + 20 * step, 0.2, 0.3, 0.2, 0.15);
			level.sendParticles(ParticleTypes.END_ROD, x, y, z, 6 * step, 0.2, 0.2, 0.2, 0.06);
			level.playSound(null, forge, work == Work.WINGS ? SoundEvents.ENDER_DRAGON_GROWL : SoundEvents.ENDER_DRAGON_FLAP, SoundSource.BLOCKS, 0.4f, 1.4f);
		}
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
