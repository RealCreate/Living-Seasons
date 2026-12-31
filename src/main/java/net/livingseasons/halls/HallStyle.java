package net.livingseasons.halls;

import net.livingseasons.halls.HallPlan.Room;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/** What each house builds with, and what stands around in its rooms. */
final class HallStyle {
	final House house;
	final long seed;
	private final RandomSource random;

	HallStyle(House house, RandomSource random) {
		this.house = house;
		this.random = random;
		seed = random.nextLong();
	}

	private static BlockState of(Block block) {
		return block.defaultBlockState();
	}

	/** One of these, the first ones most often. */
	private BlockState some(Block... blocks) {
		double r = random.nextDouble();
		return of(blocks[(int) (r * r * blocks.length)]);
	}

	/** Slow patches over the floor, 0 to 1. */
	private double patch(int x, int z) {
		return 0.5 + 0.25 * (Math.sin(x * 0.31 + (seed & 255)) + Math.sin(z * 0.37 + (seed >> 8 & 255) + 0.6 * Math.sin(x * 0.17)));
	}

	BlockState wall(int y) {
		boolean low = y >= 0 && y <= 1;
		return switch (house) {
			case THORN -> low ? some(Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.MOSS_BLOCK) : some(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE);
			case CINDER -> y == 5 ? some(Blocks.CUT_COPPER.waxed().exposed(), Blocks.CUT_COPPER.waxed().unaffected(), Blocks.CUT_COPPER.waxed().weathered()) : low ? some(Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE) : some(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE);
			case HOLLOW -> low ? some(Blocks.TUFF_BRICKS, Blocks.TUFF) : some(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE);
			case FROST -> low ? some(Blocks.PACKED_ICE, Blocks.BLUE_ICE) : some(Blocks.PACKED_ICE_BRICKS, Blocks.PACKED_ICE_BRICKS, Blocks.SNOW_BRICKS, Blocks.PACKED_ICE);
			case CLOSED -> low ? some(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES) : some(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICKS);
		};
	}

	BlockState floor(int x, int z) {
		double p = patch(x, z) + 0.12 * random.nextDouble();
		return switch (house) {
			case THORN -> p > 0.68 ? of(Blocks.MOSS_BLOCK) : p > 0.55 ? some(Blocks.MOSSY_COBBLESTONE, Blocks.ROOTED_DIRT) : some(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS);
			case CINDER -> p > 0.78 ? of(Blocks.MAGMA_BLOCK) : p > 0.62 ? some(Blocks.SMOOTH_BASALT, Blocks.BLACKSTONE) : some(Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES);
			case HOLLOW -> p > 0.72 ? some(Blocks.PALE_MOSS_BLOCK, Blocks.SOUL_SOIL) : p > 0.58 ? some(Blocks.SOUL_SOIL, Blocks.TUFF) : some(Blocks.POLISHED_TUFF, Blocks.TUFF_BRICKS);
			case FROST -> p > 0.7 ? of(Blocks.SNOW_BLOCK) : p > 0.55 ? of(Blocks.PACKED_ICE) : some(Blocks.POLISHED_DIORITE, Blocks.SNOW_BRICKS);
			case CLOSED -> (Math.floorMod(x, 4) == 0) != (Math.floorMod(z, 4) == 0) ? of(Blocks.POLISHED_BASALT) : some(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES);
		};
	}

	/** Lines in the floor, landings and frames: always the carved stone of the house. */
	BlockState trim() {
		return switch (house) {
			case THORN -> of(Blocks.CHISELED_STONE_BRICKS);
			case CINDER -> of(Blocks.POLISHED_BLACKSTONE);
			case HOLLOW -> of(Blocks.CHISELED_TUFF_BRICKS);
			case FROST -> of(Blocks.BLUE_ICE);
			case CLOSED -> of(Blocks.CHISELED_DEEPSLATE);
		};
	}

	BlockState carved() {
		return HallBlocks.CARVED.get(house).defaultBlockState();
	}

	BlockState pillar() {
		return switch (house) {
			case THORN -> of(Blocks.STRIPPED_DARK_OAK_LOG);
			case CINDER -> of(Blocks.POLISHED_BASALT);
			case HOLLOW -> of(Blocks.POLISHED_DEEPSLATE);
			case FROST -> of(Blocks.CHISELED_PACKED_ICE);
			case CLOSED -> of(Blocks.POLISHED_DEEPSLATE);
		};
	}

