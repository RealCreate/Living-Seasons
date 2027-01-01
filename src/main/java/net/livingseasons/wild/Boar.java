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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Wild boars plough through the ground with their snouts and bathe in mud. Nobody gets close to the young ones. */
public class Boar extends PlainsAnimal {
	public static final int ROOT = 1, THREAT = 2, WALLOW = 3;
	public static final int MALE = 0, SOW = 1;
	private static final Gait GAIT = new Gait(1, 0.78f, 6.5f, 0.38f);
	public static final List<String> COATS = List.of("brown", "dark", "red", "spotted");

	public Boar(EntityType<? extends Boar> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return beast(24, 5, 1.2, 0.5);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{58, 24, 13, 5};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.boar." + (isBaby() ? "young" : kind()) + (coatName().equals("spotted") ? ".spotted" : ""));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(2);
	}

	@Override
	protected double walking() {
		return 0.61;
	}

	@Override
	protected double galloping() {
		return 1.56;
	}

	@Override
	protected int patience() {
		return 100;
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.addGoal(6, new Wallow());
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.POTATO) || stack.is(Items.BEETROOT) || stack.is(Items.APPLE) || stack.is(Items.BROWN_MUSHROOM);
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (getTarget() == null && !isBaby() && isWild() && tickCount % 10 == 0 && (act() == THREAT || calm <= 0)) {
			boolean young = !others(Boar.class, 12).stream().filter(Boar::isBaby).toList().isEmpty();
			Player near = intruder(level, young ? 8 : 4.5);
			if (near != null) {
				if (act() != THREAT) {
					getNavigation().stop();
					stopAct();
					act(THREAT, 60);
					say(WildSounds.BOAR_GRUNT);
				} else if (actLeft() <= 20) {
					stopAct();
					setTarget(near);
					say(WildSounds.BOAR_SQUEAL);
					Deeds.near(level, blockPosition(), 14, "wild/boar_charge");
					return;
				}
				face = near.position();
			}
		}
		if (act() == ROOT) {
			BlockState soil = level.getBlockState(blockPosition().below());
			if (actLeft() % 25 == 8 && !soil.isAir()) {
				Vec3 at = before(0.95, 0.1);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, soil), at.x, at.y, at.z, 12, 0.15, 0.05, 0.15, 0.1);
				soil.getSounds(level).hitSound().ifPresent(sound -> playSound(sound.value(), 0.5f, 0.8f));
				if (random.nextInt(3) == 0) {
					say(isBaby() ? WildSounds.BOARLET_SQUEAK : WildSounds.BOAR_GRUNT);
				}
			}
			if (actLeft() == 6 && isWild() && !isBaby()) {
				finds(level, 7, random.nextInt(3) == 0 ? Items.RED_MUSHROOM : Items.BROWN_MUSHROOM, "wild/boar_find");
			}
		} else if (act() == WALLOW && actLeft() % 8 == 0) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), getX(), getY() + 0.25, getZ(), 10, 0.45, 0.1, 0.45, 0.1);
			if (actLeft() % 24 == 0) {
				playSound(SoundEvents.HONEY_BLOCK_SLIDE, 0.3f, 1.2f);
			}
		}
		if (isFree() && random.nextInt(90) == 0 && level.getBlockState(blockPosition().below()).is(BlockTags.SUBSTRATE_OVERWORLD)) {
			root();
		}
	}

	void root() {
		act(ROOT, 125 + 25 * random.nextInt(6));
		calm = 50 + random.nextInt(120);
	}

	/** One blow is enough. */
	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit) {
			calmDown(160);
		}
		return hit;
	}

	@Override
	protected float actPace(int act) {
		return act == WALLOW ? 0.07f : 0.12f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return isBaby() ? WildSounds.BOARLET_SQUEAK : WildSounds.BOAR_GRUNT;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 320;
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.FOX_EAT, 0.6f, 0.6f);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.BOAR_SQUEAL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.BOAR_SQUEAL;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.5f : kind() == MALE ? 0.94f : 1.06f) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.PIG_STEP, 0.15f, 0.85f);
	}

	/** A bath in the mud by the water. */
	private final class Wallow extends Visit {
		Wallow() {
			super(1600);
		}

		@Override
		protected Vec3 @Nullable [] find(ServerLevel level) {
			return bank(level, 1.6);
		}

		@Override
		protected void there() {
			act(WALLOW, 180 + random.nextInt(160));
			calm = 200;
			Deeds.near(getServerLevel(Boar.this), blockPosition(), 24, "wild/boar_wallow");
		}
	}
}
