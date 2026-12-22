package net.livingseasons.deeds;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The leaderboard: how many advancements everyone who ever played here has, and the renown they are worth. It counts every
 * advancement with a page of its own, also those of the game and of data packs. Saved with the world, so it knows players who are away.
 */
public final class Standings {
	/** How many players the leaderboard shows at most. */
	private static final int SENT = 50;

	public record Entry(String name, int done, int renown) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("name").forGetter(Entry::name),
			Codec.INT.fieldOf("done").forGetter(Entry::done),
			Codec.INT.fieldOf("renown").forGetter(Entry::renown)
		).apply(i, Entry::new));
		static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, Entry::name, ByteBufCodecs.VAR_INT, Entry::done, ByteBufCodecs.VAR_INT, Entry::renown, Entry::new);
	}

	private static final AttachmentType<Map<String, Entry>> STANDINGS = AttachmentRegistry.create(LivingSeasons.id("standings"),
		b -> b.persistent(Codec.unboundedMap(Codec.STRING, Entry.CODEC)));
	private static final Set<ServerPlayer> DIRTY = new HashSet<>();

	private Standings() {
	}

	/** Registers the attachment before a world is read. */
	static void init() {
	}

	static void markDirty(ServerPlayer player) {
		DIRTY.add(player);
	}

	static void tick(MinecraftServer server) {
		if (!DIRTY.isEmpty() && server.getTickCount() % 20 == 0) {
			List<ServerPlayer> players = List.copyOf(DIRTY);
			DIRTY.clear();
			players.forEach(Standings::refresh);
		}
	}

	public static int renown(AdvancementType type) {
		return switch (type) {
			case TASK -> 1;
			case GOAL -> 3;
			case CHALLENGE -> 10;
		};
	}

	/** Counts a player's advancements again and tells everyone. */
	static void refresh(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		int done = 0;
		int renown = 0;
		for (AdvancementHolder holder : server.getAdvancements().getAllAdvancements()) {
			var display = holder.value().display();
			// First pages come for free.
			if (display.isPresent() && holder.value().parent().isPresent() && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				done++;
				renown += renown(Compat.frame(display.get()));
			}
		}
		ServerLevel overworld = server.overworld();
		Map<String, Entry> all = new HashMap<>(overworld.getAttachedOrElse(STANDINGS, Map.of()));
		all.put(player.getUUID().toString(), new Entry(player.getScoreboardName(), done, renown));
		overworld.setAttached(STANDINGS, Map.copyOf(all));

		StandingsPayload payload = new StandingsPayload(all.values().stream()
			.sorted(Comparator.comparingInt(Entry::renown).reversed().thenComparing(Entry::name)).limit(SENT).toList());
		for (ServerPlayer to : server.getPlayerList().getPlayers()) {
			send(to, payload);
		}
		if (!server.getPlayerList().getPlayers().contains(player)) {
			send(player, payload); // still joining
		}
	}

	private static void send(ServerPlayer player, StandingsPayload payload) {
		if (ServerPlayNetworking.canSend(player, StandingsPayload.TYPE)) {
			ServerPlayNetworking.send(player, payload);
		}
	}
}
