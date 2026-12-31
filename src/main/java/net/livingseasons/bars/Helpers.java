package net.livingseasons.bars;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.deeds.Deeds;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Counts the helpers of one boss and tells everyone who sees its bar. The boss looks for them a few times a second and says what it
 * finds: those that were there and are not any more have fallen. When all have fallen, their marks go a moment later.
 */
public final class Helpers {
	/** How many looks the marks of the last fallen ones stay. */
	private static final int STAY = 4;

	private static final class Group {
		final Set<UUID> seen = new HashSet<>();
		int alive, total, empty;
	}

	private final ServerBossEvent bar;
	private final Map<Helper, Group> groups = new EnumMap<>(Helper.class);
	private final Set<ServerPlayer> told = new HashSet<>();
	private BarPayload last;

	public Helpers(ServerBossEvent bar) {
		this.bar = bar;
		last = new BarPayload(bar.getId(), false, List.of());
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(BarPayload.TYPE, BarPayload.CODEC);
	}

	/** These stand by the boss right now. */
	public void look(Helper helper, Collection<? extends Entity> alive) {
		Group group = groups.computeIfAbsent(helper, h -> new Group());
		alive.forEach(e -> group.seen.add(e.getUUID()));
		count(helper, alive.size(), group.seen.size());
	}

	/** The same for those that are counted elsewhere. */
	public void count(Helper helper, int alive, int total) {
		Group group = groups.computeIfAbsent(helper, h -> new Group());
		if (alive == 0 && group.alive > 0 && helper.fights) {
			bar.getPlayers().forEach(p -> Deeds.event(p, "helpers_out", helper.kind(), 1));
		}
		group.empty = alive > 0 ? 0 : group.empty + 1;
		group.alive = alive;
		group.total = Math.max(alive, total);
		if (group.empty > STAY) {
			group.seen.clear();
			group.total = 0;
		}
	}

	/** All of them are others from now on, such as in the next wave of an army. */
	public void clear() {
		groups.clear();
	}

	/** Tells whoever does not know it yet. closed: nothing hurts the boss while they stand. */
	public void tell(boolean closed) {
		List<BarPayload.Group> list = new ArrayList<>();
		groups.forEach((helper, g) -> {
			if (g.total > 0) {
				list.add(new BarPayload.Group(helper.ordinal(), g.alive, g.total));
			}
		});
		BarPayload now = new BarPayload(bar.getId(), closed, list);
		if (!now.equals(last)) {
			told.clear();
			last = now;
		}
		told.retainAll(bar.getPlayers());
		for (ServerPlayer player : bar.getPlayers()) {
			if (told.add(player) && ServerPlayNetworking.canSend(player, BarPayload.TYPE)) {
				ServerPlayNetworking.send(player, now);
			}
		}
	}
}
