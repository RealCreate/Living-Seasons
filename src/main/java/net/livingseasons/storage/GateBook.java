package net.livingseasons.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** All rune gates of a world and which two belong together, also of those that are not loaded. */
final class GateBook extends SavedData {
	record Gate(GlobalPos at, String name, UUID owner, boolean great, Optional<GlobalPos> other) {
		static final Codec<Gate> CODEC = RecordCodecBuilder.create(i -> i.group(
			GlobalPos.CODEC.fieldOf("at").forGetter(Gate::at), Codec.STRING.fieldOf("name").forGetter(Gate::name), UUIDUtil.CODEC.fieldOf("owner").forGetter(Gate::owner),
			Codec.BOOL.fieldOf("great").forGetter(Gate::great), GlobalPos.CODEC.optionalFieldOf("other").forGetter(Gate::other)).apply(i, Gate::new));

		private Gate with(@Nullable GlobalPos other) {
			return new Gate(at, name, owner, great, Optional.ofNullable(other));
		}

		/** Within one world any two fit together. Between worlds both have to be great. */
		boolean fits(Gate gate) {
			return !at.equals(gate.at) && (at.dimension() == gate.at.dimension() || great && gate.great);
		}
	}

	private static final SavedDataType<GateBook> TYPE = new SavedDataType<>(LivingSeasons.id("rune_gates"), GateBook::new,
		Gate.CODEC.listOf().fieldOf("gates").codec().xmap(GateBook::new, b -> List.copyOf(b.gates.values())), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<GlobalPos, Gate> gates = new LinkedHashMap<>();

	private GateBook() {
	}

	private GateBook(List<Gate> gates) {
		gates.forEach(g -> this.gates.put(g.at, g));
	}

	static GateBook of(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	@Nullable Gate get(GlobalPos at) {
		return gates.get(at);
	}

	Collection<Gate> all() {
		return gates.values();
	}

	Set<String> names() {
		return gates.values().stream().map(Gate::name).collect(Collectors.toSet());
	}

	void add(Gate gate) {
		gates.put(gate.at, gate);
		changed();
	}

	void remove(GlobalPos at) {
		untie(at);
		gates.remove(at);
		changed();
	}

	void untie(GlobalPos at) {
		Gate gate = gates.get(at);
		if (gate != null && gate.other.isPresent()) {
			gates.computeIfPresent(gate.other.get(), (k, g) -> g.other.filter(at::equals).isPresent() ? g.with(null) : g);
			gates.put(at, gate.with(null));
		}
		changed();
	}

	/** Ties two gates together, and both from whatever they were tied to before. */
	boolean tie(GlobalPos a, GlobalPos b) {
		if (gates.get(a) == null || gates.get(b) == null || !gates.get(a).fits(gates.get(b))) {
			return false;
		}
		untie(a);
		untie(b);
		gates.put(a, gates.get(a).with(b));
		gates.put(b, gates.get(b).with(a));
		changed();
		return true;
	}

	private void changed() {
		setDirty();
		Nets.changed();
	}
}
