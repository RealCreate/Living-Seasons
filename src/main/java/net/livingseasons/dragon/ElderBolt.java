package net.livingseasons.dragon;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A bolt of one of the seven powers. It turns towards an enemy, but not fast: whoever runs to the side gets away. */
public class ElderBolt extends Projectile {
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(ElderBolt.class, EntityDataSerializers.INT);
	private static final int LIFE = 80;
	/** How far it may turn in a tick, as a part of the way to the target. Those of a wild dragon turn less. */
	private static final double GRIP = 0.16, WILD_GRIP = 0.045;

	private @Nullable LivingEntity target;
	private float damage = 14;

	public ElderBolt(EntityType<? extends ElderBolt> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	void launch(ElderDragon from, DragonKind kind, Vec3 at, Vec3 way, @Nullable LivingEntity target) {
		setOwner(from);
		entityData.set(KIND, kind.ordinal());
		setPos(at);
		setDeltaMovement(way);
		this.target = target;
		if (from.isWild()) {
			damage = ElderFight.BOLT_DAMAGE * (from.fight == null ? 1 : from.fight.power());
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(KIND, 0);
	}

	private DragonKind kind() {
		return DragonKind.of(entityData.get(KIND));
	}

	@Override
	protected boolean canHitEntity(Entity entity) {
		return super.canHitEntity(entity) && getOwner() instanceof ElderDragon elder && entity instanceof LivingEntity living && elder.isPrey(living);
	}

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel level) {
			if (tickCount > LIFE || !(getOwner() instanceof ElderDragon elder)) {
				discard();
				return;
			}
			if (tickCount > 4) {
				seek(level, elder);
			}
			HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
			if (hit.getType() != HitResult.Type.MISS) {
				setPos(hit.getLocation());
				burst(level, elder);
				return;
			}
		} else {
			trail();
		}
		setPos(position().add(getDeltaMovement()));
	}

	private void seek(ServerLevel level, ElderDragon elder) {
		Vec3 way = getDeltaMovement();
		if (target == null || !target.isAlive()) {
			// The one it flies towards, of those that are not too far to the side.
			Vec3 ahead = way.normalize();
			target = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(32), elder::isPrey).stream()
				.filter(e -> e.getBoundingBox().getCenter().subtract(position()).normalize().dot(ahead) > 0.6)
				.min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
		}
		if (target != null) {
			double speed = Math.max(way.length(), 1.2);
			Vec3 to = target.getBoundingBox().getCenter().subtract(position()).normalize().scale(speed);
			setDeltaMovement(way.add(to.subtract(way).scale(elder.isWild() ? WILD_GRIP : GRIP)));
		}
	}

	private void burst(ServerLevel level, ElderDragon elder) {
		DragonKind kind = kind();
		boolean ridden = elder.getControllingPassenger() instanceof Player;
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(2.6), elder::isPrey)) {
			var source = ridden ? damageSources().mobProjectile(this, elder.getControllingPassenger()) : damageSources().mobProjectile(this, elder);
			if (near.hurtServer(level, source, damage)) {
				kind.touch(level, near, elder);
			}
		}
		level.sendParticles(ColorParticleOption.create(Dragons.SPARK, 0xff000000 | kind.hot), true, true, getX(), getY(), getZ(), 24, 0.3, 0.3, 0.3, 0.45);
		level.sendParticles(ElderDragon.puff(kind.color, 2.4f), true, true, getX(), getY(), getZ(), 22, 0.5, 0.5, 0.5, 0.16);
		level.sendParticles(ParticleTypes.EXPLOSION, true, true, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
		playSound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 2, 0.7f + 0.08f * kind.ordinal());
		discard();
	}

	private void trail() {
		DragonKind kind = kind();
		Vec3 way = getDeltaMovement();
		for (int i = 0; i < 4; i++) {
			Vec3 at = position().add(way.scale(i / 4.0));
			level().addParticle(ElderDragon.puff(i == 0 ? 0x0c0614 : i == 1 ? kind.deep : kind.color, i == 0 ? 1.7f : 1.3f), true, true, at.x, at.y, at.z, 0, 0, 0);
		}
		level().addParticle(ColorParticleOption.create(Dragons.SPARK, 0xff000000 | kind.hot), true, true, getX(), getY(), getZ(), random.nextGaussian() * 0.1, 0.05, random.nextGaussian() * 0.1);
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
