package net.livingseasons.dragonarmor;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Trial;
import net.livingseasons.skills.Upgrade;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What dragon wings do. They glide like Minecraft's own, and beat: a few strong wingbeats that need a rest. Folded they stop
 * arrows from behind, and wrapped around a sneaking player from every side. Spread in flight they stop nothing.
 */
public final class DragonWings {
	public static final AttachmentType<WingState> STATE = AttachmentRegistry.<WingState>create(LivingSeasons.id("wings"), b -> b
		.initializer(() -> WingState.NONE)
		.syncWith(WingState.STREAM_CODEC, AttachmentSyncPredicate.all()));

	private static final class Wearer {
		boolean worn;
		int beatRest;
		int guardRest;
		Vec3 last;
		double flown;
	}

	private record Return(AbstractArrow arrow, ServerPlayer by, Vec3 way) {
	}

	private static final Map<ServerPlayer, Wearer> WEARERS = new WeakHashMap<>();
	/** Arrows to throw back. The game turns a stopped arrow around first, so this waits until it has. */
	private static final List<Return> RETURNS = new ArrayList<>();

	private DragonWings() {
	}

	static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer player && stops(player, source)));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (Return r : RETURNS) {
				if (r.arrow.isAlive() && r.by.isAlive()) {
					r.arrow.setOwner(r.by);
					r.arrow.setDeltaMovement(r.way);
					r.arrow.needsSync = true;
				}
			}
			RETURNS.clear();
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				tick(player);
			}
		});
	}

	public static DragonGear worn(LivingEntity entity) {
		ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
		DragonGear gear = DragonGear.of(chest);
		return gear.wings() ? gear : DragonGear.NONE;
	}

	/** Gliding on dragon wings, and not on something else that glides. */
	public static boolean flying(LivingEntity entity) {
		return entity.isFallFlying() && worn(entity).wings();
	}

	/** Whether the wings are wrapped around the player like a cloak. */
	public static boolean wrapped(LivingEntity entity) {
		return entity.isCrouching() && !entity.isFallFlying() && !entity.isPassenger() && worn(entity).wings();
	}

	public static WingState state(Player player) {
		return player.getAttachedOrElse(STATE, WingState.NONE);
	}

	static int mostBeats(SkillData data) {
		return DragonConfig.INSTANCE.wingbeats + (data.has(Perk.STRONG_PINIONS) ? 1 : 0);
	}

	static int mostGuard(SkillData data, DragonGear gear) {
		return DragonConfig.INSTANCE.guard[gear.shards()] + (data.has(Perk.UNBROKEN_GUARD) ? 4 : 0);
	}

	/** How strong a wingbeat is. The client moves the player, so both sides ask this. */
	public static float strength(Player player) {
		return 1f + Skills.data(player).value(Upgrade.TAILWIND);
	}

	private static void tick(ServerPlayer player) {
		DragonGear gear = worn(player);
		Wearer w = WEARERS.computeIfAbsent(player, p -> new Wearer());
		if (!gear.wings()) {
			if (w.worn) {
				w.worn = false;
				player.removeAttached(STATE);
			}
			return;
		}
		SkillData data = Skills.data(player);
		WingState s = state(player);
		int beats = Math.min(s.beats(), mostBeats(data));
		int guard = Math.min(s.guard(), mostGuard(data, gear));
		if (!w.worn) {
			// Just put on: tired, so that changing armor is no way to rest.
			w.worn = true;
			w.beatRest = w.guardRest = 0;
			w.last = null;
		}
		if (beats < mostBeats(data)) {
			w.beatRest += player.onGround() ? 4 : 1;
			if (w.beatRest >= DragonConfig.INSTANCE.wingbeatRest) {
				w.beatRest = 0;
				beats++;
			}
		}
		if (guard < mostGuard(data, gear) && ++w.guardRest >= DragonConfig.INSTANCE.guardRest) {
			w.guardRest = 0;
			guard++;
		}
		if (beats != s.beats() || guard != s.guard()) {
			player.setAttached(STATE, new WingState(beats, guard, s.strokes(), s.hits()));
		}
		Vec3 now = player.position();
		if (player.isFallFlying() && w.last != null) {
			double moved = now.distanceTo(w.last);
			// A teleport is no flight.
			w.flown += moved < 10 ? moved : 0;
			if (w.flown >= 50) {
				w.flown -= 50;
				Dragoncraft.xp(player, 1, false);
				Dragoncraft.event(player, Trial.Kind.WINGS, "flown", 50);
			}
		}
		w.last = now;
	}

	/** A wingbeat that a player's client asked for and already carried out. */
	static void beat(ServerPlayer player, boolean takeOff) {
		WingState s = state(player);
		if (!worn(player).wings() || s.beats() <= 0 || !takeOff && !player.isFallFlying() || player.isPassenger()) {
			return;
		}
		player.setAttached(STATE, new WingState(player.isCreative() ? s.beats() : s.beats() - 1, s.guard(), s.strokes() + 1, s.hits()));
		player.resetFallDistance();
		ServerLevel level = player.level();
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.8f, takeOff ? 0.9f : 1.2f);
		if (takeOff) {
			level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 24, 0.9, 0.05, 0.9, 0.08);
		}
	}

	// --- Arrows ---

	/** Whether the wings are between the player and where an attack comes from. */
	static boolean covers(ServerPlayer player, DamageSource source) {
		DragonGear gear = worn(player);
		if (!gear.wings() || player.isFallFlying()) {
			return false;
		}
		if (wrapped(player)) {
			return true;
		}
		Vec3 from = source.getDirectEntity() != null ? source.getDirectEntity().position() : source.getSourcePosition();
		if (from == null) {
			return false;
		}
		// An arrow has nearly reached the body, so the way it flies says more than where it is.
		Vec3 way = source.getDirectEntity() instanceof AbstractArrow arrow && arrow.getDeltaMovement().horizontalDistanceSqr() > 0.01
			? arrow.getDeltaMovement().scale(-1) : from.subtract(player.position());
		return way.horizontal().normalize().dot(Vec3.directionFromRotation(0, player.yBodyRot)) < -0.15;
	}

	private static boolean stops(ServerPlayer player, DamageSource source) {
		if (!source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || player.isInvulnerableTo(player.level(), source) || !covers(player, source)) {
			return false;
		}
		WingState s = state(player);
		if (s.guard() <= 0) {
			return false;
		}
		DragonGear gear = worn(player);
		player.setAttached(STATE, new WingState(s.beats(), s.guard() - 1, s.strokes(), s.hits() + 1));
		ServerLevel level = player.level();
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8f, 1.3f);
		if (gear.shards() > 0) {
			level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 0.7f);
		}
		if (source.getDirectEntity() instanceof AbstractArrow arrow) {
			level.sendParticles(ParticleTypes.CRIT, arrow.getX(), arrow.getY(), arrow.getZ(), 6, 0.1, 0.1, 0.1, 0.2);
			if (gear.shards() >= DragonGear.MAX && !(arrow instanceof ThrownTrident) && source.getEntity() instanceof LivingEntity shooter && shooter != player && shooter.isAlive()) {
				Vec3 way = shooter.getEyePosition().subtract(arrow.position());
				RETURNS.add(new Return(arrow, player, way.normalize().scale(1.8).add(0, way.horizontalDistance() * 0.012, 0)));
			}
		}
		Dragoncraft.xp(player, 3, false);
		Dragoncraft.event(player, Trial.Kind.WING_GUARD, "arrow", 1);
		net.livingseasons.deeds.Deeds.event(player, "dragoncraft", "arrow", 1);
		return true;
	}

	/** Shards also soften blows and blasts that the wings are in the way of. */
	static float soften(ServerPlayer player, DamageSource source, float damage) {
		int shards = worn(player).shards();
		return shards > 0 && (source.is(DamageTypeTags.IS_EXPLOSION) || source.getDirectEntity() instanceof LivingEntity) && covers(player, source) ? damage * (1f - 0.15f * shards) : damage;
	}
}
