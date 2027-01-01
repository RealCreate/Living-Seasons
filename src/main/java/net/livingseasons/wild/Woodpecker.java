package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Woodpeckers hang on the trunks of trees, hop up them and hammer. Everyone for a hundred steps around hears that. */
public class Woodpecker extends WildBird {
	public static final int DRUM = 1, CALL = 2, HOP = 3, PECK = 4;
	private static final EntityDataAccessor<Boolean> CLINGS = SynchedEntityData.defineId(Woodpecker.class, EntityDataSerializers.BOOLEAN);
	private static final Gait GAIT = new Gait(0.5f, 0.4f);
	/** How far the middle of the bird is from the middle of the trunk. */
	private static final double OUT = 0.7;
	public static final List<String> COATS = List.of("spotted", "green", "pileated", "redhead");

	private int rest = 200 + random.nextInt(400);
	/** Which way the trunk is, on the way there and on it. */
	private @Nullable Direction bark;

	public Woodpecker(EntityType<? extends Woodpecker> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 5).add(Attributes.MOVEMENT_SPEED, 0.12);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(CLINGS, false);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{58, 8, 32, 2} : new int[]{38, 26, 18, 18};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.woodpecker." + coatName());
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new BreedGoal(this, 1));
		goalSelector.addGoal(4, new TemptGoal(this, 1.2, this::isFood, false) {
			@Override
			public boolean canUse() {
				return !isClimbing() && super.canUse();
			}
		});
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.1));
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.SWEET_BERRIES) || stack.is(Items.PUMPKIN_SEEDS);
	}

	/** On the side of a trunk. */
	@Override
	public boolean isClimbing() {
		return entityData.get(CLINGS);
	}

	private void cling(boolean clings) {
		if (clings != isClimbing()) {
			entityData.set(CLINGS, clings);
			stopAct();
			setNoGravity(clings);
			setDeltaMovement(Vec3.ZERO);
		}
	}

	@Override
	protected double cruisingPace() {
		return 0.38;
	}

	@Override
	protected float beatsPerTick() {
		return 0.45f;
	}

	@Override
	protected float actPace(int act) {
		return act == DRUM ? 0.34f : act == HOP ? 0.3f : 0.2f;
	}

	@Override
	public void flyTo(Vec3 to, double blocksPerTick, boolean land) {
		cling(false);
		bark = null;
		super.flyTo(to, blocksPerTick, land);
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
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 8, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 2 : WildAnimals.isLoud(near) ? 8 : 4) && !isFood(near.getMainHandItem())) {
				if (random.nextInt(2) == 0) {
					say(WildSounds.WOODPECKER_CALL);
				}
				lost(level);
				return;
			}
		}
		if (isClimbing()) {
			hang(level);
		} else if (isInWater() || isNoGravity() || !onGround() && getDeltaMovement().y < -0.25) {
			setNoGravity(false); // one that was on a tree when the world was shut
			lost(level);
			return;
		} else if (act() == 0 && calm <= 0 && !level.isDarkOutside() && random.nextInt(90) == 0) {
			act(PECK, 26);
			calm = 30;
		}
		if (--rest <= 0 && !isLeashed() && act() == 0 && !isInLove()) {
			rest = 400 + random.nextInt(900);
			if (!level.isDarkOutside()) {
				lost(level);
			}
		}
	}

	/** Puts it on a trunk right away. */
	void hold(Direction trunk) {
		bark = trunk;
		cling(true);
		setYRot(trunk.toYRot());
		yBodyRot = yHeadRot = getYRot();
	}

	private void hang(ServerLevel level) {
		if (bark == null || !isBark(level, blockPosition(), bark)) {
			lost(level);
			return;
		}
		setYRot(bark.toYRot());
		yBodyRot = yHeadRot = getYRot();
		BlockState wood = level.getBlockState(blockPosition().relative(bark));
		if (act() == DRUM && actLeft() % 4 == 0) {
			Vec3 at = position().add(bark.getStepX() * 0.18, 0.42, bark.getStepZ() * 0.18);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, wood), at.x, at.y, at.z, 2, 0.03, 0.03, 0.03, 0.02);
		}
		setDeltaMovement(0, act() == HOP && actLeft() > 2 ? 0.055 : 0, 0);
		if (act() != 0 || calm > 0 || level.isDarkOutside()) {
			return;
		}
		int what = random.nextInt(100);
		if (what < 2) {
			drum(level);
		} else if (what < 4) {
			act(DRUM, 28); // for its dinner, not for the others
			calm = 20;
			say(WildSounds.WOODPECKER_TAP);
		} else if (what < 8 && isBark(level, BlockPos.containing(getX(), getY() + 0.9, getZ()), bark)) {
			act(HOP, 8);
			calm = 5;
		} else if (what == 8 && random.nextInt(4) == 0) {
			act(CALL, 20);
			calm = 60;
			say(WildSounds.WOODPECKER_CALL);
		}
	}

	void drum(ServerLevel level) {
		act(DRUM, 14);
		calm = 60;
		say(WildSounds.WOODPECKER_DRUM);
		Deeds.near(level, blockPosition(), 32, "wild/woodpecker_drum");
	}

	/** Free air with a trunk on that side. */
	private static boolean isBark(Level level, BlockPos p, Direction bark) {
		return level.getBlockState(p.relative(bark)).is(BlockTags.LOGS) && level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty();
	}

	/** To a trunk nearby. */
	boolean climb(ServerLevel level, int far) {
		List<BlockPos> trunks = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(blockPosition().offset(-far, 0, -far), blockPosition().offset(far, 0, far))) {
			if (WildAnimal.isThere(level, p)) {
				BlockPos top = new BlockPos(p.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ()) - 1, p.getZ());
				if (Math.abs(top.getY() - getY()) < 20 && level.getBlockState(top).is(BlockTags.LOGS)) {
					trunks.add(top);
				}
			}
		}
		for (int i = 0; i < 40 && !trunks.isEmpty(); i++) {
			BlockPos log = trunks.get(random.nextInt(trunks.size())).below(random.nextInt(7));
			if (!level.getBlockState(log).is(BlockTags.LOGS) || !level.getBlockState(log.below()).is(BlockTags.LOGS)) {
				continue;
			}
			for (Direction d : Direction.Plane.HORIZONTAL.shuffledCopy(random)) {
				Vec3 at = Vec3.atBottomCenterOf(log).add(d.getStepX() * OUT, 0.2, d.getStepZ() * OUT);
				// From the front, or the trunk itself would be in the way.
				if (isBark(level, log.relative(d), d.getOpposite()) && position().subtract(Vec3.atCenterOf(log)).dot(Vec3.atLowerCornerOf(d.getUnitVec3i())) > 1 && isOpen(level, at)) {
					flyStraight(at, 0.32);
					bark = d.getOpposite();
					return true;
				}
			}
		}
		return false;
	}

	/** Nothing but leaves in between: those let birds through. */
	private boolean isOpen(ServerLevel level, Vec3 to) {
		Vec3 from = position().add(0, 0.3, 0), way = to.add(0, 0.3, 0).subtract(from);
		int steps = (int) (way.length() * 3);
		for (int i = 1; i < steps; i++) {
			BlockPos p = BlockPos.containing(from.add(way.scale((double) i / steps)));
			BlockState state = level.getBlockState(p);
			if (!WildAnimal.isThere(level, p) || !state.is(BlockTags.LEAVES) && !state.getCollisionShape(level, p).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	@Override
	protected void arrived(ServerLevel level) {
		if (bark != null) {
			cling(true);
			calm = 20;
		}
	}

	@Override
	protected void lost(ServerLevel level) {
		if (!level.isDarkOutside() && !isBaby() && random.nextInt(5) != 0 && climb(level, 11)) {
			return;
		}
		Vec3 to = perch(4, 20, true);
		if (to != null) {
			flyTo(to, cruisingPace(), true);
			rest = Math.min(rest, 120);
		}
	}

	@Override
	public void travel(Vec3 input) {
		if (isClimbing()) {
			move(MoverType.SELF, getDeltaMovement());
		} else {
			super.travel(input);
		}
	}

	@Override
	public boolean isPushable() {
		return !isClimbing() && super.isPushable();
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			lost(level);
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.WOODPECKER_CALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.WOODPECKER_CALL;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.4f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
