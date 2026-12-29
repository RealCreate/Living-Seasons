package net.livingseasons.worldgen.villages;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.livingseasons.LivingSeasons;
import net.livingseasons.people.Folk;
import net.livingseasons.people.People;
import net.livingseasons.worldgen.villages.Buildings.Design;
import net.livingseasons.worldgen.villages.Buildings.Kind;
import net.livingseasons.worldgen.villages.Homes.Trade;
import net.livingseasons.worldgen.villages.VillageLayout.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

/** The parts of our own villages as the world saves them: the middle, the paving in squares of a chunk, and the buildings. */
public final class VillagePieces {
	private static final StructurePieceType HEART = (StructurePieceType.ContextlessType) Heart::new, GROUND = (StructurePieceType.ContextlessType) Ground::new,
		HOUSE = (StructurePieceType.ContextlessType) House::new;
	/** How far down a foundation goes to find the ground. */
	private static final int DEEPEST = 16;

	private VillagePieces() {
	}

	static void register() {
		Registry.register(BuiltInRegistries.STRUCTURE_PIECE, LivingSeasons.id("village_heart"), HEART);
		Registry.register(BuiltInRegistries.STRUCTURE_PIECE, LivingSeasons.id("village_ground"), GROUND);
		Registry.register(BuiltInRegistries.STRUCTURE_PIECE, LivingSeasons.id("village_house"), HOUSE);
	}

	/** What a part of a village means for the land under it. */
	public interface OnLand {
		/** Hands out every column that has a floor of its own, with the height that the ground should have there. */
		void columns(Columns to);
	}

	public interface Columns {
		/** @param apron whether this column only lies around a building, so that anything else there comes first */
		void at(int x, int z, int ground, boolean apron);
	}

	private static void putPos(CompoundTag tag, String name, BlockPos pos) {
		tag.putIntArray(name, new int[] {pos.getX(), pos.getY(), pos.getZ()});
	}

	private static BlockPos getPos(CompoundTag tag, String name) {
		int[] at = tag.getIntArray(name).orElse(new int[3]);
		return new BlockPos(at[0], at[1], at[2]);
	}

	/** The first part of every village: its bell and golem, and what roads and runestones want to know about it. */
	public static final class Heart extends StructurePiece {
		/** Where the runestone stands. */
		public final BlockPos stone;
		/** Where streets end, as x, z and direction. */
		private final int[] ends;
		private final BlockPos bell, golem;
		private final String style;
		private final boolean abandoned;

		Heart(VillageLayout layout, String style, boolean abandoned) {
			super(HEART, 0, new BoundingBox(layout.stone).inflatedBy(1));
			stone = layout.stone;
			bell = layout.bell;
			golem = layout.golem;
			this.style = style;
			this.abandoned = abandoned;
			boundingBox = BoundingBox.encapsulating(new BoundingBox(stone), BoundingBox.encapsulating(new BoundingBox(bell.above(3)), new BoundingBox(golem)));
			ends = layout.ends.stream().flatMapToInt(end -> java.util.stream.IntStream.of(end.x(), end.z(), end.out().get2DDataValue())).toArray();
		}

		private Heart(CompoundTag tag) {
			super(HEART, tag);
			stone = getPos(tag, "stone");
			bell = getPos(tag, "bell");
			golem = getPos(tag, "golem");
			ends = tag.getIntArray("ends").orElse(new int[0]);
			style = tag.getStringOr("style", "plains");
			abandoned = tag.getBooleanOr("abandoned", false);
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
			putPos(tag, "stone", stone);
			putPos(tag, "bell", bell);
			putPos(tag, "golem", golem);
			tag.putIntArray("ends", ends);
			tag.putString("style", style);
			tag.putBoolean("abandoned", abandoned);
		}

		public String style() {
			return style;
		}

