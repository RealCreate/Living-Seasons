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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootTable;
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
public class Dragon extends TamableAnimal {
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> GROWTH = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> BREATHING = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.BOOLEAN);
	/** Where its breath goes, for the eyes of everyone but the rider, whose own game knows it better. */
	private static final EntityDataAccessor<Vector3fc> AIM = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.VECTOR3);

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

	/** Where a goal wants it to fly this tick. */
	@Nullable Vec3 course;
	double pace;
	int courseAge;

	// The rider's own game: whether it is in the air, and the speed won by diving.
	boolean aloft;
	double rush;
	private int offGround;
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
	public float sit;
	public float sitO;

	public Dragon(EntityType<? extends Dragon> type, Level level) {
		super(type, level);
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
		goalSelector.addGoal(1, new SitWhenOrderedToGoal(this));
		goalSelector.addGoal(2, new DragonGoals.Fight(this));
		goalSelector.addGoal(3, new DragonGoals.FlyToOwner(this));
		goalSelector.addGoal(4, new FollowOwnerGoal(this, 1.15, 9, 4));
		goalSelector.addGoal(4, new DragonGoals.CircleHome(this));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.68));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
		targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
		targetSelector.addGoal(3, new HurtByTargetGoal(this));
		targetSelector.addGoal(4, new DragonGoals.GuardHome(this));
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

	/** At which growth it is as large as it gets. */
	protected float most() {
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
		return new DragonSoul(kind(), growth, Arrays.stream(tastes).boxed().toList(), Optional.ofNullable(getCustomName()), owner.getUUID(), name, !getItemBySlot(EquipmentSlot.SADDLE).isEmpty(), "");
	}

	protected void take(DragonSoul soul) {
		setKind(soul.kind());
		setGrowth(soul.growth());
		readTastes(soul.tastes());
		setCustomName(soul.name().orElse(null));
		if (soul.saddled()) {
			setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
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
				setOrderedToSit(!isOrderedToSit());
				navigation.stop();
				setTarget(null);
				jumping = false;
			}
			return InteractionResult.SUCCESS;
		}
		if (!isSaddled()) {
			return say(player, "no_saddle");
		}
		if (!mine && !isVehicle()) {
			return say(player, "not_yours");
		}
		if (!level().isClientSide() && player.startRiding(this)) {
			setOrderedToSit(false);
			setInSittingPose(false);
			hint = 12;
		}
		return InteractionResult.SUCCESS;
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
	protected void molt(ServerLevel level) {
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

	private InteractionResult eat(ServerPlayer player, InteractionHand hand, ItemStack stack) {
		DragonKind taste = taste(stack);
		boolean morsel = stack.getItem() instanceof MorselItem;
		boolean hurt = getHealth() < getMaxHealth();
		boolean hungry = full <= 0 && growth < ANCIENT;
		// A morsel is a treat, there is always room for it.
		if (!hurt && !hungry && !(morsel && (growth < GROWN || taste != kind()))) {
			return say(player, growth < ANCIENT ? "full" : "content");
		}
		usePlayerItem(player, hand, stack);
		heal(6 + getMaxHealth() * 0.05f);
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

	void jawSnap() {
		level().broadcastEntityEvent(this, SNAP);
	}

	private static final byte SNAP = 90;
	private int snap;

	@Override
	public void handleEntityEvent(byte id) {
		if (id == SNAP) {
			snap = 8;
		} else {
			super.handleEntityEvent(id);
		}
	}

	/** A growing dragon becomes what it ate most. A grown one keeps its kind until it had enough morsels of another. */
	private void savor(ServerPlayer player, DragonKind taste, boolean morsel) {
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
				player.sendSystemMessage(Component.translatable("livingseasons.dragon.turning", getDisplayName(), taste.title(), had, TURNING), true);
			}
		}
	}

	private void turn(ServerPlayer player, DragonKind to) {
		if (to == kind()) {
			return;
		}
		setKind(to);
		((ServerLevel) level()).sendParticles(new DustParticleOptions(to.color, 2f), getX(), getY(0.5), getZ(), 60, getBbWidth() * 0.6, getBbHeight() * 0.5, getBbWidth() * 0.6, 0);
		playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2, 0.8f);
		player.sendSystemMessage(Component.translatable("livingseasons.dragon.turned", getDisplayName(), to.title()), true);
	}

	/** Grows, and tells the owner when it can do something new. */
	protected void growBy(float by) {
		float before = growth;
		setGrowth(growth + by);
		String news = before < YOUNG && growth >= YOUNG ? "young" : before < GROWN && growth >= GROWN ? "grown" : before < ANCIENT && growth >= ANCIENT ? "ancient" : null;
		if (news != null) {
			news(news, before < GROWN);
		}
	}

	/** Called when it can do something new: at "young", "grown" and "ancient". */
	protected void news(String news, boolean first) {
		if (growth >= GROWN && first) {
			Arrays.fill(tastes, 0);
			DragonSpoils.molt(this);
		}
		playSound(SoundEvents.ENDER_DRAGON_GROWL, 1, 1.5f - 0.5f * Math.min(size(), 1));
		if (getOwner() instanceof ServerPlayer owner) {
			owner.sendSystemMessage(Component.translatable("livingseasons.dragon." + news, getDisplayName()).withStyle(ChatFormatting.GOLD));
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
				player.sendSystemMessage(Component.translatable("livingseasons.dragon.controls", Component.keybind("key.jump"), Component.keybind("key.sneak"), Component.keybind("key.livingseasons.dragon_breath")), true);
			}
		}
		if (isFlying() && isGrown()) {
			Dragons.shed(level, this);
		}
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
		playSound(SoundEvents.ENDER_DRAGON_SHOOT, 1.5f, 1.4f - 0.4f * Math.min(size(), 1));
		return true;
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
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
		float s = size();
		if (!isFlying()) {
			return position().add(ahead.scale(3.2 * s)).add(0, 2.65 * s, 0);
		}
		double tilt = pitch * Mth.DEG_TO_RAD;
		return position().add(ahead.scale(3.7 * s * Math.cos(tilt))).add(0, (1.75 + 3.7 * Math.sin(tilt)) * s - bob(), 0);
	}

	Vec3 aim() {
		if (getControllingPassenger() instanceof LivingEntity rider) {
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
		float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.4f;
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach + 2), this::mayBurn)) {
			Vec3 to = target.getBoundingBox().getCenter().subtract(mouth);
			double far = to.dot(aim);
			if (far > -1 && far < reach && to.subtract(aim.scale(far)).length() < 1 + far * spread() + target.getBbWidth() / 2 && hasLineOfSight(target)) {
				LivingEntity rider = getControllingPassenger();
				if (target.hurtServer(level, rider instanceof Player player ? damageSources().mobProjectile(this, player) : damageSources().mobAttack(this), damage)) {
					touch(level, target);
				}
			}
		}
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

	protected void driftOrSteer() {
		if (course == null || courseAge++ > 3) {
			course = null;
			// Nobody steers: down to the ground.
			Vec3 now = getDeltaMovement();
			fly(new Vec3(now.x * 0.9, -0.3, now.z * 0.9), 0.12);
		} else {
			Vec3 way = course.subtract(position());
			double far = way.length();
			Vec3 wanted = far < 0.01 ? Vec3.ZERO : way.scale(Math.min(topSpeed() * pace, far * 0.2) / far);
			if (horizontalCollision) {
				wanted = new Vec3(wanted.x * 0.5, 0.35, wanted.z * 0.5);
			}
			fly(wanted, 0.09);
			Vec3 now = getDeltaMovement();
			if (now.horizontalDistanceSqr() > 0.01) {
				float yaw = (float) (Mth.atan2(now.z, now.x) * Mth.RAD_TO_DEG) - 90;
				setYRot(Mth.approachDegrees(getYRot(), yaw, 7));
				setYBodyRot(getYRot());
				setYHeadRot(getYRot());
			}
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
		Vec3 look = rider.getLookAngle();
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
		float turn = isFlying() ? 0.16f : 0.35f;
		float yaw = getYRot() + Mth.wrapDegrees(rider.getYRot() - getYRot()) * turn;
		setRot(yaw, rider.getXRot() * 0.5f);
		yRotO = yBodyRot = yHeadRot = getYRot();
	}

	@Override
	protected Vec3 getRiddenInput(Player rider, Vec3 input) {
		return new Vec3(rider.xxa * 0.5f, 0, rider.zza <= 0 ? rider.zza * 0.3f : rider.zza);
	}

	@Override
	protected float getRiddenSpeed(Player rider) {
		return (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.65f;
	}

	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		return isSaddled() && getFirstPassenger() instanceof Player player ? player : null;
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
		}
	}

	/** In the air, sneaking flies down and does not get you off. */
	public boolean holdsRider(Player rider) {
		return isFlying() && getControllingPassenger() == rider && isAlive() && !isInWater();
	}

	@Override
	public Vec3 getPassengerRidingPosition(Entity passenger) {
		float s = size() * getScale();
		boolean second = getPassengers().indexOf(passenger) > 0;
		double up = 2.1 * s - 1.7 * s;
		double back = (second ? -0.95 : 0.05) * s;
		double tilt = pitch * Mth.DEG_TO_RAD;
		return position().add(0, 1.7 * s + up * Math.cos(tilt) + back * Math.sin(tilt) - bob() - (1 - air) * CROUCH * s / 16, 0)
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
		sitO = sit;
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
			level().playLocalSound(getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_FLAP, getSoundSource(), flapVolume() * (0.4f + 1.6f * beat * size()), 1.5f - 0.6f * Math.min(size(), 1), false);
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
		sit = Mth.approach(sit, isInSittingPose() ? 1 : 0, 0.1f);
		walk(dx, dz, flying);
		drawBreath();
		if (isYoung() && random.nextInt(flying && along > 0.5 ? 1 : 12) == 0) {
			sparkle(flying && along > 0.5);
		}
	}

	protected float flapVolume() {
		return 1;
	}

	private float lastYaw;

	/** How far the body of a dragon on its feet hangs below its place in the air, in pixels of the model. */
	public static final float CROUCH = 4;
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
		stride += moves ? way * 16 / step(haste) : gait > 0.05f ? 0.02f : 0;
		if (gait < 0.3f || flying) {
			return;
		}
		for (int leg = 0; leg < 4; leg++) {
			if (Mth.floor(stride + legPhase(leg, haste)) != Mth.floor(strideO + legPhase(leg, hasteO)) && onGround()) {
				setDown(leg, s);
			}
		}
	}

	/** The same for this one: how long its legs are decides it. */
	protected float step(float haste) {
		return strideLength(haste);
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
	protected void setDown(int leg, float s) {
		Vec3 nose = Vec3.directionFromRotation(0, yBodyRot);
		Vec3 at = position().add(nose.scale((leg < 2 ? -0.35 : 1.2) * s)).add(new Vec3(nose.z, 0, -nose.x).scale((leg % 2 == 0 ? 0.5 : -0.5) * s));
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
		return getControllingPassenger() instanceof Player rider && isLocalInstanceAuthoritative() ? rider.getLookAngle() : new Vec3(entityData.get(AIM));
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
		Vec3 mouth = mouth();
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
	protected record Fire(int hot, int color, int deep, int smoke, net.minecraft.core.particles.ParticleOptions dust, SoundEvent roar) {
	}

	protected Fire fire() {
		DragonKind kind = kind();
		return new Fire(kind.hot, kind.color, kind.deep, kind.smoke, kind.breath, kind.roar);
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
	static @Nullable Dragon make(ServerLevel level, Vec3 pos, float yaw) {
		Dragon dragon = Dragons.DRAGON.create(level, EntitySpawnReason.EVENT);
		if (dragon != null) {
			dragon.snapTo(pos.x, pos.y, pos.z, yaw, 0);
			dragon.setYHeadRot(yaw);
			dragon.setYBodyRot(yaw);
		}
		return dragon;
	}
}
