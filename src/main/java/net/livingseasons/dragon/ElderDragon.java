package net.livingseasons.dragon;

import net.livingseasons.carts.Cage;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragonarmor.DragonSpoils;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.ChatFormatting;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The elder dragon, the alpha of the seven. There is only one wild one in a world. It is twice the size of the Ender Dragon,
 * has four wings and all the powers of the seven kinds, and only those who drank the potion of elder sight can see it.
 * Whoever beats it gets one of their own, which everyone can see.
 *
 * <p>How it is found and who may ride it is in {@link Elder}, and how it fights in {@link ElderFight}.
 */
public class ElderDragon extends Dragon {
	/** Which of its eight fighting stages it is in: one for each kind and one with all of them. Below 0 it does not fight. */
	private static final EntityDataAccessor<Integer> STAGE = SynchedEntityData.defineId(ElderDragon.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> ASLEEP = SynchedEntityData.defineId(ElderDragon.class, EntityDataSerializers.BOOLEAN);
	/** Counts up with every volley, so that everyone sees its ring flare. */
	private static final EntityDataAccessor<Integer> VOLLEYS = SynchedEntityData.defineId(ElderDragon.class, EntityDataSerializers.INT);

	public static final float SIZE = 3;
	/** It draws in the light of the seven for so long before the fire comes. */
	public static final int WIND_UP = 24;
	private static final int BREATH = 94;
	private static final int VOLLEY_REST = 60;
	/** The seven colors in an order in which they flow into each other. Deep ones: it is a black dragon. */
	private static final DragonKind[] WHEEL = {DragonKind.EMBER, DragonKind.SUN, DragonKind.SOUL, DragonKind.FROST, DragonKind.TIDE, DragonKind.VOID, DragonKind.BLOOM};
	private static final int[] DEEP = {0xff3c08, 0xff9a10, 0x0cc2a4, 0x46b4ff, 0x1450ff, 0x7a1ef0, 0xd82a86};

	int volleyRest;
	/** The fight that it is in. On the server only, and not saved: a fight ends with the game. */
	@Nullable ElderFight fight;
	/** Whether this is one that the world remembers, and not one from a command. */
	private boolean unique;

	// What the eye sees. Client only.
	/** How far the ring behind its head has turned, in radians, and how much it has opened. */
	public float ring, ringO, flare, flareO;
	/** How strong the shimmer is: it catches the light when the dragon moves. */
	public float shimmer = 0.4f, shimmerO = 0.4f;
	public float sleep, sleepO, dash, dashO;
	private int volleys;
	private int flash;

	public ElderDragon(EntityType<? extends ElderDragon> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Dragon.createAttributes()
			.add(Attributes.MAX_HEALTH, 600)
			.add(Attributes.ATTACK_DAMAGE, 24)
			.add(Attributes.ARMOR, 14)
			.add(Attributes.KNOCKBACK_RESISTANCE, 1)
			.add(Attributes.MOVEMENT_SPEED, 0.34)
			.add(Attributes.FLYING_SPEED, 1.3)
			.add(Attributes.STEP_HEIGHT, 2.1)
			.add(Attributes.FOLLOW_RANGE, 96)
			.add(Attributes.CAMERA_DISTANCE, 31);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(STAGE, -1);
		data.define(ASLEEP, false);
		data.define(VOLLEYS, 0);
	}

	// --- What it is ---

	@Override
	public float growth() {
		return ANCIENT;
	}

	/** Everything that nobody rides or owns is an enemy, once it is awake. */
	@Override
	public boolean isWild() {
		return !isTame();
	}

	/** It does not go back into an egg, see {@link #die}. */
	@Override
	public @Nullable DragonSoul soul() {
		return null;
	}

	void setUnique() {
		unique = true;
		setPersistenceRequired();
	}

	boolean isUnique() {
		return unique;
	}

	/** It has always been grown. */
	@Override
	public void setGrowth(float to) {
	}

	@Override
	public float size() {
		return SIZE;
	}

	@Override
	public EntityDimensions getDefaultDimensions(Pose pose) {
		return getType().getDimensions();
	}

	/** It wears a saddle of its own, older than anyone knows. */
	@Override
	public boolean isSaddled() {
		return isTame() && isAlive();
	}

	@Override
	public boolean canUseSlot(EquipmentSlot slot) {
		return slot != EquipmentSlot.SADDLE && super.canUseSlot(slot);
	}

	public int stage() {
		return entityData.get(STAGE);
	}

	void setStage(int stage) {
		entityData.set(STAGE, stage);
	}

	public boolean isAsleep() {
		return entityData.get(ASLEEP);
	}

	@Override
	boolean isAsleepForGood() {
		return isAsleep();
	}

	public void setAsleep(boolean asleep) {
		entityData.set(ASLEEP, asleep);
	}

	/** Its element: in a fight that of the stage, otherwise one after the other. */
	@Override
	public DragonKind kind() {
		int stage = stage();
		int count = DragonKind.values().length;
		return DragonKind.of(stage >= 0 && stage < count ? stage : Math.floorMod(tickCount / 7, count));
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("unique", unique);
		output.putBoolean("asleep", isAsleep());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		unique = input.getBooleanOr("unique", false);
		setAsleep(input.getBooleanOr("asleep", false));
	}

	// --- Its friends ---

	/** Follows this player from now on. */
	void belongTo(Player player) {
		setAsleep(false);
		setTame(true, true);
		setOwner(player);
	}

	/** After a fight that it won: back to sleep. */
	void goHome() {
		if (!(level() instanceof ServerLevel level)) {
			return;
		}
		discard();
		ElderStory.remember(level.getServer(), ElderStory.state(level.getServer()).wild(null));
		if (level.dimension() == Level.END) {
			ElderLair.sleep(level);
		}
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND || !isTame() && !isAsleep()) {
			return InteractionResult.PASS;
		}
		if (!(player instanceof ServerPlayer friend)) {
			return InteractionResult.SUCCESS;
		}
		if (isAsleep()) {
			friend.sendSystemMessage(Component.translatable("livingseasons.elder.asleep"), true);
			return InteractionResult.SUCCESS;
		}
		if (!unique && !isVehicle() && !isOwnedBy(player)) {
			belongTo(player); // one from a command is for everyone
		}
		boolean mine = isOwnedBy(player);
		ItemStack stack = player.getItemInHand(hand);
		if (stack.is(Items.BRUSH)) {
			return brush(player, hand, stack);
		}
		if (isFood(stack) && getHealth() < getMaxHealth()) {
			usePlayerItem(player, hand, stack);
			heal(40);
			jawSnap();
			playSound(SoundEvents.GENERIC_EAT.value(), 2, 0.5f);
			return InteractionResult.SUCCESS;
		}
		// Others may only come along while its owner flies.
		if (!mine && (getControllingPassenger() == null || player.isSecondaryUseActive())) {
			friend.sendSystemMessage(getOwner() instanceof Player owner ? Component.translatable("livingseasons.elder.stranger", owner.getDisplayName()) : Component.translatable("livingseasons.elder.stranger.away"), true);
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive()) {
			if (!isVehicle()) {
				order(player);
			}
			return InteractionResult.SUCCESS;
		}
		if (player.startRiding(this)) {
			setOrderedToSit(false);
			setInSittingPose(false);
			if (!mine) {
				return InteractionResult.SUCCESS;
			}
			friend.sendSystemMessage(Component.translatable("livingseasons.elder.controls", Component.keybind("key.sprint"), Component.keybind("key.livingseasons.dragon_breath"), Component.keybind("key.livingseasons.dragon_bolts")), true);
			Deeds.event(friend, "elder", "ridden", 1);
		}
		return InteractionResult.SUCCESS;
	}

