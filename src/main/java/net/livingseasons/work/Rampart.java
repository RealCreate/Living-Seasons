package net.livingseasons.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/** The walls of one village: the one that is wanted and how much of it stands, those that are being taken down, and old ones that stay inside. */
final class Rampart {
	/** A wall that nobody wants any more, and which pieces of it still stand. */
	record Old(Ring ring, Set<Integer> left) {
		static final Codec<Old> CODEC = RecordCodecBuilder.create(i -> i.group(
			Ring.CODEC.fieldOf("ring").forGetter(Old::ring),
			Codec.INT.listOf().<Set<Integer>>xmap(TreeSet::new, List::copyOf).fieldOf("left").forGetter(Old::left)
		).apply(i, Old::new));
	}

	private static final Codec<Rampart> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("town").forGetter(r -> r.town),
		Ring.CODEC.optionalFieldOf("ring").forGetter(r -> Optional.ofNullable(r.ring)),
		Codec.INT.listOf().optionalFieldOf("done", List.of()).forGetter(r -> List.copyOf(r.done)),
		Codec.INT.listOf().optionalFieldOf("health", List.of()).forGetter(r -> List.copyOf(r.health)),
		Old.CODEC.listOf().optionalFieldOf("old", List.of()).forGetter(r -> List.copyOf(r.old)),
		Old.CODEC.listOf().optionalFieldOf("inner", List.of()).forGetter(r -> List.copyOf(r.inner)),
		Codec.FLOAT.listOf().optionalFieldOf("given", List.of()).forGetter(r -> List.copyOf(r.given)),
		Codec.BOOL.optionalFieldOf("praised", false).forGetter(r -> r.praised)
	).apply(i, Rampart::new));
	private static final AttachmentType<Map<String, Rampart>> ALL = AttachmentRegistry.create(LivingSeasons.id("village_walls"), b -> b.persistent(
		CODEC.listOf().xmap(list -> {
			Map<String, Rampart> out = new LinkedHashMap<>();
			list.forEach(r -> out.put(r.town, r));
			return out;
		}, map -> List.copyOf(map.values()))).initializer(LinkedHashMap::new));

	final String town;
	@Nullable Ring ring;
	/** The pieces of it that stand. */
	final Set<Integer> done = new TreeSet<>();
	/** What is left of every gate. */
	final List<Integer> health;
	final List<Old> old;
	final List<Old> inner;
	/** Material that was brought for it, in the order of {@link Stuff}. */
	final List<Float> given;
	/** Whether the players have heard that it is finished. */
	boolean praised;

	/** Pieces with holes in them, as far as someone has looked. Not saved. */
	final Set<Integer> holes = new HashSet<>();
	/** Pieces that someone is working on, until when. Not saved. */
	final java.util.Map<Integer, Long> busy = new java.util.HashMap<>();
	/** Where someone looks next. */
	int looked;
	/** When each gate may move again. */
	long @Nullable [] moves;

	private Rampart(String town, Optional<Ring> ring, List<Integer> done, List<Integer> health, List<Old> old, List<Old> inner, List<Float> given, boolean praised) {
		this.town = town;
		this.ring = ring.orElse(null);
		this.done.addAll(done);
		this.health = new ArrayList<>(health);
		this.old = new ArrayList<>(old);
		this.inner = new ArrayList<>(inner);
		this.given = new ArrayList<>(given);
		this.praised = praised;
		while (this.given.size() < Stuff.values().length) {
			this.given.add(0f);
		}
	}

	static void init() {
	}

	static java.util.Collection<Rampart> all(MinecraftServer server) {
		return server.overworld().getAttachedOrCreate(ALL).values();
	}

	static @Nullable Rampart of(MinecraftServer server, String town) {
		return server.overworld().getAttachedOrCreate(ALL).get(town);
	}

	static Rampart make(MinecraftServer server, String town) {
		Rampart known = of(server, town);
		return known != null ? known : new Rampart(town, Optional.empty(), List.of(), List.of(), List.of(), List.of(), List.of(), false);
	}

	void save(MinecraftServer server) {
		Map<String, Rampart> all = server.overworld().getAttachedOrCreate(ALL);
		all.put(town, this);
		server.overworld().setAttached(ALL, all); // marks it for saving
	}

	/** Another ring takes the place of this one, with nothing of it done yet. */
	void turn(@Nullable Ring to) {
		ring = to;
		done.clear();
		holes.clear();
		busy.clear();
		health.clear();
		moves = null;
		praised = false;
		for (int i = 0; to != null && i < to.gates.size(); i++) {
			health.add(0);
		}
	}

	/** This wall and those before it, as far as they still stand. */
	List<Ring> rings() {
		List<Ring> out = new ArrayList<>();
		if (ring != null) {
			out.add(ring);
		}
		old.forEach(o -> out.add(o.ring()));
		inner.forEach(o -> out.add(o.ring()));
		return out;
	}

	/** Whether all of it stands. */
	boolean isWhole() {
		return ring != null && done.size() == ring.pieces.size();
	}

	/** Whether a gate is there and has not been broken down. The gates are the first pieces. */
	boolean isStanding(int gate) {
		return ring != null && gate < health.size() && done.contains(gate) && health.get(gate) > 0;
	}

	void give(Stuff stuff, float much) {
		given.set(stuff.ordinal(), Math.max(0, given.get(stuff.ordinal()) + much));
	}
}
