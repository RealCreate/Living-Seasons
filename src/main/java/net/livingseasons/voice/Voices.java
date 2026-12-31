package net.livingseasons.voice;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.danger.Danger;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.ElderDragon;
import net.livingseasons.halls.Halls;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.villagers.Towns;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The voice that tells the story while people play: once for every player, at the places that matter. Whose voice it is they learn
 * at the bed of the elder dragon. The server says when, the player's own game speaks, see client/voice/Narrator.
 *
 * <p>What it says is in tools/voices/lines.txt. Everything that was heard can be heard again in the book.
 */
public final class Voices {
	/** How long it stays quiet after the last word, in ticks, by how much a moment can wait. */
	private static final int SOON = 20 * 6, LATER = 20 * 60, SOMETIME = 20 * 60 * 4;
	/** So long after the last blow a fight is over. */
	private static final int PEACE = 20 * 8;
	/** Who has played longer than this when the voice first comes has a story behind them already. */
	private static final int NEWCOMER = 20 * 60 * 10;

	/**
	 * @param rest  how long it has to have been quiet
	 * @param fight whether it also speaks in the middle of a fight
	 * @param done  whether the player has come this far
	 * @param here  whether this is the place for it
	 */
	private record When(int rest, boolean fight, Predicate<ServerPlayer> done, Predicate<ServerPlayer> here) {
	}

