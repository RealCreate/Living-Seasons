package net.livingseasons.band;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandPayloads.Tell;
import net.livingseasons.band.BandPayloads.Tell.Command;
import net.livingseasons.band.Member.Order;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.Fights;
import net.livingseasons.guards.Guard;
import net.livingseasons.story.Stories;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** Companions and soldiers: who is in a band, what they are told, and that they are there when they should be. */
public final class Bands {
	public static final AttachmentType<Band> BAND = AttachmentRegistry.<Band>create(LivingSeasons.id("band"), b -> b
		.persistent(Band.CODEC).copyOnDeath().initializer(() -> Band.EMPTY).syncWith(Band.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	private static final int CHARGE_TICKS = 700;
	/** From here a player who comes back finds those who hold a place. */
	private static final int NEAR_POST = 72;

	public static final Item WAR_HORN = register("war_horn", p -> new WarHorn(p.stacksTo(1).rarity(Rarity.UNCOMMON)));
	public static final Item FOOTMAN_OATH = register("footman_oath", p -> new Oath(p.stacksTo(16), Role.FOOTMAN));
	public static final Item ARCHER_OATH = register("archer_oath", p -> new Oath(p.stacksTo(16), Role.ARCHER));

	/** Those who are in the world now, by player and member. */
	private static final Map<UUID, Map<Integer, Ally>> OUT = new HashMap<>();
	private static final Map<UUID, Long> CHARGING = new HashMap<>();

	private Bands() {
	}

	private static Item register(String name, Function<Item.Properties, Item> make) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, make.apply(new Item.Properties().setId(key)));
	}

