package net.livingseasons.ships;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Who may steer a ship, open its load and take it apart: whoever put it on the water, and those they chose. Everyone else can
 * still ride along. A ship that nobody owns, such as one from a command, is there for all.
 *
 * @param mates the first one is the owner
 */
public record Crew(List<Mate> mates) {
	public static final int MOST = 32;
	public static final Crew NOBODY = new Crew(List.of());

	public record Mate(UUID id, String name) {
		private static final Codec<Mate> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Mate::id), Codec.STRING.fieldOf("name").forGetter(Mate::name)).apply(i, Mate::new));
		private static final StreamCodec<ByteBuf, Mate> STREAM_CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Mate::id, ByteBufCodecs.STRING_UTF8, Mate::name, Mate::new);
	}

	public static final Codec<Crew> CODEC = Mate.CODEC.listOf().xmap(Crew::new, Crew::mates);
	public static final StreamCodec<ByteBuf, Crew> STREAM_CODEC = Mate.STREAM_CODEC.apply(ByteBufCodecs.list(MOST)).map(Crew::new, Crew::mates);

	public static Crew of(Player owner) {
		return new Crew(List.of(new Mate(owner.getUUID(), owner.getPlainTextName())));
	}

	public boolean isOwner(Player player) {
		return !mates.isEmpty() && mates.getFirst().id.equals(player.getUUID());
	}

	public boolean has(UUID id) {
		return mates.stream().anyMatch(m -> m.id.equals(id));
	}

	/** Whether this player may do with the ship what its owner may. */
	public boolean allows(Player player) {
		return mates.isEmpty() || player.isCreative() || has(player.getUUID());
	}

	/** Without this one, or with them if they were not in it. The owner always stays. */
	public Crew toggle(Mate mate) {
		if (mates.isEmpty() || mates.getFirst().id.equals(mate.id)) {
			return this;
		}
		List<Mate> now = new ArrayList<>(mates);
		if (!now.removeIf(m -> m.id.equals(mate.id)) && now.size() < MOST) {
			now.add(mate);
		}
		return new Crew(List.copyOf(now));
	}
}
