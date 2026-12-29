package net.livingseasons.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.worldgen.WorldgenBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The mine of a village: a square shaft with a stair along its walls, and every twelve blocks a level with a tunnel all around it. It stays
 * below its own plot, 15 blocks wide. Everything here is counted from the middle of the shaft, and turned with the building above it.
 *
 * @param top  the ground in the middle of the shaft
 * @param dug  how much is done: first the layers of the shaft, then the pieces of each level
 */
record Mine(BlockPos top, Rotation rotation, List<Integer> dug) {
	static final Codec<Mine> CODEC = RecordCodecBuilder.create(i -> i.group(
		BlockPos.CODEC.fieldOf("top").forGetter(Mine::top),
		Rotation.CODEC.fieldOf("rotation").forGetter(Mine::rotation),
		Codec.INT.listOf().fieldOf("dug").forGetter(Mine::dug)
	).apply(i, Mine::new));

	/** How far the stair goes down in one round, which is also how far the levels are apart. */
	static final int LOOP = 12;
	/** How far everything reaches from the middle. */
	static final int REACH = 7;
	private static final int DEEPEST = 12;
	/** Blocks of the stair in one round. */
	private static final int ROUND = 16;
	private static final List<List<int[]>> PIECES = pieces();
	/** How many pieces a level has. */
	static final int LEVEL = PIECES.size();

	/** How many levels fit above the bottom of the world. */
	int levels(ServerLevel level) {
		return Math.clamp((top.getY() - level.getMinY() - 10) / LOOP, 0, DEEPEST);
	}

	int dug(int branch) {
		return branch < dug.size() ? dug.get(branch) : 0;
	}

	Mine done(int branch, int count) {
		List<Integer> all = new ArrayList<>(dug);
		while (all.size() <= branch) {
			all.add(0);
		}
		all.set(branch, count);
		return new Mine(top, rotation, List.copyOf(all));
	}

	/** Two levels for each rank, and everything below for a master. */
	static Rank rank(int floor) {
		return Rank.values()[Math.clamp((floor - 1) / 2, 0, 3)];
	}

	/** Whether two mines would get into each other. */
	boolean isNear(Mine other) {
		return Math.abs(top.getX() - other.top.getX()) <= REACH * 2 + 1 && Math.abs(top.getZ() - other.top.getZ()) <= REACH * 2 + 1;
	}

	/** How many levels are finished. */
	int finished() {
		int n = 0;
		while (dug(n + 1) >= LEVEL) {
			n++;
		}
		return n;
	}

	BoundingBox bounds(ServerLevel level) {
		return new BoundingBox(top.getX() - REACH, top.getY() - levels(level) * LOOP - 1, top.getZ() - REACH, top.getX() + REACH, top.getY(), top.getZ() + REACH);
	}

	/** A place in the world. The depth is 0 at the ground. */
	BlockPos at(int x, int z, int depth) {
		return top.offset(new BlockPos(x, -depth, z).rotate(rotation));
	}

	/** The other way round: x, depth and z of a place in the world. */
	private BlockPos local(BlockPos pos) {
		BlockPos p = pos.subtract(top).rotate(switch (rotation) {
			case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
			case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
			default -> rotation;
		});
		return new BlockPos(p.getX(), -p.getY(), p.getZ());
	}

	// --- The stair ---

	/** Where the stair is after so many blocks: x, z and the depth of its block. Every fourth one is a landing in a corner. */
	private static int[] stair(int n) {
		int i = Math.floorMod(n, ROUND), side = i / 4, along = i % 4;
		int[] at = switch (side) {
			case 0 -> new int[] {-2 + along, -2};
			case 1 -> new int[] {2, -2 + along};
			case 2 -> new int[] {2 - along, 2};
			default -> new int[] {-2, 2 - along};
		};
		return new int[] {at[0], at[1], Math.floorDiv(n, ROUND) * LOOP + side * 3 + Math.max(0, along - 1)};
	}

	/** How many steps of the stair are there. */
	int steps() {
		return Math.max(0, lowest(dug(0)));
	}

	Vec3 step(int n) {
		int[] s = stair(n);
		return Vec3.atBottomCenterOf(at(s[0], s[1], s[2] - 1));
	}

	/** The place in front of the first step. */
	Vec3 entrance() {
		return Vec3.atBottomCenterOf(at(-2, -4, -1));
	}