	/** Its horn makes it anew out of the sky, so the player remembers the time. */
	@Override
	protected int moltLeft(ServerPlayer player) {
		return (int) Math.clamp(player.getAttachedOrElse(ElderStory.BRUSHED, 0L) - player.level().getServer().overworld().getGameTime(), 0L, (long) DragonSpoils.moltTicks(this));
	}

	@Override
	protected void brushed(ServerPlayer player) {
		player.setAttached(ElderStory.BRUSHED, player.level().getServer().overworld().getGameTime() + DragonSpoils.moltTicks(this));
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return isTame() && Cage.riders(this) < 2;
	}

	// --- Blows ---

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, damage);
		}
		if (isAsleep()) {
			return false;
		}
		if (fight != null) {
			damage = fight.through(source, damage);
			return damage > 0 && super.hurtServer(level, source, damage);
		}
		if (isTame() && source.getEntity() instanceof ServerPlayer player && (!unique || ElderStory.isFriend(player) || hasPassenger(player))) {
			return false;
		}
		return super.hurtServer(level, source, Math.min(damage, 40));
	}

	/** It does not die. Beaten in its lair it gives in, and when it falls at the side of a friend it needs time to heal. */
	@Override
	public void die(DamageSource source) {
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}
		if (fight != null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			fight.win();
			return;
		}
		for (Entity rider : List.copyOf(getPassengers())) {
			catchRider(rider);
		}
		ejectPassengers();
		playSound(SoundEvents.ENDER_DRAGON_DEATH, 4, 0.7f);
		level.sendParticles(ParticleTypes.END_ROD, true, true, getX(), getY(0.5), getZ(), 200, 3, 2, 3, 0.3);
		if (unique && ElderStory.counts(level.getServer(), this)) {
			if (!isTame()) {
				ElderStory.remember(level.getServer(), ElderStory.state(level.getServer()).wild(null));
			} else {
				UUID owner = getOwnerReference().getUUID();
				ElderStory.fell(level.getServer(), owner, level.getServer().overworld().getGameTime() + ElderConfig.INSTANCE.healMinutes * 1200L);
				if (level.getServer().getPlayerList().getPlayer(owner) instanceof ServerPlayer player) {
					player.sendSystemMessage(Component.translatable("livingseasons.elder.fell", ElderConfig.INSTANCE.healMinutes).withStyle(ChatFormatting.GOLD));
				}
			}
		}
		discard();
	}

	@Override
	public void remove(RemovalReason reason) {
		if (fight != null) {
			fight.abandon();
			fight = null;
		}
		super.remove(reason);
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	/** While it is an enemy its fight moves it, and not what a tame dragon likes to do. */
	@Override
	protected void updateControlFlags() {
		super.updateControlFlags();
		if (isWild()) {
			for (Goal.Flag flag : Goal.Flag.values()) {
				goalSelector.setControlFlag(flag, false);
				targetSelector.setControlFlag(flag, false);
			}
		}
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	// --- Flight ---

	@Override
	public boolean canSprint() {
		return true;
	}

	/** A rider who sprints makes it fold its wings back and race. */
	public boolean isRacing() {
		return isFlying() && getControllingPassenger() instanceof Player rider && rider.isSprinting();
	}

	@Override
	public double topSpeed() {
		return getAttributeValue(Attributes.FLYING_SPEED) * (isRacing() ? 2 : 1.1) * Cage.drag(this);
	}

	// --- Breath ---

	@Override
	protected int breathTicks() {
		return BREATH;
	}

	@Override
	protected int windUp() {
		return WIND_UP;
	}

	@Override
	protected float breathDamage() {
		return super.breathDamage() * (fight == null ? 1 : fight.power());
	}

	@Override
	protected double spread() {
		return 0.11;
	}

	@Override
	protected double reach() {
		return 44;
	}

	@Override
	protected double tailLength() {
		return 5.6;
	}

	@Override
	protected float neckLength() {
		return 49;
	}

	@Override
	protected int tailBones() {
		return 11;
	}

	/** On its own saddle, over the crystals on its shoulders. */
	@Override
	protected double seat() {
		return 0.72;
	}

	@Override
	public Vec3 mouth() {
		Vec3 ahead = Vec3.directionFromRotation(0, noseYaw());
		if (!isFlying()) {
			boolean low = isVehicle();
			return position().add(ahead.scale((low ? 5.3 : 4.9) * SIZE)).add(0, (low ? 2.2 : 3.6) * SIZE, 0);
		}
		double tilt = pitch * Mth.DEG_TO_RAD;
		return position().add(ahead.scale(5.6 * SIZE * Math.cos(tilt))).add(0, (1.9 + 5.6 * Math.sin(tilt)) * SIZE - bob(), 0);
	}

	/** Seven bolts, one of each kind, that look for enemies ahead. False while it has to rest. */
	public boolean shoot() {
		if (volleyRest > 0 || !isAlive() || isAsleep() || !(level() instanceof ServerLevel level)) {
			return false;
		}
		volleyRest = VOLLEY_REST;
		entityData.set(VOLLEYS, entityData.get(VOLLEYS) + 1);
		Vec3 aim = aim();
		Vec3 from = mouth().subtract(aim.scale(4)).add(0, 1.5, 0);
		Vec3 side = Math.abs(aim.y) > 0.98 ? new Vec3(1, 0, 0) : aim.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 up = side.cross(aim);
		for (DragonKind kind : DragonKind.values()) {
			double a = Mth.TWO_PI * kind.ordinal() / DragonKind.values().length;
			Vec3 out = side.scale(Math.sin(a)).add(up.scale(Math.cos(a)));
			ElderBolt bolt = new ElderBolt(Elder.BOLT, level);
			bolt.launch(this, kind, from.add(out.scale(4)), aim.scale(1.6).add(out.scale(0.35)).add(getDeltaMovement().scale(0.8)), getTarget());
			level.addFreshEntity(bolt);
		}
		playSound(SoundEvents.BREEZE_SHOOT, 3, 0.5f);
		playSound(SoundEvents.ENDER_DRAGON_SHOOT, 2, 0.6f);
		return true;
	}

	/** For its bolts, which spare the same friends as its breath. */
	boolean isPrey(LivingEntity target) {
		return mayBurn(target);
	}

	@Override
	protected void serverTick(ServerLevel level) {
		if (tickCount % 20 == 0) {
			setMolt(getOwner() instanceof ServerPlayer friend ? moltLeft(friend) : 20);
		}
		if (volleyRest > 0) {
			volleyRest--;
		}
		if (unique && tickCount % 20 == 1 && !ElderStory.counts(level.getServer(), this)) {
			// Another one took its place while this one was in a part of the world that nobody saw.
			ejectPassengers();
			discard();
			return;
		}
		if (unique && !isTame() && !isAsleep() && fight == null && tickCount > 5) {
			goHome(); // the game was closed in the middle of a fight
			return;
		}
		if (fight != null) {
			fight.tick();
			if (isRemoved()) {
				return;
			}
		}
		super.serverTick(level);
	}

	// --- What you see and hear ---

	/** A place on the wheel of its colors: 1 is once around. */
	public static int color(float at) {
		float t = (at - Mth.floor(at)) * WHEEL.length;
		int i = (int) t;
		return mix(DEEP[i % WHEEL.length], DEEP[(i + 1) % WHEEL.length], t - i);
	}

	private static int mix(int a, int b, float t) {
		int out = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			out |= Math.round(Mth.lerp(t, a >> shift & 255, b >> shift & 255)) << shift;
		}
		return out;
	}

	/** The colors of the three parts of its shimmer. In a fight they are those of the element that it uses. */
	public int shimmerColor(int part, float time) {
		int stage = stage();
		if (stage < 0 || stage >= DragonKind.values().length) {
			return color(time / 520 + part / 3f);
		}
		DragonKind kind = DragonKind.of(stage);
		return part == 0 ? kind.color : part == 1 ? kind.deep : mix(kind.color, kind.deep, 0.5f + 0.4f * Mth.sin(time * 0.04f));
	}

	@Override
	protected void look() {
		ringO = ring;
		flareO = flare;
		shimmerO = shimmer;
		sleepO = sleep;
		dashO = dash;
		super.look();
		if (volleys != entityData.get(VOLLEYS)) {
			volleys = entityData.get(VOLLEYS);
			flash = tickCount > 20 ? 12 : 0;
		}
		if (isAsleep() && tickCount % 70 == 0 && !isSilent()) {
			// Even whoever can't see it hears that something is here.
			level().playLocalSound(getX(), getY(), getZ(), SoundEvents.WARDEN_HEARTBEAT, getSoundSource(), 3, 0.5f, false);
			Vec3 nose = mouth();
			for (int i = 0; i < 6; i++) {
				level().addParticle(ParticleTypes.CLOUD, true, true, nose.x, getY() + 1.2, nose.z, random.nextGaussian() * 0.05, 0.02, 0.12 + random.nextGaussian() * 0.05);
			}
		}
		boolean winding = isBreathing() && blowing < WIND_UP;
		float open = flash > 0 ? 1 : isBreathing() ? winding ? blowing / (float) WIND_UP : 0.8f : 0;
		if (flash > 0) {
			flash--;
		}
		flare += (open - flare) * 0.3f;
		ring += 0.012f + 0.3f * flare * flare;
		sleep = Mth.approach(sleep, isAsleep() ? 1 : 0, 0.02f);
		boolean races = isRacing();
		dash += ((races ? 1 : 0) - dash) * 0.1f;
		double speed = Math.sqrt(Mth.square(getX() - xo) + Mth.square(getY() - yo) + Mth.square(getZ() - zo));
		float want = isAsleep() ? 0.12f : (float) Math.min(1, 0.5 + 0.35 * speed + 0.1 * Math.abs(roll) / 30 + flare * 0.5 + 0.25 * gait);
		shimmer += (want - shimmer) * 0.08f;
		if (races && dash > 0.12f && dash < 0.24f && dashO < dash) {
			boom();
		}
	}

	/** The moment it breaks into a race: a ring of cloud around it, and thunder. */
	private void boom() {
		Vec3 nose = getDeltaMovement().lengthSqr() > 0.01 ? getDeltaMovement().normalize() : getLookAngle();
		Vec3 side = Math.abs(nose.y) > 0.98 ? new Vec3(1, 0, 0) : nose.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 up = side.cross(nose);
		Vec3 at = position().add(0, 1.8 * SIZE, 0);
		for (int i = 0; i < 240; i++) {
			double a = Mth.TWO_PI * i / 240;
			Vec3 out = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
			Vec3 p = at.add(out.scale(5)), v = out.scale(i % 3 == 0 ? 1.5 : 1.35);
			level().addParticle(i % 3 == 0 ? puff(i % 2 == 0 ? 0xf4ecff : color(tickCount / 240f), 1) : ParticleTypes.CLOUD, true, true, p.x, p.y, p.z, v.x, v.y, v.z);
		}
		if (!isSilent()) {
			level().playLocalSound(getX(), getY(), getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, getSoundSource(), 2, 0.6f, false);
			level().playLocalSound(getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_FLAP, getSoundSource(), 3, 0.4f, false);
		}
	}

	/** Fire of a color, so many times larger than that of a small dragon. */
	static ColorParticleOption puff(int color, float times) {
		// BreathParticle reads the size from what would be the alpha of the color.
		return ColorParticleOption.create(Dragons.FIRE, Math.clamp(Math.round(255 - (times - 1) * 64), 1, 255) << 24 | color & 0xffffff);
	}

	/** The beam as it is drawn: how many ticks it has been going (from {@link #WIND_UP} on it burns), how much of it is still there after the end, its way and its length. */
	public float beamAge, beamFade;
	public Vec3 beamAim = new Vec3(0, 0, 1), beamAimO = beamAim;
	public double beamLong, beamLongO;
	/** What it hits, or null if it ends in the air. */
	public @Nullable BlockHitResult beamHit;

	/** Whether its beam shows the colors of all seven, or only of the one whose turn it is in a fight. */
	public boolean isManyColored() {
		return stage() < 0 || stage() >= DragonKind.values().length;
	}

	/** The color of the fire at a place on its way: one element after the other runs down the beam. */
	public int beamColor(float age, float far) {
		return isManyColored() ? color(age / 70 - far / 60 + 10) : kind().color;
	}

	/**
	 * It draws in the light of all seven, and then breathes it out as one. The beam itself is drawn by ElderBeam; here is
	 * what flies around it, and what is heard.
	 */
	@Override
	protected void drawBreath() {
		beamAimO = beamAim;
		beamLongO = beamLong;
		if (!isBreathing()) {
			blowing = 0;
			beamFade = Math.max(0, beamFade - 0.14f);
			beamAge += beamFade > 0 ? 1 : 0;
			return;
		}
		blowing++;
		Vec3 aim = shownAim();
		beamAim = blowing < 3 ? aim : beamAim.lerp(aim, 0.6).normalize();
		beamAimO = blowing < 3 ? aim : beamAimO;
		beamAge = blowing;
		beamFade = 1;
		Vec3 mouth = shownMouth();
		Vec3 along = new Vec3(getX() - xo, getY() - yo, getZ() - zo).scale(1.7);
		DragonKind[] kinds = DragonKind.values();
		Vec3 side = Math.abs(aim.y) > 0.98 ? new Vec3(1, 0, 0) : aim.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 up = side.cross(aim);
		if (blowing <= WIND_UP) {
			beamLong = beamLongO = 0;
			beamHit = null;
			gather(mouth, aim, side, up, along, blowing / (float) WIND_UP, kinds);
			return;
		}
		int burning = blowing - WIND_UP;
		// Its head races ahead, and stops where something stands in the way.
		BlockHitResult hit = level().clip(new ClipContext(mouth, mouth.add(aim.scale(reach())), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		double most = hit.getType() == HitResult.Type.MISS ? reach() : hit.getLocation().distanceTo(mouth);
		beamLong = Math.min(most, burning * 11);
		beamHit = hit.getType() != HitResult.Type.MISS && beamLong >= most - 0.5 ? hit : null;
		int fire = beamColor(blowing, 0);
		if (burning == 1) {
			// It breaks out: a ring of fire around its jaws.
			for (int i = 0; i < 90; i++) {
				double a = Mth.TWO_PI * i / 90;
				Vec3 out = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
				Vec3 v = out.scale(0.9 + 0.5 * random.nextDouble()).add(aim.scale(0.3)).add(along);
				level().addParticle(puff(isManyColored() ? color(i / 90f) : i % 2 == 0 ? fire : kind().deep, 2.4f), true, true, mouth.x, mouth.y, mouth.z, v.x, v.y, v.z);
			}
		}
		double fast = reach() * 0.1;
		// Tongues of fire that come off the beam, black ones among them.
		for (int i = 0; i < 6; i++) {
			double far = beamLong * (0.15 + 0.85 * random.nextDouble()), a = random.nextDouble() * Mth.TWO_PI;
			Vec3 out = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
			Vec3 at = mouth.add(aim.scale(far)).add(out.scale(1.1 + far * 0.035));
			Vec3 v = aim.scale(fast * 0.3).add(out.scale(0.1 + 0.1 * random.nextDouble())).add(along.scale(0.5));
			level().addParticle(puff(i % 3 == 0 ? 0x0c0614 : beamColor(blowing, (float) far), 1.3f), true, true, at.x, at.y, at.z, v.x, v.y, v.z);
		}
		for (DragonKind kind : kinds) {
			for (int n = 0; n < 4; n++) {
				double far = beamLong * random.nextDouble();
				Vec3 at = mouth.add(aim.scale(far));
				Vec3 v = aim.scale(fast * 0.5).add(random.nextGaussian() * 0.22, random.nextGaussian() * 0.22, random.nextGaussian() * 0.22).add(along);
				level().addParticle(ColorParticleOption.create(Dragons.SPARK, 0xff000000 | (isManyColored() ? kind : kind()).hot), true, true, at.x, at.y, at.z, v.x, v.y, v.z);
			}
		}
		if (beamHit != null) {
			strike(beamHit, burning, fire);
		}
		if (!isSilent()) {
			if (burning == 1) {
				level().playLocalSound(getX(), getY(), getZ(), SoundEvents.WARDEN_SONIC_BOOM, getSoundSource(), 6, 0.5f, false);
				level().playLocalSound(getX(), getY(), getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, getSoundSource(), 6, 0.6f, false);
				level().playLocalSound(getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_GROWL, getSoundSource(), 5, 0.45f, false);
			}
			if (blowing % 4 == 0) {
				level().playLocalSound(getX(), getY(), getZ(), kinds[blowing / 4 % kinds.length].roar, getSoundSource(), 3, 0.4f + 0.15f * random.nextFloat(), false);
			}
			if (burning % 11 == 2) {
				level().playLocalSound(getX(), getY(), getZ(), SoundEvents.TRIDENT_RIPTIDE_3.value(), getSoundSource(), 3, 0.5f, false);
			}
		}
	}

	/** Light and darkness run into its open jaws, faster and faster. */
	private void gather(Vec3 mouth, Vec3 aim, Vec3 side, Vec3 up, Vec3 along, float t, DragonKind[] kinds) {
		if (blowing == 1 && !isSilent()) {
			level().playLocalSound(getX(), getY(), getZ(), SoundEvents.WARDEN_SONIC_CHARGE, getSoundSource(), 5, 0.6f, false);
			level().playLocalSound(getX(), getY(), getZ(), SoundEvents.BEACON_POWER_SELECT, getSoundSource(), 4, 0.5f, false);
		}
		for (int i = 0; i < kinds.length * 2; i++) {
			DragonKind kind = isManyColored() ? kinds[i % kinds.length] : kind();
			double a = Mth.TWO_PI * i / kinds.length + blowing * 0.35;
			double r = 11 * (1 - 0.6 * t);
			Vec3 at = mouth.add(aim.scale(4)).add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r));
			Vec3 in = mouth.add(aim.scale(0.5)).subtract(at).scale(0.12).add(along);
			if (i % 4 == 0 && t < 0.7f) {
				// Few of them, and none at the end: they would hide the beam.
				level().addParticle(puff(i % 8 == 0 ? 0x0c0614 : kind.color, 1.1f), true, true, at.x, at.y, at.z, in.x, in.y, in.z);
			}
			level().addParticle(ColorParticleOption.create(Dragons.SPARK, 0xff000000 | kind.hot), true, true, at.x, at.y, at.z, in.x, in.y, in.z);
		}
	}

	/** Where it hits, the ground bursts: fire runs out to all sides, and pieces of it fly up. Nothing is really broken. */
	private void strike(BlockHitResult hit, int burning, int fire) {
		Vec3 at = hit.getLocation();
		Vec3 out = new Vec3(hit.getDirection().getUnitVec3f());
		Vec3 a = Math.abs(out.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), b = out.cross(a);
		var ground = level().getBlockState(hit.getBlockPos());
		// Whoever is in the middle of it still has to see something, above all its rider.
		boolean close = at.distanceTo(shownMouth()) < 16;
		for (int i = 0; i < (close ? 5 : 18); i++) {
			double turn = random.nextDouble() * Mth.TWO_PI, v = 0.5 + 0.7 * random.nextDouble();
			Vec3 way = a.scale(Math.cos(turn) * v).add(b.scale(Math.sin(turn) * v)).add(out.scale(0.1 + 0.4 * random.nextDouble()));
			level().addParticle(puff(i % 4 == 0 ? 0x0c0614 : i % 4 == 1 ? 0xfff2d0 : isManyColored() ? color(blowing / 70f + i * 0.01f) : fire, close ? 1.6f : 3.2f), true, true, at.x + out.x * 0.4, at.y + out.y * 0.4, at.z + out.z * 0.4, way.x, way.y, way.z);
		}
		if (!ground.isAir()) {
			for (int i = 0; i < 26; i++) {
				Vec3 way = new Vec3(random.nextGaussian() * 0.35, 0.35 + 0.6 * random.nextDouble(), random.nextGaussian() * 0.35).add(out.scale(0.3));
				level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), true, true, at.x + random.nextGaussian() * 1.5, at.y + 0.3, at.z + random.nextGaussian() * 1.5, way.x, way.y, way.z);
			}
		}
		level().addParticle(ParticleTypes.LAVA, true, true, at.x, at.y + 0.3, at.z, 0, 0, 0);
		if (burning % 7 == 0 && !isSilent()) {
			level().playLocalSound(at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), getSoundSource(), 4, 0.5f + 0.2f * random.nextFloat(), false);
		}
	}

	/** How hard the ground shakes under someone here, from 0 to 1. */
	public float shake(Vec3 where) {
		if (beamFade <= 0) {
			return 0;
		}
		float t = beamAge / WIND_UP;
		float strong = t < 1 ? 0.25f * t * t : (1 - 0.5f * Math.min(1, (beamAge - WIND_UP) / 20)) * beamFade;
		double far = Math.min(where.distanceTo(position()), beamHit == null ? 1e9 : where.distanceTo(beamHit.getLocation()));
		return strong * (float) Math.clamp(1.15 - far / 70, 0, 1);
	}

	/** Sparks fall from it, and in full flight each of its four wings draws a ribbon of light through the sky. */
	@Override
	protected void sparkle(boolean fast) {
		if (isAsleep()) {
			return;
		}
		if (!fast) {
			level().addParticle(ColorParticleOption.create(Dragons.SPARK, 0xff000000 | color(random.nextFloat())), getRandomX(1.3), getRandomY(), getRandomZ(1.3), 0, 0.02, 0);
			return;
		}
		Vec3 nose = Vec3.directionFromRotation(0, getYRot());
		Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90);
		double sweep = 1 - 0.35 * dash;
		for (int pair = 0; pair < 2; pair++) {
			double wide = (pair == 0 ? 7.1 : 4.3) * SIZE * sweep, back = (pair == 0 ? -0.4 + 2.2 * dash : 0.9 + 0.8 * dash) * SIZE;
			double lift = Math.sin(swing(wing) - (pair == 0 ? 0.5 : 1.4)) * (pair == 0 ? 3.2 : 1.8) * beat * SIZE;
			for (int s = -1; s <= 1; s += 2) {
				double lean = -s * Math.sin(roll * Mth.DEG_TO_RAD) * wide;
				int parts = Math.clamp((int) Math.ceil(Math.sqrt(distanceToSqr(xo, yo, zo)) / 0.28), 1, 12);
				for (int i = 0; i < parts; i++) {
					double t = i / (double) parts;
					double x = Mth.lerp(t, getX(), xo) + side.x * wide * s - nose.x * back, y = Mth.lerp(t, getY(), yo) + 2 * SIZE + lift + lean, z = Mth.lerp(t, getZ(), zo) + side.z * wide * s - nose.z * back;
					level().addParticle(new DustParticleOptions(color(tickCount / 240f + pair * 0.08f), 1.5f - 0.5f * pair + 0.8f * dash), true, true, x, y, z, 0, 0, 0);
				}
			}
		}
	}

	@Override
	public boolean breathe() {
		return !isAsleep() && super.breathe();
	}

	@Override
	protected float getSoundVolume() {
		return 3;
	}

	@Override
	public float getVoicePitch() {
		return 0.55f + random.nextFloat() * 0.1f;
	}
}
