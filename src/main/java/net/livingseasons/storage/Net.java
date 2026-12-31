package net.livingseasons.storage;

import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything that hangs together, as one storage. */
final class Net {
	private static final int CHUNKS = 256, LOOKS = 12;

	/** A scroll, and the pipe that works by it. */
	record Skill(Pattern pattern, CraftWork at) {
	}

	final MinecraftServer server;
	final @Nullable UUID owner;
	final Set<GlobalPos> places = new LinkedHashSet<>();
	/** Where it goes on in land that isn't loaded. */
	final Set<GlobalPos> edges = new HashSet<>();
	final List<Source> sources = new ArrayList<>();
	final List<PipeEntity> stocks = new ArrayList<>();
	final List<GlobalPos> ledgers = new ArrayList<>();
	final Map<ItemVariant, Skill> skills = new LinkedHashMap<>();
	int vaults, gates;
	/** The chests of a storehouse come and go without anyone telling the pipes, so such a network is looked at again now and then. */
	boolean restless;
	final long made;
	private int turn;

	Net(MinecraftServer server, @Nullable UUID owner) {
		this.server = server;
		this.owner = owner;
		made = server.overworld().getGameTime();
	}

	/** Looks what all of its places have to offer. */
	void gather() {
		Set<Object> had = new HashSet<>();
		for (GlobalPos at : places) {
			BlockEntity there = Nets.entity(server, at);
			switch (there) {
				case VaultEntity vault -> {
					vaults++;
					for (CofferSource source : vault.sources()) {
						// Two coffers with the same number would be the same things twice.
						if (had.add(source.coffer())) {
							sources.add(source);
						}
					}
				}
				case PipeEntity pipe when pipe.kind().smart() -> pipe.offerTo(this, had);
				case LedgerEntity ledger -> ledgers.add(at);
				case RuneGateEntity gate -> gates++;
				case null, default -> {
				}
			}
		}
	}

	// --- What there is ---

	long count(ItemVariant what) {
		long n = 0;
		for (Source source : sources) {
			n += source.count(what);
		}
		return n;
	}

	Object2LongMap<ItemVariant> all() {
		Object2LongMap<ItemVariant> out = new Object2LongOpenHashMap<>();
		for (Source source : sources) {
			source.each((what, n) -> out.mergeLong(what, n, Long::sum));
		}
		return out;
	}

	/** Looks through some of the chests, others the next time, so that a hundred of them cost no more than a few. */
	void look() {
		for (int i = 0, n = Math.min(LOOKS, sources.size()), tried = 0; i < n && tried < sources.size(); tried++) {
			Source source = sources.get(Math.floorMod(turn++, sources.size()));
			if (source.coffer() == null) {
				source.look();
				i++;
			}
		}
	}

	private List<Source> best(ItemVariant what) {
		record Rated(Source source, int wants) {
		}
		List<Rated> rated = new ArrayList<>();
		for (Source source : sources) {
			int wants = source.wants(what);
			if (wants > 0) {
				rated.add(new Rated(source, wants));
			}
		}
		rated.sort(Comparator.comparingInt((Rated r) -> -r.wants));
		return rated.stream().map(Rated::source).toList();
	}

	/** Puts things where they belong best, and tells how many found room. */
	long put(ItemVariant what, long n) {
		long left = n;
		if (what.isBlank() || n <= 0) {
			return 0;
		}
		for (Source source : best(what)) {
			left -= source.put(what, left);
			if (left <= 0) {
				break;
			}
		}
		return n - left;
	}

	/** How many of these find room, but no more than so many. */
	long room(ItemVariant what, long most) {
		long n = 0;
		for (Source source : best(what)) {
			n += Math.min(most, source.room(what));
			if (n >= most) {
				return most;
			}
		}
		return n;
	}

	/** Where something on its way through the pipes should go. */
	@Nullable GlobalPos home(ItemVariant what) {
		for (PipeEntity stock : stocks) {
			if (!stock.isRemoved() && stock.lacks(what) > 0) {
				return stock.place();
			}
		}
		for (Source source : best(what)) {
			if (source.room(what) > 0) {
				return source.at();
			}
		}
		return null;
	}

	/** Takes things out, from where there are fewest first, so that remainders disappear. */
	long take(ItemVariant what, long n) {
		long left = n;
		for (Source source : from(what)) {
			left -= source.take(what, left);
			if (left <= 0) {
				break;
			}
		}
		return n - left;
	}

	private List<Source> from(ItemVariant what) {
		List<Source> out = new ArrayList<>();
		for (Source source : sources) {
			if (source.count(what) > 0) {
				out.add(source);
			}
		}
		out.sort(Comparator.comparingLong(s -> s.count(what)));
		return out;
	}

	/** Sends things through the pipes to a place, and tells how many are on their way. */
	long send(ItemVariant what, long n, GlobalPos to) {
		long left = n;
		int stack = Math.max(1, what.toStack().getMaxStackSize());
		for (Source source : from(what)) {
			while (left > 0 && source.count(what) > 0) {
				if (source.at().equals(to)) {
					break;
				}
				Start start = start(source.at(), to);
				if (start == null) {
					break;
				}
				long got = source.take(what, Math.min(stack, left));
				if (got <= 0) {
					break;
				}
				Parcel parcel = Parcel.of(what, got);
				parcel.target = to;
				start.pipe.accept(parcel, start.side);
				left -= got;
			}
			if (left <= 0) {
				break;
			}
		}
		return n - left;
	}

	private record Start(PipeEntity pipe, net.minecraft.core.@Nullable Direction side) {
	}

	/** The first pipe on the way, past all vaults and gates. Null if there is none, or it is full. */
	private @Nullable Start start(GlobalPos from, GlobalPos to) {
		if (Nets.entity(server, from) instanceof PipeEntity pipe) {
			return pipe.hasRoom() && Nets.next(server, from, to) != null ? new Start(pipe, null) : null;
		}
		GlobalPos at = from;
		for (int i = 0; i < 64; i++) {
			Nets.Hop hop = Nets.next(server, at, to);
			if (hop == null) {
				return null;
			}
			at = hop.to();
			if (Nets.entity(server, at) instanceof PipeEntity pipe) {
				return pipe.hasRoom() ? new Start(pipe, hop.side() == null ? null : hop.side().getOpposite()) : null;
			}
		}
		return null;
	}

	/** Keeps all of it awake for a few seconds, for as long as someone uses it from far away. */
	void stayAwake() {
		Set<GlobalPos> chunks = new HashSet<>();
		for (Set<GlobalPos> some : List.of(places, edges)) {
			for (GlobalPos at : some) {
				if (chunks.size() >= CHUNKS) {
					return;
				}
				if (chunks.add(GlobalPos.of(at.dimension(), new net.minecraft.core.BlockPos(at.pos().getX() >> 4, 0, at.pos().getZ() >> 4)))) {
					ServerLevel level = server.getLevel(at.dimension());
					if (level != null) {
						wake(level, at.pos());
					}
				}
			}
		}
	}

	static void wake(ServerLevel level, net.minecraft.core.BlockPos pos) {
		level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(pos), 2);
	}
}
