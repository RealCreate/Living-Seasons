package net.livingseasons.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Which pipes, vaults and ledgers hang together. Nothing of this is saved: it is found again whenever someone asks after a change,
 * and kept until the next one.
 */
final class Nets {
	private static final int MOST = 20000, ROUTES = 128;

	private record Key(GlobalPos at, @Nullable UUID owner) {
	}

	/** One step on a way: the place, and the side where it lies. No side if it is through a rune gate. */
	record Hop(GlobalPos to, @Nullable Direction side) {
	}

	private static final Map<Key, Net> NETS = new HashMap<>();
	private static final Map<GlobalPos, Map<GlobalPos, Hop>> WAYS = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<GlobalPos, Map<GlobalPos, Hop>> eldest) {
			return size() > ROUTES;
		}
	};
	private static boolean stale;

	private Nets() {
	}

	/** Something was built, broken, loaded or unloaded. */
	static void changed() {
		stale = true;
	}

	static void clear() {
		NETS.clear();
		WAYS.clear();
		stale = false;
	}

	private static void refresh() {
		if (stale) {
			clear();
		}
	}

	/** The network at a place, as its owner may use it. Null if there is nothing. */
	static @Nullable Net at(ServerLevel level, BlockPos pos, @Nullable UUID owner) {
		refresh();
		GlobalPos start = GlobalPos.of(level.dimension(), pos);
		Net net = NETS.get(new Key(start, owner));
		if (net == null || net.restless && level.getServer().overworld().getGameTime() - net.made > 200) {
			net = build(level.getServer(), start, owner);
			for (GlobalPos p : net.places) {
				NETS.put(new Key(p, owner), net);
			}
		}
		return net.places.isEmpty() ? null : net;
	}

	private static Net build(MinecraftServer server, GlobalPos start, @Nullable UUID owner) {
		Net net = new Net(server, owner);
		ArrayDeque<GlobalPos> open = new ArrayDeque<>();
		open.add(start);
		net.places.add(start);
		Keys keys = Keys.of(server);
		while (!open.isEmpty() && net.places.size() < MOST) {
			GlobalPos at = open.poll();
			ServerLevel level = server.getLevel(at.dimension());
			if (level == null || !level.isLoaded(at.pos())) {
				net.places.remove(at);
				net.edges.add(at);
				continue;
			}
			// Whoever has no key for something is not led through it either.
			if (level.getBlockEntity(at.pos()) instanceof Owned owned && owner != null && !keys.allows(owned.owner(), owner)) {
				net.places.remove(at);
				continue;
			}
			for (Hop hop : around(server, level, at)) {
				if (net.places.add(hop.to)) {
					open.add(hop.to);
				}
			}
		}
		net.gather();
		return net;
	}

	/** Everything that is connected with a place directly. */
	static List<Hop> around(MinecraftServer server, ServerLevel level, GlobalPos at) {
		List<Hop> out = new ArrayList<>(6);
		BlockState state = level.getBlockState(at.pos());
		boolean pipe = state.getBlock() instanceof PipeBlock;
		if (!pipe && !Vaults.isStation(state)) {
			return out;
		}
		for (BlockPos part : Vaults.parts(state, at.pos())) {
			for (Direction side : Direction.values()) {
				BlockPos next = part.relative(side);
				if (pipe && !PipeBlock.open(state, side)) {
					continue;
				}
				if (!level.isLoaded(next)) {
					// It may go on there. Loading finds out.
					if (pipe) {
						out.add(new Hop(GlobalPos.of(at.dimension(), next), side));
					}
					continue;
				}
				BlockState there = level.getBlockState(next);
				boolean on = there.getBlock() instanceof PipeBlock p ? p.kind.joins() && PipeBlock.open(there, side.getOpposite()) : Vaults.isStation(there);
				BlockPos base = Vaults.base(there, next);
				if (on && !base.equals(at.pos())) {
					out.add(new Hop(GlobalPos.of(at.dimension(), base), side));
				}
			}
		}
		if (!pipe && level.getBlockEntity(at.pos()) instanceof RuneGateEntity gate) {
			GlobalPos other = gate.other();
			if (other != null) {
				out.add(new Hop(other, null));
			}
		}
		return out;
	}

	/** Where to go next from a place to get to another. Null if there is no way. */
	static @Nullable Hop next(MinecraftServer server, GlobalPos from, GlobalPos to) {
		refresh();
		return WAYS.computeIfAbsent(to, t -> ways(server, t)).get(from);
	}

	/** Ways lead back the way the search came, so one search from the end is enough for everyone who goes there. */
	private static Map<GlobalPos, Hop> ways(MinecraftServer server, GlobalPos to) {
		Map<GlobalPos, Hop> out = new HashMap<>();
		ArrayDeque<GlobalPos> open = new ArrayDeque<>();
		open.add(to);
		while (!open.isEmpty() && out.size() < MOST) {
			GlobalPos at = open.poll();
			ServerLevel level = server.getLevel(at.dimension());
			if (level == null || !level.isLoaded(at.pos())) {
				continue;
			}
			for (Hop hop : around(server, level, at)) {
				if (!hop.to.equals(to) && !out.containsKey(hop.to)) {
					out.put(hop.to, new Hop(at, hop.side == null ? null : hop.side.getOpposite()));
					open.add(hop.to);
				}
			}
		}
		return out;
	}

	static @Nullable BlockEntity entity(MinecraftServer server, GlobalPos at) {
		ServerLevel level = server.getLevel(at.dimension());
		return level != null && level.isLoaded(at.pos()) ? level.getBlockEntity(at.pos()) : null;
	}
}
