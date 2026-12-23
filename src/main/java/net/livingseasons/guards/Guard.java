package net.livingseasons.guards;

import net.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.UUID;

/** Someone with a sword who looks after others: rides along with a caravan, gets off to fight, and comes back. */
public class Guard extends PathfinderMob {
	public static final int LOOKS = 3;
	private static final int SEES = 14;
	private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.INT);

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("guard"));
	public static final EntityType<Guard> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Guard>of(Guard::new, MobCategory.MISC)
		.noLootTable().sized(0.6f, 1.95f).eyeHeight(1.62f).ridingOffset(-0.6f).clientTrackingRange(10).build(KEY));

	/** What this guard looks after. */
	private @Nullable UUID post;
	private int alone;

	public Guard(EntityType<? extends Guard> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static void init() {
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
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(LOOK, Math.floorMod(input.getIntOr("look", 0), LOOKS));
		post = input.read("post", UUIDUtil.CODEC).orElse(null);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
		goalSelector.addGoal(3, new BackToPost());
		goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this, Guard.class).setAlertOthers());
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false, (mob, level) -> threat(mob)));
	}

	/** Monsters that would do harm. Those that leave people alone until they are angry are left alone too, and nobody pokes a creeper. */
	private boolean threat(LivingEntity mob) {
		Entity at = post();
		return mob instanceof Enemy && !(mob instanceof Creeper) && (!(mob instanceof NeutralMob) || ((Mob) mob).getTarget() instanceof AbstractVillager || ((Mob) mob).getTarget() == this)
			&& mob.distanceToSqr(at == null ? this : at) < SEES * SEES;
	}

	@Override
	public boolean canAttack(LivingEntity target) {
		// The llamas of a caravan spit at robbers, and don't always hit them.
		return !(target instanceof AbstractVillager) && !(target instanceof TraderLlama) && !(target instanceof IronGolem) && !(target instanceof Guard) && super.canAttack(target);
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
		if (tickCount % 20 == 0) {
			alone = post() == null ? alone + 1 : 0;
			// They walk off when nobody looks, and don't stay forever when somebody does.
			if (alone > 30 && (level.getNearestPlayer(this, 40) == null || alone > 180)) {
				discard();
			}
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
			return !isPassenger() && getTarget() == null && post() != null;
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
}
