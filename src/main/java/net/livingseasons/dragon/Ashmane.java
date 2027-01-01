package net.livingseasons.dragon;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** The lord of the burnt lands. It serves only who has beaten it, hits hardest of all, and no fire harms its riders. */
public class Ashmane extends Drake {
	Ashmane(EntityType<? extends Drake> type, Level level) {
		super(type, level);
	}

	@Override
	protected void live(ServerLevel level) {
		if (tickCount % 20 == 0) {
			for (Entity rider : getPassengers()) {
				if (rider instanceof LivingEntity living) {
					living.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100, 0, true, false, true));
				}
			}
		}
	}

	@Override
	protected double reach() {
		return super.reach() * 1.15;
	}

	@Override
	protected float breathDamage() {
		return super.breathDamage() * 1.3f;
	}

	@Override
	protected void touch(ServerLevel level, LivingEntity target) {
		target.igniteForSeconds(8);
	}

	@Override
	protected Fire fire() {
		return new Fire(0xfff0a0, 0xff6a12, 0x8c1606, 0x1c1614, ParticleTypes.LAVA, SoundEvents.FIRECHARGE_USE);
	}
}
