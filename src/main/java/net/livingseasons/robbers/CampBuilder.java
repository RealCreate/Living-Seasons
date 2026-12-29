package net.livingseasons.robbers;

import net.livingseasons.LivingSeasons;
import net.livingseasons.robbers.Camp.Placed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Puts up a camp and takes it down again. Places in it are given as steps to the right and steps toward the road, from the fire.
 * It only stands on untouched ground, and remembers every block it replaced.
 */
final class CampBuilder {
	static final int WIDE = 9, BACK = 9, FRONT = 6;
	private static final int UNEVEN = 4;
	static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("chests/robber_camp"));

	private final ServerLevel level;
	private final BlockPos center;
	private final Direction road, right;
	private final RandomSource random;
	private final Map<BlockPos, Placed> placed = new LinkedHashMap<>();

	/** Where the captive stands, and the archer who keeps watch. */
	BlockPos cage, watch;

	CampBuilder(ServerLevel level, BlockPos center, Direction road, RandomSource random) {
		this.level = level;
		this.center = center;
		this.road = road;
		this.right = road.getClockWise();
		this.random = random;
	}

	// --- The place ---

	/** The first free block above the ground. Plants and snow don't count. */
	static BlockPos ground(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)).mutable();
		while (pos.getY() > level.getMinY() && isLoose(level.getBlockState(pos.below()))) {
			pos.move(Direction.DOWN);
		}
		return pos.immutable();
	}

	private static boolean isLoose(BlockState state) {
		return state.getFluidState().isEmpty() && (state.canBeReplaced() || state.is(Blocks.SNOW) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.LEAVES) || state.is(net.livingseasons.block.ModBlocks.LEAF_PILE));
	}

	private static boolean isLand(BlockState state) {
		return state.is(BlockTags.DIRT) || state.is(BlockTags.GRASS_BLOCKS) || state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.TERRACOTTA)
			|| state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.CLAY) || state.is(Blocks.CALCITE);
	}

	/** Whether a camp fits here: even, dry, untouched, and without trees. */
	static boolean fits(ServerLevel level, BlockPos center, Direction road) {
		return wrong(level, center, road) == null;
	}

	/** Whether something stands here. Trees may grow in between, and the stakes leave gaps for them. */
	private static boolean isUsed(int r, int f) {
		return r >= -8 && r <= -3 && f >= -3 && f <= 3 || Math.abs(r) <= 1 && f >= -7 && f <= -4 || r >= 5 && r <= 7 && f >= 1 && f <= 4
			|| r >= 4 && r <= 8 && f >= -5 && f <= -2 || Math.abs(r) <= 2 && f >= -1 && f <= 3 || f == 5 && (r == -4 || r == 2);
	}

	/** What is in the way of a camp here, or null. */
	static @Nullable String wrong(ServerLevel level, BlockPos center, Direction road) {
		Direction right = road.getClockWise();
		int low = center.getY(), high = low;
		for (int f = -BACK; f <= FRONT; f++) {
			for (int r = -WIDE; r <= WIDE; r++) {
				if (!isUsed(r, f)) {
					continue;
				}
				BlockPos at = center.relative(right, r).relative(road, f);
				if (!level.isLoaded(at)) {
					return "not loaded";
				}
				BlockPos top = ground(level, at.getX(), at.getZ());
				low = Math.min(low, top.getY());
				high = Math.max(high, top.getY());
				BlockState under = level.getBlockState(top.below());
				if (!under.getFluidState().isEmpty() || !level.getFluidState(top).isEmpty()) {
					return "water";
				}
				if (!isLand(under)) {
					return under.is(BlockTags.LOGS) ? "tree" : under.getBlock().getDescriptionId();
				}
				if (high - low > UNEVEN) {
					return "slope";
				}
			}
		}
		return null;
	}

	private BlockPos at(int r, int f) {
		BlockPos at = center.relative(right, r).relative(road, f);
		return ground(level, at.getX(), at.getZ());
	}

	// --- Building ---

	private void set(BlockPos pos, BlockState state) {
		BlockState there = level.getBlockState(pos);
		Placed old = placed.get(pos);
		if (old == null && !isLoose(there) && !isLand(there)) {
			return;
		}
		pos = pos.immutable();
		// Grass turns to dirt under a block, so it is remembered as well.
		BlockPos below = pos.below();
		BlockState soil = level.getBlockState(below);
		if (soil.is(BlockTags.GRASS_BLOCKS) && !placed.containsKey(below) && !state.isAir()) {
			placed.put(below, new Placed(below, soil, Blocks.DIRT.defaultBlockState()));
		}
		placed.put(pos, new Placed(pos, old == null ? there : old.before(), state));
		level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
	}

	private static BlockState log(Block block, Direction along) {
		return block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, along.getAxis());
	}

	private static BlockState slab(Block block, boolean top) {
		return block.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
	}

	/** The highest ground under a part of the camp, and all of it filled up to there. */
	private int level(int r0, int r1, int f0, int f1) {
		int y = level.getMinY();
		for (int r = r0; r <= r1; r++) {
			for (int f = f0; f <= f1; f++) {
				y = Math.max(y, at(r, f).getY());
			}
		}
		return y;
	}

	private void fill(int r, int f, int y) {
		BlockPos top = at(r, f);
		BlockState soil = level.getBlockState(top.below());
		BlockState under = soil.is(BlockTags.GRASS_BLOCKS) ? Blocks.DIRT.defaultBlockState() : soil;
		for (BlockPos p = top; p.getY() < y; p = p.above()) {
			set(p, p.getY() == y - 1 ? soil : under);
		}
	}

	private BlockPos up(int r, int f, int y) {
		return center.relative(right, r).relative(road, f).atY(y);
	}

	List<Placed> build() {
		set(center.below(), Blocks.HAY_BLOCK.defaultBlockState());
		set(center, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true));
		tent();
		cage();
		tower();
		stash();
		// Logs to sit on.
		for (int i = -1; i <= 1; i++) {
			set(at(i, 3), log(Blocks.STRIPPED_SPRUCE_LOG, right));
		}
		set(at(-2, 1), Blocks.CAULDRON.defaultBlockState());
		stakes(-8, -4, -8);
		stakes(3, 8, -8);
		stakes(-9, -9, -6);
		stakes(9, 9, -7);
		banner(at(-4, 5));
		banner(at(2, 5));
		shapes();
		return List.copyOf(placed.values());
	}

	/** Patched cloth over a ridge pole, open toward the fire. */
	private void tent() {
		int y = level(-8, -4, -3, 3);
		Block[] cloth = {Blocks.WOOL.pick(DyeColor.BROWN), Blocks.WOOL.pick(DyeColor.GRAY), Blocks.WOOL.pick(DyeColor.BROWN), Blocks.WOOL.pick(DyeColor.GREEN)};
		Block[] steps = {Blocks.WOOL_STAIRS.pick(DyeColor.BROWN), Blocks.WOOL_STAIRS.pick(DyeColor.GRAY), Blocks.WOOL_STAIRS.pick(DyeColor.BROWN), Blocks.WOOL_STAIRS.pick(DyeColor.GREEN)};
		for (int r = -8; r <= -4; r++) {
			for (int f = -3; f <= 3; f++) {
				fill(r, f, y);
				int patch = Math.floorMod(r * 5 + f * 3 + random.nextInt(2), 4), side = Math.abs(f);
				for (int up = 0; up <= 3; up++) {
					BlockPos pos = up(r, f, y + up);
					if (up == 3 - side && side > 0) {
						// Stairs that climb toward the ridge.
						set(pos, steps[patch].defaultBlockState().setValue(StairBlock.FACING, f > 0 ? road.getOpposite() : road));
					} else if (up == 3 && side == 0) {
						set(pos, slab(Blocks.WOOL_SLAB.pick(patch == 1 ? DyeColor.GRAY : DyeColor.BROWN), false));
					} else if (r == -8 && up < 3 - side) {
						set(pos, cloth[patch].defaultBlockState());
					} else if (up < 3 - side) {
						if (!level.getBlockState(pos).isAir()) {
							set(pos, Blocks.AIR.defaultBlockState());
						}
					}
				}
			}
		}
		// The ridge pole sticks out in front, on two posts.
		BlockPos pole = at(-3, 0);
		for (BlockPos p = pole; p.getY() < Math.max(y, pole.getY()) + 3; p = p.above()) {
			set(p, Blocks.SPRUCE_FENCE.defaultBlockState());
		}
		for (int f : new int[]{-1, 1}) {
			set(up(-6, f, y), Blocks.CARPET.pick(f > 0 ? DyeColor.RED : DyeColor.LIGHT_GRAY).defaultBlockState());
			set(up(-7, f, y), Blocks.CARPET.pick(DyeColor.WHITE).defaultBlockState());
		}
		set(up(-7, 0, y), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
		set(up(-6, 0, y + 2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	private void cage() {
		int y = level(-1, 1, -7, -5);
		for (int r = -1; r <= 1; r++) {
			for (int f = -7; f <= -5; f++) {
				fill(r, f, y);
				boolean post = r != 0 && f != -6, middle = r == 0 && f == -6;
				set(up(r, f, y), Blocks.SPRUCE_PLANKS.defaultBlockState());
				for (int up = 1; up <= 2; up++) {
					set(up(r, f, y + up), middle ? Blocks.AIR.defaultBlockState() : post ? Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState() : Blocks.IRON_BARS.defaultBlockState());
				}
				set(up(r, f, y + 3), middle ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : slab(Blocks.DARK_OAK_SLAB, false));
			}
		}
		set(up(0, -4, y), Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, road.getOpposite()));
		cage = up(0, -6, y + 1);
	}

	private void tower() {
		int y = level(5, 7, 2, 4), footing = at(6, 2).getY();
		BlockPos foot = at(6, 1);
		for (int r = 5; r <= 7; r++) {
			for (int f = 2; f <= 4; f++) {
				boolean post = r != 6 && f != 3;
				if (post) {
					for (BlockPos p = at(r, f); p.getY() < y + 4; p = p.above()) {
						set(p, log(Blocks.SPRUCE_LOG, Direction.UP));
					}
				}
				set(up(r, f, y + 4), Blocks.SPRUCE_PLANKS.defaultBlockState());
				if (r != 6 || f != 3) {
					boolean ladder = r == 6 && f == 2;
					if (!ladder) {
						set(up(r, f, y + 5), Blocks.SPRUCE_FENCE.defaultBlockState());
					}
				}
				if (post) {
					set(up(r, f, y + 6), Blocks.SPRUCE_FENCE.defaultBlockState());
				}
				set(up(r, f, y + 7), slab(Blocks.WOOL_SLAB.pick((r + f) % 2 == 0 ? DyeColor.BROWN : DyeColor.GRAY), false));
			}
		}
		// The ladder, with logs behind it.
		for (BlockPos p = up(6, 2, footing); p.getY() < y + 4; p = p.above()) {
			set(p, log(Blocks.SPRUCE_LOG, Direction.UP));
		}
		for (BlockPos p = foot; p.getY() < y + 5; p = p.above()) {
			set(p, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, road.getOpposite()));
		}
		set(up(6, 3, y + 6), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		watch = up(6, 3, y + 5);
	}

	/** What they took from others, under a cloth on posts. */
	private void stash() {
		int y = level(4, 8, -5, -2);
		for (int r = 4; r <= 8; r++) {
			for (int f = -5; f <= -2; f++) {
				fill(r, f, y);
				boolean post = (r == 4 || r == 8) && (f == -5 || f == -2);
				for (int up = 0; post && up < 3; up++) {
					set(up(r, f, y + up), Blocks.SPRUCE_FENCE.defaultBlockState());
				}
				set(up(r, f, y + 3), slab(Blocks.WOOL_SLAB.pick(f % 2 == 0 ? DyeColor.RED : DyeColor.LIGHT_GRAY), false));
			}
		}
		Direction open = right.getOpposite();
		BlockPos chest = up(6, -4, y);
		set(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, road));
		RandomizableContainer.setBlockEntityLootTable(level, random, chest, LOOT);
		set(up(5, -5, y), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, open));
		set(up(5, -4, y), Blocks.HAY_BLOCK.defaultBlockState());
		set(up(7, -5, y), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
		set(up(7, -5, y + 1), Blocks.DECORATED_POT.defaultBlockState());
		set(up(7, -4, y), log(Blocks.HAY_BLOCK, right));
		set(up(8, -4, y), Blocks.WOOL.pick(DyeColor.BLUE).defaultBlockState());
		set(up(8, -3, y), Blocks.DECORATED_POT.defaultBlockState());
	}

	private void stakes(int r0, int r1, int f) {
		for (int r = r0; r <= r1; r++) {
			BlockPos foot = at(r, f);
			if (!isLand(level.getBlockState(foot.below())) || Math.abs(foot.getY() - center.getY()) > UNEVEN) {
				continue;
			}
			int high = 2 + random.nextInt(2);
			for (int up = 0; up < high; up++) {
				set(foot.above(up), log(random.nextInt(4) == 0 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_LOG, Direction.UP));
			}
			set(foot.above(high), Blocks.SPRUCE_FENCE.defaultBlockState());
		}
	}

	/** Black, with a skull over crossed bones. */
	private void banner(BlockPos foot) {
		set(foot, Blocks.SPRUCE_FENCE.defaultBlockState());
		set(foot.above(), Blocks.SPRUCE_FENCE.defaultBlockState());
		BlockPos top = foot.above(2);
		Block block = Blocks.BANNER.pick(DyeColor.BLACK);
		set(top, block.defaultBlockState().setValue(BannerBlock.ROTATION, Math.floorMod(Math.round(road.toYRot() / 22.5f), 16)));
		var patterns = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
		ItemStack stack = new ItemStack(block);
		stack.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers.Builder().addIfRegistered(patterns, BannerPatterns.SKULL, DyeColor.WHITE)
			.addIfRegistered(patterns, BannerPatterns.TRIANGLES_BOTTOM, DyeColor.RED).build());
		BlockEntity entity = level.getBlockEntity(top);
		if (entity != null) {
			entity.applyComponentsFromItemStack(stack);
			entity.setChanged();
			level.sendBlockUpdated(top, block.defaultBlockState(), level.getBlockState(top), Block.UPDATE_CLIENTS);
		}
	}

	/** Bars, fences and stairs join their neighbors. */
	private void shapes() {
		for (Placed p : List.copyOf(placed.values())) {
			if (p.after().getBlock() instanceof CrossCollisionBlock || p.after().getBlock() instanceof StairBlock) {
				BlockState joined = Block.updateFromNeighbourShapes(p.after(), level, p.pos());
				if (!joined.isAir()) {
					set(p.pos(), joined);
				}
			}
		}
	}

	// --- Afterwards ---

	/** Opens the front of the cage. */
	static void open(ServerLevel level, Camp camp) {
		for (Placed p : camp.blocks) {
			if (p.after().is(Blocks.IRON_BARS) && level.getBlockState(p.pos()).is(Blocks.IRON_BARS) && isFront(camp, p.pos())) {
				level.setBlock(p.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
	}

	private static boolean isFront(Camp camp, BlockPos pos) {
		BlockPos front = camp.center.relative(camp.road, -5);
		return front.getX() == pos.getX() && front.getZ() == pos.getZ();
	}

	/** Whether someone has made this place their own: built in it, or left things in its chests. */
	static boolean isTaken(ServerLevel level, Camp camp) {
		int changed = 0;
		for (Placed p : camp.blocks) {
			BlockState now = level.getBlockState(p.pos());
			if (level.getBlockEntity(p.pos()) instanceof Container box && !(box instanceof RandomizableContainer r && r.getLootTable() != null) && !box.isEmpty()) {
				return true;
			}
			if (!now.is(p.after().getBlock()) && !now.is(p.before().getBlock()) && !isLoose(now) && !isLand(now)) {
				changed++;
			}
		}
		return changed > 0;
	}

	/** Leaves the land as it was. Whatever is no longer from the camp stays. */
	static void remove(ServerLevel level, Camp camp) {
		List<Placed> all = new ArrayList<>(camp.blocks);
		all.sort((a, b) -> Integer.compare(b.pos().getY(), a.pos().getY()));
		int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
		// Everything that stands on something first, or it would drop.
		for (Placed p : all) {
			if (isStill(level.getBlockState(p.pos()), p.after()) && !p.before().is(p.after().getBlock())) {
				clear(level.getBlockEntity(p.pos()));
				level.setBlock(p.pos(), Blocks.AIR.defaultBlockState(), flags);
			}
		}
		for (Placed p : all.reversed()) {
			if (level.getBlockState(p.pos()).isAir() && (isLand(p.before()) || p.before().isAir() || p.before().canSurvive(level, p.pos()))) {
				level.setBlock(p.pos(), p.before(), flags);
			}
		}
	}

	/** Grass and dirt turn into each other by themselves. */
	private static boolean isStill(BlockState now, BlockState after) {
		return now.is(after.getBlock()) || isSoil(now) && isSoil(after);
	}

	private static boolean isSoil(BlockState state) {
		return state.is(BlockTags.GRASS_BLOCKS) || state.is(Blocks.DIRT);
	}

	private static void clear(@Nullable BlockEntity entity) {
		if (entity instanceof RandomizableContainer box) {
			box.setLootTable(null);
		}
		if (entity instanceof Container box) {
			box.clearContent();
		}
	}
}
