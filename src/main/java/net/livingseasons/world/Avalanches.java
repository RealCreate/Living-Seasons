package net.livingseasons.world;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Mountain snow has one rule: a pile more than two layers taller than its downhill (or level) neighbour slides.
 * Most slides move a layer or two and stop. After a week of storms whole slopes sit one layer from the limit,
 * and a snowball (or one more slide) sets off a real avalanche that picks up snow as it runs downhill.
 * Tree trunks stop avalanches.
 *
 * Work is queued and processed with a fixed budget per tick, so a huge avalanche can never cause a lag spike.
 */
public final class Avalanches {
	private Avalanches() {
	}

	private record Task(int x, int z, int mass, int steps, int dirIndex) {
	}

	private static final Map<ServerLevel, ArrayDeque<Task>> QUEUES = new IdentityHashMap<>();
	private static final int MAX_QUEUE = 4096;
	private static final int SLIDE_DIFFERENCE = 3; // "two layers taller" means a difference of 3+
	private static final Direction[] DIRS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

	private static ArrayDeque<Task> queue(ServerLevel level) {
		return QUEUES.computeIfAbsent(level, l -> new ArrayDeque<>());
	}

	public static void clear() {
		QUEUES.clear();
	}

	/** Check whether this column is now unstable and should slide. */
	public static void checkSlide(ServerLevel level, int x, int z) {
		ArrayDeque<Task> q = queue(level);
		if (q.size() < MAX_QUEUE) {
			q.add(new Task(x, z, 0, 0, -1));
		}
	}

	/** Something hit the snow here (a snowball). Starts an avalanche if the slope is close to the limit, and says whether it did. */
	public static boolean disturb(ServerLevel level, BlockPos hit) {
		if (!SeasonsConfig.INSTANCE.avalanches) {
			return false;
		}
		SnowColumn col = SnowColumn.at(level, hit.getX(), hit.getZ());
		if (col.layers < 2) {
			return false;
		}
		for (Direction d : DIRS) {
			SnowColumn n = SnowColumn.at(level, hit.getX() + d.getStepX(), hit.getZ() + d.getStepZ());
			if (n.base.getY() <= col.base.getY() && col.layers - n.layers >= SLIDE_DIFFERENCE - 1) {
				startAvalanche(level, hit.getX(), hit.getZ());
				return true;
			}
			if (n.base.getY() < col.base.getY() && n.layers >= 2) {
				startAvalanche(level, hit.getX(), hit.getZ());
				return true;
			}
		}
		return false;
	}

	private static void startAvalanche(ServerLevel level, int x, int z) {
		ArrayDeque<Task> q = queue(level);
		q.addFirst(new Task(x, z, 1, 0, -1));
		Sounds.snow(level, SnowColumn.at(level, x, z).base, 2.0f, 0.5f);
	}

	public static void tick(ServerLevel level) {
		ArrayDeque<Task> q = QUEUES.get(level);
		if (q == null || q.isEmpty()) {
			return;
		}
		int budget = SeasonsConfig.INSTANCE.avalancheStepsPerTick;
		while (budget-- > 0 && !q.isEmpty()) {
			Task t = q.poll();
			if (!level.hasChunkAt(new BlockPos(t.x, 0, t.z))) {
				continue;
			}
			if (t.mass > 0) {
				avalancheStep(level, q, t);
			} else {
				slideStep(level, q, t);
			}
		}
	}

