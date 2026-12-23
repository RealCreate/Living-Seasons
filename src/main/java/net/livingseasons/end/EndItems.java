package net.livingseasons.end;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.livingseasons.LivingSeasons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Function;

/** What can be found, bought and made in the End. */
public final class EndItems {
	/** What the people of the End trade in. Grows in crystals. */
	public static final Item STAR_SHARD = register("star_shard", Described::new, new Item.Properties().rarity(Rarity.UNCOMMON));
	/** Lets whoever eats it fall softly for a while. */
	public static final Item LUMEN_FRUIT = register("lumen_fruit", Item::new, new Item.Properties().food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.7f).alwaysEdible().build(),
		Consumables.defaultFood().onConsume(new ApplyStatusEffectsConsumeEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400))).build()));
	/** Hardened resin of the oldest amberwoods. Rare on purpose: it is what holds dragon armor together. */
	public static final Item ENDER_AMBER = register("ender_amber", Described::new, new Item.Properties().rarity(Rarity.RARE));
	public static final Item VOID_CHARM = register("void_charm", VoidCharmItem::new, new Item.Properties().rarity(Rarity.RARE).durability(12).repairable(STAR_SHARD));
	public static final Item STAR_COMPASS = register("star_compass", StarCompassItem::new, new Item.Properties().rarity(Rarity.UNCOMMON).stacksTo(1));
	/** What the Crystal Colossus leaves behind. */
	public static final Item GALE_HEART = register("gale_heart", GaleHeartItem::new, new Item.Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant());

	private EndItems() {
	}

	static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	/** An item of another part of the mod that may not be there, such as food for dragons. */
	public static @Nullable Item byName(String name) {
		return BuiltInRegistries.ITEM.getOptional(LivingSeasons.id(name)).orElse(null);
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(output -> EndBlocks.WITH_ITEM.forEach(output::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> {
			output.accept(STAR_SHARD);
			output.accept(ENDER_AMBER);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(output -> output.accept(LUMEN_FRUIT));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(STAR_COMPASS);
			output.accept(VOID_CHARM);
			output.accept(GALE_HEART);
		});
	}

	/** An item that says in one line what it is for. */
	static class Described extends Item {
		Described(Properties properties) {
			super(properties);
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			lines.accept(Component.translatable(getDescriptionId() + ".tip").withStyle(ChatFormatting.GRAY));
		}
	}
}
