package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Whales come up to breathe, blow, and go down again with the tail high in the air. Humpbacks sing and leap, and orcas do that together. */
public class Whale extends SeaAnimal {
	public static final int BLOW = 1, FLUKE = 2, BREACH = 3, SPY = 4, LUNGE = 5;
	public static final int BULL = 0, COW = 1;
	public static final List<String> HUMPBACK = List.of("black", "white"), BLUE = List.of("blue"), SPERM = List.of("gray", "white"), ORCA = List.of("black", "old", "white");

	enum Stage {
		SWIM, RISE, BREATHE, DIVE, RUN_UP, AIR, SPY
	}

	private Stage stage = Stage.SWIM;
	private boolean curious;
	private int time, breath = 200 + random.nextInt(900), blows, spout, leapIn = -1;

	public Whale(EntityType<? extends Whale> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes(double health) {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0.2);
	}

	boolean isOrca() {
		return getType() == WildAnimals.ORCA;
	}

	boolean isHumpback() {
		return getType() == WildAnimals.HUMPBACK_WHALE;
	}

	private boolean isSperm() {
		return getType() == WildAnimals.SPERM_WHALE;
	}

	Stage stage() {
		return stage;
	}

	/** It wants to breathe soon. */
	void breatheIn(int ticks) {
		breath = ticks;
	}

	/** Looks around after its next breath. */
	void lookAround() {
		breath = 1;
		curious = true;
	}

	void leapIn(int ticks) {
		leapIn = ticks;
	}

	@Override
	public List<String> coats() {
		return isOrca() ? ORCA : isHumpback() ? HUMPBACK : isSperm() ? SPERM : BLUE;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isOrca() ? new int[]{80, 17, 3} : isHumpback() || isSperm() ? new int[]{96, 4} : new int[]{1};
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(2);
	}

	@Override
	protected Component plainName() {
		return isBaby() ? Component.translatable("entity.livingseasons.whale.young", super.plainName()) : super.plainName();
	}

	@Override
	protected double pace() {
		return isOrca() ? 0.2 : 0.13;
	}

	@Override
	protected float turning() {
		return isOrca() ? 3.5f : isBaby() ? 3 : 1.6f;
	}

	@Override
	protected double room() {
		return isOrca() ? 6 : 9;
	}

	@Override
	protected float beatsPerTick() {
		return (isOrca() ? 0.024f : 0.0145f) * (isBaby() ? 1.5f : 1);
	}

	@Override
	protected boolean isSocial() {
		return isOrca();
	}

	@Override
	protected boolean eatsFish() {
		return isOrca();
	}

	@Override
	protected void bite() {
		act(LUNGE, 20);
	}

	@Override
	protected float actPace(int act) {
		return act == SPY || act == FLUKE ? 0.03f : act == LUNGE ? 0.12f : 0.06f;
	}

	/** Sperm whales live deep down. */
	@Override
	protected double depth(Water w) {
		return isSperm() && random.nextInt(3) > 0 ? w.bottom() + 2 + random.nextDouble() * 3 : super.depth(w);
	}

	private void go(Stage next) {
		stage = next;
		time = 0;
	}

	@Override
	protected void frightened(ServerLevel level, net.minecraft.world.entity.Entity by) {
		if (stage != Stage.AIR) {
			go(Stage.SWIM);
		}
		super.frightened(level, by);
	}

