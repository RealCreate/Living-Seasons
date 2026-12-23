package net.livingseasons.villagers;

import net.livingseasons.season.Season;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What each job has for friends of the village in every season. */
public final class SeasonGoods {
	/** No trade of the game has this price multiplier. It is saved with the offer, and tells ours apart. */
	private static final float MARK = 0.0517f;

	/**
	 * Spring, summer, fall, winter. "bread x 8 @ 2" sells 8 bread for 2 emeralds, "carrot x 8 > 2" pays 2 emeralds for 8 carrots:
	 * what is scarce in a season is worth more in it.
	 */
	private static final Map<String, String[]> GOODS = Map.ofEntries(
		Map.entry("armorer", new String[]{"iron_chain x 8 @ 3", "shield @ 4", "coal x 10 > 1", "campfire x 2 @ 2; coal x 8 > 1"}),
		Map.entry("butcher", new String[]{"cooked_rabbit x 10 @ 3", "cooked_chicken x 12 @ 3", "cooked_porkchop x 10 @ 3", "stew @ 2; cooked_mutton x 10 @ 3"}),
		Map.entry("cartographer", new String[]{"lead x 2 @ 2", "spyglass @ 5", "compass @ 3", "lantern x 4 @ 2"}),
		Map.entry("cleric", new String[]{"honey_bottle x 4 @ 3", "glow_berries x 12 @ 2", "glowstone x 6 @ 4", "honey_bottle x 6 @ 3"}),
		Map.entry("farmer", new String[]{"sweet_berries x 16 @ 2; bone_meal x 24 @ 2", "melon_slice x 32 @ 2; pie @ 3", "pumpkin_pie x 8 @ 3; golden_carrot x 8 @ 4", "stew @ 2; carrot x 12 > 2"}),
		Map.entry("fisherman", new String[]{"cooked_salmon x 12 @ 3", "nautilus_shell @ 6", "cooked_cod x 16 @ 3", "packed_ice x 16 @ 2; salmon x 6 > 2"}),
		Map.entry("fletcher", new String[]{"feather x 16 @ 2", "arrow x 48 @ 2", "spectral_arrow x 16 @ 4", "spectral_arrow x 16 @ 3"}),
		Map.entry("leatherworker", new String[]{"saddle @ 5", "leather_horse_armor @ 4", "leather x 16 @ 4", "leather_chestplate @ 4; leather_boots @ 2"}),
		Map.entry("librarian", new String[]{"book x 6 @ 3", "bookshelf x 2 @ 6", "candle x 8 @ 3", "lantern x 6 @ 3; candle x 8 @ 3"}),
		Map.entry("mason", new String[]{"clay x 16 @ 3", "smooth_sandstone x 32 @ 3", "mud_bricks x 32 @ 3", "blue_ice x 8 @ 3; bricks x 16 @ 3"}),
		Map.entry("shepherd", new String[]{"pink_petals x 16 @ 2", "white_wool x 16 @ 3", "orange_wool x 16 @ 3", "red_bed @ 2; white_wool x 8 > 2"}),
		Map.entry("toolsmith", new String[]{"iron_hoe @ 3", "bucket x 2 @ 3", "iron_axe @ 4", "iron_shovel @ 3; coal x 8 > 1"}),
		Map.entry("weaponsmith", new String[]{"iron_spear @ 4", "iron_sword @ 4", "iron_axe @ 4", "coal x 8 > 1; iron_sword @ 3"}));

	private SeasonGoods() {
	}

	public static boolean isSeasonal(MerchantOffer offer) {
		return offer.getPriceMultiplier() == MARK;
	}

	public static Iterable<String> jobs() {
		return GOODS.keySet();
	}

	/** How many goods the list has for a season. */
	public static int lines(String job, Season season) {
		return GOODS.get(job)[season.ordinal()].split("; ").length;
	}

	public static List<MerchantOffer> of(String job, Season season) {
		List<MerchantOffer> out = new ArrayList<>();
		String[] year = GOODS.get(job);
		if (year == null) {
			return out;
		}
		for (String line : year[season.ordinal()].split("; ")) {
			MerchantOffer offer = offer(line, 6, MARK);
			if (offer != null) {
				out.add(offer);
			}
		}
		return out;
	}

	/** A trade from a line of a list, see {@link #GOODS}, or null if the game has no such item. */
	public static @Nullable MerchantOffer offer(String line, int uses, float mark) {
		boolean buys = line.contains(" > ");
		String[] sides = line.split(buys ? " > " : " @ ");
		String[] what = sides[0].split(" x ");
		int n = what.length > 1 ? Integer.parseInt(what[1]) : 1;
		int emeralds = Integer.parseInt(sides[1]);
		ItemStack goods = stack(what[0], n);
		if (goods.isEmpty()) {
			return null;
		}
		return buys ? new MerchantOffer(new ItemCost(goods.getItem(), n), new ItemStack(Items.EMERALD, emeralds), uses + 2, 4, mark)
			: new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), goods, uses, 4, mark);
	}

	private static ItemStack stack(String name, int n) {
		return switch (name) {
			case "stew" -> meal(new ItemStack(Items.RABBIT_STEW), "hearty_stew", 14, new MobEffectInstance(MobEffects.ABSORPTION, 20 * 120, 1), new MobEffectInstance(MobEffects.REGENERATION, 20 * 10, 0));
			case "pie" -> meal(new ItemStack(Items.PUMPKIN_PIE, 4), "berry_pie", 9, new MobEffectInstance(MobEffects.SPEED, 20 * 90, 0));
			default -> new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(name)).orElse(Items.AIR), n);
		};
	}

	/** A dish of the season: hot ones warm you up like others of their kind, and it does you some good on top. */
	private static ItemStack meal(ItemStack stack, String name, int nutrition, MobEffectInstance... effects) {
		stack.set(DataComponents.ITEM_NAME, Component.translatable("item.livingseasons." + name));
		stack.set(DataComponents.FOOD, new FoodProperties.Builder().nutrition(nutrition).saturationModifier(0.8f).alwaysEdible().build());
		stack.set(DataComponents.CONSUMABLE, Consumables.defaultFood().onConsume(new ApplyStatusEffectsConsumeEffect(List.of(effects))).build());
		return stack;
	}
}
