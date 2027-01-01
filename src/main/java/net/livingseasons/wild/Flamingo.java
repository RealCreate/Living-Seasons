package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Flamingos stand in shallow water by the dozen and sieve it with their beaks upside down. Now and then a whole flock puts up its heads
 * and marches one way and then back, and at the end they all show the red below their wings.
 */
public class Flamingo extends WildBird {
	public static final int FEED = 1, ONE = 2, HIGH = 3, SALUTE = 4;
	private static final Gait GAIT = new Gait(0.8f, 1.05f);
	public static final List<String> COATS = List.of("pink", "pale", "scarlet", "grey");

	private int rest = 1200 + random.nextInt(3000), scared;
	private @Nullable Vec3 goTo, march;

	public Flamingo(EntityType<? extends Flamingo> type, Level level) {
		super(type, level);
		setPathfindingMalus(PathType.WATER, 0);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, 0.137).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{50, 27, 17, 6};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.flamingo." + (isBaby() ? "young" : coatName()));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new BreedGoal(this, 0.9));
		goalSelector.addGoal(4, new TemptGoal(this, 1, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.1));
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.SEAGRASS) || stack.is(Items.KELP);
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	protected double cruisingPace() {
		return 0.42;
	}

	@Override
	protected float beatsPerTick() {
		return 0.145f;
	}

	@Override
	protected float restless() {
		return 0.75f;
	}

	private List<Flamingo> flock(double far) {
		return level().getEntitiesOfClass(Flamingo.class, around(far, 5), f -> f != this && f.isAlive() && !f.isFlying());
	}

	private boolean stands() {
		return calm <= 0 && getNavigation().isDone() && hurtTime == 0 && !isFlying() && (onGround() || isInWater());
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
		if (scared > 0 && --scared == 0) {
			fly(level);
			return;
		}
		if ((tickCount + getId()) % 5 == 0 && isWild() && scared == 0) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 12, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 3 : WildAnimals.isLoud(near) ? 12 : 6)) {
				upAndAway(level, near.position());
				return;
			}
		}
		if (getFluidHeight(FluidTags.WATER) > 1.1 && tickCount % 20 == 0) {
			lost(level); // too deep
			return;
		}
		if (act() == HIGH) {
			if (march != null && actLeft() % 60 == 30) { // the whole flock turns at once
				march = march.scale(-1);
				Vec3 to = position().add(march.scale(3.2));
				getNavigation().moveTo(to.x, to.y, to.z, 1);
			}
			if (actLeft() == 1) {
				getNavigation().stop();
				act(SALUTE, 50);
				if (random.nextInt(3) == 0) {
					say(WildSounds.FLAMINGO_HONK);
				}
				Deeds.near(level, blockPosition(), 28, "wild/flamingo_dance");
				return;
			}
		} else if (act() != 0 && !getNavigation().isDone()) {
			stopAct();
		}
		if (act() == 0 && stands() && !isLeashed()) {
			if (!isBaby() && !level.isDarkOutside() && random.nextInt(2600) == 0) {
				dance();
			} else if (random.nextInt(50) == 0) {
				int what = random.nextInt(6);
				if (what < 3 && isInWater()) {
					act(FEED, 120 + random.nextInt(240));
				} else if (what == 3 || level.isDarkOutside()) {
					act(ONE, 300 + random.nextInt(600));
				} else {
					Vec3 to = shallow(level, position(), 5);
					if (to != null) {
						getNavigation().moveTo(to.x, to.y, to.z, 1);
					}
				}
				calm = 30 + random.nextInt(60);
			}
		}
		if (--rest <= 0 && act() == 0 && scared == 0 && !isBaby() && !isLeashed()) {
			rest = 2400 + random.nextInt(3600);
			if (isWild() && !level.isDarkOutside()) {
				upAndAway(level, position().add(random.nextGaussian(), 0, random.nextGaussian()));
			}
		}
	}

	/** Starts the dance, if there are enough to dance it. */
	boolean dance() {
		List<Flamingo> all = flock(8);
		if (all.size() < 3) {
			return false;
		}
		Vec3 way = Vec3.directionFromRotation(0, random.nextFloat() * 360);
		for (Flamingo f : all) {
			if (f.scared == 0 && !f.isBaby()) {
				f.join(way);
			}
		}
		join(way);
		return true;
	}

	private void join(Vec3 way) {
		march = way;
		getNavigation().stop();
		stopAct();
		act(HIGH, 270);
		calm = 200;
	}

	/** They all go to the same water, one after the other. */
	private void upAndAway(ServerLevel level, Vec3 from) {
		Vec3 to = null;
		for (int i = 0; i < 5 && (to == null || to.distanceToSqr(from) < 16 * 16); i++) {
			Vec3 maybe = shallow(level, position(), 34);
			to = maybe == null ? to : maybe;
		}
		if (to == null || to.distanceToSqr(from) < 12 * 12) {
			Vec3 away = position().add(awayFrom(from, position()).scale(26));
			to = new Vec3(away.x, top(level, Mth.floor(away.x), Mth.floor(away.z)), away.z);
		}
		List<Flamingo> all = flock(12);
		say(WildSounds.FLAMINGO_HONK);
		goTo = to;
		scared = 1;
		for (Flamingo f : all) {
			if (f.scared == 0) {
				f.scared = 2 + random.nextInt(16);
				f.goTo = to;
			}
		}
		if (all.size() >= 3) {
			Deeds.near(level, blockPosition(), 32, "wild/flamingo_cloud");
		}
	}

	private void fly(ServerLevel level) {
		if (goTo != null) {
			Vec3 to = shallow(level, goTo, 4);
			flyTo(to == null ? goTo.add(random.nextGaussian() * 2, 0, random.nextGaussian() * 2) : to, cruisingPace(), true);
			goTo = null;
		} else {
			lost(level);
		}
	}

	/** Water one block deep with a firm bottom. */
	private @Nullable Vec3 shallow(ServerLevel level, Vec3 around, int far) {
		for (int i = 0; i < 40; i++) {
			int x = Mth.floor(around.x) + random.nextInt(far * 2 + 1) - far, z = Mth.floor(around.z) + random.nextInt(far * 2 + 1) - far;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			BlockPos p = new BlockPos(x, top(level, x, z) - 1, z);
			if (Math.abs(p.getY() - getY()) < 12 && level.getFluidState(p).is(FluidTags.WATER) && level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) {
				return Vec3.atBottomCenterOf(p);
			}
		}
		return null;
	}

	@Override
	protected void lost(ServerLevel level) {
		Vec3 to = shallow(level, position(), 24);
		if (to == null) {
			to = perch(5, 24, false);
		}
		if (to != null) {
			flyTo(to, cruisingPace(), true);
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			upAndAway(level, by == null ? position().add(1, 0, 0) : by.position());
		}
	}

	@Override
	protected float actPace(int act) {
		return act == SALUTE ? 0.14f : 0.06f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return random.nextInt(3) == 0 ? WildSounds.FLAMINGO_HONK : null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.FLAMINGO_HONK;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.FLAMINGO_HONK;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.5f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
