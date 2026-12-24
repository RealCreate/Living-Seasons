package net.livingseasons.skills;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.paths.Paths;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.runes.Runestones;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** The Riding skill: faster mounts, their perks, the whistle that calls one, and proud mounts that turn a beginner away. */
public final class Riding {
	private static final int BLOCKS_PER_XP = 8;
	/** Blocks ridden are counted in lots of this many. */
	private static final int LOT = 40;
	/** Further than this in a quarter of a second is a teleport, not a ride. */
	private static final double LEAP = 30;
	private static final int CALL_REST = 1200;
	/** How long to wait for the place where a called mount stands to load. */
	private static final int CALL_WAIT = 200;

	/** The mount a player rode last, and where it was. */
	private record LastMount(UUID id, ResourceKey<Level> dimension, BlockPos pos) {
		private static final Codec<LastMount> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(LastMount::id),
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(LastMount::dimension),
			BlockPos.CODEC.fieldOf("pos").forGetter(LastMount::pos)
		).apply(i, LastMount::new));
	}

	private static final AttachmentType<LastMount> LAST_MOUNT = AttachmentRegistry.<LastMount>create(LivingSeasons.id("last_mount"), b -> b
		.persistent(LastMount.CODEC).copyOnDeath());

	/** Someone on an animal right now. */
	private static final class Ride {
		final LivingEntity mount;
		Vec3 at;
		double blocks;

		Ride(LivingEntity mount) {
			this.mount = mount;
			this.at = mount.position();
		}
	}

	private static final Map<ServerPlayer, Ride> RIDES = new WeakHashMap<>();
	/** Game time of each player's last whistle, by id, so that rejoining does not reset it. */
	private static final Map<UUID, Long> CALLED = new HashMap<>();
	/** Players waiting for their mount to load, and until when. */
	private static final Map<UUID, Long> WAITING = new HashMap<>();

	private Riding() {
	}

	static void init() {
		MountDemand.init();
		PayloadTypeRegistry.clientboundPlay().register(MountDemand.Refused.TYPE, MountDemand.Refused.CODEC);
	}

	/** Forgets everything when a world closes. */
	static void clear() {
		RIDES.clear();
		CALLED.clear();
		WAITING.clear();
	}

	// --- Proud mounts ---

	/** Whether this animal lets the player near. If not, it tells them what is missing. */
	private static boolean accepts(ServerPlayer player, Entity mount) {
		MountDemand demand = MountDemand.of(mount);
		if (demand == null || player.isCreative() || demand.metBy(Skills.data(player))) {
			return true;
		}
		ServerPlayNetworking.send(player, new MountDemand.Refused(mount.getDisplayName(), demand));
		return false;
	}

	/** Whether the player may sit down on this animal. Someone who does not steer only comes along, which is always fine. */
	public static boolean mayMount(ServerPlayer player, Entity mount) {
		return mount.getPassengers().stream().anyMatch(p -> p instanceof Player) || accepts(player, mount);
	}

	private static boolean isWild(Mob mob) {
		// A wild dragon belongs to nobody and never will, so it asks for nothing.
		if (mob instanceof Dragon dragon && dragon.isWild()) {
			return false;
		}
		return mob instanceof TamableAnimal pet ? !pet.isTame() : mob instanceof AbstractHorse horse && !horse.isTamed();
	}

	/**
	 * A click on an animal. Taming a proud one takes the same skills as riding it, and it turns you away before it eats your food.
	 * With Luck, the food you give to a wild mount is sometimes not used up.
	 */
	public static InteractionResult interact(Mob mob, Player who, InteractionHand hand, Supplier<InteractionResult> original) {
		if (!(who instanceof ServerPlayer player) || !SkillsConfig.INSTANCE.skills || !isWild(mob)) {
			return original.get();
		}
		if (!accepts(player, mob)) {
			return InteractionResult.FAIL;
		}
		if (!(mob instanceof AbstractHorse) && MountDemand.of(mob) == null) {
			return original.get();
		}
		ItemStack before = player.getItemInHand(hand).copy();
		InteractionResult result = original.get();
		ItemStack after = player.getItemInHand(hand);
		if (!player.isCreative() && mob.isAlive() && !before.isEmpty() && before.getMaxStackSize() > 1 && before.getCount() - after.getCount() == 1
			&& (after.isEmpty() || ItemStack.isSameItemSameComponents(before, after))
			&& player.getRandom().nextFloat() < 0.5f * Skills.data(player).power(Skill.LUCK)) {
			player.setItemInHand(hand, before);
			player.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, mob.getX(), mob.getY(0.8), mob.getZ(), 6, mob.getBbWidth() / 2, 0.3, mob.getBbWidth() / 2, 0);
		}
		return result;
	}

	/** Called once a player sits on something. */
	public static void onMounted(ServerPlayer player, Entity mount) {
		if (SkillsConfig.INSTANCE.skills && mount instanceof AbstractHorse horse && !horse.isTamed() && Skills.data(player).has(Perk.HORSE_WHISPERER)) {
			horse.tameWithName(player);
		}
	}

	static void onTamed(ServerPlayer player, Animal animal) {
		if (animal instanceof AbstractHorse || MountDemand.of(animal) != null) {
			Skills.addXp(player, Skill.RIDING, 40);
		}
	}

	static void onKill(ServerPlayer player, LivingEntity killed) {
		if (steered(player) != null) {
			Skills.addXp(player, Skill.RIDING, 10);
			Skills.trialEvent(player, Skill.RIDING, Trial.Kind.KILL, key(killed), 1, 1);
		}
	}

	private static String key(Entity entity) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
	}

	/** The animal this player steers, or null. */
	private static @Nullable LivingEntity steered(ServerPlayer player) {
		return player.getVehicle() instanceof LivingEntity mount && mount.getControllingPassenger() == player ? mount : null;
	}

	// --- While riding ---

	static void tick(MinecraftServer server) {
		int now = server.getTickCount();
		if (!WAITING.isEmpty() && now % 5 == 0) {
			WAITING.entrySet().removeIf(e -> {
				ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
				return player == null || arrive(player, player.level().getGameTime() >= e.getValue());
			});
		}
		if (now % 5 != 0) {
			return;
		}
		// Whoever left the game or got off gives the speed back.
		for (Iterator<Map.Entry<ServerPlayer, Ride>> it = RIDES.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			if (e.getKey().isRemoved() || steered(e.getKey()) != e.getValue().mount) {
				end(e.getKey(), e.getValue());
				it.remove();
			}
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			LivingEntity mount = steered(player);
			if (mount == null || !SkillsConfig.INSTANCE.skills) {
				continue;
			}
			Ride ride = RIDES.get(player);
			if (ride == null) {
				ride = new Ride(mount);
				RIDES.put(player, ride);
				remember(player, mount);
			}
			count(player, ride);
			SkillData data = Skills.data(player);
			strengthen(mount, Leveling.bonus(data, Skill.RIDING, SkillsConfig.INSTANCE.mountSpeedAtMax) + Paths.bonus(player, Path.RIDER), data.value(Upgrade.HIGH_LEAP), data.value(Upgrade.BARDING));
			if (now % 40 == 0 && data.has(Perk.GOOD_CARE) && mount.getHealth() < mount.getMaxHealth()) {
				mount.heal(1f);
			}
			if (now % 40 == 0 && Paths.has(player, PathPerk.KIND_HAND) && mount.getHealth() < mount.getMaxHealth()) {
				mount.heal(1f);
			}
		}
	}

	private static void count(ServerPlayer player, Ride ride) {
		Vec3 here = ride.mount.position();
		double way = here.distanceTo(ride.at);
		ride.at = here;
		if (way >= LEAP) {
			return;
		}
		ride.blocks += way;
		if (ride.blocks >= LOT) {
			lot(player, ride);
			remember(player, ride.mount);
		}
	}

	private static void lot(ServerPlayer player, Ride ride) {
		int blocks = (int) ride.blocks;
		if (blocks < BLOCKS_PER_XP) {
			return;
		}
		ride.blocks -= blocks;
		Skills.addXp(player, Skill.RIDING, blocks / BLOCKS_PER_XP, false);
		Skills.trialEvent(player, Skill.RIDING, Trial.Kind.RIDE, key(ride.mount), blocks, player.level().dimension() == Level.OVERWORLD ? 0 : 1);
	}

	/** Driving a cart teaches the same as riding. */
	public static void drove(ServerPlayer player, int blocks) {
		if (SkillsConfig.INSTANCE.skills) {
			Skills.addXp(player, Skill.RIDING, blocks / BLOCKS_PER_XP, false);
			Skills.trialEvent(player, Skill.RIDING, Trial.Kind.RIDE, "cart", blocks, player.level().dimension() == Level.OVERWORLD ? 0 : 1);
		}
	}

	private static void end(ServerPlayer player, Ride ride) {
		strengthen(ride.mount, 0, 0, 0);
		if (!player.isRemoved()) {
			lot(player, ride);
			remember(player, ride.mount);
		}
	}

	private static void strengthen(LivingEntity mount, float speed, float jump, float armor) {
		modify(mount, Attributes.MOVEMENT_SPEED, speed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		modify(mount, Attributes.FLYING_SPEED, speed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		modify(mount, Attributes.JUMP_STRENGTH, jump, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		modify(mount, Attributes.ARMOR, armor, AttributeModifier.Operation.ADD_VALUE);
	}

	private static void modify(LivingEntity mount, Holder<Attribute> attribute, float amount, AttributeModifier.Operation operation) {
		AttributeInstance instance = mount.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		var id = LivingSeasons.id("riding");
		AttributeModifier current = instance.getModifier(id);
		if (current == null ? amount == 0 : current.amount() == amount) {
			return;
		}
		if (amount == 0) {
			instance.removeModifier(id);
		} else {
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
		}
	}

	/** Damage on its way to an animal that someone rides. */
	static float modifyMountDamage(LivingEntity target, float damage) {
		if (target.isVehicle() && target.getControllingPassenger() instanceof ServerPlayer rider) {
			damage *= (Skills.data(rider).has(Perk.WAR_MOUNT) ? 0.6f : 1f) * (Paths.has(rider, PathPerk.STEADY_SEAT) ? 0.75f : 1f);
		}
		return damage;
	}

	// --- The whistle ---

	/** Only your own animals, and those that nobody owns, such as a saddled pig. */
	private static void remember(ServerPlayer player, LivingEntity mount) {
		if (mount.isRemoved() || mount instanceof OwnableEntity pet && pet.getOwnerReference() != null && !pet.getOwnerReference().matches(player)) {
			return;
		}
		player.setAttached(LAST_MOUNT, new LastMount(mount.getUUID(), mount.level().dimension(), mount.blockPosition()));
	}

	/** Whistles for the last mount. If the land where it stands is not loaded, it comes as soon as it is. */
	public static boolean call(ServerPlayer player) {
		if (!SkillsConfig.INSTANCE.skills || !Skills.data(player).has(Perk.WHISTLE) || player.isSpectator() || !player.isAlive()) {
			return say(player, "whistle.no_perk", false);
		}
		LastMount last = player.getAttached(LAST_MOUNT);
		if (last == null) {
			return say(player, "whistle.none", false);
		}
		if (player.getVehicle() != null) {
			return say(player, "whistle.riding", false);
		}
		if (last.dimension != player.level().dimension()) {
			return say(player, "whistle.dimension", false);
		}
		long now = player.level().getGameTime();
		Long before = CALLED.get(player.getUUID());
		if (before != null && now >= before && now - before < CALL_REST && !player.isCreative()) {
			player.sendSystemMessage(Component.translatable("livingseasons.riding.whistle.rest", (CALL_REST - (now - before) + 19) / 20), true);
			return false;
		}
		player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1f, 1.6f);
		if (!arrive(player, false)) {
			player.level().getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(last.pos), 2);
			WAITING.put(player.getUUID(), now + CALL_WAIT);
		}
		return true;
	}

	/** Brings the mount if it is loaded. True when there is nothing left to wait for. */
	private static boolean arrive(ServerPlayer player, boolean lastTry) {
		LastMount last = player.getAttached(LAST_MOUNT);
		ServerLevel level = player.level();
		if (last == null || last.dimension != level.dimension() || !player.isAlive()) {
			return true;
		}
		Entity mount = level.getEntity(last.id);
		if (mount == null || !mount.isAlive()) {
			if (lastTry) {
				player.sendSystemMessage(Component.translatable("livingseasons.riding.whistle.lost", last.pos.getX(), last.pos.getZ()), true);
			}
			return lastTry;
		}
		if (mount.isVehicle() || mount.isPassenger()) {
			say(player, "whistle.busy", false);
			return true;
		}
		Vec3 spot = Runestones.roomNear(level, player.blockPosition(), mount);
		if (spot == null) {
			say(player, "whistle.no_room", false);
			return true;
		}
		float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - spot.z, player.getX() - spot.x)) - 90f;
		if (mount.teleport(new TeleportTransition(level, spot, Vec3.ZERO, yaw, 0f, TeleportTransition.DO_NOTHING)) instanceof LivingEntity there) {
			there.resetFallDistance();
			remember(player, there);
			level.sendParticles(ParticleTypes.POOF, spot.x, spot.y + 0.5, spot.z, 16, there.getBbWidth() / 2, 0.4, there.getBbWidth() / 2, 0.02);
			player.sendSystemMessage(Component.translatable("livingseasons.riding.whistle.comes", there.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
		}
		CALLED.put(player.getUUID(), level.getGameTime());
		return true;
	}

	private static boolean say(ServerPlayer player, String key, boolean result) {
		player.sendSystemMessage(Component.translatable("livingseasons.riding." + key), true);
		return result;
	}
}
