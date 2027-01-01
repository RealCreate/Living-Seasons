package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Toucans hop and glide from tree to tree in the jungle, croak at each other, and throw every berry into the air before they eat it. */
public class Toucan extends WildBird {
	public static final int TOSS = 1, CALL = 2;
	private static final int TOSSING = 24;
	private static final Gait GAIT = new Gait(0.5f, 0.4f);
	public static final List<String> COATS = List.of("toco", "rainbow", "chestnut", "red");

	private int rest = 200 + random.nextInt(600);

	public Toucan(EntityType<? extends Toucan> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, 0.12);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{38, 30, 17, 15};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.toucan." + coatName());
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new BreedGoal(this, 1));
		goalSelector.addGoal(4, new TemptGoal(this, 1.2, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.1));
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.MELON_SLICE) || stack.is(Items.SWEET_BERRIES) || stack.is(Items.GLOW_BERRIES);
	}

	@Override
	protected double cruisingPace() {
		return 0.36;
	}

	@Override
	protected float beatsPerTick() {
		return 0.325f;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (isFlying()) {
			if (!hasGoal() && off == null) {
				lost(level);
			}
			return;
		}
		if ((tickCount + getId()) % 5 == 0 && isWild()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 8, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 2.5 : WildAnimals.isLoud(near) ? 8 : 4.5) && !isFood(near.getMainHandItem())) {
				lost(level);
				return;
			}
		}
		if (isInWater() || !onGround() && getDeltaMovement().y < -0.25) {
			lost(level);
			return;
		}
		if (act() == TOSS && TOSSING - actLeft() == 7) {
			Vec3 at = position().add(Vec3.directionFromRotation(0, yHeadRot).scale(0.25)).add(0, 0.75, 0);
			level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.SWEET_BERRIES), at.x, at.y, at.z, 0, 0, 1, 0, 0.16);
			Deeds.near(level, blockPosition(), 20, "wild/toucan_toss");
		} else if (act() == CALL && actLeft() % 34 == 20) {
			say(WildSounds.TOUCAN_CALL);
		}
		if (act() == 0 && calm <= 0 && !level.isDarkOutside()) {
			if (random.nextInt(260) == 0) {
				act(TOSS, TOSSING);
				calm = 60;
			} else if (random.nextInt(500) == 0) {
				call();
				level.getEntitiesOfClass(Toucan.class, around(16, 10), t -> t != this && t.act() == 0 && !t.isFlying() && random.nextBoolean()).forEach(Toucan::call);
			}
		}
		if (--rest <= 0 && !isLeashed() && act() == 0) {
			rest = 300 + random.nextInt(900);
			if (!level.isDarkOutside() && !isInLove() && (isWild() || !level.canSeeSky(blockPosition()) || random.nextInt(4) == 0)) {
				lost(level);
			}
		}
	}

	private void call() {
		act(CALL, 68);
		calm = 100;
	}

	@Override
	protected void actEnded(int act) {
		if (act == TOSS) {
			playSound(SoundEvents.FOX_EAT, 0.3f, 1.5f);
		}
	}

	/** Up in another tree. */
	@Override
	protected void lost(ServerLevel level) {
		Vec3 best = null;
		for (int i = 0; i < 5; i++) {
			Vec3 to = perch(5, 20, true);
			if (to != null) {
				best = to;
				if (level.getBlockState(BlockPos.containing(to).below()).is(BlockTags.LEAVES)) {
					break;
				}
			}
		}
		if (best != null) {
			flyTo(best, cruisingPace(), true);
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			lost(level);
		}
	}

	@Override
	protected float actPace(int act) {
		return act == TOSS ? 0.5f : 0.16f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.TOUCAN_CALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.TOUCAN_CALL;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.4f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
