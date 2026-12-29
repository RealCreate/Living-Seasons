package net.livingseasons.work;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** What workers can bring, and what they eat. */
final class Goods {
	/** What comes to the table: plain food. Treats such as golden apples stay for the player. */
	static final Set<Item> MEALS = Set.of(Items.BREAD, Items.BAKED_POTATO, Items.CARROT, Items.POTATO, Items.APPLE, Items.BEETROOT, Items.MELON_SLICE, Items.SWEET_BERRIES, Items.GLOW_BERRIES,
		Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_MUTTON, Items.COOKED_CHICKEN, Items.COOKED_RABBIT, Items.COOKED_COD, Items.COOKED_SALMON, Items.DRIED_KELP, Items.COOKIE, Items.PUMPKIN_PIE);

	private static final Map<Job, List<Item>> BY_JOB = new EnumMap<>(Job.class);

	static {
		BY_JOB.put(Job.FARMER, List.of(Items.WHEAT, Items.WHEAT_SEEDS, Items.CARROT, Items.POTATO, Items.BEETROOT, Items.BEETROOT_SEEDS, Items.MELON_SLICE, Items.PUMPKIN));
		List<Item> wood = new ArrayList<>(List.of(Items.OAK_LOG, Items.SPRUCE_LOG, Items.BIRCH_LOG, Items.JUNGLE_LOG, Items.ACACIA_LOG, Items.DARK_OAK_LOG, Items.CHERRY_LOG, Items.PALE_OAK_LOG, Items.MANGROVE_LOG));
		Stream.of("amberwood_log").map(id -> BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("livingseasons", id))).flatMap(java.util.Optional::stream).forEach(wood::add);
		wood.addAll(List.of(Items.APPLE, Items.STICK, Items.OAK_SAPLING, Items.SPRUCE_SAPLING, Items.BIRCH_SAPLING));
		BY_JOB.put(Job.WOODCUTTER, List.copyOf(wood));
		BY_JOB.put(Job.FISHER, List.of(Items.COD, Items.SALMON, Items.TROPICAL_FISH, Items.PUFFERFISH));
		BY_JOB.put(Job.GATHERER, List.of(Items.SWEET_BERRIES, Items.BROWN_MUSHROOM, Items.RED_MUSHROOM, Items.SUGAR_CANE, Items.BAMBOO, Items.DANDELION, Items.POPPY, Items.CORNFLOWER, Items.OXEYE_DAISY,
			Items.AZURE_BLUET, Items.LILY_OF_THE_VALLEY, Items.ALLIUM, Items.FLINT, Items.CLAY_BALL));
		BY_JOB.put(Job.HERDER, List.of(Items.WOOL.pick(DyeColor.WHITE), Items.EGG, Items.FEATHER, Items.LEATHER, Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN, Items.RABBIT, Items.RABBIT_HIDE));
		BY_JOB.put(Job.STOREKEEPER, List.of(Items.BREAD));
		BY_JOB.put(Job.MINER, List.of(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.COAL, Items.RAW_COPPER, Items.RAW_IRON, Items.RAW_GOLD, Items.REDSTONE, Items.LAPIS_LAZULI));
		BY_JOB.put(Job.SMITH, List.of(Items.COPPER_INGOT, Items.IRON_INGOT, Items.GOLD_INGOT, Items.CHARCOAL, Items.STONE, Items.GLASS, Items.BRICK));
	}

	private Goods() {
	}

	static List<Item> of(Job job) {
		return BY_JOB.getOrDefault(job, List.of());
	}

	/** Who brings such a thing, or null if nobody does. */
	static @org.jspecify.annotations.Nullable Job bringer(Item item) {
		for (Map.Entry<Job, List<Item>> e : BY_JOB.entrySet()) {
			if (e.getValue().contains(item)) {
				return e.getKey();
			}
		}
		return new ItemStack(item).is(ItemTags.LOGS) ? Job.WOODCUTTER : net.minecraft.world.level.block.Block.byItem(item).defaultBlockState().is(net.minecraft.tags.BlockTags.SMALL_FLOWERS) ? Job.GATHERER : null;
	}

	/** What a herder picks up in a pasture. */
	static boolean isFromAnimals(ItemStack stack) {
		return stack.is(ItemTags.WOOL) || stack.is(ItemTags.EGGS) || of(Job.HERDER).contains(stack.getItem());
	}
}