		/** Calls back with x, z and the direction that leads out, for each street that a road may go on from. */
		public void eachEnd(EndUser user) {
			for (int i = 0; i + 2 < ends.length; i += 3) {
				user.accept(ends[i], ends[i + 1], Direction.from2DDataValue(ends[i + 2]));
			}
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos reference) {
			HouseStyle look = VillageStyles.get(style);
			for (int side : new int[] {-1, 0, 1}) {
				put(level, box, bell.offset(side, 1, 0), side == 0 ? look.foot().at(0.5) : look.chimneyWall().defaultBlockState());
				if (side != 0) {
					put(level, box, bell.offset(side, 2, 0), look.fence().defaultBlockState());
				}
				put(level, box, bell.offset(side, 3, 0), HousePlan.slab(look.plankSlab(), false));
			}
			put(level, box, bell.above(2), Blocks.BELL.defaultBlockState().setValue(BellBlock.FACING, Direction.NORTH));
			if (box.isInside(golem)) {
				spawn(level, abandoned ? EntityTypes.ZOMBIE_VILLAGER : EntityTypes.IRON_GOLEM, golem.above());
			}
		}
	}

	public interface EndUser {
		void accept(int x, int z, Direction out);
	}

	/** Streets, paths and the square, inside one chunk. */
	public static final class Ground extends StructurePiece implements OnLand {
		private final String style;
		/** For each column its x and z in the chunk, whether it has half a step up on it, whether the bell stands there, and its height. */
		private final int[] cells;
		private final int chunkX, chunkZ;

		private Ground(BoundingBox box, String style, int chunkX, int chunkZ, int[] cells) {
			super(GROUND, 0, box);
			this.style = style;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.cells = cells;
		}

		private Ground(CompoundTag tag) {
			super(GROUND, tag);
			style = tag.getStringOr("style", "plains");
			chunkX = tag.getIntOr("x", 0);
			chunkZ = tag.getIntOr("z", 0);
			cells = tag.getIntArray("cells").orElse(new int[0]);
		}

		static List<Ground> of(VillageLayout layout, String style) {
			Long2ObjectLinkedOpenHashMap<IntArrayList> chunks = new Long2ObjectLinkedOpenHashMap<>();
			layout.paved.keySet().longStream().sorted().forEach(key -> {
				int x = BlockPos.getX(key), z = BlockPos.getZ(key), y = layout.paved.get(key);
				chunks.computeIfAbsent(ChunkPos.pack(x >> 4, z >> 4), k -> new IntArrayList()).add(y << 10 | (layout.carriesBell(x, z) ? 512 : 0) | (layout.climbs(x, z, y) ? 256 : 0) | (x & 15) << 4 | z & 15);
			});
			List<Ground> found = new ArrayList<>();
			chunks.forEach((key, list) -> {
				int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
				BoundingBox box = null;
				for (int cell : list) {
					BoundingBox one = new BoundingBox(new BlockPos(cx * 16 + (cell >> 4 & 15), cell >> 10, cz * 16 + (cell & 15)));
					box = box == null ? one : BoundingBox.encapsulating(box, one);
				}
				found.add(new Ground(box, style, cx, cz, list.toIntArray()));
			});
			return found;
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
			tag.putString("style", style);
			tag.putInt("x", chunkX);
			tag.putInt("z", chunkZ);
			tag.putIntArray("cells", cells);
		}

		@Override
		public void columns(Columns to) {
			for (int cell : cells) {
				to.at(chunkX * 16 + (cell >> 4 & 15), chunkZ * 16 + (cell & 15), cell >> 10, false);
			}
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos reference) {
			HouseStyle look = VillageStyles.get(style);
			HousePlan dice = new HousePlan(level.getSeed());
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			for (int cell : cells) {
				int x = chunkX * 16 + (cell >> 4 & 15), z = chunkZ * 16 + (cell & 15), y = cell >> 10;
				if (!box.isInside(pos.set(x, y, z))) {
					continue;
				}
				for (int up = 1; up <= 4 && (cell & 512) == 0; up++) {
					if (!level.getBlockState(pos.set(x, y + up, z)).isAir()) {
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
					}
				}
				if ((cell & 256) != 0) {
					level.setBlock(pos.set(x, y + 1, z), HousePlan.slab(look.lintelSlab(), false), Block.UPDATE_CLIENTS);
				}
				level.setBlock(pos.set(x, y, z), look.paving().at(dice.patch(x, 0, z, 4)), Block.UPDATE_CLIENTS);
				fill(level, x, y, z, Blocks.DIRT.defaultBlockState());
			}
		}
	}