	/** Columns are blocked by tree trunks (and walls) standing in the way. */
	private static boolean blocked(ServerLevel level, SnowColumn from, SnowColumn to) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dy = 0; dy <= 2; dy++) {
			p.set(to.base.getX(), from.base.getY() + dy, to.base.getZ());
			if (level.getBlockState(p).is(BlockTags.LOGS)) {
				return true;
			}
		}
		return false;
	}

	private static void slideStep(ServerLevel level, ArrayDeque<Task> q, Task t) {
		SnowColumn col = SnowColumn.at(level, t.x, t.z);
		if (col.layers < SLIDE_DIFFERENCE) {
			return;
		}
		SnowColumn best = null;
		int bestDiff = SLIDE_DIFFERENCE - 1;
		boolean mountainous = col.base.getY() > level.getSeaLevel() + 40;
		for (Direction d : DIRS) {
			SnowColumn n = SnowColumn.at(level, t.x + d.getStepX(), t.z + d.getStepZ());
			int drop = col.base.getY() - n.base.getY();
			// Only slopes slide. On flat lowland ground, wind drifts against walls stay put.
			if (drop < 0 || drop > 4 || blocked(level, col, n)) {
				continue;
			}
			if (n.layers == 0 && !SnowColumn.canHoldSnow(level, n.base)) {
				continue;
			}
			int diff = col.layers - n.layers;
			// On flat lowland, drifts against walls stay put, but a pile more than a block taller than
			// its neighbour slumps into a slope instead of standing up like a pillar.
			if (drop == 0 && !mountainous && diff < 8) {
				continue;
			}
			if (diff > bestDiff) {
				bestDiff = diff;
				best = n;
			}
		}
		if (best == null) {
			return;
		}
		int move = bestDiff / 2;
		int placed = SnowColumn.setLayers(level, best.base, best.layers + move) - best.layers;
		if (placed <= 0) {
			return;
		}
		SnowColumn.setLayers(level, col.base, col.layers - placed);
		puff(level, best.base);
		// A big slide down a slope keeps going as an avalanche.
		if (placed >= 3 && best.base.getY() < col.base.getY()) {
			q.addFirst(new Task(best.base.getX(), best.base.getZ(), placed, 0, -1));
			return;
		}
		if (q.size() < MAX_QUEUE - 5) {
			q.add(new Task(best.base.getX(), best.base.getZ(), 0, 0, -1));
			for (Direction d : DIRS) {
				q.add(new Task(t.x + d.getStepX(), t.z + d.getStepZ(), 0, 0, -1));
			}
		}
	}

	private static void avalancheStep(ServerLevel level, ArrayDeque<Task> q, Task t) {
		SnowColumn col = SnowColumn.at(level, t.x, t.z);
		int mass = t.mass;

		// Pick up the loose snow here, leaving a thin layer behind.
		if (col.layers > 1) {
			mass += col.layers - 1;
			SnowColumn.setLayers(level, col.base, 1);
		}

		// Find the steepest way down that is not blocked by trees.
		SnowColumn next = null;
		int bestDrop = 0;
		int nextDir = -1;
		for (int i = 0; i < 4; i++) {
			Direction d = DIRS[i];
			SnowColumn n = SnowColumn.at(level, t.x + d.getStepX(), t.z + d.getStepZ());
			int drop = col.base.getY() - n.base.getY();
			if (drop <= 0 || drop > 6) {
				continue;
			}
			if (blocked(level, col, n)) {
				// Trees stop it right here.
				next = null;
				bestDrop = -1;
				break;
			}
			// Prefer keeping the same direction so it runs in a line.
			int score = drop * 2 + (i == t.dirIndex ? 1 : 0);
			if (score > bestDrop) {
				bestDrop = score;
				next = n;
				nextDir = i;
			}
		}

		puff(level, col.base);
		shove(level, col.base, nextDir);
		if (next == null || t.steps > 96) {
			deposit(level, col, mass);
			return;
		}
		if (t.steps % 4 == 0) {
			Sounds.snow(level, col.base, 1.5f, 0.4f + level.getRandom().nextFloat() * 0.3f);
		}
		q.addFirst(new Task(next.base.getX(), next.base.getZ(), mass, t.steps + 1, nextDir));
	}

	/** Dump the avalanche: pile it up here and spill the rest onto neighbours. */
	private static void deposit(ServerLevel level, SnowColumn col, int mass) {
		int here = SnowColumn.setLayers(level, col.base, Math.min(SnowColumn.MAX_LAYERS, col.layers + mass)) - col.layers;
		int left = mass - Math.max(0, here);
		for (Direction d : DIRS) {
			if (left <= 0) {
				break;
			}
			SnowColumn n = SnowColumn.at(level, col.base.getX() + d.getStepX(), col.base.getZ() + d.getStepZ());
			if (Math.abs(n.base.getY() - col.base.getY()) > 2) {
				continue;
			}
			int add = Math.min(left, 16);
			int p = SnowColumn.setLayers(level, n.base, Math.min(SnowColumn.MAX_LAYERS, n.layers + add)) - n.layers;
			left -= Math.max(0, p);
		}
	}

	private static void puff(ServerLevel level, BlockPos pos) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()),
			pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.5, 0.4, 0.5, 0.05);
	}

	/** Knock anyone in the way down the slope. */
	private static void shove(ServerLevel level, BlockPos pos, int dirIndex) {
		if (dirIndex < 0) {
			return;
		}
		Direction d = DIRS[dirIndex];
		AABB box = new AABB(pos).inflate(0.5, 1.5, 0.5);
		for (Entity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
			e.push(new Vec3(d.getStepX() * 0.6, 0.25, d.getStepZ() * 0.6));
			if (e instanceof ServerPlayer player) {
				Deeds.add(player, "avalanche_hit", 1);
			}
		}
	}
}
