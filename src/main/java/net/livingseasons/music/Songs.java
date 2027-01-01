package net.livingseasons.music;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.villagers.Towns;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The names of our songs, and what only the server knows about music: who stands in a village and who has won a battle.
 * Every player's own game picks and plays the music, see client/music/Band. The songs are written by tools/music.
 */
public final class Songs {
	/** One for every kind of land. Each has more than one song, listed in sounds.json. */
	public static final List<String> LANDS = List.of("forest", "meadow", "mountain", "snow", "desert", "savanna", "jungle", "swamp", "sea", "under_water",
		"cave", "grove", "volcano", "nether", "end");
	public static final List<String> BATTLES = List.of("thorn_stag", "cinder_giant", "hollow_reaper", "frost_matriarch",
		"keeper_thorn", "keeper_cinder", "keeper_hollow", "keeper_frost", "keeper_closed", "elder_dragon", "ender_dragon", "crystal_colossus", "army", "warlord");
	public static final String BATTLE = "battle_", THEME = "theme", VICTORY = "victory", VILLAGE = "village";

	private static final Set<UUID> IN_VILLAGE = new HashSet<>();

	private Songs() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(MusicPayload.TYPE, MusicPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(HeardPayload.TYPE, HeardPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(HeardPayload.TYPE, (payload, context) -> heard(context.player(), payload.song()));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> IN_VILLAGE.remove(handler.player.getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 40 == 0) {
				server.getPlayerList().getPlayers().forEach(Songs::look);
			}
		});
	}

	private static void look(ServerPlayer player) {
		boolean in = Towns.at(player.level(), player.blockPosition()) != null;
		if (in != IN_VILLAGE.contains(player.getUUID())) {
			if (in) {
				IN_VILLAGE.add(player.getUUID());
			} else {
				IN_VILLAGE.remove(player.getUUID());
			}
			tell(player, "");
		}
	}

	private static void tell(ServerPlayer player, String cue) {
		if (ServerPlayNetworking.canSend(player, MusicPayload.TYPE)) {
			ServerPlayNetworking.send(player, new MusicPayload(IN_VILLAGE.contains(player.getUUID()), cue));
		}
	}

	/** Everyone who is paid for a battle hears that it is won. The two great dragons end with the theme of the whole mod. */
	public static void onDeed(ServerPlayer player, String kind, String key) {
		switch (kind) {
			case "elder" -> tell(player, THEME);
			case "boss", "keeper", "army" -> tell(player, VICTORY);
			case "kill" -> {
				if (key.equals("ender_dragon")) {
					tell(player, THEME);
				} else if (key.equals("crystal_colossus")) {
					tell(player, VICTORY);
				}
			}
			default -> {
			}
		}
	}

	private static void heard(ServerPlayer player, String song) {
		if (LANDS.contains(song)) {
			Deeds.event(player, "song_land", song, 1);
		} else if (song.startsWith(BATTLE) && BATTLES.contains(song.substring(BATTLE.length()))) {
			Deeds.event(player, "song_battle", song.substring(BATTLE.length()), 1);
		} else if (song.equals(THEME) || song.equals(VILLAGE)) {
			Deeds.event(player, "song", song, 1);
		}
	}
}
