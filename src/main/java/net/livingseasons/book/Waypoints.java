package net.livingseasons.book;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** The places a player has marked on the map of the book, and the one they follow on the compass ring. */
public final class Waypoints {
	public static final int MOST = 100;
	public static final int NAME_LENGTH = 24;
	public static final int COLORS = 8;
	/** The height of a place that was marked from afar. */
	public static final int UNKNOWN_HEIGHT = -30000;
	/** Closer than this you are there. */
	private static final int ARRIVED = 6;
	private static final int AWAY = 20;

	/**
	 * A marked place.
	 *
	 * @param color  0 to 7
	 * @param onRing whether it shows on the compass ring
	 */
	public record Waypoint(UUID id, String name, int color, ResourceKey<Level> dimension, BlockPos pos, boolean onRing) {
		static final Codec<Waypoint> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Waypoint::id),
			Codec.STRING.fieldOf("name").forGetter(Waypoint::name),
			Codec.INT.optionalFieldOf("color", 0).forGetter(Waypoint::color),
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Waypoint::dimension),
			BlockPos.CODEC.fieldOf("pos").forGetter(Waypoint::pos),
			Codec.BOOL.optionalFieldOf("on_ring", true).forGetter(Waypoint::onRing)
		).apply(i, Waypoint::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Waypoint> STREAM_CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, Waypoint::id, ByteBufCodecs.stringUtf8(64), Waypoint::name, ByteBufCodecs.VAR_INT, Waypoint::color,
			ResourceKey.streamCodec(Registries.DIMENSION), Waypoint::dimension, BlockPos.STREAM_CODEC, Waypoint::pos, ByteBufCodecs.BOOL, Waypoint::onRing, Waypoint::new);

		public Waypoint {
			name = name.replaceAll("[\\p{Cntrl}\u00a7]", "").strip();
			name = name.substring(0, Math.min(NAME_LENGTH, name.length()));
			color = Math.floorMod(color, COLORS);
			pos = pos.immutable();
		}

		public Waypoint named(String name) {
			return new Waypoint(id, name, color, dimension, pos, onRing);
		}

		public Waypoint colored(int color) {
			return new Waypoint(id, name, color, dimension, pos, onRing);
		}

		public Waypoint onRing(boolean onRing) {
			return new Waypoint(id, name, color, dimension, pos, onRing);
		}

		public double distance(Player player) {
			return Math.hypot(pos.getX() + 0.5 - player.getX(), pos.getZ() + 0.5 - player.getZ());
		}
	}

	/** @param followed what the compass ring leads to. A copy, because it can be a runestone as well */
	public record Marks(List<Waypoint> points, Optional<Waypoint> followed) {
		static final Marks NONE = new Marks(List.of(), Optional.empty());
		static final Codec<Marks> CODEC = RecordCodecBuilder.create(i -> i.group(
			Waypoint.CODEC.listOf().optionalFieldOf("points", List.of()).forGetter(Marks::points),
			Waypoint.CODEC.optionalFieldOf("followed").forGetter(Marks::followed)
		).apply(i, Marks::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Marks> STREAM_CODEC = StreamCodec.composite(
			Waypoint.STREAM_CODEC.apply(ByteBufCodecs.list()), Marks::points, ByteBufCodecs.optional(Waypoint.STREAM_CODEC), Marks::followed, Marks::new);

		public @Nullable Waypoint get(@Nullable UUID id) {
			return points.stream().filter(point -> point.id.equals(id)).findFirst().orElse(null);
		}

		public boolean follows(@Nullable UUID id) {
			return followed.isPresent() && followed.get().id.equals(id);
		}

		private Marks with(Waypoint point) {
			List<Waypoint> out = new ArrayList<>(points);
			int at = 0;
			while (at < out.size() && !out.get(at).id.equals(point.id)) {
				at++;
			}
			if (at < out.size()) {
				out.set(at, point);
			} else if (at < MOST) {
				out.add(point);
			}
			return new Marks(List.copyOf(out), follows(point.id) ? Optional.of(point) : followed);
		}

		private Marks without(UUID id) {
			return new Marks(points.stream().filter(point -> !point.id.equals(id)).toList(), follows(id) ? Optional.empty() : followed);
		}
	}

	private static final AttachmentType<Marks> MARKS = AttachmentRegistry.create(LivingSeasons.id("waypoints"),
		b -> b.persistent(Marks.CODEC).copyOnDeath().syncWith(Marks.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));
	/** Who has been away from the place they follow, so that they can arrive there. */
	private static final Set<UUID> ON_THE_WAY = new HashSet<>();

	private Waypoints() {
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String id) {
		return new CustomPacketPayload.Type<>(LivingSeasons.id("waypoint_" + id));
	}

	/** Client to server: a new place, or an old one with another name or color. */
	public record Put(Waypoint point) implements CustomPacketPayload {
		public static final Type<Put> TYPE = id("put");
		public static final StreamCodec<RegistryFriendlyByteBuf, Put> CODEC = Waypoint.STREAM_CODEC.map(Put::new, Put::point);

		@Override
		public Type<Put> type() {
			return TYPE;
		}
	}

	/** Client to server: forget a place. */
	public record Remove(UUID point) implements CustomPacketPayload {
		public static final Type<Remove> TYPE = id("remove");
		public static final StreamCodec<RegistryFriendlyByteBuf, Remove> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Remove::point, Remove::new);

		@Override
		public Type<Remove> type() {
			return TYPE;
		}
	}

	/** Client to server: lead me there, or nowhere any more. */
	public record Follow(Optional<Waypoint> point) implements CustomPacketPayload {
		public static final Type<Follow> TYPE = id("follow");
		public static final StreamCodec<RegistryFriendlyByteBuf, Follow> CODEC = ByteBufCodecs.optional(Waypoint.STREAM_CODEC).map(Follow::new, Follow::point);

		@Override
		public Type<Follow> type() {
			return TYPE;
		}
	}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Put.TYPE, Put.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Remove.TYPE, Remove.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Follow.TYPE, Follow.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Put.TYPE, (payload, context) -> {
			if (!payload.point.name.isEmpty() && Level.isInSpawnableBounds(payload.point.pos.atY(0))) {
				change(context.player(), marks -> marks.with(payload.point));
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(Remove.TYPE, (payload, context) -> change(context.player(), marks -> marks.without(payload.point)));
		ServerPlayNetworking.registerGlobalReceiver(Follow.TYPE, (payload, context) -> {
			ON_THE_WAY.remove(context.player().getUUID());
			change(context.player(), marks -> new Marks(marks.points, payload.point));
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				server.getPlayerList().getPlayers().forEach(player -> {
					Explored.look(player);
					arrive(player);
				});
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ON_THE_WAY.clear());
	}

	/** Known on the server and to the player's own client. */
	public static Marks of(Player player) {
		return player.getAttachedOrElse(MARKS, Marks.NONE);
	}

	private static void change(ServerPlayer player, UnaryOperator<Marks> change) {
		player.setAttached(MARKS, change.apply(of(player)));
	}

	/** Whoever gets to the place they follow needs no more leading. */
	private static void arrive(ServerPlayer player) {
		Waypoint goal = of(player).followed.orElse(null);
		if (goal == null || goal.dimension != player.level().dimension()) {
			return;
		}
		double distance = goal.distance(player);
		if (distance > AWAY) {
			ON_THE_WAY.add(player.getUUID());
		} else if (distance < ARRIVED && ON_THE_WAY.remove(player.getUUID())) {
			change(player, marks -> new Marks(marks.points, Optional.empty()));
			Deeds.add(player, "waypoint_reached", 1);
			player.sendSystemMessage(Component.translatable("livingseasons.waypoint.arrived", goal.name).withStyle(ChatFormatting.GOLD), true);
			player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1f);
		}
	}
}
