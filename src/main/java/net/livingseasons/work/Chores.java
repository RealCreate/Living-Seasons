package net.livingseasons.work;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.livingseasons.skills.TreeFelling;
import net.livingseasons.skills.TreeShape;
import net.livingseasons.villagers.Towns;
import net.livingseasons.worldgen.WorldgenBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** All the kinds of work there are, and how to find them around a post. */
final class Chores {
	private static final Map<Item, Block> SEEDS = Map.of(Items.WHEAT_SEEDS, Blocks.WHEAT, Items.CARROT, Blocks.CARROTS, Items.POTATO, Blocks.POTATOES, Items.BEETROOT_SEEDS, Blocks.BEETROOTS);
	private static final Map<Block, Item> GROWN = Map.of(Blocks.WHEAT, Items.WHEAT, Blocks.CARROTS, Items.CARROT, Blocks.POTATOES, Items.POTATO, Blocks.BEETROOTS, Items.BEETROOT);
	/** How many logs a tree may have for someone of each rank. */
	private static final int[] TREES = {60, 200, 900, 20000};
	/** Trees on a plot stand this far apart. */
	private static final int ROWS = 5;

	private Chores() {
	}

	static void look(Site site, Consumer<Chore> found) {
		switch (site.post.job()) {
			case FARMER -> field(site, found);
			case WOODCUTTER -> wood(site, found);
			case FISHER -> water(site, found);
			case GATHERER -> meadow(site, found);
			case HERDER -> pasture(site, found);
			case MINER -> MineChores.look(site, found);
			case SMITH -> SmithChores.look(site, found);
			case BUILDER -> BuildChores.look(site, found);
			case TRADER -> TradeChores.look(site, found);
			case DRAGON_KEEPER -> Roost.look(site, found);
			default -> {
			}
		}
	}

	private interface Column {
		void at(int x, int z);
	}

