package net.livingseasons.end;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A peaceful glider of the End. Who feeds it lumen fruit may ride it from island to island for a while, one and a half
 * minutes for each fruit. When it gets tired it sets its rider down softly.
 */
public class Skyray extends Mob {
	private static final EntityDataAccessor<Integer> TRUST = SynchedEntityData.defineId(Skyray.class, EntityDataSerializers.INT);
	private static final int PER_FRUIT = 1800, MOST = 3 * PER_FRUIT;
	private @Nullable Vec3 goal;
	private int goalTime;

	public Skyray(EntityType<? extends Skyray> type, Level level) {
		super(type, level);
		setNoGravity(true);
	}

	static AttributeSupplier.Builder attributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.FLYING_SPEED, 0.055).add(Attributes.CAMERA_DISTANCE, 7);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(TRUST, 0);
	}

	/** Ticks for which it still carries a rider. */
	public int trust() {
		return entityData.get(TRUST);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (stack.is(EndItems.LUMEN_FRUIT) && trust() <= MOST - PER_FRUIT) {
			if (level() instanceof ServerLevel server) {
				stack.consume(1, player);
				entityData.set(TRUST, trust() + PER_FRUIT);
				setPersistenceRequired();
				heal(8);
				playSound(SoundEvents.HAPPY_GHAST_AMBIENT, 1, 1.4f);
				server.sendParticles(ParticleTypes.HEART, getX(), getY() + 0.8, getZ(), 5, 0.6, 0.3, 0.6, 0);
			}
			return InteractionResult.SUCCESS;
		}
		if (trust() > 0 && !isVehicle() && !player.isSecondaryUseActive()) {
			if (!level().isClientSide()) {
				player.startRiding(this);
			}
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		return trust() > 0 && getFirstPassenger() instanceof Player player ? player : super.getControllingPassenger();
	}

	@Override
	protected Vec3 getRiddenInput(Player rider, Vec3 self) {
		float pitch = rider.getXRot() * Mth.DEG_TO_RAD, ahead = rider.zza < 0 ? rider.zza * 0.4f : rider.zza;
		return new Vec3(rider.xxa * 0.4, -Mth.sin(pitch) * ahead + (rider.isJumping() ? 0.6 : 0), Mth.cos(pitch) * ahead);
	}

	@Override
	protected void tickRidden(Player rider, Vec3 input) {
		super.tickRidden(rider, input);
		float yaw = getYRot() + Mth.wrapDegrees(rider.getYRot() - getYRot()) * 0.15f;
		setRot(yaw, rider.getXRot() * 0.5f);
		yRotO = yBodyRot = yHeadRot = yaw;
	}

	@Override
	public void travel(Vec3 input) {
		travelFlying(input, (float) getAttributeValue(Attributes.FLYING_SPEED));
	}

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel server) {
			if (trust() > 0) {
				entityData.set(TRUST, trust() - 1);
				if (trust() == 200 && getFirstPassenger() instanceof Player rider) {
					rider.sendOverlayMessage(Component.translatable("entity.livingseasons.skyray.tired"));
				}
				if (trust() == 0 && isVehicle()) {
					for (Entity rider : getPassengers()) {
						if (rider instanceof LivingEntity living) {
							living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
						}
					}
					ejectPassengers();
				}
			}
			if (getControllingPassenger() == null && isAlive()) {
				drift(server);
			}
		} else if (random.nextInt(trust() > 0 ? 2 : 6) == 0) {
			level().addParticle(ParticleTypes.END_ROD, getRandomX(1), getY() + 0.2, getRandomZ(1), 0, -0.02, 0);
		}
	}

	/** Glides from one spot in the air to the next, and never far from land. */
	private void drift(ServerLevel level) {
		if (goal == null || --goalTime < 0 || position().distanceToSqr(goal) < 6 || horizontalCollision) {
			double a = random.nextDouble() * Math.PI * 2, far = 12 + random.nextInt(20);
			int x = Mth.floor(getX() + Math.cos(a) * far), z = Mth.floor(getZ() + Math.sin(a) * far);
			if (!level.isLoaded(new BlockPos(x, 0, z))) {
				return;
			}
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			double y = ground > level.getMinY() + 10 ? ground + 5 + random.nextInt(14) : Math.clamp(getY() + random.nextInt(9) - 4, 60, 160);
			goal = new Vec3(x + 0.5, y, z + 0.5);
			goalTime = 240;
		}
		Vec3 to = goal.subtract(position()).normalize().scale(0.17);
		setDeltaMovement(getDeltaMovement().scale(0.93).add(to.scale(0.09)));
		Vec3 v = getDeltaMovement();
		setYRot(Mth.rotLerp(0.1f, getYRot(), (float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90));
		setXRot((float) (-Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG) * 0.5f);
		yBodyRot = yHeadRot = getYRot();
	}

	@Override
	protected void checkFallDamage(boolean onGround, BlockState state, BlockPos pos) {
	}

	@Override
	public boolean onClimbable() {
		return false;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM;
	}

	@Override
	public float getVoicePitch() {
		return 0.6f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ALLAY_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ALLAY_DEATH;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("trust", trust());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(TRUST, input.getIntOr("trust", 0));
		setNoGravity(true);
	}
}
