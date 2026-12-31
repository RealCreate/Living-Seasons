package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Red deer keep to their herd, run from noise and wolves, and in fall the stags roar. Whoever sneaks up slowly gets close. */
public class Deer extends WildAnimal {
	public static final int GRAZE = 1, ROAR = 2;
	public static final int STAG = 0, HIND = 1;
	private static final Gait GAIT = new Gait(1.35f, 0.98f, 8.5f, 0.52f);

	public static final List<String> COATS = List.of("red", "dark", "pale", "white");

	public Deer(EntityType<? extends Deer> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 16).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{35, 54, 9, 2} : new int[]{62, 14, 22, 2};
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new PanicGoal(this, 1.75));
		goalSelector.addGoal(2, new Shy<>(this, Player.class, p -> !isFed(p) && WildAnimals.isLoud(p), 14));
		goalSelector.addGoal(2, new Shy<>(this, Player.class, p -> !isFed(p) && !p.isDiscrete(), 8));
		goalSelector.addGoal(2, new Shy<>(this, Player.class, p -> !isFed(p), 2.6f));
		goalSelector.addGoal(2, new Shy<>(this, Wolf.class, w -> true, 12));
		goalSelector.addGoal(3, new BreedGoal(this, 0.8));
		goalSelector.addGoal(4, new TemptGoal(this, 0.8, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 0.95));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.72) {
			@Override
			public boolean canUse() {
				return act() == 0 && super.canUse();
			}

			@Override
			protected @Nullable Vec3 getPosition() {
				// Back to the others when they are far.
				Deer other = herd().stream().filter(d -> !d.isBaby() && d != Deer.this).findFirst().orElse(null);
				return other != null && distanceToSqr(other) > 9 * 9 ? other.position() : super.getPosition();
			}
		});
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	private boolean isFed(LivingEntity player) {
		return !isWild() && isPersistenceRequired() && (isFood(player.getMainHandItem()) || isFood(player.getOffhandItem()));
	}

	private List<Deer> herd() {
		return level().getEntitiesOfClass(Deer.class, around(28, 10));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	public boolean isStag() {
		return kind() == STAG;
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.deer." + (isBaby() ? "young" : kind()) + (isRare() ? ".white" : ""));
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(2);
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.APPLE) || stack.is(Items.WHEAT);
	}

	@Override
	protected void live(ServerLevel level) {
		if (act() == ROAR && actLeft() == 58) {
			say(WildSounds.DEER_ROAR);
			Deeds.near(level, blockPosition(), 28, "wild/roar");
		}
		if (act() != 0 && !getNavigation().isDone()) {
			stopAct();
		}
		if (!isIdle()) {
			return;
		}
		if (isStag() && !isBaby() && SeasonClock.isActive() && SeasonClock.season() == Season.FALL && random.nextInt(900) == 0) {
			act(ROAR, 80);
			calm = 300;
		} else if (random.nextInt(90) == 0) {
			act(GRAZE, 80 + random.nextInt(160));
			calm = 40 + random.nextInt(120);
		}
	}

	@Override
	protected float actPace(int act) {
		return act == GRAZE ? 0.05f : 0.2f;
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		alarm();
	}

	/** One barks, and the whole herd runs. */
	void alarm() {
		stopAct();
		calm = 200;
		if (!isBaby() && random.nextInt(3) == 0) {
			say(WildSounds.DEER_BARK);
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.DEER_BARK;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.DEER_BARK;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.4f : isStag() ? 1 : 1.15f) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.HORSE_EAT, 0.6f, 1.2f);
	}

	private static final class Shy<T extends LivingEntity> extends AvoidEntityGoal<T> {
		private final Deer deer;

		Shy(Deer deer, Class<T> of, java.util.function.Predicate<LivingEntity> when, float far) {
			super(deer, of, when, far, 1.55, 1.75, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			this.deer = deer;
		}

		@Override
		public void start() {
			super.start();
			deer.alarm();
			// The others see it run, and run the same way.
			Vec3 to = deer.getNavigation().getTargetPos() == null ? null : Vec3.atBottomCenterOf(deer.getNavigation().getTargetPos());
			if (to != null) {
				for (Deer other : deer.herd()) {
					if (other != deer && other.getNavigation().isDone()) {
						other.stopAct();
						other.calm = 200;
						Vec3 way = other.position().add(to.subtract(deer.position()));
						other.getNavigation().moveTo(way.x, way.y, way.z, 1.7);
					}
				}
			}
		}
	}
}