	private static final AttachmentType<List<String>> HEARD = AttachmentRegistry.<List<String>>create(LivingSeasons.id("voices"), b -> b
		.persistent(Codec.STRING.listOf()).copyOnDeath().syncWith(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).cast(), AttachmentSyncPredicate.targetOnly()));

	/** The first one that fits is told, so what cannot wait stands first. */
	private static final Map<String, When> WHEN = new LinkedHashMap<>();
	/** The tick in which the voice has said its last word to a player. */
	private static final Map<UUID, Integer> QUIET_SINCE = new HashMap<>();

	static {
		Predicate<ServerPlayer> anywhere = p -> true;
		now("won", "elder/won");
		now("wing", "kill/ender_dragon");
		now("ridden", "elder/ridden");
		now("lair", "elder/lair");
		now("boss", "boss");
		// While the army is still on its way, see Warband.
		WHEN.put("army", new When(0, true, p -> Deeds.count(p, "army") > 0, p -> false));
		// Once the first messages of a new world have gone by.
		WHEN.put("wake", new When(20 * 12, false, anywhere, anywhere));
		soon("hatch", "dragon_hatched", anywhere);
		soon("circle", "sites/season_circle", p -> p.level().dimension() == Level.OVERWORLD);
		for (String house : List.of("thorn", "cinder", "hollow", "frost", "closed")) {
			soon(house, "hall/" + house, p -> {
				Halls.Found hall = Halls.at(p.level(), p.blockPosition());
				return hall != null && hall.plan().house.id.equals(house);
			});
		}
		soon("gate", "sites/stronghold", p -> p.level().dimension() == Level.OVERWORLD);
		soon("nether", "nether", p -> p.level().dimension() == Level.NETHER);
		soon("end", "end", p -> p.level().dimension() == Level.END);
		WHEN.put("stayed", new When(SOON, false, p -> Deeds.count(p, "sites/end_village") + Deeds.count(p, "sites/end_city") > 0, p -> p.level().dimension() == Level.END));
		WHEN.put("flight", new When(SOON, false, p -> Deeds.count(p, "dragon_flight") >= 40, p -> p.getVehicle() instanceof Dragon dragon && !(dragon instanceof ElderDragon)));
		soon("stone", "runestones_woken", anywhere);
		WHEN.put("village", new When(SOON, false, p -> Deeds.count(p, "sites/village") > 0 || inVillage(p), Voices::inVillage));
		soon("mine", "sites/mineshaft", p -> p.level().dimension() == Level.OVERWORLD);
		WHEN.put("far", new When(SOON, false, p -> Deeds.count(p, "max/danger") >= 5,
			p -> p.level().dimension() == Level.OVERWORLD && Danger.feltBy(p, Danger.level(p.level(), p.blockPosition())) >= 5));
		WHEN.put("healer", new When(LATER, false, p -> Deeds.count(p, "story/healer") > 0, anywhere));
		for (Season season : Season.values()) {
			WHEN.put(season.id(), new When(SOMETIME, false, p -> Deeds.count(p, "season/" + season.id()) > 0,
				p -> SeasonClock.season() == season && p.level().dimension() == Level.OVERWORLD && p.level().canSeeSky(p.blockPosition())));
		}
	}

	private Voices() {
	}

	private static void now(String id, String stat) {
		WHEN.put(id, new When(0, true, p -> Deeds.count(p, stat) > 0, p -> true));
	}

	private static void soon(String id, String stat, Predicate<ServerPlayer> here) {
		WHEN.put(id, new When(SOON, false, p -> Deeds.count(p, stat) > 0, here));
	}

	private static boolean inVillage(ServerPlayer player) {
		return Towns.at(player.level(), player.blockPosition()) != null;
	}

	public static void init() {
		if (!WHEN.keySet().equals(VoiceBook.MOMENTS.keySet())) {
			throw new IllegalStateException("The voice does not know when to say " + VoiceBook.MOMENTS.keySet() + ", only " + WHEN.keySet());
		}
		PayloadTypeRegistry.clientboundPlay().register(VoicePayload.TYPE, VoicePayload.CODEC);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> QUIET_SINCE.remove(handler.player.getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				// After the deeds of this second, and not before the world is there to be looked at.
				if (player.tickCount > 100 && (player.tickCount + player.getId()) % 20 == 3 && !player.isSpectator() && player.isAlive() && !player.isSleeping()) {
					look(player, server.getTickCount());
				}
			}
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
			var tell = Commands.literal("tell");
			for (String id : VoiceBook.MOMENTS.keySet()) {
				tell.then(Commands.literal(id).executes(c -> {
					say(EntityArgument.getPlayer(c, "player"), id);
					return 1;
				}));
			}
			dispatcher.register(Commands.literal("voice").requires(Compat.operators()).then(Commands.argument("player", EntityArgument.player())
				.then(tell)
				.then(Commands.literal("forget").executes(c -> {
					ServerPlayer player = EntityArgument.getPlayer(c, "player");
					player.setAttached(HEARD, List.of());
					QUIET_SINCE.remove(player.getUUID());
					return 1;
				}))));
		});
	}

	// --- For the book, on both sides ---

	public static boolean heard(Player player, String id) {
		return player.getAttachedOrElse(HEARD, List.of()).contains(id);
	}

	// --- What happens ---

	private static void look(ServerPlayer player, int tick) {
		if (!ServerPlayNetworking.canSend(player, VoicePayload.TYPE)) {
			return;
		}
		if (!player.hasAttached(HEARD)) {
			// Whoever comes from an older version is not told all of it at once. It is in the book.
			boolean old = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) > NEWCOMER;
			player.setAttached(HEARD, old ? WHEN.keySet().stream().filter(id -> !id.equals("wake") && WHEN.get(id).done.test(player)).toList() : List.of());
		}
		Integer since = QUIET_SINCE.get(player.getUUID());
		int quiet = since == null ? player.tickCount : tick - since;
		if (quiet < 0) {
			return;
		}
		boolean fighting = player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < PEACE
			|| player.getLastHurtMob() != null && player.tickCount - player.getLastHurtMobTimestamp() < PEACE;
		WHEN.entrySet().stream().filter(e -> quiet >= e.getValue().rest && !(fighting && !e.getValue().fight) && !heard(player, e.getKey())
			&& e.getValue().done.test(player) && e.getValue().here.test(player)).findFirst().ifPresent(e -> say(player, e.getKey()));
	}

	/** For moments that nothing else counts: tells it if the player has not heard it yet. */
	public static void moment(ServerPlayer player, String id) {
		Integer since = QUIET_SINCE.get(player.getUUID());
		if (!heard(player, id) && (since == null || player.level().getServer().getTickCount() >= since) && ServerPlayNetworking.canSend(player, VoicePayload.TYPE)) {
			say(player, id);
		}
	}

	/** For the test: the voice has just finished. */
	public static void hushed(ServerPlayer player) {
		QUIET_SINCE.put(player.getUUID(), player.level().getServer().getTickCount());
	}

	/** For the test: as if the voice had never come to this player. */
	public static void unheard(ServerPlayer player) {
		player.removeAttached(HEARD);
		QUIET_SINCE.remove(player.getUUID());
	}

	private static void say(ServerPlayer player, String id) {
		VoiceBook.Moment moment = VoiceBook.MOMENTS.get(id);
		if (!heard(player, id)) {
			List<String> all = new ArrayList<>(player.getAttachedOrElse(HEARD, List.of()));
			all.add(id);
			player.setAttached(HEARD, List.copyOf(all));
			Deeds.event(player, "voice", id, 1);
		}
		QUIET_SINCE.put(player.getUUID(), player.level().getServer().getTickCount() + (int) (moment.seconds() * 20) + 20 * 8);
		ServerPlayNetworking.send(player, new VoicePayload(id));
	}
}
