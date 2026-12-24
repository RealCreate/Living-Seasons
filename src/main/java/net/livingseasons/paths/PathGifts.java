package net.livingseasons.paths;

import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What a path gives. The same player and level always get the same gift, so the book can show it before it is earned. */
public final class PathGifts {
	private record Some(Item item, int count) {
	}

	private PathGifts() {
	}

	private static List<Some> goods(Path path) {
		return switch (path) {
			case FIGHTER -> List.of(new Some(Items.GOLDEN_APPLE, 1), new Some(Items.ARROW, 24), new Some(Items.SPECTRAL_ARROW, 10),
				new Some(Items.GOLDEN_CARROT, 6), new Some(Items.IRON_INGOT, 6), new Some(Items.EXPERIENCE_BOTTLE, 5));
			case EXPLORER -> List.of(new Some(Items.FIREWORK_ROCKET, 10), new Some(Items.ENDER_PEARL, 3), new Some(Items.COOKED_BEEF, 10),
				new Some(Items.TORCH, 24), new Some(Items.GLOW_BERRIES, 12), new Some(Items.EXPERIENCE_BOTTLE, 5));
			case SETTLER -> List.of(new Some(Items.BONE_MEAL, 20), new Some(Items.LANTERN, 6), new Some(Items.BRICKS, 24),
				new Some(Items.GLASS, 24), new Some(Items.HONEYCOMB, 6), new Some(Items.HAY_BLOCK, 6));
			case RIDER -> List.of(new Some(Items.GOLDEN_CARROT, 6), new Some(Items.GOLDEN_APPLE, 1), new Some(Items.LEAD, 2),
				new Some(Items.LEATHER, 8), new Some(Items.HAY_BLOCK, 6), new Some(Items.SALMON, 8));
			case TRADER -> List.of(new Some(Items.EMERALD, 6), new Some(Items.AMETHYST_SHARD, 8), new Some(Items.GOLD_INGOT, 6),
				new Some(Items.LAPIS_LAZULI, 12), new Some(Items.BLAZE_POWDER, 4), new Some(Items.NETHER_WART, 12));
		};
	}

	private static List<ResourceKey<Enchantment>> runes(Path path) {
		return switch (path) {
			case FIGHTER -> List.of(Enchantments.SHARPNESS, Enchantments.PROTECTION, Enchantments.POWER, Enchantments.SMITE, Enchantments.SWEEPING_EDGE, Enchantments.THORNS);
			case EXPLORER -> List.of(Enchantments.FEATHER_FALLING, Enchantments.DEPTH_STRIDER, Enchantments.RESPIRATION, Enchantments.SOUL_SPEED, Enchantments.SWIFT_SNEAK);
			case SETTLER -> List.of(Enchantments.EFFICIENCY, Enchantments.FORTUNE, Enchantments.UNBREAKING, Enchantments.SILK_TOUCH, Enchantments.LURE);
			case RIDER -> List.of(Enchantments.PROTECTION, Enchantments.LOYALTY, Enchantments.POWER, Enchantments.LUNGE, Enchantments.FIRE_PROTECTION);
			case TRADER -> List.of(Enchantments.MENDING, Enchantments.LOOTING, Enchantments.LUCK_OF_THE_SEA, Enchantments.UNBREAKING);
		};
	}

	public static boolean isBig(int level) {
		return level % Path.TITLE_LEVELS == 0;
	}

	/** The gift for getting to a level. */
	public static List<ItemStack> of(Path path, int level, UUID player, HolderLookup.Provider registries) {
		RandomSource random = RandomSource.create(player.hashCode() * 31L + path.ordinal() * 7919L + level * 341873128712L);
		List<ItemStack> out = new ArrayList<>();
		List<Some> goods = goods(path);
		float much = 1 + Math.min(level, 100) / 50f;
		int first = random.nextInt(goods.size());
		out.add(stack(goods.get(first), much));
		if (!isBig(level)) {
			return out;
		}
		out.add(stack(goods.get((first + 1 + random.nextInt(goods.size() - 1)) % goods.size()), much));
		out.add(new ItemStack(Items.DIAMOND, Math.min(10, 2 + level / 20)));
		if (level % 50 == 0) {
			out.add(new ItemStack(Items.NETHERITE_SCRAP, 2));
		}
		if (RuneConfig.INSTANCE.runes) {
			List<ResourceKey<Enchantment>> runes = runes(path);
			Holder<Enchantment> rune = registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(runes.get(random.nextInt(runes.size())));
			boolean greater = level >= 30;
			out.add(Carving.stack(rune, greater, greater ? 1 + level / 100 : 2));
		} else {
			out.add(new ItemStack(Items.EXPERIENCE_BOTTLE, 16));
		}
		return out;
	}

	private static ItemStack stack(Some some, float much) {
		return new ItemStack(some.item, Math.min(64, Math.round(some.count * much)));
	}
}
