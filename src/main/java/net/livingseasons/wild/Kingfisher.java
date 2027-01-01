package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Kingfishers sit on a branch over the water, dive in headfirst, and beat the fish on the branch before they eat it. */
public class Kingfisher extends WildBird {
	public static final int BEAT = 1, FISH = 1;
	private static final Gait GAIT = new Gait(0.5f, 0.4f);
	public static final List<String> COATS = List.of("blue", "belted", "ruddy");

	/** Where it sits, the place in the air from which it dives, and where it goes in. */
	private @Nullable Vec3 branch, above, dive;
	private int rest = 100 + random.nextInt(400), diving;

	public Kingfisher(EntityType<? extends Kingfisher> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 5).add(Attributes.MOVEMENT_SPEED, 0.12);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{35, 60, 5} : land.is(BiomeTags.IS_JUNGLE) ? new int[]{25, 5, 70} : new int[]{60, 20, 20};
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.kingfisher." + coatName());
	}

	@Override
	public boolean hasFish() {
		return kind() == FISH;
	}

	@Override
	protected double cruisingPace() {
		return 0.5;
	}

	@Override
	protected float beatsPerTick() {
		return 0.42f;
	}

	@Override
	protected float restless() {
		return 1;
	}

	@Override
	protected void live(ServerLevel level) {
		if (dive != null) {
			plunge(level);
			return;
		}
		super.live(level);
		if (isFlying()) {
			if (!hasGoal() && off == null) {
				lost(level);
			}
			return;
		}
		if ((tickCount + getId()) % 5 == 0 && isWild()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 8, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 2.5 : WildAnimals.isLoud(near) ? 8 : 5)) {
				say(WildSounds.KINGFISHER_CALL);
				lost(level);
				return;
			}
		}
		if (isInWater() || !onGround() && getDeltaMovement().y < -0.25) {
			lost(level);
			return;
		}
		if (random.nextInt(700) == 0) {
			say(WildSounds.KINGFISHER_CALL);
		}
		if (--rest <= 0) {
			rest = 160 + random.nextInt(400);
			Vec3 water = level.isDarkOutside() || hasFish() ? null : water(level);
			if (water != null) {
				branch = position();
				dive = water;
				above = above(water);
				diving = 0;
				setFlying(true);
			} else if (!level.isDarkOutside()) {
				lost(level);
			}
		}
	}

	/** Water below within reach of a dive. */
	private @Nullable Vec3 water(ServerLevel level) {
		for (int i = 0; i < 40; i++) {
			int x = getBlockX() + random.nextInt(17) - 8, z = getBlockZ() + random.nextInt(17) - 8;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int y = top(level, x, z);
			Vec3 at = new Vec3(x + 0.5, y - 0.4, z + 0.5);
			double flat = at.subtract(position()).horizontalDistance();
			if (level.getFluidState(new BlockPos(x, y - 1, z)).is(FluidTags.WATER) && getY() - y > 0.5 && getY() - y < 14 && flat > 1.5 && flat < (getY() - y) * 2.5 + 2
				&& isFree(level, getEyePosition(), above(at)) && isFree(level, above(at), at.add(0, 0.5, 0))) {
				return at;
			}
		}
		return null;
	}

	private Vec3 above(Vec3 water) {
		return new Vec3(water.x, Math.max(getY() + 0.7, water.y + 2.5), water.z);
	}

	private boolean isFree(ServerLevel level, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
	}

	private void plunge(ServerLevel level) {
		diving++;
		if (isInWater() || diving > 50) {
			dive = null;
			if (isInWater()) {
				playSound(SoundEvents.GENERIC_SPLASH, 0.3f, 1.7f);
				level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.5, getZ(), 16, 0.15, 0.05, 0.15, 0.15);
				if (random.nextInt(3) != 0) {
					setKind(FISH);
				}
				Deeds.near(level, blockPosition(), 20, "wild/kingfisher_dive");
			}
			setDeltaMovement(0, 0.25, 0);
			if (branch != null) {
				flyTo(branch, 0.34, true);
			} else {
				lost(level);
			}
			return;
		}
		Vec3 v = getDeltaMovement();
		if (above != null) { // out over the water first
			Vec3 to = above.subtract(position());
			if (to.horizontalDistance() < 0.7) {
				above = null;
				diving = 0;
			} else {
				setDeltaMovement(v.lerp(to.normalize().scale(0.34), 0.25));
				setYRot((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90);
				yBodyRot = yHeadRot = getYRot();
				return;
			}
		}
		Vec3 way = dive.subtract(position()).normalize();
		double fast = Math.min(0.75, 0.16 + diving * 0.07);
		setDeltaMovement(v.lerp(way.scale(fast), diving < 4 ? 0.3 : 0.6));
		if (way.horizontalDistance() > 0.2) {
			setYRot((float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90);
		}
		yBodyRot = yHeadRot = getYRot();
	}

	@Override
	protected void arrived(ServerLevel level) {
		if (hasFish()) {
			act(BEAT, 70);
			calm = 80;
		}
	}

	@Override
	protected void actEnded(int act) {
		if (act == BEAT && !isFlying()) {
			setKind(0);
			playSound(SoundEvents.FOX_EAT, 0.3f, 1.7f);
		}
	}

	/** Another branch, best one near water. */
	@Override
	protected void lost(ServerLevel level) {
		Vec3 best = null;
		int good = -1;
		for (int i = 0; i < 8 && good < 2; i++) {
			Vec3 to = perch(3, 20, true);
			if (to != null) {
				int now = (level.getBlockState(BlockPos.containing(to).below()).is(BlockTags.LEAVES) || level.getBlockState(BlockPos.containing(to).below()).is(BlockTags.LOGS) ? 1 : 0) + (isNearWater(level, to) ? 1 : 0);
				if (now > good) {
					good = now;
					best = to;
				}
			}
		}
		if (good < 2 && branch != null && branch.distanceToSqr(position()) > 4 && random.nextInt(4) != 0) {
			best = branch;
		}
		if (best != null) {
			flyTo(best, cruisingPace(), true);
		}
	}

	static boolean isNearWater(ServerLevel level, Vec3 to) {
		for (int k = 0; k < 8; k++) {
			double a = k * Mth.TWO_PI / 8;
			int x = Mth.floor(to.x + Math.cos(a) * 5), z = Mth.floor(to.z + Math.sin(a) * 5);
			if (WildAnimal.isThere(level, new BlockPos(x, 0, z)) && level.getFluidState(new BlockPos(x, top(level, x, z) - 1, z)).is(FluidTags.WATER)) {
				return true;
			}
		}
		return false;
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			lost(level);
		}
	}

	@Override
	public float getVoicePitch() {
		return 1 + (random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.KINGFISHER_CALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.KINGFISHER_CALL;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
