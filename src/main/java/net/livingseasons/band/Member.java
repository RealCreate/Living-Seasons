package net.livingseasons.band;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Someone in a player's band. This is all there is to them: the one you see in the world is made from it whenever it is needed,
 * so nobody gets lost behind a portal or in land that is not loaded.
 *
 * @param id     tells the members of one band apart
 * @param look   which face a soldier has
 * @param xp     on the way to the next level
 * @param post   where they were told to stay
 * @param back   the game time when they have recovered from a fall, or 0
 * @param health the part of their health that is left
 */
public record Member(int id, Role role, int look, int level, int xp, Order order, Optional<GlobalPos> post, long back, float health) {
	public static final int MAX_LEVEL = 20;

	public enum Order implements StringRepresentable {
		FOLLOW, HOLD,
		/** Not here at all until called. */
		REST;

		static final Codec<Order> CODEC = StringRepresentable.fromEnum(Order::values);

		@Override
		public String getSerializedName() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	static final Codec<Member> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("id").forGetter(Member::id),
		Role.CODEC.fieldOf("role").forGetter(Member::role),
		Codec.INT.optionalFieldOf("look", 0).forGetter(Member::look),
		Codec.INT.optionalFieldOf("level", 1).forGetter(Member::level),
		Codec.INT.optionalFieldOf("xp", 0).forGetter(Member::xp),
		Order.CODEC.optionalFieldOf("order", Order.FOLLOW).forGetter(Member::order),
		GlobalPos.CODEC.optionalFieldOf("post").forGetter(Member::post),
		Codec.LONG.optionalFieldOf("back", 0L).forGetter(Member::back),
		Codec.FLOAT.optionalFieldOf("health", 1f).forGetter(Member::health)
	).apply(i, Member::new));

	void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(id);
		buf.writeEnum(role);
		buf.writeVarInt(look);
		buf.writeVarInt(level);
		buf.writeVarInt(xp);
		buf.writeEnum(order);
		buf.writeVarLong(back);
		buf.writeFloat(health);
	}

	static Member read(RegistryFriendlyByteBuf buf) {
		return new Member(buf.readVarInt(), buf.readEnum(Role.class), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readEnum(Order.class), Optional.empty(), buf.readVarLong(), buf.readFloat());
	}

	/** What the next level costs. */
	public int need() {
		return 12 + 8 * level;
	}

	/** Fell, and has not recovered yet. */
	public boolean isHurt(long now) {
		return back > now;
	}

	/** Whether they are out in the world with their player. */
	public boolean isOut(long now) {
		return order != Order.REST && !isHurt(now);
	}

	/** Their name in the band: a companion's own, or a soldier's rank. */
	public Component title() {
		return role.companion ? role.title() : Component.translatable("livingseasons.band.rank." + (level >= 15 ? 3 : level >= 9 ? 2 : level >= 4 ? 1 : 0), role.title());
	}

	Member told(Order order, @Nullable GlobalPos post) {
		return new Member(id, role, look, level, xp, order, Optional.ofNullable(post), back, health);
	}

	Member fell(long back) {
		return new Member(id, role, look, level, xp, Order.FOLLOW, Optional.empty(), back, 1f);
	}

	Member withHealth(float health) {
		return new Member(id, role, look, level, xp, order, post, back, health);
	}

	Member learned(int more) {
		int nextLevel = level;
		int left = xp + more;
		while (nextLevel < MAX_LEVEL && left >= 12 + 8 * nextLevel) {
			left -= 12 + 8 * nextLevel;
			nextLevel++;
		}
		return new Member(id, role, look, nextLevel, nextLevel == MAX_LEVEL ? 0 : left, order, post, back, health);
	}
}
