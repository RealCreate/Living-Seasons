package net.livingseasons.skills;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Chop one log of a natural tree with an axe and the whole tree above that log comes down, but it takes about as long
 * as chopping every log yourself. A higher Woodcutting level makes it faster. Sneak to break one log.
 *
 * <p>A tree is logs connected to the log you hit (not going below it) with natural, non-persistent leaves on them, so
 * log houses and player-placed leaves are left alone. The world's few giants, with more logs than {@code maxTreeLogs}, stand
 * too firm to fell: they lose one log at a time. The scan runs once when you start chopping a log and is cached,
 * on the client and on the server alike, so both agree on how long the chop takes.
 */
public final class TreeFelling {
	private static final int MIN_LEAVES = 4;
	private static final int MAX_RADIUS = 20;
	private static final int MAX_HEIGHT = 100;

	/** Result of a scan: the logs (packed positions, the chopped one first) or null if it is not a natural tree. */
	private record Scan(BlockPos pos, long gameTime, long[] logs) {
	}

	/** Crowns of felled trees: their leaves drop within a second instead of hanging in the air for a minute. */
	private record Crown(ServerLevel level, long[] leaves, long startTick) {
	}

	private static final List<Crown> CROWNS = new ArrayList<>();
	private static final int MAX_CROWN_LEAVES = 8192;
	private static final int LEAVES_PER_TICK = 48;

	private static final Map<Player, Scan> CLIENT_CACHE = new WeakHashMap<>();
	private static final Map<Player, Scan> SERVER_CACHE = new WeakHashMap<>();

	private TreeFelling() {
	}

	public static boolean canFell(Player player, ItemStack tool) {
		return SkillsConfig.INSTANCE.treeFelling && !player.isShiftKeyDown() && !player.isCreative() && tool.is(ItemTags.AXES);
	}

	/** The tree's logs if the player is about to fell a tree by breaking this log, else null. */
	public static long @Nullable [] treeAt(Player player, BlockGetter level, BlockPos pos, BlockState state) {
		if (!state.is(BlockTags.LOGS) || !canFell(player, player.getMainHandItem())) {
			return null;
		}
		Map<Player, Scan> cache = player.level().isClientSide() ? CLIENT_CACHE : SERVER_CACHE;
		long now = player.level().getGameTime();
		synchronized (cache) {
			Scan scan = cache.get(player);
			if (scan == null || !scan.pos.equals(pos) || now - scan.gameTime > 40 || now < scan.gameTime) {
				scan = new Scan(pos.immutable(), now, scan(level, pos, state));
				cache.put(player, scan);
			}
			return scan.logs.length == 0 ? null : scan.logs;
		}
	}

