package net.livingseasons.wild;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** The owl of the open snow. Awake by day, sits low on the ground or a rock, hoots, and glides over the land for rabbits. */
public class SnowyOwl extends WildBird {
	public static final int HOOT = 1;
	private static final Gait GAIT = new Gait(0.5f, 0.6f);
	public static final List<String> COATS = List.of("white", "speckled", "dark");

	private int rest = 200;
	private @Nullable Rabbit prey;

	public SnowyOwl(EntityType<? extends SnowyOwl> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, 0.12).add(Attributes.ATTACK_DAMAGE, 4);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{35, 40, 25};
	}

	/** White is nothing special for this one. */
	@Override
	public boolean isRare() {
		return false;
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected double cruisingPace() {
		return 0.32;
	}

	@Override
	protected float beatsPerTick() {
		return 0.11f;
	}

	@Override
	protected float actPace(int act) {
		return 0.12f;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (isFlying()) {
			if (prey != null && prey.isAlive() && distanceToSqr(prey) < 1.6) {
				doHurtTarget(level, prey);
				prey = null;
				lost(level);
			} else if (!hasGoal()) {
				lost(level);
			}
			return;
		}
		if ((tickCount + getId()) % 5 == 0) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 9, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 2 : WildAnimals.isLoud(near) ? 9 : 5)) {
				rest = 200;
				lost(level);
				return;
			}
		}
		if (!onGround() && getDeltaMovement().y < -0.25 || isInWater()) {
			lost(level);
			return;
		}
		if (isIdle() && random.nextInt(400) == 0) {
			act(HOOT, 52);
			calm = 200;
			say(WildSounds.SNOWY_OWL_HOOT);
		}
		if (--rest <= 0) {
			rest = (level.isDarkOutside() ? 500 : 200) + random.nextInt(400);
			prey = random.nextInt(3) != 0 ? null : level.getEntitiesOfClass(Rabbit.class, around(22, 14), r -> !r.hasCustomName() && !r.isLeashed() && level.canSeeSky(r.blockPosition())).stream().findFirst().orElse(null);
			if (prey != null) {
				flyTo(prey.position(), 0.44, false);
			} else {
				lost(level);
			}
		}
	}

	@Override
	protected void lost(ServerLevel level) {
		Vec3 to = perch(8, 26, random.nextInt(3) == 0);
		if (to != null) {
			flyTo(to, cruisingPace(), true);
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			lost(level);
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.OWL_CALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PARROT_FLY;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
