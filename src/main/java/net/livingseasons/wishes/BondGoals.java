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
					if (Math.hypot(dragon.getX() - x, dragon.getZ() - z) > 3) {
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
				return;
			}
			double near = 2 + dragon.getBbWidth() * 0.7;
			if (dragon.distanceTo(friend) > near) {
				if (dragon.tickCount % 10 == 0) {
					stuck = dragon.getNavigation().moveTo(friend, 0.9) && dragon.getDeltaMovement().horizontalDistanceSqr() > 1e-5 ? 0 : stuck + 1;
				}
				if (stuck > 5 || stuck > 0 && !dragon.onGround()) {
					// Something is in the way on foot.
					Vec3 beside = dragon.position().subtract(friend.position()).multiply(1, 0, 1);
					if (beside.length() > near) {
						breed.fly(dragon, friend.position().add(beside.normalize().scale(near * 0.8)).add(0, 1.5, 0), 0.4);
					} else {
						breed.land(dragon);
					}
				}
			} else {
				dragon.getNavigation().stop();
				if (dragon.tickCount % 30 == 0) {
					level.sendParticles(ParticleTypes.NOTE, dragon.getX(), dragon.getY(1.1), dragon.getZ(), 1, 0.3, 0.1, 0.3, 0.5);
				}
			}
		}
	}

	/** The keeper of a village goes for armies, and for monsters that are after someone there. */
	static final class Watch extends NearestAttackableTargetGoal<Mob> {
		private final TamableAnimal dragon;

		Watch(TamableAnimal dragon) {
			super(dragon, Mob.class, 10, true, false, (target, level) -> target instanceof Mob mob && threat(dragon, mob));
			this.dragon = dragon;
		}

		private static boolean threat(TamableAnimal dragon, Mob mob) {
			Bond bond = VillageDragons.bond(dragon);
			if (bond == null || !(mob instanceof Enemy) || mob instanceof Creeper || bond.home().distToCenterSqr(mob.getX(), bond.home().getY(), mob.getZ()) > VillageDragons.WATCHES * VillageDragons.WATCHES) {
				return false;
			}
			return mob instanceof Marauder || (mob.getTarget() instanceof Player || mob.getTarget() instanceof AbstractVillager) && !Ally.isKept(mob);
		}

		@Override
		public boolean canUse() {
			Bond bond = VillageDragons.bond(dragon);
			return bond != null && bond.stage() == Bond.Stage.KEEPER && super.canUse();
		}

		@Override
		protected double getFollowDistance() {
			return 40;
		}
	}
}
