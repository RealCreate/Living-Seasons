package net.livingseasons.dragon;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The fastest thing in the sky, and faster still in a storm. Its breath is a gale that throws everything back. */
public class Galewing extends Drake {
	Galewing(EntityType<? extends Drake> type, Level level) {
		super(type, level);
	}

	@Override
	public double topSpeed() {
		return super.topSpeed() * (level().isThundering() ? 1.35 : level().isRaining() ? 1.18 : 1);
	}

	@Override
	public float agility() {
		return super.agility() * 1.25f;
	}

	@Override
	protected double spread() {
		return 0.4;
	}

	@Override
	protected float breathDamage() {
		return super.breathDamage() * 0.5f;
	}

	@Override
	protected void touch(ServerLevel level, LivingEntity target) {
		Vec3 away = target.position().subtract(position()).multiply(1, 0, 1).normalize();
		double hold = 1 - 0.8 * target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
		target.push(away.x * 0.9 * hold, 0.42 * hold, away.z * 0.9 * hold);
		target.needsSync = true;
	}

	@Override
	protected Fire fire() {
		return new Fire(0xffffff, 0xcfe9f5, 0x86b4d2, 0xeaf6ff, ParticleTypes.CLOUD, SoundEvents.BREEZE_WHIRL);
	}

	@Override
	public void thunderHit(ServerLevel level, LightningBolt bolt) {
	}
}
