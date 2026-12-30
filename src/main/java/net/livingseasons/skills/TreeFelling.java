package net.livingseasons.skills;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.worldgen.WorldgenBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CreakingHeartBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Chop one log of a natural tree with an axe and the whole tree above that log comes down, but it takes about as long
 * as chopping every log yourself. A higher Woodcutting level makes it faster, and fells bigger trees. Sneak to break one log.
 *
 * <p>{@link TreeShape} finds the tree: logs connected to the log you hit (not going below it) that carry natural leaves, so
 * log houses and player-placed leaves are left alone. The scan runs once when you start chopping a log and is cached,
 * on the client and on the server alike, so both agree on how long the chop takes. Big trees fall over many ticks.
 */
public final class TreeFelling {
	/** Trees up to this size come down at once, with every log dropping where it was. */
	private static final int AT_ONCE = 256;
	/** Bigger ones take at most this many ticks. */
	private static final int FALL_TICKS = 100;
	private static final int LOGS_PER_TICK = 32;
	/** Blocks per tick that break with sound and splinters. The rest just go, or the client would drown in particles. */
	private static final int SPLINTERS_PER_TICK = 12;
	private static final int MAX_CROWN_LEAVES = 40_000;
	/** From this many leaves on, what they drop is gathered in stacks at the stump. */
	private static final int BIG_CROWN = 2000;
	private static final int LEAVES_PER_TICK = 48;
	/** How many ticks the falling crown is behind the falling wood. */
	private static final int LEAF_LAG = 12;

	/** Result of a scan, for the log at a position. */
	private record Scan(BlockPos pos, long gameTime, int max, TreeShape.Result tree) {
		boolean isCurrent(BlockPos at, long now, int limit) {
			// Looking at a giant again takes a moment, and it does not change much while you chop it.
			return pos.equals(at) && max == limit && now >= gameTime && now - gameTime <= Math.max(40, tree.logs().length / 10);
		}
	}

	/** Drops of a big tree, gathered so that thousands of logs do not become thousands of items. */
	private static final class Haul {
		private final List<ItemStack> stacks = new ArrayList<>();
		private final List<Integer> counts = new ArrayList<>();
		/** Who gets it all, if someone else than a player is at work. */
		private final java.util.function.@Nullable Consumer<ItemStack> worker;

		Haul(java.util.function.@Nullable Consumer<ItemStack> worker) {
			this.worker = worker;
		}

		void add(List<ItemStack> drops) {
			for (ItemStack drop : drops) {
				int i = 0;
				while (i < stacks.size() && !ItemStack.isSameItemSameComponents(stacks.get(i), drop)) {
					i++;
				}
				if (i == stacks.size()) {
					stacks.add(drop.copyWithCount(1));
					counts.add(0);
				}
				counts.set(i, counts.get(i) + drop.getCount());
			}
		}

		/** Into the inventory of a player who carries logs, else in full stacks on the ground. */
		void deliver(ServerLevel level, BlockPos pos, @Nullable ServerPlayer carrier) {
			for (int i = 0; i < stacks.size(); i++) {
				for (int left = counts.get(i); left > 0; ) {
					ItemStack stack = stacks.get(i).copyWithCount(Math.min(left, stacks.get(i).getMaxStackSize()));
					left -= stack.getCount();
					if (worker != null) {
						worker.accept(stack);
						continue;
					}
					give(level, pos, stack, carrier);
				}
			}
			stacks.clear();
			counts.clear();
		}
	}

	/** A big tree on its way down, from the top. */
	private static final class Fall {
		final ServerLevel level;
		final long[] logs;
		final ItemStack axe;
		final @Nullable ServerPlayer carrier;
		final BlockPos stump;
		final Haul haul;
		int left;
		/** The crown from the top down, found in the tick after the chop. */
		long @Nullable [] leaves;
		int nextLeaf;
		/** How high the wood still stood after each tick. */
		final IntArrayList heights = new IntArrayList();
		/** Leaves that still had wood close by when their turn came. */
		final LongArrayList held = new LongArrayList();

