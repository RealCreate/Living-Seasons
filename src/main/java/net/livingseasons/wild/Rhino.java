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
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Rhinos see badly and take no chances: whoever walks up to one is charged. It scrapes the ground before. On tiptoe one gets close. */
public class Rhino extends PlainsAnimal {
	public static final int GRAZE = 1, PAW = 2;
	private static final Gait GAIT = new Gait(1.1f, 1.2f, 7, 0.5f);
	public static final List<String> COATS = List.of("gray", "dark", "mud", "white");

	public Rhino(EntityType<? extends Rhino> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return beast(60, 9, 2.2, 0.9);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{44, 26, 28, 2};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.rhino." + (isBaby() ? "young" : "old") + (isRare() ? ".white" : ""));
	}

	@Override
	protected double walking() {
		return 0.64;
	}

	@Override
	protected double galloping() {
		return 1.6;
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected int patience() {
		return 110;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.WHEAT) || stack.is(Items.HAY_BLOCK);
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (getTarget() == null && !isBaby() && isWild() && tickCount % 10 == 0 && (act() == PAW || calm <= 0)) {
			Player near = intruder(level, 11);
			if (near != null) {
				if (act() != PAW) {
					getNavigation().stop();
					stopAct();
					act(PAW, 70);
					say(WildSounds.RHINO_SNORT);
				} else if (actLeft() <= 20) {
					stopAct();
					setTarget(near);
					say(WildSounds.RHINO_SNORT);
					Deeds.near(level, blockPosition(), 14, "wild/rhino_charge");
					return;
				}
				face = near.position();
			}
		}
		if (act() == PAW && actLeft() % 22 == 4) { // the pose scrapes at the same pace
			BlockState ground = level.getBlockState(blockPosition().below());
			if (!ground.isAir()) {
				Vec3 at = before(0.7, 0.1);
				level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y, at.z, 14, 0.25, 0.05, 0.25, 0.05);
				ground.getSounds(level).hitSound().ifPresent(sound -> playSound(sound.value(), 0.6f, 0.6f));
			}
		}
		if (getTarget() != null && tickCount % 3 == 0 && getDeltaMovement().horizontalDistanceSqr() > 0.03) {
			level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.1, getZ(), 1, 0.5, 0.05, 0.5, 0.01);
		}
		if (isFree() && random.nextInt(80) == 0) {
			act(GRAZE, 140 + random.nextInt(260));
			calm = 40 + random.nextInt(100);
		}
	}

	/** One blow is enough, and then it has forgotten what this was about. */
	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit) {
			calmDown(200);
		}
		return hit;
	}

	@Override
	protected float actPace(int act) {
		return act == GRAZE ? 0.055f : 0.12f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return random.nextInt(2) == 0 ? WildSounds.RHINO_CALL : null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.RHINO_CALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.RHINO_CALL;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.45f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.CAMEL_STEP, isBaby() ? 0.25f : 0.5f, 0.6f);
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.HORSE_EAT, 0.6f, 0.7f);
	}
}
