package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.villagers.Towns;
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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Squirrels run up a tree when someone comes, leap from one treetop to the next, and bury nuts in fall. They forget some of those,
 * and a young tree grows there.
 */
public class Squirrel extends WildAnimal {
	public static final int EAT = 1, DIG = 2;
	private static final Gait GAIT = new Gait(3.6f, 0.36f);
	private static final double CLIMB = 0.17;
	private static final Map<Block, Block> YOUNG = Map.of(Blocks.OAK_LEAVES, Blocks.OAK_SAPLING, Blocks.BIRCH_LEAVES, Blocks.BIRCH_SAPLING, Blocks.SPRUCE_LEAVES, Blocks.SPRUCE_SAPLING,
		Blocks.CHERRY_LEAVES, Blocks.CHERRY_SAPLING, Blocks.JUNGLE_LEAVES, Blocks.JUNGLE_SAPLING, Blocks.ACACIA_LEAVES, Blocks.ACACIA_SAPLING,
		Blocks.RED_POPLAR_LEAVES, Blocks.POPLAR_SAPLING, Blocks.ORANGE_POPLAR_LEAVES, Blocks.POPLAR_SAPLING, Blocks.YELLOW_POPLAR_LEAVES, Blocks.POPLAR_SAPLING);
	/** 0 on its feet, 1 up a trunk, 2 down it. */
	private static final EntityDataAccessor<Integer> TRUNK = SynchedEntityData.defineId(Squirrel.class, EntityDataSerializers.INT);

	enum Way {
		GROUND, TO_TREE, UP, TOP, LEAP, DOWN
	}

	private Way way = Way.GROUND;
	/** The trunk it goes for, and the side it climbs. */
	private @Nullable BlockPos trunk;
	private Direction side = Direction.NORTH;
	private int time;

	public static final List<String> COATS = List.of("red", "gray", "black", "white");

