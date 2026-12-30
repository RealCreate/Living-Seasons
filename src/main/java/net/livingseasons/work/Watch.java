package net.livingseasons.work;

import net.livingseasons.band.Ally;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.warband.Marauder;
import net.livingseasons.work.Ring.Gate;
import net.livingseasons.work.Ring.Piece;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A defender: with a bow on the wall, with a sword behind the gate. Half of them watch by day and half by night, and all of them come
 * when an army does.
 */
final class Watch {
	private static final int SHOOTS = 28, STRIKES = 12, THROUGH = 5;

	private final Hand hand;
	private final Villager self;
	private @Nullable Mob target;
	private @Nullable Vec3 spot;
	private int cooldown, walked, seen;
	private boolean called;

	Watch(Hand hand) {
		this.hand = hand;
		this.self = hand.self;
	}

	static boolean isBow(ItemStack stack) {
		return stack.getItem() instanceof BowItem;
	}

	static boolean isWeapon(ItemStack stack) {
		return isBow(stack) || stack.is(ItemTags.SWORDS);
	}

	// --- Where ---

	/** Where defenders stand, the most important places first: on the wall, or on the ground behind the gates. For one gate, or for all. */
	static List<Vec3> spots(Rampart wall, boolean high, int only) {
		List<Vec3> out = new ArrayList<>();
		Ring ring = wall.ring;
		if (ring == null) {
			return out;
		}
		boolean perches = high && ring.kind == Ring.Kind.FENCE;
		int[] along = perches ? new int[] {-1, 1} : high ? only < 0 ? new int[] {-2, 2, -9, 9} : new int[] {-2, 2, 0, -4, 4, -9, 9, -7, 7, -12, 12, -15, 15, -18, 18} : only < 0 ? new int[] {-4, 4} : new int[] {-1, 1, -3, 3, 0, -2, 2, -4, 4};
		for (int k : along) {
			for (int i = 0; i < ring.gates.size(); i++) {
				Gate gate = ring.gates.get(i);
				if (only >= 0 && i != only) {
					continue;
				}
				Vec3 at = perches ? ring.perch(gate, k) : high ? ring.walk(gate.side(), gate.at() + k) : Vec3.atBottomCenterOf(ring.at(gate.side(), gate.at() + k, only < 0 ? 0 : -2, ring.floor(gate) + 1));
				if (at != null && (!high || wall.done.contains(i))) {
					out.add(at);
				}
			}
		}
		for (int i = 0; high && only < 0 && i < ring.pieces.size(); i++) {
			Piece piece = ring.pieces.get(i);
			if (wall.done.contains(i) && (piece.type() == Ring.Type.TOWER || piece.type() == Ring.Type.RUN && piece.from() % 40 < 8)) {
				Vec3 at = ring.walk(piece.side(), (piece.from() + piece.to()) / 2);
				if (at != null) {
					out.add(at);
				}
			}
		}
		return out;
	}

