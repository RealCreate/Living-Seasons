package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/** Raccoons wash their dinner before they eat it, stand up to see who comes, and take whatever snack a player drops. */
public class Raccoon extends PlainsAnimal {
	public static final int WASH = 1, EAT = 2, UP = 3;
	private static final Gait GAIT = new Gait(0.9f, 0.72f, 4.6f, 0.38f);
	public static final List<String> COATS = List.of("gray", "dark", "red", "white");

	public Raccoon(EntityType<? extends Raccoon> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return beast(10, 2, 0, 0);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{62, 24, 12, 2};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.raccoon." + (isBaby() ? "young" : coatName()));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected double walking() {
		return 0.58;
	}

	@Override
	protected double galloping() {
		return 1.3;
	}

	@Override
	protected boolean isBrave() {
		return false;
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.addGoal(4, new Snack());
		goalSelector.addGoal(6, new Wash());
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.SWEET_BERRIES) || stack.is(Items.APPLE) || stack.is(Items.COD) || stack.is(Items.EGG);
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (tickCount % 8 == getId() % 8 && isWild() && !isAfraid()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 11, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && !isFood(near.getMainHandItem())) {
				double far = distanceToSqr(near);
				if (far < Mth.square(near.isDiscrete() ? 1.5 : WildAnimals.isLoud(near) ? 8 : 2.8)) {
					say(random.nextInt(3) == 0 ? WildSounds.RACCOON_HISS : WildSounds.RACCOON_CHITTER);
					alarm(level, near.position(), 10);
					return;
				} else if (act() == 0 && calm <= 0 && !isBaby() && hasLineOfSight(near)) {
					getNavigation().stop();
					act(UP, 60 + random.nextInt(50));
					calm = 160;
					face = near.position();
				}
			}
		}
		if (act() == WASH) {
			if (actLeft() % 12 == 0 && face != null) {
				Vec3 at = before(0.9, 0);
				level.sendParticles(ParticleTypes.SPLASH, at.x, Math.min(at.y, face.y + 0.45), at.z, 4, 0.12, 0.02, 0.12, 0.05);
				playSound(SoundEvents.GENERIC_SWIM, 0.12f, 1.6f);
			}
			if (actLeft() == 1) {
				Vec3 water = face;
				stopAct();
				eat();
				face = water;
				Deeds.near(level, blockPosition(), 20, "wild/raccoon_wash");
			}
		} else if (act() == EAT && actLeft() % 30 == 12) {
			playSound(SoundEvents.FOX_EAT, 0.35f, 1.4f);
		}
		if (isFree() && !isBaby() && random.nextInt(900) == 0) {
			act(UP, 70);
			calm = 120;
		}
	}

	private void eat() {
		act(EAT, 130);
		calm = 100;
	}

	@Override
	protected float actPace(int act) {
		return act == UP ? 0.12f : 0.1f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return random.nextInt(2) == 0 ? WildSounds.RACCOON_CHITTER : null;
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.FOX_EAT, 0.5f, 1.3f);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.RACCOON_HISS;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.RACCOON_HISS;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.35f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.WOLF_STEP, 0.1f, 1);
	}

	/** Down to the water with its dinner. */
	private final class Wash extends Visit {
		Wash() {
			super(700);
		}

		@Override
		protected Vec3 @Nullable [] find(ServerLevel level) {
			return bank(level, 0.95);
		}

		@Override
		protected void there() {
			act(WASH, 100);
		}
	}

	/** Only what a player threw there. What lies on a farm or comes out of a chest is none of its business. */
	private final class Snack extends Visit {
		private @Nullable ItemEntity snack;

		Snack() {
			super(30);
		}

		@Override
		protected Vec3 @Nullable [] find(ServerLevel level) {
			snack = level.getEntitiesOfClass(ItemEntity.class, around(9, 3), i -> i.onGround() && i.getOwner() instanceof Player && i.getItem().has(DataComponents.FOOD) && hasLineOfSight(i)).stream()
				.min(Comparator.comparingDouble(Raccoon.this::distanceToSqr)).orElse(null);
			return snack == null ? null : new Vec3[]{snack.position(), snack.position()};
		}

		@Override
		protected void there() {
			if (snack != null && snack.isAlive() && level() instanceof ServerLevel level) {
				ItemStack rest = snack.getItem().copy();
				rest.shrink(1);
				if (rest.isEmpty()) {
					snack.discard();
				} else {
					snack.setItem(rest);
				}
				eat();
				Deeds.near(level, blockPosition(), 16, "wild/raccoon_snack");
			}
			snack = null;
		}
	}
}