	/** The lowest step that is there when so many layers are done, or -1. */
	private static int lowest(int layers) {
		int n = Math.floorDiv(layers, LOOP) * ROUND + ROUND;
		while (n >= 0 && stair(n)[2] >= layers) {
			n--;
		}
		return n;
	}

	/** What belongs at a place in the shaft. */
	private BlockState shaft(int x, int z, int depth) {
		BlockState air = Blocks.AIR.defaultBlockState();
		if (x == 0 && z == 0) {
			return Blocks.IRON_CHAIN.defaultBlockState();
		}
		boolean ring = Math.max(Math.abs(x), Math.abs(z)) == 2, rail = false;
		for (int i = 0; i < ROUND; i++) {
			int[] s = stair(i);
			boolean landing = i % 4 == 0, here = Math.floorMod(depth, LOOP) == s[2];
			if (ring && s[0] == x && s[1] == z) {
				if (here) {
					return landing ? Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState()
						: Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, new Direction[] {Direction.WEST, Direction.NORTH, Direction.EAST, Direction.SOUTH}[i / 4]);
				}
				return landing && depth > 0 && Math.floorMod(depth - 1, LOOP) == s[2] ? Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true) : air;
			}
			if (!ring && !landing) {
				int side = i / 4;
				int inX = s[0] + (side == 1 ? -1 : side == 3 ? 1 : 0), inZ = s[1] + (side == 0 ? 1 : side == 2 ? -1 : 0);
				if (inX == x && inZ == z) {
					if (here) {
						return Blocks.SPRUCE_PLANKS.defaultBlockState();
					}
					rail |= Math.floorMod(depth + 1, LOOP) == s[2];
				}
			}
		}
		return rail ? Blocks.SPRUCE_FENCE.defaultBlockState() : air;
	}

	// --- The levels ---

	/** The columns of a level, in the order in which they are dug: first the way out of the shaft, then all around. */
	private static List<List<int[]>> pieces() {
		List<List<int[]>> out = new ArrayList<>();
		out.add(List.of(new int[] {-3, -2}, new int[] {-4, -2}));
		List<int[]> around = new ArrayList<>();
		for (int x = -6; x <= 6; x++) {
			for (int z = -6; z <= 6; z++) {
				if (Math.max(Math.abs(x), Math.abs(z)) >= 5) {
					around.add(new int[] {x, z});
				}
			}
		}
		double start = Math.atan2(-2, -5.5) - 0.12;
		around.sort(Comparator.comparingDouble(c -> {
			double a = Math.atan2(c[1], c[0]) - start;
			return a < 0 ? a + Math.PI * 2 : a;
		}));
		for (int i = 0; i < around.size(); i += 4) {
			out.add(List.copyOf(around.subList(i, Math.min(i + 4, around.size()))));
		}
		return List.copyOf(out);
	}

	/** Where someone stands who digs a piece: at the end of the one before. */
	private Vec3 stand(int floor, int piece) {
		if (piece == 0) {
			return step(floor * ROUND);
		}
		int[] to = PIECES.get(piece).getFirst();
		int[] near = PIECES.get(piece - 1).stream().min(Comparator.comparingInt(c -> (c[0] - to[0]) * (c[0] - to[0]) + (c[1] - to[1]) * (c[1] - to[1]))).orElseThrow();
		return Vec3.atBottomCenterOf(at(near[0], near[1], floor * LOOP - 1));
	}

	/** Somewhere in a tunnel that is there already. */
	Vec3 inTunnel(int floor, int piece) {
		int[] c = PIECES.get(piece).getFirst();
		return Vec3.atBottomCenterOf(at(c[0], c[1], floor * LOOP - 1));
	}

	/** The next thing to dig, or null if this branch is done or can't be reached yet. */
	@Nullable Dig next(ServerLevel level, int branch) {
		int levels = levels(level), done = dug(branch);
		if (branch == 0) {
			if (done > levels * LOOP) {
				return null;
			}
			List<BlockPos> cells = new ArrayList<>();
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					// The lowest landing lies on solid ground.
					if (done < levels * LOOP || x == -2 && z == -2) {
						cells.add(at(x, z, done));
					}
				}
			}
			int low = lowest(done);
			return new Dig(0, done, cells, low < 0 ? entrance() : step(low), rank(Math.max(1, (done + LOOP - 1) / LOOP)));
		}
		if (branch > levels || done >= LEVEL || dug(0) <= branch * LOOP) {
			return null;
		}
		List<BlockPos> cells = new ArrayList<>();
		for (int up = 3; up >= 1; up--) {
			for (int[] c : PIECES.get(done)) {
				cells.add(at(c[0], c[1], branch * LOOP - up));
			}
		}
		return new Dig(branch, done, cells, stand(branch, done), rank(branch));
	}

	/**
	 * A piece of rock to take away.
	 *
	 * @param branch 0 for the shaft, or the number of the level
	 * @param stand  where to do it from
	 */
	record Dig(int branch, int count, List<BlockPos> cells, Vec3 stand, Rank from) {
	}

	/** Puts up what belongs where something has just been dug: steps, rails, beams and lights. */
	void furnish(ServerLevel level, Dig dig) {
		if (dig.branch == 0) {
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					BlockPos pos = at(x, z, dig.count);
					if (dig.cells.contains(pos)) {
						put(level, pos, shaft(x, z, dig.count).rotate(rotation));
					}
				}
			}
			return;
		}
		int floor = dig.branch * LOOP;
		for (int[] c : PIECES.get(dig.count)) {
			BlockPos ground = at(c[0], c[1], floor);
			if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)) {
				put(level, ground, rubble(ground));
			}
			boolean alongX = Math.abs(c[1]) >= 5;
			int along = alongX ? c[0] : c[1], side = alongX ? c[1] : c[0];
			if (dig.count == 0 && c[0] == -4) {
				put(level, at(c[0], c[1], floor - 3), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
			}
			if (dig.count == 0 || Math.abs(along) > 4) {
				continue;
			}
			int out = Math.abs(side) == 5 ? 4 : 7;
			if (along == -3 || along == 0 || along == 3) {
				// A beam under the roof, and a post in the wall on both sides.
				Direction.Axis across = alongX ? Direction.Axis.Z : Direction.Axis.X;
				put(level, at(c[0], c[1], floor - 3), Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, across).rotate(rotation));
				for (int up = 1; up <= 3; up++) {
					int wall = Integer.signum(side) * out;
					BlockPos post = alongX ? at(along, wall, floor - up) : at(wall, along, floor - up);
					if (canDig(level, post)) {
						put(level, post, Blocks.SPRUCE_LOG.defaultBlockState());
					}
				}
			} else if (Math.abs(side) == 6 && (along == -1 || along == 2)) {
				Direction in = alongX ? side > 0 ? Direction.NORTH : Direction.SOUTH : side > 0 ? Direction.WEST : Direction.EAST;
				put(level, at(c[0], c[1], floor - 2), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, in).rotate(rotation));
			}
		}
	}

	private static void put(ServerLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_ALL);
	}

	// --- The rock ---

	static BlockState rubble(BlockPos pos) {
		return (pos.getY() < 0 ? Blocks.COBBLED_DEEPSLATE : Blocks.COBBLESTONE).defaultBlockState();
	}

	/** Whether a place is or will be open, so that nobody walls it up. */
	private boolean isOpen(BlockPos pos, int levels) {
		BlockPos p = local(pos);
		int r = Math.max(Math.abs(p.getX()), Math.abs(p.getZ())), depth = p.getY();
		if (r <= 2) {
			return depth <= levels * LOOP;
		}
		int up = Math.floorMod(-depth, LOOP), floor = (depth + up) / LOOP;
		return up >= 1 && up <= 3 && floor >= 1 && floor <= levels && (r == 5 || r == 6 || p.getZ() == -2 && p.getX() < 0 && r <= 4);
	}

	/** Holds back water, lava, sand and whatever lives in the caves, on all sides of a place that was just dug. */
	void seal(ServerLevel level, BlockPos pos) {
		int levels = levels(level);
		for (Direction d : Direction.values()) {
			BlockPos n = pos.relative(d);
			if (n.getY() > top.getY() - 1 || isOpen(n, levels)) {
				// Water in the next piece must not run in before it is dug.
				if (n.getY() < top.getY() && !level.getFluidState(n).isEmpty() && level.getBlockEntity(n) == null) {
					level.setBlock(n, rubble(n), Block.UPDATE_ALL);
				}
				continue;
			}
			BlockState state = level.getBlockState(n);
			if (level.getBlockEntity(n) == null && (!state.getFluidState().isEmpty() || state.getBlock() instanceof FallingBlock || !state.isFaceSturdy(level, n, d.getOpposite()) && state.canBeReplaced())) {
				level.setBlock(n, rubble(n), Block.UPDATE_ALL);
			}
		}
	}

	static boolean canDig(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getDestroySpeed(level, pos) >= 0 && level.getBlockEntity(pos) == null;
	}

	static boolean isOre(BlockState state) {
		return state.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.ORES);
	}

	/** Whether an ore still lies below the plot. */
	boolean covers(BlockPos pos) {
		return pos.getY() < top.getY() && Math.abs(pos.getX() - top.getX()) <= REACH && Math.abs(pos.getZ() - top.getZ()) <= REACH;
	}

	/** @return why there can be no mine here, or null: nobody digs through old tunnels, or through someone's cellar */
	@Nullable String refuse(ServerLevel level) {
		if (levels(level) < 1) {
			return "too_low";
		}
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		BoundingBox b = bounds(level);
		for (int x = b.minX(); x <= b.maxX(); x++) {
			for (int z = b.minZ(); z <= b.maxZ(); z++) {
				for (int y = b.minY(); y <= top.getY() - 2; y++) {
					BlockState state = level.getBlockState(p.set(x, y, z));
					if (state.isAir() || WorldgenBlocks.isNatural(state)) {
						continue;
					}
					if (state.hasBlockEntity() || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_SLABS) || state.is(BlockTags.WOODEN_STAIRS) || state.is(BlockTags.DOORS) || state.is(BlockTags.WOOL) || state.is(BlockTags.STONE_BRICKS)
						|| state.is(BlockTags.RAILS) || state.is(BlockTags.IMPERMEABLE)) {
						return "something_below";
					}
				}
			}
		}
		return null;
	}

	// --- The way ---

	/** Where someone is: how far down the stair, or on which level. */
	private record Spot(int step, int floor) {
		static final Spot OUT = new Spot(-1, 0);

		/** The step to go to first. */
		int stairs() {
			return floor > 0 ? floor * ROUND : step;
		}
	}

	private Spot spot(Vec3 at) {
		BlockPos p = local(BlockPos.containing(at.x, at.y + 0.6, at.z));
		int r = Math.max(Math.abs(p.getX()), Math.abs(p.getZ())), depth = p.getY();
		if (r > REACH || depth < 0) {
			return Spot.OUT;
		}
		if (r > 2) {
			return depth < 3 ? Spot.OUT : new Spot(-1, Math.max(1, Math.round((depth + 1) / (float) LOOP)));
		}
		int best = 0, least = Integer.MAX_VALUE;
		for (int n = Math.max(0, (depth / LOOP - 1) * ROUND); n < (depth / LOOP + 2) * ROUND; n++) {
			int[] s = stair(n);
			int far = Math.abs(s[0] - p.getX()) + Math.abs(s[1] - p.getZ()) + Math.abs(s[2] - 1 - depth) * 2;
			if (far < least) {
				least = far;
				best = n;
			}
		}
		return new Spot(best, 0);
	}

	boolean isInside(Vec3 at) {
		return !spot(at).equals(Spot.OUT);
	}

	/** The next place to walk to. The whole way down is too long for anyone to see at once. */
	Vec3 way(Vec3 from, Vec3 to) {
		Spot a = spot(from), b = spot(to);
		if (a.equals(Spot.OUT) && b.equals(Spot.OUT) || a.floor > 0 && a.floor == b.floor) {
			return to;
		}
		if (a.floor > 0) {
			return step(a.stairs());
		}
		int goal = b.equals(Spot.OUT) ? -1 : b.stairs();
		if (a.equals(Spot.OUT)) {
			return from.distanceToSqr(entrance()) > 6 ? entrance() : step(Math.min(goal, 5));
		}
		if (Math.abs(goal - a.step) <= 6) {
			return b.equals(Spot.OUT) ? a.step <= 1 ? to : entrance() : b.floor > 0 && Math.abs(goal - a.step) > 1 ? step(goal) : to;
		}
		return step(a.step + (goal > a.step ? 6 : -6));
	}

	/** How long the way is, in blocks. */
	double distance(Vec3 from, Vec3 to) {
		Spot a = spot(from), b = spot(to);
		if (a.equals(Spot.OUT) && b.equals(Spot.OUT) || a.floor > 0 && a.floor == b.floor) {
			return from.distanceTo(to);
		}
		double far = Math.abs(Math.max(0, a.stairs()) - Math.max(0, b.stairs())) * 1.1 + (a.floor > 0 ? 8 : 0) + (b.floor > 0 ? 8 : 0);
		return far + (a.equals(Spot.OUT) ? from.distanceTo(entrance()) : b.equals(Spot.OUT) ? to.distanceTo(entrance()) : 0);
	}

	// --- For the page ---

	int depth() {
		return Math.max(0, dug(0) - 1);
	}
}
