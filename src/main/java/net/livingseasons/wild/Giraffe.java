package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/** Giraffes eat from the tops of trees and have to spread their legs to drink. Bulls measure their strength neck against neck. */
public class Giraffe extends PlainsAnimal {
	public static final int BROWSE = 1, DRINK = 2;
	/** The other one stands to its left or right. */
	public static final int SPAR_LEFT = 3, SPAR_RIGHT = 4;
	public static final int BULL = 0, COW = 1;
	private static final int ROUND = 48;
	private static final Gait GAIT = new Gait(1.5f, 1.5f, 8, 0.78f);
	public static final List<String> COATS = List.of("patched", "dark", "golden", "white");

	private @Nullable Giraffe rival;

	public Giraffe(EntityType<? extends Giraffe> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return beast(36, 7, 1.6, 0.5);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{45, 27, 26, 2};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.giraffe." + (isBaby() ? "young" : "old") + (isRare() ? ".white" : ""));
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(2);
	}

	@Override
	protected double walking() {
		return 0.75;
	}

	@Override
	protected double galloping() {
		return 1.7;
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected boolean isBrave() {
		return false;
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.addGoal(5, new Spar());
		goalSelector.addGoal(6, new Visit(200) {
			@Override
			protected Vec3 @Nullable [] find(ServerLevel level) {
				return leaves(level);
			}

			@Override
			protected void there() {
				act(BROWSE, 200 + random.nextInt(300));
				calm = 100;
			}
		});
		goalSelector.addGoal(6, new Visit(900) {
			@Override
			protected Vec3 @Nullable [] find(ServerLevel level) {
				return bank(level, 2.4);
			}

			@Override
			protected void there() {
				act(DRINK, 140 + random.nextInt(80));
				calm = 200;
			}
		});
	}

	/** Leaves at the height of its head, with room to stand before them. */
	private Vec3 @Nullable [] leaves(ServerLevel level) {
		for (int i = 0; i < 40; i++) {
			int x = getBlockX() + random.nextInt(33) - 16, z = getBlockZ() + random.nextInt(33) - 16;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			if (top(level, x, z) - ground < 4 || Math.abs(ground - getY()) > 6) {
				continue;
			}
			for (int y = ground + 3; y < ground + 7; y++) {
				if (level.getBlockState(new BlockPos(x, y, z)).is(BlockTags.LEAVES)) {
					Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(random);
					BlockPos p = new BlockPos(x + d.getStepX() * 2, ground, z + d.getStepZ() * 2);
					if (WildAnimal.isThere(level, p) && level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ()) == ground && level.getBlockState(p.above(2)).isAir() && level.getBlockState(p.above(3)).isAir()) {
						return new Vec3[]{Vec3.atBottomCenterOf(p), new Vec3(x + 0.5, y, z + 0.5)};
					}
					break;
				}
			}
		}
		return null;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(ItemTags.LEAVES) || stack.is(Items.APPLE);
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (act() == BROWSE && actLeft() % 30 == 0) {
			say(WildSounds.GIRAFFE_EAT);
			Vec3 at = before(1, 4.6);
			level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.ACACIA_LEAVES.defaultBlockState()), at.x, at.y, at.z, 4, 0.15, 0.1, 0.15, 0);
			if (actLeft() % 120 == 0) {
				Deeds.near(level, blockPosition(), 20, "wild/giraffe_browse");
			}
		} else if (act() == DRINK) {
			if (actLeft() % 22 == 0 && actLeft() > 30) {
				playSound(SoundEvents.GENERIC_DRINK.value(), 0.3f, 0.7f);
			}
			if (actLeft() == 40) {
				Deeds.near(level, blockPosition(), 20, "wild/giraffe_drink");
			}
		} else if (act() == SPAR_LEFT || act() == SPAR_RIGHT) {
			if (rival == null || !rival.isAlive() || rival.act() != SPAR_LEFT && rival.act() != SPAR_RIGHT) {
				stopAct();
			} else if ((actLeft() + (act() == SPAR_LEFT ? 0 : ROUND / 2)) % ROUND == ROUND / 2) {
				playSound(SoundEvents.PLAYER_ATTACK_WEAK, 0.5f, 0.6f);
				Deeds.near(level, blockPosition(), 28, "wild/giraffe_spar");
			}
		}
	}

	/** A kick for whoever is at its legs, and then it runs. */
	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		super.frightened(level, by);
		if (by instanceof LivingEntity foe && !isBaby() && distanceToSqr(foe) < 3 * 3 && random.nextInt(2) == 0) {
			doHurtTarget(level, foe);
			playSound(SoundEvents.HORSE_ANGRY, 0.3f, 0.6f);
		}
	}

	/** Two bulls come to stand side by side. */
	void spar(Giraffe other) {
		Vec3 left = Vec3.directionFromRotation(0, other.yBodyRot - 90);
		snapTo(other.getX() + left.x * 1.9, getY(), other.getZ() + left.z * 1.9, other.yBodyRot, 0);
		yBodyRot = yHeadRot = getYRot();
		rival = other;
		other.rival = this;
		int ticks = ROUND * 5;
		act(SPAR_RIGHT, ticks);
		other.act(SPAR_LEFT, ticks);
		calm = other.calm = 600;
		other.getNavigation().stop();
		getNavigation().stop();
	}

	@Override
	protected void actEnded(int act) {
		super.actEnded(act);
		if (act >= SPAR_LEFT) {
			rival = null;
		}
	}

	@Override
	protected boolean isImmobile() {
		return super.isImmobile() || act() >= SPAR_LEFT;
	}

	@Override
	protected float actPace(int act) {
		return act == DRINK ? 0.028f : 0.07f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return random.nextInt(4) == 0 ? WildSounds.GIRAFFE_SNORT : null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.GIRAFFE_SNORT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.GIRAFFE_SNORT;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.3f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playEatingSound() {
		say(WildSounds.GIRAFFE_EAT);
	}

	private final class Spar extends Goal {
		private @Nullable Giraffe other;
		private int time;

		Spar() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			if (kind() != BULL || isBaby() || !isFree() || random.nextInt(reducedTickDelay(eager ? 20 : 900)) != 0) {
				return false;
			}
			other = others(Giraffe.class, 14).stream().filter(g -> g.kind() == BULL && !g.isBaby() && g.isFree()).findFirst().orElse(null);
			return other != null;
		}

		@Override
		public void start() {
			time = 0;
			Vec3 to = beside();
			getNavigation().moveTo(to.x, to.y, to.z, 0, walking());
		}

		private Vec3 beside() {
			return other.position().add(Vec3.directionFromRotation(0, other.yBodyRot - 90).scale(1.9));
		}

		@Override
		public boolean canContinueToUse() {
			return ++time < 200 && !getNavigation().isDone() && !isAfraid() && other.isAlive();
		}

		@Override
		public void stop() {
			if (!isAfraid() && other != null && other.isFree() && beside().distanceToSqr(position()) < 1.5 * 1.5) {
				spar(other);
			}
			other = null;
		}
	}
}