	@Override
	protected boolean ownWay(ServerLevel level) {
		time++;
		if (spout > 0) {
			spout(level);
		}
		Water w = here();
		if (w == null) {
			if (stage != Stage.AIR) {
				go(Stage.SWIM);
			} else if (onGround()) {
				landed();
			}
			return leaping;
		}
		double over = getY() + getBbHeight() / 2 - w.surface(); // how high its middle is above the water
		switch (stage) {
			case SWIM -> {
				voice(level);
				if (isFollowing()) {
					// The others decide where to go, but everyone breathes for itself.
					if (over > -getBbHeight() && isOpen() && --breath < 0) {
						breath = 90 + random.nextInt(120);
						blow(level);
					}
					if (leapIn > 0 && --leapIn == 0) {
						leapIn = -1;
						if (-over > 4 && w.deep() > 8 && isClearAhead(level)) {
							go(Stage.RUN_UP);
						}
					}
					return false;
				}
				if (leapIn > 0) {
					leapIn--;
				}
				if (leapIn == 0 && -over > (isOrca() ? 4.5 : 7)) {
					if (isOpen() && !isCrowded(level) && isClearAhead(level)) {
						leapIn = -1;
						go(Stage.RUN_UP);
						if (isOrca()) {
							others(level).forEach(o -> ((Whale) o).leapIn(8 + random.nextInt(50)));
						}
						return true;
					}
					leapIn = 20;
				} else if (--breath < 0) {
					if (!isOpen() || isCrowded(level)) {
						breath = 120;
					} else {
						go(Stage.RISE);
						blows = isBaby() ? 2 : 3;
					}
				}
				return false;
			}
			case RISE -> {
				steer(ahead(level, w.surface() - getBbHeight() * 0.74), 1.1);
				if (over > -getBbHeight() * 0.5) {
					go(Stage.BREATHE);
				} else if (time > 500) {
					breath = 300;
					go(Stage.SWIM);
				}
			}
			case BREATHE -> {
				steer(ahead(level, w.surface() - getBbHeight() * 0.74), 0.55);
				if (time % 70 == 10 && blows-- > 0) {
					blow(level);
				} else if (blows <= 0 && time % 70 == 60) {
					breath = 1300 + random.nextInt(1500);
					if (w.deep() < 8 || isBaby()) {
						go(Stage.SWIM);
					} else if (isOrca() && (curious || random.nextInt(3) == 0)) {
						curious = false;
						go(Stage.SPY);
						act(SPY, 130);
						Deeds.near(level, blockPosition(), 48, "wild/spy_hop");
					} else {
						if (!isOrca()) {
							act(FLUKE, 80);
							Deeds.near(level, blockPosition(), 64, "wild/fluke");
						}
						go(Stage.DIVE);
						if (isOrca() || isHumpback() && random.nextInt(5) < 3) {
							leapIn = 60 + random.nextInt(200);
						}
					}
				}
			}
			case DIVE -> {
				head(0, time < 20 ? -10 : -48, 1);
				if (getY() < w.bottom() + 3 || time > 130) {
					go(Stage.SWIM);
				}
			}
			case SPY -> {
				// Stands in the water and looks around.
				speed *= 0.92;
				double v = act() == SPY ? 0.5 - over : -1.6 - over;
				setDeltaMovement(getDeltaMovement().x * 0.9, Math.clamp(v * 0.05, -0.06, 0.06), getDeltaMovement().z * 0.9);
				if (act() == SPY && time > 40) {
					setYRot(getYRot() + 0.9f);
					yBodyRot = yHeadRot = getYRot();
				}
				if (time > 200) {
					go(Stage.SWIM);
				}
			}
			case RUN_UP -> {
				steep = Math.min(steep + 3.5f, 64);
				speed = Math.min(speed + 0.022, leapSpeed());
				setDeltaMovement(Vec3.directionFromRotation(-steep, getYRot()).scale(speed));
				if (over > -getBbHeight() * 0.3) {
					leaping = true;
					act(BREACH, 200);
					go(Stage.AIR);
					splash(level, w.surface(), 0.6, WildSounds.WHALE_SPLASH);
					Deeds.near(level, blockPosition(), 64, isOrca() ? "wild/orca_leap" : "wild/breach");
				} else if (time > 110 || verticalCollision) {
					go(Stage.SWIM);
				}
			}
			case AIR -> {
				// Water runs off it.
				Vec3 f = forward().scale((random.nextDouble() - 0.5) * getBbWidth() * 2.4);
				level.sendParticles(ParticleTypes.FALLING_WATER, true, false, getX() + f.x, getY() + 0.3, getZ() + f.z, 8, 0.5, 0.3, 0.5, 0);
				level.sendParticles(ParticleTypes.SPLASH, true, false, getX() + f.x, getY(), getZ() + f.z, 6, 0.5, 0.3, 0.5, 0.1);
				if (getDeltaMovement().y < 0 && over < 0.2 || time > 140) {
					splash(level, w.surface(), 1.1, WildSounds.WHALE_SPLASH);
					landed();
				}
			}
		}
		return true;
	}

