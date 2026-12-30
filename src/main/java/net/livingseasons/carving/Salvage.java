package net.livingseasons.carving;

import net.livingseasons.LivingSeasons;
import net.livingseasons.danger.Fights;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.DragonConfig;
import net.livingseasons.dragonarmor.DragonEssence;
import net.livingseasons.dragonarmor.DragonGear;
import net.livingseasons.dragonarmor.Tempering;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.Repairable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

/**
 * What a piece of armor is worth at the rune mill, the same on the server and in the mill's book. Nothing here is up to
 * luck: a grind gives back its share of what the piece was made of and of the runes that carving it takes, times how much of
 * its durability is left. No grind gives more than went in, or armor could be milled and made again for a profit.
 */
public final class Salvage {
	/**
	 * The enchantments that a piece already had when a mob in a farm dropped it or a trader sold it. They give no runes, as mobs
	 * in farms and librarians never do.
	 * Whatever a player carves on top of them counts as usual.
	 */
	public static final DataComponentType<ItemEnchantments> FARMED = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("farmed_enchantments"),
		DataComponentType.<ItemEnchantments>builder().persistent(ItemEnchantments.CODEC).networkSynchronized(ItemEnchantments.STREAM_CODEC).build());
	/** What armor is made of, the best first: some armor can be repaired with more than one thing. */
	private static final Item[] MATERIALS = {Items.DIAMOND, Items.GOLD_INGOT, Items.IRON_INGOT, Items.COPPER_INGOT, Items.LEATHER, Items.TURTLE_SCUTE};
	/** Netherite scrap in the one ingot that turns diamond armor into netherite. */
	private static final int SCRAP = 4;
	private static final double TINY = 1e-6;

	private Salvage() {
	}

	static void init() {
		// Components have to be registered before the first world loads.
	}

	/** The numbers of the server that the mill works with. */
	public record Rules(boolean runes, int dustPerRune, List<RuneConfig.Step> steps, List<RuneConfig.Grind> grinds, int[] scales, int[] shards, int[] elements, int elder, int shardsPerScale, float stepCost) {
		public static Rules current() {
			RuneConfig c = RuneConfig.INSTANCE;
			DragonConfig d = DragonConfig.INSTANCE;
			return new Rules(c.runes, c.dustPerRune, c.steps, c.mill, parts(d.scales), parts(d.shards), parts(d.elements), d.elder.parts(), d.shardsPerScale, d.stepCost);
		}

		private static int[] parts(DragonConfig.Step[] steps) {
			return Stream.of(steps).mapToInt(DragonConfig.Step::parts).toArray();
		}

		void write(RegistryFriendlyByteBuf buf) {
			buf.writeBoolean(runes);
			buf.writeVarInt(dustPerRune);
			buf.writeVarInt(steps.size());
			steps.forEach(s -> s.write(buf));
			buf.writeVarInt(grinds.size());
			grinds.forEach(g -> g.write(buf));
			buf.writeVarIntArray(scales);
			buf.writeVarIntArray(shards);
			buf.writeVarIntArray(elements);
			buf.writeVarInt(elder);
			buf.writeVarInt(shardsPerScale);
			buf.writeFloat(stepCost);
		}

		static Rules read(RegistryFriendlyByteBuf buf) {
			boolean runes = buf.readBoolean();
			int dust = buf.readVarInt();
			List<RuneConfig.Step> steps = new ArrayList<>();
			for (int left = buf.readVarInt(); left > 0; left--) {
				steps.add(RuneConfig.Step.read(buf));
			}
			List<RuneConfig.Grind> grinds = new ArrayList<>();
			for (int left = buf.readVarInt(); left > 0; left--) {
				grinds.add(RuneConfig.Grind.read(buf));
			}
			return new Rules(runes, dust, steps, grinds, buf.readVarIntArray(), buf.readVarIntArray(), buf.readVarIntArray(), buf.readVarInt(), buf.readVarInt(), buf.readFloat());
		}
	}

	/** Armor for players that wears out. */
	public static boolean fits(ItemStack stack) {
		return DragonGear.slot(stack) != null;
	}

	/** Armor that nobody did anything to: no runes, no name, no trim, nothing from a dragon. Only how worn it is may differ. */
	public static boolean plain(ItemStack stack) {
		if (!fits(stack)) {
			return false;
		}
		ItemStack mended = stack.copy();
		mended.setDamageValue(0);
		mended.set(DataComponents.REPAIR_COST, 0);
		return mended.getComponentsPatch().isEmpty();
	}

	/** How much of its durability a piece has left, from 0 to 1. */
	public static double condition(ItemStack stack) {
		return stack.isDamageableItem() ? Math.clamp((stack.getMaxDamage() - stack.getDamageValue()) / (double) stack.getMaxDamage(), 0, 1) : 1;
	}

	/** Remembers the enchantments of armor that a mob is about to drop, if it is a mob in a farm. */
	public static void mark(Mob mob, ItemStack stack) {
		if (!stack.isEmpty() && stack.isEnchanted() && fits(stack) && mob instanceof Enemy && Fights.rewardLevel(mob) < 0) {
			mark(stack);
		}
	}

	/** Remembers the enchantments that a piece of armor has now as ones that give no runes. */
	public static void mark(ItemStack stack) {
		if (stack.isEnchanted() && fits(stack)) {
			stack.set(FARMED, EnchantmentHelper.getEnchantmentsForCrafting(stack));
		}
	}

	/** Forgets what was scraped or ground off since, before a player carves a piece anew. */
	public static void settle(ItemStack gear) {
		ItemEnchantments farmed = gear.get(FARMED);
		if (farmed != null) {
			ItemEnchantments now = EnchantmentHelper.getEnchantmentsForCrafting(gear);
			keep(gear, farmed.keySet(), e -> Math.min(farmed.getLevel(e), now.getLevel(e)));
		}
	}

	/** Two pieces became one at an anvil: each rune is worth what it was on the piece it came from. */
	public static void join(ItemStack result, ItemStack one, ItemStack other) {
		ItemEnchantments farmed = one.getOrDefault(FARMED, ItemEnchantments.EMPTY);
		ItemEnchantments farmedToo = other.getOrDefault(FARMED, ItemEnchantments.EMPTY);
		if (farmed.isEmpty() && farmedToo.isEmpty()) {
			return;
		}
		ItemEnchantments a = EnchantmentHelper.getEnchantmentsForCrafting(one);
		ItemEnchantments b = EnchantmentHelper.getEnchantmentsForCrafting(other);
		keep(result, EnchantmentHelper.getEnchantmentsForCrafting(result).keySet(), e -> {
			int by = a.getLevel(e) - b.getLevel(e);
			return by > 0 ? farmed.getLevel(e) : by < 0 ? farmedToo.getLevel(e) : Math.min(farmed.getLevel(e), farmedToo.getLevel(e));
		});
	}

	private static void keep(ItemStack stack, Set<Holder<Enchantment>> runes, ToIntFunction<Holder<Enchantment>> level) {
		ItemEnchantments.Mutable left = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
		runes.forEach(e -> left.set(e, level.applyAsInt(e)));
		ItemEnchantments all = left.toImmutable();
		if (all.isEmpty()) {
			stack.remove(FARMED);
		} else {
			stack.set(FARMED, all);
		}
	}

	/** Everything that a grind makes of a piece, as stacks that can be larger than one slot holds. */
	public static List<ItemStack> of(ItemStack gear, Rules rules, RuneConfig.Grind grind) {
		List<ItemStack> out = new ArrayList<>();
		if (!fits(gear)) {
			return out;
		}
		double condition = condition(gear);
		materials(out, gear, condition * grind.materials() / 100);
		double share = condition * grind.runes() / 100;
		if (rules.runes) {
			runes(out, gear, rules, share);
		}
		dragons(out, gear, rules, share);
		Tempering.back(gear, rules.stepCost, condition * grind.materials() / 100, share).forEach(c -> add(out, c.item(), c.count()));
		if (FireOpal.isSet(gear)) {
			out.add(new ItemStack(FireOpal.OPAL));
		}
		return out;
	}

	private static void add(List<ItemStack> out, Item item, int n) {
		if (n > 0) {
			out.add(new ItemStack(item, n));
		}
	}

	private static int floor(double n) {
		return (int) Math.floor(n + TINY);
	}

	// --- What it is made of ---

	private static void materials(List<ItemStack> out, ItemStack gear, double share) {
		Repairable repairable = gear.get(DataComponents.REPAIRABLE);
		if (repairable == null || repairable.items().size() == 0) {
			return;
		}
		int units = switch (DragonGear.slot(gear)) {
			case HEAD -> 5;
			case CHEST -> 8;
			case LEGS -> 7;
			default -> 4;
		};
		if (repairable.isValidRepairItem(new ItemStack(Items.NETHERITE_INGOT))) {
			add(out, Items.NETHERITE_SCRAP, floor(SCRAP * share));
			add(out, Items.DIAMOND, floor(units * share));
			return;
		}
		Item material = Stream.of(MATERIALS).filter(m -> repairable.isValidRepairItem(new ItemStack(m))).findFirst().orElseGet(() -> repairable.items().get(0).value());
		Item nugget = material == Items.IRON_INGOT ? Items.IRON_NUGGET : material == Items.GOLD_INGOT ? Items.GOLD_NUGGET : material == Items.COPPER_INGOT ? Items.COPPER_NUGGET : null;
		// Chainmail is as thin as it looks.
		double worth = units * share * (BuiltInRegistries.ITEM.getKey(gear.getItem()).getPath().startsWith("chainmail_") ? 0.5 : 1);
		if (nugget == null) {
			add(out, material, floor(worth));
		} else {
			int nuggets = floor(worth * 9);
			add(out, material, nuggets / 9);
			add(out, nugget, nuggets % 9);
		}
	}

	// --- What was carved into it ---

	/** Whether it holds a rune of a season boss, which the mill cannot save. */
	public static boolean legendary(ItemStack stack) {
		return EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet().stream().anyMatch(Runes::isLegendary);
	}

	/** Whole runes, and dust for what is left over of all of them together. */
	private static void runes(List<ItemStack> out, ItemStack gear, Rules rules, double share) {
		ItemEnchantments farmed = gear.getOrDefault(FARMED, ItemEnchantments.EMPTY);
		double[] left = new double[2];
		for (var e : EnchantmentHelper.getEnchantmentsForCrafting(gear).entrySet()) {
			Holder<Enchantment> rune = e.getKey();
			// What a boss gave is never given twice.
			if (Runes.isCurse(rune) || Runes.isLegendary(rune)) {
				continue;
			}
			int[] taken = new int[2];
			for (int level = farmed.getLevel(rune) + 1; level <= Math.min(e.getIntValue(), Runes.top(rune)); level++) {
				RuneConfig.Step step = rules.steps.get(Runes.step(rune, level) - 1);
				taken[step.greater() ? 1 : 0] += step.runes();
			}
			for (int greater = 1; greater >= 0; greater--) {
				double worth = taken[greater] * share;
				int whole = floor(worth);
				left[greater] += Math.max(0, worth - whole);
				if (whole > 0) {
					out.add(Carving.stack(rune, greater > 0, whole));
				}
			}
		}
		for (int greater = 1; greater >= 0; greater--) {
			add(out, Carving.dust(greater > 0), (int) Math.round(left[greater] * rules.dustPerRune));
		}
	}

	// --- What dragons gave to it ---

	/** Scales, with shards for a part of one. Wings are never lost. */
	private static void dragons(List<ItemStack> out, ItemStack gear, Rules rules, double share) {
		DragonGear on = DragonGear.of(gear);
		DragonEssence essence = DragonEssence.of(gear);
		if (on.wings()) {
			add(out, DragonArmor.WINGS, 1);
		}
		double scales = sum(rules.scales, on.scales()) * share;
		add(out, DragonArmor.SCALE, floor(scales));
		add(out, DragonArmor.SHARD, floor((scales - floor(scales)) * rules.shardsPerScale + sum(rules.shards, on.shards()) * share));
		List<DragonKind> kinds = essence.kinds();
		for (int i = 0; i < kinds.size(); i++) {
			double each = rules.elements[Math.min(i, rules.elements.length - 1)] * share;
			add(out, DragonArmor.SCALES.get(kinds.get(i)), floor(each));
			add(out, DragonArmor.SHARDS.get(kinds.get(i)), floor((each - floor(each)) * rules.shardsPerScale));
		}
		if (essence.elder()) {
			add(out, DragonArmor.ELDER_SCALE, floor(rules.elder * share));
		}
	}

	private static int sum(int[] parts, int levels) {
		int n = 0;
		for (int i = 0; i < Math.min(levels, parts.length); i++) {
			n += parts[i];
		}
		return n;
	}
}