	public Squirrel(EntityType<? extends Squirrel> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 5).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{80, 4, 13, 3} : new int[]{52, 28, 17, 3};
	}

	@Override
	protected Component getTypeName() {
		return coat() > 0 ? Component.translatable("entity.livingseasons.squirrel." + coatName()) : super.getTypeName();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(TRUNK, 0);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(3, new BreedGoal(this, 0.9));
		goalSelector.addGoal(4, new TemptGoal(this, 0.8, this::isFood, false));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.95) {
			{
				setInterval(50);
			}

			@Override
			public boolean canUse() {
				return way == Way.GROUND && act() == 0 && super.canUse();
			}
		});
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	public boolean isClimbing() {
		return entityData.get(TRUNK) != 0;
	}

	/** Head first down a trunk. */
	public boolean isGoingDown() {
		return entityData.get(TRUNK) == 2;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.SWEET_BERRIES) || stack.is(Items.PUMPKIN_SEEDS);
	}

	@Override
	protected float actPace(int act) {
		return 0.14f;
	}

	@Override
	protected void live(ServerLevel level) {
		time++;
		switch (way) {
			case GROUND -> onTheGround(level);
			case TO_TREE -> {
				if (trunk == null || time > 160) {
					go(Way.GROUND);
				} else if (foot(trunk, side).distanceToSqr(position()) < 0.7 * 0.7) {
					getNavigation().stop();
					go(Way.UP);
				} else if (getNavigation().isDone()) {
					Vec3 at = foot(trunk, side);
					if (time > 100 || !getNavigation().moveTo(at.x, at.y, at.z, 1.25)) {
						getMoveControl().setWantedPosition(at.x, at.y, at.z, 1.1);
					}
				}
			}
			case UP, DOWN -> climb(level);
			case TOP -> inTheTop(level);
			case LEAP -> {
				if (onGround() && time > 4 || time > 60) {
					go(isUpThere(level) ? Way.TOP : Way.GROUND);
				}
			}
		}
	}

	void go(Way next) {
		way = next;
		time = 0;
		entityData.set(TRUNK, next == Way.UP ? 1 : next == Way.DOWN ? 2 : 0);
		boolean climbs = next == Way.UP || next == Way.DOWN;
		setNoGravity(climbs);
		noPhysics = climbs;
		if (climbs) {
			getNavigation().stop();
			stopAct();
		}
	}

	private void onTheGround(ServerLevel level) {
		if ((tickCount + getId()) % 5 == 0) {
			Entity scare = scare(level);
			if (scare != null) {
				stopAct();
				if (findTree(level)) {
					if (random.nextInt(3) == 0) {
						say(WildSounds.SQUIRREL_CHATTER);
					}
				} else if (getNavigation().isDone()) {
					Vec3 to = position().add(WildBird.awayFrom(scare.position(), position()).scale(9));
					getNavigation().moveTo(to.x, to.y, to.z, 1.25);
				}
				return;
			}
		}
		if (act() == EAT && actLeft() % 25 == 5) {
			say(WildSounds.SQUIRREL_EAT);
		} else if (act() == DIG) {
			BlockState soil = level.getBlockState(blockPosition().below());
			if (actLeft() % 6 == 0) {
				Vec3 at = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(0.25));
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, soil), at.x, at.y + 0.05, at.z, 3, 0.05, 0.02, 0.05, 0.05);
				playSound(net.minecraft.sounds.SoundEvents.ROOTED_DIRT.hitSound().get(), 0.3f, 1.6f);
			}
		}
		if (!isIdle()) {
			return;
		}
		if (random.nextInt(120) == 0) {
			act(EAT, 80 + random.nextInt(80));
			calm = 60;
		} else if (SeasonClock.isActive() && SeasonClock.season() == Season.FALL && random.nextInt(260) == 0 && level.getBlockState(blockPosition().below()).is(BlockTags.SUBSTRATE_OVERWORLD)) {
			act(DIG, 60);
			calm = 300;
		} else if (random.nextInt(260) == 0) {
			findTree(level);
		}
	}

	@Override
	protected void actEnded(int act) {
		if (act == DIG && actLeft() <= 1 && level() instanceof ServerLevel level) {
			Deeds.near(level, blockPosition(), 16, "wild/nut");
			if (random.nextInt(6) == 0) {
				plant(level, blockPosition());
			}
		}
	}

	/** A forgotten nut comes up, where a tree disturbs nobody: under the open sky, away from homes, fields and other trees. */
	static boolean plant(ServerLevel level, BlockPos at) {
		if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || !level.isEmptyBlock(at) || !level.getBlockState(at.below()).is(Blocks.GRASS_BLOCK) || !level.canSeeSky(at) || Towns.at(level, at) != null) {
			return false;
		}
		Block leaves = null;
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-9, -3, -9), at.offset(9, 9, 9))) {
			BlockState s = level.getBlockState(p);
			if (s.isAir()) {
				continue;
			}
			int near = Math.max(Math.abs(p.getX() - at.getX()), Math.abs(p.getZ() - at.getZ()));
			if (s.is(BlockTags.SAPLINGS) || s.is(Blocks.FARMLAND) || s.is(BlockTags.PLANKS) || s.is(BlockTags.DOORS) || s.is(BlockTags.FENCES) || s.is(Blocks.TORCH) || s.is(Blocks.DIRT_PATH) || s.is(BlockTags.WALLS)
				|| near <= 3 && (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES))) {
				return false;
			}
			if (YOUNG.containsKey(s.getBlock())) {
				leaves = s.getBlock();
			}
		}
		if (leaves == null) {
			return false;
		}
		level.setBlockAndUpdate(at, YOUNG.get(leaves).defaultBlockState());
		return true;
	}

	/** The nearest tree one can climb. */
	private boolean findTree(ServerLevel level) {
		for (BlockPos near : BlockPos.withinBoxByManhattanDistance(blockPosition(), 10, 1, 10)) {
			BlockPos p = near.immutable();
			if (!WildAnimal.isThere(level, p) || !level.getBlockState(p).is(BlockTags.LOGS)) {
				continue;
			}
			while (level.getBlockState(p.below()).is(BlockTags.LOGS)) {
				p = p.below();
			}
			for (Direction d : Direction.Plane.HORIZONTAL.shuffledCopy(random)) {
				if (isClimbable(level, p, d)) {
					trunk = p;
					side = d;
					go(Way.TO_TREE);
					return true;
				}
			}
		}
		return false;
	}

	/** Logs from the ground to the leaves with nothing but leaves beside them. */
	private static boolean isClimbable(Level level, BlockPos base, Direction side) {
		BlockPos p = base;
		for (int i = 0; i < 30; i++, p = p.above()) {
			BlockPos next = p.relative(side);
			BlockState beside = level.getBlockState(next);
			if (beside.is(BlockTags.LEAVES)) {
				return i >= 2;
			}
			if (!level.getBlockState(p).is(BlockTags.LOGS) || !beside.getCollisionShape(level, next).isEmpty()) {
				return false;
			}
		}
		return false;
	}

	/** Where it holds on to a trunk. */
	private static Vec3 foot(BlockPos trunk, Direction side) {
		return Vec3.atBottomCenterOf(trunk).add(side.getStepX() * 0.72, 0, side.getStepZ() * 0.72);
	}

	private void climb(ServerLevel level) {
		if (trunk == null || time > 260) {
			go(Way.GROUND);
			return;
		}
		Vec3 at = foot(trunk, side);
		boolean up = way == Way.UP;
		if (!up && !level.getBlockState(BlockPos.containing(at.x, getY() - 0.25, at.z)).getCollisionShape(level, BlockPos.containing(at.x, getY() - 0.25, at.z)).isEmpty()
			&& !level.getBlockState(BlockPos.containing(at.x, getY() - 0.25, at.z)).is(BlockTags.LEAVES)) {
			setPos(at.x, Mth.floor(getY() - 0.25) + 1, at.z);
			go(Way.GROUND);
			calm = 60;
			return;
		}
		if (up) {
			int top = top(level, Mth.floor(at.x), Mth.floor(at.z));
			if (getY() >= top - 0.05) {
				setPos(at.x, top, at.z);
				go(Way.TOP);
				calm = 40;
				return;
			}
		}
		setDeltaMovement((at.x - getX()) * 0.3, up ? CLIMB : -CLIMB, (at.z - getZ()) * 0.3);
		setYRot(side.getOpposite().toYRot());
		yBodyRot = yHeadRot = getYRot();
		if (time % 14 == 0 && level.getBlockState(blockPosition()).is(BlockTags.LEAVES)) {
			playSound(WildSounds.LEAVES, 1, 1);
		}
	}

	private boolean isUpThere(ServerLevel level) {
		return level.getBlockState(BlockPos.containing(getX(), getY() - 0.3, getZ())).is(BlockTags.LEAVES);
	}

	private void inTheTop(ServerLevel level) {
		if (!isUpThere(level) && onGround()) {
			go(Way.GROUND);
			return;
		}
		if (act() == EAT && actLeft() % 25 == 5) {
			say(WildSounds.SQUIRREL_EAT);
		}
		if (!onGround() || act() != 0 || time % 10 != 0) {
			return;
		}
		if (random.nextInt(8) == 0) {
			act(EAT, 80);
		} else if (random.nextInt(9) == 0 && scare(level) != null) {
			say(WildSounds.SQUIRREL_CHATTER);
		} else if (random.nextInt(5) == 0) {
			leap(level);
		} else if (time > 300 && random.nextInt(8) == 0 && scare(level) == null && findWayDown(level)) {
			go(Way.DOWN);
		}
	}

	/** A trunk close below that it can climb down. */
	private boolean findWayDown(ServerLevel level) {
		for (BlockPos p : BlockPos.withinBoxByManhattanDistance(blockPosition().below(4), 3, 5, 3)) {
			if (level.getBlockState(p).is(BlockTags.LOGS) && !level.getBlockState(p.below()).is(BlockTags.LOGS)) {
				for (Direction d : Direction.Plane.HORIZONTAL.shuffledCopy(random)) {
					if (isClimbable(level, p, d)) {
						trunk = p.immutable();
						side = d;
						return true;
					}
				}
			}
		}
		return false;
	}

	/** To another spot in the treetops, in one leap. */
	private void leap(ServerLevel level) {
		for (int i = 0; i < 16; i++) {
			int dx = random.nextInt(11) - 5, dz = random.nextInt(11) - 5, x = getBlockX() + dx, z = getBlockZ() + dz;
			if (Math.abs(dx) + Math.abs(dz) < 2 || !WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int y = top(level, x, z);
			if (Math.abs(y - getY()) > 2.5 || !level.getBlockState(new BlockPos(x, y - 1, z)).is(BlockTags.LEAVES)) {
				continue;
			}
			Vec3 d = new Vec3(x + 0.5 - getX(), y - getY(), z + 0.5 - getZ());
			// How it must jump to come down there: gravity 0.08 and air that slows it by 0.98 up and down and 0.91 along.
			int ticks = (int) (7 + d.horizontalDistance() * 1.5 + Math.max(0, d.y) * 2);
			double fall = 0, keep = 1, sum = 0, along = 0, slow = 1;
			for (int t = 0; t < ticks; t++) {
				sum += keep;
				keep *= 0.98;
				along += slow;
				slow *= 0.91;
				fall += 0.08 * 0.98 * (1 - Math.pow(0.98, t)) / 0.02;
			}
			setDeltaMovement(d.x / along, (d.y + 0.3 + fall) / sum, d.z / along);
			setYRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90);
			yBodyRot = yHeadRot = getYRot();
			setOnGround(false);
			needsSync = true;
			playSound(WildSounds.LEAVES, 1, 1.1f);
			go(Way.LEAP);
			return;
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
	public boolean causeFallDamage(double distance, float modifier, DamageSource source) {
		return false;
	}

	private @Nullable Entity scare(ServerLevel level) {
		Player player = level.getNearestPlayer(getX(), getY(), getZ(), 9, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
		if (player != null && !(!isWild() && isFood(player.getMainHandItem())) && distanceToSqr(player) < Mth.square(player.isDiscrete() ? 2 : WildAnimals.isLoud(player) ? 9 : 6)) {
			return player;
		}
		return level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, around(6, 3), a -> a instanceof Fox || a instanceof Wolf).stream().findFirst().orElse(null);
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (way == Way.GROUND) {
			findTree(level);
		}
	}

	@Override
	public boolean isPushable() {
		return !isClimbing() && super.isPushable();
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return SeasonClock.isActive() && SeasonClock.season() == Season.WINTER ? null : WildSounds.SQUIRREL_CHATTER;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 900;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.SQUIRREL_CHATTER;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.SQUIRREL_CHATTER;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
