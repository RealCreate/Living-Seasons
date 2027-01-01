package net.livingseasons.dragon;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A wader with two heads. One breathes frost and the other steam, so neither cold nor heat reaches its riders, and while one of them follows an order the other keeps watch. */
public class Twinreed extends Drake {
	private static final int WATCHES = 10;

	Twinreed(EntityType<? extends Drake> type, Level level) {
		super(type, level);
		getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY).setBaseValue(1);
	}

	@Override
	public float comfort(float feel) {
		return Math.clamp(feel, -0.1f, 0.1f);
	}

	@Override
	public boolean canFreeze() {
		return false;
	}

	@Override
	protected double spread() {
		return 0.38;
	}

	@Override
	protected float breathDamage() {
		return super.breathDamage() * 1.15f;
	}

	/** Cold makes them slow and steam makes them weak. */
	@Override
	protected void touch(ServerLevel level, LivingEntity target) {
		give(target, this, MobEffects.SLOWNESS, 100, 1);
		give(target, this, MobEffects.WEAKNESS, 100, 0);
	}

	/** The mouth of the second head, on its right. */
	private Vec3 second(Vec3 mouth) {
		return mouth.add(Vec3.directionFromRotation(0, getYRot() + 90).scale(0.9 * size()));
	}

	@Override
	protected void live(ServerLevel level) {
		if (tickCount % 40 != 0 || !isTame() || !isGrown() || isBreathing() || resting() == ASLEEP) {
			return;
		}
		LivingEntity near = null;
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(WATCHES, 5, WATCHES), t -> t instanceof Enemy && mayBurn(t))) {
			if ((near == null || distanceToSqr(target) < distanceToSqr(near)) && hasLineOfSight(target)) {
				near = target;
			}
		}
		if (near == null) {
			return;
		}
		Vec3 from = second(mouth()), way = near.getBoundingBox().getCenter().subtract(from);
		int steps = Math.max(3, (int) (way.length() * 1.5));
		for (int i = 0; i < steps; i++) {
			Vec3 at = from.add(way.scale(i / (double) steps));
			level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 2, 0.08 + 0.02 * i, 0.08, 0.08 + 0.02 * i, 0.01);
		}
		playSound(SoundEvents.FIRE_EXTINGUISH, 0.7f, 0.7f);
		if (near.hurtServer(level, damageSources().mobAttack(this), breathDamage())) {
			give(near, this, MobEffects.WEAKNESS, 100, 0);
		}
	}

	@Override
	protected void drawBreath() {
		super.drawBreath();
		if (!isBreathing() || blowing < 5) {
			return;
		}
		Vec3 along = new Vec3(getX() - xo, getY() - yo, getZ() - zo).scale(1.7), mouth = second(shownMouth()), aim = shownAim();
		double fast = reach() * 0.1;
		blow(0xd8c8b8, 8, 0.1, fast * 0.85, mouth, aim, along);
		blow(0xfff4e8, 16, 0.06, fast, mouth, aim, along);
	}

	@Override
	protected Fire fire() {
		return new Fire(0xffffff, 0xa6e4ff, 0x4f9fe0, 0xe6f6ff, ParticleTypes.SNOWFLAKE, SoundEvents.BREEZE_WHIRL);
	}
}
