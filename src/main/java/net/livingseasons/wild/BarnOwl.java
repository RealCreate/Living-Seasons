package net.livingseasons.wild;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Sleeps by day, on hay below a roof if there is any, and hunts over the fields at night without a sound, until it screeches. */
public class BarnOwl extends WildBird {
	public static final int SCREECH = 1, BOB = 2;
	private static final Gait GAIT = new Gait(0.5f, 0.6f);

	private int rest = 80;
	private @Nullable BlockPos roost;
	private int search;
	private @Nullable Rabbit prey;

	public static final List<String> COATS = List.of("golden", "dark", "white");

	public BarnOwl(EntityType<? extends BarnOwl> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 8).add(Attributes.MOVEMENT_SPEED, 0.12).add(Attributes.ATTACK_DAMAGE, 4);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{30, 66, 4} : new int[]{62, 34, 4};
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected double cruisingPace() {
		return 0.3;
	}

	@Override
	protected float beatsPerTick() {
		return 0.135f;
	}

	@Override
	protected float restless() {
		return 0.1f;
	}

	@Override
	protected float actPace(int act) {
		return 0.2f;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		boolean night = level.isDarkOutside();
		if (isFlying()) {
			if (prey != null && prey.isAlive() && distanceToSqr(prey) < 1.4) {
				doHurtTarget(level, prey);
				prey = null;
				lost(level);
			} else if (!hasGoal()) {
				lost(level);
			}
			return;
		}
		if ((tickCount + getId()) % 5 == 0) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 6, false);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 1.6 : 4)) {
				Vec3 to = perch(12, 22, true);
				if (to != null) {
					rest = 200;
					flyTo(to, 0.34, true);
				}
				return;
			}
		}
		if (!onGround() && getDeltaMovement().y < -0.25 || isInWater()) {
			lost(level);
			return;
		}
		if (!night) {
			if (roost != null && blockPosition().closerThan(roost, 1.5)) {
				return; // asleep at home
			}
			if (--search <= 0) {
				search = 400;
				roost = findRoost(level);
				if (roost != null && isCovered(level, roost)) {
					flyStraight(Vec3.atBottomCenterOf(roost), 0.25);
				} else if (roost != null) {
					flyTo(Vec3.atBottomCenterOf(roost), cruisingPace(), true);
				}
			}
			return;
		}
		if (act() == 0) {
			if (random.nextInt(260) == 0) {
				act(SCREECH, 36);
				say(random.nextInt(3) == 0 ? WildSounds.OWL_CALL : WildSounds.OWL_SCREECH);
			} else if (random.nextInt(120) == 0) {
				act(BOB, 24);
			}
		}
		if (--rest <= 0) {
			hunt(level);
		}
	}

	private void hunt(ServerLevel level) {
		rest = 120 + random.nextInt(200);
		prey = random.nextInt(3) != 0 ? null : level.getEntitiesOfClass(Rabbit.class, around(20, 14), r -> !r.hasCustomName() && !r.isLeashed() && level.canSeeSky(r.blockPosition())).stream().findFirst().orElse(null);
		if (prey != null) {
			flyTo(prey.position(), 0.42, false);
			return;
		}
		Vec3 to = perch(8, 24, random.nextInt(4) != 0);
		if (to != null) {
			flyTo(to, cruisingPace(), true);
		}
	}

	@Override
	protected void lost(ServerLevel level) {
		roost = null;
		search = 60;
		Vec3 to = perch(5, 16, true);
		if (to != null) {
			flyTo(to, cruisingPace(), true);
		}
	}

	/** Hay with room above it and a roof over that, which one can fly into, or else the thick of a tree. */
	private @Nullable BlockPos findRoost(ServerLevel level) {
		BlockPos here = blockPosition();
		for (BlockPos p : BlockPos.withinBoxByManhattanDistance(here, 20, 8, 20)) {
			if (WildAnimal.isThere(level, p) && level.getBlockState(p).is(Blocks.HAY_BLOCK) && level.isEmptyBlock(p.above()) && level.isEmptyBlock(p.above(2)) && isCovered(level, p.above())) {
				BlockPos on = p.above().immutable();
				Vec3 eye = Vec3.atCenterOf(on);
				if (level.clip(new net.minecraft.world.level.ClipContext(getEyePosition(), eye, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getLocation().distanceToSqr(eye) < 2) {
					return on;
				}
			}
		}
		Vec3 tree = perch(3, 20, true);
		return tree == null ? null : BlockPos.containing(tree);
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			lost(level);
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.OWL_SCREECH;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PARROT_FLY;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
