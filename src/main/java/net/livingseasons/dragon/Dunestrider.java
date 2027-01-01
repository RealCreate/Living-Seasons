package net.livingseasons.dragon;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** It has no wings and needs none: nothing on legs is as fast, and it leaps over canyons. Its sand blinds, and under its sail the heat is easy to bear. */
public class Dunestrider extends Drake {
	Dunestrider(EntityType<? extends Drake> type, Level level) {
		super(type, level);
	}

	@Override
	protected double leap() {
		return 0.86;
	}

	@Override
	public float comfort(float feel) {
		return Math.min(feel, 0.3f);
	}

	@Override
	protected void touch(ServerLevel level, LivingEntity target) {
		give(target, this, MobEffects.BLINDNESS, 100, 0);
		give(target, this, MobEffects.SLOWNESS, 100, 1);
		if (target instanceof Mob mob && random.nextInt(3) == 0) {
			// With sand in its eyes it has lost them.
			mob.setTarget(null);
			mob.getNavigation().stop();
		}
	}

	@Override
	protected Fire fire() {
		return new Fire(0xfff0c4, 0xe8c078, 0xa8763c, 0xe6cfa0, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), SoundEvents.BREEZE_WHIRL);
	}
}
