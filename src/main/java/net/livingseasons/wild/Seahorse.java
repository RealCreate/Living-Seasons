package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Seahorses stand upright in the water, hold on to the grass with their tails, and two of them dance with each other. */
public class Seahorse extends SeaAnimal {
	public static final int HOLD = 1, DANCE = 2;
	public static final List<String> COATS = List.of("yellow", "orange", "purple", "pink", "green", "white");
	private @Nullable BlockPos grass;
	private @Nullable Seahorse partner;
	private int next = 40 + random.nextInt(100), lonely = 200 + random.nextInt(400), on;

	public Seahorse(EntityType<? extends Seahorse> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, 0.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{26, 22, 17, 16, 16, 3};
	}

	@Override
	protected double pace() {
		return 0.035;
	}

	@Override
	protected float turning() {
		return 9;
	}

	@Override
	protected double room() {
		return 2;
	}

	@Override
	protected float actPace(int act) {
		return 0.07f;
	}

	@Override
	protected double depth(Water w) {
		return Math.min(w.bottom() + 0.5 + random.nextDouble() * 1.8, Math.max(w.bottom() + 0.3, w.surface() - 1.2));
	}

	static boolean isPlant(BlockState s) {
		return s.is(Blocks.SEAGRASS) || s.is(Blocks.TALL_SEAGRASS) || s.is(Blocks.KELP) || s.is(Blocks.KELP_PLANT) || s.is(net.minecraft.tags.BlockTags.CORALS);
	}

	static @Nullable BlockPos plant(Level level, BlockPos from, int far, net.minecraft.util.RandomSource random) {
		for (int i = 0; i < 40; i++) {
			BlockPos p = from.offset(random.nextInt(far * 2 + 1) - far, random.nextInt(7) - 4, random.nextInt(far * 2 + 1) - far);
			if (isThere(level, p) && isPlant(level.getBlockState(p))) {
				return p;
			}
		}
		return null;
	}

	@Override
	protected boolean ownWay(ServerLevel level) {
		if (partner != null) {
			return dance(level);
		}
		if (--lonely < 0) {
			lonely = 500 + random.nextInt(700);
			partner = level.getEntitiesOfClass(Seahorse.class, around(7, 4), s -> s != this && s.partner == null && !s.isBaby() && s.isInWater()).stream().findFirst().orElse(null);
			if (partner != null) {
				partner.partner = this;
				partner.on = on = 0;
				partner.grass = grass = null;
				stopAct();
				partner.stopAct();
				return true;
			}
		}
		if (act() == HOLD) {
			if (grass == null || !isPlant(level.getBlockState(grass))) {
				stopAct();
				return false;
			}
			setDeltaMovement(getDeltaMovement().scale(0.7));
			speed = 0;
			return true;
		}
		if (grass == null) {
			if (--next < 0) {
				next = 60;
				grass = plant(level, blockPosition(), 7, random);
				on = 0;
			}
			return false;
		}
		Vec3 to = Vec3.atBottomCenterOf(grass).add(0.28, 0.25, 0.1);
		if (distanceToSqr(to) < 1.2) { // the last bit without turning
			setDeltaMovement(getDeltaMovement().lerp(to.subtract(position()).normalize().scale(0.025), 0.2));
		} else {
			steer(to, 1);
		}
		if (distanceToSqr(to) < 0.01) {
			setDeltaMovement(Vec3.ZERO);
			act(HOLD, 300 + random.nextInt(700));
		} else if (on++ > 300 || !isPlant(level.getBlockState(grass))) {
			grass = null;
			next = 100;
		}
		return true;
	}

	@Override
	protected void actEnded(int act) {
		if (act == HOLD) {
			grass = null;
			next = 200 + random.nextInt(400);
		}
	}

	/** Around each other, face to face, and a bow. */
	private boolean dance(ServerLevel level) {
		if (!partner.isAlive() || partner.partner != this || on++ > 420 || distanceToSqr(partner) > 150) {
			partner = null;
			stopAct();
			return false;
		}
		double d = Math.sqrt(distanceToSqr(partner));
		if (act() == DANCE || d < 1.1) {
			if (act() != DANCE) {
				on = 200;
				act(DANCE, 200);
				if (getId() < partner.getId()) {
					Deeds.near(level, blockPosition(), 16, "wild/seahorse_dance");
				}
			}
			Vec3 to = partner.position().subtract(position());
			setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90, 8));
			yBodyRot = yHeadRot = getYRot();
			Vec3 flat = to.multiply(1, 0, 1), n = flat.lengthSqr() < 0.001 ? forward() : flat.normalize();
			double near = (flat.length() - 0.7) * 0.05;
			setDeltaMovement(n.x * near - n.z * 0.012, Math.clamp(to.y * 0.05, -0.02, 0.02), n.z * near + n.x * 0.012);
		} else {
			steer(partner.position(), 1);
		}
		return true;
	}
}