		Fall(ServerLevel level, long[] logs, ItemStack axe, @Nullable ServerPlayer carrier, BlockPos stump, java.util.function.@Nullable Consumer<ItemStack> worker) {
			haul = new Haul(worker);
			this.level = level;
			this.logs = logs;
			this.axe = axe;
			this.carrier = carrier;
			this.stump = stump;
			left = logs.length - 1;
		}

		/** True when all of it is down. */
		boolean drop(int count) {
			if (leaves == null) {
				leaves = crownOf(level, logs, SIDES);
				LongArrays.quickSort(leaves, (a, b) -> Integer.compare(BlockPos.getY(b), BlockPos.getY(a)));
			}
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			int splinters = Math.max(1, count / SPLINTERS_PER_TICK);
			for (; count > 0 && left > 0; count--, left--) {
				p.set(logs[left]);
				if (!level.isLoaded(p)) {
					continue;
				}
				BlockState state = level.getBlockState(p);
				if (!isWood(state)) {
					continue;
				}
				haul.add(Block.getDrops(state, level, p, level.getBlockEntity(p), carrier, axe));
				if (left % splinters == 0) {
					level.destroyBlock(p, false, null, 512);
				} else {
					level.removeBlock(p, false);
				}
			}
			if (left > 0) {
				heights.add(BlockPos.getY(logs[left]));
				if (heights.size() > LEAF_LAG) {
					dropLeavesAbove(heights.getInt(heights.size() - 1 - LEAF_LAG) + 1);
				}
				return false;
			}
			haul.deliver(level, stump, carrier != null && !carrier.isRemoved() ? carrier : null);
			held.addElements(held.size(), leaves, nextLeaf, leaves.length - nextLeaf);
			addCrown(level, held.toLongArray(), stump, haul.worker);
			thud(level, stump);
			return true;
		}

		/** The crown comes down with the wood. It stays a little behind, because leaves need a few ticks to notice that their log is gone. */
		private void dropLeavesAbove(int y) {
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			int most = Math.max(LEAVES_PER_TICK, leaves.length / 40);
			for (int broken = 0; broken < most && nextLeaf < leaves.length && BlockPos.getY(leaves[nextLeaf]) > y; nextLeaf++) {
				p.set(leaves[nextLeaf]);
				BlockState state = level.isLoaded(p) ? level.getBlockState(p) : Blocks.AIR.defaultBlockState();
				if (isLoose(state)) {
					haul.add(Block.getDrops(state, level, p, null, null, ItemStack.EMPTY));
					if (broken++ < SPLINTERS_PER_TICK) {
						level.destroyBlock(p, false, null, 512);
					} else {
						level.removeBlock(p, false);
					}
				} else if (!state.isAir()) {
					held.add(leaves[nextLeaf]);
				}
			}
		}
	}

	/** Crowns of felled trees: their leaves drop within a second instead of hanging in the air for a minute. */
	private record Crown(ServerLevel level, long[] leaves, long startTick, BlockPos stump, Haul haul) {
	}

	private static final List<BlockPos> SIDES = Arrays.stream(Direction.values()).map(BlockPos.ZERO::relative).toList();
	private static final List<BlockPos> CORNERS = BlockPos.betweenClosedStream(-1, -1, -1, 1, 1, 1).map(BlockPos::immutable).toList();

	private static final List<Fall> FALLS = new ArrayList<>();
	private static final List<Crown> CROWNS = new ArrayList<>();
	private static final Map<Player, Scan> CLIENT_CACHE = new WeakHashMap<>();
	private static final Map<Player, Scan> SERVER_CACHE = new WeakHashMap<>();

