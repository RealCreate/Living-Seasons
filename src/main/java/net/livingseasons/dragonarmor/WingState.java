package net.livingseasons.dragonarmor;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What everyone around has to know about a player's dragon wings, to draw them.
 *
 * @param beats  wingbeats left
 * @param guard  arrows they can still stop
 * @param strokes counts wingbeats, so that everyone sees each one
 * @param hits   counts stopped arrows
 */
public record WingState(int beats, int guard, int strokes, int hits) {
	public static final WingState NONE = new WingState(0, 0, 0, 0);
	public static final StreamCodec<ByteBuf, WingState> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, WingState::beats, ByteBufCodecs.VAR_INT, WingState::guard,
		ByteBufCodecs.VAR_INT, WingState::strokes, ByteBufCodecs.VAR_INT, WingState::hits, WingState::new);
}
