package net.livingseasons.danger;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.warband.Marauder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Makes mobs far from spawn stronger, but only in a fight. A mob is the game's own in every way, health included, until a
 * player and it first strike each other. If it is free to fight then, it gets the strength of the place; if it sits in a farm
 * it stays as it is for good, and so do its drops. Farms of every kind thus work the same anywhere in the world.
 */
public final class Fights {
	/** Bosses and others that are strong enough everywhere. */
	private static final TagKey<EntityType<?>> KEEPS_STRENGTH = TagKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("keeps_own_strength"));
	/** The danger level a mob fights with, or {@link #FARMED} if it was not a fair fight. Missing until the first blow. */
	private static final AttachmentType<Integer> FIGHTS_AT = AttachmentRegistry.<Integer>create(LivingSeasons.id("fights_at"), b -> b.persistent(Codec.INT));

	/** Damage from other monsters, such as a stray arrow, which does not make a farm. Only kept while the mob is loaded. */
	private static final AttachmentType<Float> HURT_BY_MONSTERS = AttachmentRegistry.<Float>create(LivingSeasons.id("hurt_by_monsters"));
	private static final int FARMED = -1;

	/** This many mobs squeezed together only happens in a farm. */
	private static final int CROWD = 8;
	/** Places a mob must be able to walk to. The chamber of a farm has fewer. */
	private static final int ROOM = 20;
	/** From this close, a mob that has to touch you must be able to get to you. */
	private static final int CLOSE = 8;
	private static final int MOST_PLACES = 700;

	/** So many wins within this many blocks and ticks, and the place counts as a farm. */
	static final int MANY_WINS = 24;
	private static final int WIN_RANGE = 12, WIN_MEMORY = 24000;

	private record Win(BlockPos pos, long time) {
	}

	private static final Map<ResourceKey<Level>, ArrayDeque<Win>> WINS = new HashMap<>();

	private Fights() {
	}

	static void clear() {
		WINS.clear();
	}

	/**
	 * For anything that rewards a kill: the danger level (0 and up) of a mob that a player really fought, or -1 for one that no
	 * player fought, that sat in a farm, or that died where so many did lately that the place counts as a farm.
	 */
	public static int rewardLevel(Entity mob) {
		int level = mob.getAttachedOrElse(FIGHTS_AT, FARMED);
		return level >= 0 && wins((ServerLevel) mob.level(), mob.blockPosition()) < MANY_WINS ? level : FARMED;
	}

	/** The same for one player, who may have made the world stronger for themselves. */
	public static int rewardLevel(Entity mob, @Nullable ServerPlayer player) {
		int level = rewardLevel(mob);
		return mob.is(KEEPS_STRENGTH) ? level : Danger.feltBy(player, level);
	}

	/** Whether someone is fighting this mob for real right now, so that it may use what it can. */
	static boolean isFighting(Mob mob) {
		return mob.getAttachedOrElse(FIGHTS_AT, FARMED) >= 0;
	}

	/**
	 * How much a skill learns from fighting this mob: a tenth more with every danger level, because it takes that much longer
	 * and hurts that much more, and only a tenth of the usual if it sits in a farm.
	 */
	public static float lesson(Entity enemy, ServerPlayer player) {
		if (!(enemy instanceof Mob mob) || !(mob instanceof Enemy) || !mob.hasAttached(FIGHTS_AT)) {
			return 1;
		}
		int level = mob.getAttachedOrElse(FIGHTS_AT, FARMED);
		if (level < 0 || !(mob instanceof Marauder) && wins((ServerLevel) mob.level(), mob.blockPosition()) >= MANY_WINS) {
			return 0.1f;
		}
		return Danger.lesson(strength(mob, level, player));
	}

	/** Marks a mob as one that a player fights at this danger level, whatever it is doing. */
	public static void setFought(Entity mob, int danger) {
		mob.setAttached(FIGHTS_AT, danger);
	}

	/** The level that decides how strong a mob is. */
	private static int strength(Mob mob, int fightsAt, @Nullable ServerPlayer player) {
		return Danger.on() && !mob.is(KEEPS_STRENGTH) ? Danger.feltBy(player, Math.max(0, fightsAt)) : 0;
	}

	/** Called for all damage, before armor. */
	public static float modifyDamage(LivingEntity target, DamageSource source, float damage) {
		if (damage <= 0f) {
			return damage;
		}
		Entity attacker = source.getEntity();
		if (target instanceof ServerPlayer player) {
			if (attacker instanceof Mob mob && mob instanceof Enemy && !player.isCreative()) {
				float more = Danger.power(strength(mob, meet(mob, player), player)) * (isFighting(mob) ? DragonMarks.power(mob) : 1f) - 1f;
				// A creeper is deadly enough as it is.
				damage *= 1f + (source.is(DamageTypeTags.IS_EXPLOSION) ? more / 2 : more);
			}
		} else if (target instanceof Ally friend && attacker instanceof Mob mob && mob instanceof Enemy) {
			// Those who fight at your side meet the same strength as you do.
			damage *= Danger.power(strength(mob, mob.getAttachedOrElse(FIGHTS_AT, FARMED), friend.leader()));
		} else if (target instanceof Mob mob && mob instanceof Enemy) {
			if (source.is(DamageTypeTags.DAMAGES_HELMET) && MobArmor.ours(mob.getItemBySlot(EquipmentSlot.HEAD))) {
				damage /= 0.75f; // the game takes a quarter off for any helmet when an anvil or a stalactite falls
			}
			ServerPlayer player = attacker instanceof ServerPlayer p ? p
				: attacker instanceof TamableAnimal pet && pet.getOwner() instanceof ServerPlayer owner ? owner
				: attacker instanceof Ally ally ? ally.leader() : null;
			if (attacker instanceof Enemy && !mob.hasAttached(FIGHTS_AT)) {
				mob.setAttached(HURT_BY_MONSTERS, mob.getAttachedOrElse(HURT_BY_MONSTERS, 0f) + damage);
			}
			if (player != null && !player.isCreative()) {
				// TNT alone never starts a fight.
				int fightsAt = source.is(DamageTypeTags.IS_EXPLOSION) ? mob.getAttachedOrElse(FIGHTS_AT, FARMED) : meet(mob, player);
				damage /= Danger.toughness(strength(mob, fightsAt, player)) * (fightsAt >= 0 ? DragonMarks.toughness(mob) : 1f);
			}
		}
		return damage;
	}

	/** The level a mob fights this player with. Decided at the first blow, and kept. */
	private static int meet(Mob mob, ServerPlayer player) {
		Integer known = mob.getAttached(FIGHTS_AT);
		if (known != null) {
			return known;
		}
		ServerLevel level = (ServerLevel) mob.level();
		int danger = fair(level, mob, player) ? Danger.level(level, mob.blockPosition()) : FARMED;
		mob.setAttached(FIGHTS_AT, danger);
		return danger;
	}

	/** Whether this is a real fight, and not a mob in a farm or one that cannot fight back. */
	private static boolean fair(ServerLevel level, Mob mob, ServerPlayer player) {
		if (mob.isNoAi() || mob.getVehicle() instanceof VehicleEntity) {
			return false;
		}
		// Most farms let a fall, fire or water do the work and leave only the last blow to the player.
		if (mob.getHealth() + mob.getAttachedOrElse(HURT_BY_MONSTERS, 0f) < mob.getAttributeBaseValue(Attributes.MAX_HEALTH) * 0.9) {
			return false;
		}
		if (wins(level, mob.blockPosition()) >= MANY_WINS) {
			return false;
		}
		if (level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(0.3), e -> e instanceof Enemy).size() >= CROWD) {
			return false;
		}
		return mob.getNavigation() instanceof GroundPathNavigation ? free(level, mob, player) : mob.hasLineOfSight(player);
	}

	/** Whether a mob on foot has room to move, and can get to a player who is close if it needs to. */
	private static boolean free(ServerLevel level, Mob mob, ServerPlayer player) {
		int height = Math.max(1, (int) Math.ceil(mob.getBbHeight() - 0.01));
		BlockPos goal = null;
		if (!(mob instanceof RangedAttackMob) && !(mob instanceof Blaze) && !player.isInWater() && mob.distanceTo(player) <= CLOSE) {
			goal = floor(level, player.blockPosition());
			if (goal == null) {
				goal = player.blockPosition();
			}
		}
		if (goal == null && !mob.hasLineOfSight(player)) {
			return false; // one that comes to you may be behind leaves, one that shoots has to see you
		}
		BlockPos from = floor(level, mob.blockPosition());
		if (from == null) {
			return goal == null; // knocked far into the air
		}
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		seen.add(from);
		next.add(from);
		boolean reached = goal == null || touches(level, mob, from, goal, player);
		while (!next.isEmpty() && seen.size() < MOST_PLACES) {
			if (reached && seen.size() >= ROOM) {
				return true;
			}
			BlockPos at = next.poll();
			for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
				BlockPos to = step(level, at, at.relative(side), height);
				if (to != null && seen.add(to)) {
					next.add(to);
					reached = reached || touches(level, mob, to, goal, player);
				}
			}
		}
		return reached && seen.size() >= ROOM;
	}

	/** Whether a mob on foot can walk around, and is not shut in as in a farm. */
	public static boolean hasRoom(ServerLevel level, Mob mob) {
		int height = Math.max(1, (int) Math.ceil(mob.getBbHeight() - 0.01));
		BlockPos from = floor(level, mob.blockPosition());
		if (from == null) {
			return true;
		}
		Set<BlockPos> seen = new HashSet<>(Set.of(from));
		ArrayDeque<BlockPos> next = new ArrayDeque<>(Set.of(from));
		while (!next.isEmpty() && seen.size() < ROOM) {
			BlockPos at = next.poll();
			for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
				BlockPos to = step(level, at, at.relative(side), height);
				if (to != null && seen.add(to)) {
					next.add(to);
				}
			}
		}
		return seen.size() >= ROOM;
	}

	/** Whether a mob that stands here has got to the player: the same place, or the one beside it with nothing between their heads. */
	private static boolean touches(ServerLevel level, Mob mob, BlockPos at, BlockPos goal, ServerPlayer player) {
		if (at.equals(goal)) {
			return true;
		}
		BlockPos feet = player.blockPosition();
		if (Math.abs(at.getX() - feet.getX()) > 1 || Math.abs(at.getY() - feet.getY()) > 1 || Math.abs(at.getZ() - feet.getZ()) > 1) {
			return false;
		}
		Vec3 eyes = Vec3.atBottomCenterOf(at).add(0, mob.getEyeHeight(), 0);
		return level.clip(new ClipContext(eyes, player.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() == HitResult.Type.MISS;
	}

	/** Where a mob ends up that walks from one place to the one beside it: level, one up, or up to three down. */
	private static @Nullable BlockPos step(ServerLevel level, BlockPos at, BlockPos to, int height) {
		if (clear(level, to, height)) {
			for (int down = 0; down <= 3; down++) {
				BlockPos p = to.below(down);
				if (!open(level, p)) {
					return null;
				}
				if (stands(level, p)) {
					return p;
				}
			}
			return null;
		}
		BlockPos up = to.above();
		return open(level, at.above(height)) && clear(level, up, height) && stands(level, up) ? up : null;
	}

	/** The place to stand at or up to three blocks below, for someone in the middle of a jump. */
	private static @Nullable BlockPos floor(ServerLevel level, BlockPos pos) {
		for (int down = 0; down <= 3; down++) {
			if (stands(level, pos.below(down))) {
				return pos.below(down);
			}
		}
		return null;
	}

	private static boolean clear(ServerLevel level, BlockPos pos, int height) {
		for (int i = 0; i < height; i++) {
			if (!open(level, pos.above(i))) {
				return false;
			}
		}
		return true;
	}

	/** Air, or something low enough to stand in it, such as a slab or snow. */
	private static boolean open(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		VoxelShape shape = state.getCollisionShape(level, pos);
		return shape.isEmpty() || shape.max(net.minecraft.core.Direction.Axis.Y) < 0.95
			|| (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof FenceGateBlock) && state.isPathfindable(PathComputationType.LAND);
	}

	private static boolean stands(ServerLevel level, BlockPos pos) {
		return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || !level.getFluidState(pos).isEmpty()
			|| !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty();
	}

	/** Remembers a won fight, so that a place where many mobs die soon counts as a farm. */
	static void won(ServerLevel level, BlockPos pos) {
		ArrayDeque<Win> wins = WINS.computeIfAbsent(level.dimension(), d -> new ArrayDeque<>());
		wins.add(new Win(pos.immutable(), level.getGameTime()));
	}

	static int wins(ServerLevel level, BlockPos pos) {
		ArrayDeque<Win> wins = WINS.get(level.dimension());
		if (wins == null) {
			return 0;
		}
		long now = level.getGameTime();
		while (!wins.isEmpty() && now - wins.peek().time > WIN_MEMORY) {
			wins.poll();
		}
		int near = 0;
		for (Win win : wins) {
			if (win.pos.closerThan(pos, WIN_RANGE)) {
				near++;
			}
		}
		return near;
	}
}
