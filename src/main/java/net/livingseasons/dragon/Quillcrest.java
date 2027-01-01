package net.livingseasons.dragon;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** It throws the quills of its back. Told to stay, it guards the place against monsters, and the quills that it sheds are good arrows. */
public class Quillcrest extends Drake {
	/** Ticks between two times that it sheds. */
	private static final int SHEDS = 12000;
	private static final int GUARDS = 18;

	private int sheds = SHEDS;

	Quillcrest(EntityType<? extends Drake> type, Level level) {
		super(type, level);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("sheds", sheds);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		sheds = input.getIntOr("sheds", SHEDS);
	}

	@Override
	protected void live(ServerLevel level) {
		if (!isTame() || !isGrown()) {
			return;
		}
		if (--sheds <= 0) {
			sheds = SHEDS;
			spawnAtLocation(level, new ItemStack(Items.ARROW, 4 + random.nextInt(5)));
		}
		if (tickCount % 30 == 0 && isOrderedToSit() && !isVehicle()) {
			LivingEntity near = null;
			for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(GUARDS, 8, GUARDS), t -> t instanceof Enemy && mayBurn(t))) {
				if ((near == null || distanceToSqr(target) < distanceToSqr(near)) && hasLineOfSight(target)) {
					near = target;
				}
			}
			if (near != null) {
				getLookControl().setLookAt(near);
				jawSnap();
				Vec3 from = position().add(0, getBbHeight() * 1.1, 0);
				toss(level, from, near.getEyePosition().subtract(from).add(0, distanceTo(near) * 0.04, 0), 3, 3);
			}
		}
	}

	@Override
	protected int breathTicks() {
		return 22;
	}

	/** No fire comes out of its mouth: every moment of it is a fan of quills. */
	@Override
	protected void breatheOn(ServerLevel level) {
		if (breath % 7 == 0) {
			Vec3 aim = aim();
			Vec3 from = position().add(0, build().middle() * size() + 0.9 * size(), 0).add(aim.scale(1.2 * size()));
			toss(level, from, aim, 7, 9);
		}
	}

	private void toss(ServerLevel level, Vec3 from, Vec3 way, int count, float spread) {
		for (int i = 0; i < count; i++) {
			Quill quill = new Quill(level, this, from);
			// Beside each other like the sticks of a fan.
			Vec3 to = way.yRot((i - (count - 1) / 2f) * spread * 0.012f);
			quill.shoot(to.x, to.y, to.z, 2.2f, spread * 0.25f);
			level.addFreshEntity(quill);
		}
		playSound(SoundEvents.ARROW_SHOOT, 1.2f, 0.7f + random.nextFloat() * 0.2f);
	}

	@Override
	protected void drawBreath() {
	}

	@Override
	protected Fire fire() {
		return new Fire(0xffffff, 0xf0e0c0, 0xa88860, 0xe0d0b0, ParticleTypes.CRIT, SoundEvents.ARROW_SHOOT);
	}

	/** Spares everyone that its breath would spare. It is gone soon, so that nobody can gather arrows without end. */
	private static final class Quill extends Arrow {
		private final Quillcrest from;

		Quill(ServerLevel level, Quillcrest from, Vec3 at) {
			super(level, at.x, at.y, at.z, new ItemStack(Items.ARROW), null);
			this.from = from;
			setOwner(from.getControllingPassenger() instanceof LivingEntity rider ? rider : from);
			setBaseDamage(from.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.22);
			pickup = AbstractArrow.Pickup.DISALLOWED;
		}

		@Override
		protected boolean canHitEntity(Entity target) {
			return super.canHitEntity(target) && target instanceof LivingEntity living && from.mayBurn(living);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}

		@Override
		public void tick() {
			super.tick();
			if (tickCount > 100) {
				discard();
			}
		}
	}
}
