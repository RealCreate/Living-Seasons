package net.livingseasons.end;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Wind that blows out of the rock: whoever steps on it flies up high and floats down softly. Sneak to stay on the ground. */
public class GaleVentBlock extends Block {
	/** Carries a player about 26 blocks up. */
	private static final double PLAYERS = 2.35, OTHERS = 1.2;

	public GaleVentBlock(Properties properties) {
		super(properties);
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		if (!entity.isSteppingCarefully() && entity instanceof LivingEntity living && !living.isPassenger()) {
			lift(living, entity instanceof Player ? PLAYERS : OTHERS);
		}
		super.stepOn(level, pos, state, entity);
	}

	/** Throws a creature into the air. Both sides run this, because a player's own game decides how it moves. */
	static void lift(LivingEntity living, double speed) {
		Vec3 v = living.getDeltaMovement();
		living.setDeltaMovement(v.x * 1.6, speed, v.z * 1.6);
		living.needsSync = true;
		living.resetFallDistance();
		if (!living.level().isClientSide()) {
			living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, living instanceof Player ? 200 : 120, 0, true, false, true));
			living.level().playSound(null, living.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.BLOCKS, 0.8f, 0.9f);
		}
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!level.getBlockState(pos.above()).isAir()) {
			return;
		}
		for (int i = 0; i < 2; i++) {
			level.addParticle(ParticleTypes.CLOUD, pos.getX() + 0.2 + 0.6 * random.nextDouble(), pos.getY() + 1.1, pos.getZ() + 0.2 + 0.6 * random.nextDouble(), 0, 0.35 + 0.3 * random.nextDouble(), 0);
		}
		if (random.nextInt(24) == 0) {
			level.playLocalSound(pos, SoundEvents.BREEZE_IDLE_AIR, SoundSource.BLOCKS, 0.35f, 0.7f, false);
		}
	}
}
