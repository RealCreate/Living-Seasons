package net.livingseasons.life;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.Set;

/**
 * Winter migration: wild herd animals standing on frozen land wander off toward warmer ground
 * (lower down, or a milder biome). Animals that are leashed, tamed, penned in or named stay put.
 * Only animals near players are looked at, a few at a time.
 */
public final class Migration {
	private Migration() {
	}

	private static final Set<EntityType<?>> HERDS = Set.of(
		EntityTypes.COW, EntityTypes.SHEEP, EntityTypes.PIG, EntityTypes.HORSE, EntityTypes.DONKEY,
		EntityTypes.CHICKEN, EntityTypes.RABBIT, EntityTypes.LLAMA
	);

	public static void tick(ServerLevel level) {
		if (!SeasonClock.isActive() || !SeasonsConfig.INSTANCE.seasonalAnimals || SeasonClock.season() != Season.WINTER) {
			return;
		}
		if (level.getGameTime() % 100 != 0) {
			return;
		}
		RandomSource random = level.getRandom();
		for (ServerPlayer player : level.players()) {
			AABB box = player.getBoundingBox().inflate(64, 24, 64);
			for (Animal animal : level.getEntitiesOfClass(Animal.class, box, a -> HERDS.contains(a.getType()))) {
				if (random.nextInt(4) != 0 || animal.isLeashed() || animal.hasCustomName() || animal.isPassenger()
					|| animal.isVehicle() || animal.getNavigation().isInProgress()) {
					continue;
				}
				BlockPos here = animal.blockPosition();
				float temp = Climate.temperature(level, here);
				if (temp >= Climate.FREEZING) {
					continue;
				}
				// Look around for warmer ground and walk that way.
				BlockPos best = null;
				float bestTemp = temp + 0.05f;
				for (int i = 0; i < 6; i++) {
					float angle = random.nextFloat() * Mth.TWO_PI;
					int dist = 20 + random.nextInt(12);
					int x = here.getX() + Math.round(Mth.cos(angle) * dist);
					int z = here.getZ() + Math.round(Mth.sin(angle) * dist);
					if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
						continue;
					}
					BlockPos target = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
					float t = Climate.temperature(level, target);
					if (t > bestTemp && level.getFluidState(target.below()).isEmpty()) {
						bestTemp = t;
						best = target;
					}
				}
				if (best != null) {
					animal.getNavigation().moveTo(best.getX() + 0.5, best.getY(), best.getZ() + 0.5, 1.0);
				}
			}
		}
	}
}
