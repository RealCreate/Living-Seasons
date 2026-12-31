package net.livingseasons.bosses;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Spring. It lowers its antlers and charges: lead it into a standing stone and it is stunned. Thorns grow in lines and rings,
 * and flowers feed it until someone cuts them down.
 */
public class ThornStag extends SeasonBoss {
	public static final int CHARGE = OWN, THORNS = OWN + 1, BLOOM = OWN + 2, STAMP = OWN + 3;
	private static final int PAW = 28;
	private final Set<UUID> rammed = new HashSet<>();
	private int runs;

	public ThornStag(EntityType<? extends ThornStag> type, Level level) {
		super(type, level, BossKind.THORN_STAG);
	}

	@Override
	protected int choose(ServerPlayer target, double far) {
		if (getHealth() < getMaxHealth() * 0.8f && random.nextInt(4) == 0) {
			return pick(BLOOM, THORNS);
		}
		runs = stage();
		return far < 6 ? pick(STAMP, STAMP, CHARGE, THORNS) : pick(CHARGE, CHARGE, THORNS);
	}

	@Override
	protected void act(ServerLevel level, int act, @Nullable ServerPlayer target) {
		switch (act) {
			case CHARGE -> charge(level, target);
			case THORNS -> {
				if (time == 12) {
					playSound(SoundEvents.CREAKING_ATTACK, 4, 0.5f);
					for (ServerPlayer p : players()) {
						line(p.position().subtract(position()), 3 + stage());
						// A ring of thorns around each player leaves one way out.
						double gap = random.nextDouble() * Mth.TWO_PI;
						for (int i = 0; i < 11; i++) {
							double a = gap + 0.9 + i * (Mth.TWO_PI - 1.8) / 10;
							mark(floor(p.position().add(Math.cos(a) * 4.2, 0, Math.sin(a) * 4.2)), 1.1, 0, 26, 7, BossProp.Kind.THORN);
						}
						mark(floor(p.position()), 2, 12, 34, 9, BossProp.Kind.THORN);
					}
				}
				if (time > 60) {
					end();
				}
			}
			case BLOOM -> {
				if (time == 20) {
					say(players(), "livingseasons.boss.thorn_stag.bloom");
					int n = 2 + stage() + players().size() / 2;
					double from = random.nextDouble() * Mth.TWO_PI;
					for (int i = 0; i < n; i++) {
						double a = from + i * Mth.TWO_PI / n;
						BossProp.add(this, BossProp.Kind.FLOWER, floor(middle().add(Math.cos(a) * 11, 0, Math.sin(a) * 11)), 25, 1);
					}
				}
				if (time > 50) {
					end();
				}
			}
			case STAMP -> {
				if (time == 20) {
					playSound(SoundEvents.RAVAGER_STEP, 4, 0.5f);
					Vec3 at = position().add(ahead().scale(2.5));
					mark(floor(at), 4, 0, 1, 10);
					wave(floor(at), 2, 8);
				}
				if (time > 38) {
					end();
				}
			}
			default -> end();
		}
	}

	private void charge(ServerLevel level, @Nullable ServerPlayer target) {
		if (time < PAW) {
			if (target != null && time < PAW - 7) {
				face(target.position(), 14);
			}
			if (time % 8 == 1) {
				playSound(SoundEvents.CREAKING_ATTACK, 3, 0.6f);
			}
			Vec3 at = position().add(ahead().scale(2 + time * 0.8));
			level.sendParticles(ParticleTypes.CHERRY_LEAVES, true, true, at.x, at.y + 0.3, at.z, 5, 0.6, 0.1, 0.6, 0);
			rammed.clear();
			return;
		}
		if (time == PAW) {
			playSound(voice(), 5, 0.8f);
		}
		if (time < PAW + 26) {
			Vec3 run = ahead().scale(1.05);
			setDeltaMovement(run.x, getDeltaMovement().y, run.z);
			if (time % 4 == 0) {
				playSound(SoundEvents.HORSE_GALLOP, 3, 0.5f);
				if (stage() > 0) {
					mark(floor(position()), 1.4, 6, 20, 6, BossProp.Kind.THORN);
				}
			}
			for (ServerPlayer p : players()) {
				if (getBoundingBox().inflate(0.8, 0, 0.8).intersects(p.getBoundingBox()) && rammed.add(p.getUUID()) && hurt(level, p, 14)) {
					push(p, run.x + (p.getX() - getX()) * 0.3, run.z + (p.getZ() - getZ()) * 0.3, 1.4, 0.8);
				}
			}
			Vec3 m = middle();
			if (horizontalCollision && time > PAW + 2) {
				burst(level, position().add(ahead().scale(2)), 2);
				stun(80);
				say(players(), "livingseasons.boss.thorn_stag.stunned");
			} else if (Math.hypot(getX() + run.x - m.x, getZ() + run.z - m.z) > ARENA - 5) {
				time = PAW + 26;
			}
			return;
		}
		setDeltaMovement(getDeltaMovement().multiply(0.6, 1, 0.6));
		if (time > PAW + 38) {
			if (runs-- > 0 && target != null) {
				time = 10;
			} else {
				end();
			}
		}
	}

	private void line(Vec3 to, int lines) {
		double a = Math.atan2(to.z, to.x);
		for (int l = 0; l < lines; l++) {
			double turn = a + (l - (lines - 1) / 2.0) * 0.4;
			for (int i = 0; i < 9; i++) {
				double far = 3.5 + i * 2.2;
				mark(floor(position().add(Math.cos(turn) * far, 0, Math.sin(turn) * far)), 1.3, i * 2, 20, 8, BossProp.Kind.THORN);
			}
		}
	}

	@Override
	void drink(ServerLevel level, BossProp flower) {
		heal(getMaxHealth() * 0.004f);
		Vec3 from = flower.position().add(0, 1.4, 0), to = position().add(0, 3, 0).subtract(from);
		for (int i = 0; i < 8; i++) {
			Vec3 at = from.add(to.scale(i / 8.0));
			level.sendParticles(i % 2 == 0 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.CHERRY_LEAVES, true, true, at.x, at.y, at.z, 1, 0.1, 0.1, 0.1, 0);
		}
	}

	@Override
	protected void always(ServerLevel level, List<ServerPlayer> players) {
		if (tickCount % 8 == 0) {
			level.sendParticles(ParticleTypes.CHERRY_LEAVES, getX(), getY() + 6, getZ(), 2, 1.5, 0.8, 1.5, 0);
		}
	}

	@Override
	protected void touch(ServerPlayer p) {
		p.addEffect(new MobEffectInstance(MobEffects.POISON, 50 + 20 * stage()));
	}

	@Override
	protected SoundEvent voice() {
		return SoundEvents.RAVAGER_ROAR;
	}

	@Override
	protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
		return SoundEvents.CREAKING_SWAY;
	}
}
