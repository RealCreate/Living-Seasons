package net.livingseasons.robbers;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** What OtherModsTest has to know about the camps. */
public final class OtherModsCamp {
	private OtherModsCamp() {
	}

	public static BlockPos center(ServerLevel level) {
		return RobberCamps.all(level).getFirst().center;
	}

	/** Whether the trunks around it are away again. */
	public static boolean gone(ServerLevel level, BlockPos center) {
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-14, 0, -14), center.offset(14, 6, 14))) {
			if (level.getBlockState(pos).is(Blocks.SPRUCE_LOG) || level.getBlockState(pos).is(Blocks.BARREL)) {
				return false;
			}
		}
		return true;
	}
}
