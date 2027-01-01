package net.livingseasons.warband;

import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.guards.Guard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/**
 * One of an army that marches on a player. They are never saved and drop nothing: the reward comes when the whole army is
 * beaten. They harm players and those who fight for them, but no villagers, animals, blocks or fields.
 */
public class Marauder extends Monster implements RangedAttackMob {
	public enum Rank {
		BLADE(20, 4, 3.5, 0.3, 1, 5), ARCHER(16, 2, 3, 0.3, 1, 5), BRUTE(42, 6, 5, 0.26, 1.2, 10), CAPTAIN(100, 10, 6, 0.3, 1.25, 40), WARLORD(280, 14, 10, 0.3, 1.55, 150);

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

		public boolean leads() {
			return this == CAPTAIN || this == WARLORD;
		}
	}

	private static final EntityDataAccessor<Integer> CLAN = SynchedEntityData.defineId(Marauder.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> RANK = SynchedEntityData.defineId(Marauder.class, EntityDataSerializers.INT);

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("marauder"));
	public static final EntityType<Marauder> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Marauder>of(Marauder::new, MobCategory.MONSTER)
		.noLootTable().noSave().noSummon().sized(0.6f, 1.95f).eyeHeight(1.62f).ridingOffset(-0.6f).clientTrackingRange(10).build(KEY));

	private @Nullable Warband army;

	public Marauder(EntityType<? extends Marauder> type, Level level) {
		super(type, level);
		setPersistenceRequired();
		if (getNavigation() instanceof GroundPathNavigation ground) {
			ground.setCanOpenDoors(false);
		}
	}

	static AttributeSupplier.Builder attributes() {
		return Monster.createMonsterAttributes().add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.05).add(Attributes.ARMOR, 4).add(Attributes.KNOCKBACK_RESISTANCE, 0.1);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(CLAN, 0);
		data.define(RANK, 0);
	}

	public Clan clan() {
		return Clan.values()[Math.clamp(entityData.get(CLAN), 0, Clan.values().length - 1)];
	}

	public Rank rank() {
		return Rank.values()[Math.clamp(entityData.get(RANK), 0, Rank.values().length - 1)];
	}

	void enlist(@Nullable Warband army, Clan clan, Rank rank) {
		this.army = army;
		entityData.set(CLAN, clan.ordinal());
		entityData.set(RANK, rank.ordinal());
		xpReward = rank.xp;
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(rank.health);
		getAttribute(Attributes.ARMOR).setBaseValue(rank.armor);
		getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(rank.damage);
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(rank.speed);
		getAttribute(Attributes.SCALE).setBaseValue(rank.scale);
		if (rank.leads() || rank == Rank.BRUTE) {
			getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(rank == Rank.WARLORD ? 0.9 : 0.6);
		}
		setHealth(getMaxHealth());
		wear(EquipmentSlot.MAINHAND, new ItemStack(switch (rank) {
			case BLADE -> clan.blade;
			case ARCHER -> Items.BOW;
			case BRUTE, CAPTAIN -> clan.axe;
			case WARLORD -> Items.NETHERITE_AXE;
		}));
		if (rank == Rank.ARCHER) {
			goalSelector.addGoal(2, new RangedAttackGoal(this, 1, () -> 40, () -> 60, 14) {
				@Override
				public void start() {
					super.start();
					setAggressive(true);
				}

				@Override
				public void stop() {
					super.stop();
					setAggressive(false);
				}
			});
		} else {
			goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.05, true));
		}
		setCustomName(Component.translatable("livingseasons.army.rank." + rank.name().toLowerCase(java.util.Locale.ROOT), clan.title()));
		setCustomNameVisible(rank.leads());
	}

	private void wear(EquipmentSlot slot, ItemStack stack) {
		setItemSlot(slot, stack);
		setDropChance(slot, 0);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(4, new March());
		targetSelector.addGoal(1, new HurtByTargetGoal(this, Marauder.class));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, (target, level) -> isFoe(target)) {
			@Override
			protected double getFollowDistance() {
				return 24;
			}
		});
	}

	/** Whom they come for. */
	private static boolean isFoe(LivingEntity target) {
		return target instanceof Player || target instanceof Ally ally && !ally.isWaiting() || target instanceof Guard guard && !guard.isGuide() || net.livingseasons.work.Work.isOnWatch(target);
	}

	@Override
	public boolean canAttack(LivingEntity target) {
		return (isFoe(target) || target instanceof IronGolem || target instanceof Dragon dragon && !(dragon instanceof net.livingseasons.dragon.Drake drake && drake.isFree()) || target instanceof net.minecraft.world.entity.animal.wolf.Wolf) && (army == null || !army.isShutOut(this, target) || rank() == Rank.ARCHER && hasLineOfSight(target)) && super.canAttack(target);
	}

	@Override
	public void performRangedAttack(LivingEntity target, float power) {
		Ally.shoot(this, target, (float) getAttributeValue(Attributes.ATTACK_DAMAGE), rangedAttackUncertainty(level()));
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && target instanceof LivingEntity living && rank().leads()) {
			switch (clan()) {
				case FROST -> living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), this);
				case CINDER -> living.igniteForSeconds(4);
				case THORN -> living.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), this);
				case HOLLOW -> living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0), this);
			}
		}
		return hit;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (army == null || army.isOver()) {
			vanish(level);
			return;
		}
		// Whoever leads them gives the others courage.
		if (rank().leads() && tickCount % 100 == 0 && getTarget() != null) {
			for (Marauder other : level.getEntitiesOfClass(Marauder.class, getBoundingBox().inflate(10), m -> m != this)) {
				other.addEffect(new MobEffectInstance(MobEffects.SPEED, 80, 0, false, true));
			}
			level.sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY(1.1), getZ(), 4, 0.4, 0.2, 0.4, 0);
			playSound(SoundEvents.RAVAGER_ROAR, 0.8f, rank() == Rank.WARLORD ? 0.6f : 0.9f);
		}
	}

	void vanish(ServerLevel level) {
		level.sendParticles(ParticleTypes.POOF, getX(), getY(0.5), getZ(), 10, 0.3, 0.6, 0.3, 0.02);
		discard();
	}

	@Override
	protected void checkFallDamage(boolean onGround, BlockState onState, BlockPos pos) {
		if (onGround && onState.getBlock() instanceof FarmlandBlock) {
			resetFallDistance();
		}
		super.checkFallDamage(onGround, onState, pos);
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	public boolean fireImmune() {
		return clan() == Clan.CINDER || super.fireImmune();
	}

	@Override
	public boolean canFreeze() {
		return clan() != Clan.FROST && super.canFreeze();
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return getTarget() == null ? SoundEvents.VINDICATOR_AMBIENT : SoundEvents.VINDICATOR_CELEBRATE;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VINDICATOR_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.VINDICATOR_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return rank().leads() ? 0.7f : super.getVoicePitch() * 0.9f;
	}

	/** On toward the one they came for. */
	private final class March extends Goal {
		March() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return army != null && getTarget() == null && distanceToSqr(army.goal()) > army.close(rank()) * army.close(rank());
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}

		@Override
		public void tick() {
			if (tickCount % 20 < 2 || getNavigation().isDone()) {
				var to = army.goal();
				getNavigation().moveTo(to.x, to.y, to.z, 1);
			}
		}
	}
}
