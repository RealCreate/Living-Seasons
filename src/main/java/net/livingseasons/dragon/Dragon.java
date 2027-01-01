package net.livingseasons.dragon;

import net.livingseasons.carts.Cage;
import net.livingseasons.dragonarmor.DragonSpoils;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.end.EndItems;
import net.livingseasons.wishes.VillageDragons;
import net.livingseasons.mixin.MobLootAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The dragon that hatches from the egg. It follows whoever woke it, grows with time and food, becomes the variety that
 * it was fed to be, and once grown and saddled carries two riders through the air.
 *
 * <p>There are two ways it flies, and both go through {@link #fly}: a rider steers it from their own game, and goals
 * steer it with {@link #steer}. A dragon that nobody steers glides down and lands.
 *
 * <p>Wild ones come from {@link Dragons#spawnWild}: they have a home that they circle, can't be tamed and attack.
 */
public class Dragon extends TamableAnimal implements HasCustomInventoryScreen {
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> GROWTH = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> BREATHING = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.BOOLEAN);
	/** Where its breath goes, for the eyes of everyone but the rider, whose own game knows it better. */
	private static final EntityDataAccessor<Vector3fc> AIM = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.VECTOR3);

	/** The number of whoever breathes from the second seat, or 0. */
	private static final EntityDataAccessor<Integer> GUNNER = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.INT);

	/** How it rests, one of the four below. */
	private static final EntityDataAccessor<Integer> REST = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.INT);
	public static final int UP = 0, SITTING = 1, LYING = 2, ASLEEP = 3;
	/** Ticks of rest after which it lies down, and after which it falls asleep. */
	private static final int LIES_AFTER = 160, SLEEPS_AFTER = 1500;
	/** When its owner has stayed in one place for so long, it settles down by itself. */
	private static final int CALM = 400;

	/** Growth at which it can fight and flutter after you, at which it can carry you, and at which it stops to grow. */
	public static final float YOUNG = 0.25f;
	public static final float GROWN = 1f;
	public static final float ANCIENT = 3f;

	private static final int BREATH_TICKS = 40;
	private static final int BREATH_REST = 100;
	/** After a meal it is full for this long. */
	private static final int FULL_TICKS = 600;
	/** So many morsels of one kind turn a grown dragon. */
	public static final int TURNING = 5;

	private final int[] tastes = new int[DragonKind.values().length];
	private int full;
	/** Ticks until its scales are loose and a brush takes some off. */
	private int molt = DragonSpoils.moltTicks(this);
	int breath;
	int breathRest;
	/** Growth in the full number of digits. The one that the client knows moves in steps. */
	private float growth;
	private @Nullable BlockPos home;
	private int homeRadius;
	/** Where it was told to stay. It goes back there after it has defended its owner. */
	private @Nullable BlockPos post;
	/** The last one that hurt its owner and that it went for. */
	private java.util.@Nullable UUID avenging;
	int resting;
	/** For how long its owner has not gone anywhere, and where that is. */
	private int calm;
	private @Nullable Vec3 ownerAt;
	private boolean ownerNear;

	/** Where a goal wants it to fly this tick. */
	@Nullable Vec3 course;
	double pace;
	private int courseAge;

	// The rider's own game: whether it is in the air, and the speed won by diving.
	boolean aloft;
	private double rush;
	int offGround;
	private int hint;

	// What the eye sees. Client only.
	public float air;
	public float airO;
	public float wing;
	public float wingO;
	/** How hard the wings beat: 0 gliding, 1 climbing. */
	public float beat = 1;
	public float beatO = 1;
	public float pitch;
	public float pitchO;
	public float roll;
	public float rollO;
	public float jaw;
	public float jawO;
	/** How far it is down on its haunches, down on its belly, and asleep. */
	public float haunch, haunchO, lie, lieO, doze, dozeO;
	/** How low it holds its neck for the rider to see over it. */
	public float carry, carryO;
	/** How far its eyes are closed. */
	public float lids, lidsO;
	private int blink = 60;
	/** The ground under its feet: how it slopes up ahead and to the left, in radians, and how much the body sinks, in pixels of the model. */
	public float slope, slopeO, lean, leanO, sink, sinkO;
	/** How high each foot stands, in pixels of the model. The order of the legs is that of {@link #legPhase}. */
	public final float[] stand = new float[4], standO = new float[4];
	/** Where its head turns on this screen, in degrees from its body: it follows what it looks at as slowly as its size asks for. */
	public float gazeYaw, gazeYawO, gazePitch, gazePitchO;
	private float gazeSpin, gazeNod;
	/** How high the ground is under its neck and under its tail, in pixels of the model, see {@link #FEEL_NECK}. */
	public final float[] before = new float[9], beforeO = new float[9], behind = new float[16], behindO = new float[16];
	/** Where its mouth was drawn last, and when. The eye is the best judge of where a flame begins. */
	private @Nullable Vec3 drawnMouth;
	private int drawnAt;

	public Dragon(EntityType<? extends Dragon> type, Level level) {
		super(type, level);
		moveControl = new DragonGoals.Walk(this);
	}

	@Override
	protected BodyRotationControl createBodyControl() {
		return new DragonGoals.Body(this);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Animal.createAnimalAttributes()
			.add(Attributes.MAX_HEALTH, 20)
			.add(Attributes.ATTACK_DAMAGE, 3)
			.add(Attributes.ARMOR, 4)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
			.add(Attributes.MOVEMENT_SPEED, 0.26)
			// Blocks per tick, unlike for other animals.
			.add(Attributes.FLYING_SPEED, 0.8)
			.add(Attributes.STEP_HEIGHT, 1.1)
			.add(Attributes.FOLLOW_RANGE, 40)
			.add(Attributes.CAMERA_DISTANCE, 8);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new DragonGoals.Rest(this));
		goalSelector.addGoal(1, new DragonGoals.BackToPost(this));
		goalSelector.addGoal(2, new DragonGoals.Fight(this));
		goalSelector.addGoal(3, new DragonGoals.FlyToOwner(this));
		goalSelector.addGoal(4, new DragonGoals.Follow(this));
		goalSelector.addGoal(4, new DragonGoals.CircleHome(this));
		goalSelector.addGoal(6, new DragonGoals.Stroll(this));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new DragonGoals.Defend(this));
		targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
		targetSelector.addGoal(3, new HurtByTargetGoal(this));
		targetSelector.addGoal(4, new DragonGoals.GuardHome(this));
	}

	/** How it is built, for everything that moves. */
	public Build build() {
		return Build.HATCHED;
	}

	// --- Data ---

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(KIND, 0);
		data.define(GROWTH, 0f);
		data.define(FLYING, false);
		data.define(BREATHING, false);
		data.define(AIM, new Vector3f(0, 0, 1));
		data.define(REST, UP);
		data.define(GUNNER, 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (GROWTH.equals(accessor)) {
			refreshDimensions();
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("kind", DragonKind.CODEC, kind());
		output.putFloat("growth", growth);
		output.putIntArray("tastes", tastes);
		output.putInt("full", full);
		output.putInt("molt", molt);
		output.putBoolean("flying", isFlying());
		output.storeNullable("home", BlockPos.CODEC, home);
		output.putInt("home_radius", homeRadius);
		output.storeNullable("post", BlockPos.CODEC, post);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		// First, because its health depends on it.
		setGrowth(input.getFloatOr("growth", 0));
		super.readAdditionalSaveData(input);
		setKind(input.read("kind", DragonKind.CODEC).orElse(DragonKind.VOID));
		readTastes(input.getIntArray("tastes").map(a -> Arrays.stream(a).boxed().toList()).orElse(List.of()));
		full = input.getIntOr("full", 0);
		molt = input.getIntOr("molt", 0);
		setFlying(input.getBooleanOr("flying", false));
		home = input.read("home", BlockPos.CODEC).orElse(null);
		homeRadius = input.getIntOr("home_radius", 32);
		post = input.read("post", BlockPos.CODEC).orElse(null);
	}

	private void readTastes(List<Integer> from) {
		Arrays.fill(tastes, 0);
		for (int i = 0; i < Math.min(tastes.length, from.size()); i++) {
			tastes[i] = from.get(i);
		}
	}

	public DragonKind kind() {
		return DragonKind.of(entityData.get(KIND));
	}

	public void setKind(DragonKind kind) {
		entityData.set(KIND, kind.ordinal());
	}

	/** 0 just hatched, 1 grown, 3 as large as the Ender Dragon. */
	public float growth() {
		return level().isClientSide() ? entityData.get(GROWTH) : growth;
	}

	public void setGrowth(float to) {
		growth = Math.clamp(to, 0, most());
		if (Math.abs(growth - entityData.get(GROWTH)) >= 0.004f || growth == most() || growth == 0) {
			entityData.set(GROWTH, growth);
		}
		strengthen();
	}

	/** The growth at which it is as large as it gets. */
	public float most() {
		return ANCIENT;
	}

	/** Gives it the health and the bite for its size. */
	protected void strengthen() {
		double health = 20 + 100 * Math.min(growth, 1) + 40 * Math.max(0, growth - 1);
		var most = getAttribute(Attributes.MAX_HEALTH);
		if (Math.abs(most.getBaseValue() - health) >= 0.5) {
			float part = getHealth() / getMaxHealth();
			most.setBaseValue(health);
			setHealth(part * getMaxHealth());
			getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(3 + 7 * Math.min(growth, 1) + 2.5 * Math.max(0, growth - 1));
			getAttribute(Attributes.CAMERA_DISTANCE).setBaseValue(4 + 6 * size());
		}
	}

	public boolean isYoung() {
		return growth() >= YOUNG;
	}

	public boolean isGrown() {
		return growth() >= GROWN;
	}

	/** How large it is: 1 when it has just grown up. */
	public float size() {
		float g = growth();
		return g < YOUNG ? Mth.lerp(g / YOUNG, 0.22f, 0.42f) : g < GROWN ? Mth.lerp((g - YOUNG) / (GROWN - YOUNG), 0.42f, 1f) : Mth.lerp((g - GROWN) / (ANCIENT - GROWN), 1f, 1.5f);
	}

	@Override
	public EntityDimensions getDefaultDimensions(Pose pose) {
		return getType().getDimensions().scale(size());
	}

	/** Its age is its growth. The vanilla one would make it jump from small to large. */
	@Override
	public boolean canBeABaby() {
		return false;
	}

	public boolean isWild() {
		return home != null;
	}

	/** Wild, and an enemy to players. A shy one and the keeper of a village have a home too, but harm nobody. */
	public boolean isFierce() {
		return isWild() && !VillageDragons.isBonded(this);
	}

	public void leaveHome() {
		home = null;
	}

	public @Nullable BlockPos home() {
		return home;
	}

	public int homeRadius() {
		return homeRadius;
	}

	/** Makes it a wild dragon that circles this place. */
	public void setHome(BlockPos pos, int radius) {
		home = pos.immutable();
		homeRadius = radius;
		setPersistenceRequired();
	}

	/** What it drops, in place of the empty table of its type. */
	public void setLootTable(ResourceKey<LootTable> table) {
		((MobLootAccessor) this).livingseasons$setLootTable(Optional.of(table));
	}

	public boolean isBreathing() {
		return entityData.get(BREATHING);
	}

	// --- Soul ---

	/** What goes back into the egg. Null for a dragon without an owner. */
	public @Nullable DragonSoul soul() {
		var owner = getOwnerReference();
		if (owner == null) {
			return null;
		}
		String name = getOwner() instanceof Player player ? player.getPlainTextName() : "";
		// Not isSaddled(), which says no for one that has just died.
		ItemStack saddle = getItemBySlot(EquipmentSlot.SADDLE);
		return new DragonSoul(kind(), growth, Arrays.stream(tastes).boxed().toList(), Optional.ofNullable(getCustomName()), owner.getUUID(), name, !saddle.isEmpty(),
			saddle.isEmpty() ? Optional.empty() : Optional.of(ItemStackTemplate.fromNonEmptyStack(saddle)), Optional.empty());
	}

	protected void take(DragonSoul soul) {
		setKind(soul.kind());
		setGrowth(soul.growth());
		readTastes(soul.tastes());
		setCustomName(soul.name().orElse(null));
		if (soul.saddled()) {
			setItemSlot(EquipmentSlot.SADDLE, soul.saddle().map(ItemStackTemplate::create).orElseGet(() -> new ItemStack(Items.SADDLE)));
			setGuaranteedDrop(EquipmentSlot.SADDLE);
		}
	}

	/** A dragon with an owner does not die: it goes back into its egg, and that goes to the owner wherever they are. */
	@Override
	public void die(DamageSource source) {
		DragonSoul soul = level() instanceof ServerLevel ? soul() : null;
		if (soul == null || isRemoved()) {
			super.die(source);
			return;
		}
		ServerLevel level = (ServerLevel) level();
		for (Entity rider : List.copyOf(getPassengers())) {
			catchRider(rider);
		}
		ejectPassengers();
		level.sendParticles(new DustParticleOptions(glow(), 2.5f), getX(), getY(0.5), getZ(), 90, getBbWidth() * 0.7, getBbHeight() * 0.5, getBbWidth() * 0.7, 0);
		level.sendParticles(ParticleTypes.END_ROD, getX(), getY(0.5), getZ(), 40, 0.4, 0.4, 0.4, 0.12);
		playSound(SoundEvents.ENDER_DRAGON_DEATH, 0.5f, 1.8f);
		Dragons.giveBack(level.getServer(), soul, getCombatTracker().getDeathMessage());
		discard();
	}

	static void catchRider(Entity rider) {
		if (rider instanceof LivingEntity living) {
			living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400));
		}
	}

	// --- Food and care ---

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(ItemTags.MEAT) || stack.is(ItemTags.FISHES) || taste(stack) != null;
	}

	/** The kind that this food would turn it into. Null for one that stays what it is. */
	protected @Nullable DragonKind likes(ItemStack stack) {
		return taste(stack);
	}

	/** The kind that this food leads to, or null. */
	public static @Nullable DragonKind taste(ItemStack stack) {
		if (stack.getItem() instanceof MorselItem morsel) {
			return morsel.kind;
		}
		for (DragonKind kind : DragonKind.values()) {
			if (stack.is(kind.food)) {
				return kind;
			}
		}
		return null;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		ItemStack stack = player.getItemInHand(hand);
		return isAlive() && stack.getItem() instanceof DragonSpawnEggItem egg ? egg.hatchling(player, this, stack) : super.interact(player, hand, location);
	}

	@Override
	public ItemStack getPickResult() {
		return DragonSpawnEggItem.of(this);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!isTame() || isWild()) {
			return InteractionResult.PASS;
		}
		// Before its food, because frost dragons like to eat these.
		if (stack.is(EndItems.STAR_SHARD) && isGrown() && isOwnedBy(player) && hand == InteractionHand.MAIN_HAND) {
			if (player instanceof ServerPlayer owner) {
				ElderStory.tell(owner, this, stack);
			}
			return InteractionResult.SUCCESS;
		}
		if (isFood(stack)) {
			if (level().isClientSide()) {
				return InteractionResult.SUCCESS;
			}
			return eat((ServerPlayer) player, hand, stack);
		}
		if (stack.is(Items.BRUSH)) {
			return brush(player, hand, stack);
		}
		if (DragonSaddle.look(stack) != null) {
			if (!isGrown()) {
				return say(player, "too_small");
			}
			if (!isOwnedBy(player)) {
				return say(player, "not_yours");
			}
			if (player instanceof ServerPlayer owner) {
				DragonSaddle.put(this, owner, stack);
			}
			return InteractionResult.SUCCESS;
		}
		if (stack.is(Items.SADDLE) || stack.is(Items.SHEARS) || stack.is(Items.NAME_TAG) || stack.is(Items.LEAD) || hand != InteractionHand.MAIN_HAND) {
			if (stack.is(Items.SADDLE) && !isGrown()) {
				return say(player, "too_small");
			}
			return InteractionResult.PASS;
		}
		boolean mine = isOwnedBy(player);
		if (player.isSecondaryUseActive() || !isGrown()) {
			if (!mine) {
				return say(player, "not_yours");
			}
			if (!level().isClientSide() && !isVehicle()) {
				order(player);
			}
			return InteractionResult.SUCCESS;
		}
		if (!isSaddled()) {
			return say(player, "no_saddle");
		}
		if (!mine && getControllingPassenger() == null) {
			return say(player, "not_yours");
		}
		if (!level().isClientSide() && Cage.riders(this) > 1) {
			DragonSaddle.clear(this);
		}
		if (!level().isClientSide() && player.startRiding(this)) {
			setOrderedToSit(false);
			setInSittingPose(false);
			hint = 12;
			if (mine) {
				DragonSaddle.invite(this, (ServerPlayer) player);
			}
		}
		return InteractionResult.SUCCESS;
	}

	/** Tells it to lie down and stay, or to come along again. */
	protected void order(Player player) {
		boolean stay = !isOrderedToSit();
		setOrderedToSit(stay);
		post = stay ? blockPosition() : null;
		navigation.stop();
		setTarget(null);
		jumping = false;
		say(player, stay ? "stays" : "comes");
		if (stay && player instanceof ServerPlayer owner) {
			net.livingseasons.work.Work.stays(owner, this);
		}
	}

	void avenge(@Nullable LivingEntity foe) {
		avenging = foe == null ? null : foe.getUUID();
	}

	/** Whether it went for this one because it hurt its owner. */
	public boolean isAvenging(LivingEntity foe) {
		return foe.getUUID().equals(avenging);
	}

	@Nullable BlockPos post() {
		return isOrderedToSit() ? post : null;
	}

	/** It can't get back to where it was, so here is as good. */
	void settleHere() {
		post = blockPosition();
	}

	/** Takes off loose scales, now and then. Only its owner may. */
	protected InteractionResult brush(Player player, InteractionHand hand, ItemStack brush) {
		if (!(player instanceof ServerPlayer server)) {
			return InteractionResult.SUCCESS;
		}
		if (!isGrown()) {
			return say(player, "brush.small");
		}
		if (!isOwnedBy(player)) {
			return say(player, "not_yours");
		}
		int left = moltLeft(server);
		if (left > 0) {
			int minutes = (left + 1199) / 1200;
			server.sendSystemMessage(Component.translatable("livingseasons.dragon.brush.wait", getDisplayName(), minutes), true);
			return InteractionResult.SUCCESS;
		}
		brushed(server);
		DragonSpoils.brush(server, this);
		brush.hurtAndBreak(4, player, hand.asEquipmentSlot());
		return InteractionResult.SUCCESS;
	}

	/** Ticks until this player can brush it again. */
	protected int moltLeft(ServerPlayer player) {
		return molt;
	}

	protected void brushed(ServerPlayer player) {
		molt = DragonSpoils.moltTicks(this);
	}

	/** Its scales come loose with time. Then some of them glitter as they fall. */
	private void molt(ServerLevel level) {
		if (!isTame() || !isGrown()) {
			return;
		}
		if (molt > 0) {
			molt--;
		} else if (tickCount % 15 == 0) {
			level.sendParticles(new DustParticleOptions(glow(), 1.4f), getX(), getY(0.6), getZ(), 3, getBbWidth() * 0.4, getBbHeight() * 0.25, getBbWidth() * 0.4, 0);
			level.sendParticles(ParticleTypes.END_ROD, getX(), getY(0.7), getZ(), 1, getBbWidth() * 0.4, getBbHeight() * 0.2, getBbWidth() * 0.4, 0.01);
		}
	}

	/** Ticks until it can be brushed. */
	public void setMolt(int ticks) {
		molt = ticks;
	}

	protected InteractionResult say(Player player, String key) {
		if (player instanceof ServerPlayer server) {
			server.sendSystemMessage(Component.translatable("livingseasons.dragon." + key, getDisplayName()), true);
		}
		return InteractionResult.SUCCESS;
	}

	protected InteractionResult eat(ServerPlayer player, InteractionHand hand, ItemStack stack) {
		DragonKind taste = likes(stack);
		boolean morsel = stack.getItem() instanceof MorselItem;
		boolean hurt = getHealth() < getMaxHealth();
		boolean hungry = full <= 0 && growth < most();
		// A morsel is a treat, there is always room for it.
		if (!hurt && !hungry && !(morsel && (growth < GROWN || taste != kind()))) {
			return say(player, growth < most() ? "full" : "content");
		}
		usePlayerItem(player, hand, stack);
		float before = getHealth();
		heal(6 + getMaxHealth() * 0.05f);
		if (hurt) {
			net.livingseasons.deeds.Deeds.add(player, "dragon_healed", Math.max(1, Math.round(getHealth() - before)));
		}
		if (hungry || morsel) {
			full = FULL_TICKS;
			growBy(morsel ? 0.1f : 0.03f);
		}
		if (taste != null) {
			savor(player, taste, morsel);
		}
		playSound(SoundEvents.GENERIC_EAT.value(), 1, 1.3f - 0.5f * Math.min(size(), 1));
		jawSnap();
		Vec3 mouth = mouth();
		((ServerLevel) level()).sendParticles(taste == null ? ParticleTypes.HAPPY_VILLAGER : new DustParticleOptions(taste.color, 1.2f), mouth.x, mouth.y, mouth.z, 12,
			0.3 * size(), 0.3 * size(), 0.3 * size(), 0);
		return InteractionResult.SUCCESS;
	}

	/** Someone who looks after it gives it something. It fills it, heals it and lets it grow like a meal from its owner. */
	public void tended(ItemStack food) {
		heal(6 + getMaxHealth() * 0.05f);
		if (growth < most()) {
			full = FULL_TICKS;
			growBy(0.03f);
		}
		DragonKind taste = likes(food);
		if (taste != null) {
			savor(getOwner() instanceof ServerPlayer owner ? owner : null, taste, false);
		}
		playSound(SoundEvents.GENERIC_EAT.value(), 1, 1.3f - 0.5f * Math.min(size(), 1));
		jawSnap();
	}

	/** Whether its scales are loose. */
	public boolean isLoose() {
		return isTame() && isGrown() && molt <= 0;
	}

	/** Someone who looks after it brushes it. @return the scales, which come loose again as slowly as always */
	public ItemStack combed() {
		molt = DragonSpoils.moltTicks(this);
		return DragonSpoils.loose(this);
	}

	public int molt() {
		return molt;
	}

	protected void jawSnap() {
		level().broadcastEntityEvent(this, SNAP);
	}

	private static final byte SNAP = 90;
	private static final byte GREET = 91;
	private int snap;

	@Override
	public void handleEntityEvent(byte id) {
		if (id == SNAP) {
			snap = 8;
		} else if (id == GREET) {
			if (!isFlying() && !isVehicle()) {
				begin(Gesture.GREET);
			}
		} else {
			super.handleEntityEvent(id);
		}
	}

	/** A growing dragon becomes what it ate most. A grown one keeps its kind until it had enough morsels of another. */
	private void savor(@Nullable ServerPlayer player, DragonKind taste, boolean morsel) {
		DragonKind before = kind();
		if (growth < GROWN) {
			tastes[taste.ordinal()] += morsel ? 8 : 1;
			if (tastes[taste.ordinal()] > tastes[before.ordinal()]) {
				turn(player, taste);
			}
		} else if (morsel && taste != before) {
			int had = tastes[taste.ordinal()] + 1;
			Arrays.fill(tastes, 0);
			if (had >= TURNING) {
				turn(player, taste);
			} else {
				tastes[taste.ordinal()] = had;
				if (player == null) {
					return;
				}
				player.sendSystemMessage(Component.translatable("livingseasons.dragon.turning", getDisplayName(), taste.title(), had, TURNING), true);
			}
		}
	}

	private void turn(@Nullable ServerPlayer player, DragonKind to) {
		if (to == kind()) {
			return;
		}
		setKind(to);
		((ServerLevel) level()).sendParticles(new DustParticleOptions(to.color, 2f), getX(), getY(0.5), getZ(), 60, getBbWidth() * 0.6, getBbHeight() * 0.5, getBbWidth() * 0.6, 0);
		playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2, 0.8f);
		if (player == null) {
			return;
		}
		player.sendSystemMessage(Component.translatable("livingseasons.dragon.turned", getDisplayName(), to.title()), true);
	}

	/** Grows, and tells the owner when it can do something new. */
	private void growBy(float by) {
		float before = growth;
		setGrowth(growth + by);
		String news = before < YOUNG && growth >= YOUNG ? "young" : before < GROWN && growth >= GROWN ? "grown" : most() >= ANCIENT && before < ANCIENT && growth >= ANCIENT ? "ancient" : null;
		if (news != null) {
			if (growth >= GROWN && before < GROWN) {
				Arrays.fill(tastes, 0);
				DragonSpoils.molt(this);
			}
			playSound(SoundEvents.ENDER_DRAGON_GROWL, 1, 1.5f - 0.5f * Math.min(size(), 1));
			if (getOwner() instanceof ServerPlayer owner) {
				owner.sendSystemMessage(Component.translatable("livingseasons.dragon." + news, getDisplayName()).withStyle(ChatFormatting.GOLD));
			}
		}
	}

	@Override
	public boolean canUseSlot(EquipmentSlot slot) {
		return slot != EquipmentSlot.SADDLE ? super.canUseSlot(slot) : isAlive() && isGrown() && !isWild();
	}

	@Override
	public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		return null;
	}

	@Override
	public boolean canFallInLove() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	// --- Every tick ---

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel level) {
			serverTick(level);
		} else {
			look();
		}
	}

	protected void serverTick(ServerLevel level) {
		if (!isAlive()) {
			return;
		}
		if (full > 0) {
			full--;
		}
		if (!isWild() && growth < most() && !VillageDragons.isBonded(this)) {
			growBy(1f / (Math.max(1, SeasonsConfig.INSTANCE.dragonGrowMinutes) * 1200f));
		}
		molt(level);
		if (tickCount % 100 == 0 && getHealth() < getMaxHealth()) {
			heal(isOrderedToSit() ? 3 : 1);
		}
		LivingEntity rider = getControllingPassenger();
		if (rider != null) {
			// The rider's game moves it. Here only its place is known.
			setFlying(!onGround() && level.noCollision(this, getBoundingBox().expandTowards(0, -0.8, 0)));
			if (hint > 0 && --hint == 0 && rider instanceof ServerPlayer player) {
				Component controls = Component.translatable("livingseasons.dragon.controls", Component.keybind("key.jump"), Component.keybind("key.sneak"), Component.keybind("key.livingseasons.dragon_breath"));
				player.sendSystemMessage(!opensBags(player) ? controls
					: Component.empty().append(controls).append(" · ").append(Component.translatable("livingseasons.dragon_saddle.controls", Component.keybind("key.inventory"))), true);
				for (Entity passenger : getPassengers()) {
					if (hasDragonSaddle() && passenger != player && passenger instanceof ServerPlayer friend) {
						friend.sendSystemMessage(Component.translatable("livingseasons.dragon_saddle.gunner", Component.keybind("key.livingseasons.dragon_breath")), true);
					}
				}
			}
		} else if (tickCount % 10 == 0 && isVehicle()) {
			DragonSaddle.clear(this);
		}
		if (isFlying() && isGrown()) {
			Dragons.shed(level, this);
		}
		rest();
		if (breathRest > 0) {
			breathRest--;
		}
		if (breath > 0) {
			breatheOn(level);
			if (--breath == 0) {
				entityData.set(BREATHING, false);
			}
		}
	}

	/** Settles down step by step: it sits, then lies down, then sleeps. Told to stay it does so at once, and by itself when its owner is busy in one place. */
	private void rest() {
		LivingEntity owner = isTame() ? getOwner() : null;
		boolean near = owner != null && owner.level() == level() && distanceToSqr(owner) < Mth.square(8 + 4 * size());
		if (near && (ownerAt == null || owner.position().distanceToSqr(ownerAt) < 9)) {
			calm++;
			ownerAt = ownerAt == null ? owner.position() : ownerAt;
		} else {
			calm = 0;
			ownerAt = near ? owner.position() : null;
		}
		if (near && !ownerNear && resting > LIES_AFTER) {
			// It wakes up, and is glad.
			resting = LIES_AFTER + 1;
			level().broadcastEntityEvent(this, GREET);
		}
		ownerNear = near || owner != null && ownerNear && owner.level() == level() && distanceToSqr(owner) < Mth.square(16 + 4 * size());
		boolean told = isInSittingPose();
		if (!told && (!isCalm() || !navigation.isDone() || !onGround()) || isVehicle() || isFlying() || getTarget() != null || isBreathing()) {
			resting = 0;
			entityData.set(REST, UP);
			return;
		}
		resting++;
		// On a cart and in a cage there is no room to sit up.
		entityData.set(REST, isPassenger() ? LYING : resting < LIES_AFTER ? SITTING : resting < SLEEPS_AFTER ? LYING : ASLEEP);
	}

	/** For the elder dragon in its lair, which sleeps in its own way. */
	boolean isAsleepForGood() {
		return false;
	}

	protected boolean isCalm() {
		return calm > CALM && !isOrderedToSit();
	}

	/** {@link #UP}, {@link #SITTING}, {@link #LYING} or {@link #ASLEEP}. */
	public int resting() {
		return entityData.get(REST);
	}

	/** So far off its owner has to be before it comes along, in blocks. A large one needs more room. */
	public double followsFrom() {
		return 6 + 8 * size();
	}

	/** And so near it comes. */
	public double followsTo() {
		return 3 + 4 * size();
	}

	@Override
	public boolean shouldTryTeleportToOwner() {
		// It walks and flies. Only a hatchling that lost its way is brought along.
		LivingEntity owner = getOwner();
		return owner != null && owner.level() == level() && distanceToSqr(owner) > Mth.square(isYoung() ? 90 : 26);
	}

	// --- Breath ---

	/** Breathes at what it looks at. False while it has to rest. */
	public boolean breathe() {
		if (breathRest > 0 || !isYoung() || !isAlive() || level().isClientSide()) {
			return false;
		}
		breath = breathTicks();
		breathRest = BREATH_REST + breath;
		entityData.set(AIM, aim().toVector3f());
		entityData.set(BREATHING, true);
		playSound(shout(), 1.5f, 1.4f - 0.4f * Math.min(size(), 1));
		return true;
	}

	/** What one hears when it takes a breath. */
	protected SoundEvent shout() {
		return SoundEvents.ENDER_DRAGON_SHOOT;
	}

	/** Breathes for a player who sits on it: for the one in front, and on a dragon saddle for the one behind too, as long as the owner is there. */
	void breatheFor(ServerPlayer player) {
		LivingEntity pilot = getControllingPassenger();
		if (pilot == null || breathRest > 0 || pilot != player && !(hasDragonSaddle() && hasPassenger(player))) {
			return;
		}
		entityData.set(GUNNER, pilot == player ? 0 : player.getId());
		if (breathe() && pilot != player) {
			net.livingseasons.deeds.Deeds.event(player, "together", "gunner", 1);
		}
	}

	/** Whoever tells its breath where to go. */
	private @Nullable LivingEntity gunner() {
		int id = entityData.get(GUNNER);
		if (id != 0) {
			for (Entity passenger : getPassengers()) {
				if (passenger.getId() == id && passenger instanceof Player player) {
					return player;
				}
			}
		}
		return getControllingPassenger();
	}

	/** How long one breath lasts. */
	protected int breathTicks() {
		return BREATH_TICKS;
	}

	/** The first part of a breath, in which nothing comes out yet. */
	protected int windUp() {
		return 0;
	}

	/** How wide its breath gets on its way: blocks to the side for a block ahead. */
	protected double spread() {
		return 0.25;
	}

	/** What its breath does to someone besides the damage. */
	protected void touch(ServerLevel level, LivingEntity target) {
		kind().touch(level, target, this);
	}

	public Vec3 mouth() {
		Vec3 ahead = Vec3.directionFromRotation(0, noseYaw());
		float s = size();
		if (!isFlying()) {
			boolean low = isVehicle();
			return position().add(ahead.scale((low ? 1.1 : 1) * build().mouthAhead() * s)).add(0, (low ? 0.755 : 1) * build().mouthUp() * s, 0);
		}
		double tilt = pitch * Mth.DEG_TO_RAD;
		double far = build().mouthFar();
		return position().add(ahead.scale(far * s * Math.cos(tilt))).add(0, (build().middle() + 0.05 + far * Math.sin(tilt)) * s - bob(), 0);
	}

	/** Its neck turns to where its head looks, so the mouth is a little to the side then. */
	protected float noseYaw() {
		return getYRot() + 0.45f * Math.clamp(Mth.wrapDegrees(getYHeadRot() - getYRot()), -75, 75);
	}

	/** The renderer says where the mouth is on the screen. */
	public void drawMouth(Vec3 at) {
		drawnMouth = at;
		drawnAt = tickCount;
	}

	/** The mouth as it is seen on this screen. */
	public Vec3 shownMouth() {
		return drawnMouth != null && tickCount - drawnAt < 3 && drawnMouth.distanceToSqr(position()) < Mth.square(10 * size() + 4) ? drawnMouth : mouth();
	}

	Vec3 aim() {
		if (gunner() instanceof LivingEntity rider) {
			return rider.getLookAngle();
		}
		LivingEntity target = getTarget();
		return target != null ? target.getEyePosition().subtract(mouth()).normalize() : getLookAngle();
	}

	protected double reach() {
		return 6 + 9 * size();
	}

	protected void breatheOn(ServerLevel level) {
		Vec3 mouth = mouth();
		Vec3 aim = aim();
		entityData.set(AIM, aim.toVector3f());
		double reach = reach();
		// The first moment is only the deep breath before it.
		if (breath % 7 != 0 || breathTicks() - breath < windUp()) {
			return;
		}
		float damage = breathDamage();
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach + 2), this::mayBurn)) {
			Vec3 to = target.getBoundingBox().getCenter().subtract(mouth);
			double far = to.dot(aim);
			if (far > -1 && far < reach && to.subtract(aim.scale(far)).length() < 1 + far * spread() + target.getBbWidth() / 2 && hasLineOfSight(target)) {
				LivingEntity rider = gunner();
				if (target.hurtServer(level, rider instanceof Player player ? damageSources().mobProjectile(this, player) : damageSources().mobAttack(this), damage)) {
					touch(level, target);
				}
			}
		}
	}

	/** How hard one moment of its breath hits. */
	protected float breathDamage() {
		return (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.4f;
	}

	/** Its breath spares everyone who is no enemy: villagers, animals, pets and friends. */
	protected boolean mayBurn(LivingEntity target) {
		if (target == this || !target.isAlive() || hasPassenger(target) || isAlliedTo(target)) {
			return false;
		}
		if (isFierce()) {
			return target instanceof Player || target == getTarget();
		}
		if (VillageDragons.isBonded(this)) {
			return target == getTarget() || target instanceof Enemy && !(target instanceof net.minecraft.world.entity.Mob mob && net.livingseasons.band.Ally.isKept(mob));
		}
		if (target instanceof OwnableEntity pet && pet.getOwnerReference() != null && pet.getOwnerReference().equals(getOwnerReference())) {
			return false;
		}
		if (target instanceof Player other) {
			return getOwner() instanceof Player owner && other != owner && owner.canHarmPlayer(other) && other == getTarget();
		}
		return target instanceof Enemy || target == getTarget();
	}

	@Override
	public boolean canAttack(LivingEntity target) {
		return super.canAttack(target) && !(target instanceof Player && VillageDragons.isBonded(this)) && (isWild() || isYoung()) && !hasPassenger(target);
	}

	@Override
	public boolean wantsToAttack(LivingEntity target, LivingEntity owner) {
		return !(target instanceof OwnableEntity pet && pet.getOwner() == owner) && !(target instanceof Player other && owner instanceof Player me && !me.canHarmPlayer(other));
	}

	// --- Flight ---

	/** Whether it is in the air. In the rider's own game this is known at once. */
	public boolean isFlying() {
		return level().isClientSide() && isLocalInstanceAuthoritative() && getControllingPassenger() != null ? aloft : entityData.get(FLYING);
	}

	public void setFlying(boolean flying) {
		entityData.set(FLYING, flying);
	}

	/** Blocks per tick in level flight. */
	public double topSpeed() {
		return getAttributeValue(Attributes.FLYING_SPEED) * (0.75 + 0.25 * Math.min(size(), 1.5)) * Cage.drag(this);
	}

	/** Sends it to a place for the next moments, taking off if needed. Goals call this every tick. Pace 1 is its full speed. */
	public void steer(Vec3 to, double pace) {
		course = to;
		this.pace = pace;
		courseAge = 0;
		if (!isFlying()) {
			setFlying(true);
			setDeltaMovement(getDeltaMovement().add(0, 0.45, 0));
			navigation.stop();
		}
	}

	@Override
	public void travel(Vec3 input) {
		if (getControllingPassenger() instanceof Player rider) {
			if (ridden(rider)) {
				return;
			}
		} else if (isFlying()) {
			driftOrSteer();
			return;
		}
		super.travel(input);
	}

	/** The one way it moves through the air: it turns towards the speed that is wanted, a little every tick. */
	protected void fly(Vec3 wanted, double grip) {
		Vec3 now = getDeltaMovement();
		setDeltaMovement(now.add(wanted.subtract(now).scale(grip)));
		move(MoverType.SELF, getDeltaMovement());
	}

	private int facing;

	/** Turns it to a side that is not where it flies to, for this tick. */
	void face(float yaw) {
		facing = 2;
		setYRot(yaw);
		setYBodyRot(yaw);
		setYHeadRot(yaw);
	}

	/** Degrees per tick that it is turning now. */
	private float spin;

	/** The most degrees that it turns in a tick. A small one is nimble, and a large one needs its time. */
	public float agility() {
		return 6.4f / (0.6f + 0.45f * size());
	}

	/** One tick of turning towards a direction: it gathers speed, and slows down before it gets there. */
	static float ease(float spin, float left, float most) {
		float want = Math.clamp(left * 0.22f, -most, most);
		return spin + Math.clamp(want - spin, -most * 0.16f, most * 0.16f);
	}

	/** Turns the whole dragon towards this direction, as fast as it can. */
	void turnTo(float yaw) {
		float left = Mth.wrapDegrees(yaw - getYRot());
		spin = ease(spin, left, agility());
		if (Math.abs(left) < 0.4f && Math.abs(spin) < 0.4f) {
			spin = left;
		}
		setYRot(getYRot() + spin);
		setYBodyRot(getYRot());
		setYHeadRot(getYRot());
	}

	/** The same on its feet. Its head goes its own ways. */
	void turnFeet(float yaw) {
		float left = Mth.wrapDegrees(yaw - getYRot());
		spin = ease(spin, left, agility() * 1.3f);
		setYRot(getYRot() + (Math.abs(left) < 0.4f ? left : spin));
	}

	protected void driftOrSteer() {
		if (course == null || courseAge++ > 3) {
			course = null;
			// Nobody steers: down to the ground.
			Vec3 now = getDeltaMovement();
			fly(new Vec3(now.x * 0.9, -0.3, now.z * 0.9), 0.12);
		} else {
			Vec3 way = course.subtract(position());
			double far = way.length();
			Vec3 wanted = far < 0.01 ? Vec3.ZERO : way.scale(Math.min(topSpeed() * pace, far * 0.1) / far);
			double across = wanted.horizontalDistance();
			if (facing > 0) {
				// Something else turns it: it looks at its enemy and slips sideways.
				facing--;
				spin = 0;
			} else if (across > 0.02 && way.horizontalDistance() > 1) {
				float yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
				turnTo(yaw);
				// It flies where its nose points, in a bow, and slows down for a sharp one. Close to its goal it may slip sideways.
				float off = Mth.wrapDegrees(yaw - getYRot()) * Mth.DEG_TO_RAD;
				Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(across * Math.max(0.2, Mth.cos(off)));
				double bow = 0.85 * Math.clamp((way.horizontalDistance() - 2) / (6 + 4 * size()), 0, 1);
				wanted = new Vec3(Mth.lerp(bow, wanted.x, ahead.x), wanted.y, Mth.lerp(bow, wanted.z, ahead.z));
			} else {
				spin *= 0.8f;
			}
			if (horizontalCollision) {
				wanted = new Vec3(wanted.x * 0.5, 0.35, wanted.z * 0.5);
			}
			// It brakes harder than it speeds up, so that it does not shoot past its goal.
			fly(wanted, wanted.lengthSqr() < getDeltaMovement().lengthSqr() ? 0.2 : 0.09);
		}
		if (onGround() && getDeltaMovement().y <= 0.01 && (course == null || course.y < getY() + 1.5)) {
			setFlying(false);
		}
		if (isInWater() && course == null) {
			setFlying(false);
		}
	}

	/** Moves it for a rider in the air. False when it walks. */
	protected boolean ridden(Player rider) {
		if (!aloft) {
			offGround = onGround() || isInWater() ? 0 : offGround + 1;
			boolean leap = rider.isJumping() && (onGround() || isInWater() || offGround > 2);
			if (!leap && offGround < 5) {
				return false;
			}
			aloft = true;
			rush = 0;
			if (leap) {
				setDeltaMovement(getDeltaMovement().add(0, 0.55, 0));
			}
		}
		// Its nose follows the rider's eyes in a bow, and it flies where its nose points.
		float off = Mth.wrapDegrees(rider.getYRot() - getYRot());
		Vec3 look = Vec3.directionFromRotation(rider.getXRot(), getYRot() + off * 0.2f);
		double top = topSpeed();
		// A dive wins speed and a climb costs it.
		rush = Math.clamp((rush + Math.max(0, -look.y - 0.1) * 0.035 * (rider.zza > 0 ? 1 : 0)) * 0.985 - Math.max(0, look.y) * 0.02, 0, top * 0.8);
		Vec3 wanted = Vec3.ZERO;
		if (rider.zza > 0) {
			wanted = look.scale(top * (1 - 0.3 * Math.max(0, look.y)) + rush);
		} else if (rider.zza < 0) {
			wanted = look.multiply(1, 0, 1).scale(-0.2 * top);
		}
		if (rider.xxa != 0) {
			wanted = wanted.add(new Vec3(look.z, 0, -look.x).scale(Math.signum(rider.xxa) * 0.25 * top));
		}
		// Every stroke of the wings pushes it up, and between them it sinks a little.
		wanted = wanted.add(0, stroke() * beat * (rider.isJumping() ? 0.32 : 0.12), 0);
		wanted = wanted.add(0, (rider.isJumping() ? 0.45 : 0) - (rider.isShiftKeyDown() ? 0.45 : 0), 0);
		fly(wanted, rider.zza > 0 ? 0.1 : 0.12);
		if (onGround() && !rider.isJumping() && getDeltaMovement().y <= 0.05) {
			aloft = false;
			offGround = 0;
			rush = 0;
		}
		return true;
	}

	@Override
	protected void tickRidden(Player rider, Vec3 input) {
		super.tickRidden(rider, input);
		turnTo(rider.getYRot());
		setXRot(rider.getXRot() * 0.5f);
		yRotO = getYRot();
		// The head is there first.
		setYHeadRot(getYRot() + Math.clamp(Mth.wrapDegrees(rider.getYRot() - getYRot()), -55, 55));
	}

	@Override
	protected Vec3 getRiddenInput(Player rider, Vec3 input) {
		return new Vec3(rider.xxa * 0.5f, 0, rider.zza <= 0 ? rider.zza * 0.3f : rider.zza);
	}

	@Override
	protected float getRiddenSpeed(Player rider) {
		return (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.65f;
	}

	/** Its owner steers it, no matter who got on first. A friend who stays on alone is only carried down. */
	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		if (!isSaddled()) {
			return null;
		}
		if (getOwnerReference() == null) {
			return getFirstPassenger() instanceof Player player ? player : null;
		}
		for (Entity passenger : getPassengers()) {
			if (passenger instanceof Player player && isOwnedBy(player)) {
				return player;
			}
		}
		return null;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return isGrown() && !isWild() && Cage.riders(this) < 2;
	}

	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
		aloft = entityData.get(FLYING);
		rush = 0;
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		if (!level().isClientSide() && isFlying() && isAlive()) {
			catchRider(passenger);
		} else if (passenger instanceof ServerPlayer player && isAlive() && isOwnedBy(player) && !player.hasDisconnected()) {
			player.sendSystemMessage(Component.translatable("livingseasons.dragon.how_to_stay", Component.keybind("key.sneak"), Component.keybind("key.use"), getDisplayName()), true);
		}
	}

	/** Whether a line from an eye touches the dragon as you see it, with its neck, legs and tail, and where. The box that the game knows is only around its middle. */
	public @Nullable Vec3 touched(Vec3 from, Vec3 way, double reach) {
		Vec3 nose = Vec3.directionFromRotation(0, yBodyRot);
		Vec3 side = new Vec3(nose.z, 0, -nose.x);
		float s = size() * getScale();
		int rests = resting();
		double tall = build().middle() / 1.7, wide = build().wide();
		double high = tall * (isFlying() ? 1.75 * s : (rests >= LYING ? 0.9 : 1.5) * s);
		Vec3 middle = position().add(0, high, 0), head = mouth();
		if (rests >= LYING || isInSittingPose()) {
			head = head.subtract(0, 0.7 * s, 0);
		}
		Vec3 shoulders = middle.add(nose.scale(1.1 * s));
		Vec3 rump = middle.subtract(nose.scale(0.9 * s));
		Vec3 tail = rump.subtract(nose.scale(tailLength() * s)).subtract(0, isFlying() ? 0 : 0.8 * high, 0);
		for (double far = 0; far <= reach; far += 0.1) {
			Vec3 at = from.add(way.scale(far));
			if (near(at, shoulders, rump, 0.85 * s * wide) || near(at, shoulders, head, 0.45 * s) || near(at, head, head.subtract(nose.scale(0.7 * s)), 0.55 * s) || near(at, rump, tail, 0.35 * s)) {
				return at;
			}
			for (int leg = 0; leg < build().legs() && !isFlying(); leg++) {
				Vec3 hip = middle.add(nose.scale(build().ahead(leg) * s / 16)).add(side.scale((leg % 2 == 0 ? build().aside() : -build().aside()) * s / 16));
				if (near(at, hip, new Vec3(hip.x, getY(), hip.z), 0.3 * s)) {
					return at;
				}
			}
		}
		return null;
	}

	protected double tailLength() {
		return build().tailBones() * build().tailBone() / 20;
	}

	/** How far away you can be to touch it. Up to a large one you hardly get closer. */
	public double touchReach() {
		return 4 + 3.5 * size();
	}

	private static boolean near(Vec3 at, Vec3 a, Vec3 b, double r) {
		Vec3 line = b.subtract(a);
		double t = Math.clamp(at.subtract(a).dot(line) / Math.max(1e-6, line.lengthSqr()), 0, 1);
		return at.distanceToSqr(a.add(line.scale(t))) < r * r;
	}

	/** Where a line from an eye meets the bags of its saddle, or null. */
	public @Nullable Vec3 touchedBags(Vec3 from, Vec3 way, double reach) {
		float s = size() * getScale();
		double up = 0.85 * s, back = -0.6 * s;
		double tilt = pitch * Mth.DEG_TO_RAD + (1 - air) * (slope + haunch * 0.55);
		Vec3 bags = position().add(0, build().middle() * s + up * Math.cos(tilt) + back * Math.sin(tilt) - (1 - air) * (build().crouch() + sink + haunch * build().sits() + lie * build().lies()) * s / 16, 0)
			.add(Vec3.directionFromRotation(0, yBodyRot).scale(back * Math.cos(tilt) - up * Math.sin(tilt)));
		Vec3 at = from.add(way.scale(Math.clamp(bags.subtract(from).dot(way), 0, reach)));
		return at.distanceTo(bags) < 0.62 * s ? at : null;
	}

	/** Whether it wears a saddle that was made for dragons, with bags and a second seat. */
	public boolean hasDragonSaddle() {
		return DragonSaddle.look(getItemBySlot(EquipmentSlot.SADDLE)) != null;
	}

	/** Its bags are for its owner only. */
	public boolean opensBags(Player player) {
		return hasDragonSaddle() && isOwnedBy(player);
	}

	/** The inventory key, while you sit on it. */
	@Override
	public void openCustomInventoryScreen(Player player) {
		if (player instanceof ServerPlayer owner) {
			DragonSaddle.open(this, owner);
		}
	}

	/** Nobody else takes a saddle with bags off. */
	@Override
	protected boolean canShearEquipment(Player player) {
		return super.canShearEquipment(player) && (!hasDragonSaddle() || isOwnedBy(player));
	}

	/** In the air, sneaking flies down and does not get you off. */
	public boolean holdsRider(Player rider) {
		return isFlying() && getControllingPassenger() == rider && isAlive() && !isInWater();
	}

	/** How high over the middle of its body riders sit, for a size of 1. */
	protected double seat() {
		return hasDragonSaddle() ? DragonSaddle.SEAT - Build.HATCHED.seatUp() + build().seatUp() : build().seatUp();
	}

	@Override
	public Vec3 getPassengerRidingPosition(Entity passenger) {
		float s = size() * getScale();
		LivingEntity pilot = getControllingPassenger();
		boolean second = pilot == null ? getPassengers().indexOf(passenger) > 0 : passenger != pilot;
		boolean high = second && hasDragonSaddle();
		double up = (seat() + (high ? DragonSaddle.SECOND_UP : 0)) * s;
		double back = (build().seatBack() - Build.HATCHED.seatBack() + (hasDragonSaddle() ? second ? DragonSaddle.SECOND : DragonSaddle.FRONT : second ? -0.95 : 0.05)) * s;
		double tilt = pitch * Mth.DEG_TO_RAD + (1 - air) * (slope + build().stance());
		return position().add(0, build().middle() * s + up * Math.cos(tilt) + back * Math.sin(tilt) - bob() - (1 - air) * (build().crouch() + sink) * s / 16, 0)
			.add(Vec3.directionFromRotation(0, yBodyRot).scale(back * Math.cos(tilt) - up * Math.sin(tilt)));
	}

	@Override
	public boolean isFlyingVehicle() {
		return true;
	}

	@Override
	protected boolean canFlyToOwner() {
		return true;
	}

	@Override
	protected void checkFallDamage(boolean onGround, BlockState state, BlockPos pos) {
	}

	@Override
	public boolean causeFallDamage(double distance, float factor, DamageSource source) {
		return false;
	}

	@Override
	public boolean onClimbable() {
		return false;
	}

	// --- What you see and hear ---

	protected void look() {
		airO = air;
		wingO = wing;
		beatO = beat;
		pitchO = pitch;
		rollO = roll;
		jawO = jaw;
		haunchO = haunch;
		lieO = lie;
		dozeO = doze;
		carryO = carry;
		lidsO = lids;
		boolean flying = isFlying();
		double dx = getX() - xo;
		double dy = getY() - yo;
		double dz = getZ() - zo;
		double along = Math.sqrt(dx * dx + dz * dz);
		air = Mth.approach(air, flying ? 1 : 0, flying ? 0.14f : 0.1f);
		// It beats hard to climb, to hover and to get going, and glides otherwise.
		float want = !flying ? 1 : (float) Math.clamp(1 - along * 1.5 + dy * 3.5, 0.06, 1);
		if (flying && want < 0.55f && dy > -0.12 && Mth.sin((tickCount + getId() * 37) * 0.042f) > 0.45f) {
			// Now and then a few strokes between long glides.
			want = 0.55f;
		}
		beat += (want - beat) * 0.12f;
		// A grown one takes a little over a second for a full stroke, a small one flutters.
		float turns = Mth.lerp(air, 0, (0.034f + 0.011f * beat) / Mth.sqrt(Math.max(0.2f, size())));
		wing += turns;
		if (flying && Mth.floor(wing - 0.36f) != Mth.floor(wingO - 0.36f) && beat > 0.2f && !isSilent()) {
			level().playLocalSound(getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_FLAP, getSoundSource(), flapLoudness() * (0.4f + 1.6f * beat * size()), 1.5f - 0.6f * Math.min(size(), 1), false);
		}
		// At low speed it sinks and rises with its body level, and does not stand on its head.
		float lean = flying && along + Math.abs(dy) > 0.05 ? (float) (Mth.atan2(dy, Math.max(along, 0.5)) * Mth.RAD_TO_DEG) : 0;
		pitch += (Math.clamp(lean, -45, 35) - pitch) * 0.15f;
		float bank = flying ? Math.clamp(Mth.wrapDegrees(getYRot() - lastYaw) * 5, -32, 32) : 0;
		lastYaw = getYRot();
		roll += (bank - roll) * 0.12f;
		if (snap > 0) {
			snap--;
		}
		jaw = Mth.approach(jaw, isBreathing() ? 1 : snap > 0 && snap % 4 > 1 ? 0.7f : 0, 0.25f);
		int rests = resting();
		haunch = Mth.approach(haunch, rests == SITTING ? 1 : 0, 0.06f);
		lie = Mth.approach(lie, rests >= LYING ? 1 : 0, 0.05f);
		doze = Mth.approach(doze, rests == ASLEEP ? 1 : 0, rests == ASLEEP ? 0.02f : 0.05f);
		carry = Mth.approach(carry, getControllingPassenger() != null ? 1 : 0, 0.06f);
		if (--blink < -3) {
			blink = 50 + random.nextInt(110);
		}
		lids = Mth.approach(lids, rests == ASLEEP || blink < 0 || gesture == Gesture.YAWN && gestureAt > 0.25f && gestureAt < 0.7f ? 1 : 0, 0.4f);
		walk(dx, dz, flying);
		stand(flying);
		gaze();
		feel(flying);
		play(flying);
		drawBreath();
		if (isYoung() && random.nextInt(flying && along > 0.5 ? 1 : 12) == 0) {
			sparkle(flying && along > 0.5);
		}
	}

	private float lastYaw;

	/** How loud its wings are: 0 for one that nobody hears. */
	protected float flapLoudness() {
		return 1;
	}

	// Small things that it does for no reason. Every game thinks of its own.
	/** What it does right now, see {@link Gesture}, and how far it is with it: 0 to 1. */
	public int gesture;
	public float gestureAt, gestureAtO;
	/** To which side it does it: 1 or -1. */
	public float gestureSide = 1;
	private int pause = 100;

	void begin(int what) {
		gesture = what;
		gestureAt = gestureAtO = 0;
		gestureSide = random.nextBoolean() ? 1 : -1;
		if (!isSilent()) {
			float high = getVoicePitch();
			switch (what) {
				case Gesture.YAWN -> level().playLocalSound(getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_GROWL, getSoundSource(), 0.15f * getSoundVolume(), high * 0.8f, false);
				case Gesture.GREET -> level().playLocalSound(getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_AMBIENT, getSoundSource(), 0.5f * getSoundVolume(), Math.min(2, high * 1.3f), false);
				case Gesture.SHAKE, Gesture.SHUFFLE -> level().playLocalSound(getX(), getY(), getZ(), SoundEvents.PHANTOM_FLAP, getSoundSource(), 0.4f * getSoundVolume(), 0.9f, false);
				default -> {
				}
			}
		}
	}

	private void play(boolean flying) {
		gestureAtO = gestureAt;
		if (gesture != Gesture.NONE) {
			gestureAt += 1f / Gesture.ticks(gesture);
			if (gestureAt >= 1 || flying || isBreathing()) {
				gesture = Gesture.NONE;
				gestureAt = gestureAtO = 0;
				pause = 70 + random.nextInt(170);
			}
		} else if (--pause <= 0) {
			int what = Gesture.random(random);
			if (Gesture.fits(what, this)) {
				begin(what);
			} else {
				pause = 20;
			}
		}
	}

	/** Feels for the ground under every foot, and lays the body along it. */
	private void stand(boolean flying) {
		slopeO = slope;
		leanO = lean;
		sinkO = sink;
		System.arraycopy(stand, 0, standO, 0, 4);
		float wantSlope = 0, wantLean = 0, wantSink = 0;
		float[] high = new float[4], foot = new float[4];
		Build b = build();
		if (!flying && !isPassenger() && !isInWater() && b.legs() > 0) {
			float s = Math.max(0.1f, size() * getScale());
			Vec3 nose = Vec3.directionFromRotation(0, yBodyRot);
			for (int leg = 0; leg < 4; leg++) {
				double ahead = (b.ahead(leg) + haunch * (leg < 2 ? 7 : -2) + lie * (leg < 2 ? 5 : 7) - footBack(leg)) * s / 16;
				double aside = (leg % 2 == 0 ? b.aside() : -b.aside()) * s / 16;
				double x = getX() + nose.x * ahead + nose.z * aside, z = getZ() + nose.z * ahead - nose.x * aside;
				high[leg] = Math.clamp((float) under(x, z, s) * 16 / s, -20, 14);
				foot[leg] = high[leg];
				// When its toes would be inside of the next step, the whole foot stands on it. The body lies as before.
				for (int i = 0; i < 4; i++) {
					double on = (i < 2 ? 0.42 : 0) * s, side = (i % 2 == 0 ? 0.2 : -0.2) * s;
					float toes = column(x + nose.x * on + nose.z * side, z + nose.z * on - nose.x * side, s);
					if (toes <= Math.max(14, 16.1f / s)) {
						foot[leg] = Math.max(foot[leg], toes);
					}
				}
			}
			float hind = (high[0] + high[1]) / 2, front = (high[2] + high[3]) / 2;
			if (b.legs() == 2) {
				// It balances on two feet, its body as level as ever.
				front = hind;
				high[2] = high[0];
				high[3] = high[1];
			}
			float left = (high[0] + high[2]) / 2, right = (high[1] + high[3]) / 2;
			wantSlope = Math.clamp((float) Mth.atan2(front - hind, b.front() + b.hind()), -0.55f, 0.55f);
			wantLean = Math.clamp((float) Mth.atan2(left - right, 2 * b.aside()) * 0.6f, -0.25f, 0.25f);
			// The height of the body, and then lower still until the foot that stands deepest reaches the ground.
			float middle = hind + (front - hind) * b.hind() / (b.front() + b.hind()), deepest = 0;
			for (int leg = 0; leg < 4; leg++) {
				deepest = Math.min(deepest, high[leg] - middle - b.ahead(leg) * Mth.sin(wantSlope) - (leg % 2 == 0 ? b.aside() : -b.aside()) * Mth.sin(wantLean));
			}
			wantSink = -middle + Math.max(0, -deepest - 2.5f);
			// Its belly stays above what is between its feet, even if a foot hangs in the air for it.
			for (int i = 0; i < 10; i++) {
				float ahead = -11 + i / 2 * 10.5f;
				double along = ahead * s / 16, aside = (i % 2 == 0 ? 6 : -6) * s / 16;
				float bump = column(getX() + nose.x * along + nose.z * aside, getZ() + nose.z * along - nose.x * aside, s);
				if (bump < (i < 8 ? 20 : 16)) {
					// The last two are under the neck, which is higher.
					wantSink = Math.min(wantSink, b.belly() + (i < 8 ? 0 : 9) - b.lies() * lie - b.sits() * haunch - bump + ahead * Mth.sin(wantSlope));
				}
			}
		}
		// A large one is slower to lean, or the end of its long neck would jerk.
		float quick = 0.22f / (0.6f + 0.4f * Math.max(1, size()));
		slope += (wantSlope - slope) * quick;
		lean += (wantLean - lean) * quick;
		sink += (wantSink - sink) * (wantSink < sink ? 0.5f : 0.25f);
		for (int leg = 0; leg < 4; leg++) {
			stand[leg] += (foot[leg] - stand[leg]) * 0.4f;
		}
	}

	/** From one place where it feels for the ground under its neck or its tail to the next. */
	public static final float FEEL_STEP = 10;

	/** How long its neck is, and how many bones its tail has. See tools/dragon. */
	protected float neckLength() {
		return build().neckLength();
	}

	protected int tailBones() {
		return build().tailBones();
	}

	/** Its head follows its eyes, and the larger it is the calmer. */
	private void gaze() {
		gazeYawO = gazeYaw;
		gazePitchO = gazePitch;
		float yaw = Math.clamp(Mth.wrapDegrees(getYHeadRot() - yBodyRot), -75, 75) * (isVehicle() ? 1 : 1 - 0.5f * gait);
		// When the body turns under it, the head stays where it is until it has caught up.
		float under = Mth.wrapDegrees(yBodyRot - yBodyRotO);
		float nod = Math.clamp(getXRot(), -60, 60);
		if (tickCount < 3) {
			gazeYaw = gazeYawO = yaw;
			gazePitch = gazePitchO = nod;
			return;
		}
		float most = agility() * (isBreathing() || getControllingPassenger() != null ? 1.2f : isAggressive() ? 1 : 0.55f);
		gazeSpin = ease(gazeSpin, yaw - gazeYaw, most);
		gazeNod = ease(gazeNod, nod - gazePitch, most);
		gazeYaw = Math.clamp(gazeYaw + gazeSpin - under, -80, 80);
		gazePitch += gazeNod;
	}

	/** Feels for the ground under its neck and its tail, so that the model can keep them above it. */
	private void feel(boolean flying) {
		System.arraycopy(before, 0, beforeO, 0, before.length);
		System.arraycopy(behind, 0, behindO, 0, behind.length);
		float s = Math.max(0.1f, size() * getScale());
		boolean stands = !flying && !isPassenger();
		float sit = Mth.smoothstep(lie), sleep = Mth.smoothstep(doze), up = Mth.smoothstep(haunch);
		feel(before, stands, s, yBodyRot, build().neckFrom(), neckLength(), gazeYaw * 0.65f * (1 - sleep) + sleep * 1.6f * Mth.RAD_TO_DEG);
		feel(behind, stands, s, yBodyRot + 180, build().tailFrom(), tailBones() * build().tailBone(), tailBones() * (sit * 0.3f * (1 + 0.35f * sleep) + up * 0.24f) * Mth.RAD_TO_DEG);
	}

	/** Goes along a neck or a tail that bends by so many degrees on its whole length. */
	private void feel(float[] ground, boolean stands, float s, float yaw, float from, float length, float bend) {
		Vec3 way = Vec3.directionFromRotation(0, yaw);
		double x = getX() + way.x * from * s / 16, z = getZ() + way.z * from * s / 16;
		double step = FEEL_STEP * s / 16;
		float last = 0;
		for (int i = 0; i < ground.length; i++) {
			float want = 0;
			if (stands) {
				way = Vec3.directionFromRotation(0, yaw + bend * Math.min(1, i * FEEL_STEP / length));
				// The head is wider than the neck.
				double side = (i * FEEL_STEP > length - 12 ? 0.55 : 0.42) * s;
				float high = Math.max(Math.max(column(x - way.x * step / 2, z - way.z * step / 2, s), column(x + way.x * step / 2, z + way.z * step / 2, s)),
					Math.max(column(x + way.z * side, z - way.x * side, s), column(x - way.z * side, z + way.x * side, s)));
				// A wall is nothing that it could lay its neck on.
				want = high == Float.NEGATIVE_INFINITY ? last : high;
				last = want;
				x += way.x * step;
				z += way.z * step;
			}
			ground[i] = tickCount < 3 ? want : ground[i] + (want - ground[i]) * (want > ground[i] ? 0.55f : 0.3f);
		}
	}

	/** The highest ground in a column of blocks around its height, in pixels of the model over its feet. Minus infinity for a wall. Leaves don't count. */
	private float column(double x, double z, float s) {
		BlockPos.MutableBlockPos at = BlockPos.containing(x, getY() + 2.2 * s, z).mutable();
		int bottom = Mth.floor(getY() - 2.2 * s);
		for (boolean first = true; at.getY() >= bottom; first = false) {
			BlockState state = level().getBlockState(at);
			if (!state.isAir() && !state.is(net.minecraft.tags.BlockTags.LEAVES)) {
				var shape = state.getCollisionShape(level(), at);
				if (!shape.isEmpty()) {
					return first ? Float.NEGATIVE_INFINITY : (float) (at.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) - getY()) * 16 / s;
				}
			}
			at.move(0, -1, 0);
		}
		return -2.2f * 16;
	}

	/** The height of the ground at a place, over its own. Where there is none, a little below it: the foot hangs down. */
	private double under(double x, double z, float s) {
		Vec3 top = new Vec3(x, getY() + 0.85 * s, z);
		var hit = level().clip(new ClipContext(top, new Vec3(x, getY() - 1.3 * s, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (hit.getType() == HitResult.Type.MISS) {
			return -0.4 * s;
		}
		// Next to a wall the foot stays down.
		return hit.isInside() ? 0 : hit.getLocation().y - getY();
	}

	/** How far behind the middle of its step a foot is, in pixels of the model. */
	private float footBack(int leg) {
		float on = Mth.positiveModulo(stride + legPhase(leg, haste), 1), footing = footing(haste);
		float reach = strideLength(haste) * build().stride() * footing / 2 * ahead * gait * (1 - lie) * (1 - haunch);
		return on < footing ? Mth.lerp(on / footing, -reach, reach) : Mth.lerp(Mth.smoothstep((on - footing) / (1 - footing)), reach, -reach);
	}

	/** Steps so far: a whole number each time all four feet have been set down once. */
	public float stride, strideO;
	/** 0 when it stands, 1 when it walks. */
	public float gait, gaitO;
	/** 0 at a walk, 1 at a run. */
	public float haste, hasteO;
	/** How much of its steps goes ahead: 1 when it walks, 0 when it turns on the spot, below 0 when it goes back. */
	public float ahead, aheadO;
	private float lastBody;

	/** The steps follow the ground that it covers, so that a foot stays where it was set down. */
	private void walk(double dx, double dz, boolean flying) {
		strideO = stride;
		gaitO = gait;
		hasteO = haste;
		aheadO = ahead;
		float s = Math.max(0.1f, size() * getScale());
		Vec3 nose = Vec3.directionFromRotation(0, yBodyRot);
		float on = flying ? 0 : (float) (dx * nose.x + dz * nose.z) / s;
		float turn = flying ? 0 : Math.abs(Mth.wrapDegrees(yBodyRot - lastBody)) * Mth.DEG_TO_RAD * 0.8f;
		lastBody = yBodyRot;
		float way = Math.abs(on) + turn;
		boolean moves = way > 0.004f;
		gait += ((moves ? 1 : 0) - gait) * 0.18f;
		haste += (Math.clamp((Math.abs(on) - 0.13f) * 5, 0, 1) - haste) * 0.12f;
		if (moves) {
			ahead += (on / way - ahead) * 0.3f;
		}
		// Standing still it only finishes the step.
		stride += moves ? way * 16 / (strideLength(haste) * build().stride()) : gait > 0.05f ? 0.02f : 0;
		if (gait < 0.3f || flying) {
			return;
		}
		for (int leg = 0; leg < build().legs(); leg++) {
			if (Mth.floor(stride + legPhase(leg, haste)) != Mth.floor(strideO + legPhase(leg, hasteO)) && onGround()) {
				setDown(leg, s);
			}
		}
	}

	/** The way from one print of a foot to its next, in pixels of the model. */
	public static float strideLength(float haste) {
		return Mth.lerp(haste, 36, 66);
	}

	/** The part of a step for which a foot stays on the ground. */
	public static float footing(float haste) {
		return Mth.lerp(haste, 0.68f, 0.42f);
	}

	/** Legs 0 and 1 are the left and the right hind leg, 2 and 3 the front ones. Walking it sets down one after the other, running two at a time. */
	public static float legPhase(int leg, float haste) {
		return leg % 2 * 0.5f + (leg < 2 ? 0 : 0.75f - 0.25f * haste);
	}

	/** A foot comes down: a thud, and some dust from under a large one. */
	private void setDown(int leg, float s) {
		Vec3 nose = Vec3.directionFromRotation(0, yBodyRot);
		Vec3 at = position().add(nose.scale((build().ahead(leg) + 4) / 16 * s)).add(new Vec3(nose.z, 0, -nose.x).scale((leg % 2 == 0 ? 1 : -1) * build().aside() / 16 * s));
		BlockState ground = level().getBlockState(BlockPos.containing(at.x, at.y - 0.2, at.z));
		if (ground.isAir()) {
			return;
		}
		if (!isSilent()) {
			ground.getSounds(level()).stepSound().ifPresent(step ->
				level().playLocalSound(at.x, at.y, at.z, step.value(), getSoundSource(), 0.12f + 0.25f * s, 0.75f - 0.2f * Math.min(s, 1.5f), false));
			if (isYoung() && leg >= 2) {
				level().playLocalSound(at.x, at.y, at.z, SoundEvents.RAVAGER_STEP, getSoundSource(), 0.3f * s, 0.75f - 0.15f * s + 0.1f * random.nextFloat(), false);
			}
		}
		if (isYoung()) {
			for (int i = 0; i < 3 + 5 * s; i++) {
				level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x + random.nextGaussian() * 0.22 * s, at.y + 0.05, at.z + random.nextGaussian() * 0.22 * s,
					random.nextGaussian() * 0.1, 0.08, random.nextGaussian() * 0.1);
			}
		}
	}

	/** The steps are heard where the feet come down, see above. */
	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	/** Where the wings are in their beat, in radians: at a quarter they are up, at three quarters down. The way down is the quick one. */
	public static float swing(float wing) {
		float t = wing * Mth.TWO_PI;
		return t - 0.45f * Mth.sin(t);
	}

	/** How hard the wings press on the air: 1 in the middle of the way down, below 0 on the way up. */
	private double stroke() {
		return -Mth.cos(swing(wing));
	}

	/** How far the body hangs below its middle height, in blocks. The wings lift it with every stroke. */
	double bob() {
		return air * dip(swing(wing)) * beat * size() / 16;
	}

	/** The same in pixels of the model. */
	public static float dip(float swing) {
		return Mth.sin(swing + 0.6f) * 5;
	}

	/** Where its breath goes on this screen. */
	Vec3 shownAim() {
		return gunner() instanceof Player rider && rider.isLocalPlayer() ? rider.getLookAngle() : new Vec3(entityData.get(AIM));
	}

	/** Draws its breath: a stream of fire that starts white and narrow and ends wide and dark, with sparks and smoke. */
	protected void drawBreath() {
		if (!isBreathing()) {
			blowing = 0;
			return;
		}
		if (++blowing < 5) {
			return;
		}
		Fire kind = fire();
		RandomSource random = this.random;
		Vec3 aim = shownAim();
		Vec3 mouth = shownMouth();
		// Particles lose speed, the dragon does not. With this much more they stay ahead of it in full flight.
		Vec3 along = new Vec3(getX() - xo, getY() - yo, getZ() - zo).scale(1.7);
		float s = Math.max(0.3f, size());
		// Particles lose speed on their way. This much makes the stream end where the breath does.
		double fast = reach() * 0.1;
		ColorParticleOption spark = ColorParticleOption.create(Dragons.SPARK, 0xff000000 | kind.hot);
		ColorParticleOption smoke = ColorParticleOption.create(Dragons.SMOKE, 0xff000000 | kind.smoke);
		// A dark, ragged edge around the flame, and a bright, narrow jet in the middle.
		blow(kind.deep, 6, 0.08, fast * 0.9, mouth, aim, along);
		blow(kind.color, 18, 0.055, fast, mouth, aim, along);
		blow(kind.hot, 14, 0.032, fast * 1.05, mouth, aim, along);
		for (int i = 0; i < 5; i++) {
			Vec3 way = aim.add(random.nextGaussian() * 0.13, random.nextGaussian() * 0.13, random.nextGaussian() * 0.13).scale(fast * (0.7 + 0.6 * random.nextDouble()));
			level().addParticle(spark, mouth.x, mouth.y, mouth.z, way.x + along.x, way.y + along.y, way.z + along.z);
		}
		// At speed most of the smoke would only blow into the rider's face.
		int smokes = along.lengthSqr() < 0.3 ? 3 : random.nextInt(2);
		for (int i = 0; i < smokes; i++) {
			double far = reach() * (0.5 + 0.55 * random.nextDouble());
			Vec3 at = mouth.add(aim.scale(far)).add(random.nextGaussian() * far * 0.07, random.nextGaussian() * far * 0.07, random.nextGaussian() * far * 0.07);
			level().addParticle(smoke, at.x, at.y, at.z, aim.x * 0.08 + along.x * 0.5, 0.05, aim.z * 0.08 + along.z * 0.5);
			level().addParticle(kind.dust, at.x, at.y, at.z, aim.x * 0.15 + along.x * 0.5, 0.02, aim.z * 0.15 + along.z * 0.5);
		}
		if (blowing % 5 == 0 && !isSilent()) {
			level().playLocalSound(getX(), getY(), getZ(), kind.roar, getSoundSource(), 0.7f + s, 0.55f + 0.15f * random.nextFloat() + 0.3f / (1 + s), false);
		}
	}

	void blow(int color, int count, double spread, double fast, Vec3 mouth, Vec3 aim, Vec3 along) {
		ColorParticleOption fire = ColorParticleOption.create(Dragons.FIRE, 0xff000000 | color);
		for (int i = 0; i < count; i++) {
			Vec3 way = aim.add(random.nextGaussian() * spread, random.nextGaussian() * spread, random.nextGaussian() * spread).scale(fast * (0.85 + 0.3 * random.nextDouble()));
			// Spread over the way of this tick, so that the stream has no gaps.
			Vec3 at = mouth.add(way.scale(random.nextDouble()));
			level().addParticle(fire, at.x, at.y, at.z, way.x + along.x, way.y + along.y, way.z + along.z);
		}
	}

	int blowing;

	/** How its breath looks and sounds: the colors from the middle to the edge, its smoke, and what flies along in it. */
	public record Fire(int hot, int color, int deep, int smoke, net.minecraft.core.particles.ParticleOptions dust, SoundEvent roar) {
	}

	protected Fire fire() {
		DragonKind kind = kind();
		return new Fire(kind.hot, kind.color, kind.deep, kind.smoke, kind.breath(), kind.roar);
	}

	/** The color of its glow. */
	public int glow() {
		return kind().color;
	}

	/** Sparks in the color of its glow: a few when it rests, and a trail from the wing tips at speed. */
	protected void sparkle(boolean fast) {
		float s = size();
		DustParticleOptions dust = new DustParticleOptions(glow(), fast ? 1.1f : 0.7f);
		if (!fast) {
			level().addParticle(dust, getRandomX(1.1), getRandomY(), getRandomZ(1.1), 0, 0.02, 0);
			return;
		}
		Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90).scale(4.6 * s);
		double lift = Math.sin(swing(wing) - 0.5) * 2 * beat * s;
		level().addParticle(dust, getX() + side.x, getY() + 2.1 * s + lift, getZ() + side.z, 0, 0, 0);
		level().addParticle(dust, getX() - side.x, getY() + 2.1 * s + lift, getZ() - side.z, 0, 0, 0);
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return SoundEvents.ENDER_DRAGON_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENDER_DRAGON_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENDER_DRAGON_DEATH;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 400;
	}

	@Override
	protected float getSoundVolume() {
		return 0.25f + 0.5f * Math.min(size(), 1);
	}

	@Override
	public float getVoicePitch() {
		return 1.9f - 0.9f * Math.min(size(), 1.1f) + (random.nextFloat() - 0.5f) * 0.15f;
	}

	@Override
	public SoundSource getSoundSource() {
		return isWild() ? SoundSource.HOSTILE : SoundSource.NEUTRAL;
	}

	/** A new dragon at this place, not yet in the world. */
	static @Nullable Dragon make(EntityType<? extends Dragon> type, ServerLevel level, Vec3 pos, float yaw) {
		Dragon dragon = type.create(level, EntitySpawnReason.EVENT);
		if (dragon != null) {
			dragon.snapTo(pos.x, pos.y, pos.z, yaw, 0);
			dragon.setYHeadRot(yaw);
			dragon.setYBodyRot(yaw);
		}
		return dragon;
	}
}
