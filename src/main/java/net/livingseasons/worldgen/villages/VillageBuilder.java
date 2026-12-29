package net.livingseasons.worldgen.villages;

import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.worldgen.WorldgenBlocks;
import net.livingseasons.worldgen.villages.Buildings.Design;
import net.livingseasons.worldgen.villages.Buildings.Kind;
import net.livingseasons.worldgen.villages.Homes.Trade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Puts one of our buildings into a village that is there already, in the style of its houses. */
public final class VillageBuilder {
	/** How much the ground may rise and fall under a building. */
	private static final int UNEVEN = 3;

	/** What can be put up, and where someone stands in front of it, as counted in its drawing. */
	public enum What {
		STOREHOUSE(Kind.STORE, 4, -2), MINE(Kind.MINE, 3, 0), SMITHY(Kind.SMITHY, 4, -2);

		private final Kind kind;
		private final int x, z;

		What(Kind kind, int x, int z) {
			this.kind = kind;
			this.x = x;
			this.z = z;
		}
	}

	/** A building in its place. */
	private record Placed(HousePlan plan, HouseStyle look, BlockPos origin, Rotation rotation) {
		BlockPos turned(BlockPos pos) {
			return origin.offset(HousePlan.turn(pos, rotation, false));
		}
	}

	private VillageBuilder() {
	}

	/** The style of a village's houses, or for villages that are not ours, the style of the land. */
	private static String style(ServerLevel level, @Nullable Town town, BlockPos pos) {
		String style = town == null ? null : Towns.style(level, town);
		return style != null ? style : VillageStyles.nameFor(level.getBiome(pos));
	}

	private static Placed place(ServerLevel level, What what, @Nullable Town town, BlockPos front, Direction ahead) {
		String style = style(level, town, front);
		HousePlan plan = Buildings.get(new Design(what.kind, Trade.NONE, style, town == null ? 1 : town.id().hashCode()));
		// Its door is to the north, and shall look at whoever builds it.
		Rotation rotation = rotation(ahead);
		int ground = ground(level, front.getX(), front.getZ());
		BlockPos door = HousePlan.turn(new BlockPos(what.x, 0, what.z), rotation, false);
		return new Placed(plan, VillageStyles.get(style), new BlockPos(front.getX() - door.getX(), ground + 1, front.getZ() - door.getZ()), rotation);
	}

	/** How a building is turned for someone who looks this way. */
	public static Rotation rotation(Direction ahead) {
		return switch (ahead) {
			case NORTH -> Rotation.CLOCKWISE_180;
			case EAST -> Rotation.COUNTERCLOCKWISE_90;
			case WEST -> Rotation.CLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	/** The ground in the middle of the shaft of a mine that is put up from here. */
	public static BlockPos shaft(ServerLevel level, @Nullable Town town, BlockPos front, Direction ahead) {
		return place(level, What.MINE, town, front, ahead).turned(new BlockPos(5, -1, 5));
	}

	/** The height of the ground, below plants and trees. */
	private static int ground(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)).mutable().move(Direction.DOWN);
		while (p.getY() > level.getMinY() && (level.getBlockState(p).is(BlockTags.LOGS) || level.getBlockState(p).is(BlockTags.LEAVES) || level.getBlockState(p).canBeReplaced() && level.getFluidState(p).isEmpty())) {
			p.move(Direction.DOWN);
		}
		return p.getY();
	}

	/** @return why a building can't stand here, or null if it can */
	public static @Nullable String refuse(ServerLevel level, What what, @Nullable Town town, BlockPos front, Direction ahead) {
		Placed house = place(level, what, town, front, ahead);
		int floor = house.origin.getY() - 1;
		for (BlockPos foot : house.plan.feet) {
			BlockPos at = house.turned(foot);
			if (!level.isLoaded(at)) {
				return "far";
			}
			int ground = ground(level, at.getX(), at.getZ());
			if (!level.getFluidState(new BlockPos(at.getX(), ground, at.getZ())).isEmpty()) {
				return "water";
			}
			if (Math.abs(ground - floor) > UNEVEN) {
				return "uneven";
			}
		}
		for (Map.Entry<BlockPos, BlockState> e : house.plan.blocks().entrySet()) {
			BlockPos at = house.turned(e.getKey());
			BlockState there = level.getBlockState(at);
			if (level.getBlockEntity(at) != null || !(there.isAir() || there.canBeReplaced() || there.is(BlockTags.LEAVES) || there.is(BlockTags.LOGS) || there.is(BlockTags.DIRT) || there.is(BlockTags.GRASS_BLOCKS)
				|| there.is(BlockTags.FLOWERS) || WorldgenBlocks.isNatural(there) || there.is(Blocks.DIRT_PATH))) {
				return "in_the_way";
			}
			if (there.is(BlockTags.LOGS) && Towns.inHouse(level, at)) {
				return "in_the_way";
			}
		}
		return null;
	}

	/** Builds it with its door at this place. @return where its desk or its post stands */
	public static BlockPos build(ServerLevel level, What what, @Nullable Town town, BlockPos front, Direction ahead) {
		Placed house = place(level, what, town, front, ahead);
		int top = house.plan.bounds()[4];
		for (BlockPos foot : house.plan.feet) {
			BlockPos.MutableBlockPos p = house.turned(foot).mutable();
			for (int y = 0; y <= top + 1; y++) {
				if (!level.getBlockState(p).isAir()) {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				}
				p.move(Direction.UP);
			}
			p.set(house.turned(foot)).move(Direction.DOWN);
			while (p.getY() > house.origin.getY() - 12 && !level.getBlockState(p).isFaceSturdy(level, p, Direction.UP)) {
				level.setBlock(p, house.look.foot().at(house.plan.patch(foot.getX(), -1, foot.getZ(), 1)), Block.UPDATE_ALL);
				p.move(Direction.DOWN);
			}
		}
		BlockPos[] key = {house.origin};
		List<Map.Entry<BlockPos, BlockState>> hanging = new ArrayList<>();
		house.plan.each(house.origin, house.rotation, false, (pos, state) -> {
			if (state.isAir()) {
				if (!level.getBlockState(pos).isAir()) {
					level.setBlock(pos, state, Block.UPDATE_ALL);
				}
			} else if (state.isSolidRender()) {
				level.setBlock(pos, state, Block.UPDATE_ALL);
			} else {
				hanging.add(Map.entry(pos, state));
			}
			if (state.is(net.livingseasons.work.Work.DESK) || state.is(net.livingseasons.work.Work.POST)) {
				key[0] = pos;
			}
		});
		// Once the walls stand. The drawing knows the shapes of all blocks, so they don't look at their neighbors yet.
		hanging.forEach(e -> level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
		hanging.forEach(e -> level.setBlock(e.getKey(), Block.updateFromNeighbourShapes(level.getBlockState(e.getKey()), level, e.getKey()), Block.UPDATE_CLIENTS));
		return key[0];
	}
}
