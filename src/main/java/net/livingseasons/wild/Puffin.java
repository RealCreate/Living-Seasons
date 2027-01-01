package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Puffins sit in groups on cold shores, fly out to sea, dive for fish and come home with a beak full of them. */
public class Puffin extends WildBird {
	public static final int BOW = 1, FLAP = 2;
	/** Its kind tells whether it has fish in its beak. */
	public static final int FISH = 1;
	private static final Gait GAIT = new Gait(0.5f, 0.4f);
	private static final double PACE = 0.4;
	public static final List<String> COATS = List.of("puffin");

	private @Nullable Vec3 home;
	private int rest = 200 + random.nextInt(1200), dive, tries;

	public Puffin(EntityType<? extends Puffin> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, 0.14);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{1};
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new BreedGoal(this, 0.8));
		goalSelector.addGoal(4, new TemptGoal(this, 0.9, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8) {
			@Override
			public boolean canUse() {
				return !isFlying() && !isInWater() && act() == 0 && super.canUse();
			}
		});
	}

	@Override
	public boolean hasFish() {
		return kind() == FISH;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.COD) || stack.is(Items.SALMON);
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected double cruisingPace() {
		return PACE;
	}

	@Override
	protected float beatsPerTick() {
		return isDiving() ? 0.16f : 0.42f;
	}

	@Override
	protected float restless() {
		return 0.85f;
	}

	@Override
	public boolean isDiving() {
		return isInWater() && isEyeInFluid(FluidTags.WATER);
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (isFlying()) {
			if (!hasGoal() && off == null) {
				lost(level);
			}
			return;
		}
		if (isInWater()) {
			onTheSea(level);
			return;
		}
		if ((tickCount + getId()) % 5 == 0 && isWild()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 7, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 1.6 : WildAnimals.isLoud(near) ? 7 : 3.5)) {
				rest = 0;
			}
		}
		if (hasFish() && isIdle() && random.nextInt(60) == 0) {
			act(BOW, 50); // hands it over
			calm = 60;
		} else if (isIdle() && random.nextInt(130) == 0) {
			int what = 1 + random.nextInt(2);
			act(what, what == BOW ? 50 : 26);
			calm = 60 + random.nextInt(140);
			if (what == BOW || random.nextInt(3) == 0) {
				say(WildSounds.PUFFIN_CALL);
			}
		}
		if (--rest <= 0 && !isBaby() && !isLeashed()) {
			rest = 400 + random.nextInt(1200);
			Vec3 sea = sea(level);
			if (sea != null) {
				home = position();
				tries = 0;
				flyTo(sea, PACE, true);
			} else {
				Vec3 to = perch(5, 14, false);
				if (to != null) {
					flyTo(to, PACE, true);
				}
			}
		}
	}

	private void onTheSea(ServerLevel level) {
		Vec3 v = getDeltaMovement();
		if (dive > 0) {
			dive--;
			Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(0.15);
			boolean down = dive > 45 && level.getFluidState(BlockPos.containing(getX(), getY() - 0.7, getZ())).is(FluidTags.WATER);
			setDeltaMovement(v.lerp(ahead.add(0, down ? -0.13 : dive > 30 ? 0 : 0.13, 0), 0.15));
			if (horizontalCollision) {
				setYRot(getYRot() + 40);
			} else {
				setYRot(getYRot() + Mth.sin((tickCount + getId()) * 0.07f) * 2.5f);
			}
			yBodyRot = yHeadRot = getYRot();
			if (dive == 0 || dive < 25 && !isEyeInFluid(FluidTags.WATER)) {
				dive = 0;
				tries++;
				rest = 50 + random.nextInt(60);
				if (random.nextInt(3) != 0) {
					setKind(FISH);
				}
			}
			return;
		}
		double deep = getFluidHeight(FluidTags.WATER);
		setDeltaMovement(v.x * 0.9, Math.clamp((deep - 0.12) * 0.3, -0.05, 0.12), v.z * 0.9);
		rest = Math.min(rest, 120);
		if (--rest <= 0) {
			if (hasFish() || tries > 2) {
				rest = 300 + random.nextInt(900);
				Vec3 to = home != null ? home : perch(8, 30, false);
				if (to != null) {
					flyTo(to, PACE, true);
				}
			} else {
				stopAct();
				dive = 90 + random.nextInt(50);
				playSound(SoundEvents.GENERIC_SPLASH, 0.2f, 1.6f);
			}
		}
	}

	@Override
	protected void actEnded(int act) {
		if (act == BOW && hasFish() && !isFlying() && !isInWater()) {
			setKind(0);
			playSound(SoundEvents.FOX_EAT, 0.4f, 1.5f);
		}
	}

	@Override
	protected void arrived(ServerLevel level) {
		if (hasFish() && !isInWater()) {
			calm = 80;
			Deeds.near(level, blockPosition(), 20, "wild/puffin_fish");
		}
	}

	@Override
	protected void lost(ServerLevel level) {
		Vec3 to = perch(4, 20, false);
		if (to != null) {
			flyTo(to, PACE, true);
		}
	}

	/** Open water out there, not too close to the land. */
	private @Nullable Vec3 sea(ServerLevel level) {
		Vec3 best = null;
		for (int i = 0; i < 30; i++) {
			double a = random.nextDouble() * Mth.TWO_PI, r = 8 + random.nextInt(30);
			int x = Mth.floor(getX() + Math.cos(a) * r), z = Mth.floor(getZ() + Math.sin(a) * r);
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int y = top(level, x, z);
			BlockPos p = new BlockPos(x, y - 1, z);
			if (level.getFluidState(p).is(FluidTags.WATER) && level.getFluidState(p.below(2)).is(FluidTags.WATER)) {
				best = new Vec3(x + 0.5, y - 0.25, z + 0.5);
				if (r > 14) {
					break;
				}
			}
		}
		return best;
	}

	@Override
	public void travel(Vec3 input) {
		if (dive > 0 && isInWater() && !isFlying()) {
			move(MoverType.SELF, getDeltaMovement());
			applyEffectsFromBlocks();
		} else {
			super.travel(input);
		}
	}

	@Override
	protected float actPace(int act) {
		return 0.14f;
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			rest = 0;
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.PUFFIN_CALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PARROT_FLY;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
