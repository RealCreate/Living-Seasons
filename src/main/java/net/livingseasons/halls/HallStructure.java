package net.livingseasons.halls;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Danger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Puts the halls into the world. What they look like is in {@link HallPlan}, what happens in them in {@link Halls}. */
public final class HallStructure extends Structure {
	public static final MapCodec<HallStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		settingsCodec(i),
		StringRepresentable.fromEnum(House::values).fieldOf("house").forGetter(s -> s.house)).apply(i, HallStructure::new));
	private static final StructureType<HallStructure> TYPE = () -> CODEC;
	private static final StructurePieceType PIECE = (StructurePieceType.ContextlessType) Piece::new;
	/** Nobody finds one before danger I begins, and the last place of all much later. */
	private static final int FROM_START = 800, CLOSED_FROM = 3500;
	/** Even ground around the entrance, and how far the slope around it reaches. */
	private static final int FLAT = 11, SLOPE = 19;

	final House house;

	private HallStructure(StructureSettings settings, House house) {
		super(settings);
		this.house = house;
	}

	static void register() {
		Registry.register(BuiltInRegistries.STRUCTURE_TYPE, LivingSeasons.id("hall"), TYPE);
		Registry.register(BuiltInRegistries.STRUCTURE_PIECE, LivingSeasons.id("hall"), PIECE);
	}

	@Override
	public StructureType<?> type() {
		return TYPE;
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
		double far = Math.hypot(x, z);
		if (!HallConfig.INSTANCE.halls || far < (house == House.CLOSED ? CLOSED_FROM : FROM_START)) {
			return Optional.empty();
		}
		int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, sum = 0, n = 0;
		for (int r = 0; r <= FLAT; r += FLAT) {
			for (int i = 0; i < (r == 0 ? 1 : 8); i++) {
				double a = i * Mth.TWO_PI / 8;
				int y = context.chunkGenerator().getFirstFreeHeight(x + (int) (r * Math.cos(a)), z + (int) (r * Math.sin(a)), Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
				low = Math.min(low, y);
				high = Math.max(high, y);
				sum += y;
				n++;
				if (low <= context.chunkGenerator().getSeaLevel() || high - low > (house == House.FROST ? 16 : 11)) {
					return Optional.empty();
				}
			}
		}
		BlockPos middle = new BlockPos(x, Math.round(sum / (float) n) - 1, z);
		int size = (int) (Danger.levelAt(far / SeasonsConfig.INSTANCE.dangerDistance) * 0.6f);
		long seed = context.random().nextLong();
		// The last room of the deepest one has to stay above the bottom of the world.
		while (size > 0 && middle.getY() - HallPlan.DEEP - (house == House.CLOSED ? 1 : size >= 7 ? 2 : size >= 3 ? 1 : 0) * HallPlan.FLOOR - 2 * HallPlan.FLOOR - 4 < context.heightAccessor().getMinY()) {
			size -= 2;
		}
		int fits = Math.max(0, size);
		for (int i = 0; i < 4; i++) {
			long chosen = seed + i;
			if (covered(plan(house, fits, chosen), middle, context)) {
				return Optional.of(new GenerationStub(middle, builder -> builder.addPiece(new Piece(house, fits, chosen, middle))));
			}
		}
		return Optional.empty();
	}

	/** Whether all rooms lie under the ground: on the side of a mountain they could stick out of it. */
	private static boolean covered(HallPlan plan, BlockPos middle, GenerationContext context) {
		for (HallPlan.Room r : plan.rooms) {
			int ground = context.chunkGenerator().getFirstFreeHeight(middle.getX() + r.x(), middle.getZ() + r.z(), Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
			if (ground < middle.getY() + r.y() + r.high() + 4) {
				return false;
			}
		}
		return true;
	}

	/** The last few plans, shared by the threads that build the chunks of a hall. */
	private record Key(House house, int size, long seed) {
	}

	/** A plan, and what of it lies in which chunk. */
	record Drawn(HallPlan plan, Map<Long, List<BlockPos>> chunks) {
	}

	private static final Map<Key, HallPlan> PLANS = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Key, HallPlan> eldest) {
			return size() > 12;
		}
	};
	private static final Map<BlockPos, Drawn> DRAWN = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<BlockPos, Drawn> eldest) {
			return size() > 8;
		}
	};

	static HallPlan plan(House house, int size, long seed) {
		Key key = new Key(house, size, seed);
		synchronized (PLANS) {
			HallPlan known = PLANS.get(key);
			if (known != null) {
				return known;
			}
		}
		HallPlan drawn = new HallPlan(house, size, seed);
		synchronized (PLANS) {
			PLANS.put(key, drawn);
		}
		return drawn;
	}

	public static final class Piece extends StructurePiece {
		private final House house;
		private final int size;
		private final long seed;
		/** The middle of the entrance, at the height of the top block of the ground. */
		final BlockPos at;

		Piece(House house, int size, long seed, BlockPos at) {
			super(PIECE, 0, box(HallStructure.plan(house, size, seed).box(), at));
			this.house = house;
			this.size = size;
			this.seed = seed;
			this.at = at;
		}

		private static BoundingBox box(BoundingBox b, BlockPos at) {
			return new BoundingBox(at.getX() + Math.min(b.minX(), -SLOPE), at.getY() + b.minY(), at.getZ() + Math.min(b.minZ(), -SLOPE), at.getX() + Math.max(b.maxX(), SLOPE), at.getY() + b.maxY(), at.getZ() + Math.max(b.maxZ(), SLOPE));
		}

		Piece(CompoundTag tag) {
			super(PIECE, tag);
			String name = tag.getStringOr("house", "thorn");
			House found = House.THORN;
			for (House h : House.values()) {
				found = h.id.equals(name) ? h : found;
			}
			house = found;
			size = tag.getIntOr("size", 0);
			seed = tag.getLongOr("seed", 0);
			at = new BlockPos(tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0));
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
			tag.putString("house", house.id);
			tag.putInt("size", size);
			tag.putLong("seed", seed);
			tag.putInt("x", at.getX());
			tag.putInt("y", at.getY());
			tag.putInt("z", at.getZ());
		}

		HallPlan plan() {
			return HallStructure.plan(house, size, seed);
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos reference) {
			Drawn drawn;
			synchronized (DRAWN) {
				drawn = DRAWN.get(at);
			}
			if (drawn == null || drawn.plan != plan()) {
				HallPlan plan = plan();
				drawn = new Drawn(plan, plan.byChunk(at));
				synchronized (DRAWN) {
					DRAWN.put(at, drawn);
				}
			}
			HallPlan plan = drawn.plan;
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int x = Math.max(box.minX(), at.getX() - SLOPE); x <= Math.min(box.maxX(), at.getX() + SLOPE); x++) {
				for (int z = Math.max(box.minZ(), at.getZ() - SLOPE); z <= Math.min(box.maxZ(), at.getZ() + SLOPE); z++) {
					column(level, plan, p, x, z);
				}
			}
			for (BlockPos spot : drawn.chunks.getOrDefault(ChunkPos.pack(chunk.x(), chunk.z()), List.of())) {
				p.setWithOffset(spot, at);
				if (!box.isInside(p) || p.getY() <= level.getMinY() || p.getY() >= level.getMaxY()) {
					continue;
				}
				BlockState state = plan.blocks.get(spot);
				level.setBlock(p, state, Block.UPDATE_CLIENTS);
				Block block = state.getBlock();
				if (block instanceof CrossCollisionBlock || block instanceof WallBlock || block instanceof StairBlock || state.is(Blocks.LAVA)) {
					// Fences, walls and stairs look for their neighbours once all of them stand.
					Compat.finishShapeLater(level.getChunk(p), p.immutable());
				}
			}
			plan.grounded.forEach((spot, state) -> {
				int x = at.getX() + spot.getX(), z = at.getZ() + spot.getZ();
				BlockPos to = new BlockPos(x, ground(level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1, Math.hypot(spot.getX(), spot.getZ())) + spot.getY(), z);
				if (box.isInside(to) && level.getFluidState(to).isEmpty()) {
					level.setBlock(to, state, Block.UPDATE_CLIENTS);
				}
			});
		}

		/** How high the ground is once it is even around the entrance. */
		private int ground(int land, double far) {
			double k = Math.clamp((far - FLAT) / (SLOPE - FLAT), 0, 1);
			k = k * k * (3 - 2 * k);
			return (int) Math.round(at.getY() + (land - at.getY()) * k);
		}

		/** Makes the ground around the entrance even, and takes away the trees that stand in its way. */
		private void column(WorldGenLevel level, HallPlan plan, BlockPos.MutableBlockPos p, int x, int z) {
			int dx = x - at.getX(), dz = z - at.getZ();
			double far = Math.hypot(dx, dz);
			if (far > SLOPE) {
				return;
			}
			int land = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
			int to = ground(land, far);
			if (far > FLAT + 2 && to == land) {
				return;
			}
			BlockState top = level.getBlockState(p.set(x, land, z));
			if (!top.isSolidRender() || top.is(BlockTags.LOGS)) {
				top = house == House.FROST ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
			}
			BlockState under = level.getBlockState(p.set(x, land - 1, z));
			if (!under.isSolidRender() || under.is(BlockTags.LOGS)) {
				under = Blocks.DIRT.defaultBlockState();
			}
			for (int y = Math.min(land, to) - 1; y < to; y++) {
				p.set(x, y, z);
				if (y >= land || !level.getBlockState(p).isSolidRender()) {
					level.setBlock(p, under, Block.UPDATE_CLIENTS);
				}
			}
			level.setBlock(p.set(x, to, z), top, Block.UPDATE_CLIENTS);
			int high = far > FLAT + 2 ? Math.max(land, to) + 3 : Math.max(at.getY() + 26, land + 3);
			for (int y = to + 1; y <= high && y < level.getMaxY(); y++) {
				if (!level.getBlockState(p.set(x, y, z)).isAir()) {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
	}
}
