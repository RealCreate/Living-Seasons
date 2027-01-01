package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Elephants live in herds with their calves between them. They pull up grass with the trunk, shower themselves at the water, and
 * spread their ears and trumpet at whoever comes too close to a calf. After that they come.
 */
public class Elephant extends PlainsAnimal {
	public static final int EAT = 1, SPRAY = 2, TRUMPET = 3, THREAT = 4, REACH = 5;
	public static final int BULL = 0, COW = 1;
	private static final Gait GAIT = new Gait(1.3f, 1.7f, 5, 0.78f);
	public static final List<String> COATS = List.of("gray", "dusty", "dark", "white");

	public Elephant(EntityType<? extends Elephant> type, Level level) {
		super(type, level);
		setPathfindingMalus(PathType.WATER, 2);
	}

	static AttributeSupplier.Builder attributes() {
		return beast(80, 10, 2, 1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{52, 28, 19, 1};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.elephant." + (isBaby() ? "young" : kind()) + (isRare() ? ".white" : ""));
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(2);
	}

	@Override
	protected double walking() {
		return 0.7;
	}

	@Override
	protected double galloping() {
		return 1.36;
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.addGoal(6, new Visit(700) {
			@Override
			protected Vec3 @Nullable [] find(ServerLevel level) {
				return bank(level, 3);
			}

			@Override
			protected void there() {
				act(SPRAY, 110);
				calm = 200;
			}
		});
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.MELON_SLICE) || stack.is(Items.SUGAR_CANE);
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (getTarget() == null && !isBaby() && isWild() && tickCount % 10 == 0 && (act() == THREAT || calm <= 0)) {
			Player near = intruder(level, 7);
			if (near != null && others(Elephant.class, 9).stream().anyMatch(Elephant::isBaby)) {
				if (act() != THREAT) {
					getNavigation().stop();
					act(THREAT, 70);
					say(WildSounds.ELEPHANT_TRUMPET);
				} else if (actLeft() <= 20 && distanceToSqr(near) < 6 * 6) {
					stopAct();
					setTarget(near);
					Deeds.near(level, blockPosition(), 12, "wild/elephant_charge");
				}
				face = near.position();
			}
		}
		if (act() == SPRAY) {
			shower(level);
		} else if (act() == TRUMPET && actLeft() == 52) {
			say(WildSounds.ELEPHANT_TRUMPET);
			Deeds.near(level, blockPosition(), 32, "wild/trumpet");
		} else if (act() == EAT && actLeft() % 50 == 10) {
			level.getBlockState(blockPosition().below()).getSounds(level).hitSound().ifPresent(sound -> playSound(sound.value(), 0.5f, 0.7f));
			playEatingSound();
		}
		if (isFree()) {
			if (random.nextInt(1400) == 0) {
				act(TRUMPET, 70);
				calm = 200;
			} else if (random.nextInt(90) == 0) {
				act(random.nextInt(3) == 0 ? REACH : EAT, 100 + random.nextInt(160));
				calm = 40 + random.nextInt(100);
			}
		}
	}

	/** Water out of the tip of the trunk, in a bow over its head and onto its back. Nobody burns below that. */
	private void shower(ServerLevel level) {
		int now = 110 - actLeft();
		if (now == 30) {
			say(WildSounds.ELEPHANT_SPRAY);
			Deeds.near(level, blockPosition(), 24, "wild/elephant_shower");
		}
		if (now >= 30 && now < 74) {
			// Where the tip is in that pose.
			double size = size() * (kind() == BULL ? 1 : 0.853), far = 3.75 * size;
			Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot), tip = position().add(ahead.scale(far)).add(0, 4.45 * size, 0);
			double reached = Math.min(1, (now - 29) / 9.0);
			for (int i = 0; i < 14; i++) {
				double s = Math.pow(random.nextDouble(), 1.4) * reached, wide = 0.04 + 0.3 * s;
				Vec3 at = tip.add(ahead.scale(-far * 1.05 * s)).add(random.nextGaussian() * wide, 2.5 * s - 4.1 * s * s, random.nextGaussian() * wide);
				level.sendParticles(i % 3 == 0 ? ParticleTypes.FALLING_WATER : ParticleTypes.SPLASH, at.x, at.y, at.z, 1, 0, 0, 0, 0);
			}
			if (now % 10 == 0) {
				level.getEntitiesOfClass(LivingEntity.class, around(2.5, 1), Entity::isOnFire).forEach(Entity::clearFire);
			}
		}
	}

	@Override
	protected float actPace(int act) {
		return act == EAT || act == REACH ? 0.05f : 0.1f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return WildSounds.ELEPHANT_RUMBLE;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.ELEPHANT_TRUMPET;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.ELEPHANT_TRUMPET;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.45f : kind() == BULL ? 0.92f : 1.05f) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.CAMEL_STEP, isBaby() ? 0.3f : 0.7f, isBaby() ? 0.8f : 0.5f);
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.CAMEL_EAT, 0.6f, 0.7f);
	}
}
