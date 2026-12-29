package net.livingseasons.life;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.livingseasons.world.ClimateZone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Farming and animals through the year: which crops like which season, spring twins, fall harvests,
 * winter coats.
 */
public final class SeasonalLife {
	private SeasonalLife() {
	}

	private static final Set<Season> SPRING = EnumSet.of(Season.SPRING);
	private static final Set<Season> SUMMER = EnumSet.of(Season.SUMMER);
	private static final Set<Season> FALL = EnumSet.of(Season.FALL);

	/** Seasons each crop grows well in. Outside them it still grows, slowly. */
	private static final Map<Block, Set<Season>> CROP_SEASONS = Map.ofEntries(
		Map.entry(Blocks.WHEAT, EnumSet.of(Season.SPRING, Season.SUMMER, Season.FALL)),
		Map.entry(Blocks.CARROTS, EnumSet.of(Season.SPRING, Season.FALL)),
		Map.entry(Blocks.POTATOES, EnumSet.of(Season.SPRING, Season.SUMMER)),
		Map.entry(Blocks.BEETROOTS, EnumSet.of(Season.SPRING, Season.FALL, Season.WINTER)),
		Map.entry(Blocks.MELON_STEM, SUMMER),
		Map.entry(Blocks.ATTACHED_MELON_STEM, SUMMER),
		Map.entry(Blocks.PUMPKIN_STEM, EnumSet.of(Season.SUMMER, Season.FALL)),
		Map.entry(Blocks.ATTACHED_PUMPKIN_STEM, EnumSet.of(Season.SUMMER, Season.FALL)),
		Map.entry(Blocks.SWEET_BERRY_BUSH, EnumSet.of(Season.SUMMER, Season.FALL)),
		Map.entry(Blocks.COCOA, EnumSet.of(Season.SUMMER, Season.FALL)),
		Map.entry(Blocks.TORCHFLOWER_CROP, SPRING),
		Map.entry(Blocks.PITCHER_CROP, EnumSet.of(Season.SPRING, Season.SUMMER))
	);

	private static final Map<Block, Item> HARVEST = Map.of(
		Blocks.WHEAT, Items.WHEAT,
		Blocks.CARROTS, Items.CARROT,
		Blocks.POTATOES, Items.POTATO,
		Blocks.BEETROOTS, Items.BEETROOT
	);

	private static boolean on() {
		return SeasonClock.isActive() && SeasonsConfig.INSTANCE.seasonalCrops;
	}

	/** Something that grows and that the cold stops. */
	public static boolean isPlant(BlockState state) {
		return CROP_SEASONS.containsKey(state.getBlock()) || state.getBlock() instanceof CropBlock || state.getBlock() instanceof SaplingBlock;
	}

	/** Has nothing left to grow. */
	public static boolean isRipe(BlockState state) {
		return state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)
			|| state.is(Blocks.SWEET_BERRY_BUSH) && state.getValue(SweetBerryBushBlock.AGE) == SweetBerryBushBlock.MAX_AGE
			|| state.is(Blocks.COCOA) && state.getValue(CocoaBlock.AGE) == CocoaBlock.MAX_AGE;
	}

	/** The seasons in which it grows well here, or none if it does not care. */
	public static Set<Season> seasons(Level level, BlockPos pos, BlockState state) {
		if (!on() || Climate.isSheltered(level, pos) || Climate.zone(level, pos) == ClimateZone.TROPICAL) {
			return Set.of();
		}
		return CROP_SEASONS.getOrDefault(state.getBlock(), Set.of());
	}

	/**
	 * How likely a growth tick is to count, 0..1, plus a spring bonus above 1 (1.5 = an extra growth
	 * step half the time). Greenhouses (a roof above, also one of glass) and the tropics are always in season.
	 */
	public static float growthChance(ServerLevel level, BlockPos pos, BlockState state) {
		if (!on() || Climate.isSheltered(level, pos) || Climate.zone(level, pos) == ClimateZone.TROPICAL) {
			return 1f; // the tropics have no off-season
		}
		Set<Season> good = CROP_SEASONS.get(state.getBlock());
		Season season = SeasonClock.season();
		float chance = good == null || good.contains(season) ? 1f : 0.3f;
		if (season == Season.SPRING && chance >= 1f && Climate.temperature(level, pos) > 0.3f) {
			chance = 1.5f;
		}
		return chance;
	}

	/** Spring's extra growth step for normal crops. */
	public static void bonusGrowth(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
			level.setBlock(pos, crop.getStateForAge(crop.getAge(state) + 1), Block.UPDATE_CLIENTS);
		}
	}

	/** Fall harvest: ripe crops sometimes give an extra item. */
	public static void onBlockBroken(ServerLevel level, BlockPos pos, BlockState state) {
		if (!on() || SeasonClock.season() != Season.FALL) {
			return;
		}
		if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) {
			return;
		}
		Item item = HARVEST.get(state.getBlock());
		if (item != null && level.getRandom().nextFloat() < 0.5f) {
			Block.popResource(level, pos, new ItemStack(item));
		}
	}

	/** Spring: animals often have twins. */
	public static boolean twins(RandomSource random) {
		return SeasonClock.isActive() && SeasonsConfig.INSTANCE.seasonalAnimals && SeasonClock.season() == Season.SPRING && random.nextFloat() < 0.35f;
	}

	/** Fall and winter: animals in cooler places grow thick coats, so you get more wool and leather. */
	public static boolean winterCoat(ServerLevel level, LivingEntity entity) {
		if (!SeasonClock.isActive() || !SeasonsConfig.INSTANCE.seasonalAnimals) {
			return false;
		}
		Season s = SeasonClock.season();
		return (s == Season.FALL || s == Season.WINTER) && Climate.temperature(level, entity.blockPosition()) < 0.75f;
	}

	public static void onAnimalDeath(ServerLevel level, LivingEntity entity) {
		if (!(entity instanceof Animal) || entity.isBaby() || !winterCoat(level, entity) || level.getRandom().nextFloat() > 0.6f) {
			return;
		}
		Identifier type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
		Item extra = switch (type.getPath()) {
			case "cow", "mooshroom", "horse", "donkey", "mule", "llama", "trader_llama", "camel" -> Items.LEATHER;
			case "rabbit" -> Items.RABBIT_HIDE;
			default -> null;
		};
		if (extra != null) {
			entity.spawnAtLocation(level, new ItemStack(extra));
		}
	}

	/** Bees stay in the hive when it's cold: all winter, except where winters are warm. */
	public static boolean beesStayHome(ServerLevel level, BlockPos pos) {
		if (!SeasonClock.isActive() || !SeasonsConfig.INSTANCE.seasonalAnimals) {
			return false;
		}
		return Climate.temperature(level, pos) < 0.35f;
	}
}
