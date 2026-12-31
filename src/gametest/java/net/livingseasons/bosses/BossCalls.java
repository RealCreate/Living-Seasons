package net.livingseasons.bosses;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Lets tests of other packages call what a boss brings, without waiting until it does so itself. */
public final class BossCalls {
	private BossCalls() {
	}

	public static void flowers(SeasonBoss boss, int n) {
		for (int i = 0; i < n; i++) {
			BossProp.add(boss, BossProp.Kind.FLOWER, boss.position().add(Math.cos(i * 2) * 7, 0, Math.sin(i * 2) * 7), 25, 1);
		}
	}

	public static void turkeys(SeasonBoss boss, int n) {
		for (int i = 0; i < n; i++) {
			BossProp.add(boss, BossProp.Kind.TURKEY, boss.position().add(Math.cos(i * 2) * 4, 0, Math.sin(i * 2) * 4), 25, 1);
		}
	}

	public static void cut(ServerLevel level, SeasonBoss boss) {
		level.getEntitiesOfClass(BossProp.class, boss.getBoundingBox().inflate(40), p -> p.helps(boss)).getFirst().discard();
	}
}