	private static long[] scan(BlockGetter level, BlockPos start, BlockState startState) {
		int max = SkillsConfig.INSTANCE.maxTreeLogs;
		LongOpenHashSet seen = new LongOpenHashSet();
		LongArrayList logs = new LongArrayList();
		LongArrayList queue = new LongArrayList();
		queue.add(start.asLong());
		seen.add(start.asLong());
		int leaves = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
		for (int i = 0; i < queue.size() && logs.size() <= max; i++) {
			p.set(queue.getLong(i));
			logs.add(p.asLong());
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = 0; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx == 0 && dy == 0 && dz == 0) {
							continue;
						}
						n.setWithOffset(p, dx, dy, dz);
						if (Math.abs(n.getX() - start.getX()) > MAX_RADIUS || Math.abs(n.getZ() - start.getZ()) > MAX_RADIUS
							|| n.getY() - start.getY() > MAX_HEIGHT) {
							continue;
						}
						BlockState s = level.getBlockState(n);
						if (s.is(BlockTags.LOGS)) {
							if (seen.add(n.asLong())) {
								queue.add(n.asLong());
							}
						} else if (leaves < MIN_LEAVES && s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT)
							&& seen.add(n.asLong())) {
							leaves++;
						}
					}
				}
			}
			// Sideways branches can dip one block below their trunk joint.
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if ((dx != 0 || dz != 0) && p.getY() > start.getY()) {
						n.setWithOffset(p, dx, -1, dz);
						if (level.getBlockState(n).is(BlockTags.LOGS) && seen.add(n.asLong())) {
							queue.add(n.asLong());
						}
					}
				}
			}
		}
		// A single log, or logs without natural leaves, is not a tree (log cabins, stripped beams, fallen logs).
		if (logs.size() < 2 || logs.size() > max || leaves < MIN_LEAVES) {
			return new long[0];
		}
		return logs.toLongArray();
	}

	/**
	 * How many logs' worth of work a tree is. Small trees count every log. A big tree is more work than a small one, but
	 * its many branches come down with the trunk: 100 logs are the work of 40, 900 the work of 120.
	 */
	public static float effort(int logCount) {
		return logCount <= 16 ? logCount : 4f * (float) Math.sqrt(logCount);
	}

	/** Multiplier on the per-tick break progress of this log: felling takes as long as chopping the tree's effort in logs. */
	public static float progressMultiplier(Player player, int logCount) {
		SkillData data = Skills.data(player);
		float time = Leveling.fellingTime(SkillsConfig.INSTANCE.skills ? data.level(Skill.WOODCUTTING) : 1);
		if (logCount >= 30 && data.has(Perk.GIANT_SLAYER)) {
			time *= 0.6f;
		}
		return 1f / Math.max(0.05f, effort(logCount) * time);
	}

	/** Server: the first log just broke, bring down the rest. */
	public static void fell(ServerLevel level, ServerPlayer player, long[] logs, BlockState firstLog) {
		ItemStack axe = player.getMainHandItem();
		SkillData data = Skills.data(player);
		boolean carry = data.has(Perk.LOG_CARRIER);
		boolean cleanCut = data.has(Perk.CLEAN_CUT);
		int felled = 1;
		// The axe wears by the work done, not by every twig that comes down.
		float wearPerLog = effort(logs.length) / logs.length * (cleanCut ? 0.5f : 1f);
		float wear = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		// Top down, so the trunk goes last and the crown seems to come down onto it.
		for (int i = logs.length - 1; i >= 1; i--) {
			if (axe.isEmpty() || !axe.is(ItemTags.AXES)) {
				break;
			}
			p.set(logs[i]);
			BlockState state = level.getBlockState(p);
			if (!state.is(BlockTags.LOGS)) {
				continue;
			}
			if (carry) {
				for (ItemStack drop : net.minecraft.world.level.block.Block.getDrops(state, level, p, level.getBlockEntity(p), player, axe)) {
					if (!player.getInventory().add(drop)) {
						net.minecraft.world.level.block.Block.popResource(level, p, drop);
					}
				}
				level.destroyBlock(p, false, player, 512);
			} else {
				level.destroyBlock(p, true, player, 512);
			}
			felled++;
			wear += wearPerLog;
			if (wear >= 1) {
				wear--;
				axe.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
			}
		}
		collectCrown(level, logs);
		BlockPos base = BlockPos.of(logs[0]);
		level.playSound(null, base.above(2), SoundEvents.BIG_DRIPLEAF_TILT_DOWN, SoundSource.BLOCKS, 1.5f, 0.5f);
		level.playSound(null, base, SoundEvents.GENERIC_BIG_FALL, SoundSource.BLOCKS, 1.5f, 0.6f);
		if (felled >= 2) {
			String kind = treeKind(firstLog);
			if (data.has(Perk.REPLANTER)) {
				replant(level, base, kind);
			}
			Skills.onTreeFelled(player, kind, felled);
		}
	}

	/** "oak" for oak_log, "dark_oak" for dark_oak_wood, "crimson" for crimson_stem. */
	static String treeKind(BlockState log) {
		String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(log.getBlock()).getPath();
		for (String suffix : new String[]{"_log", "_wood", "_stem", "_hyphae"}) {
			if (path.endsWith(suffix)) {
				path = path.substring(0, path.length() - suffix.length());
				break;
			}
		}
		return path.startsWith("stripped_") ? path.substring("stripped_".length()) : path;
	}

	private static void replant(ServerLevel level, BlockPos stump, String kind) {
		String id = kind.equals("mangrove") ? "mangrove_propagule" : kind + "_sapling";
		net.minecraft.resources.Identifier key = net.minecraft.resources.Identifier.withDefaultNamespace(id);
		net.minecraft.world.level.block.Block sapling = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(key);
		if (sapling == null || sapling == net.minecraft.world.level.block.Blocks.AIR) {
			return;
		}
		BlockState state = sapling.defaultBlockState();
		if (level.getBlockState(stump).isAir() && state.canSurvive(level, stump)) {
			level.setBlockAndUpdate(stump, state);
		}
	}

	private static void collectCrown(ServerLevel level, long[] logs) {
		LongOpenHashSet seen = new LongOpenHashSet();
		LongArrayList leaves = new LongArrayList();
		BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		LongArrayList frontier = new LongArrayList(logs);
		// Leaves within 6 steps of a felled log, the same reach that keeps leaves alive in vanilla.
		for (int step = 0; step < 6 && !frontier.isEmpty() && leaves.size() < MAX_CROWN_LEAVES; step++) {
			LongArrayList next = new LongArrayList();
			for (int i = 0; i < frontier.size(); i++) {
				p.set(frontier.getLong(i));
				for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
					n.setWithOffset(p, d);
					long key = n.asLong();
					if (seen.add(key)) {
						BlockState s = level.getBlockState(n);
						if (s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT) && leaves.size() < MAX_CROWN_LEAVES) {
							leaves.add(key);
							next.add(key);
						}
					}
				}
			}
			frontier = next;
		}
		if (!leaves.isEmpty()) {
			CROWNS.add(new Crown(level, leaves.toLongArray(), level.getGameTime()));
		}
	}

	/**
	 * Server tick: once the leaves have recomputed their distance to the nearest log (a few ticks after the logs went),
	 * drop the ones that lost their tree. Leaves still held up by a neighbouring tree keep a lower distance and stay.
	 */
	public static void tickCrowns() {
		if (CROWNS.isEmpty()) {
			return;
		}
		// Big crowns fall faster, so every tree is bare within a few seconds.
		int budget = LEAVES_PER_TICK;
		for (Crown crown : CROWNS) {
			budget = Math.max(budget, crown.leaves.length / 60);
		}
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (Iterator<Crown> it = CROWNS.iterator(); it.hasNext() && budget > 0; ) {
			Crown crown = it.next();
			long age = crown.level.getGameTime() - crown.startTick;
			if (age < 10) {
				continue;
			}
			long[] leaves = crown.leaves;
			int done = 0;
			for (int i = 0; i < leaves.length; i++) {
				if (leaves[i] == Long.MIN_VALUE) {
					done++;
					continue;
				}
				if (budget <= 0) {
					break;
				}
				p.set(leaves[i]);
				leaves[i] = Long.MIN_VALUE;
				done++;
				if (!crown.level.isLoaded(p)) {
					continue;
				}
				BlockState s = crown.level.getBlockState(p);
				if (s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.DISTANCE) >= LeavesBlock.DECAY_DISTANCE) {
					crown.level.destroyBlock(p, true, null, 512);
					budget -= 2;
				} else {
					budget--;
				}
			}
			if (done >= leaves.length || age > 400) {
				it.remove();
			}
		}
	}

	public static void clear() {
		CROWNS.clear();
	}
}