	private static void columns(Site site, Column column) {
		int r = site.post.radius(), cx = site.post.pos().getX(), cz = site.post.pos().getZ();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = cx - r; x <= cx + r; x++) {
			for (int z = cz - r; z <= cz + r; z++) {
				if (site.level.isLoaded(p.set(x, site.post.pos().getY(), z))) {
					column.at(x, z);
				}
			}
		}
	}

	/** Bits of what is being worked on, and its sound. */
	private static void chips(Hand hand, BlockPos at, BlockState state, int tick, int every) {
		if (tick % every == 0 && !state.isAir()) {
			hand.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 6, 0.25, 0.25, 0.25, 0.05);
			state.getSounds(hand.level).hitSound().ifPresent(sound -> hand.level.playSound(null, at, sound.value(), SoundSource.NEUTRAL, 0.5f, 0.8f));
		}
	}

	// --- Fields ---

	private static void field(Site site, Consumer<Chore> found) {
		ServerLevel level = site.level;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		columns(site, (x, z) -> {
			for (int y = site.post.pos().getY() - 5; y <= site.post.pos().getY() + 5; y++) {
				BlockState ground = level.getBlockState(p.set(x, y, z));
				if (ground.getBlock() instanceof FarmlandBlock) {
					BlockPos at = p.above();
					BlockState plant = level.getBlockState(at);
					if (plant.getBlock() instanceof CropBlock crop && crop.isMaxAge(plant)) {
						found.accept(new Harvest(at, GROWN.get(crop)));
					} else if (plant.isAir()) {
						found.accept(new Sow(at));
					}
				} else if (ground.is(Blocks.MELON) || ground.is(Blocks.PUMPKIN)) {
					if (isOnStem(level, p)) {
						found.accept(new Fruit(p.immutable(), ground));
					}
				} else if (site.post.grow() && ground.is(BlockTags.TURNS_INTO_FARMLAND) && besideField(level, p)) {
					found.accept(new Till(p.above()));
				}
			}
		});
	}

	private static boolean isOnStem(ServerLevel level, BlockPos fruit) {
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockState stem = level.getBlockState(fruit.relative(d));
			if (stem.getBlock() instanceof AttachedStemBlock && stem.getValue(AttachedStemBlock.FACING) == d.getOpposite()) {
				return true;
			}
		}
		return false;
	}

	/** New fields grow out of old ones, as far as the water reaches, and never under a roof or a plant that someone wanted there. */
	private static boolean besideField(ServerLevel level, BlockPos ground) {
		BlockState above = level.getBlockState(ground.above());
		if (!above.isAir() && !above.is(Blocks.SHORT_GRASS)) {
			return false;
		}
		boolean field = false;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			field |= level.getBlockState(ground.relative(d)).getBlock() instanceof FarmlandBlock;
		}
		if (field) {
			for (BlockPos w : BlockPos.betweenClosed(ground.offset(-4, 0, -4), ground.offset(4, 1, 4))) {
				if (level.getFluidState(w).is(FluidTags.WATER)) {
					return true;
				}
			}
		}
		return false;
	}

	private static final class Harvest extends Chore {
		Harvest(BlockPos at, @Nullable Item yield) {
			super(yield == null ? "harvest_any" : "harvest", at, 34, 2, 1, yield);
		}

		@Override
		boolean ready(Hand hand) {
			BlockState state = hand.level.getBlockState(at);
			return state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state);
		}

		@Override
		void during(Hand hand, int tick, int all) {
			chips(hand, at, hand.level.getBlockState(at), tick, 10);
		}

		@Override
		void finish(Hand hand) {
			BlockState state = hand.level.getBlockState(at);
			CropBlock crop = (CropBlock) state.getBlock();
			for (ItemStack drop : Block.getDrops(state, hand.level, at, null, hand.self, hand.fittingTool())) {
				hand.earn(drop);
			}
			hand.level.destroyBlock(at, false, hand.self);
			// Something that is missing takes the place of what there is enough of.
			Item seed = null;
			for (Map.Entry<Item, Block> e : SEEDS.entrySet()) {
				if (e.getValue() != crop && hand.isMissing(GROWN.get(e.getValue())) && hand.level.getRandom().nextBoolean()) {
					seed = e.getKey();
				}
			}
			if (seed == null || !plant(hand, at, seed)) {
				SEEDS.entrySet().stream().filter(e -> e.getValue() == crop).findFirst().ifPresentOrElse(e -> plant(hand, at, e.getKey()), () -> hand.level.setBlockAndUpdate(at, crop.defaultBlockState()));
			}
		}
	}

	private static boolean plant(Hand hand, BlockPos at, Item seed) {
		BlockState young = SEEDS.get(seed).defaultBlockState();
		if (!young.canSurvive(hand.level, at) || hand.fetch(s -> s.is(seed)).isEmpty()) {
			return false;
		}
		hand.level.setBlockAndUpdate(at, young);
		hand.level.playSound(null, at, SoundEvents.CROP_PLANTED, SoundSource.BLOCKS, 0.8f, 1);
		return true;
	}

	private static final class Sow extends Chore {
		Sow(BlockPos at) {
			super("sow", at, 18, 1, 0, null);
		}

		@Override
		boolean ready(Hand hand) {
			return hand.level.getBlockState(at).isAir() && hand.level.getBlockState(at.below()).getBlock() instanceof FarmlandBlock && SEEDS.keySet().stream().anyMatch(hand::has);
		}

		@Override
		void finish(Hand hand) {
			Item best = null;
			int most = Integer.MIN_VALUE;
			for (Item seed : SEEDS.keySet()) {
				if (!hand.has(seed)) {
					continue;
				}
				int good = hand.isMissing(GROWN.get(SEEDS.get(seed))) ? 100 : 0;
				for (Direction d : Direction.Plane.HORIZONTAL) {
					good += hand.level.getBlockState(at.relative(d)).is(SEEDS.get(seed)) ? 10 : 0;
				}
				good += hand.level.getRandom().nextInt(5);
				if (good > most) {
					most = good;
					best = seed;
				}
			}
			if (best != null) {
				plant(hand, at, best);
			}
		}
	}

	private static final class Till extends Chore {
		/** @param at above the ground */
		Till(BlockPos at) {
			super("till", at, 40, 3, 1, null);
			from = Rank.SKILLED;
		}

		@Override
		boolean ready(Hand hand) {
			return hand.level.getBlockState(at.below()).is(BlockTags.TURNS_INTO_FARMLAND) && besideField(hand.level, at.below());
		}

		@Override
		void finish(Hand hand) {
			if (!hand.level.getBlockState(at).isAir()) {
				hand.level.destroyBlock(at, false, hand.self);
			}
			hand.level.setBlockAndUpdate(at.below(), Blocks.FARMLAND.defaultBlockState());
			hand.level.playSound(null, at, SoundEvents.HOE_TILL, SoundSource.BLOCKS, 1, 1);
		}
	}

	private static final class Fruit extends Chore {
		private final BlockState fruit;

		Fruit(BlockPos at, BlockState fruit) {
			super("harvest", at, 50, 3, 1, fruit.is(Blocks.MELON) ? Items.MELON_SLICE : Items.PUMPKIN);
			this.fruit = fruit;
			from = Rank.SKILLED;
		}

		@Override
		boolean ready(Hand hand) {
			return hand.level.getBlockState(at).is(fruit.getBlock());
		}

		@Override
		void during(Hand hand, int tick, int all) {
			chips(hand, at, fruit, tick, 8);
		}

		@Override
		void finish(Hand hand) {
			for (ItemStack drop : Block.getDrops(fruit, hand.level, at, null, hand.self, hand.fittingTool())) {
				hand.earn(drop);
			}
			hand.level.destroyBlock(at, false, hand.self);
		}
	}

	// --- Trees ---

	private static void wood(Site site, Consumer<Chore> found) {
		ServerLevel level = site.level;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		LongOpenHashSet seen = new LongOpenHashSet();
		columns(site, (x, z) -> {
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
			BlockState top = level.getBlockState(p.set(x, y, z));
			if (top.is(BlockTags.LOGS)) {
				while (level.getBlockState(p.below()).is(BlockTags.LOGS)) {
					p.move(Direction.DOWN);
				}
				// Only from the ground, and never from a house.
				BlockState under = level.getBlockState(p.below());
				if ((under.is(BlockTags.DIRT) || WorldgenBlocks.isNatural(under)) && !Towns.inHouse(level, p) && seen.add(p.asLong())) {
					found.accept(new Fell(p.immutable(), level.getBlockState(p).getBlock().asItem()));
				}
			} else if (site.post.grow() && Math.floorMod(x - site.post.pos().getX(), ROWS) == 2 && Math.floorMod(z - site.post.pos().getZ(), ROWS) == 2 && hasRoom(level, p.above())) {
				found.accept(new Plant(p.above()));
			}
		});
	}

	/** Grass with nothing but sky above it, and nothing that someone built beside it. */
	private static boolean hasRoom(ServerLevel level, BlockPos at) {
		if (!level.getBlockState(at.below()).is(BlockTags.GRASS_BLOCKS) || !level.canSeeSky(at) || Towns.inHouse(level, at)) {
			return false;
		}
		for (BlockPos n : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 2, 2))) {
			BlockState state = level.getBlockState(n);
			if (!(state.isAir() || state.canBeReplaced() || state.is(BlockTags.FLOWERS) || n.getY() == at.getY() && WorldgenBlocks.isNatural(state)) || !state.getFluidState().isEmpty()) {
				return false;
			}
		}
		return true;
	}

	private static final class Fell extends Chore {
		private long[] logs = new long[0];

		Fell(BlockPos at, Item log) {
			super("fell", at, 100, 8, 4, log == Items.AIR ? Items.OAK_LOG : log);
			reach = 3;
		}

		@Override
		boolean ready(Hand hand) {
			return hand.level.getBlockState(at).is(BlockTags.LOGS);
		}

		@Override
		boolean begin(Hand hand) {
			TreeShape.Result tree = TreeFelling.find(hand.level, at, TREES[hand.rank().ordinal()]);
			logs = tree.logs();
			if (logs.length < 2 || java.util.stream.LongStream.of(logs).map(BlockPos::getY).min().orElse(0) < at.getY() - 3) {
				return false;
			}
			float effort = TreeFelling.effort(logs.length);
			ticks = Math.round(20 * effort) + 20;
			xp = 2 + Math.round(effort / 2);
			wear = Math.max(1, Math.round(effort / 2));
			return true;
		}

		@Override
		void during(Hand hand, int tick, int all) {
			chips(hand, at, hand.level.getBlockState(at), tick, 9);
			if (tick % 5 == 0) {
				hand.level.destroyBlockProgress(hand.self.getId(), at, tick * 10 / all);
			}
		}

		@Override
		void finish(Hand hand) {
			hand.level.destroyBlockProgress(hand.self.getId(), at, -1);
			// It may have changed since they began.
			logs = TreeFelling.find(hand.level, at, TREES[hand.rank().ordinal()]).logs();
			if (logs.length > 0) {
				TreeFelling.fellFor(hand.level, logs, hand.fittingTool(), stack -> {
					if (hand.self.isAlive()) {
						hand.earn(stack);
					}
				});
			}
		}
	}

	private static final class Plant extends Chore {
		Plant(BlockPos at) {
			super("plant", at, 30, 3, 0, null);
			from = Rank.SKILLED;
		}

		/** Trees that grow from one sapling. */
		private static boolean isYoungTree(ItemStack stack) {
			return Block.byItem(stack.getItem()) instanceof SaplingBlock && !stack.is(Items.DARK_OAK_SAPLING) && !stack.is(Items.PALE_OAK_SAPLING);
		}

		@Override
		boolean ready(Hand hand) {
			return hasRoom(hand.level, at) && (hand.bag().stream().anyMatch(Plant::isYoungTree) || hand.store() != null && hand.store().hasAny(Plant::isYoungTree));
		}

		@Override
		void finish(Hand hand) {
			ItemStack young = hand.fetch(Plant::isYoungTree);
			BlockState state = Block.byItem(young.getItem()).defaultBlockState();
			if (!young.isEmpty() && state.canSurvive(hand.level, at)) {
				hand.level.setBlockAndUpdate(at, state);
				hand.level.playSound(null, at, SoundEvents.CROP_PLANTED, SoundSource.BLOCKS, 0.8f, 0.8f);
			} else {
				hand.carry(young);
			}
		}
	}

	// --- Water ---

	private static void water(Site site, Consumer<Chore> found) {
		ServerLevel level = site.level;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		List<BlockPos[]> banks = new ArrayList<>();
		columns(site, (x, z) -> {
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockState ground = level.getBlockState(p.set(x, y - 1, z));
			if (!ground.getFluidState().isEmpty() || !ground.isFaceSturdy(level, p, Direction.UP)) {
				return;
			}
			for (Direction d : Direction.Plane.HORIZONTAL) {
				// Water in front, a block lower or two, that goes on for a bit.
				for (int down = 1; down <= 3; down++) {
					BlockPos near = new BlockPos(x, y - down, z).relative(d);
					if (level.getFluidState(near).is(FluidTags.WATER) && level.getBlockState(near.above()).isAir() && level.getFluidState(near.relative(d)).is(FluidTags.WATER)
						&& level.getFluidState(near.relative(d, 2)).is(FluidTags.WATER)) {
						banks.add(new BlockPos[] {new BlockPos(x, y, z), near.relative(d, 2)});
						return;
					}
				}
			}
		});
		RandomSource random = level.getRandom();
		for (int i = 0; i < 40 && !banks.isEmpty(); i++) {
			BlockPos[] bank = banks.remove(random.nextInt(banks.size()));
			found.accept(new Fish(bank[0], bank[1]));
		}
	}

	private static final class Fish extends Chore {
		private final BlockPos water;

		Fish(BlockPos at, BlockPos water) {
			super("fish", at, 420, 8, 1, null);
			this.water = water;
			reach = 1.6;
		}

		@Override
		boolean ready(Hand hand) {
			return hand.level.getFluidState(water).is(FluidTags.WATER);
		}

		@Override
		void during(Hand hand, int tick, int all) {
			if (tick == 1) {
				hand.level.playSound(null, hand.self, SoundEvents.FISHING_BOBBER_THROW, SoundSource.NEUTRAL, 0.5f, 0.5f);
			}
			if (tick % 20 == 0) {
				hand.level.sendParticles(tick > all - 60 ? ParticleTypes.FISHING : ParticleTypes.BUBBLE, water.getX() + 0.5, water.getY() + 0.95, water.getZ() + 0.5, tick > all - 60 ? 8 : 2, 0.2, 0, 0.2, 0.05);
			}
		}

		@Override
		void finish(Hand hand) {
			hand.level.sendParticles(ParticleTypes.SPLASH, water.getX() + 0.5, water.getY() + 1, water.getZ() + 0.5, 12, 0.2, 0, 0.2, 0.1);
			hand.level.playSound(null, water, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.4f, 1);
			LootParams params = new LootParams.Builder(hand.level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(water)).withParameter(LootContextParams.TOOL, hand.fittingTool())
				.create(LootContextParamSets.FISHING);
			boolean junk = hand.rank() == Rank.APPRENTICE && hand.level.getRandom().nextInt(6) == 0;
			for (ItemStack caught : hand.level.getServer().reloadableRegistries().getLootTable(junk ? BuiltInLootTables.FISHING_JUNK : BuiltInLootTables.FISHING_FISH).getRandomItems(params)) {
				hand.earn(caught);
			}
		}
	}

	// --- Meadows ---

	private static final Item[] FINDS = {Items.FLINT, Items.CLAY_BALL, Items.FEATHER, Items.STRING, Items.HONEYCOMB, Items.GLOW_BERRIES, Items.AMETHYST_SHARD};

	private static void meadow(Site site, Consumer<Chore> found) {
		ServerLevel level = site.level;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		columns(site, (x, z) -> {
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockState state = level.getBlockState(p.set(x, y, z));
			if (state.is(Blocks.SWEET_BERRY_BUSH)) {
				if (state.getValue(SweetBerryBushBlock.AGE) >= 2) {
					found.accept(new Pick(p.immutable(), state, Items.SWEET_BERRIES));
				}
			} else if (state.is(Blocks.SUGAR_CANE)) {
				if (level.getBlockState(p.above()).is(Blocks.SUGAR_CANE)) {
					found.accept(new Cut(p.above(), Blocks.SUGAR_CANE));
				}
			} else if (state.is(BlockTags.SMALL_FLOWERS) || state.is(Blocks.BROWN_MUSHROOM) || state.is(Blocks.RED_MUSHROOM)) {
				if (state.getBlock().asItem() != Items.WITHER_ROSE) {
					found.accept(new Pick(p.immutable(), state, state.getBlock().asItem()));
				}
			} else if (state.is(Blocks.SHORT_GRASS)) {
				if ((x * 7 + z * 13 & 15) == 0) {
					found.accept(new Pick(p.immutable(), state, Items.WHEAT_SEEDS));
				}
			} else if (level.getBlockState(p.below()).is(Blocks.BAMBOO)) {
				p.move(Direction.DOWN);
				int high = 1;
				while (level.getBlockState(p.below()).is(Blocks.BAMBOO)) {
					p.move(Direction.DOWN);
					high++;
				}
				if (high >= 4) {
					found.accept(new Cut(p.above(), Blocks.BAMBOO));
				}
			}
		});
	}

	/** Takes a bloom, a mushroom or some berries and leaves the plant, so a meadow is never picked bare. It needs half a day to come back. */
	private static final class Pick extends Chore {
		private final BlockState plant;

		Pick(BlockPos at, BlockState plant, Item yield) {
			super("gather", at, 50, 2, 1, yield);
			this.plant = plant;
		}

		@Override
		boolean ready(Hand hand) {
			BlockState state = hand.level.getBlockState(at);
			return state.is(plant.getBlock()) && (!state.is(Blocks.SWEET_BERRY_BUSH) || state.getValue(SweetBerryBushBlock.AGE) >= 2);
		}

		@Override
		void during(Hand hand, int tick, int all) {
			chips(hand, at, plant, tick, 12);
		}

		@Override
		void finish(Hand hand) {
			BlockState state = hand.level.getBlockState(at);
			int count = 1;
			if (state.is(Blocks.SWEET_BERRY_BUSH)) {
				count = state.getValue(SweetBerryBushBlock.AGE) + hand.level.getRandom().nextInt(2) - 1;
				hand.level.setBlockAndUpdate(at, state.setValue(SweetBerryBushBlock.AGE, 1));
				hand.level.playSound(null, at, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1, 1);
			} else if (hand.site != null) {
				hand.site.leave(at, 12000);
			}
			hand.earn(new ItemStack(yield, Math.max(1, count)));
			// A trained eye finds more than flowers.
			if (hand.rank() != Rank.APPRENTICE && hand.level.getRandom().nextInt(12) == 0) {
				hand.carry(new ItemStack(FINDS[hand.level.getRandom().nextInt(2 + hand.rank().ordinal() * 2 - (hand.rank() == Rank.MASTER ? 1 : 0))]));
			}
		}
	}

	private static final class Cut extends Chore {
		private final Block plant;

		Cut(BlockPos at, Block plant) {
			super("cut", at, 40, 2, 1, plant.asItem());
			this.plant = plant;
		}

		@Override
		boolean ready(Hand hand) {
			return hand.level.getBlockState(at).is(plant) && hand.level.getBlockState(at.below()).is(plant);
		}

		@Override
		void during(Hand hand, int tick, int all) {
			chips(hand, at, plant.defaultBlockState(), tick, 8);
		}

		@Override
		void finish(Hand hand) {
			BlockPos.MutableBlockPos p = at.mutable();
			int n = 0;
			while (hand.level.getBlockState(p).is(plant)) {
				p.move(Direction.UP);
				n++;
			}
			// From the top, so that nothing falls by itself.
			while (p.getY() > at.getY()) {
				hand.level.destroyBlock(p.move(Direction.DOWN), false, hand.self);
			}
			if (n > 0) {
				hand.earn(new ItemStack(plant, n));
			}
		}
	}

	// --- Animals ---

	private static boolean isLivestock(Animal animal) {
		return (animal instanceof AbstractCow || animal instanceof Pig || animal instanceof Sheep || animal instanceof Chicken || animal instanceof Rabbit) && animal.isAlive() && !animal.hasCustomName() && !animal.isLeashed()
			&& !animal.isPassenger();
	}

	private static void pasture(Site site, Consumer<Chore> found) {
		int r = site.post.radius();
		AABB area = new AABB(site.post.pos()).inflate(r, 8, r);
		for (ItemEntity item : site.level.getEntitiesOfClass(ItemEntity.class, area, i -> i.isAlive() && Goods.isFromAnimals(i.getItem()))) {
			found.accept(new Collect(item));
		}
		Map<Class<?>, List<Animal>> kinds = new HashMap<>();
		for (Animal animal : site.level.getEntitiesOfClass(Animal.class, area, Chores::isLivestock)) {
			kinds.computeIfAbsent(animal.getClass(), k -> new ArrayList<>()).add(animal);
			if (animal instanceof Sheep sheep && sheep.readyForShearing()) {
				found.accept(new Shear(sheep));
			}
		}
		if (!site.post.grow()) {
			return;
		}
		int most = 4 + r / 2;
		for (List<Animal> herd : kinds.values()) {
			List<Animal> grown = herd.stream().filter(a -> !a.isBaby()).toList();
			if (herd.size() < most) {
				List<Animal> willing = grown.stream().filter(a -> a.getAge() == 0 && a.canFallInLove()).toList();
				if (willing.size() >= 2) {
					found.accept(new Feed(willing.get(0), willing.get(1)));
				}
			}
			// A herd always keeps enough to grow again.
			for (int i = Math.max(4, most * 2 / 3); i < grown.size(); i++) {
				found.accept(new Slaughter(grown.get(i)));
			}
		}
	}

	abstract static class With extends Chore {
		final Entity whom;

		With(String doing, Entity whom, int ticks, int xp, int wear, @Nullable Item yield) {
			super(doing, whom.blockPosition(), ticks, xp, wear, yield);
			this.whom = whom;
		}

		@Override
		Vec3 where() {
			return whom.position();
		}

		@Override
		boolean ready(Hand hand) {
			return whom.isAlive() && (hand.site == null || hand.chore != this || hand.site.post.covers(whom.getX(), whom.getZ()));
		}
	}

	private static final class Collect extends With {
		Collect(ItemEntity item) {
			super("collect", item, 8, 1, 0, item.getItem().getItem());
		}

		@Override
		void finish(Hand hand) {
			for (ItemEntity item : hand.level.getEntitiesOfClass(ItemEntity.class, whom.getBoundingBox().inflate(2), i -> i.isAlive() && Goods.isFromAnimals(i.getItem()))) {
				hand.earn(item.getItem().copy());
				item.discard();
			}
			hand.level.playSound(null, hand.self, SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.3f, 1.2f);
		}
	}

	private static final class Shear extends With {
		Shear(Sheep sheep) {
			super("shear", sheep, 60, 5, 1, null);
		}

		@Override
		boolean ready(Hand hand) {
			return super.ready(hand) && ((Sheep) whom).readyForShearing();
		}

		@Override
		void finish(Hand hand) {
			((Sheep) whom).shear(hand.level, SoundSource.NEUTRAL, hand.fittingTool());
		}
	}

	private static final class Feed extends With {
		private final Animal other;

		Feed(Animal one, Animal other) {
			super("feed", one, 60, 6, 0, null);
			this.other = other;
		}

		@Override
		boolean ready(Hand hand) {
			Animal one = (Animal) whom;
			return super.ready(hand) && other.isAlive() && one.getAge() == 0 && other.getAge() == 0 && !one.isInLove() && hand.store() != null && hand.store().hasAny(one::isFood);
		}

		@Override
		void finish(Hand hand) {
			for (Animal animal : new Animal[] {(Animal) whom, other}) {
				ItemStack food = hand.fetch(animal::isFood);
				if (!food.isEmpty()) {
					animal.setInLove(null);
					hand.level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, food.getItem()), animal.getX(), animal.getEyeY(), animal.getZ(), 6, 0.2, 0.2, 0.2, 0.05);
				}
			}
		}
	}

	private static final class Slaughter extends With {
		Slaughter(Animal animal) {
			super("butcher", animal, 50, 6, 1, null);
			from = Rank.SKILLED;
		}

		@Override
		boolean ready(Hand hand) {
			return super.ready(hand) && !((Animal) whom).isInLove();
		}

		@Override
		void finish(Hand hand) {
			whom.hurtServer(hand.level, hand.level.damageSources().mobAttack(hand.self), 1000);
		}
	}

	// --- The storehouse ---

	static Chore deliver(Store store, Runnable full) {
		return new Chore("deliver", store.desk, 30, 0, 0, null) {
			{
				// Over the heads of the others, or everyone pushes to the desk and climbs on the chests.
				reach = 4.5;
			}

			@Override
			boolean ready(Hand hand) {
				return hand.store() != null;
			}

			@Override
			boolean must() {
				return true;
			}

			@Override
			void finish(Hand hand) {
				Store now = hand.store();
				if (now == null) {
					return;
				}
				List<ItemStack> left = new ArrayList<>();
				Work.watchOrders(hand, now, () -> {
					for (ItemStack stack : hand.bag()) {
						ItemStack rest = stack.copy();
						now.put(rest);
						Work.brought(hand, stack.getCount() - rest.getCount());
						if (!rest.isEmpty()) {
							left.add(rest);
						}
					}
				});
				hand.self.setAttached(Work.BAG, List.copyOf(left));
				if (!left.isEmpty()) {
					full.run();
				}
				hand.level.playSound(null, now.desk, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.6f, 1);
			}
		};
	}

	static Chore fetchTool(Store store) {
		return new Chore("fetch_tool", store.desk, 30, 0, 0, null) {
			{
				// Over the heads of the others, or everyone pushes to the desk and climbs on the chests.
				reach = 4.5;
			}

			@Override
			boolean ready(Hand hand) {
				return hand.store() != null;
			}

			@Override
			boolean must() {
				return true;
			}

			@Override
			void finish(Hand hand) {
				Store now = hand.store();
				ItemStack tool = now == null ? ItemStack.EMPTY : now.take(hand.job::isTool, 1);
				if (!tool.isEmpty()) {
					ItemStack old = hand.tool();
					if (!old.isEmpty()) {
						hand.carry(old);
					}
					hand.self.setAttached(Work.TOOL, tool);
				}
			}
		};
	}

	/** Where someone stands who looks into a chest: on the floor in front of it, not on top. */
	private static BlockPos before(ServerLevel level, BlockPos chest, BlockPos other) {
		for (int down = 0; down < 4; down++) {
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos p = chest.below(down).relative(side), floor = p.below();
				if (level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
					&& level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP) && !level.getBlockState(floor).hasBlockEntity()) {
					return p;
				}
			}
		}
		return other;
	}

	/** What a storekeeper does next: put things in order, bake bread when food runs low, and look after the chests. */
	static Chore keep(Hand hand, Store store) {
		if (store.level.getGameTime() - store.sorted > 6000 && store.all() > 0) {
			return new Chore("sort", store.desk, 240, 20, 0, null) {
				@Override
				boolean ready(Hand h) {
					return h.store() == store;
				}

				@Override
				void finish(Hand h) {
					if (!store.sort()) {
						store.sorted = store.level.getGameTime() - 5000;
					}
				}
			};
		}
		boolean ordered = hand.isMissing(Items.BREAD);
		if (store.count(Items.WHEAT) >= 3 && (ordered || store.meals() < 3 * Math.max(2, Work.workers(hand.level, hand.town()).size()))) {
			return new Chore("bake", store.desk, 160, 6, 0, Items.BREAD) {
				@Override
				boolean ready(Hand h) {
					return h.store() == store && store.count(Items.WHEAT) >= 3;
				}

				@Override
				void finish(Hand h) {
					int loaves = Math.min(8 * (1 + h.rank().ordinal()), store.count(Items.WHEAT) / 3), wheat = 0;
					while (wheat < loaves * 3) {
						ItemStack got = store.take(s -> s.is(Items.WHEAT), loaves * 3 - wheat);
						if (got.isEmpty()) {
							break;
						}
						wheat += got.getCount();
					}
					int baked = wheat / 3;
					h.carry(new ItemStack(Items.WHEAT, wheat % 3));
					Work.watchOrders(h, store, () -> {
						ItemStack bread = new ItemStack(Items.BREAD, baked);
						store.put(bread);
						h.carry(bread);
					});
				}
			};
		}
		List<BlockPos> places = store.places();
		BlockPos chest = places.isEmpty() ? store.desk : places.get(hand.level.getRandom().nextInt(places.size()));
		return new Chore("count", before(hand.level, chest, store.desk), 200, 4, 0, null) {
			@Override
			boolean ready(Hand h) {
				return h.store() == store;
			}

			@Override
			void finish(Hand h) {
				if (!h.bag().isEmpty()) {
					List<ItemStack> left = new ArrayList<>();
					for (ItemStack stack : h.bag()) {
						ItemStack rest = stack.copy();
						store.put(rest);
						if (!rest.isEmpty()) {
							left.add(rest);
						}
					}
					h.self.setAttached(Work.BAG, List.copyOf(left));
				}
			}
		};
	}
}
