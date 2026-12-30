package net.livingseasons.band;

import net.livingseasons.LivingSeasons;
import net.livingseasons.danger.Fights;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.guards.Guard;
import net.livingseasons.warband.Marauder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * A companion or a soldier as you see them in the world. They are never saved: who they are is a {@link Member} in the band of
 * their player, and {@link Bands} makes this from it.
 */
public class Ally extends PathfinderMob implements RangedAttackMob {
	private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(Ally.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Ally.class, EntityDataSerializers.INT);
	/** Someone waits for them, and a mark hangs above their head. */
	private static final EntityDataAccessor<Boolean> MARKED = SynchedEntityData.defineId(Ally.class, EntityDataSerializers.BOOLEAN);
	/** Faces of the soldiers. */
	public static final int LOOKS = 3;

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("ally"));
	public static final EntityType<Ally> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Ally>of(Ally::new, MobCategory.MISC)
		.noLootTable().noSave().noSummon().sized(0.6f, 1.95f).eyeHeight(1.62f).ridingOffset(-0.6f).clientTrackingRange(10).build(KEY));

	/** How far from their player or post they look for a fight. */
	private static final int SEES = 14;
	private static final int CHARGE_SEES = 44;

	private @Nullable UUID leader;
	private int member;
	/** Stands in a village and waits to be spoken to, for this player only. */
	private boolean waiting;
	private @Nullable BlockPos post;
	private int hurtAt = -1000;
	private boolean armed;

	public Ally(EntityType<? extends Ally> type, Level level) {
		super(type, level);
		setPersistenceRequired();
		if (getNavigation() instanceof GroundPathNavigation ground) {
			ground.setCanOpenDoors(true);
		}
	}

	static AttributeSupplier.Builder attributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 26).add(Attributes.ARMOR, 6).add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.MOVEMENT_SPEED, 0.32)
			.add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 0.3).add(Attributes.STEP_HEIGHT, 1.05);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(ROLE, Role.FOOTMAN.ordinal());
		data.define(LOOK, 0);
		data.define(MARKED, false);
	}

	public Role role() {
		return Role.values()[Math.clamp(entityData.get(ROLE), 0, Role.values().length - 1)];
	}

	public int look() {
		return entityData.get(LOOK);
	}

	public boolean isMarked() {
		return entityData.get(MARKED);
	}

	public int member() {
		return member;
	}

	public boolean isWaiting() {
		return waiting;
	}

	// --- Becoming someone ---

	/** Someone in a village whom this player has to talk to first. */
	void waitFor(ServerPlayer player, Role role) {
		leader = player.getUUID();
		waiting = true;
		entityData.set(MARKED, true);
		post = blockPosition();
		be(role, 0, 1);
	}

	void join(ServerPlayer player, Member m) {
		leader = player.getUUID();
		member = m.id();
		waiting = false;
		entityData.set(MARKED, false);
		post = null;
		be(m.role(), m.look(), m.level());
		setHealth(Math.max(1, getMaxHealth() * m.health()));
	}

	/** Orders have changed, or a new level is reached. */
	void update(Member m) {
		post = m.order() == Member.Order.HOLD ? m.post().map(GlobalPos::pos).orElse(null) : null;
		float part = getHealth() / getMaxHealth();
		strength(m.role(), m.level());
		setHealth(Math.max(1, part * getMaxHealth()));
		setCustomName(m.title());
	}

	private void be(Role role, int look, int level) {
		entityData.set(ROLE, role.ordinal());
		entityData.set(LOOK, Math.floorMod(look, LOOKS));
		wear(EquipmentSlot.MAINHAND, new ItemStack(role.weapon));
		wear(EquipmentSlot.OFFHAND, new ItemStack(role.offhand));
		if (role == Role.FOOTMAN) {
			wear(EquipmentSlot.HEAD, new ItemStack(level >= 9 ? Items.IRON_HELMET : Items.CHAINMAIL_HELMET));
			wear(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
			if (level >= 4) {
				wear(EquipmentSlot.CHEST, new ItemStack(level >= 15 ? Items.DIAMOND_CHESTPLATE : level >= 9 ? Items.IRON_CHESTPLATE : Items.CHAINMAIL_CHESTPLATE));
			}
		} else if (role == Role.ARCHER && level >= 9) {
			wear(EquipmentSlot.CHEST, new ItemStack(level >= 15 ? Items.IRON_CHESTPLATE : Items.CHAINMAIL_CHESTPLATE));
		}
		strength(role, level);
		if (!armed) {
			armed = true;
			setHealth(getMaxHealth());
			if (role.style.isRanged()) {
				int rest = role.style == Role.Style.BOW ? 26 : 34;
				goalSelector.addGoal(2, new RangedAttackGoal(this, 1.1, () -> rest, () -> rest + 14, 15) {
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
				goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
			}
		}
		setCustomName(role.title());
		setCustomNameVisible(false);
	}

	private void strength(Role role, int level) {
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(role.health * (1 + 0.12 * (level - 1)));
		// What armor they wear only shows their rank.
		getAttribute(Attributes.ARMOR).setBaseValue(role.armor);
		getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(role.damage * (1 + 0.11 * (level - 1)));
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(role.speed);
	}

	private void wear(EquipmentSlot slot, ItemStack stack) {
		setItemSlot(slot, stack);
		setDropChance(slot, 0);
	}

	/** Whom they follow, if that player is in the same world as they are. */
	public @Nullable ServerPlayer leader() {
		return leader != null && level() instanceof ServerLevel level && level.getEntity(leader) instanceof ServerPlayer player ? player : null;
	}

	/** Whether they would get on behind this player: a companion who goes with them and has nothing else to do. */
	public boolean comesAlong(Entity player) {
		return follows(player) && isAlive() && role().companion && !waiting && post == null && !isPassenger();
	}

	public boolean follows(Entity player) {
		return player.getUUID().equals(leader);
	}

	// --- Friend and foe ---

	/** Someone whom no one in a band ever harms. */
	public static boolean isFriend(Entity other) {
		return other instanceof Player || other instanceof Ally || other instanceof Guard || other instanceof AbstractVillager || other instanceof IronGolem
			|| other instanceof OwnableEntity pet && pet.getOwnerReference() != null || other instanceof Dragon dragon && !dragon.isFierce();
	}

	@Override
	public boolean canAttack(LivingEntity target) {
		return !waiting && !isFriend(target) && super.canAttack(target);
	}

	/** Monsters that would do harm, but none that a player keeps: in a cart or a cell, or with a name. */
	private boolean threat(LivingEntity mob) {
		if (waiting || !(mob instanceof Enemy) || mob instanceof Creeper || !(mob instanceof Mob m)) {
			return false;
		}
		ServerPlayer player = leader();
		if (player == null) {
			return false;
		}
		boolean charge = Bands.isCharging(player);
		if (mob instanceof Marauder) {
			return near(player, mob, charge ? CHARGE_SEES : SEES + 8);
		}
		return near(player, mob, charge ? CHARGE_SEES : SEES) && !isKept(m) && (!(m instanceof NeutralMob) || m.getTarget() == player || m.getTarget() == this);
	}

	private boolean near(ServerPlayer player, Entity mob, int reach) {
		return post != null ? post.closerToCenterThan(mob.position(), reach) : mob.distanceToSqr(player) < reach * reach;
	}

	/** Whether this mob is part of something that a player built, such as the zombie of an iron farm. Marauders have a name too, but nobody keeps them. */
	public static boolean isKept(Mob mob) {
		return !(mob instanceof Marauder) && isKeptMob(mob);
	}

	private static boolean isKeptMob(Mob mob) {
		return mob.isPassenger() && !(mob.getVehicle() instanceof Mob) || mob.hasCustomName() || mob.isNoAi() || mob.isLeashed()
			|| mob.level() instanceof ServerLevel level && !Fights.hasRoom(level, mob);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (waiting && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		Entity by = source.getEntity();
		if (by != null && by != this && isFriend(by)) {
			return false;
		}
		hurtAt = tickCount;
		return super.hurtServer(level, source, role() == Role.ROWAN ? damage * 0.7f : damage);
	}

	@Override
	public void die(DamageSource source) {
		if (level() instanceof ServerLevel level && !isRemoved()) {
			Bands.fell(level.getServer(), leader, member, getCombatTracker().getDeathMessage());
		}
		super.die(source);
	}

	// --- Fighting ---

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && role() == Role.BJORN) {
			float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.6f;
			for (Mob other : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(2.2, 0.5, 2.2), m -> m != target && m != this && m.isAlive() && threat(m))) {
				other.hurtServer(level, damageSources().mobAttack(this), damage);
			}
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, getX() + getLookAngle().x, getY(0.6), getZ() + getLookAngle().z, 1, 0, 0, 0, 0);
			playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.8f);
		}
		return hit;
	}

	@Override
	public float rangedAttackUncertainty(Level level) {
		return role() == Role.WREN ? 1 : 5;
	}

	@Override
	public void performRangedAttack(LivingEntity target, float power) {
		if (!(level() instanceof ServerLevel level)) {
			return;
		}
		float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
		if (role().style == Role.Style.BOW) {
			shoot(this, target, damage, rangedAttackUncertainty(level));
			return;
		}
		// A straight ray that harms whoever it meets, and nothing else in the world.
		boolean fire = role().style == Role.Style.FIRE;
		SimpleParticleType spark = fire ? ParticleTypes.FLAME : ParticleTypes.END_ROD;
		Vec3 from = getEyePosition().add(getLookAngle().scale(0.6)).add(0, -0.3, 0);
		Vec3 to = target.getBoundingBox().getCenter();
		int steps = (int) (from.distanceTo(to) * 2);
		for (int i = 0; i <= steps; i++) {
			Vec3 at = from.lerp(to, i / (double) Math.max(1, steps));
			level.sendParticles(spark, at.x, at.y, at.z, 1, 0.03, 0.03, 0.03, 0);
		}
		swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
		playSound(fire ? SoundEvents.BLAZE_SHOOT.value() : SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 1.3f);
		if (fire) {
			level.sendParticles(ParticleTypes.LAVA, to.x, to.y, to.z, 6, 0.3, 0.3, 0.3, 0);
			for (Mob other : level.getEntitiesOfClass(Mob.class, target.getBoundingBox().inflate(1.8), m -> m.isAlive() && (m == target || threat(m)))) {
				// Magic, so that it also harms those who don't mind fire.
				if (other.hurtServer(level, damageSources().indirectMagic(this, this), other == target ? damage : damage * 0.6f)) {
					other.igniteForSeconds(3);
				}
			}
		} else {
			target.hurtServer(level, damageSources().indirectMagic(this, this), damage);
		}
	}

	/** An arrow that does this much damage from any distance. Nobody can pick it up. */
	public static void shoot(Mob by, LivingEntity target, float damage, float uncertainty) {
		shoot(by, target, damage, uncertainty, null);
	}

	/** @param from where the arrow leaves the bow, for those who lean over a wall */
	public static void shoot(Mob by, LivingEntity target, float damage, float uncertainty, @Nullable Vec3 from) {
		if (!(by.level() instanceof ServerLevel level)) {
			return;
		}
		ItemStack bow = by.getMainHandItem();
		ItemStack arrows = new ItemStack(Items.ARROW);
		AbstractArrow arrow = ProjectileUtil.getMobArrow(by, arrows, 1, bow);
		arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
		arrow.setBaseDamage(damage / 1.6);
		if (from != null) {
			arrow.setPos(from);
		}
		double dx = target.getX() - arrow.getX();
		double dy = target.getY(1 / 3.0) - arrow.getY();
		double dz = target.getZ() - arrow.getZ();
		Projectile.spawnProjectileUsingShoot(arrow, level, arrows, dx, dy + Math.sqrt(dx * dx + dz * dz) * arrow.getTrajectoryCorrectionFactor(), dz, 1.6f, uncertainty);
		by.playSound(SoundEvents.SKELETON_SHOOT, 1, 1 / (by.getRandom().nextFloat() * 0.4f + 0.8f));
	}

	// --- Every tick ---

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new OpenDoorGoal(this, true));
		goalSelector.addGoal(3, new KeepUp());
		goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false, (mob, level) -> threat(mob)));
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (tickCount % 10 != 0) {
			return;
		}
		ServerPlayer player = leader();
		LivingEntity target = getTarget();
		if (target != null && player != null && !near(player, target, (Bands.isCharging(player) ? CHARGE_SEES : SEES + 8) + 8)) {
			setTarget(null);
		}
		if (waiting || player == null) {
			return;
		}
		if (tickCount % 40 == 0 && tickCount - hurtAt > 160) {
			heal(getMaxHealth() * 0.04f);
		}
		switch (role()) {
			case ROWAN -> {
				if (tickCount % 40 == 0) {
					for (Mob mob : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(8), m -> m.getTarget() == player && threat(m) && hasLineOfSight(m))) {
						mob.setTarget(this);
					}
				}
			}
			case TOLK -> {
				if (tickCount % 40 == 0) {
					for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), m -> m instanceof Enemy && (m.getTarget() == player || m.getTarget() instanceof Ally))) {
						mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
					}
					if (post == null && target == null) {
						player.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0, true, false, true));
					}
				}
			}
			case MAREN -> {
				if (tickCount % 80 == 0) {
					mend(level, player);
				}
			}
			default -> {
			}
		}
	}

	/** Heals whoever needs it most. */
	private void mend(ServerLevel level, ServerPlayer player) {
		LivingEntity worst = null;
		for (LivingEntity one : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(12), e -> e.isAlive() && (e == player || e instanceof Ally a && a.follows(player) || e instanceof OwnableEntity pet && pet.getOwner() == player))) {
			if (one.getHealth() < one.getMaxHealth() * 0.85f && (worst == null || one == player || worst != player && one.getHealth() / one.getMaxHealth() < worst.getHealth() / worst.getMaxHealth())) {
				worst = one;
			}
		}
		if (worst != null) {
			int level20 = Math.max(1, Bands.levelOf(player, member));
			worst.heal(worst == player ? 2 + level20 * 0.2f : worst.getMaxHealth() * 0.12f);
			level.sendParticles(ParticleTypes.HEART, worst.getX(), worst.getY(1), worst.getZ(), 4, 0.4, 0.2, 0.4, 0);
			swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
			playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.6f);
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND || !follows(player)) {
			return super.mobInteract(player, hand);
		}
		if (player instanceof ServerPlayer server) {
			getLookControl().setLookAt(player);
			Bands.clicked(server, this);
		}
		return InteractionResult.SUCCESS;
	}

	/** Seen by the one who has to find them. */
	@Override
	public boolean broadcastToPlayer(ServerPlayer player) {
		return !waiting || follows(player);
	}

	/** Fields stay as they are, whoever jumps on them. */
	@Override
	protected void checkFallDamage(boolean onGround, BlockState onState, BlockPos pos) {
		if (onGround && onState.getBlock() instanceof FarmlandBlock) {
			resetFallDistance();
		}
		super.checkFallDamage(onGround, onState, pos);
	}

	/** You walk through your own people instead of being stuck behind them. */
	@Override
	public void push(Entity other) {
		if (!(other instanceof Player)) {
			super.push(other);
		}
	}

	@Override
	protected void doPush(Entity other) {
		if (!(other instanceof Player)) {
			super.doPush(other);
		}
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false; // they come with their player
	}

	@Override
	protected @Nullable SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VILLAGER_HURT;
	}

	@Override
	protected @Nullable SoundEvent getDeathSound() {
		return SoundEvents.VILLAGER_DEATH;
	}

	/** Free ground next to a player who has got away from them. */
	boolean catchUp(BlockPos around) {
		Vec3 at = Guard.placeNear((ServerLevel) level(), around, 4);
		if (at == null) {
			return false;
		}
		getNavigation().stop();
		teleportTo(at.x, at.y, at.z);
		return true;
	}

	/** Goes where the player goes, or back to where they were told to stay. */
	private final class KeepUp extends Goal {
		KeepUp() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		/** A larger band keeps more distance, so that they don't all stand in one place. */
		private double close() {
			return waiting || post != null ? 1.5 : 3 + member % 5 * 0.7;
		}

		private double away() {
			if (post != null) {
				return post.distToCenterSqr(position()) > 60 * 60 ? 0 : Math.sqrt(post.distToCenterSqr(position()));
			}
			ServerPlayer player = leader();
			return player == null || player.isSpectator() ? 0 : distanceTo(player);
		}

		@Override
		public boolean canUse() {
			return getTarget() == null && !isPassenger() && away() > close() + 2.5;
		}

		@Override
		public boolean canContinueToUse() {
			return getTarget() == null && away() > close();
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}

		@Override
		public void tick() {
			if (tickCount % 10 >= 2) {
				return;
			}
			double away = away();
			if (post != null) {
				getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 1);
				return;
			}
			ServerPlayer player = leader();
			if (player == null) {
				return;
			}
			getLookControl().setLookAt(player);
			if (away > 22 && (player.onGround() || player.isPassenger())) {
				catchUp(player.blockPosition());
			} else {
				getNavigation().moveTo(player, away > 10 ? 1.45 : 1.15);
			}
		}
	}
}
