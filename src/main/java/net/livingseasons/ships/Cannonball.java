package net.livingseasons.ships;

import net.livingseasons.band.Ally;
import net.livingseasons.deeds.Deeds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What a ship's cannon fires. It hurts monsters where it lands and leaves everyone else and every block alone. */
public class Cannonball extends ThrowableItemProjectile {
	private static final double SPLASH = 2.5;

	private float power;

	public Cannonball(EntityType<? extends Cannonball> type, Level level) {
		super(type, level);
	}

	Cannonball(Level level, ServerPlayer gunner, Vec3 from, float power) {
		super(Ships.CANNONBALL, from.x, from.y, from.z, level, new ItemStack(Items.HEAVY_CORE));
		setOwner(gunner);
		this.power = power;
	}

	@Override
	protected Item getDefaultItem() {
		return Items.HEAVY_CORE;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.04;
	}

	/** Monsters, but none that a player keeps in a farm, on a lead or with a name. */
	static boolean isTarget(Entity entity) {
		return entity instanceof Enemy && entity instanceof LivingEntity living && living.isAlive() && !(entity instanceof Mob mob && Ally.isKept(mob));
	}

	@Override
	protected boolean canHitEntity(Entity entity) {
		return isTarget(entity) && super.canHitEntity(entity);
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}
		Vec3 at = hit.getLocation();
		for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SPLASH), Cannonball::isTarget)) {
			double away = Math.sqrt(foe.getBoundingBox().distanceToSqr(at));
			if (away > SPLASH) {
				continue;
			}
			boolean hurt = foe.hurtServer(level, damageSources().thrown(this, getOwner()), away < 0.4 ? power : power / 2);
			if (hurt && foe.isDeadOrDying() && getOwner() instanceof ServerPlayer gunner) {
				Deeds.add(gunner, "cannon_kill", 1);
			}
		}
		level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 12, 0.4, 0.3, 0.4, 0.05);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6f, 1.7f);
		discard();
	}
}