	private static final TreeShape.Packing PACKING = new TreeShape.Packing() {
		@Override
		public long pack(int x, int y, int z) {
			return BlockPos.asLong(x, y, z);
		}

		@Override
		public int x(long key) {
			return BlockPos.getX(key);
		}

		@Override
		public int y(long key) {
			return BlockPos.getY(key);
		}

		@Override
		public int z(long key) {
			return BlockPos.getZ(key);
		}
	};

	private TreeFelling() {
	}

	public static boolean canFell(Player player, ItemStack tool) {
		return SkillsConfig.INSTANCE.treeFelling && !player.isShiftKeyDown() && !player.isCreative() && tool.is(ItemTags.AXES);
	}

	// --- How big a tree you can fell ---

	/** The most logs in a tree this player can fell at once. {@link TreeShape#MAX_LOGS} means every tree. */
	public static int maxLogs(SkillData data) {
		if (!SkillsConfig.INSTANCE.skills || fellsEverything(data)) {
			return TreeShape.MAX_LOGS;
		}
		return maxLogsAt(data.level(Skill.WOODCUTTING));
	}

	/** Giants come down from Prestige I. Where prestige is off, level 100 has to do. */
	public static boolean fellsEverything(SkillData data) {
		return data.prestige(Skill.WOODCUTTING) > 0 || SkillsConfig.INSTANCE.maxPrestige == 0 && data.level(Skill.WOODCUTTING) >= Skill.MAX_LEVEL;
	}

	/** The same for a Woodcutting level, before any prestige. */
	public static int maxLogsAt(int level) {
		int[] sizes = SkillsConfig.INSTANCE.fellingSizes;
		return sizes[Math.min(sizes.length - 1, level / Skill.TIER_LEVELS)];
	}

	/** Where every tree comes down: "Prestige I", or "level 100" without prestige. */
	public static String giantsFrom() {
		return SkillsConfig.INSTANCE.maxPrestige == 0 ? "level " + Skill.MAX_LEVEL : "Prestige I";
	}

	/** What the player needs for a tree of this many logs. */
	private static String needed(SkillData data, int size) {
		int now = data.level(Skill.WOODCUTTING);
		for (int level = (now / Skill.TIER_LEVELS + 1) * Skill.TIER_LEVELS; level < Skill.MAX_LEVEL; level += Skill.TIER_LEVELS) {
			if (maxLogsAt(level) >= size) {
				return "level " + level;
			}
		}
		return giantsFrom();
	}

	private static void tellTooBig(ServerPlayer player, int size) {
		SkillData data = Skills.data(player);
		String tree = size > 0 ? "This tree has " + size + " logs. " : "This tree is a giant. ";
		String need = size > 0 ? "To fell it whole you need Woodcutting " + needed(data, size) + "." : "You can fell trees of up to " + maxLogs(data) + " logs for now.";
		player.sendSystemMessage(Component.literal(tree + need).withStyle(ChatFormatting.YELLOW), true);
	}

	// --- Finding the tree ---

	/** The tree's logs if the player is about to fell a tree by breaking this log, else null. */
	public static long @Nullable [] treeAt(Player player, BlockGetter level, BlockPos pos, BlockState state) {
		if (!state.is(BlockTags.LOGS) || !canFell(player, player.getMainHandItem())) {
			return null;
		}
		Map<Player, Scan> cache = player.level().isClientSide() ? CLIENT_CACHE : SERVER_CACHE;
		long now = player.level().getGameTime();
		int max = maxLogs(Skills.data(player));
		synchronized (cache) {
			Scan scan = cache.get(player);
			if (scan == null || !scan.isCurrent(pos, now, max)) {
				scan = new Scan(pos.immutable(), now, max, find(player.level(), pos, max));
				cache.put(player, scan);
				if (scan.tree.tooBig() && player instanceof ServerPlayer sp) {
					tellTooBig(sp, scan.tree.size());
				}
			}
			return scan.tree.logs().length == 0 ? null : scan.tree.logs();
		}
	}