	public static void init() {
		BandConfig.load();
		FabricDefaultAttributeRegistry.register(Ally.TYPE, Ally.attributes());
		PayloadTypeRegistry.clientboundPlay().register(BandPayloads.Open.TYPE, BandPayloads.Open.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BandPayloads.News.TYPE, BandPayloads.News.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Tell.TYPE, Tell.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Tell.TYPE, (payload, context) -> tell(context.player(), payload.member(), payload.command()));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(WAR_HORN);
			output.accept(FOOTMAN_OATH);
			output.accept(ARCHER_OATH);
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if ((server.getTickCount() + player.getId()) % 10 == 0) {
					muster(player);
				}
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			Map<Integer, Ally> out = OUT.remove(handler.player.getUUID());
			if (out != null) {
				out.values().forEach(Entity::discard);
			}
			CHARGING.remove(handler.player.getUUID());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			OUT.clear();
			CHARGING.clear();
		});
		// An arrow of theirs that goes astray harms nobody they fight for.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(source.getEntity() instanceof Ally) || !Ally.isFriend(entity));
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (!(killed instanceof Enemy)) {
				return;
			}
			ServerPlayer player = killer instanceof Ally ally ? ally.leader() : killer instanceof ServerPlayer p ? p : null;
			int danger = Fights.rewardLevel(killed, player);
			if (player == null || danger < 0) {
				return;
			}
			int won = killer instanceof Ally ally ? ally.member() : 0;
			teach(player, m -> m.id() == won ? 3 + Danger.worth(danger) / 2 : 1);
			if (killer instanceof Ally) {
				Stories.slew(player, killed);
			}
		});
	}

	public static Band of(Player player) {
		return player.getAttachedOrElse(BAND, Band.EMPTY);
	}

	private static void set(ServerPlayer player, Band band) {
		player.setAttached(BAND, band);
	}

	static int levelOf(ServerPlayer player, int id) {
		Member m = of(player).get(id);
		return m == null ? 1 : m.level();
	}

	private static Map<Integer, Ally> out(ServerPlayer player) {
		return OUT.computeIfAbsent(player.getUUID(), u -> new HashMap<>());
	}

	/** Those of a player's band who are in the world now. */
	public static List<Ally> around(ServerPlayer player) {
		return out(player).values().stream().filter(a -> !a.isRemoved() && a.isAlive()).toList();
	}

	public static void say(Player player, Component text, boolean good) {
		player.sendOverlayMessage(text.copy().withStyle(good ? ChatFormatting.GREEN : ChatFormatting.GOLD));
	}

	// --- Being there ---

	/** Makes everyone appear who should be with a player, and lets those go who should not. */
	private static void muster(ServerPlayer player) {
		Band band = of(player);
		Map<Integer, Ally> out = out(player);
		if (band.members().isEmpty() && out.isEmpty()) {
			return;
		}
		ServerLevel level = player.level();
		long now = level.getGameTime();
		boolean here = player.isAlive() && !player.isSpectator();
		out.entrySet().removeIf(e -> {
			Ally ally = e.getValue();
			Member m = band.get(e.getKey());
			if (!ally.isRemoved() && (m == null || !m.isOut(now) || !here || ally.level() != level && m.order() == Order.FOLLOW)) {
				ally.discard();
			}
			return ally.isRemoved();
		});
		if (!here) {
			return;
		}
		Band changed = band;
		for (Member m : band.members()) {
			Ally ally = out.get(m.id());
			if (ally != null) {
				float part = ally.getHealth() / ally.getMaxHealth();
				if (ally.isAlive() && (Math.abs(part - m.health()) > 0.1f || part >= 1 && m.health() < 1)) {
					changed = changed.with(m.withHealth(part));
				}
				continue;
			}
			if (!m.isOut(now)) {
				continue;
			}
			BlockPos at;
			if (m.order() == Order.HOLD && m.post().isPresent()) {
				GlobalPos post = m.post().get();
				if (post.dimension() != level.dimension() || !post.pos().closerToCenterThan(player.position(), NEAR_POST) || !level.isLoaded(post.pos()) || !level.isPositionEntityTicking(post.pos())) {
					continue;
				}
				at = post.pos();
			} else if (player.onGround() || player.isPassenger()) {
				at = player.blockPosition();
			} else {
				continue;
			}
			Vec3 spot = Guard.placeNear(level, at, m.order() == Order.HOLD ? 1 : 4);
			Ally fresh = spot == null ? null : make(level, spot, player.getYRot());
			if (fresh != null) {
				fresh.join(player, m);
				fresh.update(m);
				if (level.addFreshEntity(fresh)) {
					out.put(m.id(), fresh);
				}
			}
		}
		if (changed != band) {
			set(player, changed);
		}
		Long until = CHARGING.get(player.getUUID());
		if (until != null && now > until) {
			CHARGING.remove(player.getUUID());
		}
	}

	private static @Nullable Ally make(ServerLevel level, Vec3 at, float yaw) {
		Ally ally = Ally.TYPE.create(level, EntitySpawnReason.EVENT);
		if (ally != null) {
			ally.snapTo(at.x, at.y, at.z, yaw, 0);
			ally.setYHeadRot(yaw);
		}
		return ally;
	}

	/** Someone who stands somewhere until this player speaks to them. */
	public static @Nullable Ally place(ServerPlayer player, Role role, BlockPos around) {
		Vec3 at = Guard.placeNear(player.level(), around, 5);
		Ally ally = at == null ? null : make(player.level(), at, player.getRandom().nextFloat() * 360);
		if (ally == null) {
			return null;
		}
		ally.waitFor(player, role);
		return player.level().addFreshEntity(ally) ? ally : null;
	}

	// --- Joining and leaving ---

	/** A companion joins for good. */
	public static void join(ServerPlayer player, Role role, @Nullable Ally from) {
		Band band = of(player);
		if (band.companion(role) != null) {
			if (from != null) {
				from.discard();
			}
			return;
		}
		boolean room = companionsOut(player, 0) < BandConfig.INSTANCE.mostCompanions;
		Member m = new Member(band.next(), role, 0, 1 + band.members().stream().filter(o -> o.role().companion).mapToInt(o -> o.level() / 2).max().orElse(0), 0,
			room ? Order.FOLLOW : Order.REST, java.util.Optional.empty(), 0, 1);
		set(player, band.plus(m));
		if (from != null) {
			if (room) {
				from.join(player, m);
				from.update(m);
				out(player).put(m.id(), from);
			} else {
				from.discard();
			}
		}
	}

	private static long companionsOut(ServerPlayer player, int but) {
		return of(player).members().stream().filter(m -> m.role().companion && m.id() != but && m.order() != Order.REST).count();
	}

	/** How many soldiers this player can lead by now. */
	public static int mostSoldiers(Player player) {
		BandConfig cfg = BandConfig.INSTANCE;
		return Math.min(cfg.mostSoldiers, cfg.firstSoldiers + cfg.soldiersPerChapter * Stories.chaptersDone(player));
	}

	private static boolean recruit(ServerPlayer player, Role role) {
		Band band = of(player);
		if (band.soldiers() >= mostSoldiers(player)) {
			say(player, Component.translatable("livingseasons.band.enough", mostSoldiers(player)), false);
			return false;
		}
		Member m = new Member(band.next(), role, player.getRandom().nextInt(Ally.LOOKS), 1, 0, Order.FOLLOW, java.util.Optional.empty(), 0, 1);
		set(player, band.plus(m));
		say(player, Component.translatable("livingseasons.band.sworn", role.title(), band.soldiers() + 1, mostSoldiers(player)), true);
		player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1, 0.9f);
		net.livingseasons.deeds.Deeds.event(player, "soldier", role.getSerializedName(), 1);
		Stories.recruited(player);
		return true;
	}

	/** One of them has fallen: a soldier is gone, a companion comes back after a while. */
	static void fell(MinecraftServer server, @Nullable UUID leader, int id, Component how) {
		ServerPlayer player = leader == null ? null : server.getPlayerList().getPlayer(leader);
		Band band = player == null ? null : of(player);
		Member m = band == null ? null : band.get(id);
		if (m == null) {
			return;
		}
		out(player).remove(id);
		if (m.role().companion) {
			int minutes = BandConfig.INSTANCE.recoverMinutes;
			set(player, band.with(m.fell(player.level().getGameTime() + minutes * 1200L)));
			player.sendSystemMessage(Component.translatable("livingseasons.band.fell", m.title(), minutes).withStyle(ChatFormatting.GOLD));
		} else {
			set(player, band.without(id));
			player.sendSystemMessage(how.copy().withStyle(ChatFormatting.GRAY));
		}
	}

	/** Everyone who is out learns something. */
	public static void teach(ServerPlayer player, java.util.function.ToIntFunction<Member> how) {
		Band band = of(player);
		Band after = band;
		for (Ally ally : around(player)) {
			Member m = band.get(ally.member());
			if (m == null || m.level() >= Member.MAX_LEVEL || ally.distanceToSqr(player) > 64 * 64) {
				continue;
			}
			Member better = m.learned(how.applyAsInt(m));
			after = after.with(better);
			if (better.level() > m.level()) {
				ally.update(better);
				ally.heal(ally.getMaxHealth());
				ally.level().playSound(null, ally.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.5f, 1.3f);
				((ServerLevel) ally.level()).sendParticles(ParticleTypes.HAPPY_VILLAGER, ally.getX(), ally.getY(1), ally.getZ(), 10, 0.4, 0.4, 0.4, 0);
				if (m.role().companion) {
					say(player, Component.translatable("livingseasons.band.level", m.title(), better.level()), true);
				}
			}
		}
		if (after != band) {
			set(player, after);
		}
	}

	// --- Orders ---

	public static boolean isCharging(ServerPlayer player) {
		return CHARGING.getOrDefault(player.getUUID(), 0L) > player.level().getGameTime();
	}

	static void tell(ServerPlayer player, int id, Command command) {
		if (!player.isAlive() || player.isSpectator()) {
			return;
		}
		Band band = of(player);
		if (command == Command.CHARGE) {
			CHARGING.put(player.getUUID(), player.level().getGameTime() + CHARGE_TICKS);
			command = Command.FOLLOW;
		} else if (id == 0) {
			CHARGING.remove(player.getUUID());
		}
		GlobalPos here = GlobalPos.of(player.level().dimension(), player.blockPosition());
		for (Member m : band.members()) {
			// An order for everyone wakes nobody who rests.
			if (id == 0 ? m.order() == Order.REST : m.id() != id) {
				continue;
			}
			if (command == Command.DISMISS) {
				if (!m.role().companion && id != 0) {
					band = band.without(id);
				}
				continue;
			}
			Order order = switch (command) {
				case HOLD -> Order.HOLD;
				case REST -> Order.REST;
				default -> Order.FOLLOW;
			};
			if (m.order() == Order.REST && order != Order.REST && m.role().companion && companionsOut(player, m.id()) >= BandConfig.INSTANCE.mostCompanions) {
				say(player, Component.translatable("livingseasons.band.too_many", BandConfig.INSTANCE.mostCompanions), false);
				continue;
			}
			Ally ally = out(player).get(m.id());
			// One at a time they stay where they stand, all together they gather around you.
			GlobalPos post = order != Order.HOLD ? null : id != 0 && ally != null && !ally.isRemoved() ? GlobalPos.of(ally.level().dimension(), ally.blockPosition())
				: GlobalPos.of(here.dimension(), spread(player, m.id()));
			Member told = m.order() == Order.REST ? m.told(order, post).withHealth(1) : m.told(order, post);
			band = band.with(told);
			if (ally != null && !ally.isRemoved()) {
				ally.update(told);
				if (order != Order.HOLD) {
					ally.getNavigation().stop();
				}
			}
		}
		set(player, band);
		muster(player);
	}

	/** Soldiers stay at these places, by their number in the band. With no places at all, every soldier who holds one comes back. */
	public static void post(ServerPlayer player, Map<Integer, GlobalPos> posts) {
		Band band = of(player);
		for (Member m : band.members()) {
			if (m.role().companion || posts.isEmpty() && m.order() != Order.HOLD || !posts.isEmpty() && !posts.containsKey(m.id())) {
				continue;
			}
			Member told = posts.isEmpty() ? m.told(Order.FOLLOW, null) : m.told(Order.HOLD, posts.get(m.id()));
			band = band.with(m.order() == Order.REST ? told.withHealth(1) : told);
			Ally ally = out(player).get(m.id());
			if (ally != null && !ally.isRemoved()) {
				ally.update(told);
				ally.getNavigation().stop();
				if (!posts.isEmpty()) {
					BlockPos at = posts.get(m.id()).pos();
					ally.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
				}
			}
		}
		set(player, band);
		muster(player);
	}

	/** A place in the rows around a player who tells everyone to hold. */
	private static BlockPos spread(ServerPlayer player, int id) {
		double angle = id * 2.4;
		double far = 1.5 + Math.sqrt(id % 24) * 0.9;
		BlockPos at = BlockPos.containing(player.getX() + Math.cos(angle) * far, player.getY() + 0.1, player.getZ() + Math.sin(angle) * far);
		return player.level().getBlockState(at).getCollisionShape(player.level(), at).isEmpty() ? at : player.blockPosition();
	}

	/** A player speaks to one of them. */
	static void clicked(ServerPlayer player, Ally ally) {
		if (ally.isWaiting()) {
			Stories.met(player, ally);
			return;
		}
		Member m = of(player).get(ally.member());
		if (m == null || Stories.gave(player, ally)) {
			return;
		}
		if (player.isSecondaryUseActive()) {
			ServerPlayNetworking.send(player, new BandPayloads.Open());
			return;
		}
		boolean hold = m.order() == Order.FOLLOW;
		tell(player, m.id(), hold ? Command.HOLD : Command.FOLLOW);
		say(player, Component.translatable(hold ? "livingseasons.band.holds" : "livingseasons.band.follows", m.title()), true);
	}

	// --- Items ---

	/** Blown at an enemy it sends everyone against them, otherwise it has them hold and follow by turns. */
	private static final class WarHorn extends Item {
		WarHorn(Properties properties) {
			super(properties);
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (!(player instanceof ServerPlayer server)) {
				return InteractionResult.SUCCESS;
			}
			if (player.isSecondaryUseActive()) {
				ServerPlayNetworking.send(server, new BandPayloads.Open());
				return InteractionResult.SUCCESS_SERVER;
			}
			player.getCooldowns().addCooldown(player.getItemInHand(hand), 30);
			Band band = of(player);
			if (band.members().stream().noneMatch(m -> m.isOut(level.getGameTime()))) {
				say(player, Component.translatable("livingseasons.band.nobody"), false);
				return InteractionResult.SUCCESS_SERVER;
			}
			boolean foe = foeAhead(server);
			boolean follow = band.members().stream().anyMatch(m -> m.order() == Order.FOLLOW);
			Command command = foe ? Command.CHARGE : follow ? Command.HOLD : Command.FOLLOW;
			tell(server, 0, command);
			say(player, Component.translatable("livingseasons.band.horn." + command.name().toLowerCase(java.util.Locale.ROOT)), true);
			level.playSound(null, player.blockPosition(), SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(foe ? 2 : follow ? 0 : 1).value(), SoundSource.PLAYERS, 2, 1);
			return InteractionResult.SUCCESS_SERVER;
		}

		/** Whether the player looks at a monster, about. */
		private static boolean foeAhead(ServerPlayer player) {
			Vec3 look = player.getLookAngle();
			Vec3 eyes = player.getEyePosition();
			return !player.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, player.getBoundingBox().inflate(44), m -> {
				if (!(m instanceof Enemy) || !m.isAlive()) {
					return false;
				}
				Vec3 to = m.getBoundingBox().getCenter().subtract(eyes);
				return to.normalize().dot(look) > 0.93 && player.hasLineOfSight(m);
			}).isEmpty();
		}
	}

	/** A soldier's word, bought from a smith or a fletcher. */
	private static final class Oath extends Item {
		private final Role role;

		Oath(Properties properties, Role role) {
			super(properties);
			this.role = role;
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (!(player instanceof ServerPlayer server)) {
				return InteractionResult.SUCCESS;
			}
			if (!recruit(server, role)) {
				return InteractionResult.FAIL;
			}
			player.getItemInHand(hand).consume(1, player);
			return InteractionResult.SUCCESS_SERVER;
		}
	}
}
