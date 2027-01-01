package net.livingseasons.robbers;

import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.guards.Guard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.Locale;

/**
 * One of a gang that camps beside a road. They stay close to their camp, and harm players and those who fight for them, but no
 * villagers and no animals. They never spawn by themselves: a camp brings them, or a spawn egg.
 */
public class Robber extends Monster implements RangedAttackMob {
	public enum Rank {
		CUTTHROAT(20, 2, 3.5, 0.31, 1, 6), ARCHER(16, 1, 3, 0.3, 1, 6), CHIEF(56, 6, 5.5, 0.3, 1.12, 30);

		final double health;
		final double armor;
		final double damage;
		final double speed;
		final double scale;
		final int xp;

		Rank(double health, double armor, double damage, double speed, double scale, int xp) {
			this.health = health;
			this.armor = armor;
			this.damage = damage;
			this.speed = speed;
			this.scale = scale;
			this.xp = xp;
		}
	}

	public static final int LOOKS = 3;
	/** How far they see someone by day and by night, and how far they run after them from their camp. */
	private static final int SEES = 17, SEES_AT_NIGHT = 9, LEASH = 30;

	private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Robber.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> RANK = SynchedEntityData.defineId(Robber.class, EntityDataSerializers.INT);

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("robber"));
	public static final EntityType<Robber> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Robber>of(Robber::new, MobCategory.MONSTER)
		.sized(0.6f, 1.95f).eyeHeight(1.62f).ridingOffset(-0.6f).clientTrackingRange(8).build(KEY));

	/** The number of their camp, or 0. */
	private int camp;
	/** Stays on the watchtower. */
	private boolean posted;
	private @Nullable Goal fight;

	public Robber(EntityType<? extends Robber> type, Level level) {
		super(type, level);
		if (getNavigation() instanceof GroundPathNavigation ground) {
			ground.setCanOpenDoors(false);
		}
	}

	static AttributeSupplier.Builder attributes() {
		return Monster.createMonsterAttributes().add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1.05);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(LOOK, 0);
		data.define(RANK, 0);
	}

	public Rank rank() {
		return Rank.values()[Math.clamp(entityData.get(RANK), 0, Rank.values().length - 1)];
	}

	public int look() {
		return entityData.get(LOOK);
	}

	public int camp() {
		return camp;
	}

	void enlist(Rank rank, int look, int camp, boolean posted) {
		this.camp = camp;
		this.posted = posted;
		entityData.set(LOOK, Math.floorMod(look, LOOKS));
		become(rank);
		setHealth(getMaxHealth());
		wear(new ItemStack(switch (rank) {
			case CUTTHROAT -> look % LOOKS == 1 ? Items.STONE_AXE : Items.IRON_SWORD;
			case ARCHER -> Items.BOW;
			case CHIEF -> Items.IRON_AXE;
		}));
		if (camp != 0) {
			setPersistenceRequired();
		}
	}

	private void wear(ItemStack stack) {
		setItemSlot(EquipmentSlot.MAINHAND, stack);
		setDropChance(EquipmentSlot.MAINHAND, 0.04f);
	}

	private void become(Rank rank) {
		entityData.set(RANK, rank.ordinal());
		xpReward = rank.xp;
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(rank.health);
		getAttribute(Attributes.ARMOR).setBaseValue(rank.armor);
		getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(rank.damage);
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(rank.speed);
		getAttribute(Attributes.SCALE).setBaseValue(rank.scale);
		getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(rank == Rank.CHIEF ? 0.5 : 0);
		if (fight != null) {
			goalSelector.removeGoal(fight);
		}
		fight = rank == Rank.ARCHER ? new Shoot() : new MeleeAttackGoal(this, 1.05, true);
		goalSelector.addGoal(2, fight);
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("livingseasons.robber." + rank().name().toLowerCase(Locale.ROOT));
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData group) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, group);
		float roll = random.nextFloat();
		enlist(roll < 0.35f ? Rank.ARCHER : roll > 0.9f ? Rank.CHIEF : Rank.CUTTHROAT, random.nextInt(LOOKS), 0, false);
		return data;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("rank", rank().ordinal());
		output.putInt("look", look());
		output.putInt("camp", camp);
		output.putBoolean("posted", posted);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		float health = input.getFloatOr("Health", getMaxHealth());
		become(Rank.values()[Math.clamp(input.getIntOr("rank", 0), 0, Rank.values().length - 1)]);
		super.readAdditionalSaveData(input);
		entityData.set(LOOK, Math.floorMod(input.getIntOr("look", 0), LOOKS));
		camp = input.getIntOr("camp", 0);
		posted = input.getBooleanOr("posted", false);
		setHealth(health);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.9) {
			@Override
			public boolean canUse() {
				return !posted && super.canUse();
			}
		});
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.6, 0.002f) {
			@Override
			public boolean canUse() {
				return !posted && super.canUse();
			}
		});
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Robber.class, 6));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this, Robber.class).setAlertOthers());
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, (target, level) -> isFoe(target) && inReach(target)) {
			@Override
			protected double getFollowDistance() {
				return level().isDarkOutside() ? SEES_AT_NIGHT : SEES;
			}
		});
	}

	/** Whom they rob. */
	private static boolean isFoe(LivingEntity target) {
		return target instanceof Player || target instanceof Ally ally && !ally.isWaiting() || target instanceof Guard guard && !guard.isGuide();
	}

	private boolean inReach(LivingEntity target) {
		return !hasHome() || target.blockPosition().distSqr(getHomePosition()) < LEASH * LEASH;
	}

	@Override
	public boolean canAttack(LivingEntity target) {
		return (isFoe(target) || target instanceof IronGolem || target instanceof Dragon dragon && !(dragon instanceof net.livingseasons.dragon.Drake drake && drake.isFree()) || target instanceof Wolf) && super.canAttack(target);
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		boolean calm = getTarget() == null;
		super.setTarget(target);
		if (calm && getTarget() != null && camp != 0 && level() instanceof ServerLevel level) {
			playSound(SoundEvents.PILLAGER_CELEBRATE, 1, rank() == Rank.CHIEF ? 0.7f : 1);
			for (Robber other : level.getEntitiesOfClass(Robber.class, getBoundingBox().inflate(14), r -> r != this && r.camp == camp && r.getTarget() == null)) {
				other.setTarget(target);
			}
		}
	}

	@Override
	public void performRangedAttack(LivingEntity target, float power) {
		Ally.shoot(this, target, (float) getAttributeValue(Attributes.ATTACK_DAMAGE), rangedAttackUncertainty(level()));
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (tickCount % 20 == 0) {
			if (camp != 0 && RobberCamps.get(level, camp) == null) {
				discard(); // the camp was given up while they were out of the world
				return;
			}
			LivingEntity target = getTarget();
			if (target != null && !inReach(target)) {
				setTarget(null);
			}
		}
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return camp == 0 && super.canUsePortal(ignorePassenger);
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return SoundEvents.PILLAGER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PILLAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PILLAGER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return rank() == Rank.CHIEF ? 0.75f : super.getVoicePitch();
	}

	/** Keeps a distance and shoots. The one on the watchtower stays up there. */
	private final class Shoot extends Goal {
		private int wait;

		Shoot() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return getTarget() != null && getTarget().isAlive();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			setAggressive(true);
			wait = 25;
		}

		@Override
		public void stop() {
			setAggressive(false);
			getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity target = getTarget();
			if (target == null) {
				return;
			}
			getLookControl().setLookAt(target, 30, 30);
			boolean sees = getSensing().hasLineOfSight(target);
			double far = distanceTo(target);
			if (!posted) {
				if (sees && far < 13) {
					getNavigation().stop();
				} else if (tickCount % 10 == 0) {
					getNavigation().moveTo(target, 1);
				}
			}
			if (--wait <= 0 && sees && far < 26) {
				wait = 45 + getRandom().nextInt(20);
				performRangedAttack(target, 1);
			}
		}
	}

	/** Whether a hit of theirs counts. Those who can't fight back have nothing to fear. */
	static boolean mayHarm(Entity target) {
		return !(target instanceof Robber || target instanceof net.minecraft.world.entity.npc.villager.AbstractVillager
			|| target instanceof net.minecraft.world.entity.animal.Animal && !(target instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwnerReference() != null));
	}
}