	private @Nullable Vec3 post(boolean bow, Walls.@Nullable Alarm alarm) {
		Rampart wall = Rampart.of(hand.level.getServer(), hand.town());
		int number = number(bow);
		if (wall != null && wall.ring != null && !wall.done.isEmpty()) {
			int gate = alarm == null ? -1 : alarm.gate();
			List<Vec3> spots = spots(wall, bow, gate);
			if (spots.isEmpty()) {
				spots = spots(wall, false, gate);
			}
			if (!spots.isEmpty()) {
				return spots.get(number % spots.size());
			}
		}
		// Without a wall they stand around the middle of the village.
		Town town = Towns.get(hand.level.getServer(), hand.town());
		if (town == null || !hand.level.isLoaded(town.center())) {
			return null;
		}
		double angle = number * 2.4;
		BlockPos at = town.center().offset(Mth.floor(Math.cos(angle) * 14), 0, Mth.floor(Math.sin(angle) * 14));
		return Vec3.atBottomCenterOf(hand.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at));
	}

	/** Which of those with the same weapon this one is. */
	private int number(boolean bow) {
		return (int) Work.workers(hand.level, hand.town()).stream().filter(v -> v.getAttachedOrThrow(Work.WORKER).job() == Job.DEFENDER && isBow(v.getAttachedOrElse(Work.TOOL, ItemStack.EMPTY)) == bow && v.getId() < self.getId()).count();
	}

	private boolean isNight() {
		return self.getUUID().hashCode() % 2 == 0;
	}

	/** Whether they are on watch now. */
	private boolean isTime(boolean alarm) {
		long clock = hand.level.getOverworldClockTime() % 24000;
		return alarm || (clock >= 500 && clock < 12500) != isNight();
	}

	// --- Every tick ---

	void tick() {
		Walls.Alarm alarm = Walls.alarm(hand.level, hand.town());
		if (!isTime(alarm != null)) {
			called = false;
			target = null;
			self.setAggressive(false);
			hand.stop(isNight() ? "watches_at_night" : "watches_by_day");
			return;
		}
		if (self.isSleeping()) {
			self.stopSleeping();
		}
		hand.eatNow();
		hand.beginNow();
		ItemStack weapon = hand.fittingTool();
		boolean bow = isBow(weapon);
		if (cooldown > 0) {
			cooldown--;
		}
		if (self.tickCount % 10 == 0) {
			target = find(bow);
		}
		if (self.tickCount % 40 == 0 || spot == null || alarm != null != called) {
			called = alarm != null;
			Vec3 now = post(bow, alarm);
			if (now != null && (spot == null || now.distanceToSqr(spot) > 1)) {
				spot = now;
				walked = 0;
			}
		}
		Mob foe = target;
		self.setAggressive(foe != null && foe.isAlive() && !foe.isRemoved());
		if (foe != null && foe.isAlive() && !foe.isRemoved()) {
			hand.doing = Component.translatable("livingseasons.doing.fights").withStyle(net.minecraft.ChatFormatting.RED);
			fight(foe, bow);
			return;
		}
		hand.doing = weapon.isEmpty() ? Component.translatable("livingseasons.doing.no_weapon").withStyle(net.minecraft.ChatFormatting.RED) : Component.translatable("livingseasons.doing." + (bow ? "watch_wall" : "watch_gate"));
		if (spot != null) {
			walk(spot, 0.6f, 1.2);
		}
		// Standing there long enough teaches something too.
		if (++seen % 1200 == 0) {
			hand.learnNow(3);
			if (weapon.isEmpty()) {
				hand.armNow();
			}
		}
	}

	/** On the way to a place, and simply there if it takes too long: a wall under attack is no time to look for the stairs. */
	private void walk(Vec3 to, float speed, double close) {
		Brain<Villager> brain = self.getBrain();
		double far = Math.hypot(to.x - self.getX(), to.z - self.getZ());
		if (far <= close && Math.abs(to.y - self.getY()) < 1.6) {
			walked = 0;
			brain.eraseMemory(MemoryModuleType.WALK_TARGET);
			return;
		}
		walked++;
		boolean unseen = !hand.level.hasNearbyAlivePlayer(self.getX(), self.getY(), self.getZ(), 128);
		if (walked > (unseen ? 40 : called ? 200 : 500) && hand.level.isLoaded(BlockPos.containing(to))) {
			walked = 0;
			self.getNavigation().stop();
			self.snapTo(to.x, to.y, to.z);
			return;
		}
		if (walked % 10 == 1) {
			BlockPosTracker tracker = new BlockPosTracker(BlockPos.containing(to));
			brain.setMemory(MemoryModuleType.LOOK_TARGET, tracker);
			brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(tracker, called ? 0.8f : speed, 0));
		}
	}

	// --- Fighting ---

	/** Monsters that would do harm. What a player keeps in a farm is no enemy, and nobody hits a creeper with a sword. */
	private boolean isFoe(Mob mob, boolean bow) {
		return mob instanceof Enemy && mob.isAlive() && !(mob instanceof Creeper && !bow) && (mob instanceof Marauder || !Ally.isKept(mob)) && (!(mob instanceof NeutralMob) || mob.getTarget() instanceof Villager || mob.getTarget() == self);
	}

	private @Nullable Mob find(boolean bow) {
		double reach = bow ? SHOOTS : STRIKES;
		// Swords stay behind the gate, as long as it holds.
		Rampart wall = bow ? null : Rampart.of(hand.level.getServer(), hand.town());
		Ring ring = wall != null && wall.isWhole() ? wall.ring : null;
		List<Mob> near = hand.level.getEntitiesOfClass(Mob.class, new AABB(self.position(), self.position()).inflate(reach, bow ? 20 : 5, reach), m -> isFoe(m, bow));
		// Whoever stands right before the grate can be reached through it.
		return near.stream().filter(m -> ring == null || !ring.isOutside(m.getX(), m.getZ()) || m.distanceToSqr(self) < THROUGH * THROUGH).sorted(Comparator.comparingDouble(self::distanceToSqr)).limit(6)
			.filter(m -> ring != null && ring.isOutside(m.position()) || self.hasLineOfSight(m) || bow && lean(m) != null).findFirst().orElse(null);
	}

	/** Over the edge of the wall, for those who stand right below it: the place they shoot from, or null if that doesn't help. */
	private @Nullable Vec3 lean(Mob foe) {
		Vec3 eye = self.getEyePosition(), to = foe.getEyePosition();
		double far = Math.hypot(to.x - eye.x, to.z - eye.z);
		if (far < 0.5 || eye.y - to.y < 2.5) {
			return null;
		}
		for (double by = 1.5; by <= 3.5; by++) {
			Vec3 from = eye.add((to.x - eye.x) / far * by, 0, (to.z - eye.z) / far * by);
			if (hand.level.getBlockState(BlockPos.containing(from)).getCollisionShape(hand.level, BlockPos.containing(from)).isEmpty() && hand.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self)).getType() == HitResult.Type.MISS) {
				return from;
			}
		}
		return null;
	}

	private void fight(Mob foe, boolean bow) {
		Brain<Villager> brain = self.getBrain();
		brain.setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(foe, true));
		self.getLookControl().setLookAt(foe, 30, 30);
		Rank rank = hand.rank();
		if (bow) {
			if (spot != null && self.distanceToSqr(spot) > 9 && foe.distanceToSqr(self) > 64) {
				walk(spot, 0.7f, 1.2);
			} else {
				brain.eraseMemory(MemoryModuleType.WALK_TARGET);
			}
			Vec3 from = cooldown > 0 || self.hasLineOfSight(foe) ? null : lean(foe);
			if (cooldown <= 0 && (from != null || self.hasLineOfSight(foe))) {
				cooldown = 44 - 6 * rank.ordinal();
				self.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
				Ally.shoot(self, foe, 4 + 1.5f * rank.ordinal(), 5 - rank.ordinal(), from);
				hand.wearNow(1);
			}
			return;
		}
		// Through the bars, and up or down a step, they have to reach a little further.
		Rampart wall = Rampart.of(hand.level.getServer(), hand.town());
		double reach = wall != null && wall.ring != null && wall.ring.isOutside(foe.position()) && !wall.ring.isOutside(self.position()) ? 3.6 : 2.4;
		if (self.distanceToSqr(foe) > reach * reach) {
			if (self.tickCount % 5 == 0) {
				brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(new EntityTracker(foe, false), 0.8f, 1));
			}
		} else if (cooldown <= 0) {
			cooldown = 22 - 2 * rank.ordinal();
			self.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
			ItemStack sword = hand.fittingTool();
			foe.hurtServer(hand.level, hand.level.damageSources().mobAttack(self), (sword.isEmpty() ? 2 : 4 + sword.getMaxDamage() / 400f) + 1.5f * rank.ordinal());
			hand.wearNow(1);
		}
	}

	/** Someone of theirs has beaten an enemy. */
	static void slew(Villager by, LivingEntity killed) {
		if (!(by.level() instanceof net.minecraft.server.level.ServerLevel level) || !(killed instanceof Enemy) || Work.hand(by) == null) {
			return;
		}
		Hand hand = Work.hand(by);
		hand.learnNow(killed instanceof Marauder ? 25 : 10);
		HomeVillages.residents(level.getServer(), hand.town()).forEach(p -> {
			Deeds.event(p, "wall", "slew", 1);
			if (killed instanceof Marauder) {
				Deeds.event(p, "wall", "slew_marauder", 1);
			}
		});
	}
}
