package net.livingseasons.wild;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Birds that live on the water: they paddle about, go ashore now and then, and the young ones follow. */
abstract class Waterfowl extends WildBird {
	private @Nullable Vec3 ahead;
	private int ashore = 600 + random.nextInt(1800), still;

	Waterfowl(EntityType<? extends Waterfowl> type, Level level) {
		super(type, level);
	}

	/** How deep it lies in the water. */
	protected abstract double draft();

	/** How far it keeps from someone who walks, or 0 for one that does not mind. */
	protected abstract double shy();

	protected abstract SoundEvent call();

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new BreedGoal(this, 0.9));
		goalSelector.addGoal(4, new TemptGoal(this, 1, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.2));
		goalSelector.addGoal(6, new RandomStrollGoal(this, 1, 80) {
			@Override
			public boolean canUse() {
				return !isFlying() && !isInWater() && act() == 0 && super.canUse();
			}
		});
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.WHEAT_SEEDS) || stack.is(Items.BREAD) || stack.is(Items.SEAGRASS);
	}

	/** Free to start something, on land or on the water. */
	protected boolean isResting() {
		return act() == 0 && calm <= 0 && hurtTime == 0 && !isFlying() && (isInWater() || onGround() && getNavigation().isDone());
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (off != null || isRemoved()) {
			return;
		}
		if (isFlying()) {
			if (!hasGoal()) {
				land(level, position());
			}
			return;
		}
		if (shy() > 0 && (tickCount + getId()) % 5 == 0) {
			Entity scare = scare(level);
			if (scare != null) {
				for (Waterfowl w : level.getEntitiesOfClass(Waterfowl.class, around(9, 5), w -> w.getType() == getType() && !w.isFlying() && w.isWild())) {
					w.takeOff(level, scare.position());
				}
				return;
			}
		}
		if (isInWater()) {
			paddle(level);
		} else if (act() != 0 && !getNavigation().isDone()) {
			stopAct();
		}
		if (--ashore <= 0 && !isBaby() && !isLeashed() && act() == 0) {
			ashore = 900 + random.nextInt(2400);
			Vec3 to = isInWater() ? perch(3, 12, false) : null;
			if (isInWater() && to != null) {
				ashore = 300 + random.nextInt(500);
				flyTo(to, cruisingPace() * 0.8, true);
			} else if (!isInWater()) {
				land(level, position());
			}
		}
	}

	private void paddle(ServerLevel level) {
		Vec3 v = getDeltaMovement();
		double up = Math.clamp((getFluidHeight(FluidTags.WATER) - draft()) * 0.3, -0.05, 0.12);
		if (isBaby()) {
			Waterfowl parent = level.getEntitiesOfClass(Waterfowl.class, around(10, 3), w -> w.getType() == getType() && !w.isBaby() && !w.isFlying()).stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
			if (parent != null && distanceToSqr(parent) > 1.7) {
				ahead = parent.position();
			}
		}
		if (act() != 0 || ahead == null) {
			setDeltaMovement(v.x * 0.9, up, v.z * 0.9);
			if (act() == 0 && --still <= 0) {
				still = 20 + random.nextInt(90);
				for (int i = 0; i < 6 && ahead == null; i++) {
					double a = random.nextDouble() * Mth.TWO_PI, far = 2 + random.nextDouble() * 6;
					int x = Mth.floor(getX() + Math.cos(a) * far), z = Mth.floor(getZ() + Math.sin(a) * far);
					int y = top(level, x, z);
					if (Math.abs(y - getY()) < 1.5 && level.getFluidState(new BlockPos(x, y - 1, z)).is(FluidTags.WATER)) {
						ahead = new Vec3(x + 0.5, y, z + 0.5);
					}
				}
			}
			return;
		}
		Vec3 d = ahead.subtract(position()).multiply(1, 0, 1);
		if (d.lengthSqr() < 0.5 || horizontalCollision && random.nextInt(10) == 0 || random.nextInt(300) == 0) {
			ahead = null;
			return;
		}
		Vec3 to = d.normalize().scale(isBaby() ? 0.055 : 0.04);
		setDeltaMovement(Mth.lerp(0.1, v.x, to.x), horizontalCollision && isBaby() ? 0.2 : up, Mth.lerp(0.1, v.z, to.z));
		setYRot(Mth.rotLerp(0.12f, getYRot(), (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90));
		yBodyRot = yHeadRot = getYRot();
	}

	@Override
	public void travel(Vec3 input) {
		if (isInWater() && !isFlying() && !isNoAi()) {
			move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
			applyEffectsFromBlocks();
		} else {
			super.travel(input);
		}
	}

	protected @Nullable Entity scare(ServerLevel level) {
		Player player = level.getNearestPlayer(getX(), getY(), getZ(), 9, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
		if (isWild() && player != null && distanceToSqr(player) < Mth.square(player.isDiscrete() ? shy() * 0.5 : WildAnimals.isLoud(player) ? 9 : shy()) && !isFood(player.getMainHandItem())) {
			return player;
		}
		return level.getEntitiesOfClass(Fox.class, around(5, 2)).stream().findFirst().orElse(null);
	}

	private void takeOff(ServerLevel level, Vec3 from) {
		Vec3 away = awayFrom(from, position()).add((random.nextFloat() - 0.5) * 0.5, 0, (random.nextFloat() - 0.5) * 0.5).normalize();
		if (random.nextInt(3) != 0) {
			say(call());
		}
		if (isBaby()) {
			ahead = position().add(away.scale(6));
			if (!isInWater()) {
				getNavigation().moveTo(ahead.x, ahead.y, ahead.z, 1.5);
			}
			return;
		}
		land(level, position().add(away.scale(18 + random.nextInt(8))));
	}

	/** Down near a place, on the water if there is some. */
	private void land(ServerLevel level, Vec3 near) {
		if (isBaby()) {
			setFlying(false);
			return;
		}
		Vec3 best = null;
		for (int i = 0; i < 24; i++) {
			int x = Mth.floor(near.x) + random.nextInt(21) - 10, z = Mth.floor(near.z) + random.nextInt(21) - 10;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int y = top(level, x, z);
			boolean water = level.getFluidState(new BlockPos(x, y - 1, z)).is(FluidTags.WATER);
			if (water || best == null && level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) == y) {
				best = new Vec3(x + 0.5, y - (water ? 0.3 : 0), z + 0.5);
				if (water) {
					break;
				}
			}
		}
		flyTo(best == null ? new Vec3(near.x, top(level, Mth.floor(near.x), Mth.floor(near.z)) + 8, near.z) : best, cruisingPace(), best != null);
	}

	@Override
	protected void arrived(ServerLevel level) {
		if (isInWater() || !level.getFluidState(blockPosition()).isEmpty()) {
			playSound(SoundEvents.GENERIC_SPLASH, 0.15f, 1.4f);
		}
	}

	@Override
	protected void lost(ServerLevel level) {
		land(level, position());
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			takeOff(level, by == null ? position().add(1, 0, 0) : by.position());
		}
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.5f : 1) + (random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return call();
	}

	@Override
	protected SoundEvent getDeathSound() {
		return call();
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
