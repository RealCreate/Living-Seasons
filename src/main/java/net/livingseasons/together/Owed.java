package net.livingseasons.together;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rewards for something that several players did together. Whoever is dead or gone from the game at that moment gets
 * theirs as soon as they are back, because things that are put into the pockets of a dead player are lost.
 */
public final class Owed {
	/** Hands over one reward. Late is true if the player was away when it was earned. */
	@FunctionalInterface
	public interface Payer {
		void pay(ServerPlayer player, CompoundTag about, boolean late);
	}

	private record Debt(String kind, CompoundTag about) {
		static final Codec<Debt> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("kind").forGetter(Debt::kind),
			CompoundTag.CODEC.fieldOf("about").forGetter(Debt::about)
		).apply(i, Debt::new));
	}

	private static final AttachmentType<Map<UUID, List<Debt>>> DEBTS = AttachmentRegistry.create(LivingSeasons.id("owed"),
		b -> b.persistent(Codec.unboundedMap(UUIDUtil.STRING_CODEC, Debt.CODEC.listOf())));
	private static final Map<String, Payer> PAYERS = new HashMap<>();

	private Owed() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 7) {
				settle(server);
			}
		});
	}

	public static void register(String kind, Payer payer) {
		PAYERS.put(kind, payer);
	}

	/** Pays now, or later if this player is not here to take it. */
	public static void pay(MinecraftServer server, UUID id, String kind, CompoundTag about) {
		if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer player && player.isAlive()) {
			PAYERS.get(kind).pay(player, about, false);
			return;
		}
		ServerLevel level = server.overworld();
		Map<UUID, List<Debt>> all = new HashMap<>(level.getAttachedOrElse(DEBTS, Map.of()));
		List<Debt> own = new ArrayList<>(all.getOrDefault(id, List.of()));
		own.add(new Debt(kind, about));
		all.put(id, List.copyOf(own));
		level.setAttached(DEBTS, Map.copyOf(all));
	}

	private static void settle(MinecraftServer server) {
		ServerLevel level = server.overworld();
		for (UUID id : level.getAttachedOrElse(DEBTS, Map.of()).keySet()) {
			// A moment after they came in, so that their own game is ready for the news.
			if (!(server.getPlayerList().getPlayer(id) instanceof ServerPlayer player) || !player.isAlive() || player.tickCount < 40) {
				continue;
			}
			Map<UUID, List<Debt>> all = new HashMap<>(level.getAttachedOrElse(DEBTS, Map.of()));
			List<Debt> own = all.remove(id);
			if (all.isEmpty()) {
				level.removeAttached(DEBTS);
			} else {
				level.setAttached(DEBTS, Map.copyOf(all));
			}
			for (Debt debt : own) {
				Payer payer = PAYERS.get(debt.kind);
				if (payer != null) {
					payer.pay(player, debt.about, true);
				}
			}
		}
	}
}
