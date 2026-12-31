package net.livingseasons.danger;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneDrops;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Dragons;
import net.livingseasons.dragon.Elder;
import net.livingseasons.dragonarmor.DragonArmor;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Mobs with the mark of a dragon. They come near players who have beaten the elder dragon, outside the home lands. Cracks
 * glow in their skin in a color that fits them, from the feet up and higher with more wins, and they breathe
 * what that kind breathes. The mark is only a look until a player fights them for real, so a farm that catches one works
 * as with any other.
 */
public final class DragonMarks {
	private static final TagKey<EntityType<?>> CAN_BE_MARKED = TagKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("can_be_dragon_marked"));
	/** The kind of dragon whose mark a mob has. Clients know it too, to color the cracks when they flare up. */
	public static final AttachmentType<DragonKind> MARK = AttachmentRegistry.create(LivingSeasons.id("dragon_mark"),
		b -> b.persistent(DragonKind.CODEC).syncWith(DragonKind.STREAM_CODEC, AttachmentSyncPredicate.all()));
	/** How far it has turned, from 0 with burnt feet to {@link #STEPS} - 1 for all of it. */
	public static final AttachmentType<Integer> STEP = AttachmentRegistry.create(LivingSeasons.id("dragon_mark_step"),
		b -> b.persistent(Codec.INT).syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()));
	/** The wins over the elder dragon from which each step is seen. */
	private static final int[] STEP_FROM = {1, 2, 4, 7, 11, 16};
	public static final int STEPS = STEP_FROM.length;
	/** While it draws breath and breathes, for clients: the cracks flare up in the color of its dragon. */
	public static final AttachmentType<Boolean> BREATHING = AttachmentRegistry.create(LivingSeasons.id("dragon_mark_breathing"), b -> b.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));
	/** Set once it was decided, so that a mob does not get another chance every time it loads. */
	private static final AttachmentType<Boolean> DECIDED = AttachmentRegistry.<Boolean>create(LivingSeasons.id("dragon_mark_decided"), b -> b.persistent(Codec.BOOL));

	/** A mob is as strong as the closest player this near makes it. */
	private static final double NEAR = 160;
	private static final double REACH = 8;
	/** How long it draws breath, so that you see it coming, and how long it breathes out, in ticks. */
	private static final int DRAW = 24, BREATHE = 14;
	private static final int REST = 110;
	private static final float DAMAGE = 4;

	private static final class Breath {
		int rest = 40;
		/** Counts up from 1 while it draws breath and breathes out. */
		int at;
		Vec3 aim = Vec3.ZERO;
	}

	private static final Map<Mob, Breath> LOADED = new WeakHashMap<>();

	private DragonMarks() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob && mob.is(CAN_BE_MARKED)) {
				if (!mob.hasAttached(MARK)) {
					mark(mob, level);
				} else {
					LOADED.put(mob, new Breath());
				}
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof Mob mob) {
				LOADED.remove(mob);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LOADED.clear());
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (Map.Entry<Mob, Breath> e : List.copyOf(LOADED.entrySet())) {
				Mob mob = e.getKey();
				if (mob != null && mob.isAlive() && !mob.isNoAi() && mob.level() instanceof ServerLevel level) {
					tick(level, mob, mob.getAttachedOrElse(MARK, DragonKind.VOID), e.getValue());
				}
			}
		});
	}

	// --- Who has one ---

	/** The player whose world a mob belongs to. */
	private static @Nullable ServerPlayer nearest(Mob mob, ServerLevel level) {
		ServerPlayer best = null;
		double least = NEAR * NEAR;
		for (ServerPlayer player : level.players()) {
			double far = player.distanceToSqr(mob);
			if (far < least && !player.isSpectator()) {
				best = player;
				least = far;
			}
		}
		return best;
	}

	/** One in seventeen after the first win, and one in five after fifteen. */
	static float chance(int wins) {
		return wins <= 0 ? 0 : Math.min(0.2f, 0.05f + 0.01f * wins);
	}

	/** Decides once for each mob whether it gets a mark. Returns whether it has one now. */
	static boolean mark(Mob mob, ServerLevel level) {
		if (mob.hasAttached(MARK)) {
			return true;
		}
		if (!Danger.on() || !SeasonsConfig.INSTANCE.worldGrowsStronger || !mob.is(CAN_BE_MARKED) || mob.hasAttached(DECIDED) || mob.isNoAi() || mob.hasCustomName()) {
			return false;
		}
		ServerPlayer player = nearest(mob, level);
		int wins = player == null ? 0 : Elder.wins(player);
		if (wins == 0 || Danger.level(level, mob.blockPosition()) == 0) {
			return false;
		}
		mob.setAttached(DECIDED, true);
		RandomSource random = mob.getRandom();
		if (random.nextFloat() >= chance(wins)) {
			return false;
		}
		give(mob, DragonKind.of(random.nextInt(DragonKind.values().length)), step(wins));
		return true;
	}

	/** How far mobs have turned near someone with so many wins. */
	public static int step(int wins) {
		int step = 0;
		while (step + 1 < STEPS && wins >= STEP_FROM[step + 1]) {
			step++;
		}
		return step;
	}

	public static void give(Mob mob, DragonKind kind, int step) {
		mob.setAttached(STEP, step);
		mob.setAttached(MARK, kind);
		LOADED.put(mob, new Breath());
	}

	// --- What it does ---

	static float toughness(Mob mob) {
		return mob.hasAttached(MARK) ? 1.5f : 1f;
	}

	static float power(Mob mob) {
		return mob.hasAttached(MARK) ? 1.2f : 1f;
	}

	private static void tick(ServerLevel level, Mob mob, DragonKind kind, Breath breath) {
		if (breath.at == 0) {
			LivingEntity target = mob.getTarget();
			if (--breath.rest <= 0 && mob.tickCount % 5 == 0 && Fights.isFighting(mob) && isFoe(target)
				&& mob.distanceToSqr(target) < (REACH - 1) * (REACH - 1) && mob.hasLineOfSight(target)) {
				breath.at = 1;
				mob.setAttached(BREATHING, true);
				mob.playSound(kind.roar(), 1f, 0.6f);
			}
			return;
		}
		Vec3 mouth = mob.getEyePosition().add(0, -0.15, 0);
		ParticleOptions fire = ColorParticleOption.create(Dragons.FIRE, 0xff000000 | kind.color), spark = ColorParticleOption.create(Dragons.SPARK, 0xff000000 | kind.hot);
		if (breath.at <= DRAW) {
			// It stands and draws light in from all around. Where it will breathe is settled a moment before, so that you can step aside.
			mob.getNavigation().stop();
			LivingEntity target = mob.getTarget();
			if (target != null && breath.at <= DRAW - 6) {
				mob.getLookControl().setLookAt(target, 60, 60);
				breath.aim = target.getEyePosition().subtract(0, 0.4, 0).subtract(mouth).normalize();
			}
			if (breath.aim == Vec3.ZERO || !Fights.isFighting(mob)) {
				end(mob, breath);
				return;
			}
			RandomSource random = mob.getRandom();
			Vec3 from = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
			Vec3 at = mouth.add(from.scale(1.3));
			level.sendParticles(spark, at.x, at.y, at.z, 0, -from.x, -from.y, -from.z, 0.12);
			breath.at++;
			return;
		}
		if (breath.at == DRAW + 1) {
			level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), kind.roar(), SoundSource.HOSTILE, 1.4f, 1f);
		}
		RandomSource random = mob.getRandom();
		for (int i = 0; i < 4; i++) {
			Vec3 way = breath.aim.add(0.16 * random.nextGaussian(), 0.1 * random.nextGaussian(), 0.16 * random.nextGaussian());
			level.sendParticles(i == 3 ? kind.breath() : fire, mouth.x + breath.aim.x * 0.5, mouth.y, mouth.z + breath.aim.z * 0.5, 0, way.x, way.y, way.z, 0.5);
		}
		if (breath.at == DRAW + 6) {
			burn(level, mob, kind, mouth, breath.aim);
		}
		if (++breath.at > DRAW + BREATHE) {
			end(mob, breath);
		}
	}

	private static void end(Mob mob, Breath breath) {
		mob.removeAttached(BREATHING);
		breath.at = 0;
		breath.rest = REST;
		breath.aim = Vec3.ZERO;
	}

	private static boolean isFoe(@Nullable Entity e) {
		return e instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator() || e instanceof Ally;
	}

	private static void burn(ServerLevel level, Mob mob, DragonKind kind, Vec3 mouth, Vec3 aim) {
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(REACH), DragonMarks::isFoe)) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(mouth);
			if (to.length() <= REACH && (to.length() < 1.2 || to.normalize().dot(aim) > 0.86) && mob.hasLineOfSight(e)
				&& e.hurtServer(level, mob.damageSources().mobAttack(mob), DAMAGE)) {
				kind.touch(level, e, mob);
			}
		}
	}

	// --- What it leaves ---

	/** The hoard of a marked mob that a player beat in a fair fight. */
	static void loot(Mob mob, ServerPlayer player, int danger, RandomSource random, List<ItemStack> drops) {
		DragonKind kind = mob.getAttached(MARK);
		if (kind == null) {
			return;
		}
		float worth = Danger.worth(danger);
		if (random.nextFloat() < 0.5f) {
			drops.add(new ItemStack(DragonArmor.SCALES.get(kind)));
		}
		if (random.nextFloat() < 0.15f + 0.005f * worth) {
			drops.add(new ItemStack(DragonArmor.SCALE));
		}
		if (random.nextFloat() < 0.15f + 0.005f * worth) {
			drops.add(MobArmor.hoarded(player.level(), danger, random));
		}
		if (RuneConfig.INSTANCE.runes && random.nextFloat() < 0.2f + 0.01f * worth) {
			Holder<Enchantment> rune = RuneDrops.random(player.level(), false, random);
			if (rune != null) {
				drops.add(Carving.stack(rune, true, 1));
			}
		}
		Deeds.event(player, "marked", kind.getSerializedName(), 1);
	}
}
