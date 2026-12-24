package net.livingseasons.band;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Everyone who goes with a player. Never changes: every change makes a new one, so that it is saved and sent. */
public record Band(List<Member> members, int next) {
	public static final Band EMPTY = new Band(List.of(), 1);
	static final Codec<Band> CODEC = RecordCodecBuilder.create(i -> i.group(
		Member.CODEC.listOf().fieldOf("members").forGetter(Band::members),
		Codec.INT.optionalFieldOf("next", 1).forGetter(Band::next)
	).apply(i, Band::new));
	static final StreamCodec<RegistryFriendlyByteBuf, Band> STREAM_CODEC = StreamCodec.of((buf, band) -> {
		buf.writeVarInt(band.members.size());
		band.members.forEach(m -> m.write(buf));
	}, buf -> {
		List<Member> out = new ArrayList<>();
		for (int n = buf.readVarInt(); n > 0; n--) {
			out.add(Member.read(buf));
		}
		return new Band(List.copyOf(out), 0);
	});

	public @Nullable Member get(int id) {
		for (Member m : members) {
			if (m.id() == id) {
				return m;
			}
		}
		return null;
	}

	public @Nullable Member companion(Role role) {
		for (Member m : members) {
			if (m.role() == role && role.companion) {
				return m;
			}
		}
		return null;
	}

	public long soldiers() {
		return members.stream().filter(m -> !m.role().companion).count();
	}

	Band plus(Member member) {
		List<Member> out = new ArrayList<>(members);
		out.add(member);
		return new Band(List.copyOf(out), member.id() + 1);
	}

	Band with(Member changed) {
		return new Band(members.stream().map(m -> m.id() == changed.id() ? changed : m).toList(), next);
	}

	Band without(int id) {
		return new Band(members.stream().filter(m -> m.id() != id).toList(), next);
	}
}
