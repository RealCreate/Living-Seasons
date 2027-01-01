package net.livingseasons.dragon;

import net.livingseasons.skills.Adventuring;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A hunter of the night in soft plumes. In the dark it is fast and its riders see as well as it does, and it shows them the way to chests that nobody has opened yet. */
public class Duskveil extends Drake {
	Duskveil(EntityType<? extends Drake> type, Level level) {
		super(type, level);
	}

	@Override
	protected boolean isBedtime() {
		return !level().isDarkOutside();
	}

	@Override
	protected float flapLoudness() {
		return 0;
	}

	@Override
	public double hides() {
		return level().isDarkOutside() ? 0.3 : 0.7;
	}

	@Override
	public double topSpeed() {
		return super.topSpeed() * (level().isDarkOutside() ? 1.25 : 1);
	}

	@Override
	protected void live(ServerLevel level) {
		if (tickCount % 20 != 0) {
			return;
		}
		for (Entity rider : getPassengers()) {
			if (rider instanceof LivingEntity living) {
				// Long enough that the picture does not begin to flicker before the next one.
				living.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false, true));
			}
		}
		if (tickCount % 60 == 0 && level.isDarkOutside() && isGrown() && getOwner() instanceof ServerPlayer owner && owner.level() == level && distanceToSqr(owner) < 16 * 16) {
			BlockPos chest = Adventuring.nearestTreasure(owner);
			if (chest != null) {
				point(level, owner, Vec3.atCenterOf(chest));
			}
		}
	}

	/** A trail of sparks that only its owner sees, and that begins at their eyes. */
	private void point(ServerLevel level, ServerPlayer owner, Vec3 to) {
		Vec3 from = owner.getEyePosition().subtract(0, 0.4, 0), way = to.subtract(from).normalize();
		DustParticleOptions dust = new DustParticleOptions(glow(), 1);
		for (int i = 2; i < 12; i++) {
			Vec3 at = from.add(way.scale(i * 0.8));
			level.sendParticles(owner, dust, true, false, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
		}
	}

	@Override
	protected void touch(ServerLevel level, LivingEntity target) {
		give(target, this, MobEffects.BLINDNESS, 80, 0);
		give(target, this, MobEffects.WEAKNESS, 120, 0);
	}

	@Override
	protected Fire fire() {
		return new Fire(0xffe6b0, 0x8a5cc0, 0x3c2458, 0x2a2038, ParticleTypes.WITCH, SoundEvents.BREEZE_WHIRL);
	}
}
