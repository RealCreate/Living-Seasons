package net.livingseasons.carving;

import net.livingseasons.bosses.BossItems;
import net.livingseasons.bosses.BossKind;
import net.livingseasons.bosses.BossPowers;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.Repairable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** The rules of carving, the same on the server and in the rune table's book. */
public final class Runes {
	public static final int HIGHEST = 20;
	/** Legendary runes go up to III, for prices that follow after those of all other runes. */
	public static final int LEGENDARY_STEPS = 3;

	/** How far an enchantment can go, where that is not as far as in Minecraft. */
	private static final Map<String, Integer> TOPS = Map.ofEntries(
		Map.entry("sharpness", 20), Map.entry("smite", 20), Map.entry("bane_of_arthropods", 20), Map.entry("power", 20),
		Map.entry("impaling", 20), Map.entry("density", 20),
		// More of the number would break the game, so these get something else from step V or VI on: see data/minecraft/enchantment.
		Map.entry("protection", 10), Map.entry("efficiency", 10),
		Map.entry("unbreaking", 10), Map.entry("sweeping_edge", 10), Map.entry("respiration", 10),
		Map.entry("fortune", 5), Map.entry("looting", 5), Map.entry("luck_of_the_sea", 5), Map.entry("thorns", 5), Map.entry("fire_aspect", 5),
		Map.entry("piercing", 5), Map.entry("loyalty", 5));

	/** Runes of the mace, which are found only in trial chambers. */
	private static final Set<String> CHAMBER = Set.of("wind_burst", "density", "breach");
	/** Enchantments that rule each other out in Minecraft, but not here. */
	private static final List<Set<String>> TOGETHER = List.of(
		Set.of("protection", "fire_protection", "blast_protection", "projectile_protection"),
		Set.of("sharpness", "smite", "bane_of_arthropods"));

	private Runes() {
	}

	/** Whether this rune is found only in trial chambers. Dust can stand in for it, but not for the first one on a piece of gear. */
	public static boolean fromChambers(Holder<Enchantment> enchantment) {
		return isOneOf(enchantment, CHAMBER);
	}

	public static int top(Holder<Enchantment> enchantment) {
		return enchantment.unwrapKey().filter(k -> k.identifier().getNamespace().equals("minecraft")).map(k -> TOPS.get(k.identifier().getPath()))
			.orElse(Math.min(HIGHEST, enchantment.value().getMaxLevel()));
	}

	/**
	 * The step whose price and level count for a level of an enchantment. One that ends early climbs in bigger steps:
	 * Mending has only one level, which is worth as much as Sharpness V.
	 */
	public static int step(Holder<Enchantment> enchantment, int level) {
		if (isLegendary(enchantment)) {
			return HIGHEST + Math.clamp(level, 1, LEGENDARY_STEPS);
		}
		int top = top(enchantment);
		return Math.min(HIGHEST, top >= 5 ? level : (level * 5 + top - 1) / top);
	}

	/** The runes of the season bosses: new powers instead of higher numbers. A piece of gear holds one, in a place of its own. */
	public static boolean isLegendary(Holder<Enchantment> enchantment) {
		return BossPowers.bossOf(enchantment) != null;
	}

	/** Whether an item has room for a rune that is not on it yet. */
	public static boolean hasRoom(Holder<Enchantment> rune, ItemStack stack, SkillData data) {
		if (isLegendary(rune)) {
			return EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet().stream().noneMatch(Runes::isLegendary);
		}
		return used(stack) < slots(stack, data);
	}

	public static boolean isCurse(Holder<Enchantment> enchantment) {
		return enchantment.is(EnchantmentTags.CURSE);
	}

	/** Whether a rune of this can go on this item at all. */
	public static boolean fits(Holder<Enchantment> enchantment, ItemStack stack) {
		return !isCurse(enchantment) && enchantment.value().canEnchant(stack);
	}

	/**
	 * Whether two enchantments can't be on the same item. As in Minecraft, except that the kinds of protection go together,
	 * and so do Sharpness, Smite and Bane of Arthropods. Each takes a slot. The game never lets protection of all kinds
	 * together keep off more than 80% of a hit.
	 */
	public static boolean rivals(Holder<Enchantment> a, Holder<Enchantment> b) {
		return !a.equals(b) && !Enchantment.areCompatible(a, b) && TOGETHER.stream().noneMatch(group -> isOneOf(a, group) && isOneOf(b, group));
	}

	private static boolean isOneOf(Holder<Enchantment> enchantment, Set<String> names) {
		return enchantment.unwrapKey().filter(k -> k.identifier().getNamespace().equals("minecraft") && names.contains(k.identifier().getPath())).isPresent();
	}

	/** Whether nothing that is on the item already rules this one out. */
	public static boolean compatible(Holder<Enchantment> enchantment, ItemEnchantments on) {
		for (Holder<Enchantment> other : on.keySet()) {
			if (rivals(enchantment, other)) {
				return false;
			}
		}
		return true;
	}

	/** Gear: anything that wears out. */
	public static boolean carvable(ItemStack stack) {
		return stack.getCount() == 1 && stack.has(DataComponents.MAX_DAMAGE);
	}

	/** Every enchantment that can be carved into an item, the ones that go furthest first. */
	public static List<Holder<Enchantment>> choices(HolderLookup.Provider registries, ItemStack stack) {
		List<Holder<Enchantment>> out = new ArrayList<>();
		registries.lookupOrThrow(Registries.ENCHANTMENT).listElements().filter(e -> fits(e, stack)).forEach(out::add);
		out.sort(Comparator.<Holder<Enchantment>>comparingInt(e -> -top(e)).thenComparingInt(e -> -e.value().getWeight()).thenComparing(e -> e.unwrapKey().map(k -> k.identifier().toString()).orElse("")));
		return out;
	}

