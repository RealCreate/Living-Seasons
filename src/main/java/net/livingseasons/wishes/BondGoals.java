package net.livingseasons.wishes;

import net.livingseasons.band.Ally;
import net.livingseasons.warband.Marauder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

import static net.livingseasons.wishes.VillageDragons.ROUNDS;
import static net.livingseasons.wishes.VillageDragons.WATCHES;

/** What a dragon with a {@link Bond} does besides its own habits. */
final class BondGoals {
	private BondGoals() {
	}

	/**
	 * It lies at its nest. Whoever comes up to it in a hurry makes it fly off for a while, and it comes to those who sneak and hold
	 * out food. The more it trusts, the less it minds.
	 */
	static final class Shy extends Goal {
		private static final int SCARED_TICKS = 260;
		private final TamableAnimal dragon;
		private int away;
		private double angle;
		private int stuck;
		private int homing;
		private int hop;
		private int late;

		Shy(TamableAnimal dragon) {
			this.dragon = dragon;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			Bond bond = VillageDragons.bond(dragon);
			return bond != null && bond.stage() == Bond.Stage.SHY;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void stop() {
			away = 0;
			dragon.getNavigation().stop();
		}

		private void scare(Vec3 from) {
			away = SCARED_TICKS;
			homing = 0;
			hop = 0;
			angle = Math.atan2(dragon.getZ() - from.z, dragon.getX() - from.x);
			dragon.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.2f, 1.2f);
			dragon.level().getEntitiesOfClass(ServerPlayer.class, dragon.getBoundingBox().inflate(20)).forEach(p -> VillageDragons.say(p, "shy", false));
		}

		@Override
		public void tick() {
			Bond bond = VillageDragons.bond(dragon);
			Breed breed = bond == null ? null : VillageDragons.breed(bond.breed());
			if (breed == null) {
				return;
			}
			ServerLevel level = (ServerLevel) dragon.level();
			BlockPos nest = bond.home();
			if (dragon.hurtTime > 0 && away < SCARED_TICKS - 20) {
				scare(dragon.getLastHurtByMob() == null ? dragon.position() : dragon.getLastHurtByMob().position());
			}
			if (away > 0) {
				away--;
				if (away > 60) {
					// Round its nest, high enough to be out of reach.
					angle += 0.02;
					double x = nest.getX() + 0.5 + Math.cos(angle) * 20;
					double z = nest.getZ() + 0.5 + Math.sin(angle) * 20;
					breed.fly(dragon, new Vec3(x, Math.max(nest.getY(), Breed.ground(level, x, z)) + 11, z), 0.8);
				} else if (!dragon.onGround()) {
					double x = nest.getX() + 0.5;
					double z = nest.getZ() + 0.5;
					// One that cannot get there comes down where it is.
					if (homing++ < 160 && Math.hypot(dragon.getX() - x, dragon.getZ() - z) > 3 + dragon.getBbWidth()) {
						breed.fly(dragon, new Vec3(x, Breed.ground(level, x, z) + 3, z), 0.5);
					} else {
						breed.land(dragon);
					}
					away = Math.max(away, 2);
				}
				return;
			}
			ServerPlayer friend = null;
			for (ServerPlayer player : level.players()) {
				double far = player.distanceTo(dragon);
				if (far > 18 || player.isSpectator() || !player.isAlive()) {
					continue;
				}
				boolean mine = player.getUUID().equals(bond.friend());
				int trust = mine ? VillageDragons.trust(player) : 0;
				boolean calm = player.isCrouching() || player.isCreative();
				if (!calm && trust < 3 && far < 8 || player.isSprinting() && trust < 5 && far < 13) {
					scare(player.position());
					return;
				}
				if (mine) {
					friend = player;
				}
			}
			if (friend == null) {
				if (dragon.tickCount % 60 == 0 && !nest.closerToCenterThan(dragon.position(), 6)) {
					dragon.getNavigation().moveTo(nest.getX() + 0.5, nest.getY(), nest.getZ() + 0.5, 1);
				}
				return;
			}
			dragon.getLookControl().setLookAt(friend, 20, 40);
			boolean treat = breed.eats(dragon, friend.getMainHandItem()) || breed.eats(dragon, friend.getOffhandItem());
			if (!treat) {
				if (dragon.tickCount % 100 == 0) {
					VillageDragons.say(friend, "hungry", true);
				}
				dragon.getNavigation().stop();
				late = 0;
				return;
			}
			double near = 2 + dragon.getBbWidth() * 0.7;
			if (dragon.distanceTo(friend) > near) {
				Vec3 beside = dragon.position().subtract(friend.position()).multiply(1, 0, 1);
				double up = friend.getY() - dragon.getY();
				if (++late > 300) {
					// Caught in a tree or a cleft: nobody should wait for it forever.
					late = 0;
					hop = 0;
					breed.land(dragon);
					VillageDragons.toFriend(dragon, friend);
				} else if (hop > 0) {
					// Something is in the way on foot: a short flight, and down again wherever that ends.
					if (--hop > 100 && up > 2) {
						// Up the cliff first, a bit away from it, and then over its edge.
						breed.fly(dragon, dragon.position().add(beside.normalize()).add(0, up + 3, 0), 0.4);
					} else if (hop > 100 && beside.length() > near) {
						breed.fly(dragon, friend.position().add(beside.normalize().scale(near * 0.8)).add(0, 1.5, 0), 0.4);
					} else if (dragon.onGround()) {
						hop = 0;
					} else {
						hop = Math.min(hop, 100);
						breed.land(dragon);
					}
				} else if (dragon.tickCount % 10 == 0) {
					var path = dragon.getNavigation().createPath(friend, 0);
					stuck = path != null && (up < 3 || path.canReach()) && dragon.getNavigation().moveTo(path, 0.9) && dragon.getDeltaMovement().horizontalDistanceSqr() > 1e-5 ? 0 : stuck + 1;
					if (stuck > 5) {
						stuck = 0;
						hop = 150 + (int) Math.clamp(up * 12, 0, 240);
					}
				}
			} else {
				late = 0;
				dragon.getNavigation().stop();
				if (dragon.tickCount % 30 == 0) {
					level.sendParticles(ParticleTypes.NOTE, dragon.getX(), dragon.getY(1.1), dragon.getZ(), 1, 0.3, 0.1, 0.3, 0.5);
				}
			}
		}
	}

