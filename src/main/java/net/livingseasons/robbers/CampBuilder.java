package net.livingseasons.robbers;

import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.PersonalChests;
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
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBannerBlock;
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
import net.minecraft.world.level.block.state.properties.Half;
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
	static final int WIDE = 12, BACK = 10, FRONT = 9;
	private static final int UNEVEN = 3, DIG = 5, HEAP = 4;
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

	private static boolean isRoad(BlockState state) {
		return state.is(Blocks.DIRT_PATH) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE) || state.is(BlockTags.PLANKS) || state.is(BlockTags.SLABS) || state.is(BlockTags.STAIRS);
	}

	private static boolean isLand(BlockState state) {
		return state.is(BlockTags.DIRT) || state.is(BlockTags.GRASS_BLOCKS) || state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.TERRACOTTA)
			|| state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.CLAY) || state.is(Blocks.CALCITE)
			|| state.is(Blocks.PACKED_ICE) || state.is(BlockTags.ORES);
	}

	/** Whether something stands here. Trees may grow in between, and the stakes leave gaps for them. */
	private static boolean isUsed(int r, int f) {
		return r >= -10 && r <= -4 && f >= -3 && f <= 3 || Math.abs(r) <= 3 && f >= -8 && f <= 3 || Math.abs(r) <= 2 && f > 3 && f <= FRONT || r >= 5 && r <= 7 && f >= 3 && f <= 5
			|| r >= 5 && r <= 9 && f >= -5 && f <= -1;
	}

	/** The middle of a camp here, once the ground is leveled, or null if there is no room for one. */
	static @Nullable BlockPos site(ServerLevel level, BlockPos center, Direction road) {
		int[] heights = new int[1];
		String wrong = survey(level, center, road, heights);
		return wrong == null ? center.atY(heights[0]) : null;
	}

	/** What is in the way of a camp here, or null. */
	static @Nullable String wrong(ServerLevel level, BlockPos center, Direction road) {
		return survey(level, center, road, new int[1]);
	}

	private static @Nullable String survey(ServerLevel level, BlockPos center, Direction road, int[] height) {
		Direction right = road.getClockWise();
		List<Integer> tops = new ArrayList<>();
		for (int f = -BACK; f <= FRONT; f++) {
			for (int r = -WIDE; r <= WIDE; r++) {
				BlockPos at = center.relative(right, r).relative(road, f);
				if (!level.isLoaded(at)) {
					return "not loaded";
				}
				BlockPos top = ground(level, at.getX(), at.getZ());
				BlockState under = level.getBlockState(top.below());
				if (isRoad(under)) {
					return "road";
				}
				if (!isUsed(r, f)) {
					continue;
				}
				tops.add(top.getY());
				if (!under.getFluidState().isEmpty() || !level.getFluidState(top).isEmpty()) {
					return "water";
				}
				if (!isLand(under)) {
					return under.is(BlockTags.LOGS) ? "tree" : under.getBlock().getDescriptionId();
				}
			}
		}
		tops.sort(null);
		int middle = tops.get(tops.size() / 2);
		height[0] = middle;
		return tops.getLast() - middle > DIG || middle - tops.getFirst() > HEAP ? "slope" : null;
	}

	/** Digs into the slope and heaps up what is missing, so the camp stands on even ground, with a ramp out of the gate. */
	private void even() {
		for (int f = -BACK + 1; f <= FRONT + 5; f++) {
			for (int r = -WIDE + 1; r < WIDE; r++) {
				int out = Math.max(0, f - FRONT);
				// The corners are cut off, as the palisade does.
				if (out > 0 && Math.abs(r) > 2 || out == 0 && f > 5 && Math.abs(r) > 9 + (FRONT - f) || f < -7 && Math.abs(r) > 8 + (f + BACK)) {
					continue;
				}
				BlockPos top = at(r, f);
				BlockState soil = level.getBlockState(top.below());
				int y = Math.clamp(top.getY(), center.getY() - out, center.getY() + out);
				if (!isLand(soil) || Math.abs(top.getY() - y) > DIG + 2) {
					continue;
				}
				if (top.getY() < y) {
					fill(r, f, y);
				} else if (top.getY() > y) {
					clear(top, 2);
					for (BlockPos p = top.below(); p.getY() >= y; p = p.below()) {
						dig(p, Blocks.AIR.defaultBlockState());
					}
					dig(up(r, f, y - 1), soil);
				}
			}
		}
	}

	/** Like set, but it goes through whatever the ground is made of. */
	private void dig(BlockPos pos, BlockState state) {
		BlockState there = level.getBlockState(pos);
		if (level.getBlockEntity(pos) != null || !there.getFluidState().isEmpty()) {
			return;
		}
		placed.put(pos, new Placed(pos, there, state));
		level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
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
		even();
		wear();
		fire();
		chiefsTent();
		wagon();
		tower();
		stash();
		smallTent();
		gate();
		palisade();
		shapes();
		return List.copyOf(placed.values());
	}

	private Direction left() {
		return right.getOpposite();
	}

	private Direction back() {
		return road.getOpposite();
	}

	/** Stairs that are high on one side. */
	private static BlockState stairs(Block block, Direction high, boolean upsideDown) {
		return block.defaultBlockState().setValue(StairBlock.FACING, high).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
	}

	/** A trapdoor that lies flat against something, and shows to one side. */
	private static BlockState shutter(Block block, Direction to) {
		return block.defaultBlockState().setValue(TrapDoorBlock.FACING, to).setValue(TrapDoorBlock.OPEN, true);
	}

	private static BlockState carpet(DyeColor color) {
		return Blocks.CARPET.pick(color).defaultBlockState();
	}

	private static BlockState fence() {
		return Blocks.DARK_OAK_FENCE.defaultBlockState();
	}

	private static BlockState lantern(boolean hanging) {
		return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging);
	}

	private Block pick(Block... blocks) {
		return blocks[random.nextInt(blocks.length)];
	}

	/** Sailcloth: dirty at the hem, bleached at the top. */
	private DyeColor canvas(int up) {
		return up <= 0 ? DyeColor.BROWN : up == 1 || random.nextInt(9) == 0 ? DyeColor.LIGHT_GRAY : DyeColor.WHITE;
	}

	/** Feet and carts have worn the grass down around the fire and out to the gate. */
	private void wear() {
		for (int f = -BACK; f <= FRONT + 12; f++) {
			for (int r = -WIDE; r <= WIDE; r++) {
				double way = f > 0 ? Math.abs(r) / 2.4 : 9, around = Math.hypot(r / 1.25, f + 0.5) / 5.6;
				double worn = Math.min(way, around) + random.nextDouble() * 0.5;
				BlockPos top = at(r, f);
				if (f > FRONT && Math.abs(top.getY() - center.getY()) > UNEVEN + 2) {
					continue;
				}
				if (worn > 1.15 || !level.getBlockState(top.below()).is(BlockTags.GRASS_BLOCKS)) {
					continue;
				}
				Block ground = worn < 0.75 ? pick(Blocks.DIRT_PATH, Blocks.DIRT_PATH, Blocks.DIRT_PATH, Blocks.COARSE_DIRT) : pick(Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.DIRT_PATH);
				for (BlockPos p = top.above(); p.getY() >= top.getY(); p = p.below()) {
					if (!level.getBlockState(p).isAir() && !level.getBlockState(p).is(BlockTags.LEAVES)) {
						set(p, Blocks.AIR.defaultBlockState());
					}
				}
				set(top.below(), ground.defaultBlockState());
			}
		}
	}

	/** A ring of stones, a spit over the flames, and seats all around. */
	private void fire() {
		set(center.below(), Blocks.HAY_BLOCK.defaultBlockState());
		set(center, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true));
		for (int r = -1; r <= 1; r++) {
			for (int f = -1; f <= 1; f++) {
				if (r != 0 && f != 0) {
					set(at(r, f), slab(pick(Blocks.COBBLESTONE_SLAB, Blocks.MOSSY_COBBLESTONE_SLAB, Blocks.ANDESITE_SLAB), false));
				} else if (f != 0) {
					set(at(r, f), pick(Blocks.COBBLESTONE_SLAB, Blocks.ANDESITE_SLAB).defaultBlockState());
				}
			}
		}
		for (int r : new int[]{-1, 1}) {
			for (int up = 0; up < 2; up++) {
				set(center.relative(right, r).above(up), Blocks.SPRUCE_FENCE.defaultBlockState());
			}
		}
		for (int r = -1; r <= 1; r++) {
			set(center.relative(right, r).above(2), Blocks.SPRUCE_FENCE.defaultBlockState());
		}
		set(center.above(), Blocks.IRON_CHAIN.defaultBlockState());
		// A felled trunk, a bench and two stumps.
		for (int r = -1; r <= 1; r++) {
			set(at(r, 3), log(r == 1 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_LOG, right));
		}
		set(at(3, 1), stairs(Blocks.SPRUCE_STAIRS, right, false));
		set(at(3, 0), stairs(Blocks.SPRUCE_STAIRS, right, false));
		set(at(-3, 2), log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.UP));
		set(at(-2, -2), Blocks.CAULDRON.defaultBlockState());
		set(at(3, -2), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
	}

	/** A tall tent of sailcloth over a timber frame, with the chief's seat inside. Its ridge runs from the gable at the fire to the back. */
	private void chiefsTent() {
		int y = level(-10, -4, -3, 3);
		for (int r = -10; r <= -4; r++) {
			for (int f = -3; f <= 3; f++) {
				fill(r, f, y);
				clear(up(r, f, y), 5);
				int side = Math.abs(f);
				boolean timber = r == -10 || r == -4, band = r == -7;
				Direction in = f > 0 ? back() : road;
				if (side == 3) {
					set(up(r, f, y), timber ? log(Blocks.DARK_OAK_LOG, Direction.UP) : Blocks.WOOL.pick(canvas(0)).defaultBlockState());
				}
				if (side > 0) {
					DyeColor color = band ? DyeColor.RED : r == -5 || r == -9 ? DyeColor.BROWN : canvas(4 - side);
					set(up(r, f, y + 4 - side), stairs(timber ? Blocks.DARK_OAK_STAIRS : Blocks.WOOL_STAIRS.pick(color), in, false));
					if (timber && side < 3) {
						// The rafters are as thick as a beam.
						set(up(r, f, y + 3 - side), stairs(Blocks.DARK_OAK_STAIRS, in.getOpposite(), true));
					}
				}
				// The wall at the back, and two flaps drawn aside at the front.
				if (r == -9) {
					for (int up = 0; up < 4 - Math.max(side, 1) + (side == 0 ? 1 : 0); up++) {
						set(up(r, f, y + up), Blocks.WOOL.pick(canvas(up)).defaultBlockState());
					}
				}
				if (r == -5 && side == 2) {
					set(up(r, f, y), Blocks.WOOL.pick(DyeColor.RED).defaultBlockState());
					set(up(r, f, y + 1), Blocks.WOOL.pick(DyeColor.RED).defaultBlockState());
				}
				if (r > -9 && r < -4 && side < 2) {
					set(up(r, f, y), carpet(side == 0 ? DyeColor.RED : DyeColor.BROWN));
				}
			}
		}
		for (int r = -11; r <= -3; r++) {
			set(up(r, 0, y + 4), slab(Blocks.DARK_OAK_SLAB, false));
		}
		set(up(-3, 0, y + 3), lantern(true));
		set(up(-7, 0, y + 3), lantern(true));
		set(up(-8, 0, y), stairs(Blocks.DARK_OAK_STAIRS, left(), false));
		set(up(-8, 1, y), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
		set(up(-8, -1, y), Blocks.BOOKSHELF.defaultBlockState());
		for (int r = -7; r <= -6; r++) {
			set(up(r, 2, y), log(Blocks.HAY_BLOCK, right));
			set(up(r, 2, y + 1), carpet(r == -7 ? DyeColor.WHITE : DyeColor.RED));
		}
		set(up(-7, -2, y), Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
		set(up(-6, -2, y), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, road));
	}

	/** A barred wagon, with the captive inside. */
	private void wagon() {
		int y = level(-3, 3, -8, -3);
		for (int r = -3; r <= 3; r++) {
			for (int f = -8; f <= -4; f++) {
				fill(r, f, y);
				clear(up(r, f, y), 5);
			}
		}
		for (int r = -3; r <= 3; r++) {
			for (int f = -7; f <= -5; f++) {
				boolean end = Math.abs(r) == 3, edge = end || f != -6;
				boolean post = end && f != -6;
				set(up(r, f, y + 1), end ? log(Blocks.STRIPPED_DARK_OAK_LOG, road) : Blocks.SPRUCE_PLANKS.defaultBlockState());
				for (int up = 2; up <= 3; up++) {
					set(up(r, f, y + up), !edge ? Blocks.AIR.defaultBlockState() : post ? log(Blocks.DARK_OAK_LOG, Direction.UP) : Blocks.IRON_BARS.defaultBlockState());
				}
				set(up(r, f, y + 4), f == -6 ? slab(Blocks.DARK_OAK_SLAB, true) : stairs(Blocks.DARK_OAK_STAIRS, f > -6 ? back() : road, false));
				if (f == -6) {
					set(up(r, f, y + 5), slab(Blocks.SPRUCE_SLAB, false));
				}
			}
		}
		// Two axles with a wheel at each end. Four stairs with their corners out make a round one.
		for (int axle : new int[]{-3, 2}) {
			for (int f = -7; f <= -5; f++) {
				set(up(axle == -3 ? -2 : 2, f, y), log(Blocks.STRIPPED_SPRUCE_LOG, road));
			}
			for (int f : new int[]{-8, -4}) {
				for (int up = 0; up < 2; up++) {
					set(up(axle, f, y + up), stairs(Blocks.DARK_OAK_STAIRS, right, up == 0));
					set(up(axle + 1, f, y + up), stairs(Blocks.DARK_OAK_STAIRS, left(), up == 0));
				}
			}
		}
		// Steps up to the door.
		set(up(0, -4, y), Blocks.SPRUCE_PLANKS.defaultBlockState());
		set(up(0, -4, y + 1), stairs(Blocks.SPRUCE_STAIRS, back(), false));
		BlockPos step = at(0, -3);
		if (step.getY() <= y) {
			set(up(0, -3, y), stairs(Blocks.SPRUCE_STAIRS, back(), false));
		}
		set(up(-1, -6, y + 2), carpet(DyeColor.BROWN));
		// The shafts lie on the ground, the horses are long sold.
		for (int f : new int[]{-7, -5}) {
			for (int r = 4; r <= 5; r++) {
				BlockPos p = at(r, f);
				if (isLand(level.getBlockState(p.below()))) {
					set(p, log(Blocks.STRIPPED_SPRUCE_LOG, right));
				}
			}
		}
		set(up(-3, -4, y + 3), shutter(Blocks.SPRUCE_TRAPDOOR, road));
		set(up(3, -4, y + 3), shutter(Blocks.SPRUCE_TRAPDOOR, road));
		cage = up(0, -6, y + 2);
	}

	/** Four braced legs on stone, a platform that sticks out, and a hipped roof. */
	private void tower() {
		int y = level(5, 7, 3, 5);
		for (int r = 4; r <= 8; r++) {
			for (int f = 2; f <= 6; f++) {
				int dr = r - 6, df = f - 4, far = Math.max(Math.abs(dr), Math.abs(df));
				boolean corner = Math.abs(dr) == Math.abs(df);
				Direction in = Math.abs(dr) >= Math.abs(df) ? dr > 0 ? left() : right : df > 0 ? back() : road;
				if (far == 1 && corner) {
					for (BlockPos p = at(r, f); p.getY() < y + 6; p = p.above()) {
						set(p, p.getY() <= y ? pick(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE).defaultBlockState() : log(Blocks.SPRUCE_LOG, Direction.UP));
					}
				} else if (far == 1) {
					// Beams halfway up, and brackets below the platform.
					Direction along = dr == 0 ? right : road;
					set(up(r, f, y + 3), log(Blocks.STRIPPED_SPRUCE_LOG, along));
					set(up(r, f, y + 5), log(Blocks.STRIPPED_SPRUCE_LOG, along));
					set(up(r, f, y + 4), fence());
				}
				// The platform.
				if (far == 2) {
					set(up(r, f, y + 6), stairs(Blocks.SPRUCE_STAIRS, in, true));
					set(up(r, f, y + 7), corner ? log(Blocks.STRIPPED_SPRUCE_LOG, Direction.UP) : fence());
					if (corner) {
						set(up(r, f, y + 8), fence());
						set(up(r, f, y + 9), fence());
					}
					set(up(r, f, y + 10), stairs(Blocks.DARK_OAK_STAIRS, in, false));
				} else if (far == 1) {
					set(up(r, f, y + 6), Blocks.SPRUCE_PLANKS.defaultBlockState());
					set(up(r, f, y + 11), stairs(Blocks.DARK_OAK_STAIRS, in, false));
				}
			}
		}
		set(up(6, 4, y + 11), Blocks.DARK_OAK_PLANKS.defaultBlockState());
		set(up(6, 4, y + 12), slab(Blocks.DARK_OAK_SLAB, false));
		set(up(6, 4, y + 10), Blocks.IRON_CHAIN.defaultBlockState());
		set(up(6, 4, y + 9), lantern(true));
		// The ladder goes up inside, along a pole at the back.
		for (BlockPos p = at(6, 5); p.getY() < y + 6; p = p.above()) {
			set(p, log(Blocks.STRIPPED_SPRUCE_LOG, Direction.UP));
		}
		set(up(6, 5, y + 6), Blocks.SPRUCE_PLANKS.defaultBlockState());
		for (BlockPos p = at(6, 4); p.getY() < y + 7; p = p.above()) {
			set(p, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, back()));
		}
		set(up(7, 5, y + 7), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
		flag(up(6, 7, y + 7), road);
		watch = up(5, 4, y + 7);
	}

	/** What they took from others, under a cloth that slopes away from the fire. */
	private void stash() {
		int y = level(5, 9, -5, -1);
		for (int r = 5; r <= 9; r++) {
			for (int f = -5; f <= -1; f++) {
				fill(r, f, y);
				clear(up(r, f, y), 4);
				boolean edge = f == -5 || f == -1;
				DyeColor color = edge ? DyeColor.BROWN : canvas(r < 7 ? 2 : 1);
				set(up(r, f, y + (r <= 6 ? 3 : 2)), slab(Blocks.WOOL_SLAB.pick(color), r == 5 || r == 7));
				if (edge && (r == 5 || r == 9)) {
					for (int up = 0; up < (r == 5 ? 3 : 2); up++) {
						set(up(r, f, y + up), fence());
					}
				}
			}
		}
		Direction open = left();
		BlockPos chest = up(7, -3, y);
		set(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, open));
		RandomizableContainer.setBlockEntityLootTable(level, random, chest, LOOT);
		set(up(6, -3, y), carpet(DyeColor.BROWN));
		set(up(7, -4, y), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, open));
		set(up(8, -4, y), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
		set(up(8, -4, y + 1), Blocks.DECORATED_POT.defaultBlockState());
		set(up(7, -5, y), log(Blocks.HAY_BLOCK, road));
		set(up(8, -5, y), log(Blocks.HAY_BLOCK, Direction.UP));
		set(up(8, -5, y + 1), log(Blocks.HAY_BLOCK, right));
		set(up(8, -3, y), Blocks.SPRUCE_PLANKS.defaultBlockState());
		set(up(8, -2, y), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, open));
		set(up(8, -2, y + 1), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, open));
		set(up(7, -1, y), Blocks.DECORATED_POT.defaultBlockState());
		set(up(7, -2, y), Blocks.COMPOSTER.defaultBlockState());
		set(up(5, -3, y + 2), lantern(true));
	}

	/** A low tent for the others, where there is room for it. */
	private void smallTent() {
		if (!isFree(-8, -4, 5, 8)) {
			return;
		}
		int y = level(-8, -4, 5, 8);
		for (int r = -8; r <= -4; r++) {
			for (int f = 5; f <= 8; f++) {
				fill(r, f, y);
				clear(up(r, f, y), 3);
				boolean front = f < 7, eave = f == 5 || f == 8, timber = r == -4 || r == -8;
				Direction in = front ? road : back();
				Block block = timber ? Blocks.SPRUCE_STAIRS : Blocks.WOOL_STAIRS.pick(r == -6 ? DyeColor.GRAY : DyeColor.BROWN);
				if (eave) {
					set(up(r, f, y), stairs(block, in, false));
				} else {
					set(up(r, f, y + 1), stairs(block, in, false));
					if (r == -7) {
						set(up(r, f, y), Blocks.WOOL.pick(DyeColor.BROWN).defaultBlockState());
					} else if (r > -7) {
						set(up(r, f, y), carpet(f == 6 ? DyeColor.GRAY : DyeColor.BROWN));
					}
				}
			}
		}
	}

	/** Two tall posts with a beam, skulls and the flags of the gang. */
	private void gate() {
		if (!isFree(-3, -3, FRONT, FRONT) || !isFree(3, 3, FRONT, FRONT)) {
			return;
		}
		int y = Math.max(at(-3, FRONT).getY(), at(3, FRONT).getY());
		for (int r : new int[]{-3, 3}) {
			for (BlockPos p = at(r, FRONT); p.getY() < y + 5; p = p.above()) {
				set(p, p.getY() == y ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : log(Blocks.DARK_OAK_LOG, Direction.UP));
			}
			set(up(r, FRONT, y + 5), Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, facing(road)));
			// Struts below the beam.
			set(up(r > 0 ? r - 1 : r + 1, FRONT, y + 3), stairs(Blocks.DARK_OAK_STAIRS, r > 0 ? right : left(), true));
			flag(up(r, FRONT + 1, y + 3), road);
		}
		for (int r = -4; r <= 4; r++) {
			if (Math.abs(r) != 3) {
				set(up(r, FRONT, y + 4), log(Blocks.DARK_OAK_LOG, right));
			}
		}
		for (int r : new int[]{-1, 1}) {
			set(up(r, FRONT, y + 3), Blocks.IRON_CHAIN.defaultBlockState());
			set(up(r, FRONT, y + 2), lantern(true));
		}
	}

	/** Sharpened trunks around the back and the sides, with gaps for trees. */
	private void palisade() {
		int[][] corners = {{-4, FRONT}, {-9, FRONT}, {-12, 5}, {-12, -7}, {-8, -10}, {8, -10}, {12, -6}, {12, 5}, {9, FRONT}, {4, FRONT}};
		int last = 0;
		for (int i = 0; i + 1 < corners.length; i++) {
			int[] a = corners[i], b = corners[i + 1];
			int steps = Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1]));
			for (int s = i == 0 ? 0 : 1; s <= steps; s++) {
				int r = Math.round(a[0] + (b[0] - a[0]) * (float) s / steps), f = Math.round(a[1] + (b[1] - a[1]) * (float) s / steps);
				BlockPos foot = at(r, f);
				if (!isLand(level.getBlockState(foot.below())) || Math.abs(foot.getY() - center.getY()) > UNEVEN + 2 || !level.getFluidState(foot).isEmpty() || placed.containsKey(foot)) {
					continue;
				}
				// Never two of the same height side by side.
				int high = 2 + random.nextInt(3);
				if (high == last) {
					high = high == 4 ? 2 : high + 1;
				}
				last = high;
				Block trunk = random.nextInt(5) == 0 ? Blocks.STRIPPED_SPRUCE_LOG : random.nextInt(4) == 0 ? Blocks.DARK_OAK_LOG : Blocks.SPRUCE_LOG;
				for (int up = 0; up < high; up++) {
					set(foot.above(up), log(trunk, Direction.UP));
				}
				set(foot.above(high), (trunk == Blocks.DARK_OAK_LOG ? Blocks.DARK_OAK_FENCE : Blocks.SPRUCE_FENCE).defaultBlockState());
			}
		}
	}

	private boolean isFree(int r0, int r1, int f0, int f1) {
		int low = center.getY(), high = low;
		for (int r = r0; r <= r1; r++) {
			for (int f = f0; f <= f1; f++) {
				BlockPos top = at(r, f);
				low = Math.min(low, top.getY());
				high = Math.max(high, top.getY());
				if (!isLand(level.getBlockState(top.below())) || !level.getFluidState(top).isEmpty()) {
					return false;
				}
			}
		}
		return high - low <= UNEVEN;
	}

	/** Takes plants and leaves out of a room. */
	private void clear(BlockPos from, int high) {
		for (int up = 0; up < high; up++) {
			BlockPos pos = from.above(up);
			if (!level.getBlockState(pos).isAir() && isLoose(level.getBlockState(pos))) {
				set(pos, Blocks.AIR.defaultBlockState());
			}
		}
	}

	private static int facing(Direction side) {
		return Math.floorMod(Math.round(side.toYRot() / 22.5f), 16);
	}

	/** Black, with a skull over red points. It hangs on whatever is behind it. */
	private void flag(BlockPos pos, Direction side) {
		set(pos, Blocks.WALL_BANNER.pick(DyeColor.BLACK).defaultBlockState().setValue(WallBannerBlock.FACING, side));
		var patterns = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
		ItemStack stack = new ItemStack(Blocks.BANNER.pick(DyeColor.BLACK));
		BannerPatternLayers.Builder layers = new BannerPatternLayers.Builder().addIfRegistered(patterns, BannerPatterns.SKULL, DyeColor.WHITE).addIfRegistered(patterns, BannerPatterns.TRIANGLES_BOTTOM, DyeColor.RED);
		stack.set(DataComponents.BANNER_PATTERNS, layers.build());
		BlockEntity entity = level.getBlockEntity(pos);
		if (entity != null) {
			entity.applyComponentsFromItemStack(stack);
			entity.setChanged();
			level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), Block.UPDATE_CLIENTS);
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
			if (!isStill(now, p.after()) && !now.is(p.before().getBlock()) && !isLoose(now) && !isLand(now)) {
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
			BlockState now = level.getBlockState(p.pos());
			if (isStill(now, p.after()) && !now.is(p.before().getBlock())) {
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

	/** Grass and dirt turn into each other by themselves, and Lootr turns the chest into its own. */
	private static boolean isStill(BlockState now, BlockState after) {
		return now.is(after.getBlock()) || PersonalChests.is(now) && after.hasBlockEntity() || isSoil(now) && isSoil(after);
	}

	private static boolean isSoil(BlockState state) {
		return state.is(BlockTags.GRASS_BLOCKS) || state.is(Blocks.DIRT) || state.is(Blocks.DIRT_PATH);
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
