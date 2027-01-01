package net.livingseasons.dragonfight;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** What our fight remembers about one dragon. It is saved with the dragon. */
final class DragonState {
	static final Codec<DragonState> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("rank").forGetter(s -> s.rank),
		Codec.INT.optionalFieldOf("stage", 0).forGetter(s -> s.stage),
		Codec.LONG.optionalFieldOf("last_fight", 0L).forGetter(s -> s.lastFight),
		BlockPos.CODEC.listOf().optionalFieldOf("broken", List.of()).forGetter(s -> s.broken),
		UUIDUtil.CODEC.listOf().optionalFieldOf("fighters", List.of()).forGetter(s -> List.copyOf(s.fighters))
	).apply(i, DragonState::new));

	/** How many dragons were beaten before this one, up to {@link DragonFights#MAX_RANK}. */
	final int rank;
	/** 0 at first, 1 below two thirds of its health, 2 below one third. It never goes back. */
	int stage;
	/** Game time when someone last stood in the arena. */
	long lastFight;
	/** Where crystals were broken that the dragon can call back. */
	final List<BlockPos> broken;
	/** Everyone who struck the dragon or one of its crystals. */
	final Set<UUID> fighters;

	// --- Only while the dragon is loaded ---
	/** When each player was last seen alive in the arena, for the size of the group. */
	final Map<UUID, Long> seen = new HashMap<>();
	/** When each player last hurt the dragon. */
	final Map<UUID, Long> struck = new HashMap<>();
	/** Who already has the credit of the game itself for this dragon: whoever struck last. */
	@org.jspecify.annotations.Nullable UUID slayer;
	int group = 1;
	int nextStrike = 200;
	int nextVolley = 160;
	int nextCharge = 200;
	int nextGust = 60;
	/** The marks below the bar. */
	net.livingseasons.bars.@org.jspecify.annotations.Nullable Helpers helpers;

	private DragonState(int rank, int stage, long lastFight, List<BlockPos> broken, List<UUID> fighters) {
		this.rank = rank;
		this.stage = stage;
		this.lastFight = lastFight;
		this.broken = new ArrayList<>(broken);
		this.fighters = new HashSet<>(fighters);
	}

	DragonState(int rank, long now) {
		this(rank, 0, now, List.of(), List.of());
	}
}