	/** Enchantments on an item that take up a slot. Curses and legendary runes do not. */
	public static int used(ItemStack stack) {
		int n = 0;
		for (Holder<Enchantment> e : EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet()) {
			n += isCurse(e) || isLegendary(e) ? 0 : 1;
		}
		return n;
	}

	/** How many different runes an item can hold: the better its material, the more. Told by what repairs it, so it works for other mods too. */
	public static int slots(ItemStack stack, SkillData data) {
		int extra = (data.has(Perk.DEEP_CARVER) ? 1 : 0) + (FireOpal.isSet(stack) ? 1 : 0);
		Repairable repairable = stack.get(DataComponents.REPAIRABLE);
		if (repairable == null || repairable.items().size() == 0) {
			return 5 + extra;
		}
		return extra + (mendedWith(repairable, Items.NETHERITE_INGOT) ? 7
			: mendedWith(repairable, Items.DIAMOND) ? 5
			: mendedWith(repairable, Items.GOLD_INGOT) ? 4
			: mendedWith(repairable, Items.IRON_INGOT) || mendedWith(repairable, Items.COPPER_INGOT) ? 3
			: mendedWith(repairable, Items.LEATHER) || mendedWith(repairable, Items.OAK_PLANKS) || mendedWith(repairable, Items.COBBLESTONE) ? 2 : 5);
	}

	private static boolean mendedWith(Repairable repairable, Item item) {
		return repairable.isValidRepairItem(new ItemStack(item));
	}

	/** Whether the player's Enchanting is far enough for a step. What was reached once stays, also in a prestige. */
	public static boolean unlocked(SkillData data, RuneConfig.Step step) {
		if (!SkillsConfig.INSTANCE.skills) {
			return true;
		}
		return data.prestige(Skill.ENCHANTING) >= Math.min(step.prestige(), SkillsConfig.INSTANCE.maxPrestige) && data.bestLevel(Skill.ENCHANTING) >= step.level();
	}

	/** More dust than anyone can carry. */
	private static final int NO_DUST = 100000;

	/** What a step costs this player. */
	public record Price(int runes, int dust, int xp, Item material, int amount) {
	}

	/** Runes that are there are used first, and dust stands in for the rest. */
	public static Price price(Holder<Enchantment> rune, RuneConfig.Step step, int dustPerRune, SkillData data, int runesOwned) {
		int runes = Math.min(step.runes(), runesOwned);
		int perRune = Math.max(1, data.has(Perk.FINE_GRINDER) ? dustPerRune - 1 : dustPerRune);
		int xp = step.xp() == 0 ? 0 : Math.max(1, Math.round(step.xp() * (1f - Math.min(0.9f, SkillsConfig.INSTANCE.carvingSavingAtMax * data.power(Skill.ENCHANTING)))));
		int amount = data.has(Perk.THRIFTY_CARVER) ? (step.amount() * 2 + 2) / 3 : step.amount();
		BossKind boss = BossPowers.bossOf(rune);
		if (boss != null) {
			// Nothing stands in for a legendary rune, and nothing makes it cheaper but the experience.
			return new Price(runes, (step.runes() - runes) * NO_DUST, xp, step.item() == Items.AIR ? BossItems.material(boss) : BossItems.heart(boss), step.amount());
		}
		return new Price(runes, (step.runes() - runes) * perRune, xp, step.item(), amount);
	}

	/**
	 * What several steps cost together.
	 *
	 * @param runes     how many runes the steps ask for, and how many of them dust has to stand in for
	 * @param greater   the same for greater runes
	 * @param materials in the order in which the steps ask for them
	 */
	public record Bill(Part runes, Part greater, int xp, Map<Item, Integer> materials) {
		public record Part(int wanted, int used, int dust) {
			private Part plus(int wanted, int used, int dust) {
				return new Part(this.wanted + wanted, this.used + used, this.dust + dust);
			}
		}
	}

	/** The price of the steps that take a rune from one level to a higher one. */
	public static Bill bill(List<RuneConfig.Step> steps, int dustPerRune, SkillData data, Holder<Enchantment> rune, int from, int to, int runesOwned, int greaterOwned) {
		Bill.Part runes = new Bill.Part(0, 0, 0);
		Bill.Part greater = new Bill.Part(0, 0, 0);
		int xp = 0;
		Map<Item, Integer> materials = new LinkedHashMap<>();
		for (int level = from + 1; level <= to; level++) {
			RuneConfig.Step step = steps.get(step(rune, level) - 1);
			Price price = price(rune, step, dustPerRune, data, step.greater() ? greaterOwned - greater.used : runesOwned - runes.used);
			if (step.greater()) {
				greater = greater.plus(step.runes(), price.runes(), price.dust());
			} else {
				runes = runes.plus(step.runes(), price.runes(), price.dust());
			}
			xp += price.xp();
			if (price.amount() > 0) {
				materials.merge(price.material(), price.amount(), Integer::sum);
			}
		}
		return new Bill(runes, greater, xp, materials);
	}

	/** Plain material only: a renamed or otherwise special item is not taken. */
	public static Predicate<ItemStack> material(Item item) {
		return s -> s.is(item) && s.getComponentsPatch().isEmpty();
	}

	public static int count(Inventory inventory, Predicate<ItemStack> what) {
		int n = 0;
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack s = inventory.getItem(i);
			n += what.test(s) ? s.getCount() : 0;
		}
		return n;
	}
}
