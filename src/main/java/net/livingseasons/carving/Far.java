package net.livingseasons.carving;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** Placeholder with the numbers of net.livingseasons.danger until that is on main. */
final class Far {
	static int level(ServerLevel level, BlockPos pos) {
		double d = Math.hypot(pos.getX(), pos.getZ());
		int n = 0;
		while (n < 20 && d >= 600 + 400 * n + 25 * (n + 1) * n) {
			n++;
		}
		return n;
	}

	static int rewardLevel(Entity mob) {
		return level((ServerLevel) mob.level(), mob.blockPosition());
	}
}