	BlockState glow() {
		return switch (house) {
			case THORN -> of(Blocks.OCHRE_FROGLIGHT);
			case CINDER -> of(Blocks.SHROOMLIGHT);
			case HOLLOW -> of(Blocks.PEARLESCENT_FROGLIGHT);
			case FROST, CLOSED -> of(Blocks.SEA_LANTERN);
		};
	}

	private Block stairBlock() {
		return switch (house) {
			case THORN -> Blocks.MOSSY_STONE_BRICK_STAIRS;
			case CINDER -> Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS;
			case HOLLOW -> Blocks.TUFF_BRICK_STAIRS;
			case FROST -> Blocks.PACKED_ICE_BRICK_STAIRS;
			case CLOSED -> Blocks.DEEPSLATE_TILE_STAIRS;
		};
	}

	BlockState stairs(Direction facing, boolean upsideDown) {
		return of(stairBlock()).setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
	}

	BlockState slab(boolean top) {
		Block block = switch (house) {
			case THORN -> Blocks.MOSSY_STONE_BRICK_SLAB;
			case CINDER -> Blocks.POLISHED_BLACKSTONE_BRICK_SLAB;
			case HOLLOW -> Blocks.TUFF_BRICK_SLAB;
			case FROST -> Blocks.PACKED_ICE_BRICK_SLAB;
			case CLOSED -> Blocks.DEEPSLATE_TILE_SLAB;
		};
		return of(block).setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
	}

	BlockState rail() {
		return of(switch (house) {
			case THORN -> Blocks.MOSSY_STONE_BRICK_WALL;
			case CINDER -> Blocks.POLISHED_BLACKSTONE_BRICK_WALL;
			case HOLLOW -> Blocks.TUFF_BRICK_WALL;
			case FROST -> Blocks.PACKED_ICE_BRICK_WALL;
			case CLOSED -> Blocks.DEEPSLATE_TILE_WALL;
		});
	}

	BlockState lantern(boolean hanging) {
		Block block = switch (house) {
			case HOLLOW, FROST -> Blocks.SOUL_LANTERN;
			default -> Blocks.LANTERN;
		};
		return of(block).setValue(LanternBlock.HANGING, hanging);
	}

	/** What burns on a pillar. */
	BlockState brazier() {
		return switch (house) {
			case THORN, CINDER -> of(Blocks.CAMPFIRE).setValue(BlockStateProperties.SIGNAL_FIRE, false);
			case HOLLOW, FROST -> of(Blocks.SOUL_CAMPFIRE);
			case CLOSED -> of(Blocks.SEA_LANTERN);
		};
	}

	private static BlockState leaves(Block block) {
		return of(block).setValue(LeavesBlock.PERSISTENT, true);
	}

	void hangLight(HallPlan plan, int x, int top, int z) {
		plan.set(x, top, z, lantern(true));
	}

	void column(HallPlan plan, int x, int y, int z, int high) {
		for (int i = 0; i < high; i++) {
			plan.set(x, y + i, z, i == 2 ? glow() : i == 0 || i == high - 1 ? trim() : pillar());
		}
		for (Direction d : Direction.Plane.HORIZONTAL) {
			air(plan, x + d.getStepX(), y, z + d.getStepZ(), stairs(d.getOpposite(), false));
			air(plan, x + d.getStepX(), y + high - 1, z + d.getStepZ(), stairs(d.getOpposite(), true));
		}
	}

	/** Puts it there only if nothing is there yet. */
	private static boolean air(HallPlan plan, int x, int y, int z, BlockState state) {
		if (plan.isAir(x, y, z)) {
			plan.set(x, y, z, state);
			return true;
		}
		return false;
	}

	/** The ways through a room are kept free: the middle of every wall leads to a passage. */
	private static boolean way(int dx, int dz) {
		return Math.abs(dx) <= 2 || Math.abs(dz) <= 2;
	}

	// ---------------------------------------------------------------- what stands around