	/** Everything that was drawn: houses, halls, fields, docks and lamps. */
	public static final class House extends StructurePiece implements OnLand {
		private final Part part;
		private final boolean abandoned;

		House(Part part, boolean abandoned) {
			super(HOUSE, 0, box(part));
			this.part = part;
			this.abandoned = abandoned;
			setOrientation(null);
		}

		private House(CompoundTag tag) {
			super(HOUSE, tag);
			Design design = new Design(Kind.valueOf(tag.getStringOr("kind", "SMALL")), Trade.valueOf(tag.getStringOr("trade", "NONE")), tag.getStringOr("style", "plains"), tag.getLongOr("seed", 0));
			part = new Part(design, getPos(tag, "origin"), Rotation.values()[tag.getIntOr("rotation", 0)], tag.getBooleanOr("mirrored", false));
			abandoned = tag.getBooleanOr("abandoned", false);
		}

		private static BoundingBox box(Part part) {
			int[] b = Buildings.get(part.design()).bounds();
			return BoundingBox.fromCorners(part.origin().offset(HousePlan.turn(new BlockPos(b[0], b[1], b[2]), part.rotation(), part.mirrored())),
				part.origin().offset(HousePlan.turn(new BlockPos(b[3], b[4], b[5]), part.rotation(), part.mirrored())));
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
			tag.putString("kind", part.design().kind().name());
			tag.putString("trade", part.design().trade().name());
			tag.putString("style", part.design().style());
			tag.putLong("seed", part.design().seed());
			putPos(tag, "origin", part.origin());
			tag.putInt("rotation", part.rotation().ordinal());
			tag.putBoolean("mirrored", part.mirrored());
			tag.putBoolean("abandoned", abandoned);
		}

		/** For tests. */
		String kind() {
			return part.design().kind().name();
		}

		/** For tests: every block as it was drawn. */
		void expected(java.util.function.BiConsumer<BlockPos, BlockState> to) {
			Buildings.get(part.design()).each(part.origin(), part.rotation(), part.mirrored(), to);
		}

		private BlockPos turned(BlockPos pos) {
			return part.origin().offset(HousePlan.turn(pos, part.rotation(), part.mirrored()));
		}