	/** Water where it will fall, with nothing in it. */
	private boolean isClearAhead(ServerLevel level) {
		Vec3 f = forward();
		for (int d = 4; d <= 24; d += 5) {
			Water w = water(level, net.minecraft.util.Mth.floor(getX() + f.x * d), net.minecraft.util.Mth.floor(getZ() + f.z * d));
			if (w == null || w.deep() < 7) {
				return false;
			}
		}
		return true;
	}

	private double leapSpeed() {
		return isOrca() ? 0.52 : 0.72;
	}

	private void landed() {
		leaping = false;
		speed = 0.25;
		steep = -35;
		stopAct();
		go(Stage.DIVE);
		time = 60;
	}

	/** Somewhere ahead at this height, or to the side when there is land. */
	private Vec3 ahead(ServerLevel level, double y) {
		for (int turn : new int[]{0, 40, -40, 80, -80, 130}) {
			Vec3 to = position().add(Vec3.directionFromRotation(0, getYRot() + turn).scale(14));
			Water w = water(level, net.minecraft.util.Mth.floor(to.x), net.minecraft.util.Mth.floor(to.z));
			if (w != null && w.deep() > getBbHeight() + 2) {
				return new Vec3(to.x, y, to.z);
			}
		}
		return position().add(forward().scale(-14));
	}

	private void blow(ServerLevel level) {
		spout = isOrca() ? 6 : 12;
		act(BLOW, 20);
		playSound(isOrca() ? WildSounds.ORCA_BLOW : WildSounds.WHALE_BLOW, 1, getVoicePitch());
		if (!isOrca()) {
			Deeds.near(level, blockPosition(), 64, "wild/blow");
		}
	}

	/** Breath and water, high above its head. That of a sperm whale goes forward. */
	private void spout(ServerLevel level) {
		spout--;
		double size = (isOrca() ? 0.5 : isHumpback() ? 0.8 : 1) * (isBaby() ? 0.5 : 1), front = getBbWidth() * (isSperm() ? 1.5 : 0.9);
		Vec3 f = forward(), at = position().add(f.x * front, getBbHeight() * 0.95, f.z * front);
		if (level.getFluidState(net.minecraft.core.BlockPos.containing(at)).is(FluidTags.WATER)) {
			at = new Vec3(at.x, here() instanceof Water w ? w.surface() + 0.1 : at.y, at.z);
		}
		for (int i = 0; i < 7; i++) {
			double up = random.nextDouble();
			level.sendParticles(ParticleTypes.CLOUD, true, false, at.x, at.y + up * 1.2 * size, at.z, 0, (random.nextGaussian() * 0.045 + (isSperm() ? f.x * 0.16 : 0)) * size, (0.25 + up * 0.45) * size, (random.nextGaussian() * 0.045 + (isSperm() ? f.z * 0.16 : 0)) * size, 1);
		}
		level.sendParticles(ParticleTypes.SPLASH, true, false, at.x, at.y, at.z, 8, 0.4 * size, 0.2, 0.4 * size, 0.3);
	}

	private void voice(ServerLevel level) {
		if (isOrca()) {
			if (random.nextInt(500) == 0) {
				say(WildSounds.ORCA_CALL);
			}
		} else if (isHumpback() ? !isBaby() && random.nextInt(360) == 0 : random.nextInt(600) == 0) {
			say(isHumpback() ? WildSounds.HUMPBACK_SONG : isSperm() ? WildSounds.SPERM_WHALE_CLICK : WildSounds.BLUE_WHALE_SONG);
			if (isHumpback()) {
				Deeds.near(level, blockPosition(), 64, "wild/whale_song");
			}
		}
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.35f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return isOrca() ? WildSounds.ORCA_CALL : WildSounds.WHALE_BLOW;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return getHurtSound(damageSources().generic());
	}
}