	/** The tree that the log at a position belongs to. Never loads chunks: what is not there is not part of the tree. */
	public static TreeShape.Result find(Level level, BlockPos pos, int max) {
		Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		return TreeShape.find((x, y, z) -> {
			long key = ChunkPos.pack(x >> 4, z >> 4);
			LevelChunk chunk = chunks.get(key);
			if (chunk == null && !chunks.containsKey(key)) {
				chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
				chunks.put(key, chunk);
			}
			if (chunk == null) {
				return TreeShape.OPEN;
			}
			BlockState state = chunk.getBlockState(p.set(x, y, z));
			// The logs of a village wall are no tree, even where one touches them.
			return level instanceof ServerLevel server && isWood(state) && net.livingseasons.work.Walls.isPart(server, p, state) ? TreeShape.OPEN : kind(state);
		}, PACKING, pos.getX(), pos.getY(), pos.getZ(), max);
	}

	/** Logs, and the creaking heart that pale oaks grow in their trunk. */
	private static boolean isWood(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(Blocks.CREAKING_HEART) && state.getValue(CreakingHeartBlock.NATURAL);
	}

	/** Leaves that grew. Some mods' leaves do not say whether they were placed by a player; those count as grown. */
	private static boolean isGrownLeaf(BlockState state) {
		return (state.getBlock() instanceof LeavesBlock || state.is(BlockTags.LEAVES)) && !state.getValueOrElse(LeavesBlock.PERSISTENT, false);
	}

