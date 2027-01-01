package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * Lions lie in the grass for most of the day and roar at night. The lionesses hunt zebras: they creep close, run and leap, and more
 * often than not go hungry. They only hunt what is wild. People are told off first.
 */
public class Lion extends PlainsAnimal {
	public static final int ROAR = 1, LIE = 2, SLEEP = 3, POUNCE = 4, STALK = 5;
	public static final int MALE = 0, FEMALE = 1;
	private static final int LEAP = 20;
	private static final Gait GAIT = new Gait(1.1f, 1.05f, 9, 0.46f);
	public static final List<String> COATS = List.of("tawny", "dark", "pale", "white");

	/** Ticks until it is hungry again. */
	private int full = 1200 + random.nextInt(4000);
	private boolean hunting, growls;
	private @Nullable LivingEntity prey;

	public Lion(EntityType<? extends Lion> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return beast(34, 6, 0.6, 0.3);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{52, 24, 22, 2};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.lion." + (isBaby() ? "young" : kind()) + (isRare() ? ".white" : ""));
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(2);
	}

	@Override
	protected double walking() {
		return 0.64;
	}

	@Override
	protected double galloping() {
		return 1.8;
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.addGoal(2, new Hunt());
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.BEEF) || stack.is(Items.MUTTON);
	}

	public boolean isHunting() {
		return hunting || getTarget() != null;
	}

	private boolean isLying() {
		return act() == LIE || act() == SLEEP;
	}

	@Override
	protected int patience() {
		return 160;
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
		if (getTarget() == null && !isBaby() && isWild() && !hunting && tickCount % 10 == 0) {
			Player near = intruder(level, 8);
			if (near != null) {
				if (act() == ROAR && growls) {
					face = near.position();
					if (actLeft() <= 14 && distanceToSqr(near) < 5.5 * 5.5) {
						stopAct();
						setTarget(near);
						Deeds.near(level, blockPosition(), 10, "wild/lion_angry");
					}
				} else if (calm <= 0 || isLying()) {
					getNavigation().stop();
					stopAct();
					act(ROAR, 54);
					growls = true;
					face = near.position();
					say(WildSounds.LION_GROWL);
				}
			}
		}
		if (act() == ROAR && !growls && actLeft() == 74) {
			say(WildSounds.LION_ROAR);
			Deeds.near(level, blockPosition(), 48, "wild/lion_roar");
		}
		if (isFree() && !hunting) {
			boolean night = level.isDarkOutside();
			if (!isBaby() && random.nextInt(kind() == MALE ? night ? 900 : 3000 : 8000) == 0) {
				roar();
			} else if (random.nextInt(night ? 400 : 90) == 0) {
				act(random.nextInt(3) == 0 ? SLEEP : LIE, 500 + random.nextInt(1200));
				calm = 100 + random.nextInt(300);
			}
		}
	}

	void hungry() {
		full = 0;
	}

	void roar() {
		growls = false;
		act(ROAR, 90);
		calm = 200;
	}

	/** Two times in three the zebra gets away. */
	void pounce(LivingEntity at) {
		prey = at;
		act(POUNCE, LEAP);
		say(WildSounds.LION_GROWL);
		Vec3 to = at.position().add(at.getDeltaMovement().scale(6)).subtract(position()).multiply(1, 0, 1);
		setDeltaMovement(to.normalize().scale(Math.min(0.75, to.length() * 0.16)).add(0, 0.32, 0));
	}

	private void leap(ServerLevel level) {
		if (prey != null) {
			turnTo(prey.position(), 0.5f);
			if (LEAP - actLeft() == 9) {
				Deeds.near(level, blockPosition(), 48, "wild/lion_hunt");
				if (distanceToSqr(prey) < 3.5 * 3.5 && random.nextInt(3) == 0) {
					prey.hurtServer(level, damageSources().mobAttack(this), 100);
					full = 9000 + random.nextInt(6000);
				} else {
					full = 2400 + random.nextInt(3000);
				}
				prey = null;
			}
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
	protected float actPace(int act) {
		return act == SLEEP ? 0.03f : act == LIE ? 0.05f : act == POUNCE ? 0.34f : act == STALK ? 0.09f : 0.12f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return isLying() || hunting || random.nextInt(3) != 0 ? null : WildSounds.LION_GROWL;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.LION_GROWL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.LION_GROWL;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.7f : kind() == MALE ? 0.95f : 1.1f) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.WOLF_STEP, 0.12f, 0.7f);
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.FOX_EAT, 0.6f, 0.6f);
	}

	/** Creeps up to a wild zebra, and then runs for as long as its breath lasts. */
	private final class Hunt extends Goal {
		private @Nullable Zebra zebra;
		private int time, running;

		Hunt() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (full > 0 || isBaby() || kind() == MALE || !isWild() || act() != 0 && !isLying() || getTarget() != null || random.nextInt(reducedTickDelay(40)) != 0) {
				return false;
			}
			zebra = others(Zebra.class, 30).stream().filter(Zebra::isWild).min(java.util.Comparator.comparingDouble(Lion.this::distanceToSqr)).orElse(null);
			if (zebra == null) {
				full = 400;
			}
			return zebra != null;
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
			return zebra != null && zebra.isAlive() && act() != POUNCE && getTarget() == null && hurtTime == 0 && ++time < 900 && running < 130 && full <= 0;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			double far = distanceTo(zebra);
			getLookControl().setLookAt(zebra);
			if (running == 0 && (far < 6.5 || zebra.isAfraid())) {
				stopAct();
				running = 1;
			}
			if (running > 0) {
				running++;
				if (far < 3.4 && onGround()) {
					getNavigation().stop();
					pounce(zebra);
					return;
				}
			}
			if (time % 8 == 1) {
				getNavigation().moveTo(zebra, running > 0 ? galloping() * 1.06 : 0.52);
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
				full = Math.max(full, 1800);
			}
			calm = 60;
			zebra = null;
		}
	}
}
