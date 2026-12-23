package net.livingseasons.worldgen.trees;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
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

/**
 * One giant tree. These are up to 100 blocks wide, more than a feature may write, so they generate like vanilla's
 * structures: each chunk grows the same tree from its seed and places the part inside it. Can be found with /locate.
 */
public final class GiantTreeStructure extends Structure {
	public static final MapCodec<GiantTreeStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			settingsCodec(i),
			TreePlacer.Choice.CODEC.listOf(1, 64).fieldOf("trees").forGetter(s -> s.trees),
			Codec.floatRange(0, 1).fieldOf("chance").forGetter(s -> s.chance)).apply(i, GiantTreeStructure::new));
	private static final StructureType<GiantTreeStructure> TYPE = () -> CODEC;
	private static final StructurePieceType PIECE = (StructurePieceType.ContextlessType) Piece::new;

	private final List<TreePlacer.Choice> trees;
	private final float chance;

	private GiantTreeStructure(StructureSettings settings, List<TreePlacer.Choice> trees, float chance) {
		super(settings);
		this.trees = trees;
		this.chance = chance;
	}

	public static void register() {
		Registry.register(BuiltInRegistries.STRUCTURE_TYPE, LivingSeasons.id("giant_tree"), TYPE);
		Registry.register(BuiltInRegistries.STRUCTURE_PIECE, LivingSeasons.id("giant_tree"), PIECE);
	}

	@Override
	public StructureType<?> type() {
		return TYPE;
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		RandomSource random = context.random();
		if (random.nextFloat() >= chance * WorldSettings.active().giantTrees) {
			return Optional.empty();
		}
		int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
		int y = ground(context, x, z);
		// Not in water and not on a cliff.
		if (y <= context.chunkGenerator().getSeaLevel()) {
			return Optional.empty();
		}
		int low = y;
		for (int[] d : new int[][]{{7, 0}, {-7, 0}, {0, 7}, {0, -7}}) {
			int g = ground(context, x + d[0], z + d[1]);
			if (Math.abs(g - y) > 6) {
				return Optional.empty();
			}
			low = Math.min(low, g);
		}
		TreeSpecies species = new TreePlacer.Config(trees, 0, 0, false, 0, List.of()).pick(random);
		long seed = random.nextLong();
		// Sizes are kept a little under the player's setting so the widest crowns stay inside the 8 chunks a structure may span.
		double size = Math.min(1.25, WorldSettings.active().treeSize);
		BlockPos foot = new BlockPos(x, (y + low + 1) / 2, z);
		GrownTree tree = Models.get(species, seed, size);
		if (foot.getY() + tree.maxY >= context.heightAccessor().getMaxY()) {
			return Optional.empty();
		}
		return Optional.of(new GenerationStub(foot, builder -> builder.addPiece(new Piece(species, seed, size, foot, tree))));
	}

	private static int ground(GenerationContext context, int x, int z) {
		return context.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
	}

	/** The last few giants, shared by the threads that generate the chunks around them. */
	private static final class Models {
		private record Key(TreeSpecies species, long seed, double size) {
		}

		private static final Map<Key, GrownTree> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<Key, GrownTree> eldest) {
				return size() > 24;
			}
		};

		static GrownTree get(TreeSpecies species, long seed, double size) {
			Key key = new Key(species, seed, size);
			synchronized (CACHE) {
				GrownTree tree = CACHE.get(key);
				if (tree != null) {
					return tree;
				}
			}
			GrownTree tree = TreeGrower.grow(species, seed, size);
			synchronized (CACHE) {
				CACHE.put(key, tree);
			}
			return tree;
		}
	}

	public static final class Piece extends StructurePiece {
		private final TreeSpecies species;
		private final long seed;
		private final double size;
		private final BlockPos foot;

		Piece(TreeSpecies species, long seed, double size, BlockPos foot, GrownTree tree) {
			super(PIECE, 0, new BoundingBox(foot.getX() + tree.minX, foot.getY() + tree.minY - 12, foot.getZ() + tree.minZ,
					foot.getX() + tree.maxX, foot.getY() + tree.maxY, foot.getZ() + tree.maxZ));
			this.species = species;
			this.seed = seed;
			this.size = size;
			this.foot = foot;
		}

		Piece(CompoundTag tag) {
			super(PIECE, tag);
			species = TreeSpecies.get(tag.getStringOr("tree", "world_oak"));
			seed = tag.getLongOr("seed", 0);
			size = tag.getDoubleOr("size", 1);
			foot = new BlockPos(tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0));
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
			tag.putString("tree", species.name);
			tag.putLong("seed", seed);
			tag.putDouble("size", size);
			tag.putInt("x", foot.getX());
			tag.putInt("y", foot.getY());
			tag.putInt("z", foot.getZ());
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
				BoundingBox box, ChunkPos chunk, BlockPos reference) {
			GrownTree tree = Models.get(species, seed, size);
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int i = 0; i < tree.positions.length; i++) {
				long k = tree.positions[i];
				int dy = GrownTree.y(k);
				p.set(foot.getX() + GrownTree.x(k), foot.getY() + dy, foot.getZ() + GrownTree.z(k));
				if (box.isInside(p)) {
					TreePlacer.block(level, p, species, tree.kinds[i], dy);
				}
			}
			FallenPetals.scatter(level, foot, tree, species, seed, box);
		}
	}
}