	private static int kind(BlockState state) {
		if (state.isAir()) {
			return TreeShape.OPEN;
		}
		if (isWood(state)) {
			return TreeShape.LOG;
		}
		if (isGrownLeaf(state)) {
			return TreeShape.LEAF;
		}
		if (isCrown(state)) {
			return TreeShape.CROWN;
		}
		if (WorldgenBlocks.isOpen(state) || state.canBeReplaced() || state.getBlock() instanceof VegetationBlock || state.getBlock() instanceof CocoaBlock
			|| state.getBlock() instanceof HangingMossBlock || state.getBlock() instanceof GrowingPlantBlock || state.is(Blocks.BEE_NEST)) {
			return TreeShape.OPEN;
		}
		if (WorldgenBlocks.isNatural(state) || state.is(BlockTags.NYLIUM) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.DIRT)
			|| state.is(Blocks.MANGROVE_ROOTS) || state.is(Blocks.MUDDY_MANGROVE_ROOTS) || state.is(ModBlocks.SCORCHED_EARTH) || state.is(ModBlocks.THIN_ICE)) {
			return TreeShape.GROUND;
		}
		return TreeShape.BUILT;
	}

	/** What giant fungi wear for leaves, and the lights in moon trees. */
	private static boolean isCrown(BlockState state) {
		return state.is(BlockTags.WART_BLOCKS) || state.is(Blocks.SHROOMLIGHT) || state.is(Blocks.VERDANT_FROGLIGHT);
	}

	/** The wood of giant fungi. */
	private static boolean isStem(BlockState state) {
		String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		return path.endsWith("_stem") || path.endsWith("_hyphae");
	}

	// --- The work ---

	/**
	 * How many logs' worth of work a tree is. Small trees count every log. A big tree is more work than a small one, but
	 * its many branches come down with the trunk: 100 logs are the work of 40, 900 the work of 120, and a giant of 17,000
	 * that of 220.
	 */
	public static float effort(int logCount) {
		if (logCount <= 16) {
			return logCount;
		}
		return logCount <= 1000 ? 4f * (float) Math.sqrt(logCount) : 126.5f * (float) Math.pow(logCount / 1000f, 0.2);
	}

	/** Multiplier on the per-tick break progress of this log: felling takes as long as chopping the tree's effort in logs. */
	public static float progressMultiplier(Player player, int logCount) {
		SkillData data = Skills.data(player);
		float time = Leveling.fellingTime(SkillsConfig.INSTANCE.skills ? data.power(Skill.WOODCUTTING) : 0);
		if (logCount >= 30 && data.has(Perk.GIANT_SLAYER)) {
			time *= 0.6f;
		}
		return 1f / Math.max(0.05f, effort(logCount) * time);
	}

	private static void give(ServerLevel level, BlockPos pos, ItemStack stack, @Nullable ServerPlayer carrier) {
		if (carrier == null || !carrier.getInventory().add(stack)) {
			Block.popResource(level, pos, stack);
		}
	}

	/** Server: the first log just broke, bring down the rest. */
	public static void fell(ServerLevel level, ServerPlayer player, long[] logs, BlockState firstLog) {
		synchronized (SERVER_CACHE) {
			SERVER_CACHE.remove(player);
		}
		ItemStack axe = player.getMainHandItem();
		ItemStack usedAxe = axe.copy();
		SkillData data = Skills.data(player);
		ServerPlayer carrier = data.has(Perk.LOG_CARRIER) ? player : null;
		BlockPos base = BlockPos.of(logs[0]);
		Set<Block> saplings = data.has(Perk.REPLANTER) ? saplings(level, logs, firstLog) : Set.of();

		if (logs.length > AT_ONCE) {
			FALLS.add(new Fall(level, logs, usedAxe, carrier, base, null));
			level.playSound(null, base.above(2), SoundEvents.BIG_DRIPLEAF_TILT_DOWN, SoundSource.BLOCKS, 2f, 0.4f);
		} else {
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			// Top down, so the trunk goes last and the crown seems to come down onto it.
			for (int i = logs.length - 1; i >= 1; i--) {
				BlockState state = level.getBlockState(p.set(logs[i]));
				if (!isWood(state)) {
					continue;
				}
				for (ItemStack drop : Block.getDrops(state, level, p, level.getBlockEntity(p), player, usedAxe)) {
					give(level, p, drop, carrier);
				}
				level.destroyBlock(p, false, player, 512);
			}
			addCrown(level, crownOf(level, logs, isStem(firstLog) ? CORNERS : SIDES), base, null);
			thud(level, base);
		}
		// The axe wears by the work done, not by every twig that comes down. The first log already took its share.
		int wear = Math.round((effort(logs.length) - 1) * (data.has(Perk.CLEAN_CUT) ? 0.5f : 1f));
		if (wear > 0) {
			axe.hurtAndBreak(wear, player, EquipmentSlot.MAINHAND);
		}
		replant(level, logs, saplings);
		Skills.onTreeFelled(player, treeKind(firstLog), logs.length);
	}

	/** Someone from a village fells a tree. All of it goes to them, the leaves a little later, and a young tree stays in its place. */
	public static void fellFor(ServerLevel level, long[] logs, ItemStack axe, java.util.function.Consumer<ItemStack> worker) {
		BlockPos base = BlockPos.of(logs[0]);
		BlockState firstLog = level.getBlockState(base);
		Set<Block> saplings = saplings(level, logs, firstLog);
		Haul haul = new Haul(worker);
		haul.add(Block.getDrops(firstLog, level, base, level.getBlockEntity(base), null, axe));
		if (logs.length > AT_ONCE) {
			level.destroyBlock(base, false, null, 512);
			FALLS.add(new Fall(level, logs, axe.copy(), null, base, worker));
		} else {
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int i = logs.length - 1; i >= 0; i--) {
				BlockState state = level.getBlockState(p.set(logs[i]));
				if (isWood(state)) {
					if (i > 0) {
						haul.add(Block.getDrops(state, level, p, level.getBlockEntity(p), null, axe));
					}
					level.destroyBlock(p, false, null, 512);
				}
			}
			addCrown(level, crownOf(level, logs, isStem(firstLog) ? CORNERS : SIDES), base, worker);
			thud(level, base);
		}
		haul.deliver(level, base, null);
		replant(level, logs, saplings);
	}

	private static void thud(ServerLevel level, BlockPos base) {
		level.playSound(null, base.above(2), SoundEvents.BIG_DRIPLEAF_TILT_DOWN, SoundSource.BLOCKS, 1.5f, 0.5f);
		level.playSound(null, base, SoundEvents.GENERIC_BIG_FALL, SoundSource.BLOCKS, 1.5f, 0.6f);
	}

	/** "oak" for oak_log, "dark_oak" for dark_oak_wood, "crimson" for crimson_stem. */
	static String treeKind(BlockState log) {
		String path = BuiltInRegistries.BLOCK.getKey(log.getBlock()).getPath();
		for (String suffix : new String[]{"_log", "_wood", "_stem", "_hyphae"}) {
			if (path.endsWith(suffix)) {
				path = path.substring(0, path.length() - suffix.length());
				break;
			}
		}
		return path.startsWith("stripped_") ? path.substring("stripped_".length()) : path;
	}

	// --- Replanting ---

	/**
	 * Saplings to try, best first. Leaves tell more than wood: many trees share a wood, but each kind has its own leaves.
	 * Names are looked up in the mod the block is from, so other mods' trees grow back too.
	 */
	private static Set<Block> saplings(ServerLevel level, long[] logs, BlockState firstLog) {
		Object2IntOpenHashMap<Block> leaves = new Object2IntOpenHashMap<>();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		// A few hundred logs from the top tell enough about a giant.
		for (int i = logs.length - 1; i >= Math.max(0, logs.length - 400); i--) {
			for (Direction d : Direction.values()) {
				BlockState s = level.getBlockState(p.set(logs[i]).move(d));
				if (isGrownLeaf(s)) {
					leaves.addTo(s.getBlock(), 1);
				}
			}
		}
		Set<Block> found = new LinkedHashSet<>();
		leaves.object2IntEntrySet().stream().sorted((a, b) -> b.getIntValue() - a.getIntValue()).forEach(e -> {
			Identifier id = BuiltInRegistries.BLOCK.getKey(e.getKey());
			addSapling(found, id.getNamespace(), id.getPath().endsWith("_leaves") ? id.getPath().substring(0, id.getPath().length() - "_leaves".length()) : id.getPath());
		});
		addSapling(found, BuiltInRegistries.BLOCK.getKey(firstLog.getBlock()).getNamespace(), treeKind(firstLog));
		return found;
	}

	private static void addSapling(Set<Block> found, String namespace, String kind) {
		// Azaleas are their own saplings, mangroves have propagules and giant fungi grow from small ones.
		for (String path : new String[]{kind + "_sapling", kind + "_propagule", kind + "_fungus", kind}) {
			Block block = BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath(namespace, path)).orElse(null);
			if (block instanceof VegetationBlock) {
				found.add(block);
				return;
			}
		}
	}

	/** Dark oaks and pale oaks only grow from four saplings, so a tree with a wide enough stump gets four. */
	private static void replant(ServerLevel level, long[] logs, Set<Block> saplings) {
		BlockPos stump = BlockPos.of(logs[0]);
		for (Block sapling : saplings) {
			BlockState state = sapling.defaultBlockState();
			if (!level.getBlockState(stump).isAir() || !state.canSurvive(level, stump)) {
				continue;
			}
			if (sapling == Blocks.DARK_OAK_SAPLING || sapling == Blocks.PALE_OAK_SAPLING) {
				BlockPos corner = squareAround(level, stump, state);
				if (corner != null) {
					for (int i = 0; i < 4; i++) {
						level.setBlockAndUpdate(corner.offset(i & 1, 0, i >> 1), state);
					}
					return;
				}
				continue;
			}
			level.setBlockAndUpdate(stump, state);
			return;
		}
	}

	private static @Nullable BlockPos squareAround(ServerLevel level, BlockPos stump, BlockState sapling) {
		for (int i = 0; i < 4; i++) {
			BlockPos corner = stump.offset(-(i & 1), 0, -(i >> 1));
			boolean free = true;
			for (int j = 0; j < 4 && free; j++) {
				BlockPos p = corner.offset(j & 1, 0, j >> 1);
				free = level.getBlockState(p).isAir() && sapling.canSurvive(level, p);
			}
			if (free) {
				return corner;
			}
		}
		return null;
	}

	// --- Falling ---

	/**
	 * Leaves within 6 steps of these logs, the same reach that keeps leaves alive in vanilla.
	 *
	 * @param reach leaves hold on by their SIDES, but the caps of giant fungi also hang together at their CORNERS
	 */
	private static long[] crownOf(ServerLevel level, long[] logs, List<BlockPos> reach) {
		LongOpenHashSet seen = new LongOpenHashSet();
		LongArrayList leaves = new LongArrayList();
		BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		LongArrayList frontier = new LongArrayList(logs);
		for (int step = 0; step < 6 && !frontier.isEmpty() && leaves.size() < MAX_CROWN_LEAVES; step++) {
			LongArrayList next = new LongArrayList();
			for (int i = 0; i < frontier.size(); i++) {
				p.set(frontier.getLong(i));
				for (BlockPos offset : reach) {
					n.setWithOffset(p, offset);
					long key = n.asLong();
					if (seen.add(key) && level.isLoaded(n)) {
						BlockState s = level.getBlockState(n);
						if ((isGrownLeaf(s) || isCrown(s)) && leaves.size() < MAX_CROWN_LEAVES) {
							leaves.add(key);
							next.add(key);
						}
					}
				}
			}
			frontier = next;
		}
		return leaves.toLongArray();
	}

	private static void addCrown(ServerLevel level, long[] leaves, BlockPos stump, java.util.function.@Nullable Consumer<ItemStack> worker) {
		if (leaves.length > 0) {
			CROWNS.add(new Crown(level, leaves, level.getGameTime(), stump, new Haul(worker)));
		}
	}

	/** Server tick: big trees and crowns come down bit by bit. */
	public static void tick() {
		for (Iterator<Fall> it = FALLS.iterator(); it.hasNext(); ) {
			Fall fall = it.next();
			if (fall.drop(Math.max(LOGS_PER_TICK, fall.logs.length / FALL_TICKS))) {
				it.remove();
			}
		}
		tickCrowns();
	}

	/** Whether this leaf lost its tree. Leaves still held up by a neighbouring tree keep a lower distance and stay. */
	private static boolean isLoose(BlockState state) {
		if (isCrown(state)) {
			return true;
		}
		return isGrownLeaf(state) && state.getValueOrElse(LeavesBlock.DISTANCE, 0) >= LeavesBlock.DECAY_DISTANCE;
	}

	/** Drops the loose leaves once they have recomputed their distance to the nearest log, a few ticks after the logs went. */
	private static void tickCrowns() {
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
			boolean big = leaves.length > BIG_CROWN;
			int done = 0, broken = 0;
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
				if (!isLoose(s)) {
					budget--;
					continue;
				}
				budget -= 2;
				boolean gathered = big || crown.haul.worker != null;
				if (gathered) {
					crown.haul.add(Block.getDrops(s, crown.level, p, null, null, ItemStack.EMPTY));
				}
				if (big && broken++ >= SPLINTERS_PER_TICK) {
					crown.level.removeBlock(p, false);
				} else {
					crown.level.destroyBlock(p, !gathered, null, 512);
				}
			}
			if (done >= leaves.length || age > 400) {
				crown.haul.deliver(crown.level, crown.stump, null);
				it.remove();
			}
		}
	}

	/** The server is stopping: what is still falling comes down now, so that no tree is left hanging in the saved world. */
	public static void finish() {
		for (Fall fall : List.copyOf(FALLS)) {
			fall.drop(fall.logs.length);
		}
		FALLS.clear();
		for (Crown crown : CROWNS) {
			crown.haul.deliver(crown.level, crown.stump, null);
		}
		CROWNS.clear();
	}
}
