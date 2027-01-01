package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Beavers gnaw at trees beside the water and carry sticks home. When someone comes too close, one slaps the water with its tail. */
public class Beaver extends WildSwimmer {
	public static final int GNAW = 1, SLAP = 2, STICK = 1;
	private static final Gait GAIT = new Gait(0.7f, 0.8f, 2.7f, 0.42f);
	public static final List<String> COATS = List.of("brown", "dark", "golden");

	private @Nullable BlockPos tree;
	private boolean alarm;
	private int quiet;

	public Beaver(EntityType<? extends Beaver> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 14).add(Attributes.MOVEMENT_SPEED, 0.14).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{45, 45, 10} : new int[]{65, 20, 15};
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(1, new PanicGoal(this, 1.7));
		goalSelector.addGoal(3, new BreedGoal(this, 0.9));
		goalSelector.addGoal(4, new TemptGoal(this, 1, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.2));
		goalSelector.addGoal(6, new Stroll(0.9, 240));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	@Override
	protected double swimPace() {
		return 0.14;
	}

	@Override
	protected float beatsPerTick() {
		return 0.048f;
	}

	public boolean hasStick() {
		return kind() == STICK;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(net.minecraft.tags.ItemTags.SAPLINGS) || stack.is(Items.APPLE) || stack.is(Items.CARROT);
	}

	private @Nullable Player intruder(ServerLevel level) {
		if (!isWild()) {
			return null;
		}
		Player near = level.getNearestPlayer(getX(), getY(), getZ(), 9, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
		return near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 2.2 : WildAnimals.isLoud(near) ? 9 : 5) ? near : null;
	}

	@Override
	protected boolean ownWay(ServerLevel level) {
		if (quiet > 0) {
			quiet--;
		}
		if (act() == SLAP) {
			drift(level, 0.34);
			if (actLeft() == 10) {
				playSound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.7f, 1.2f);
				Vec3 back = position().subtract(Vec3.directionFromRotation(0, getYRot()).scale(0.9));
				level.sendParticles(ParticleTypes.SPLASH, back.x, getY() + 0.5, back.z, 40, 0.3, 0.1, 0.3, 0.3);
				Deeds.near(level, blockPosition(), 16, "wild/beaver_slap");
				level.getEntitiesOfClass(Beaver.class, around(14, 5), b -> b != this).forEach(b -> b.toSea(random.nextInt(10)));
			}
			return true;
		}
		if (alarm || quiet <= 0 && tickCount % 10 == 0 && intruder(level) != null) {
			drift(level, 0.34);
			if (getY() + 0.5 > top(level, getBlockX(), getBlockZ()) - 0.3) {
				alarm = false;
				quiet = 400;
				act(SLAP, 18);
			}
			return true;
		}
		if (hasStick() && random.nextInt(500) == 0) {
			setKind(0); // it is part of a dam now
		}
		return false;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (!isOnLand()) {
			tree = null;
			return;
		}
		if (tickCount % 10 == 0 && intruder(level) != null) {
			stopAct();
			tree = null;
			alarm = quiet <= 0;
			toSea(0);
			return;
		}
		if (act() == GNAW) {
			gnaw(level);
		} else if (tree != null) {
			if (!getNavigation().isDone()) {
				return;
			}
			if (Vec3.atCenterOf(tree).subtract(position()).horizontalDistance() < 1.75) {
				act(GNAW, 120 + random.nextInt(100));
				Deeds.near(level, blockPosition(), 16, "wild/beaver_gnaw");
			} else {
				tree = null;
			}
		} else if (!hasStick() && !isBaby() && isIdle() && random.nextInt(50) == 0) {
			tree = tree(level);
		}
	}

	private void gnaw(ServerLevel level) {
		if (tree == null || !level.getBlockState(tree).is(BlockTags.LOGS)) {
			stopAct();
			return;
		}
		Vec3 to = Vec3.atCenterOf(tree).subtract(position());
		turn(to);
		if (actLeft() % 34 == 20) {
			playSound(WildSounds.BEAVER_GNAW, 1, 1);
		}
		if (actLeft() % 5 == 0) {
			Vec3 at = position().add(to.multiply(1, 0, 1).scale(0.6));
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(tree)), at.x, getY() + 0.55, at.z, 2, 0.1, 0.1, 0.1, 0.05);
		}
	}

	@Override
	protected void actEnded(int act) {
		if (act == GNAW && tree != null && actLeft() <= 0) {
			setKind(STICK);
			tree = null;
			toSea(20 + random.nextInt(60));
		}
	}

	/** The foot of a tree close by, and off to the side of it that is free. */
	private @Nullable BlockPos tree(ServerLevel level) {
		List<BlockPos> feet = BlockPos.betweenClosedStream(blockPosition().offset(-8, -1, -8), blockPosition().offset(8, 2, 8))
			.filter(p -> level.getBlockState(p).is(BlockTags.LOGS) && level.getBlockState(p.above()).is(BlockTags.LOGS) && !level.getBlockState(p.below()).is(BlockTags.LOGS))
			.map(BlockPos::immutable).sorted(java.util.Comparator.comparingDouble(p -> p.distSqr(blockPosition()))).limit(3).toList();
		for (BlockPos p : feet) {
			for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
				BlockPos side = p.relative(d);
				if (level.getBlockState(side).getCollisionShape(level, side).isEmpty() && level.getFluidState(side).isEmpty() && level.getBlockState(side.below()).isFaceSturdy(level, side.below(), net.minecraft.core.Direction.UP)
					&& getNavigation().moveTo(side.getX() + 0.5, side.getY(), side.getZ() + 0.5, 1)) {
					return p;
				}
			}
		}
		return null;
	}

	@Override
	protected float actPace(int act) {
		return act == SLAP ? 0.3f : 0.09f;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.5f : 1) + (random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.BEAVER_GNAW;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.BEAVER_GNAW;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
