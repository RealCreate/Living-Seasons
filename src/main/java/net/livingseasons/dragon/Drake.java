package net.livingseasons.dragon;

import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * A dragon that was born in the wild, see {@link Species}. Nobody owns it at first. It comes to trust someone who feeds
 * it what it likes, a few times and not too fast; a proud one only after it was beaten. From then on it is like a dragon
 * of your own: it follows, fights, carries you, and returns to an egg when it falls. It keeps its species and its size.
 */
public class Drake extends Dragon {
	private static final EntityDataAccessor<Integer> COAT = SynchedEntityData.defineId(Drake.class, EntityDataSerializers.INT);
	/** Ticks until it can eat again, and for how long a proud one stays down. */
	static final int CHEWS = 300, STAYS_DOWN = 1800;
	/** So far from every player a wild one is gone. */
	private static final double GONE = 176;

	/** Who it begins to trust, and how many meals they gave it. */
	private @Nullable UUID friend;
	private int trust;
	private int chews;
	/** For how long it is still beaten. */
	private int down;
	/** Someone scared it a moment ago. */
	int scared;

	protected Drake(EntityType<? extends Drake> type, Level level) {
		super(type, level);
		setKind(species().near);
		setGrowth(GROWN);
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(species().walk);
		getAttribute(Attributes.FLYING_SPEED).setBaseValue(Math.max(0.1, species().fly));
		setHealth(getMaxHealth());
	}

	public Species species() {
		return Species.of(getType());
	}

