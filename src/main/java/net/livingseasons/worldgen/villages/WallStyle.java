package net.livingseasons.worldgen.villages;

import net.livingseasons.worldgen.villages.HouseStyle.Mix;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

/** What the wall around a village is made of: the wood, the stone and the colors of its houses. */
public final class WallStyle {
	private final HouseStyle look;
	private final Block rockStairs, rockSlab;

	private WallStyle(HouseStyle look) {
		this.look = look;
		rockStairs = look.lintel();
		rockSlab = look.lintelSlab();
	}

	/** By the name of a style, see {@link Blueprint#style}. */
	public static WallStyle of(String style) {
		return new WallStyle(VillageStyles.get(style));
	}

	/** Stone that runs from dark to light in patches, the same at a place every time. */
	public BlockState rock(BlockPos pos) {
		Mix mix = pos.getY() % 2 == 0 ? look.chimney() : look.foot();
		return mix.at(roll(pos));
	}

	private static double roll(BlockPos pos) {
		double patch = Math.sin(pos.getX() * 0.37 + pos.getY() * 0.61) + Math.sin(pos.getZ() * 0.41 - pos.getY() * 0.53);
		double grain = (Mth.getSeed(pos.getX(), pos.getY(), pos.getZ()) >>> 16 & 255) / 255.0;
		return Math.clamp((patch + 2) / 4 * 0.6 + grain * 0.4, 0, 0.999);
	}

	public BlockState log(Direction.Axis axis) {
		return turned(look.wood().log(), axis);
	}

	public BlockState post(Direction.Axis axis) {
		return turned(look.trim().stripped(), axis);
	}

	private static BlockState turned(Block log, Direction.Axis axis) {
		BlockState state = log.defaultBlockState();
		return state.hasProperty(RotatedPillarBlock.AXIS) ? state.setValue(RotatedPillarBlock.AXIS, axis) : state;
	}

	public BlockState planks() {
		return look.wood().planks().defaultBlockState();
	}

	public BlockState woodSlab() {
		return look.trim().slab().defaultBlockState();
	}

	public BlockState fence() {
		return look.trim().fence().defaultBlockState();
	}

	/** Stairs that go up this way, or hang upside down. */
	public BlockState stairs(boolean stone, Direction up, boolean over) {
		return (stone ? rockStairs : look.trim().stairs()).defaultBlockState().setValue(StairBlock.FACING, up).setValue(StairBlock.HALF, over ? Half.TOP : Half.BOTTOM);
	}

	public BlockState rockSlab() {
		return rockSlab.defaultBlockState();
	}

	/** The cover of a tower, and its edge going up this way. */
	public BlockState roof(BlockPos pos) {
		return look.roof().at(roll(pos));
	}

	public BlockState eaves(Direction up) {
		Block stairs = look.roofStairs().length == 0 ? look.trim().stairs() : look.roofStairs()[0];
		return stairs.defaultBlockState().setValue(StairBlock.FACING, up);
	}

	public BlockState banner(Direction out) {
		DyeColor color = look.color();
		return Blocks.WALL_BANNER.pick(color).defaultBlockState().setValue(net.minecraft.world.level.block.WallBannerBlock.FACING, out);
	}
}
