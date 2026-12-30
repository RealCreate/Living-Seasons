package net.livingseasons.bosses;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import java.util.Optional;

/**
 * A ring of standing stones far from the start, with one quarter for each season and an altar in the middle. It is built after the
 * trees, clears its own ground and slopes gently into the land around it. Can be found with /locate.
 */
public final class SeasonCircle extends Structure {
	public static final MapCodec<SeasonCircle> CODEC = simpleCodec(SeasonCircle::new);
	private static final StructureType<SeasonCircle> TYPE = () -> CODEC;
	private static final StructurePieceType PIECE = (StructurePieceType.ContextlessType) Piece::new;
	public static final Block ALTAR = altar();

	/** Nobody meets one close to the start. */
	private static final int FROM_START = 1900;
	/** The even ground, and how far the slope around it reaches. */
	private static final int FLAT = 27, SLOPE = 38, STONES = 21;
	private static final int HIGH = 34;

	private SeasonCircle(StructureSettings settings) {
		super(settings);
	}

	private static Block altar() {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id("season_altar"));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, new SeasonAltarBlock(BlockBehaviour.Properties.of().setId(key).strength(-1, 3600000).noLootTable().lightLevel(s -> 10).sound(BlockSoundSets.DEEPSLATE_TILES)));
		ResourceKey<Item> item = ResourceKey.create(Registries.ITEM, key.identifier());
		Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
		return block;
	}

	static void register() {
		Registry.register(BuiltInRegistries.STRUCTURE_TYPE, LivingSeasons.id("season_circle"), TYPE);
		Registry.register(BuiltInRegistries.STRUCTURE_PIECE, LivingSeasons.id("season_circle"), PIECE);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> output.accept(ALTAR));
	}

	@Override
	public StructureType<?> type() {
		return TYPE;
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
		if (Math.hypot(x, z) < FROM_START) {
			return Optional.empty();
		}
		int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, sum = 0, n = 0;
		for (int r = 0; r <= FLAT + 5; r += 8) {
			for (int i = 0; i < (r == 0 ? 1 : 8); i++) {
				double a = i * Mth.TWO_PI / 8;
				int y = context.chunkGenerator().getFirstFreeHeight(x + (int) (r * Math.cos(a)), z + (int) (r * Math.sin(a)), Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
				low = Math.min(low, y);
				high = Math.max(high, y);
				sum += y;
				n++;
				if (low <= context.chunkGenerator().getSeaLevel() || high - low > 11) {
					return Optional.empty();
				}
			}
		}
		BlockPos middle = new BlockPos(x, Math.round(sum / (float) n) - 1, z);
		long seed = context.random().nextLong();
		return Optional.of(new GenerationStub(middle, builder -> builder.addPiece(new Piece(middle, seed))));
	}

	public static final class Piece extends StructurePiece {
		/** The middle, at the height of the top blocks of the ground. */
		private final BlockPos middle;
		private final long seed;

		Piece(BlockPos middle, long seed) {
			super(PIECE, 0, new BoundingBox(middle.getX() - SLOPE, middle.getY() - 12, middle.getZ() - SLOPE, middle.getX() + SLOPE, middle.getY() + HIGH, middle.getZ() + SLOPE));
			this.middle = middle;
			this.seed = seed;
		}

		Piece(CompoundTag tag) {
			super(PIECE, tag);
			middle = new BlockPos(tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0));
			seed = tag.getLongOr("seed", 0);
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
			tag.putInt("x", middle.getX());
			tag.putInt("y", middle.getY());
			tag.putInt("z", middle.getZ());
			tag.putLong("seed", seed);
		}

		private double noise(int x, int y, int z) {
			long h = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ y * 0x165667B19E3779F9L;
			h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
			h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
			return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos reference) {
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int x = Math.max(box.minX(), boundingBox.minX()); x <= Math.min(box.maxX(), boundingBox.maxX()); x++) {
				for (int z = Math.max(box.minZ(), boundingBox.minZ()); z <= Math.min(box.maxZ(), boundingBox.maxZ()); z++) {
					column(level, p, x, z);
				}
			}
			for (int i = 0; i < 12; i++) {
				stone(level, box, i);
			}
			for (int i = 0; i < 4; i++) {
				quarter(level, box, i);
			}
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					put(level, box, middle.offset(x, 0, z), x == 0 && z == 0 ? Blocks.CHISELED_DEEPSLATE.defaultBlockState() : Blocks.DEEPSLATE_TILES.defaultBlockState());
				}
			}
			put(level, box, middle.above(), ALTAR.defaultBlockState());
		}

		private static void put(WorldGenLevel level, BoundingBox box, BlockPos pos, BlockState state) {
			if (box.isInside(pos)) {
				level.setBlock(pos, state, 2);
			}
		}

		/** Levels the ground of one column, takes away what grew there, and lays the paths. */
		private void column(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z) {
			int dx = x - middle.getX(), dz = z - middle.getZ();
			double far = Math.hypot(dx, dz);
			if (far > SLOPE) {
				return;
			}
			int land = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
			double k = Math.clamp((far - FLAT) / (SLOPE - FLAT), 0, 1);
			k = k * k * (3 - 2 * k);
			int to = (int) Math.round(middle.getY() + (land - middle.getY()) * k);
			if (far > FLAT + 3 && to == land) {
				return; // trees may stay at the edge
			}
			BlockState top = level.getBlockState(p.set(x, land, z));
			if (!top.isSolidRender() || top.is(net.minecraft.tags.BlockTags.LOGS)) {
				top = Blocks.GRASS_BLOCK.defaultBlockState();
			}
			BlockState under = level.getBlockState(p.set(x, land - 1, z));
			if (!under.isSolidRender()) {
				under = Blocks.DIRT.defaultBlockState();
			}
			for (int y = Math.min(land, to) - 1; y < to; y++) {
				p.set(x, y, z);
				if (y >= land || !level.getBlockState(p).isSolidRender()) {
					level.setBlock(p, under, 2);
				}
			}
			level.setBlock(p.set(x, to, z), ground(top, dx, dz, far), 2);
			for (int y = to + 1; y < middle.getY() + HIGH; y++) {
				if (!level.getBlockState(p.set(x, y, z)).isAir()) {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
				}
			}
		}

		/** Rings and spokes of old paving, with the land showing through, and a touch of each season in its quarter. */
		private BlockState ground(BlockState land, int dx, int dz, double far) {
			double n = noise(dx, 0, dz);
			boolean ring = far > 5 && far < 7.2 || far > STONES - 3.4 && far < STONES + 3.2;
			boolean spoke = (Math.abs(dx) <= 1 || Math.abs(dz) <= 1) && far < STONES + 5;
			if (far < 3.5) {
				return (n < 0.6 ? Blocks.DEEPSLATE_BRICKS : Blocks.CRACKED_DEEPSLATE_BRICKS).defaultBlockState();
			}
			if ((ring || spoke) && n < 0.8 - 0.4 * Math.max(0, far - STONES) / 5) {
				double m = noise(dx, 1, dz);
				return (m < 0.3 ? Blocks.MOSSY_STONE_BRICKS : m < 0.5 ? Blocks.CRACKED_STONE_BRICKS : m < 0.7 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE_BRICKS).defaultBlockState();
			}
			if (far < FLAT - 1 && n > 0.45 + 0.5 * far / FLAT) {
				return switch (quarterOf(dx, dz)) {
					case 0 -> Blocks.MOSS_BLOCK.defaultBlockState();
					case 1 -> (noise(dx, 2, dz) < 0.7 ? Blocks.SMOOTH_BASALT : Blocks.BLACKSTONE).defaultBlockState();
					case 2 -> (noise(dx, 2, dz) < 0.7 ? Blocks.PODZOL : Blocks.COARSE_DIRT).defaultBlockState();
					default -> (noise(dx, 2, dz) < 0.7 ? Blocks.SNOW_BLOCK : Blocks.PACKED_ICE).defaultBlockState();
				};
			}
			return land;
		}

		private static int quarterOf(int dx, int dz) {
			return dx >= 0 ? dz < 0 ? 0 : 1 : dz >= 0 ? 2 : 3;
		}

		/** One of the standing stones. Neighbors in a quarter carry a stone across. They are thick enough to hide behind. */
		private void stone(WorldGenLevel level, BoundingBox box, int i) {
			double a = (i + 0.5) * Mth.TWO_PI / 12;
			int high = 7 + (int) (noise(i, 5, 0) * 3);
			boolean across = i % 3 != 2 && noise(i / 3, 6, 0) < 0.75;
			boolean carries = across && i % 3 == 0 || i % 3 == 1 && noise(i / 3, 6, 0) < 0.75;
			if (carries) {
				high = 8;
			}
			int season = quarterOf((int) Math.signum(Math.cos(a) * 9), (int) Math.signum(Math.sin(a) * 9));
			double ux = Math.cos(a), uz = Math.sin(a);
			for (int x = -4; x <= 4; x++) {
				for (int z = -4; z <= 4; z++) {
					double wx = ux * STONES + x, wz = uz * STONES + z;
					int bx = Mth.floor(wx), bz = Mth.floor(wz);
					double out = (bx + 0.5) * ux + (bz + 0.5) * uz - STONES, side = -(bx + 0.5) * uz + (bz + 0.5) * ux;
					if (Math.abs(out) > 1.05 || Math.abs(side) > 1.9) {
						continue;
					}
					int top = high - (!carries && noise(bx, 7, bz) < 0.4 ? 1 : 0);
					for (int y = 1; y <= top; y++) {
						put(level, box, middle.offset(bx, y, bz), rock(bx, y, bz, season, y == 5 && Math.abs(side) < 0.6));
					}
				}
			}
			if (i % 3 == 0 && carries) {
				// The stone that lies across this one and the next.
				double b = a + Mth.TWO_PI / 12;
				double x0 = ux * STONES, z0 = uz * STONES, x1 = Math.cos(b) * STONES, z1 = Math.sin(b) * STONES;
				double length = Math.hypot(x1 - x0, z1 - z0), vx = (x1 - x0) / length, vz = (z1 - z0) / length;
				for (int bx = Mth.floor(Math.min(x0, x1)) - 3; bx <= Math.max(x0, x1) + 3; bx++) {
					for (int bz = Mth.floor(Math.min(z0, z1)) - 3; bz <= Math.max(z0, z1) + 3; bz++) {
						double along = (bx + 0.5 - x0) * vx + (bz + 0.5 - z0) * vz, off = -(bx + 0.5 - x0) * vz + (bz + 0.5 - z0) * vx;
						if (along > -2.2 && along < length + 2.2 && Math.abs(off) < 1.15) {
							put(level, box, middle.offset(bx, high + 1, bz), rock(bx, high + 1, bz, season, false));
							if (noise(bx, 8, bz) < 0.75) {
								put(level, box, middle.offset(bx, high + 2, bz), rock(bx, high + 2, bz, season, false));
							}
						}
					}
				}
			}
		}

		private BlockState rock(int x, int y, int z, int season, boolean sign) {
			double n = noise(x, y, z);
			if (sign) {
				return switch (season) {
					case 0 -> Blocks.OCHRE_FROGLIGHT.defaultBlockState();
					case 1 -> Blocks.MAGMA_BLOCK.defaultBlockState();
					case 2 -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
					default -> Blocks.SEA_LANTERN.defaultBlockState();
				};
			}
			Block block = switch (season) {
				case 0 -> n < 0.45 ? Blocks.MOSSY_COBBLESTONE : n < 0.6 ? Blocks.MOSS_BLOCK : n < 0.8 ? Blocks.STONE : Blocks.ANDESITE;
				case 1 -> n < 0.4 ? Blocks.BLACKSTONE : n < 0.65 ? Blocks.SMOOTH_BASALT : n < 0.9 ? Blocks.DEEPSLATE : Blocks.GILDED_BLACKSTONE;
				case 2 -> n < 0.4 ? Blocks.TUFF : n < 0.65 ? Blocks.COBBLED_DEEPSLATE : n < 0.85 ? Blocks.ANDESITE : Blocks.MOSSY_COBBLESTONE;
				default -> n < 0.4 ? Blocks.STONE : n < 0.65 ? Blocks.DIORITE : n < 0.88 ? Blocks.PACKED_ICE : Blocks.BLUE_ICE;
			};
			return block.defaultBlockState();
		}

		/** A campfire that keeps warm in the blizzard, and what grows in this quarter. */
		private void quarter(WorldGenLevel level, BoundingBox box, int i) {
			int sx = i == 0 || i == 1 ? 1 : -1, sz = i == 1 || i == 2 ? 1 : -1;
			BlockPos fire = middle.offset(9 * sx, 1, 9 * sz);
			put(level, box, fire.below(), Blocks.STONE_BRICKS.defaultBlockState());
			put(level, box, fire, Blocks.CAMPFIRE.defaultBlockState());
			for (int n = 0; n < 46; n++) {
				double a = noise(i, 20, n) * Mth.HALF_PI, r = 8 + noise(i, 21, n) * (FLAT - 8);
				int x = (int) (sx * Math.cos(a) * r), z = (int) (sz * Math.sin(a) * r);
				BlockPos at = middle.offset(x, 1, z);
				if (!box.isInside(at) || !level.getBlockState(at).isAir() || Math.abs(x) < 3 || Math.abs(z) < 3) {
					continue;
				}
				BlockState ground = level.getBlockState(at.below());
				double k = noise(i, 22, n);
				BlockState what = switch (i) {
					case 0 -> (k < 0.5 ? Blocks.PINK_PETALS : k < 0.8 ? Blocks.FERN : Blocks.PINK_TULIP).defaultBlockState();
					case 1 -> (k < 0.6 ? Blocks.SHORT_DRY_GRASS : Blocks.DEAD_BUSH).defaultBlockState();
					case 2 -> k < 0.7 ? Blocks.LEAF_LITTER.defaultBlockState() : Blocks.PUMPKIN.defaultBlockState();
					default -> Blocks.SNOW.defaultBlockState();
				};
				if (ground.isSolidRender() && what.canSurvive(level, at) && (r > STONES + 3 || !what.is(Blocks.PUMPKIN))) {
					level.setBlock(at, what, 2);
				}
			}
		}
	}
}
