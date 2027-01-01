package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/** A lynx goes alone. It sits and watches for a long time, creeps up to hares and comes down on them from above. It wants nothing from people. */
public class Lynx extends PlainsAnimal {
	public static final int SIT = 1, YAWN = 2, WASH = 3, POUNCE = 4, STALK = 5;
	/** How long a leap takes, and when it is off the ground. */
	private static final int LEAP = 23, OFF = 5;
	private static final Gait GAIT = new Gait(1, 0.95f, 8, 0.44f);
	public static final List<String> COATS = List.of("golden", "gray", "bobcat", "white");

	/** Ticks until it is hungry again. */
	private int full = 600 + random.nextInt(3000);
	private boolean hunting;
	private @Nullable LivingEntity prey;

	public Lynx(EntityType<? extends Lynx> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return beast(18, 4, 0.2, 0.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{46, 40, 8, 6} : new int[]{44, 14, 40, 2};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.lynx." + (isBaby() ? "young" : coatName()));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected double walking() {
		return 0.61;
	}

	@Override
	protected double galloping() {
		return 1.72;
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.addGoal(2, new Hunt());
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.RABBIT) || stack.is(Items.CHICKEN) || stack.is(Items.SALMON);
	}

	@Override
	protected int patience() {
		return 60;
	}

	private boolean isSitting() {
		return act() == SIT || act() == YAWN || act() == WASH;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (full > 0) {
			full--;
		}
		if (act() == POUNCE) {
			leap(level);
			return;
		}
		if (tickCount % 8 == getId() % 8 && isWild() && !isAfraid() && getTarget() == null) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 12, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 3 : WildAnimals.isLoud(near) ? 12 : 7) && !isFood(near.getMainHandItem())) {
				say(WildSounds.LYNX_GROWL);
				alarm(level, near.position(), 14);
				return;
			}
		}
		if (isSitting() && actLeft() == 1) {
			// From one thing to the next without getting up, most of the time.
			int next = random.nextInt(8);
			if (next < 6) {
				act(next == 0 ? YAWN : next < 3 ? WASH : SIT, next == 0 ? 40 : 80 + random.nextInt(160));
			}
		}
		if (isFree() && !hunting && onGround()) {
			if (random.nextInt(130) == 0) {
				act(SIT, 120 + random.nextInt(200));
				calm = 200 + random.nextInt(200);
			} else if (isBaby() && random.nextInt(160) == 0) {
				List<Lynx> others = others(Lynx.class, 5);
				if (!others.isEmpty()) {
					pounce(others.getFirst()); // only play
				}
			}
		}
	}

	void hungry() {
		full = 0;
	}

	boolean isHungry() {
		return full <= 0;
	}

	boolean isHunting() {
		return hunting;
	}

	void pounce(LivingEntity at) {
		prey = at;
		act(POUNCE, LEAP);
	}

	private void leap(ServerLevel level) {
		int now = LEAP - actLeft();
		if (prey == null) {
			return;
		}
		if (now <= OFF) {
			turnTo(prey.position(), 0.5f);
		}
		if (now == OFF && onGround()) {
			Vec3 to = prey.position().add(prey.getDeltaMovement().scale(6)).subtract(position()).multiply(1, 0, 1);
			setDeltaMovement(to.normalize().scale(Math.min(0.62, to.length() * 0.13)).add(0, 0.46, 0));
			needsSync = true;
		} else if (now >= LEAP - 5) {
			if (!isBaby() && !(prey instanceof Lynx)) {
				Deeds.near(level, blockPosition(), 48, "wild/lynx_hunt");
				if (distanceToSqr(prey) < 2.2 * 2.2 && random.nextInt(2) == 0) {
					prey.hurtServer(level, damageSources().mobAttack(this), 20);
					full = 9000 + random.nextInt(6000);
				} else {
					full = 2000 + random.nextInt(2000);
				}
			}
			BlockState ground = level.getBlockState(blockPosition().below());
			BlockState snow = level.getBlockState(blockPosition());
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, snow.isAir() ? ground : snow), getX(), getY() + 0.1, getZ(), 24, 0.4, 0.05, 0.4, 0.1);
			prey = null;
		}
	}

	@Override
	protected boolean movesWhile(int act) {
		return act == STALK || act == POUNCE;
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (act() != POUNCE) {
			super.frightened(level, by);
		}
	}

	@Override
	public boolean causeFallDamage(double distance, float modifier, DamageSource source) {
		return distance > 9 && super.causeFallDamage(distance - 6, modifier, source); // cats land on their feet
	}

	@Override
	protected float actPace(int act) {
		return act == POUNCE ? 0.34f : act == STALK ? 0.09f : 0.11f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return hunting || isSitting() && random.nextInt(3) != 0 ? null : WildSounds.LYNX_CALL;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 900;
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.FOX_EAT, 0.6f, 0.9f);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.LYNX_GROWL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.LYNX_GROWL;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.6f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.WOLF_STEP, 0.08f, 0.8f);
	}

	/** Creeps up to a hare, and leaps. */
	private final class Hunt extends Goal {
		private @Nullable Animal hare;
		private int time, running;

		Hunt() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (full > 0 || isBaby() || !isWild() || act() != 0 && !isSitting() || getTarget() != null || isAfraid() || random.nextInt(reducedTickDelay(40)) != 0) {
				return false;
			}
			ServerLevel level = getServerLevel(Lynx.this);
			hare = level.getEntitiesOfClass(Animal.class, around(22, 6), a -> isFairGame(level, a)).stream().min(Comparator.comparingDouble(Lynx.this::distanceToSqr)).orElse(null);
			if (hare == null) {
				full = 400;
			}
			return hare != null;
		}

		@Override
		public void start() {
			time = running = 0;
			hunting = true;
			stopAct();
			act(STALK, 0);
		}

		@Override
		public boolean canContinueToUse() {
			return hare != null && hare.isAlive() && act() != POUNCE && getTarget() == null && !isAfraid() && ++time < 900 && running < 90 && full <= 0;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			double far = distanceTo(hare);
			getLookControl().setLookAt(hare);
			if (running == 0 && (far < 4 || hare.getDeltaMovement().horizontalDistance() > 0.2 && far < 9)) {
				stopAct();
				running = 1;
			}
			if (running > 0) {
				running++;
				if (far < 4.2 && onGround()) {
					getNavigation().stop();
					pounce(hare);
					return;
				}
			}
			if (time % 8 == 1) {
				getNavigation().moveTo(hare, running > 0 ? galloping() : 0.47);
			}
		}

		@Override
		public void stop() {
			hunting = false;
			if (act() == STALK) {
				stopAct();
			}
			if (act() != POUNCE) {
				getNavigation().stop();
				full = Math.max(full, 1500);
			}
			calm = 60;
			hare = null;
		}
	}
}
