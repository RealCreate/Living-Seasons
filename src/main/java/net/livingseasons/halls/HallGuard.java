package net.livingseasons.halls;

import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.guards.Guard;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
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

import java.util.Locale;

/** Someone who stayed behind in the hall of their house, and became part of it. They wake when a stranger comes into their room. */
public class HallGuard extends Monster implements RangedAttackMob {
	public enum Rank {
		BLADE(26, 4, 5, 0.29, 1, 8), ARCHER(20, 2, 4, 0.28, 1, 8), CHAMPION(60, 8, 8, 0.25, 1.25, 30);

		final double health, armor, damage, speed, scale;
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

	private static final EntityDataAccessor<Integer> HOUSE = SynchedEntityData.defineId(HallGuard.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> RANK = SynchedEntityData.defineId(HallGuard.class, EntityDataSerializers.INT);
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("hall_guard"));
	public static final EntityType<HallGuard> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<HallGuard>of(HallGuard::new, MobCategory.MONSTER)
		.sized(0.6f, 1.95f).eyeHeight(1.7f).fireImmune().clientTrackingRange(8).build(KEY));

	/** The hall it belongs to, and which filling of it. */
	private String hall = "";
	private int filling;
	private @Nullable Goal fight;

	public HallGuard(EntityType<? extends HallGuard> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return Monster.createMonsterAttributes().add(Attributes.FOLLOW_RANGE, 24).add(Attributes.STEP_HEIGHT, 1.05);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(HOUSE, 0).define(RANK, 0);
	}

	public House house() {
		return House.values()[Math.clamp(entityData.get(HOUSE), 0, House.values().length - 1)];
	}

	public Rank rank() {
		return Rank.values()[Math.clamp(entityData.get(RANK), 0, Rank.values().length - 1)];
	}

	void enlist(House house, Rank rank, String hall, int filling) {
		this.hall = hall;
		this.filling = filling;
		entityData.set(HOUSE, (house == House.CLOSED ? House.FOUR[random.nextInt(4)] : house).ordinal());
		become(rank);
		setHealth(getMaxHealth());
		setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(switch (rank) {
			case BLADE -> house() == House.HOLLOW ? Items.IRON_HOE : house() == House.THORN ? Items.STONE_SWORD : Items.IRON_SWORD;
			case ARCHER -> Items.BOW;
			case CHAMPION -> house() == House.CINDER ? Items.MACE : Items.IRON_AXE;
		}));
		setDropChance(EquipmentSlot.MAINHAND, 0);
		if (!hall.isEmpty()) {
			setPersistenceRequired();
		}
	}

	private void become(Rank rank) {
		entityData.set(RANK, rank.ordinal());
		xpReward = rank.xp;
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(rank.health);
		getAttribute(Attributes.ARMOR).setBaseValue(rank.armor);
		getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(rank.damage);
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(rank.speed);
		getAttribute(Attributes.SCALE).setBaseValue(rank.scale);
		getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(rank == Rank.CHAMPION ? 0.7 : 0.1);
		if (fight != null) {
			goalSelector.removeGoal(fight);
		}
		fight = rank == Rank.ARCHER ? new RangedBowAttackGoal<>(this, 1, 28, 14) : new MeleeAttackGoal(this, 1, true);
		goalSelector.addGoal(2, fight);
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("livingseasons.hall_guard." + house().id + "." + rank().name().toLowerCase(Locale.ROOT));
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData group) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, group);
		if (hall.isEmpty()) {
			enlist(House.FOUR[random.nextInt(4)], Rank.values()[random.nextInt(3)], "", 0);
		}
		return data;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this, HallGuard.class, Keeper.class));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, (target, level) -> isFoe(target)));
	}

	private static boolean isFoe(LivingEntity target) {
		return target instanceof Player || target instanceof Ally ally && !ally.isWaiting() || target instanceof Guard guard && !guard.isGuide();
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && target instanceof LivingEntity who && (rank() == Rank.CHAMPION || random.nextInt(3) == 0)) {
			Halls.afflict(who, house(), 50);
		}
		return hit;
	}

	@Override
	public void performRangedAttack(LivingEntity target, float power) {
		Ally.shoot(this, target, (float) getAttributeValue(Attributes.ATTACK_DAMAGE), 5);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (tickCount % 40 == 0 && !hall.isEmpty()) {
			// The hall was filled again while it was out of the world.
			Halls.Found here = Halls.at(level, blockPosition());
			if (here != null && here.key().equals(hall) && here.state().filling() != filling) {
				discard();
			}
		}
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (level().isClientSide() && random.nextInt(12) == 0) {
			level().addParticle(new DustParticleOptions(random.nextBoolean() ? house().color : house().second, 0.8f), getRandomX(0.5), getRandomY(), getRandomZ(0.5), 0, 0.02, 0);
		}
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return hall.isEmpty() && super.canUsePortal(ignorePassenger);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return house() == House.THORN ? SoundEvents.CREAKING_AMBIENT : house() == House.FROST ? SoundEvents.STRAY_AMBIENT : SoundEvents.WITHER_SKELETON_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return house() == House.THORN ? SoundEvents.CREAKING_SWAY : house() == House.FROST ? SoundEvents.STRAY_HURT : SoundEvents.WITHER_SKELETON_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return house() == House.THORN ? SoundEvents.CREAKING_DEATH : house() == House.FROST ? SoundEvents.STRAY_DEATH : SoundEvents.WITHER_SKELETON_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return rank() == Rank.CHAMPION ? 0.7f : super.getVoicePitch();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("house", house().ordinal());
		output.putInt("rank", rank().ordinal());
		output.putString("hall", hall);
		output.putInt("filling", filling);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		float health = input.getFloatOr("Health", getMaxHealth());
		become(Rank.values()[Math.clamp(input.getIntOr("rank", 0), 0, Rank.values().length - 1)]);
		super.readAdditionalSaveData(input);
		entityData.set(HOUSE, Math.clamp(input.getIntOr("house", 0), 0, 3));
		hall = input.getStringOr("hall", "");
		filling = input.getIntOr("filling", 0);
		setHealth(health);
	}
}
