package net.livingseasons.bosses;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Winter. The ground shakes under her, ice falls and breaks out of the ground, and her blizzard freezes everyone who does not
 * stand by a fire. The campfires of the circle keep warm, and so does any other fire.
 */
public class FrostMatriarch extends SeasonBoss {
	public static final int STOMP = OWN, TUSKS = OWN + 1, ICICLES = OWN + 2, BLIZZARD = OWN + 3;
	private static final int STORM = 220;

	public FrostMatriarch(EntityType<? extends FrostMatriarch> type, Level level) {
		super(type, level, BossKind.FROST_MATRIARCH);
	}

	@Override
	protected int choose(ServerPlayer target, double far) {
		if (stage() > 0 && random.nextInt(4) == 0) {
			return pick(BLIZZARD, ICICLES);
		}
		return far < 8 ? pick(TUSKS, TUSKS, STOMP, ICICLES) : pick(ICICLES, STOMP, ICICLES);
	}

	@Override
	protected void act(ServerLevel level, int act, @Nullable ServerPlayer target) {
		switch (act) {
			case STOMP -> {
				// Up on her hind legs, and down.
				if (time % 32 == 26) {
					playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 6, 0.4f);
					Vec3 at = floor(position().add(ahead().scale(3)));
					mark(at, 4.5, 0, 1, 12);
					wave(at, 1, 9);
				}
				if (time > 32 * (1 + stage()) + 10) {
					end();
				}
			}
			case TUSKS -> {
				if (target != null && time < 18) {
					face(target.position(), 10);
				}
				if (time == 25) {
					Vec3 step = ahead().scale(0.9);
					setDeltaMovement(step.x, 0.1, step.z);
				}
				if (time == 28 || time == 50 && stage() > 1) {
					playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 5, 0.4f);
					sweep(level, 9.5, 130, 13, 1);
					Vec3 at = position().add(ahead().scale(5));
					level.sendParticles(ParticleTypes.SNOWFLAKE, true, true, at.x, at.y + 1.5, at.z, 60, 2, 1, 2, 0.15);
				}
				if (time > 44 + (stage() > 1 ? 22 : 0)) {
					end();
				}
			}
			case ICICLES -> {
				if (time == 10) {
					playSound(voice(), 5, 0.9f);
				}
				if (time >= 10 && time < 58 && time % (8 - 2 * stage()) == 0) {
					for (ServerPlayer p : players()) {
						Vec3 v = p.getDeltaMovement();
						mark(floor(p.position().add(v.x * 10 + random.nextGaussian() * 1.5, 0, v.z * 10 + random.nextGaussian() * 1.5)), 2, 0, 26, 9, BossProp.Kind.ICICLE);
					}
				}
				if (time == 30) {
					for (ServerPlayer p : players()) {
						Vec3 to = p.position().subtract(position());
						double a = Math.atan2(to.z, to.x);
						for (int i = 0; i < 9; i++) {
							double far = 5 + i * 2;
							mark(floor(position().add(Math.cos(a) * far, 0, Math.sin(a) * far)), 1.4, i * 2, 20, 9, BossProp.Kind.ICE_SPIKE);
						}
					}
				}
				if (time > 76) {
					end();
				}
			}
			case BLIZZARD -> blizzard(level);
			default -> end();
		}
	}

	private void blizzard(ServerLevel level) {
		if (time == 1) {
			say(players(), "livingseasons.boss.frost_matriarch.blizzard");
			playSound(voice(), 8, 0.5f);
		}
		Vec3 m = middle();
		for (int i = 0; i < 26; i++) {
			double a = random.nextDouble() * Mth.TWO_PI, r = Math.sqrt(random.nextDouble()) * 26;
			fling(level, i % 4 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SNOWFLAKE, m.add(Math.cos(a) * r, 0.5 + 7 * random.nextDouble(), Math.sin(a) * r), 1, -0.15, 0.4, 0.9);
		}
		level.sendParticles(ParticleTypes.SNOWFLAKE, true, true, m.x, m.y + 5, m.z, 90, 13, 3.5, 13, 0.12);
		level.sendParticles(ParticleTypes.WHITE_ASH, true, true, m.x, m.y + 4, m.z, 120, 14, 4, 14, 0.3);
		if (time % 25 == 0) {
			playSound(SoundEvents.ELYTRA_FLYING, 1.2f, 0.5f);
		}
		for (ServerPlayer p : players()) {
			boolean warm = time % 10 == 0 ? byFire(level, p) : p.getTicksFrozen() < p.getTicksRequiredToFreeze() / 2;
			if (time % 10 == 0) {
				if (warm) {
					p.setTicksFrozen(Math.max(0, p.getTicksFrozen() - 60));
				} else {
					p.setTicksFrozen(Math.min(p.getTicksRequiredToFreeze() + 60, p.getTicksFrozen() + 45));
					if (p.isFullyFrozen() && time > 60) {
						hurt(level, p, 4);
					}
				}
			}
		}
		if (time > STORM) {
			players().stream().filter(p -> !p.isFullyFrozen()).forEach(p -> Deeds.event(p, "boss_trick", kind.id, 1));
			end();
		}
	}

	/** Whether something that burns is close. */
	static boolean byFire(ServerLevel level, ServerPlayer p) {
		for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-4, -2, -4), p.blockPosition().offset(4, 2, 4))) {
			BlockState state = level.getBlockState(pos);
			if (CampfireBlock.isLitCampfire(state) || state.is(BlockTags.FIRE)) {
				return true;
			}
		}
		return false;
	}

	@Override
	protected void always(ServerLevel level, List<ServerPlayer> players) {
		if (tickCount % 4 == 0) {
			level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(0.7), getZ(), 3, 1.8, 1.5, 1.8, 0.02);
		}
	}

	@Override
	protected void touch(ServerPlayer p) {
		p.setTicksFrozen(Math.min(p.getTicksRequiredToFreeze() + 40, p.getTicksFrozen() + 70));
		p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, stage() > 0 ? 1 : 0));
	}

	@Override
	protected SoundEvent voice() {
		return SoundEvents.RAVAGER_ROAR;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PLAYER_HURT_FREEZE;
	}
}
