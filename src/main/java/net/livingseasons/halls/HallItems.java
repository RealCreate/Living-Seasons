package net.livingseasons.halls;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/** Maps to the halls, the seals of their keepers, and what each keeper is known for. */
public final class HallItems {
	private static final TagKey<Structure> HALLS = TagKey.create(Registries.STRUCTURE, LivingSeasons.id("halls")), LAST = TagKey.create(Registries.STRUCTURE, LivingSeasons.id("closed_halls"));
	/** How many squares of the grid of halls a map looks through in each direction. */
	private static final int SQUARES = 4;

	public static final Map<House, Item> SEALS = new EnumMap<>(House.class);
	public static final Item CHART = register("hall_chart", p -> new Chart(p, HALLS, "hall_map", true), new Item.Properties().rarity(Rarity.UNCOMMON).stacksTo(16));
	/** All four seals in one. It shows the way to the last place, and opens it. */
	public static final Item FOURFOLD_SEAL = register("fourfold_seal", p -> new Chart(p, LAST, "closed_map", false), new Item.Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant());
	public static final Item HOOK = register("vine_hook", Relics.Hook::new, relic());
	public static final Item HAMMER = register("forge_hammer", Relics.Hammer::new, relic().pickaxe(ToolMaterial.NETHERITE, 2, -2.8f));
	public static final Item LANTERN = register("seeing_lantern", Relics.Lantern::new, relic());
	public static final Item HORN = register("frost_horn", Relics.Horn::new, relic());
	public static final Item KEY = register("waymakers_key", Relics.Key::new, relic());

	/** The signs of the houses, for banners. */
	private static final Map<House, Item> PATTERNS = new EnumMap<>(House.class);

	static {
		for (House house : House.values()) {
			TagKey<BannerPattern> tag = TagKey.create(Registries.BANNER_PATTERN, LivingSeasons.id("pattern_item/" + house.id));
			PATTERNS.put(house, register(house.id + "_banner_pattern", Item::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON).delayedComponent(DataComponents.PROVIDES_BANNER_PATTERNS, all -> all.lookupOrThrow(Registries.BANNER_PATTERN).getOrThrow(tag))));
		}
		for (House house : House.FOUR) {
			SEALS.put(house, register(house.id + "_seal", Told::new, new Item.Properties().rarity(Rarity.RARE).stacksTo(16).fireResistant()));
		}
	}

	private HallItems() {
	}

	private static Item.Properties relic() {
		return new Item.Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant();
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	/** What the keeper of a house always leaves the first time. */
	public static Item relic(House house) {
		return switch (house) {
			case THORN -> HOOK;
			case CINDER -> HAMMER;
			case HOLLOW -> LANTERN;
			case FROST -> HORN;
			case CLOSED -> KEY;
		};
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(CHART);
			for (House house : House.values()) {
				output.accept(relic(house));
			}
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> {
			SEALS.values().forEach(output::accept);
			output.accept(FOURFOLD_SEAL);
			PATTERNS.values().forEach(output::accept);
		});
		Item egg = register("hall_guard_spawn_egg", SpawnEggItem::new, new Item.Properties().spawns(HallGuard.TYPE));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(output -> output.accept(egg));
	}

	static void tip(Item item, Consumer<Component> lines) {
		lines.accept(Component.translatable(item.getDescriptionId() + ".tip").withStyle(ChatFormatting.GRAY));
	}

	private static final class Told extends Item {
		Told(Properties properties) {
			super(properties);
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			tip(this, lines);
		}
	}

	/** Becomes a map to the closest of some places when someone opens it. Looking for it only then keeps traders quick. */
	private static final class Chart extends Item {
		private final TagKey<Structure> places;
		private final String name;
		private final boolean once;

		Chart(Properties properties, TagKey<Structure> places, String name, boolean once) {
			super(properties);
			this.places = places;
			this.name = name;
			this.once = once;
		}

		@Override
		public InteractionResult use(Level level, Player who, InteractionHand hand) {
			if (!(who instanceof ServerPlayer player)) {
				return InteractionResult.SUCCESS;
			}
			ItemStack stack = player.getItemInHand(hand);
			ServerLevel overworld = player.level().getServer().overworld();
			BlockPos at = player.level() == overworld ? overworld.findNearestMapStructure(places, player.blockPosition(), SQUARES, once) : null;
			player.getCooldowns().addCooldown(stack, once ? 20 : 200);
			if (at == null) {
				player.sendOverlayMessage(Component.translatable("livingseasons.hall.no_map"));
				return InteractionResult.FAIL;
			}
			at = at.offset(8, 0, 8);
			ItemStack map = MapItem.create(overworld, at.getX(), at.getZ(), (byte) 2, true, true);
			MapItem.renderBiomePreviewMap(overworld, map);
			MapItemSavedData.addTargetDecoration(map, at, "+", MapDecorationTypes.RED_X);
			map.set(DataComponents.ITEM_NAME, Component.translatable("livingseasons." + name).withStyle(ChatFormatting.GOLD));
			if (once) {
				stack.consume(1, player);
			}
			level.playSound(null, player.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 1, 1);
			Deeds.add(player, name, 1);
			if (stack.isEmpty()) {
				return InteractionResult.SUCCESS.heldItemTransformedTo(map); // it takes the place of the last one
			}
			player.getInventory().placeItemBackInInventory(map, Prediction.SERVER_ONLY);
			return InteractionResult.SUCCESS;
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			tip(this, lines);
		}
	}
}