	@Override
	public Build build() {
		return species().build();
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new DrakeGoals.Beaten(this));
		goalSelector.addGoal(1, new DragonGoals.Rest(this));
		goalSelector.addGoal(1, new DragonGoals.BackToPost(this));
		goalSelector.addGoal(2, new DrakeGoals.Flee(this));
		goalSelector.addGoal(3, new DragonGoals.Fight(this));
		if (species().flies()) {
			goalSelector.addGoal(3, new DragonGoals.FlyToOwner(this));
			goalSelector.addGoal(5, new DrakeGoals.Soar(this));
		}
		goalSelector.addGoal(4, new DragonGoals.Follow(this));
		goalSelector.addGoal(5, new DrakeGoals.Curious(this));
		goalSelector.addGoal(6, new DragonGoals.Stroll(this));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 14));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new DragonGoals.Defend(this));
		targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
		targetSelector.addGoal(3, new HurtByTargetGoal(this));
		targetSelector.addGoal(4, new DrakeGoals.Proud(this));
	}

	// --- Data ---

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(COAT, 0);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putString("coat", coat());
		output.storeNullable("friend", UUIDUtil.CODEC, friend);
		output.putInt("trust", trust);
		output.putInt("down", down);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		if (input.getString("growth").isEmpty() && input.getFloatOr("growth", -1) < 0) {
			setGrowth(GROWN);
		}
		setKind(species().near);
		setCoat(input.getStringOr("coat", ""));
		friend = input.read("friend", UUIDUtil.CODEC).orElse(null);
		trust = input.getIntOr("trust", 0);
		down = input.getIntOr("down", 0);
	}

	/** The name of the coat that it wears. */
	public String coat() {
		return species().coats.get(Math.clamp(entityData.get(COAT), 0, species().coats.size() - 1));
	}

	public void setCoat(String name) {
		entityData.set(COAT, Math.max(0, species().coats.indexOf(name)));
	}

	/** One of the two common coats, or sometimes the rare one. */
	public void anyCoat() {
		entityData.set(COAT, random.nextInt(20) == 0 ? species().coats.size() - 1 : random.nextInt(species().coats.size() - 1));
	}

	public boolean isRare() {
		return coat().equals(species().coats.getLast());
	}

	/** Free, and nobody's. Unlike the wild ones of the End it has no home to guard. */
	public boolean isFree() {
		return !isTame() && !isWild();
	}

	@Override
	public float most() {
		return GROWN;
	}

	@Override
	public float size() {
		return super.size() * build().scale();
	}

	@Override
	protected void strengthen() {
		// A little one has a part of it.
		float part = 0.25f + 0.75f * Math.min(growth(), 1);
		double health = species().health * part;
		var most = getAttribute(Attributes.MAX_HEALTH);
		if (Math.abs(most.getBaseValue() - health) >= 0.5) {
			float left = getHealth() / getMaxHealth();
			most.setBaseValue(health);
			setHealth(left * getMaxHealth());
			getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(species().bite * part);
			getAttribute(Attributes.CAMERA_DISTANCE).setBaseValue(4 + 6 * size());
		}
	}

	@Override
	public @Nullable DragonSoul soul() {
		DragonSoul soul = super.soul();
		return soul == null ? null : soul.wild(species(), coat());
	}

	@Override
	protected void take(DragonSoul soul) {
		super.take(soul);
		setKind(species().near);
		soul.wild().ifPresent(w -> setCoat(w.substring(w.indexOf('/') + 1)));
	}

	@Override
	public boolean canUseSlot(EquipmentSlot slot) {
		return super.canUseSlot(slot) && (slot != EquipmentSlot.SADDLE || isTame());
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return isTame() && super.canAddPassenger(passenger);
	}

	// --- Trust ---

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(species().food);
	}

	@Override
	protected @Nullable DragonKind likes(ItemStack stack) {
		return null;
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		return isFree() ? court(player, hand, player.getItemInHand(hand)) : super.mobInteract(player, hand);
	}

	/** Someone holds something out to a free one. */
	private InteractionResult court(Player player, InteractionHand hand, ItemStack stack) {
		if (!isFood(stack)) {
			return InteractionResult.PASS;
		}
		if (!(player instanceof ServerPlayer server)) {
			return InteractionResult.SUCCESS;
		}
		if (species().temper == Species.Temper.PROUD && isGrown() && down <= 0 && !player.getUUID().equals(friend)) {
			return say(player, "wild.proud");
		}
		if (chews > 0) {
			return say(player, "wild.chews");
		}
		if (!player.getUUID().equals(friend)) {
			friend = player.getUUID();
			trust = 0;
		}
		usePlayerItem(player, hand, stack);
		playSound(SoundEvents.GENERIC_EAT.value(), 1, 1.3f - 0.5f * Math.min(size(), 1));
		jawSnap();
		heal(getMaxHealth() * 0.1f);
		setTarget(null);
		scared = 0;
		navigation.stop();
		trust++;
		Vec3 mouth = mouth();
		ServerLevel level = (ServerLevel) level();
		int needed = Math.max(1, species().meals - (isGrown() ? 0 : 1));
		if (trust < needed) {
			chews = CHEWS;
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, mouth.x, mouth.y, mouth.z, 8, 0.3, 0.3, 0.3, 0);
			level.sendParticles(ParticleTypes.HEART, getX(), getY(1.1), getZ(), trust, 0.4, 0.2, 0.4, 0);
			server.sendSystemMessage(Component.translatable("livingseasons.dragon.wild.eats", getDisplayName(), trust, needed), true);
			return InteractionResult.SUCCESS;
		}
		won(server);
		return InteractionResult.SUCCESS;
	}

	/** It is yours now. */
	public void won(ServerPlayer player) {
		tame(player);
		down = 0;
		friend = null;
		trust = 0;
		setInSittingPose(false);
		setPersistenceRequired();
		level().broadcastEntityEvent(this, (byte) 7);
		playSound(species().call, 1.5f, getVoicePitch());
		player.sendSystemMessage(Component.translatable("livingseasons.dragon.wild.won", species().title()).withStyle(ChatFormatting.GOLD), false);
		Deeds.event(player, "wild_dragon", species().id, 1);
		if (isRare()) {
			Deeds.add(player, "wild_dragon_rare", 1);
		}
	}

	/** Whether this player has fed it lately, so that it is not afraid of them. */
	boolean knows(Player player) {
		return player.getUUID().equals(friend) && trust > 0;
	}

	boolean isDown() {
		return down > 0;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isFree() && down > STAYS_DOWN - 60 && source.getEntity() instanceof Player) {
			return false;
		}
		if (super.hurtServer(level, source, amount)) {
			scared = 200;
			return true;
		}
		return false;
	}

	@Override
	protected void actuallyHurt(ServerLevel level, DamageSource source, float amount) {
		super.actuallyHurt(level, source, amount);
		if (isFree() && species().temper == Species.Temper.PROUD && isGrown() && down <= 0 && getHealth() < getMaxHealth() * 0.25f && source.getEntity() instanceof ServerPlayer player) {
			// It knows when it is beaten.
			down = STAYS_DOWN;
			setHealth(getMaxHealth() * 0.25f);
			setTarget(null);
			navigation.stop();
			playSound(species().cry, 1.5f, 0.8f);
			player.sendSystemMessage(Component.translatable("livingseasons.dragon.wild.beaten", getDisplayName()).withStyle(ChatFormatting.GOLD), false);
			Deeds.event(player, "wild_dragon_beaten", species().id, 1);
		}
	}

	@Override
	public boolean canAttack(LivingEntity target) {
		return super.canAttack(target) && down <= 0 && !(isFree() && (species().temper == Species.Temper.SHY || !isGrown() || target instanceof Player player && knows(player)));
	}

	@Override
	protected boolean mayBurn(LivingEntity target) {
		return isFree() ? target != this && target == getTarget() : super.mayBurn(target);
	}

	/** When it sleeps, if nobody bothers it. */
	protected boolean isBedtime() {
		return level().isDarkOutside();
	}

	@Override
	protected boolean isCalm() {
		return isFree() ? scared <= 0 && isBedtime() : super.isCalm();
	}

	// --- Every tick ---

	@Override
	protected void serverTick(ServerLevel level) {
		if (isFree() && isAlive()) {
			if (chews > 0) {
				chews--;
			}
			if (scared > 0) {
				scared--;
			}
			if (down > 0) {
				down--;
				if (isFlying() && onGround()) {
					setFlying(false);
				}
				setInSittingPose(down > 0);
				if (down == 0) {
					friend = null;
				}
			}
		}
		super.serverTick(level);
		if (isAlive()) {
			live(level);
		}
	}

	/** What makes it special, every tick on the server. */
	protected void live(ServerLevel level) {
	}

	@Override
	public void checkDespawn() {
		if (!isFree() || trust > 0 || hasCustomName() || isPersistenceRequired() || isLeashed() || isPassenger()) {
			return;
		}
		Player near = level().getNearestPlayer(this, -1);
		if (near != null && Mth.square(near.getX() - getX()) + Mth.square(near.getZ() - getZ()) > GONE * GONE) {
			discard();
		}
	}

	// --- Movement ---

	/** One without wings walks there. */
	@Override
	public void steer(Vec3 to, double pace) {
		if (species().flies()) {
			super.steer(to, pace);
			return;
		}
		if (tickCount % 5 == 0 || navigation.isDone()) {
			int ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(to.x), Mth.floor(to.z));
			navigation.moveTo(to.x, Math.abs(ground - to.y) < 16 ? ground : to.y, to.z, 1 + 0.5 * pace);
		}
	}

	/** How high it leaps with a rider, in blocks per tick. */
	protected double leap() {
		return 0.62;
	}

	@Override
	protected boolean ridden(Player rider) {
		if (species().flies()) {
			return super.ridden(rider);
		}
		if (rider.isJumping()) {
			if (onGround()) {
				Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(rider.zza > 0 ? leap() * 0.55 : 0);
				setDeltaMovement(getDeltaMovement().multiply(1, 0, 1).add(ahead.x, leap(), ahead.z));
			} else if (isInWater()) {
				setDeltaMovement(getDeltaMovement().add(0, 0.06, 0));
			}
		}
		return false;
	}

	@Override
	protected float getRiddenSpeed(Player rider) {
		return species().flies() ? super.getRiddenSpeed(rider) : (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.9f;
	}

	@Override
	protected boolean canFlyToOwner() {
		return species().flies();
	}

	@Override
	public boolean shouldTryTeleportToOwner() {
		LivingEntity owner = getOwner();
		return species().flies() ? super.shouldTryTeleportToOwner() : owner != null && owner.level() == level() && distanceToSqr(owner) > 32 * 32;
	}

	// --- What it does for its rider ---

	/** How warm it feels to ride it, from how warm it would be. */
	public float comfort(float feel) {
		return feel;
	}

	/** How well monsters see whoever rides it, as a part of the distance. */
	public double hides() {
		return 1;
	}

	// --- Breath ---

	@Override
	public int glow() {
		return species().glow;
	}

	static void give(LivingEntity target, LivingEntity from, Holder<net.minecraft.world.effect.MobEffect> effect, int ticks, int level) {
		target.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect, ticks, level), from);
	}

	// --- Sounds ---

	@Override
	protected SoundEvent shout() {
		return species().roar;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return resting() == ASLEEP ? null : species().call;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return species().cry;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return species().cry;
	}

	@Override
	protected float getSoundVolume() {
		return 1;
	}

	@Override
	public float getVoicePitch() {
		return 1.6f - 0.6f * Math.min(growth(), 1) + (random.nextFloat() - 0.5f) * 0.12f;
	}

	@Override
	public SoundSource getSoundSource() {
		return SoundSource.NEUTRAL;
	}
}
