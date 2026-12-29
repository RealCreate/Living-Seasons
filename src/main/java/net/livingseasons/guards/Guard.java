package net.livingseasons.guards;

import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.caravans.VillageWay;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Someone with a sword who looks after others: rides along with a caravan, gets off to fight, and comes back. */
public class Guard extends PathfinderMob {
	/** How many guards there are to draw. The look after them is the guide. */
	public static final int LOOKS = 3;
	private static final int SEES = 14;
	private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.INT);

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("guard"));
	public static final EntityType<Guard> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Guard>of(Guard::new, MobCategory.MISC)
		.noLootTable().sized(0.6f, 1.95f).eyeHeight(1.62f).ridingOffset(-0.6f).clientTrackingRange(10).build(KEY));

	/** What this guard looks after. */
	private @Nullable UUID post;
	private int alone;
	/** When a hired one goes home, in game time, or 0 for one of a caravan. */
	private long until;
	private boolean waits;
	/** Where a guide leads to, as the chunk that village starts in. */
	private @Nullable ChunkPos leadsTo;
	private @Nullable Trip trip;
	private @Nullable CompletableFuture<List<Trip>> asked;
	private int index;
	private int still;
	private boolean inside;

	public Guard(EntityType<? extends Guard> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static void init() {
		Hiring.init();
		FabricDefaultAttributeRegistry.register(TYPE, attributes());
	}

	private static AttributeSupplier.Builder attributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 36).add(Attributes.ARMOR, 10).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.MOVEMENT_SPEED, 0.32)
			.add(Attributes.FOLLOW_RANGE, 20).add(Attributes.KNOCKBACK_RESISTANCE, 0.3);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(LOOK, 0);
	}

	public int look() {
		return entityData.get(LOOK);
	}

	/** Gives them a face, arms and something to look after. */
	public void enlist(Entity what, int look) {
		post = what.getUUID();
		entityData.set(LOOK, Math.floorMod(look, LOOKS));
		RandomSource random = getRandom();
		wear(EquipmentSlot.MAINHAND, new ItemStack(random.nextInt(3) == 0 ? Items.IRON_AXE : Items.IRON_SWORD));
		wear(EquipmentSlot.HEAD, new ItemStack(random.nextInt(3) == 0 ? Items.CHAINMAIL_HELMET : Items.IRON_HELMET));
		wear(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
	}

	private void wear(EquipmentSlot slot, ItemStack stack) {
		setItemSlot(slot, stack);
		setDropChance(slot, 0);
	}

	public boolean isGuide() {
		return look() == LOOKS;
	}

	/** A guide who has not arrived yet. */
	public boolean isLeading() {
		return isGuide() && leadsTo != null;
	}

	public boolean isHired() {
		return until > 0;
	}

	/** Works for a player until then. */
	void hire(long until) {
		this.until = until;
	}

	/** Leads a player along the road to a village. */
	void guide(Player player, Trip trip) {
		post = player.getUUID();
		entityData.set(LOOK, LOOKS);
		this.trip = trip;
		leadsTo = new ChunkPos(trip.to().chunkX(), trip.to().chunkZ());
		index = trip.nearest(getX(), getZ());
		until = level().getGameTime() + 3 * 24000;
		wear(EquipmentSlot.MAINHAND, new ItemStack(Items.LANTERN));
	}

	/** Free ground around a place, or null. Snow layers, paths and slabs are fine too. */
	public static @Nullable Vec3 placeNear(ServerLevel level, BlockPos around, int reach) {
		RandomSource random = level.getRandom();
		for (int i = 0; i < 60; i++) {
			BlockPos at = around.offset(random.nextIntBetweenInclusive(-reach, reach), random.nextIntBetweenInclusive(-2, 2), random.nextIntBetweenInclusive(-reach, reach));
			if (at.getX() == around.getX() && at.getZ() == around.getZ() || !level.getFluidState(at).isEmpty()) {
				continue;
			}
			Vec3 spot = DismountHelper.findSafeDismountLocation(TYPE, level, at, true);
			if (spot != null) {
				return spot;
			}
		}
		return null;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand == InteractionHand.MAIN_HAND && !isHired()) {
			if (player instanceof net.minecraft.server.level.ServerPlayer p) {
				p.sendSystemMessage(net.livingseasons.chat.Voices.say(getDisplayName(), net.livingseasons.chat.Voices.color("guard"), net.livingseasons.story.Stories.hearsay(p)));
			}
			return InteractionResult.SUCCESS;
		}
		if (hand != InteractionHand.MAIN_HAND || !player.getUUID().equals(post)) {
			return super.mobInteract(player, hand);
		}
		if (level() instanceof ServerLevel level) {
			if (isGuide()) {
				Hiring.say(player, Component.translatable("livingseasons.hire.way_left", trip == null ? 0 : trip.length() - index), true);
			} else {
				waits = !waits;
				getNavigation().stop();
				Hiring.say(player, Component.translatable(waits ? "livingseasons.hire.waits" : "livingseasons.hire.comes", Math.max(1, (until - level.getGameTime() + 23999) / 24000)), true);
			}
		}
		return InteractionResult.SUCCESS;
	}

	public @Nullable Entity post() {
		return post != null && level() instanceof ServerLevel level ? level.getEntity(post) : null;
	}

	/** Enough of it: back on the cart at once. */
	public void recall() {
		Entity at = post();
		if (at != null) {
			setTarget(null);
			startRiding(at, true, true);
		}
	}

	/** Nobody needs them any more. They go home. */
	public void dismiss() {
		post = null;
		alone = 0;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("look", look());
		output.storeNullable("post", UUIDUtil.CODEC, post);
		output.putLong("until", until);
		output.putBoolean("waits", waits);
		output.storeNullable("leads_to", ChunkPos.CODEC, leadsTo);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(LOOK, Math.floorMod(input.getIntOr("look", 0), LOOKS + 1));
		until = input.getLongOr("until", 0);
		waits = input.getBooleanOr("waits", false);
		leadsTo = input.read("leads_to", ChunkPos.CODEC).orElse(null);
		post = input.read("post", UUIDUtil.CODEC).orElse(null);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
		goalSelector.addGoal(3, new BackToPost());
		goalSelector.addGoal(3, new Follow());
		goalSelector.addGoal(3, new Lead());
		goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this, Guard.class).setAlertOthers());
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false, (mob, level) -> threat(mob)));
	}

	/** Monsters that would do harm. Those that leave people alone until they are angry are left alone too, and nobody pokes a creeper. */
	private boolean threat(LivingEntity mob) {
		Entity at = post();
		return !isGuide() && mob instanceof Enemy && !(mob instanceof Creeper) && (!(mob instanceof NeutralMob) || ((Mob) mob).getTarget() instanceof AbstractVillager || ((Mob) mob).getTarget() == this || at != null && ((Mob) mob).getTarget() == at)
			&& mob.distanceToSqr(at == null ? this : at) < SEES * SEES && !(isHired() && Ally.isKept((Mob) mob));
	}

	@Override
	public boolean canAttack(LivingEntity target) {
		// The llamas of a caravan spit at robbers, and don't always hit them.
		return !isGuide() && !target.getUUID().equals(post) && !(target instanceof TamableAnimal pet && pet.isTame()) && !(target instanceof AbstractVillager) && !(target instanceof TraderLlama) && !(target instanceof IronGolem) && !(target instanceof Guard) && !(target instanceof Ally) && super.canAttack(target);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		LivingEntity target = getTarget();
		if (target != null) {
			Entity at = post();
			if (at != null && target.distanceToSqr(at) > 26 * 26) {
				setTarget(null);
			} else if (isPassenger() && distanceToSqr(target) < SEES * SEES) {
				stopRiding();
			}
		} else if (tickCount % 40 == 0) {
			heal(1);
		}
		if (isHired()) {
			hired(level);
			return;
		}
		if (tickCount % 20 == 0) {
			alone = post() == null ? alone + 1 : 0;
			// They walk off when nobody looks, and don't stay forever when somebody does.
			if (alone > 30 && (level.getNearestPlayer(this, 40) == null || alone > 180)) {
				discard();
			}
		}
	}

	private void hired(ServerLevel level) {
		if (tickCount % 20 != 0 || level.getGameTime() < until) {
			return;
		}
		if (post() instanceof Player player && player.distanceToSqr(this) < 48 * 48) {
			Hiring.say(player, Component.translatable("livingseasons.hire.over"), false);
		}
		level.sendParticles(ParticleTypes.POOF, getX(), getY() + 1, getZ(), 12, 0.3, 0.6, 0.3, 0.02);
		discard();
	}

	/** Near someone again, for one who can't get there on foot. */
	private void catchUp(BlockPos around) {
		Vec3 at = placeNear((ServerLevel) level(), around, 3);
		if (at != null) {
			getNavigation().stop();
			teleportTo(at.x, at.y, at.z);
		}
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	protected @Nullable SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VILLAGER_HURT;
	}

	@Override
	protected @Nullable SoundEvent getDeathSound() {
		return SoundEvents.VILLAGER_DEATH;
	}

	/** Walks back to the cart, and gets on. */
	private final class BackToPost extends Goal {
		private int tried;

		BackToPost() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return !isHired() && !isPassenger() && getTarget() == null && post() != null;
		}

		@Override
		public void start() {
			tried = 0;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			Entity at = post();
			if (at == null) {
				return;
			}
			tried++;
			// Not over the fence of a mine, or out of a hole: after a while they are simply there.
			if (distanceToSqr(at) < 3.6 * 3.6 || tried > 400) {
				getNavigation().stop();
				if (startRiding(at, true, true)) {
					return;
				}
			}
			getLookControl().setLookAt(at);
			if (tried % 10 == 1) {
				getNavigation().moveTo(at, 1.1);
			}
		}
	}

	/** Goes where the player goes. */
	private final class Follow extends Goal {
		Follow() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return isHired() && !isGuide() && !waits && !isPassenger() && getTarget() == null && post() instanceof Player player && !player.isSpectator() && distanceToSqr(player) > 6 * 6;
		}

		@Override
		public boolean canContinueToUse() {
			return getTarget() == null && !waits && post() instanceof Player player && distanceToSqr(player) > 3 * 3;
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}

		@Override
		public void tick() {
			Entity player = post();
			if (player == null) {
				return;
			}
			getLookControl().setLookAt(player);
			if (tickCount % 10 < 2) {
				if (distanceToSqr(player) > 20 * 20 && (player.onGround() || player.isPassenger())) {
					catchUp(player.blockPosition());
				} else {
					getNavigation().moveTo(player, distanceToSqr(player) > 10 * 10 ? 1.45 : 1.15);
				}
			}
		}
	}

	/** Walks ahead on the road, and waits where the player falls behind. */
	private final class Lead extends Goal {
		Lead() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return isGuide() && leadsTo != null && post() instanceof Player;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			if (!(post() instanceof ServerPlayer player) || tickCount % 5 != 0) {
				return;
			}
			if (trip == null) {
				find();
				return;
			}
			double behind = distanceTo(player);
			int near = trip.nearest(player.getX(), player.getZ());
			boolean ahead = near > index + 2 && Math.hypot(trip.x()[near] - player.getX(), trip.z()[near] - player.getZ()) < 16;
			if (ahead && behind > 30) {
				// Someone on a horse, or who took another way, is met again on the road.
				index = near;
				catchUp(player.blockPosition());
				return;
			}
			if (!ahead && behind > 13) {
				getNavigation().stop();
				getLookControl().setLookAt(player);
				still = 0;
				return;
			}
			int end = trip.length() - 1;
			int before = index;
			while (index < end && Math.hypot(trip.x()[index] - getX(), trip.z()[index] - getZ()) < 5) {
				index++;
			}
			if (index >= end && !inside) {
				// The road ends at the edge of the village. On between the houses to its square.
				inside = true;
				trip = toSquare(trip);
				if (trip.length() - 1 > end) {
					return;
				}
			}
			if (index >= end) {
				Hiring.say(player, Component.translatable("livingseasons.hire.arrived"), true);
				playSound(SoundEvents.VILLAGER_YES);
				Deeds.event(player, "guide", "", 1);
				getNavigation().stop();
				leadsTo = null;
				// Time for a goodbye.
				until = level().getGameTime() + 600;
				return;
			}
			still = index > before ? 0 : still + 5;
			if (still > 200) {
				still = 0;
				int next = Math.min(end, index + 2);
				catchUp(BlockPos.containing(trip.x()[next], trip.y()[next] + 1, trip.z()[next]));
				return;
			}
			getNavigation().moveTo(trip.x()[index], trip.y()[index] + 1, trip.z()[index], ahead || behind < 5 ? 1.3 : 0.95);
		}

		/** The same way with the last bit through the village added, or as it was if there is none. */
		private Trip toSquare(Trip road) {
			List<Vec3> way = VillageWay.find((ServerLevel) level(), getX(), getZ(), road.to().x() + 0.5, road.to().z() + 0.5, 8);
			if (way == null) {
				return road;
			}
			int n = road.length();
			int all = n + way.size();
			float[] x = Arrays.copyOf(road.x(), all);
			float[] z = Arrays.copyOf(road.z(), all);
			short[] y = Arrays.copyOf(road.y(), all);
			for (int i = 0; i < way.size(); i++) {
				x[n + i] = (float) way.get(i).x;
				z[n + i] = (float) way.get(i).z;
				y[n + i] = (short) (way.get(i).y - 1);
			}
			return new Trip(road.from(), road.to(), x, z, y, Arrays.copyOf(road.kind(), all));
		}

		/** After the world was loaded again. */
		private void find() {
			ServerLevel level = (ServerLevel) level();
			if (asked == null) {
				asked = RoadTrips.passing(level, getX(), getZ(), 200);
			}
			if (!asked.isDone()) {
				return;
			}
			List<Trip> trips = asked.isCompletedExceptionally() ? List.of() : asked.join();
			asked = null;
			trip = trips.stream().flatMap(t -> Stream.of(t, t.back())).filter(t -> t.to().is(leadsTo.x(), leadsTo.z()))
				.min(Comparator.comparingInt(t -> t.length() - t.nearest(getX(), getZ()))).orElse(null);
			if (trip == null) {
				until = level.getGameTime();
			} else {
				index = trip.nearest(getX(), getZ());
			}
		}
	}
}
