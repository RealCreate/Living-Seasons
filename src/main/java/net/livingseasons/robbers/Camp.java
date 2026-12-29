package net.livingseasons.robbers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A camp of robbers, with everything needed to leave the land as it was once they are gone. */
final class Camp {
	enum Stage {
		/** The chief has the key. */
		HELD,
		/** The chief is beaten, and the cage can be opened. */
		OPEN,
		/** Whoever sat in it is free, but has not been told where to go. */
		FREE,
		/** Nobody is here any more. */
		LEFT;

		static final Codec<Stage> CODEC = Codec.STRING.xmap(Stage::valueOf, Stage::name);
	}

	/** One block of the camp, and what was there before. */
	record Placed(BlockPos pos, BlockState before, BlockState after) {
		static final Codec<Placed> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Placed::pos),
			BlockState.CODEC.fieldOf("before").forGetter(Placed::before),
			BlockState.CODEC.fieldOf("after").forGetter(Placed::after)
		).apply(i, Placed::new));
	}

	/** The village its captive comes from: the middle, and the chunk that it is known by. */
	record Origin(int chunkX, int chunkZ, int x, int z) {
		static final Codec<Origin> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("cx").forGetter(Origin::chunkX),
			Codec.INT.fieldOf("cz").forGetter(Origin::chunkZ),
			Codec.INT.fieldOf("x").forGetter(Origin::x),
			Codec.INT.fieldOf("z").forGetter(Origin::z)
		).apply(i, Origin::new));
	}

	private static final Codec<Set<UUID>> PLAYERS = UUIDUtil.CODEC.listOf().xmap(HashSet::new, List::copyOf);

	static final Codec<Camp> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("id").forGetter(c -> c.id),
		BlockPos.CODEC.fieldOf("center").forGetter(c -> c.center),
		Direction.CODEC.fieldOf("road").forGetter(c -> c.road),
		Codec.INT.fieldOf("danger").forGetter(c -> c.danger),
		Codec.LONG.fieldOf("since").forGetter(c -> c.since),
		Origin.CODEC.fieldOf("origin").forGetter(c -> c.origin),
		UUIDUtil.CODEC.fieldOf("captive").forGetter(c -> c.captive),
		Codec.STRING.fieldOf("name").forGetter(c -> c.name),
		Placed.CODEC.listOf().fieldOf("blocks").forGetter(c -> c.blocks),
		Stage.CODEC.fieldOf("stage").forGetter(c -> c.stage),
		Codec.LONG.fieldOf("changed").forGetter(c -> c.changed),
		PLAYERS.fieldOf("helpers").forGetter(c -> c.helpers),
		PLAYERS.fieldOf("told").forGetter(c -> c.told)
	).apply(i, Camp::new));

	final int id;
	final BlockPos center;
	/** Where the road is, as seen from the fire. */
	final Direction road;
	final int danger;
	final long since;
	final Origin origin;
	final UUID captive;
	final String name;
	final List<Placed> blocks;
	Stage stage;
	/** When it came to this stage, in game time. */
	long changed;
	/** Players who fought here. */
	final Set<UUID> helpers;
	/** Players who know of it. */
	final Set<UUID> told;
	/** How often nobody was found in it. */
	int empty;

	Camp(int id, BlockPos center, Direction road, int danger, long since, Origin origin, UUID captive, String name, List<Placed> blocks, Stage stage, long changed, Set<UUID> helpers, Set<UUID> told) {
		this.id = id;
		this.center = center;
		this.road = road;
		this.danger = danger;
		this.since = since;
		this.origin = origin;
		this.captive = captive;
		this.name = name;
		this.blocks = new ArrayList<>(blocks);
		this.stage = stage;
		this.changed = changed;
		this.helpers = helpers;
		this.told = told;
	}
}
