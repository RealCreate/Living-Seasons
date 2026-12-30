package net.livingseasons.dragonarmor;

import com.mojang.serialization.Codec;
import net.livingseasons.LivingSeasons;
import net.livingseasons.bosses.BossItems;
import net.livingseasons.bosses.BossKind;
import net.livingseasons.carving.Carving;
import net.livingseasons.deeds.Deeds;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Unit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Repairable;

import java.util.ArrayList;
import java.util.List;

/**
 * The steps of netherite armor, +1, +2 and so on without an end. A dragon forge adds them, for battle scrap, rune dust and
 * dragon scales, and now and then for what a season boss left. Every step costs a little more and lets a little less harm
 * through, but never none.
 */
public final class Tempering {
	/** How many steps a piece of armor has. */
	public static final DataComponentType<Integer> STEPS = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("temper_steps"),
		DataComponentType.<Integer>builder().persistent(Codec.intRange(0, Tempering.MOST)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
	/** On netherite armor that a player won from a mob in a fight. Only this gives battle scrap at the rune mill. */
	public static final DataComponentType<Unit> WON = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("won_in_battle"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());
	/** Nobody gets here by playing. It keeps the numbers of a command from running over. */
	static final int MOST = 100_000;
	/** Battle scrap in a piece without a scratch. Mobs leave theirs well worn. */
	private static final int SCRAP = 16;
	/** A new look comes with this many steps. The heart of a boss is what it takes. */
	public static final int LOOK = 10;
	private static final int BOSS = 5;

	/** So many of one thing. */
	public record Cost(Item item, int count) {
	}

	private Tempering() {
	}

	static void init() {
		// Components have to be registered before the first world loads.
	}

	public static boolean netherite(ItemStack stack) {
		Repairable repairable = stack.get(DataComponents.REPAIRABLE);
		return DragonGear.slot(stack) != null && repairable != null && repairable.isValidRepairItem(new ItemStack(Items.NETHERITE_INGOT));
	}

	public static int steps(ItemStack stack) {
		return stack.getOrDefault(STEPS, 0);
	}

	/** The step that comes next, or 0 if this can't have any. */
	static int next(ItemStack stack) {
		return netherite(stack) && steps(stack) < MOST ? steps(stack) + 1 : 0;
	}

	/** Which look a piece has: 0 for none, then one more every ten steps. */
	public static int look(ItemStack stack) {
		return steps(stack) / LOOK;
	}

	/** Every piece has a boss of its own, so that a whole set takes all four. */
	public static BossKind boss(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> BossKind.FROST_MATRIARCH;
			case CHEST -> BossKind.CINDER_GIANT;
			case LEGS -> BossKind.THORN_STAG;
			default -> BossKind.HOLLOW_REAPER;
		};
	}

	// --- What a step takes ---

	/** @param scale the server's own scale of all costs, 1 for ours */
	public static List<Cost> cost(int step, EquipmentSlot slot, float scale) {
		List<Cost> out = new ArrayList<>();
		add(out, DragonArmor.BATTLE_SCRAP, 1 + step / 5, scale);
		add(out, Carving.dust(step > 10), step > 10 ? step / 2 : 2 + 2 * step, scale);
		add(out, DragonArmor.SCALE, 1 + step / 20, scale);
		if (step % BOSS == 0) {
			add(out, BossItems.material(boss(slot)), 2 + 2 * (step / BOSS), scale);
		}
		if (step % LOOK == 0) {
			add(out, BossItems.heart(boss(slot)), step / LOOK, scale);
		}
		return out;
	}

	private static void add(List<Cost> out, Item item, int count, float scale) {
		out.add(new Cost(item, Math.max(1, Math.round(count * scale))));
	}

	/** Experience levels for a step. */
	public static int xp(int step) {
		return Math.min(40, 5 + step);
	}

	// --- What comes back ---

	/** What the rune mill gets out of the steps, and out of armor that was won in battle. */
	public static List<Cost> back(ItemStack gear, float scale, double materials, double share) {
		List<Cost> out = new ArrayList<>();
		if (!netherite(gear)) {
			return out;
		}
		double scrap = gear.has(WON) ? SCRAP * materials : 0;
		java.util.Map<Item, Integer> spent = new java.util.LinkedHashMap<>();
		for (int step = 1; step <= steps(gear); step++) {
			cost(step, DragonGear.slot(gear), scale).forEach(c -> spent.merge(c.item, c.count, Integer::sum));
		}
		scrap += spent.getOrDefault(DragonArmor.BATTLE_SCRAP, 0) * share;
		spent.remove(DragonArmor.BATTLE_SCRAP);
		// What was won in a fight is never for nothing, however worn it is.
		int whole = Math.max(gear.has(WON) ? 1 : 0, (int) Math.floor(scrap + 1e-6));
		if (whole > 0) {
			out.add(new Cost(DragonArmor.BATTLE_SCRAP, whole));
		}
		spent.forEach((item, n) -> {
			int back = (int) Math.floor(n * share + 1e-6);
			if (back > 0) {
				out.add(new Cost(item, back));
			}
		});
		return out;
	}

	// --- What it does ---

	/** The steps on everything that someone wears. */
	public static int worn(LivingEntity entity) {
		int n = 0;
		for (EquipmentSlot slot : DragonGear.SLOTS) {
			n += steps(entity.getItemBySlot(slot));
		}
		return n;
	}

	/** The part of any harm that gets through so many steps: half of it at 100, a third at 200, and never nothing. */
	public static float through(int steps, float guard) {
		return 1f / (1f + guard * steps);
	}

	static float soften(ServerPlayer player, DamageSource source, float damage) {
		int steps = worn(player);
		return steps == 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? damage : damage * through(steps, DragonConfig.INSTANCE.guardPerStep);
	}

	/** Counts a step for the advancements. */
	static void count(ServerPlayer player, int step) {
		Deeds.max(player, "max/armor_steps", step);
		int least = Integer.MAX_VALUE;
		for (EquipmentSlot slot : DragonGear.SLOTS) {
			least = Math.min(least, steps(player.getItemBySlot(slot)));
		}
		if (least > 0) {
			Deeds.max(player, "max/armor_steps_set", least);
		}
	}
}
