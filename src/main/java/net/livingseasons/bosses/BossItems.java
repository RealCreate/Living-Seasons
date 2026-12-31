package net.livingseasons.bosses;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleSmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * What the season bosses leave, what calls them, and the four season weapons. A boss leaves its material (more with every win)
 * and its heart. A heart makes a season weapon out of a netherite one, and more hearts make that weapon stronger, up to X.
 */
public final class BossItems {
	/** How many hearts went into a season weapon after the first. */
	public static final DataComponentType<Integer> HEARTS = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("season_hearts"),
		DataComponentType.<Integer>builder().persistent(Codec.intRange(0, 10000)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
	public static final int TOP = 10;
	private static final Map<BossKind, Item> MATERIALS = new EnumMap<>(BossKind.class), HEART = new EnumMap<>(BossKind.class), OFFERINGS = new EnumMap<>(BossKind.class), WEAPONS = new EnumMap<>(BossKind.class);
	private static final RecipeSerializer<Tempering> TEMPERING = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("season_tempering"),
		new RecipeSerializer<>(Tempering.CODEC, Tempering.STREAM_CODEC));

	static {
		String[] materials = {"living_thorn", "ember_slag", "hollow_wood", "eternal_ice"}, hearts = {"thornheart", "cinderheart", "hollowheart", "frostheart"},
			offerings = {"blossom_wreath", "ember_bowl", "harvest_sheaf", "frozen_candle"};
		for (BossKind kind : BossKind.values()) {
			int i = kind.ordinal();
			MATERIALS.put(kind, register(materials[i], Told::new, new Item.Properties().rarity(Rarity.UNCOMMON).fireResistant()));
			HEART.put(kind, register(hearts[i], Told::new, new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
			OFFERINGS.put(kind, register(offerings[i], Told::new, new Item.Properties().rarity(Rarity.UNCOMMON).stacksTo(16)));
		}
		WEAPONS.put(BossKind.THORN_STAG, register("thornlance", Item::new, weapon().spear(ToolMaterial.NETHERITE, 1.15f, 1.2f, 0.4f, 2.5f, 9, 5.5f, 5.1f, 8.75f, 4.6f)));
		WEAPONS.put(BossKind.CINDER_GIANT, register("cinder_axe", Item::new, weapon().axe(ToolMaterial.NETHERITE, 5, -3)));
		WEAPONS.put(BossKind.HOLLOW_REAPER, register("reaper_scythe", Item::new, weapon().sword(ToolMaterial.NETHERITE, 3, -2.4f)));
		WEAPONS.put(BossKind.FROST_MATRIARCH, register("frost_tusk", MaceItem::new, weapon().durability(2031).component(DataComponents.TOOL, MaceItem.createToolProperties()).repairable(Items.NETHERITE_INGOT)
			.attributes(MaceItem.createAttributes()).enchantable(15).component(DataComponents.WEAPON, new net.minecraft.world.item.component.Weapon(1))));
	}

	private BossItems() {
	}

	private static Item.Properties weapon() {
		return new Item.Properties().rarity(Rarity.EPIC).fireResistant();
	}

	static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	public static Item material(BossKind kind) {
		return MATERIALS.get(kind);
	}

	public static Item heart(BossKind kind) {
		return HEART.get(kind);
	}

	public static Item offering(BossKind kind) {
		return OFFERINGS.get(kind);
	}

	public static Item weapon(BossKind kind) {
		return WEAPONS.get(kind);
	}

	/** Which boss a season weapon comes from. */
	public static @Nullable BossKind weaponOf(ItemStack stack) {
		for (BossKind kind : BossKind.values()) {
			if (stack.is(WEAPONS.get(kind))) {
				return kind;
			}
		}
		return null;
	}

	static void init() {
		if (FabricLoader.getInstance().isModLoaded("jei")) {
			RecipeSynchronization.synchronizeRecipeSerializer(TEMPERING);
		}
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> {
			for (BossKind kind : BossKind.values()) {
				output.accept(offering(kind));
				output.accept(material(kind));
				output.accept(heart(kind));
			}
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> WEAPONS.values().forEach(output::accept));
	}

	// --- Season weapons ---

	/** I to X. Level n takes n - 1 hearts more than the one before it: 1, 3, 6, 10 and so on in all. */
	public static int level(int hearts) {
		int level = 1;
		while (level < TOP && hearts >= level) {
			hearts -= level++;
		}
		return level;
	}

	public static int level(ItemStack weapon) {
		return level(weapon.getOrDefault(HEARTS, 0));
	}

	/** Hearts that are in it for the next level, and how many that takes. */
	private static int[] towards(int hearts) {
		int level = 1;
		while (level < TOP && hearts >= level) {
			hearts -= level++;
		}
		return new int[]{hearts, level};
	}

	/** The weapon with one heart more in it, or nothing if it can't take any. */
	public static ItemStack temper(ItemStack weapon) {
		int hearts = weapon.getOrDefault(HEARTS, 0);
		if (weaponOf(weapon) == null || level(hearts) >= TOP) {
			return ItemStack.EMPTY;
		}
		ItemStack out = weapon.copyWithCount(1);
		out.set(HEARTS, hearts + 1);
		ItemAttributeModifiers plain = weapon.getItem().components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		out.set(DataComponents.ATTRIBUTE_MODIFIERS, plain.withModifierAdded(Attributes.ATTACK_DAMAGE,
			new AttributeModifier(LivingSeasons.id("season_weapon"), 1.5 * (level(hearts + 1) - 1), AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND));
		return out;
	}

	/** For the client's tooltip. */
	public static void tip(ItemStack stack, Consumer<Component> lines) {
		BossKind kind = weaponOf(stack);
		if (kind == null) {
			return;
		}
		int hearts = stack.getOrDefault(HEARTS, 0), level = level(hearts);
		lines.accept(Component.translatable("livingseasons.weapon." + kind.id, Component.translatable("enchantment.level." + level)).withColor(kind.color));
		lines.accept(Component.translatable("livingseasons.weapon." + kind.id + ".tip").withStyle(ChatFormatting.GRAY));
		if (level < TOP) {
			int[] t = towards(hearts);
			lines.accept(Component.translatable("livingseasons.weapon.next", t[0], t[1], new ItemStack(heart(kind)).getHoverName(), Component.translatable("enchantment.level." + (level + 1))).withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	/** An item that says in one line what it is for. */
	private static final class Told extends Item {
		Told(Properties properties) {
			super(properties);
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			lines.accept(Component.translatable(getDescriptionId() + ".tip").withStyle(ChatFormatting.GRAY));
		}
	}

	/** At a smithing table: a season weapon and a heart of its boss give the same weapon with that heart in it. */
	public static final class Tempering extends SimpleSmithingRecipe {
		static final MapCodec<Tempering> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			CommonInfo.MAP_CODEC.forGetter(r -> r.commonInfo),
			Ingredient.CODEC.fieldOf("base").forGetter(r -> r.base),
			Ingredient.CODEC.fieldOf("addition").forGetter(r -> r.addition)
		).apply(i, Tempering::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Tempering> STREAM_CODEC = StreamCodec.composite(
			CommonInfo.STREAM_CODEC, r -> r.commonInfo, Ingredient.CONTENTS_STREAM_CODEC, r -> r.base, Ingredient.CONTENTS_STREAM_CODEC, r -> r.addition, Tempering::new);

		private final Ingredient base, addition;

		Tempering(CommonInfo info, Ingredient base, Ingredient addition) {
			super(info);
			this.base = base;
			this.addition = addition;
		}

		@Override
		public ItemStack assemble(SmithingRecipeInput input) {
			return temper(input.base());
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
		public RecipeSerializer<Tempering> getSerializer() {
			return TEMPERING;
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