		@Override
		public void columns(Columns to) {
			Kind kind = part.design().kind();
			if (kind == Kind.LAMP || kind == Kind.DOCK) {
				return;
			}
			int ground = part.origin().getY() - VillageLayout.raised(kind);
			HousePlan plan = Buildings.get(part.design());
			for (BlockPos foot : plan.feet) {
				BlockPos at = turned(foot);
				to.at(at.getX(), at.getZ(), ground, false);
				if (kind != Kind.WELL && kind != Kind.STALL) {
					for (Direction side : Direction.Plane.HORIZONTAL) {
						if (!plan.feet.contains(foot.relative(side))) {
							BlockPos next = turned(foot.relative(side));
							to.at(next.getX(), next.getZ(), ground, true);
						}
					}
				}
			}
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos reference) {
			HousePlan plan = Buildings.get(part.design());
			HouseStyle look = VillageStyles.get(part.design().style());
			plan.each(part.origin(), part.rotation(), part.mirrored(), (pos, state) -> {
				if (box.isInside(pos)) {
					put(level, box, pos, abandoned ? worn(plan, pos, state) : state);
				}
			});
			for (BlockPos foot : plan.feet) {
				BlockPos at = turned(foot);
				if (box.isInside(at)) {
					// Under what was drawn below the floor, such as the water of a well.
					int drawn = 0;
					while (!plan.open(foot.getX(), foot.getY() - drawn - 1, foot.getZ())) {
						drawn++;
					}
					fill(level, at.getX(), at.getY() - drawn, at.getZ(), VillageLayout.raised(part.design().kind()) == 1 ? look.foot().at(plan.patch(foot.getX(), -1, foot.getZ(), 1)) : Blocks.DIRT.defaultBlockState());
				}
			}
			plan.piles.forEach((pile, state) -> {
				BlockPos at = turned(pile);
				if (box.isInside(at)) {
					BlockPos.MutableBlockPos pos = at.mutable();
					for (int i = 1; i <= DEEPEST; i++) {
						pos.move(Direction.DOWN);
						if (level.getBlockState(pos).isSolidRender()) {
							break;
						}
						level.setBlock(pos, state, Block.UPDATE_CLIENTS);
					}
				}
			});
			plan.loot.forEach((chest, table) -> {
				BlockPos at = turned(chest);
				if (box.isInside(at) && level.getBlockEntity(at) instanceof RandomizableContainer container) {
					container.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id(table.equals("pot") ? "pots/village" : "chests/village/" + table)), part.design().seed() + chest.asLong());
				}
			});
			plan.dwellers.forEach((place, kind) -> {
				BlockPos at = turned(place);
				if (box.isInside(at)) {
					boolean villager = kind == EntityTypes.VILLAGER;
					if (villager && !abandoned) {
						int all = 1 + plan.more.getOrDefault(place, 0), children = plan.children.getOrDefault(place, 0);
						List<Villager> household = new ArrayList<>();
						for (int i = 0; i < all; i++) {
							if (EntityTypes.VILLAGER.create(level.getLevel(), EntitySpawnReason.STRUCTURE) instanceof Villager one) {
								household.add(one);
							}
						}
						People.settle(household, children, folk(part.design().style()), level.getRandom());
						household.forEach(one -> add(level, one, at));
						return;
					}
					for (int i = 0; i <= plan.more.getOrDefault(place, 0); i++) {
						if (!abandoned) {
							spawn(level, kind, at);
						} else if (villager && i == 0) {
							spawn(level, EntityTypes.ZOMBIE_VILLAGER, at);
						}
					}
				}
			});
		}

		/** Nobody has lived here for years. */
		private static BlockState worn(HousePlan plan, BlockPos pos, BlockState state) {
			Block block = state.getBlock();
			boolean cobweb = state.isAir() && plan.roll(pos.getX(), pos.getY(), pos.getZ(), 70) < 0.02;
			boolean gone = block instanceof DoorBlock || block instanceof LanternBlock
				|| plan.roll(pos.getX(), pos.getY(), pos.getZ(), 71) < (block instanceof StairBlock ? 0.14 : state.isSolidRender() ? 0.02 : 0.1);
			return cobweb ? Blocks.COBWEB.defaultBlockState() : gone && !state.is(net.minecraft.tags.BlockTags.BEDS) ? Blocks.AIR.defaultBlockState() : state;
		}
	}

	// ---------------------------------------------------------------- keeping ore out

	/** The houses around the chunk that is getting its ores on this thread. */
	private static final ThreadLocal<List<BoundingBox>> NO_ORE = new ThreadLocal<>();

	/**
	 * Ores and patches of dirt or gravel come after the buildings and would grow into every wall and foundation of plain stone. They also reach
	 * into the chunks next to their own, so those count as well.
	 */
	public static void keepOreOut(WorldGenLevel level, ChunkPos at) {
		List<BoundingBox> boxes = new ArrayList<>();
		Set<StructureStart> seen = new HashSet<>();
		BoundingBox near = new BoundingBox(at.getMinBlockX() - 16, level.getMinY(), at.getMinBlockZ() - 16, at.getMaxBlockX() + 16, level.getMaxY(), at.getMaxBlockZ() + 16);
		ChunkPos.rangeClosed(at, 1).forEach(chunk -> level.getChunk(chunk.x(), chunk.z()).getAllReferences().forEach((structure, starts) -> {
			if (!(structure instanceof VillageStructure)) {
				return;
			}
			for (long key : starts) {
				int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
				// Further away than this can't be read while a chunk is decorated.
				if (Math.max(Math.abs(x - at.x()), Math.abs(z - at.z())) > 8) {
					continue;
				}
				StructureStart start = level.getChunk(x, z, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(structure);
				if (start == null || !seen.add(start)) {
					continue;
				}
				for (StructurePiece piece : start.getPieces()) {
					BoundingBox box = piece.getBoundingBox();
					if (piece instanceof House && box.intersects(near)) {
						boxes.add(new BoundingBox(box.minX(), box.minY() - DEEPEST, box.minZ(), box.maxX(), box.maxY(), box.maxZ()));
					}
				}
			}
		}));
		if (boxes.isEmpty()) {
			NO_ORE.remove();
		} else {
			NO_ORE.set(boxes);
		}
	}

	public static void letOreIn() {
		NO_ORE.remove();
	}

	public static boolean keepsOreOut(BlockPos pos) {
		List<BoundingBox> boxes = NO_ORE.get();
		if (boxes != null) {
			for (BoundingBox box : boxes) {
				if (box.isInside(pos)) {
					return true;
				}
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- placing

	private static void put(WorldGenLevel level, BoundingBox box, BlockPos pos, BlockState state) {
		if (!box.isInside(pos)) {
			return;
		}
		FluidState there = level.getFluidState(pos);
		if (state.isAir() && level.getBlockState(pos).isAir()) {
			return;
		}
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
			state = state.setValue(BlockStateProperties.WATERLOGGED, there.is(Fluids.WATER) && there.isSource());
		}
		level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		Block block = state.getBlock();
		if (block instanceof CrossCollisionBlock || block instanceof WallBlock || block instanceof StairBlock) {
			level.getChunk(pos).markPosForPostProcessing(pos);
		}
		if (!state.getFluidState().isEmpty()) {
			level.scheduleTick(pos, state.getFluidState().getType(), 0);
		}
	}

	/** A foundation from just under a floor down to the ground. */
	private static void fill(WorldGenLevel level, int x, int floor, int z, BlockState state) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = floor - 1; y >= floor - DEEPEST && !level.getBlockState(pos.set(x, y, z)).isSolidRender(); y--) {
			level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		}
	}

	/** What people are called in a style of houses. */
	static Folk folk(String style) {
		return switch (VillageStyles.get(style).form()) {
			case TURF, ICE, LOG, CHALET -> Folk.NORTH;
			case STONE, TIMBER -> Folk.MIDDLE;
			case PLASTER, PUEBLO -> Folk.SOUTH;
			case COURTYARD -> Folk.DESERT;
			case ROUND, STILT -> Folk.GRASSLAND;
			case JAPAN -> Folk.JAPAN;
			case CHINA -> Folk.CHINA;
		};
	}

	/** How many homes a village of ours has, or -1 for one of the game or of another mod. */
	public static int homes(StructureStart start) {
		if (!(start.getStructure() instanceof VillageStructure)) {
			return -1;
		}
		int n = 0;
		for (StructurePiece piece : start.getPieces()) {
			n += piece instanceof House h && (h.part.design().kind() == Kind.SMALL || h.part.design().kind() == Kind.HOME || h.part.design().kind() == Kind.LARGE) ? 1 : 0;
		}
		return n;
	}

	/** What a village of ours was built with from the start, apart from homes. */
	public static Set<Blueprint.Model> models(StructureStart start) {
		Set<Blueprint.Model> out = java.util.EnumSet.noneOf(Blueprint.Model.class);
		for (StructurePiece piece : start.getPieces()) {
			Blueprint.Model model = piece instanceof House h ? Blueprint.Model.of(h.part.design().kind()) : null;
			if (model != null && !model.isHome()) {
				out.add(model);
			}
		}
		return out;
	}

	private static void spawn(WorldGenLevel level, EntityType<?> kind, BlockPos at) {
		Entity entity = kind.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
		if (entity != null) {
			add(level, entity, at);
		}
	}

	private static void add(WorldGenLevel level, Entity entity, BlockPos at) {
		entity.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
		if (entity instanceof Mob mob) {
			mob.setPersistenceRequired();
			mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.STRUCTURE, null);
		}
		level.addFreshEntityWithPassengers(entity);
	}
}
