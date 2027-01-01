package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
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
import net.minecraft.world.entity.animal.fish.AbstractFish;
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

/** Herons stand in shallow water for a long time, take a slow step, and then strike faster than one can see. */
public class Heron extends WildBird {
	public static final int STRIKE = 1, ONE = 2, FISH = 1;
	private static final int STRIKING = 90;
	private static final Gait GAIT = new Gait(0.55f, 1.5f);
	public static final List<String> COATS = List.of("gray", "egret", "purple");

	private int rest = 600 + random.nextInt(1200);

	public Heron(EntityType<? extends Heron> type, Level level) {
		super(type, level);
		setPathfindingMalus(PathType.WATER, 0);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, 0.13).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{80, 15, 5} : new int[]{45, 35, 20};
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.heron." + coatName());
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new BreedGoal(this, 0.9));
		goalSelector.addGoal(4, new TemptGoal(this, 1, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.1));
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.COD) || stack.is(Items.SALMON);
	}

	@Override
	public boolean hasFish() {
		return kind() == FISH;
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	protected double cruisingPace() {
		return 0.34;
	}

	@Override
	protected float beatsPerTick() {
		return 0.078f;
	}

	@Override
	protected float restless() {
		return 0.6f;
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
		if ((tickCount + getId()) % 5 == 0 && isWild()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 11, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 3 : WildAnimals.isLoud(near) ? 11 : 7)) {
				say(WildSounds.HERON_CROAK);
				away(level, near.position());
				return;
			}
		}
		if (getFluidHeight(FluidTags.WATER) > 1.1 && tickCount % 20 == 0) {
			lost(level); // too deep
			return;
		}
		if (act() == STRIKE) {
			strike(level);
		} else if (act() == ONE && !getNavigation().isDone()) {
			stopAct();
		}
		boolean still = act() == 0 && calm <= 0 && getNavigation().isDone() && hurtTime == 0 && (onGround() || isInWater());
		if (still && random.nextInt(60) == 0) {
			if (isInWater() && random.nextInt(3) == 0) {
				act(STRIKE, STRIKING);
				calm = 60;
			} else if (random.nextInt(3) == 0) {
				act(ONE, 160 + random.nextInt(300));
				calm = 40;
			} else {
				Vec3 to = shallow(level, 5);
				if (to != null) {
					getNavigation().moveTo(to.x, to.y, to.z, 0.9);
				}
				calm = 40 + random.nextInt(60);
			}
		}
		if (--rest <= 0 && act() == 0 && !isBaby() && !isLeashed()) {
			rest = 900 + random.nextInt(1800);
			if (!isInWater() || random.nextInt(3) == 0) {
				lost(level);
			}
		}
	}

	/** Aims, strikes and swallows. The pose goes by the same times. */
	private void strike(ServerLevel level) {
		if (actLeft() == STRIKING - 37) {
			Vec3 at = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(1.1));
			playSound(SoundEvents.GENERIC_SPLASH, 0.25f, 1.7f);
			level.sendParticles(ParticleTypes.SPLASH, at.x, getY() + 0.95, at.z, 12, 0.1, 0.05, 0.1, 0.1);
			AbstractFish fish = level.getEntitiesOfClass(AbstractFish.class, around(2, 1), f -> !f.hasCustomName() && !f.fromBucket() && !f.isPersistenceRequired()).stream().findFirst().orElse(null);
			if (fish != null) {
				fish.discard();
			}
			if (fish != null || random.nextInt(3) != 0) {
				setKind(FISH);
				Deeds.near(level, blockPosition(), 24, "wild/heron_fish");
			}
		} else if (actLeft() == 14 && hasFish()) {
			setKind(0);
			playSound(SoundEvents.FOX_EAT, 0.4f, 0.8f);
		}
	}

	@Override
	protected void actEnded(int act) {
		if (act == STRIKE) {
			setKind(0);
		}
	}

	/** Water one block deep with a firm bottom. */
	private @Nullable Vec3 shallow(ServerLevel level, int far) {
		for (int i = 0; i < 40; i++) {
			int x = getBlockX() + random.nextInt(far * 2 + 1) - far, z = getBlockZ() + random.nextInt(far * 2 + 1) - far;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			BlockPos p = new BlockPos(x, top(level, x, z) - 1, z);
			if (Math.abs(p.getY() - getY()) < 12 && level.getFluidState(p).is(FluidTags.WATER) && level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)) {
				return Vec3.atBottomCenterOf(p);
			}
		}
		return null;
	}

	@Override
	protected void lost(ServerLevel level) {
		Vec3 to = level.isDarkOutside() ? perch(4, 24, true) : shallow(level, 24);
		if (to == null) {
			to = perch(5, 24, false);
		}
		if (to != null) {
			flyTo(to, cruisingPace(), true);
		}
	}

	private void away(ServerLevel level, Vec3 from) {
		Vec3 away = position().add(awayFrom(from, position()).scale(22));
		Vec3 to = null;
		for (int i = 0; i < 4 && (to == null || to.distanceToSqr(from) < 14 * 14); i++) {
			to = shallow(level, 28);
		}
		int x = Mth.floor(away.x), z = Mth.floor(away.z);
		flyTo(to != null && to.distanceToSqr(from) >= 14 * 14 ? to : new Vec3(away.x, top(level, x, z) + 4, away.z), cruisingPace(), to != null && to.distanceToSqr(from) >= 14 * 14);
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			away(level, by == null ? position().add(1, 0, 0) : by.position());
		}
	}

	@Override
	protected float actPace(int act) {
		return act == STRIKE ? 0.2f : 0.06f;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.5f : 1) + (random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.HERON_CROAK;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.HERON_CROAK;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