	/** Large as they are, they can get caught under a cliff. A keeper that wants to go somewhere and does not get there starts again from the square. */
	static final class Free extends Goal {
		private final TamableAnimal dragon;
		private Vec3 last = Vec3.ZERO;
		private int stuck;

		Free(TamableAnimal dragon) {
			this.dragon = dragon;
			setFlags(EnumSet.noneOf(Flag.class));
		}

		@Override
		public boolean canUse() {
			Bond bond = VillageDragons.bond(dragon);
			return bond != null && bond.stage() == Bond.Stage.KEEPER;
		}

		@Override
		public void tick() {
			if (dragon.tickCount % 40 > 1) {
				return;
			}
			boolean busy = dragon.getTarget() != null || !dragon.onGround();
			stuck = busy && dragon.position().distanceToSqr(last) < 9 && !dragon.level().canSeeSky(dragon.blockPosition().above((int) dragon.getBbHeight())) ? stuck + 1 : 0;
			last = dragon.position();
			if (stuck > 4) {
				stuck = 0;
				VillageDragons.toSquare(dragon);
			}
		}
	}

	/** The keeper of a village flies a round over it now and then, and comes back when it strayed too far. Our own dragons do so anyway. */
	static final class Rounds extends Goal {
		private final TamableAnimal dragon;
		private int left;
		private double angle;

		Rounds(TamableAnimal dragon) {
			this.dragon = dragon;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		private double across(BlockPos home) {
			return Math.hypot(dragon.getX() - home.getX() - 0.5, dragon.getZ() - home.getZ() - 0.5);
		}

		@Override
		public boolean canUse() {
			Bond bond = VillageDragons.bond(dragon);
			return bond != null && bond.stage() == Bond.Stage.KEEPER && dragon.getTarget() == null && (across(bond.home()) > ROUNDS + 8 || dragon.getRandom().nextInt(reducedTickDelay(3600)) == 0);
		}

		@Override
		public boolean canContinueToUse() {
			return left > 0 && dragon.getTarget() == null && VillageDragons.bond(dragon) != null;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			BlockPos home = VillageDragons.bond(dragon).home();
			left = 500;
			angle = Math.atan2(dragon.getZ() - home.getZ(), dragon.getX() - home.getX());
		}

		@Override
		public void tick() {
			Bond bond = VillageDragons.bond(dragon);
			Breed breed = VillageDragons.breed(bond.breed());
			if (breed == null) {
				left = 0;
				return;
			}
			if (--left < 60) {
				if (dragon.onGround()) {
					left = 0;
				} else {
					breed.land(dragon);
				}
				return;
			}
			angle += 0.02;
			double x = bond.home().getX() + 0.5 + Math.cos(angle) * 18;
			double z = bond.home().getZ() + 0.5 + Math.sin(angle) * 18;
			breed.fly(dragon, new Vec3(x, Breed.ground((ServerLevel) dragon.level(), x, z) + 14, z), 0.8);
		}
	}

	/** The keeper of a village goes for armies, and for monsters that are after someone there. */
	static final class Watch extends NearestAttackableTargetGoal<Mob> {
		private final TamableAnimal dragon;

		Watch(TamableAnimal dragon) {
			super(dragon, Mob.class, 10, false, false, (target, level) -> target instanceof Mob mob && threat(dragon, mob));
			this.dragon = dragon;
		}

		private static boolean threat(TamableAnimal dragon, Mob mob) {
			Bond bond = VillageDragons.bond(dragon);
			if (bond == null || !(mob instanceof Enemy) || mob instanceof Creeper || bond.home().distToCenterSqr(mob.getX(), bond.home().getY(), mob.getZ()) > WATCHES * WATCHES) {
				return false;
			}
			if (mob instanceof Marauder) {
				return true;
			}
			// What creeps about in the caves below is none of its business.
			return (mob.getTarget() instanceof Player || mob.getTarget() instanceof AbstractVillager) && !Ally.isKept(mob) && (dragon.level().canSeeSky(mob.blockPosition()) || dragon.hasLineOfSight(mob));
		}

		@Override
		public boolean canUse() {
			Bond bond = VillageDragons.bond(dragon);
			return bond != null && bond.stage() == Bond.Stage.KEEPER && super.canUse();
		}

		@Override
		protected double getFollowDistance() {
			return WATCHES + ROUNDS;
		}
	}
}
