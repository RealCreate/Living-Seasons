package net.livingseasons.worldgen.end;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.compat.EndLandFunction;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Dragons;
import net.livingseasons.end.EndCreatures;
import net.livingseasons.end.Endling;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.RunestoneBlock;
import net.livingseasons.runes.Runestones;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Everything that stands on the islands of the End: its villages, and what is left of those who were there before. */
public final class EndPlaces extends Structure {
	public enum Place implements StringRepresentable {
		END_VILLAGE, STAR_OBSERVATORY, DRAGON_BONES, CRYSTAL_SANCTUM, DRAGON_NEST, SKY_RUINS, WAYSIDE_SHRINE;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public static final MapCodec<EndPlaces> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			settingsCodec(i),
			StringRepresentable.fromEnum(Place::values).fieldOf("place").forGetter(s -> s.place)).apply(i, EndPlaces::new));
	private static final StructureType<EndPlaces> TYPE = () -> CODEC;
	private static final StructurePieceType PIECE = (StructurePieceType.ContextlessType) Piece::new;
	/** Around every building no tree grows for this many blocks. */
	private static final int CLEAR = 6;
	/** How deep a building may reach down to find the ground. */
	private static final int FOOTING = 14;

	/** Every kind nests somewhere: each has a clue to the elder dragon. */
	private static final DragonKind[] NESTING = DragonKind.values();

	private final Place place;

	private EndPlaces(StructureSettings settings, Place place) {
		super(settings);
		this.place = place;
	}

	public static void register() {
		Registry.register(BuiltInRegistries.STRUCTURE_TYPE, LivingSeasons.id("end_place"), TYPE);
		Registry.register(BuiltInRegistries.STRUCTURE_PIECE, LivingSeasons.id("end_place"), PIECE);
	}

	@Override
	public StructureType<?> type() {
		return TYPE;
	}

	// ---------------------------------------------------------------- where they stand

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		EndLand land = EndLandFunction.land(context.randomState());
		int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
		if (Math.hypot(x, z) < EndLand.START + 60) {
			return Optional.empty();
		}
		RandomSource random = context.random();
		Site site = new Site(context);
		return switch (place) {
			case END_VILLAGE -> land.column(x, z).inland < 0.35 ? Optional.empty() : village(site, x, z, random);
			case DRAGON_NEST -> nest(site, land, x, z, random);
			case SKY_RUINS -> skyRuins(site, x, z, random);
			case STAR_OBSERVATORY -> level(site, "observatory", x, z, 8, 7, 0, random);
			case DRAGON_BONES -> level(site, "bones", x, z, 14, 11, -1, random);
			case CRYSTAL_SANCTUM -> level(site, "sanctum", x, z, 17, 30, 1, random);
			case WAYSIDE_SHRINE -> level(site, "shrine", x, z, 4, 4, 0, random);
		};
	}

	/** Asks for the height of the ground. */
	private record Site(GenerationContext context) {
		/** The first free block above the ground, or -1000 over the void. */
		int ground(int x, int z) {
			int y = context.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
			return y < context.heightAccessor().getMinY() + 16 ? -1000 : y;
		}

		/** The height for a building of this size, or -1000 if the land is too steep or missing. */
		int level(int x, int z, int reach, int slope) {
			int[] h = new int[9];
			for (int i = 0; i < 9; i++) {
				h[i] = ground(x + (i % 3 - 1) * reach, z + (i / 3 - 1) * reach);
				if (h[i] == -1000) {
					return -1000;
				}
			}
			Arrays.sort(h);
			return h[8] - h[0] > slope ? -1000 : h[5];
		}
	}

	private static Optional<GenerationStub> level(Site site, String kind, int x, int z, int reach, int slope, int up, RandomSource random) {
		for (int tries = 0; tries < 5; tries++) {
			int px = x + (tries == 0 ? 0 : random.nextInt(33) - 16), pz = z + (tries == 0 ? 0 : random.nextInt(33) - 16), y = site.level(px, pz, reach, slope);
			if (y != -1000) {
				return one(kind, new BlockPos(px, y + up, pz), Rotation.getRandom(random), random.nextLong());
			}
		}
		return Optional.empty();
	}

	private static Optional<GenerationStub> one(String kind, BlockPos at, Rotation turn, long seed) {
		return Optional.of(new GenerationStub(at, builder -> builder.addPiece(new Piece(kind, seed, at, turn))));
	}

	private static Optional<GenerationStub> nest(Site site, EndLand land, int x, int z, RandomSource random) {
		int gx = Math.floorDiv(x, EndLand.NEEDLE), gz = Math.floorDiv(z, EndLand.NEEDLE);
		EndLand.Needle best = null;
		for (int i = -1; i <= 1; i++) {
			for (int j = -1; j <= 1; j++) {
				EndLand.Needle needle = land.needle(gx + i, gz + j);
				if (needle != null && land.region((int) needle.x(), (int) needle.z()) == EndLand.Region.DRAGON_SPIRES && (best == null || needle.height() > best.height())) {
					best = needle;
				}
			}
		}
		if (best == null || best.height() < 50) {
			return Optional.empty();
		}
		int px = (int) best.x(), pz = (int) best.z(), y = site.ground(px, pz);
		return y == -1000 ? Optional.empty() : one("nest", new BlockPos(px, y + 1, pz), Rotation.getRandom(random), random.nextLong());
	}

	private static Optional<GenerationStub> skyRuins(Site site, int x, int z, RandomSource random) {
		Rotation turn = Rotation.getRandom(random);
		int highest = 0;
		for (int step = -30; step <= 45; step += 15) {
			BlockPos p = new BlockPos(0, 0, step).rotate(turn);
			highest = Math.max(highest, site.ground(x + p.getX(), z + p.getZ()));
		}
		BlockPos start = new BlockPos(0, 0, -30).rotate(turn);
		int from = site.ground(x + start.getX(), z + start.getZ());
		// The road begins on land, or nobody would find a way up to it.
		return from == -1000 || highest > from + 22 ? Optional.empty() : one("sky_ruins", new BlockPos(x, Math.max(from, highest - 4) + 1, z), turn, random.nextLong());
	}

	private static final String[] HOUSES = {"elder", "dragonsmith", "dragon_keeper", "forager", "crystal_carver", "home", "home", "home", "home", "home"};
	/** With fewer houses than this it is no village. */
	private static final int LEAST = 5;

	private record House(String kind, int x, int y, int z, int r, Rotation turn, BlockPos door) {
	}

	private static Optional<GenerationStub> village(Site site, int x, int z, RandomSource random) {
		int y = site.level(x, z, 8, 6);
		if (y == -1000) {
			return Optional.empty();
		}
		int style = random.nextInt(3), homes = 2 + random.nextInt(4);
		List<House> houses = new ArrayList<>();
		double turn = random.nextDouble() * Math.PI * 2;
		for (int i = 0; i < 5 + homes; i++) {
			String kind = HOUSES[i];
			int r = kind.equals("elder") ? 6 : kind.startsWith("dragon") ? 5 : 4;
			for (int tries = 0; tries < 14; tries++) {
				double a = turn + (i + tries * 0.37) * 2.4, out = (i < 5 ? 19 : 28) + tries % 4 * 3 + random.nextInt(3);
				int hx = x + (int) Math.round(Math.cos(a) * out), hz = z + (int) Math.round(Math.sin(a) * out);
				if (houses.stream().anyMatch(h -> Math.hypot(h.x - hx, h.z - hz) < h.r + r + 4)) {
					continue;
				}
				// The door looks towards the square.
				Rotation facing = Math.abs(hx - x) > Math.abs(hz - z) ? hx > x ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90 : hz > z ? Rotation.NONE : Rotation.CLOCKWISE_180;
				BlockPos door = new BlockPos(0, 0, -r - 2).rotate(facing).offset(hx, 0, hz);
				if (houses.stream().anyMatch(h -> crosses(h.x, h.z, h.r + 3, x, z, door.getX(), door.getZ()) || crosses(hx, hz, r + 3, x, z, h.door.getX(), h.door.getZ()))) {
					continue;
				}
				int hy = site.level(hx, hz, r, 5);
				if (hy == -1000 || Math.abs(hy - y) > (out - 8 - r) * 0.7) {
					continue;
				}
				houses.add(new House(kind, hx, hy, hz, r, facing, door));
				break;
			}
			if (i == 4 && houses.size() < 4) {
				return Optional.empty();
			}
		}
		if (houses.size() < LEAST) {
			return Optional.empty();
		}
		long seed = random.nextLong();
		BlockPos middle = new BlockPos(x, y, z);
		return Optional.of(new GenerationStub(middle, builder -> {
			for (House house : houses) {
				double away = Math.hypot(house.door.getX() - x, house.door.getZ() - z);
				BlockPos from = new BlockPos(x + (int) Math.round((house.door.getX() - x) * 7.5 / away), y, z + (int) Math.round((house.door.getZ() - z) * 7.5 / away));
				builder.addPiece(new Piece("path:" + (house.door.getX() - from.getX()) + ":" + (house.y - y) + ":" + (house.door.getZ() - from.getZ()), seed, from, Rotation.NONE));
			}
			builder.addPiece(new Piece("square", seed, middle, Rotation.NONE));
			for (int i = 0; i < houses.size(); i++) {
				House house = houses.get(i);
				builder.addPiece(new Piece(house.kind + ":" + style, seed + i, new BlockPos(house.x, house.y, house.z), house.turn));
			}
		}));
	}

	/** Whether the way from the square to a door runs through a circle. */
	private static boolean crosses(int cx, int cz, double r, double x0, double z0, double x1, double z1) {
		double dx = x1 - x0, dz = z1 - z0, t = Math.clamp(((cx - x0) * dx + (cz - z0) * dz) / Math.max(1, dx * dx + dz * dz), 0.0, 1.0);
		return Math.hypot(x0 + dx * t - cx, z0 + dz * t - cz) < r;
	}

	/** The ground around the buildings in a chunk, which no plant may take. */
	static List<BoundingBox> near(WorldGenLevel level, ChunkPos chunk) {
		List<BoundingBox> boxes = new ArrayList<>();
		if (level instanceof net.minecraft.server.level.WorldGenRegion region) {
			for (StructureStart start : Compat.structuresAt(level.getLevel().structureManager().forWorldGenRegion(region), chunk)) {
				if (start.getStructure() instanceof EndPlaces) {
					start.getPieces().forEach(piece -> boxes.add(piece.getBoundingBox()));
				}
			}
		}
		return boxes;
	}

	// ---------------------------------------------------------------- how they are built

	/** The last few buildings, shared by the threads that make the chunks they stand in. */
	private static final class Models {
		private record Key(String kind, long seed) {
		}

		private static final Map<Key, Blueprint> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<Key, Blueprint> eldest) {
				return size() > 80;
			}
		};

		static Blueprint get(String kind, long seed) {
			Key key = new Key(kind, seed);
			synchronized (CACHE) {
				Blueprint known = CACHE.get(key);
				if (known != null) {
					return known;
				}
			}
			Blueprint drawn = draw(kind, RandomSource.create(seed));
			synchronized (CACHE) {
				CACHE.put(key, drawn);
			}
			return drawn;
		}

		private static Blueprint draw(String kind, RandomSource random) {
			String[] parts = kind.split(":");
			return switch (parts[0]) {
				case "observatory" -> EndRuins.observatory(random);
				case "bones" -> EndRuins.bones(random);
				case "sanctum" -> EndRuins.sanctum(random);
				case "nest" -> EndRuins.nest(random);
				case "sky_ruins" -> EndRuins.skyRuins(random);
				case "shrine" -> EndRuins.shrine(random);
				case "square" -> EndHouses.square();
				case "path" -> EndHouses.path(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]), random);
				default -> EndHouses.house(parts[0], EndHouses.Look.of(Integer.parseInt(parts[1])), random);
			};
		}
	}

	public static final class Piece extends StructurePiece {
		private final String kind;
		private final long seed;
		private final BlockPos at;
		private final Rotation turn;

		Piece(String kind, long seed, BlockPos at, Rotation turn) {
			super(PIECE, 0, box(Models.get(kind, seed).box(at, turn)));
			this.kind = kind;
			this.seed = seed;
			this.at = at;
			this.turn = turn;
		}

		private static BoundingBox box(BoundingBox b) {
			return new BoundingBox(b.minX() - CLEAR, b.minY() - FOOTING, b.minZ() - CLEAR, b.maxX() + CLEAR, b.maxY(), b.maxZ() + CLEAR);
		}

		Piece(CompoundTag tag) {
			super(PIECE, tag);
			kind = tag.getStringOr("kind", "shrine");
			seed = tag.getLongOr("seed", 0);
			at = new BlockPos(tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0));
			turn = Rotation.values()[Math.floorMod(tag.getIntOr("turn", 0), 4)];
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
			tag.putString("kind", kind);
			tag.putLong("seed", seed);
			tag.putInt("x", at.getX());
			tag.putInt("y", at.getY());
			tag.putInt("z", at.getZ());
			tag.putInt("turn", turn.ordinal());
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
				BoundingBox box, ChunkPos chunk, BlockPos reference) {
			Blueprint plan = Models.get(kind, seed);
			// First the ground below, while the land is still whole.
			plan.footings.forEach((spot, state) -> {
				BlockPos top = spot.rotate(turn).offset(at);
				if (box.isInside(top)) {
					footing(level, top, state);
				}
			});
			plan.blocks.forEach((spot, state) -> {
				BlockPos p = spot.rotate(turn).offset(at);
				if (box.isInside(p) && p.getY() > level.getMinY() && p.getY() < level.getMaxY()) {
					level.setBlock(p, state.rotate(turn), Block.UPDATE_CLIENTS);
					if (state.getBlock() instanceof CrossCollisionBlock) {
						// Fences look for their neighbours once all of them stand.
						Compat.finishShapeLater(level.getChunk(p), p);
					}
				}
			});
			for (Blueprint.Chest chest : plan.chests) {
				BlockPos p = chest.pos().rotate(turn).offset(at);
				if (box.isInside(p)) {
					level.setBlock(p, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, turn.rotate(chest.facing())), Block.UPDATE_CLIENTS);
					RandomizableContainer.setBlockEntityLootTable(level, random, p, ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("chests/" + chest.loot())));
				}
			}
			for (Blueprint.Guest guest : plan.guests) {
				BlockPos p = guest.pos().rotate(turn).offset(at);
				if (box.isInside(p)) {
					invite(level, p, guest.who());
				}
			}
		}

		private static void footing(WorldGenLevel level, BlockPos top, BlockState state) {
			BlockPos.MutableBlockPos p = top.mutable();
			int deep = 0;
			while (deep < FOOTING && !level.getBlockState(p).isSolid()) {
				p.move(0, -1, 0);
				deep++;
			}
			// Over the void it only reaches down a little, with a ragged end.
			int to = deep < FOOTING ? deep : 1 + Math.floorMod(top.getX() * 7 + top.getZ() * 13, 3);
			for (int i = 0; i < to; i++) {
				level.setBlock(p.setWithOffset(top, 0, -i, 0), state, Block.UPDATE_CLIENTS);
			}
		}

		private void invite(WorldGenLevel level, BlockPos p, String who) {
			switch (who) {
				case "runestone_great" -> runestone(level, p, RuneKind.GREAT);
				case "runestone_small" -> runestone(level, p, RuneKind.WAYSHRINE);
				case "void_stalker" -> spawn(level, p, EndCreatures.VOID_STALKER);
				case "shardling" -> spawn(level, p, EndCreatures.SHARDLING);
				case "dragon" -> dragon(level, p, RandomSource.create(seed));
				default -> Endling.settle(level, p, Endling.Trade.valueOf(who.toUpperCase(Locale.ROOT)), (int) (seed & 1023));
			}
		}

		private static void runestone(WorldGenLevel level, BlockPos p, RuneKind kind) {
			RuneRock rock = Math.floorMod(p.getX() + p.getZ(), 2) == 0 ? RuneRock.PURPUR : RuneRock.END_STONE;
			BlockState stone = Runestones.BLOCKS.get(kind).get(rock).defaultBlockState();
			for (int part = 0; part < kind.height; part++) {
				BlockPos q = p.above(part);
				level.setBlock(q, stone.setValue(RunestoneBlock.PART, part), Block.UPDATE_CLIENTS);
				if (part > 0) {
					// Only the lowest block keeps data, but the generator reserves some for every block of the kind.
					level.getChunk(q).removeBlockEntity(q);
				}
			}
		}

		/** The owner of a nest. It circles above it and comes down on whoever climbs up. */
		private static void dragon(WorldGenLevel level, BlockPos nest, RandomSource random) {
			@Nullable Dragon dragon = Dragons.DRAGON.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
			if (dragon != null) {
				dragon.snapTo(nest.getX() + 0.5, nest.getY(), nest.getZ() + 0.5, random.nextFloat() * 360, 0);
				dragon.setKind(NESTING[random.nextInt(NESTING.length)]);
				dragon.setGrowth(1 + random.nextFloat() * 0.7f);
				dragon.setHealth(dragon.getMaxHealth());
				dragon.setHome(nest, 44);
				dragon.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("entities/nest_dragon")));
				level.addFreshEntityWithPassengers(dragon);
			}
		}

		private static void spawn(WorldGenLevel level, BlockPos p, EntityType<? extends Mob> type) {
			@Nullable Mob mob = type.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
			if (mob != null) {
				mob.setPersistenceRequired();
				mob.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
				mob.finalizeSpawn(level, level.getCurrentDifficultyAt(p), EntitySpawnReason.STRUCTURE, null);
				level.addFreshEntityWithPassengers(mob);
			}
		}
	}
}
