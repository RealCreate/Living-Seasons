package net.livingseasons.carving;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleSmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The gem of the volcanoes. A few lie in the floor of every crater, under the lava. Set into a piece of gear at a smithing
 * table, it makes room for one more rune, once for each piece.
 */
public final class FireOpal {
	/** On gear that has one. */
	public static final DataComponentType<Unit> SET = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("fire_opal"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());
	public static final Block ORE = ore();
	public static final Item OPAL = opal();
	private static final RecipeSerializer<Setting> SETTING = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("set_fire_opal"),
		new RecipeSerializer<>(Setting.CODEC, Setting.STREAM_CODEC));

	private FireOpal() {
	}

	private static Block ore() {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id("fire_opal_ore"));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, new Block(BlockBehaviour.Properties.of().setId(key)
			.mapColor(MapColor.COLOR_BLACK).requiresCorrectToolForDrops().strength(12, 1200).lightLevel(s -> 9).sound(BlockSoundSets.GILDED_BLACKSTONE)));
		ResourceKey<Item> item = ResourceKey.create(Registries.ITEM, key.identifier());
		Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix().rarity(Rarity.RARE).fireResistant()));
		return block;
	}

	private static Item opal() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id("fire_opal"));
		// It is mined in lava, so it must not burn there.
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).rarity(Rarity.RARE).fireResistant()) {
			@Override
			public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
				lines.accept(Component.translatable("item.livingseasons.fire_opal.tip").withStyle(ChatFormatting.GRAY));
				lines.accept(Component.translatable("item.livingseasons.fire_opal.tip.how").withStyle(ChatFormatting.GRAY));
			}
		});
	}

	static void init() {
		if (FabricLoader.getInstance().isModLoaded("jei")) {
			// JEI sends the game's own kinds of recipes to the players, but not those of other mods.
			RecipeSynchronization.synchronizeRecipeSerializer(SETTING);
		}
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> output.accept(OPAL));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(output -> output.accept(ORE));
	}

	public static boolean isSet(ItemStack stack) {
		return stack.has(SET);
	}

	/** The same gear with an opal in it. */
	public static ItemStack set(ItemStack gear) {
		ItemStack out = gear.copyWithCount(1);
		out.set(SET, Unit.INSTANCE);
		return out;
	}

	/** Smithing without a template: gear and an opal give the same gear with the opal in it. */
	public static final class Setting extends SimpleSmithingRecipe {
		static final MapCodec<Setting> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			CommonInfo.MAP_CODEC.forGetter(r -> r.commonInfo),
			Ingredient.CODEC.fieldOf("base").forGetter(r -> r.base),
			Ingredient.CODEC.fieldOf("addition").forGetter(r -> r.addition)
		).apply(i, Setting::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Setting> STREAM_CODEC = StreamCodec.composite(
			CommonInfo.STREAM_CODEC, r -> r.commonInfo, Ingredient.CONTENTS_STREAM_CODEC, r -> r.base, Ingredient.CONTENTS_STREAM_CODEC, r -> r.addition, Setting::new);

		private final Ingredient base, addition;

		Setting(CommonInfo info, Ingredient base, Ingredient addition) {
			super(info);
			this.base = base;
			this.addition = addition;
		}

		/** Nothing if there is an opal in it already, so that none is wasted. */
		@Override
		public ItemStack assemble(SmithingRecipeInput input) {
			if (isSet(input.base()) || !Runes.carvable(input.base().copyWithCount(1)) || !RuneConfig.INSTANCE.runes) {
				return ItemStack.EMPTY;
			}
			return set(input.base());
		}

		@Override
		public Optional<Ingredient> templateIngredient() {
			return Optional.empty();
		}

		@Override
		public Ingredient baseIngredient() {
			return base;
		}

		@Override
		public Optional<Ingredient> additionIngredient() {
			return Optional.of(addition);
		}

		@Override
		public RecipeSerializer<Setting> getSerializer() {
			return SETTING;
		}

		@Override
		protected PlacementInfo createPlacementInfo() {
			return PlacementInfo.createFromOptionals(List.of(Optional.empty(), Optional.of(base), Optional.of(addition)));
		}

		@Override
		public List<RecipeDisplay> display() {
			return List.of(new SmithingRecipeDisplay(SlotDisplay.Empty.INSTANCE, base.display(), addition.display(), base.display(), new SlotDisplay.ItemSlotDisplay(Items.SMITHING_TABLE)));
		}
	}
}
