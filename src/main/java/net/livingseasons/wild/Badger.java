package net.livingseasons.wild;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Badgers sleep through the day, and dig from dusk to dawn. Now and then they turn up something that someone lost. */
public class Badger extends PlainsAnimal {
	public static final int DIG = 1, SLEEP = 2, GROWL = 3;
	private static final Gait GAIT = new Gait(0.75f, 0.66f, 3.7f, 0.36f);
	public static final List<String> COATS = List.of("gray", "brown", "honey", "white");
	private static final List<Item> LOST = List.of(Items.BONE, Items.FLINT, Items.CARROT, Items.POTATO, Items.BEETROOT_SEEDS, Items.CLAY_BALL, Items.BONE, Items.STICK, Items.IRON_NUGGET, Items.GOLD_NUGGET);

	public Badger(EntityType<? extends Badger> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return beast(14, 3, 0.3, 0.2);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return land.is(BiomeTags.IS_SAVANNA) || land.is(BiomeTags.IS_JUNGLE) ? new int[]{10, 20, 68, 2} : isCold(land) ? new int[]{68, 26, 4, 2} : new int[]{58, 24, 16, 2};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.badger." + (isBaby() ? "young" : coatName()));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected double walking() {
		return 0.53;
	}

	@Override
	protected double galloping() {
		return 1.17;
	}

	@Override
	protected int patience() {
		return 90;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.SWEET_BERRIES) || stack.is(Items.BEETROOT) || stack.is(Items.HONEYCOMB);
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		boolean day = !level.isDarkOutside();
		if (getTarget() == null && !isAfraid() && tickCount % 10 == 0 && isWild() && !isBaby()) {
			Player near = intruder(level, act() == SLEEP ? 2.5 : 4.5);
			if (near != null) {
				if (act() == GROWL) {
					face = near.position();
					if (actLeft() <= 12) {
						stopAct();
						if (distanceToSqr(near) < 3 * 3) {
							setTarget(near);
						} else {
							calm = 60;
						}
					}
				} else if (calm <= 0 || act() != 0) {
					getNavigation().stop();
					stopAct();
					act(GROWL, 60);
					face = near.position();
					say(WildSounds.BADGER_GROWL);
				}
			}
		}
		if (act() == DIG) {
			BlockState soil = level.getBlockState(blockPosition().below());
			if (actLeft() % 3 == 0) {
				scatter(level);
			}
			if (actLeft() % 9 == 0) {
				soil.getSounds(level).hitSound().ifPresent(sound -> playSound(sound.value(), 0.35f, 1.3f));
			}
			if (actLeft() == 6 && isWild()) {
				finds(level, 5, LOST.get(random.nextInt(LOST.size())), "wild/badger_find");
			}
		}
		if (act() == SLEEP && !day && random.nextInt(60) == 0) {
			stopAct();
		}
		if (isFree() && onGround()) {
			if (day ? random.nextInt(50) == 0 : random.nextInt(4000) == 0) {
				act(SLEEP, 1200 + random.nextInt(2400));
				calm = 60;
			} else if (!day && random.nextInt(140) == 0) {
				dig(level);
			}
		}
	}

	/** The earth stays low and in front, by its paws. Any farther back or higher, and it looks like something else. */
	void scatter(ServerLevel level) {
		BlockParticleOption earth = new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(blockPosition().below()));
		Vec3 ahead = Vec3.directionFromRotation(0, yBodyRot);
		for (int side = -1; side < 2; side += 2) {
			Vec3 at = before(0.72, 0.02).add(ahead.z * side * 0.2, 0, -ahead.x * side * 0.2);
			level.sendParticles(earth, at.x, at.y, at.z, 0, ahead.z * side * 0.3, -0.1, -ahead.x * side * 0.3, 1);
		}
	}

	boolean dig(ServerLevel level) {
		if (!level.getBlockState(blockPosition().below()).is(BlockTags.SUBSTRATE_OVERWORLD)) {
			return false;
		}
		act(DIG, 70 + random.nextInt(60));
		calm = 60 + random.nextInt(100);
		say(WildSounds.BADGER_SNUFFLE);
		return true;
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && target instanceof Player) {
			calmDown(120);
		}
		return hit;
	}

	@Override
	protected float actPace(int act) {
		return act == SLEEP ? 0.045f : 0.13f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return act() == SLEEP || act() == GROWL ? null : WildSounds.BADGER_SNUFFLE;
	}

	@Override
	protected void playEatingSound() {
		playSound(WildSounds.BADGER_EAT, 1, 1);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.BADGER_GROWL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.BADGER_GROWL;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.5f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.WOLF_STEP, 0.12f, 0.8f);
	}
}