	/** What every room of a house has: lights, banners, and what grew or froze there since. */
	void dress(HallPlan plan, Room r) {
		int h = r.half();
		boolean big = r.kind() == HallPlan.Kind.KEEPER;
		// Lights from the ceiling.
		int[][] lights = big ? new int[][]{{-7, -7}, {7, -7}, {-7, 7}, {7, 7}, {0, 0}, {-9, 0}, {9, 0}, {0, -9}, {0, 9}} : r.kind() == HallPlan.Kind.STAIRS || r.kind() == HallPlan.Kind.ENTRY ? new int[][]{{-5, -5}, {5, 5}, {5, -5}, {-5, 5}} : house == House.THORN || house == House.FROST ? new int[][]{{-3, -3}, {3, 3}} : new int[][]{{-3, -3}, {3, 3}, {3, -3}, {-3, 3}};
		for (int[] l : lights) {
			int top = r.y() + r.high();
			while (top > r.y() + 3 && !plan.isAir(r.x() + l[0], top, r.z() + l[1])) {
				top--;
			}
			int down = big ? 4 : 1 + random.nextInt(2);
			for (int i = 0; i < down; i++) {
				air(plan, r.x() + l[0], top - i, r.z() + l[1], of(house == House.THORN ? Blocks.DARK_OAK_FENCE : Blocks.IRON_CHAIN));
			}
			air(plan, r.x() + l[0], top - down, r.z() + l[1], lantern(true));
		}
		// Banners and carved stones on the walls, on both sides of the doorways.
		for (Direction d : Direction.Plane.HORIZONTAL) {
			Direction side = d.getClockWise();
			for (int s : big ? new int[]{-6, 6} : new int[]{-3, 3}) {
				int x = r.x() + d.getStepX() * h + side.getStepX() * s, z = r.z() + d.getStepZ() * h + side.getStepZ() * s;
				int bx = x + d.getStepX(), bz = z + d.getStepZ();
				if (random.nextFloat() < 0.75f && plan.isAir(x, r.y() + 3, z) && plan.get(bx, r.y() + 3, bz) != null && !plan.isAir(bx, r.y() + 3, bz)) {
					plan.set(bx, r.y() + 2, bz, carved());
					DyeColor dye = house == House.CLOSED ? House.FOUR[d.get2DDataValue()].dye : house.dye;
					if (random.nextBoolean() || big) {
						plan.set(x, r.y() + 4, z, of(Blocks.WALL_BANNER.pick(dye)).setValue(WallBannerBlock.FACING, d.getOpposite()));
					}
				}
			}
		}
		if (house == House.CINDER || house == House.HOLLOW || house == House.CLOSED) {
			wallLights(plan, r);
		}
		// Corners.
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sz = -1; sz <= 1; sz += 2) {
				if (!big && random.nextFloat() < 0.8f) {
					corner(plan, r, r.x() + sx * h, r.z() + sz * h, sx, sz);
				}
			}
		}
		for (int dx = -h; dx <= h; dx++) {
			for (int dz = -h; dz <= h; dz++) {
				small(plan, r, dx, dz);
			}
		}
	}

	/** The dark houses have lights set into their walls, behind bars. */
	private void wallLights(HallPlan plan, Room r) {
		int h = r.half();
		for (Direction d : Direction.Plane.HORIZONTAL) {
			Direction side = d.getClockWise();
			for (int s : r.kind() == HallPlan.Kind.KEEPER ? new int[]{-9, -3, 3, 9} : new int[]{1 - h, h - 1}) {
				for (int y = r.y() + 3; y <= r.y() + 4; y++) {
					int x = r.x() + d.getStepX() * (h + 1) + side.getStepX() * s, z = r.z() + d.getStepZ() * (h + 1) + side.getStepZ() * s;
					BlockState there = plan.get(x, y, z);
					if (there != null && there.isSolidRender() && !there.is(HallBlocks.CARVED.get(house)) && plan.isAir(x - d.getStepX(), y, z - d.getStepZ())) {
						plan.set(x, y, z, glow());
						if (house == House.CINDER) {
							plan.set(x - d.getStepX(), y, z - d.getStepZ(), of(Blocks.IRON_BARS));
						}
					}
				}
			}
		}
	}

	private void corner(HallPlan plan, Room r, int x, int z, int sx, int sz) {
		int y = r.y() + 1;
		switch (house) {
			case THORN -> {
				// A tree that broke through.
				for (int i = 0; i < r.high() - 1; i++) {
					air(plan, x, y + i, z, of(Blocks.DARK_OAK_WOOD));
				}
				for (int i = 0; i < 14; i++) {
					int a = random.nextInt(3), b = random.nextInt(3), c = random.nextInt(2);
					air(plan, x - sx * a, y + r.high() - 3 - c, z - sz * b, leaves(random.nextFloat() < 0.3f ? Blocks.FLOWERING_AZALEA_LEAVES : random.nextBoolean() ? Blocks.AZALEA_LEAVES : Blocks.DARK_OAK_LEAVES));
				}
				air(plan, x - sx, y, z, of(Blocks.DARK_OAK_WOOD).setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
			}
			case CINDER -> {
				switch (random.nextInt(3)) {
					case 0 -> {
						air(plan, x, y, z, of(Blocks.BLAST_FURNACE).setValue(BlockStateProperties.HORIZONTAL_FACING, sx > 0 ? Direction.WEST : Direction.EAST));
						air(plan, x, y + 1, z, rail());
						air(plan, x, y + 2, z, rail());
						air(plan, x - sx, y, z, of(Blocks.ANVIL));
					}
					case 1 -> {
						// A basin of melt.
						plan.set(x, r.y(), z, of(Blocks.LAVA));
						air(plan, x - sx, y, z, rail());
						air(plan, x, y, z - sz, rail());
						air(plan, x - sx, y, z - sz, rail());
					}
					default -> {
						air(plan, x, y, z, of(Blocks.RAW_IRON_BLOCK));
						air(plan, x - sx, y, z, of(Blocks.COAL_BLOCK));
						air(plan, x, y + 1, z, of(Blocks.COAL_BLOCK));
						air(plan, x, y, z - sz, of(Blocks.BARREL));
					}
				}
			}
			case HOLLOW -> {
				// A coffin on the floor, or bones.
				if (random.nextBoolean()) {
					for (int i = 0; i < 3; i++) {
						air(plan, x - sx * i, y, z, i == 0 ? of(Blocks.CHISELED_TUFF) : of(Blocks.POLISHED_TUFF_SLAB));
					}
					air(plan, x, y + 1, z, of(Blocks.SKELETON_SKULL).setValue(BlockStateProperties.ROTATION_16, random.nextInt(16)));
				} else {
					air(plan, x, y, z, of(Blocks.BONE_BLOCK));
					air(plan, x, y + 1, z, candles());
				}
				air(plan, x, r.y() + r.high() - 2, z, of(Blocks.COBWEB));
				air(plan, x - sx, r.y() + r.high() - 2, z, of(Blocks.COBWEB));
			}
			case FROST -> {
				int high = 2 + random.nextInt(3);
				for (int i = 0; i < high; i++) {
					air(plan, x, y + i, z, of(i == high - 1 ? Blocks.PACKED_ICE : Blocks.BLUE_ICE));
				}
				air(plan, x - sx, y, z, of(Blocks.BLUE_ICE));
				air(plan, x, y, z - sz, of(Blocks.PACKED_ICE));
				air(plan, x - sx, y, z - sz, of(Blocks.ICE_CRYSTAL));
			}
			case CLOSED -> {
				air(plan, x, y, z, of(Blocks.AMETHYST_BLOCK));
				air(plan, x, y + 1, z, of(Blocks.AMETHYST_CLUSTER));
				air(plan, x - sx, y, z, of(Blocks.LARGE_AMETHYST_BUD));
			}
		}
	}

	private BlockState candles() {
		DyeColor color = switch (house) {
			case THORN -> DyeColor.LIME;
			case CINDER -> DyeColor.ORANGE;
			case HOLLOW -> DyeColor.PURPLE;
			case FROST -> DyeColor.WHITE;
			case CLOSED -> House.FOUR[random.nextInt(4)].dye;
		};
		return of(Blocks.DYED_CANDLE.pick(color)).setValue(CandleBlock.CANDLES, 1 + random.nextInt(4)).setValue(CandleBlock.LIT, true);
	}

	/** One column of a room: what lies on the floor and hangs from the ceiling. */
	private void small(HallPlan plan, Room r, int dx, int dz) {
		int x = r.x() + dx, z = r.z() + dz, y = r.y() + 1, edge = Math.max(Math.abs(dx), Math.abs(dz)), top = r.y() + r.high();
		boolean trap = r.kind() == HallPlan.Kind.TRAPS || r.kind() == HallPlan.Kind.DIALS || r.kind() == HallPlan.Kind.ECHO;
		boolean wall = edge == r.half();
		while (top > y && !plan.isAir(x, top, z)) {
			top--;
		}
		boolean ceiling = plan.isAir(x, top, z) && plan.get(x, top + 1, z) != null;
		float n = random.nextFloat();
		boolean ground = plan.isAir(x, y, z) && plan.get(x, y - 1, z) != null && !plan.isAir(x, y - 1, z) && plan.get(x, y - 1, z).isSolidRender();
		switch (house) {
			case THORN -> {
				if (ceiling && n < 0.16f) {
					air(plan, x, top, z, of(Blocks.HANGING_ROOTS));
				} else if (ceiling && n < 0.22f && !way(dx, dz)) {
					int long_ = 1 + random.nextInt(3);
					for (int i = 0; i < long_; i++) {
						air(plan, x, top - i, z, i == long_ - 1 ? of(Blocks.CAVE_VINES).setValue(BlockStateProperties.BERRIES, random.nextBoolean()) : of(Blocks.CAVE_VINES_PLANT));
					}
				}
				if (ground && !trap) {
					float g = random.nextFloat();
					boolean moss = plan.get(x, y - 1, z).is(Blocks.MOSS_BLOCK);
					if (moss && g < 0.5f) {
						plan.set(x, y, z, g < 0.2f ? Blocks.SHORT_GRASS : g < 0.3f ? Blocks.FERN : g < 0.36f && !way(dx, dz) ? Blocks.AZALEA : Blocks.MOSS_CARPET);
					} else if (g < 0.06f) {
						plan.set(x, y, z, Blocks.MOSS_CARPET);
					}
				}
				if (wall && plan.isAir(x, y + 2, z) && random.nextFloat() < 0.4f) {
					Direction d = Math.abs(dx) == r.half() ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
					for (int i = 1 + random.nextInt(2); i < 5; i++) {
						BlockState behind = plan.get(x + d.getStepX(), y + i, z + d.getStepZ());
						if (behind != null && behind.isSolidRender()) {
							air(plan, x, y + i, z, of(Blocks.VINE).setValue(VineBlock.getPropertyForFace(d), true));
						}
					}
				}
			}
			case CINDER -> {
				if (ceiling && n < 0.05f) {
					for (int i = 0; i < 1 + random.nextInt(3); i++) {
						air(plan, x, top - i, z, of(Blocks.IRON_CHAIN));
					}
				}
				if (ground && wall && !trap && n > 0.93f) {
					plan.set(x, y, z, of(n > 0.97f ? Blocks.CAULDRON : Blocks.COAL_BLOCK));
				}
			}
			case HOLLOW -> {
				if (ceiling && n < 0.09f) {
					air(plan, x, top, z, n < 0.05f ? of(Blocks.PALE_HANGING_MOSS) : of(Blocks.COBWEB));
				}
				if (ground && !trap) {
					if (plan.get(x, y - 1, z).is(Blocks.PALE_MOSS_BLOCK) && n > 0.6f) {
						plan.set(x, y, z, Blocks.PALE_MOSS_CARPET.defaultBlockState());
					} else if (wall && n > 0.86f) {
						plan.set(x, y, z, candles());
					}
				}
			}
			case FROST -> {
				if (ceiling && n < 0.2f) {
					// Icicles.
					int long_ = 1 + random.nextInt(way(dx, dz) ? 1 : 3);
					for (int i = 0; i < long_; i++) {
						air(plan, x, top - i, z, i == long_ - 1 ? HallBlocks.ICICLE.defaultBlockState() : of(Blocks.PACKED_ICE_BRICK_WALL));
					}
				}
				if (ground && !trap && (plan.get(x, y - 1, z).is(Blocks.SNOW_BLOCK) && n > 0.3f || wall && n > 0.7f)) {
					plan.set(x, y, z, of(Blocks.SNOW).setValue(BlockStateProperties.LAYERS, 1 + (wall ? random.nextInt(4) : random.nextInt(2))));
				}
			}
			case CLOSED -> {
				if (ground && wall && !trap && n > 0.9f) {
					plan.set(x, y, z, candles());
				}
			}
		}
	}

	/** What lies in front of the coffers of a treasure room. */
	void hoard(HallPlan plan, Room r) {
		for (int i = 0; i < 10; i++) {
			int x = r.x() + random.nextInt(2 * r.half() + 1) - r.half(), z = r.z() + random.nextInt(2 * r.half() + 1) - r.half();
			if (!way(x - r.x(), z - r.z())) {
				air(plan, x, r.y() + 1, z, switch (house) {
					case THORN -> of(random.nextBoolean() ? Blocks.FLOWERING_AZALEA : Blocks.MELON);
					case CINDER -> of(random.nextBoolean() ? Blocks.RAW_GOLD_BLOCK : Blocks.GILDED_BLACKSTONE);
					case HOLLOW -> of(random.nextBoolean() ? Blocks.BONE_BLOCK : Blocks.CARVED_PUMPKIN);
					case FROST -> of(random.nextBoolean() ? Blocks.ICE_CRYSTAL : Blocks.BLUE_ICE);
					case CLOSED -> of(Blocks.AMETHYST_BLOCK);
				});
			}
		}
	}

	/** A quiet room: something in the middle that tells whose hall this was. */
	void shrine(HallPlan plan, Room r) {
		if (plan.isAir(r.x(), r.y() + 1, r.z())) {
			int x = r.x(), y = r.y() + 1, z = r.z();
			for (Direction d : Direction.Plane.HORIZONTAL) {
				air(plan, x + d.getStepX(), y, z + d.getStepZ(), stairs(d.getOpposite(), false));
				air(plan, x + d.getStepX() + d.getClockWise().getStepX(), y, z + d.getStepZ() + d.getClockWise().getStepZ(), slab(false));
			}
			plan.set(x, y, z, trim());
			plan.set(x, y + 1, z, carved());
			plan.set(x, y + 2, z, house == House.THORN ? of(Blocks.FLOWERING_AZALEA) : house == House.CINDER ? of(Blocks.CAMPFIRE) : house == House.HOLLOW ? of(Blocks.SKELETON_SKULL) : house == House.FROST ? of(Blocks.ICE_CRYSTAL) : of(Blocks.AMETHYST_CLUSTER));
		}
	}

	/** The keeper's room: a ring of columns, a seat at the back, and a round of carved stones in the floor. */
	void throne(HallPlan plan, Room r) {
		int[] from = {0, 0};
		for (int[] way : plan.ways) {
			if (way[1] == r.index()) {
				Room o = plan.rooms.get(way[0]);
				from[0] = Integer.signum(o.x() - r.x());
				from[1] = Integer.signum(o.z() - r.z());
			}
		}
		for (int i = 0; i < 8; i++) {
			double a = (i + 0.5) * Math.PI / 4;
			column(plan, r.x() + (int) Math.round(Math.cos(a) * 11.5), r.y() + 1, r.z() + (int) Math.round(Math.sin(a) * 11.5), r.high());
		}
		for (int x = -9; x <= 9; x++) {
			for (int z = -9; z <= 9; z++) {
				double far = Math.hypot(x, z);
				if (far > 7.5 && far < 8.6) {
					plan.set(r.x() + x, r.y(), r.z() + z, trim());
				} else if (far < 1.6) {
					plan.set(r.x() + x, r.y(), r.z() + z, carved());
				} else if (far > 3.4 && far < 4.4) {
					int q = x >= 0 ? z < 0 ? 0 : 1 : z >= 0 ? 2 : 3;
					plan.set(r.x() + x, r.y(), r.z() + z, house == House.CLOSED ? HallBlocks.CARVED.get(House.FOUR[q]).defaultBlockState() : trim());
				}
			}
		}
		// The seat, across from the way in.
		int bx = -from[0], bz = -from[1];
		for (int out = 12; out <= 14; out++) {
			for (int s = -3; s <= 3; s++) {
				int x = r.x() + bx * out + bz * s, z = r.z() + bz * out + bx * s;
				plan.set(x, r.y() + 1, z, out == 12 ? stairs(Direction.getNearest(bx, 0, bz, Direction.NORTH), false) : trim());
				if (out == 14 && Math.abs(s) <= 1) {
					plan.set(x, r.y() + 2, z, s == 0 ? stairs(Direction.getNearest(bx, 0, bz, Direction.NORTH), false) : carved());
					plan.set(x + bx, r.y() + 3, z + bz, carved());
					plan.set(x + bx, r.y() + 4, z + bz, s == 0 ? glow() : carved());
				} else if (out == 14 && Math.abs(s) == 3) {
					plan.set(x, r.y() + 2, z, brazier());
				}
			}
		}
		if (house == House.CINDER) {
			// Two channels of melt along the walls, deep enough to be only light.
			for (int k = -5; k <= 5; k++) {
				for (int s = -1; s <= 1; s += 2) {
					int x = r.x() + (bx == 0 ? s * 14 : k), z = r.z() + (bx == 0 ? k : s * 14);
					if (plan.isAir(x, r.y() + 1, z)) {
						plan.set(x, r.y(), z, Blocks.LAVA);
						plan.set(x, r.y() + 1, z, of(Blocks.IRON_BARS));
					}
				}
			}
		}
	}
}
