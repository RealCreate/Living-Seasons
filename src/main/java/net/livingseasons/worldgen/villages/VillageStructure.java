package net.livingseasons.worldgen.villages;

import com.mojang.serialization.MapCodec;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.worldgen.TerrainDensity;
import net.livingseasons.worldgen.WorldSettings;
import net.livingseasons.worldgen.villages.HouseStyle.Form;
import net.livingseasons.worldgen.villages.VillageLayout.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/**
 * Our own villages, which take the place of Minecraft's in worlds made with {@link WorldSettings#villages}. There is one structure for
 * every biome: the land where it starts decides what it is built from.
 */
public final class VillageStructure extends Structure {
	public static final MapCodec<VillageStructure> CODEC = simpleCodec(VillageStructure::new);
	private static final StructureType<VillageStructure> TYPE = () -> CODEC;
	private static final String OURS = LivingSeasons.id("villages").toString(), GAMES = "minecraft:villages";
	/** So many of the 16 places around the square must be good to build on. Otherwise only a well and two huts would stand there. */
	private static final int ROOM = 8;
	/** For tests: every village gets this size, a number of VillageLayout.Size. */
	static volatile VillageLayout.@Nullable Size onlySize;

	/** For tests: all villages have this size, or any if it is null. */
	public static void only(@Nullable String size) {
		onlySize = size == null ? null : VillageLayout.Size.valueOf(size.toUpperCase(java.util.Locale.ROOT));
	}

	private VillageStructure(StructureSettings settings) {
		super(settings);
	}

	public static void register() {
		Registry.register(BuiltInRegistries.STRUCTURE_TYPE, LivingSeasons.id("village"), TYPE);
		VillagePieces.register();
	}

	/** Leaves out the villages that the world does not have, ours or the game's. Both sets lie on the same spots. */
	public static List<Holder<StructureSet>> setsOf(List<Holder<StructureSet>> sets) {
		String other = WorldSettings.active().villages != WorldSettings.VILLAGES_GAME && sets.stream().anyMatch(set -> isSet(set, OURS)) ? GAMES : OURS;
		return sets.stream().filter(set -> !isSet(set, other)).toList();
	}

	private static boolean isSet(Holder<StructureSet> set, String name) {
		return set.unwrapKey().filter(key -> key.identifier().toString().equals(name)).isPresent();
	}

	@Override
	public StructureType<?> type() {
		return TYPE;
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		if (WorldSettings.active().villages == WorldSettings.VILLAGES_GAME) {
			return Optional.empty();
		}
		int sea = context.chunkGenerator().getSeaLevel();
		IntBinaryOperator height = land(context, sea);
		long seed = context.random().nextLong();
		// The gentlest place near the middle of the chunk.
		int mx = context.chunkPos().getMiddleBlockX(), mz = context.chunkPos().getMiddleBlockZ();
		int[][] h = new int[5][5];
		for (int i = 0; i < 5; i++) {
			for (int j = 0; j < 5; j++) {
				h[i][j] = height.applyAsInt(mx + (i - 2) * 10, mz + (j - 2) * 10);
			}
		}
		int bestX = 0, bestZ = 0, best = Integer.MAX_VALUE, ground = 0;
		for (int i = 1; i <= 3; i++) {
			for (int j = 1; j <= 3; j++) {
				int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
				for (int[] d : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					low = Math.min(low, h[i + d[0]][j + d[1]]);
					high = Math.max(high, h[i + d[0]][j + d[1]]);
				}
				int rough = (high - low) * 4 + Math.max(0, sea - low) * 6 + Math.abs(i - 2) + Math.abs(j - 2);
				if (rough < best) {
					best = rough;
					bestX = mx + (i - 2) * 10;
					bestZ = mz + (j - 2) * 10;
					ground = h[i][j];
				}
			}
		}
		if (best > 15 * 4 || ground < sea - 4) {
			return Optional.empty();
		}
		int x = bestX, z = bestZ;
		boolean everySize = WorldSettings.active().villages >= WorldSettings.VILLAGES_ALL_SIZES;
		BlockPos centre = new BlockPos(x, Math.max(sea, ground) + 1, z);
		String style = VillageStyles.nameFor(context.noiseBiomeResolver().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(centre.getY()), QuartPos.fromBlock(z)));
		boolean stilts = VillageStyles.get(style).form() == Form.STILT;
		if (room(height, x, z, ground, stilts ? sea - 5 : sea - 2) < ROOM) {
			return Optional.empty();
		}
		if (ground < sea - 1 && !stilts) {
			return Optional.empty();
		}
		return Optional.of(new GenerationStub(centre, builder -> build(builder, new VillageLayout(style, seed, x, z, sea, height, onlySize, everySize), style, seed)));
	}

	/** Of 16 places around the square, on how many one could build a house and get there. */
	static int room(IntBinaryOperator height, int x, int z, int ground, int low) {
		int fine = 0;
		for (int i = 0; i < 8; i++) {
			double angle = i * Math.PI / 4;
			int before = ground;
			for (int ring = 1; ring <= 2; ring++) {
				int land = height.applyAsInt(x + (int) (Math.cos(angle) * 20 * ring), z + (int) (Math.sin(angle) * 20 * ring));
				if (land < low || Math.abs(land - before) > 9) {
					break;
				}
				fine++;
				before = land;
			}
		}
		return fine;
	}

	/** The height of the untouched land. The first search comes from the sky, the others from above the highest one so far: from further down, one could end up in a cave. */
	private static IntBinaryOperator land(GenerationContext context, int sea) {
		TerrainDensity density = Compat.terrainDensity(context.chunkGenerator(), context.randomState());
		if (density == null) {
			return (x, z) -> context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
		}
		int bottom = context.heightAccessor().getMinY(), top = context.heightAccessor().getMaxY();
		int[] highest = {top};
		boolean[] first = {true};
		return (x, z) -> {
			int ground = density.ground(x, z, highest[0], bottom, top);
			highest[0] = first[0] ? Math.max(sea + TerrainDensity.SEARCH, ground) : Math.max(highest[0], ground);
			first[0] = false;
			return ground;
		};
	}

	private static void build(StructurePiecesBuilder builder, VillageLayout layout, String style, long seed) {
		// Rarely, something happened here.
		boolean abandoned = Math.floorMod(seed ^ seed >>> 32, 100) < 3;
		builder.addPiece(new VillagePieces.Heart(layout, style, abandoned));
		VillagePieces.Ground.of(layout, style).forEach(builder::addPiece);
		for (Part part : layout.parts) {
			builder.addPiece(new VillagePieces.House(part, abandoned));
		}
	}
}
