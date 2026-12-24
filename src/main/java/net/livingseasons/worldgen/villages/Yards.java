package net.livingseasons.worldgen.villages;

import net.livingseasons.worldgen.villages.HouseStyle.Form;
import net.livingseasons.worldgen.villages.HouseStyle.Pitch;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Draws what lies between the houses: fields, pens, docks, gates and lamps, and the one thing that only this kind of village has. */
final class Yards extends Landmarks {
	Yards(HousePlan plan, HouseStyle style, Trade trade) {
		super(plan, style, trade);
	}

	private void ground(int x0, int z0, int x1, int z1, Block block) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				ground(x, z, block.defaultBlockState());
			}
		}
	}

	private void ground(int x, int z, BlockState state) {
		plan.set(x, 0, z, state);
		plan.foot(x, z);
		for (int y = 1; y <= 3; y++) {
			plan.add(x, y, z, Blocks.AIR.defaultBlockState());
		}
	}

	private Block grass() {
		return switch (style.form()) {
			case COURTYARD, PUEBLO -> Blocks.COARSE_DIRT;
			default -> Blocks.GRASS_BLOCK;
		};
	}

	void lamp() {
		plan.foot(0, 0);
		plan.set(0, 0, 0, style.foot().at(0.5));
		switch (style.form()) {
			case JAPAN, CHINA -> {
				plan.set(0, 1, 0, style.chimneyWall());
				plan.set(0, 2, 0, style.form() == Form.CHINA ? style.chimneyWall() : Blocks.LANTERN);
				plan.set(0, 3, 0, style.form() == Form.CHINA ? Blocks.LANTERN.defaultBlockState() : HousePlan.slab(style.lintelSlab(), false));
			}
			case ICE -> {
				plan.set(0, 1, 0, Blocks.PACKED_ICE);
				plan.set(0, 2, 0, Blocks.SNOW_BRICK_WALL);
				plan.set(0, 3, 0, Blocks.LANTERN);
			}
			case COURTYARD, PUEBLO -> {
				plan.set(0, 1, 0, style.lower().at(0.3));
				plan.set(0, 2, 0, style.chimneyWall());
				plan.set(0, 3, 0, Blocks.LANTERN);
			}
			default -> {
				plan.set(0, 1, 0, style.chimneyWall());
				for (int y = 2; y <= 4; y++) {
					plan.set(0, y, 0, style.fence());
				}
				plan.set(1, 4, 0, style.fence());
				plan.set(1, 3, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
			}
		}
	}

	/** Rows of crops with water between them. */
	void field() {
		int w = 7 + 2 * pick(0, 2), d = 9 + pick(1, 3);
		Block[] crops = switch (style.form()) {
			case TURF, ICE, LOG -> new Block[] {Blocks.POTATOES, Blocks.BEETROOTS, Blocks.CARROTS};
			case CHALET, STONE -> new Block[] {Blocks.WHEAT, Blocks.POTATOES, Blocks.BEETROOTS};
			case COURTYARD, PUEBLO, ROUND -> new Block[] {Blocks.WHEAT, Blocks.CARROTS, Blocks.MELON};
			case STILT, JAPAN, CHINA -> new Block[] {Blocks.WHEAT, Blocks.WHEAT, Blocks.SUGAR_CANE};
			default -> new Block[] {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.PUMPKIN, Blocks.BEETROOTS};
		};
		Block one = crops[pick(2, crops.length)], two = crops[pick(3, crops.length)];
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				boolean edge = x == 0 || x == w - 1 || z == 0 || z == d - 1, water = x == w / 2;
				ground(x, z, edge ? log(style.wood().stripped(), x == 0 || x == w - 1 ? Direction.Axis.Z : Direction.Axis.X)
					: water ? Blocks.WATER.defaultBlockState() : Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7));
				if (edge) {
					plan.set(x, -1, z, Blocks.DIRT);
					continue;
				}
				plan.set(x, -1, z, Blocks.DIRT);
				if (water) {
					continue;
				}
				Block crop = x < w / 2 ? one : two;
				if (crop == Blocks.SUGAR_CANE) {
					// Cane needs earth by the water, and there is none where the scarecrow stands.
					plan.set(x, 0, z, Blocks.GRASS_BLOCK);
					if (Math.abs(x - w / 2) == 1 && z != d / 2) {
						for (int y = 1; y <= 1 + pick(z * 20 + x, 3); y++) {
							plan.set(x, y, z, crop);
						}
					}
				} else if (crop == Blocks.MELON || crop == Blocks.PUMPKIN) {
					boolean stem = Math.abs(x - w / 2) == 1;
					if (stem) {
						plan.set(x, 1, z, (crop == Blocks.MELON ? Blocks.MELON_STEM : Blocks.PUMPKIN_STEM).defaultBlockState().setValue(BlockStateProperties.AGE_7, 7));
					} else {
						plan.set(x, 0, z, Blocks.DIRT);
						if (plan.roll(x, 1, z, 40) < 0.3) {
							plan.set(x, 1, z, crop);
						}
					}
				} else {
					plan.set(x, 1, z, grown(crop, plan.patch(x, 1, z, 41)));
				}
			}
		}
		plan.set(0, 1, 0, facing(Blocks.COMPOSTER, Direction.NORTH));
		// Someone who scares the birds away.
		int sx = w / 2, sz = d / 2;
		plan.set(sx, 0, sz, Blocks.DIRT);
		plan.set(sx, 1, sz, style.fence());
		plan.set(sx, 2, sz, Blocks.HAY_BLOCK);
		plan.set(sx, 3, sz, facing(Blocks.CARVED_PUMPKIN, Direction.NORTH));
		plan.set(w - 1, 1, 0, Blocks.HAY_BLOCK);
	}

	private static BlockState grown(Block crop, double roll) {
		if (crop instanceof CropBlock c) {
			return c.getStateForAge((int) Math.round(c.getMaxAge() * Math.clamp(0.35 + roll * 0.9, 0, 1)));
		}
		return crop.defaultBlockState();
	}

	void pen() {
		int w = 8 + pick(0, 3), d = 7 + pick(1, 3);
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				boolean edge = x == 0 || x == w - 1 || z == 0 || z == d - 1;
				ground(x, z, (plan.patch(x, 0, z, 4) < 0.3 ? Blocks.COARSE_DIRT : grass()).defaultBlockState());
				if (edge) {
					plan.set(x, 1, z, x == w / 2 && z == 0 ? style.trim().gate().defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH) : style.fence().defaultBlockState());
				}
			}
		}
		// A roof in one corner, and a trough.
		for (int x = 1; x <= 3; x++) {
			for (int z = d - 3; z <= d - 1; z++) {
				plan.set(x, 3, z, HousePlan.slab(style.plankSlab(), false));
			}
		}
		for (int[] c : new int[][] {{1, d - 3}, {3, d - 3}, {1, d - 1}, {3, d - 1}}) {
			plan.set(c[0], 1, c[1], style.fence());
			plan.set(c[0], 2, c[1], style.fence());
		}
		plan.set(2, 1, d - 2, Blocks.HAY_BLOCK);
		plan.set(w - 2, 0, d - 2, Blocks.WATER);
		plan.set(w - 2, -1, d - 2, Blocks.DIRT);
		EntityType<?> kind = animal(0);
		for (int i = 0; i < 2 + pick(2, 3); i++) {
			plan.dwellers.put(new BlockPos(2 + i % (w - 4), 1, 2 + i % 2), kind);
		}
	}

	/** Planks out over the water, for boats and fish. The land is at the front. */
	void dock() {
		int far = 9 + pick(0, 4);
		for (int z = 0; z <= far; z++) {
			for (int x = -1; x <= 1; x++) {
				plan.set(x, 0, z, plan.roll(x, 0, z, 5) < 0.08 ? HousePlan.slab(style.plankSlab(), true) : style.planks().defaultBlockState());
			}
			if (z % 4 == 1) {
				for (int x : new int[] {-2, 2}) {
					plan.set(x, 0, z, style.trim().log());
					plan.set(x, 1, z, style.fence());
					plan.piles.put(new BlockPos(x, 0, z), style.trim().log().defaultBlockState());
				}
			}
		}
		for (int x = -4; x <= 4; x++) {
			for (int z = far - 2; z <= far; z++) {
				plan.set(x, 0, z, style.planks());
			}
		}
		for (int x : new int[] {-4, 4}) {
			for (int z : new int[] {far - 2, far}) {
				plan.set(x, 0, z, style.trim().log());
				plan.piles.put(new BlockPos(x, 0, z), style.trim().log().defaultBlockState());
				plan.set(x, 1, z, style.fence());
			}
		}
		plan.set(-4, 2, far, Blocks.LANTERN);
		plan.set(4, 2, far - 2, Blocks.LANTERN);
		plan.set(3, 1, far, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
		treasure(2, 1, far, Direction.NORTH, "pantry");
		// Fish hung up to dry.
		for (int x : new int[] {-3, -1}) {
			plan.set(x, 1, far, style.fence());
			plan.set(x, 2, far, style.fence());
		}
		plan.set(-2, 2, far, HousePlan.slab(style.plankSlab(), true));
		plan.dwellers.put(new BlockPos(4, 0, far - 6), EntityTypes.OAK_BOAT);
	}

	/** Stands across the street where it leaves a town. The street runs along z. */
	void gate() {
		if (style.form() == Form.JAPAN) {
			torii(0, 0, 3, 1);
			return;
		}
		if (style.form() == Form.CHINA) {
			moonlessArch();
			return;
		}
		boolean stone = style.form() == Form.STONE || style.form() == Form.TIMBER || style.form() == Form.PLASTER || style.form().flat() || style.form() == Form.ICE;
		for (int side : new int[] {-3, 3}) {
			for (int dx = 0; dx <= 1; dx++) {
				int x = side < 0 ? side - dx : side + dx;
				for (int z = 0; z <= 1; z++) {
					plan.foot(x, z);
					for (int y = 0; y <= 6; y++) {
						if (stone || y < 2 || dx == 0) {
							plan.set(x, y, z, y == 0 || y < 2 && !stone ? style.foot().at(plan.patch(x, y, z, 1)) : stone ? style.lower().at(plan.patch(x, y, z, 3)) : style.trim().log().defaultBlockState());
						}
					}
				}
			}
			plan.set(side, 4, -1, style.fence());
			plan.set(side, 3, -1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
		for (int z = 0; z <= 1; z++) {
			plan.set(-2, 5, z, HousePlan.stair(stone ? style.lintel() : style.vergeStairs(), Direction.WEST, true));
			plan.set(2, 5, z, HousePlan.stair(stone ? style.lintel() : style.vergeStairs(), Direction.EAST, true));
			for (int x = -2; x <= 2; x++) {
				plan.set(x, 6, z, stone ? style.lower().at(plan.patch(x, 6, z, 3)) : log(style.beam(), Direction.Axis.X));
			}
		}
		if (style.form().flat() || style.form().round()) {
			for (int x = -4; x <= 4; x++) {
				for (int z = 0; z <= 1; z++) {
					plan.set(x, 7, z, x % 2 == 0 ? style.lower().at(0.3) : HousePlan.slab(style.lintelSlab(), false));
				}
			}
		} else {
			Box box = new Box(-4, 0, 4, 1);
			for (int x = box.x0() - 1; x <= box.x1() + 1; x++) {
				Block stairs = style.tiles().turf() || Math.abs(x) == 5 ? style.vergeStairs() : style.roofStairs()[0];
				plan.set(x, 7, -1, HousePlan.stair(stairs, Direction.SOUTH, false));
				plan.set(x, 7, 2, HousePlan.stair(stairs, Direction.NORTH, false));
				plan.set(x, 7, 0, style.verge());
				plan.set(x, 7, 1, style.verge());
				plan.set(x, 8, 0, HousePlan.stair(stairs, Direction.SOUTH, false));
				plan.set(x, 8, 1, HousePlan.stair(stairs, Direction.NORTH, false));
			}
		}
	}

	/** Four red posts under three little roofs. */
	private void moonlessArch() {
		for (int x : new int[] {-5, -3, 3, 5}) {
			int high = Math.abs(x) == 5 ? 5 : 7;
			plan.foot(x, 0);
			plan.set(x, 0, 0, style.foot().at(0.5));
			plan.set(x, 1, 0, style.foot().at(0.8));
			for (int y = 2; y <= high; y++) {
				plan.set(x, y, 0, style.trim().stripped());
			}
		}
		for (int x = -5; x <= 5; x++) {
			boolean middle = Math.abs(x) <= 3;
			int y = middle ? 7 : 5;
			plan.set(x, y, 0, log(style.trim().stripped(), Direction.Axis.X));
			if (middle && Math.abs(x) < 3) {
				plan.set(x, 6, 0, x == 0 ? Blocks.GILDED_BLACKSTONE : Blocks.DYED_TERRACOTTA.pick(style.color2()));
			}
		}
		for (int x = -7; x <= 7; x++) {
			boolean middle = Math.abs(x) <= 4;
			int y = middle ? 8 : 6;
			if (!middle && plan.get(x, y, 0) != null) {
				continue;
			}
			boolean tip = Math.abs(x) == 4 || Math.abs(x) == 7;
			plan.set(x, y, 0, style.roof().at(0.3));
			plan.set(x, y + 1, 0, HousePlan.slab(style.roofSlabs()[0], false));
			for (int side : new int[] {-1, 1}) {
				plan.set(x, y + (tip ? 1 : 0), side, tip ? HousePlan.slab(style.roofSlabs()[0], false) : HousePlan.stair(style.roofStairs()[0], side < 0 ? Direction.SOUTH : Direction.NORTH, false));
			}
		}
		for (int x : new int[] {-2, 2}) {
			plan.set(x, 5, 0, Blocks.IRON_CHAIN);
			plan.set(x, 4, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
	}

	// ---------------------------------------------------------------- what only this village has

	void touch() {
		switch (style.touch()) {
			case WINDMILL -> windmill();
			case BEEHIVES -> bees();
			case GREENHOUSE -> greenhouse();
			case HOT_SPRING -> hotSpring();
			case SAWMILL -> sawmill();
			case TORII -> pondGarden(true);
			case MOON_GATE -> pondGarden(false);
			case VINEYARD -> vineyard();
			case KILN -> kiln();
			case BAZAAR -> bazaar();
			case FISH_RACKS -> racks();
			case LOOKOUT -> treehouse();
			case STANDING_STONES -> stones();
			case ICE_CARVING -> carving();
			case QUARRY -> quarry();
			case MUSHROOM_BED -> mushrooms();
			case LAVA_FORGE -> lava();
			case CRYSTAL_GARDEN -> crystals();
			case BONFIRE -> bonfire();
			case ORCHARD -> orchard();
		}
	}

	/** A round mill with four sails that face the street. */
	private void windmill() {
		int c = 5, top = 11;
		for (int y = 0; y <= top; y++) {
			double r = 4.2 - y * 0.14;
			for (int dx = -5; dx <= 5; dx++) {
				for (int dz = -5; dz <= 5; dz++) {
					double far = Math.hypot(dx, dz);
					if (far <= r + 0.3) {
						boolean wall = far > r - 0.75;
						if (y == 0) {
							plan.foot(c + dx, c + dz);
						}
						plan.set(c + dx, y, c + dz, wall ? y < 4 ? style.lower().at(plan.patch(dx, y, dz, 3)) : style.upper().at(plan.patch(dx, y, dz, 3))
							: y == 0 || y == 6 ? style.planks().defaultBlockState() : Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
		if (style.tiles().turf()) {
			pyramid(new Box(2, 2, 8, 8), top + 1);
		} else {
			cone(c, c, 4, top + 1, false);
		}
		door(c, 1, Direction.NORTH);
		plan.set(c, 1, 2, Blocks.AIR);
		plan.set(c, 2, 2, Blocks.AIR);
		lampBy(c + 1, 2, 1, Direction.NORTH);
		ladder(c, 8, 1, 7);
		// The wall leans in, so further up the ladder has a rib of its own to hang on.
		for (int y = 1; y <= 7; y++) {
			plan.set(c, y, 9, (y < 4 ? style.lower() : style.upper()).at(plan.patch(0, y, 4, 3)));
		}
		plan.set(c, 8, 9, HousePlan.stair(style.lintel(), Direction.NORTH, false));
		// The millstone in the middle, on the shaft that the sails turn.
		plan.set(c, 1, c, style.foot().at(0.5));
		plan.set(c, 2, c, HousePlan.slab(style.lintelSlab(), false).setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
		for (int y = 3; y <= 5; y++) {
			plan.set(c, y, c, style.fence());
		}
		// Straw piled up on one side, what was ground on the other.
		for (int[] bale : new int[][] {{-3, 1, 0}, {-3, 1, 1}, {-2, 1, 1}, {-2, 1, 2}, {-1, 1, 3}, {-3, 2, 1}, {-2, 2, 2}}) {
			plan.set(c + bale[0], bale[1], c + bale[2], bale[2] == 1 && bale[1] == 1 ? log(Blocks.HAY_BLOCK, Direction.Axis.X) : Blocks.HAY_BLOCK.defaultBlockState());
		}
		treasure(c + 3, 1, c + 1, Direction.WEST, "pantry");
		plan.set(c + 3, 1, c, Blocks.DECORATED_POT);
		plan.set(c + 2, 1, c + 2, Blocks.DECORATED_POT);
		for (int side : new int[] {1, 9}) {
			plan.set(side, 5, c, style.glass());
		}
		// The sails, one block before the wall.
		int hub = 10, z = 0;
		plan.set(c, hub, 2, log(style.trim().log(), Direction.Axis.Z));
		plan.set(c, hub, 1, log(style.trim().log(), Direction.Axis.Z));
		plan.set(c, hub, z, log(style.trim().log(), Direction.Axis.Z));
		for (int arm = 0; arm < 4; arm++) {
			int ax = new int[] {1, 1, -1, -1}[arm], ay = new int[] {1, -1, -1, 1}[arm];
			for (int i = 1; i <= 6; i++) {
				plan.set(c + ax * i, hub + ay * i, z, style.fence());
				if (i > 1) {
					plan.set(c + ax * (i - 1), hub + ay * i, z, arm % 2 == 0 ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE) : style.wool());
				}
			}
		}
	}

	private static final Block[] FLOWERS = {Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.DANDELION, Blocks.AZURE_BLUET};

	private void bees() {
		for (int x = 0; x <= 10; x++) {
			for (int z = 0; z <= 8; z++) {
				boolean path = x == 5 || z == 4;
				ground(x, z, path ? Blocks.GRAVEL.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
				if (!path && plan.roll(x, 1, z, 40) < 0.75) {
					plan.set(x, 1, z, FLOWERS[(int) (plan.patch(x / 2, 1, z / 2, 41) * FLOWERS.length)]);
				}
				if ((x == 0 || x == 10 || z == 0 || z == 8) && !path) {
					plan.set(x, 1, z, style.fence());
				}
			}
		}
		for (int x : new int[] {2, 4, 6, 8}) {
			plan.set(x, 1, 7, style.fence());
			plan.set(x, 2, 7, (x % 4 == 0 ? Blocks.BEE_NEST : Blocks.BEEHIVE).defaultBlockState().setValue(BeehiveBlock.FACING, Direction.NORTH).setValue(BeehiveBlock.HONEY_LEVEL, x % 4 == 0 ? 5 : 3));
			plan.set(x, 3, 7, HousePlan.slab(style.tiles().turf() ? style.vergeSlab() : style.roofSlabs()[0], false));
		}
		plan.dwellers.put(new BlockPos(3, 2, 5), EntityTypes.BEE);
		plan.dwellers.put(new BlockPos(7, 2, 5), EntityTypes.BEE);
		plan.set(5, 1, 7, HousePlan.stair(style.plankStairs(), Direction.SOUTH, false));
	}

	/** Glass walls keep summer inside. */
	private void greenhouse() {
		Box box = new Box(0, 0, 8, 10);
		for (int x = 0; x <= 8; x++) {
			for (int z = 0; z <= 10; z++) {
				boolean wall = !box.inside(x, z);
				plan.foot(x, z);
				plan.set(x, -1, z, Blocks.DIRT);
				plan.set(x, 0, z, wall ? style.foot().at(plan.patch(x, 0, z, 1)) : x == 4 ? Blocks.GRAVEL.defaultBlockState() : x == 2 || x == 6 ? Blocks.WATER.defaultBlockState()
					: Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7));
				int roof = 4 + Math.min(x, 8 - x) / 2;
				for (int y = 1; y <= roof; y++) {
					boolean frame = z % 5 == 0 && (wall || y == roof) || (x == 0 || x == 8) && y == 1 || x == 4 && y == roof;
					plan.set(x, y, z, frame ? log(style.trim().stripped(), y == roof && x == 4 ? Direction.Axis.Z : y == 1 ? Direction.Axis.Z : Direction.Axis.Y)
						: wall && (y > 1 || x == 0 || x == 8) || y == roof || wall ? Blocks.GLASS.defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
				if (!wall && x != 4 && x != 2 && x != 6) {
					Block crop = x < 4 ? Blocks.CARROTS : Blocks.BEETROOTS;
					plan.set(x, 1, z, grown(z < 5 ? crop : Blocks.WHEAT, plan.patch(x, 1, z, 41)));
				}
			}
		}
		door(4, 0, Direction.NORTH);
		plan.set(4, 1, 9, Blocks.COMPOSTER);
		hang(4, 5, 5);
	}

	/** Warm water between stones, with a bench and a screen. */
	private void hotSpring() {
		for (int x = -5; x <= 5; x++) {
			for (int z = -4; z <= 6; z++) {
				double far = Math.hypot(x / 1.1, (z - 1)) + plan.roll(x, 0, z, 40) * 0.7;
				if (far < 3.1) {
					ground(x, z, Blocks.WATER.defaultBlockState());
					plan.set(x, -1, z, far < 1.6 ? Blocks.MAGMA_BLOCK.defaultBlockState() : style.foot().at(plan.patch(x, 0, z, 1)));
					plan.set(x, -1, z, style.foot().at(plan.patch(x, 0, z, 1)));
				} else if (far < 4.4) {
					ground(x, z, style.foot().at(plan.patch(x, 0, z, 1)));
					if (plan.roll(x, 1, z, 42) < 0.35) {
						plan.set(x, 1, z, HousePlan.slab(style.lintelSlab(), false));
					} else if (plan.roll(x, 1, z, 42) > 0.85) {
						plan.set(x, 1, z, style.foot().at(0.3));
					}
				} else if (far < 5.4) {
					ground(x, z, Blocks.GRAVEL.defaultBlockState());
				}
			}
		}
		// Steam.
		plan.set(0, -1, 1, Blocks.HAY_BLOCK);
		plan.set(0, 0, 1, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true));
		for (int x = -4; x <= 4; x++) {
			ground(x, 6, style.foot().at(0.5));
			plan.set(x, 1, 6, x % 4 == 0 ? style.trim().log() : style.fence());
			plan.set(x, 2, 6, x % 4 == 0 ? style.trim().log().defaultBlockState() : HousePlan.shutter(style.trapdoor(), Direction.NORTH));
		}
		for (int x = -4; x <= 4; x += 8) {
			plan.set(x, 3, 6, Blocks.LANTERN);
		}
		plan.set(0, 0, -3, HousePlan.slab(style.lintelSlab(), false));
		plan.set(0, 1, -3, Blocks.AIR);
	}

	private void sawmill() {
		int w = 11, d = 7;
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				ground(x, z, (plan.patch(x, 0, z, 4) < 0.6 ? Blocks.COARSE_DIRT : Blocks.PODZOL).defaultBlockState());
				if (x < 7) {
					plan.set(x, 5, z, Blocks.AIR);
				}
			}
		}
		for (int x : new int[] {0, 3, 6}) {
			for (int z : new int[] {0, d - 1}) {
				for (int y = 0; y <= 3; y++) {
					plan.set(x, y, z, style.trim().log());
				}
			}
		}
		roofs.add(new Roof(new Box(0, 0, 6, d - 1), 4, true, true, true));
		for (int x = 0; x <= 6; x++) {
			plan.set(x, 4, 0, log(style.beam(), Direction.Axis.X));
			plan.set(x, 4, d - 1, log(style.beam(), Direction.Axis.X));
		}
		roof();
		// The trunk that is being sawn.
		for (int x = 1; x <= 5; x++) {
			plan.set(x, 1, 3, x == 3 ? facing(Blocks.STONECUTTER, Direction.EAST) : log(x < 3 ? style.wood().log() : style.wood().stripped(), Direction.Axis.X));
		}
		plan.set(3, 1, 3, HousePlan.slab(Blocks.SMOOTH_STONE_SLAB, true));
		plan.set(3, 2, 3, Blocks.IRON_BARS);
		for (int y = 1; y <= 2; y++) {
			plan.set(1, y, 5, style.planks());
			plan.set(2, y, 5, HousePlan.slab(style.plankSlab(), y == 1));
		}
		// Trunks piled up outside.
		for (int z = 0; z < 5; z++) {
			for (int x = 8; x <= 10; x++) {
				plan.set(x, 1, z + 1, log(style.wood().log(), Direction.Axis.Z));
				if (x < 10) {
					plan.set(x, 2, z + 1, z < 4 ? log(style.wood().log(), Direction.Axis.Z) : Blocks.AIR.defaultBlockState());
				}
			}
		}
		plan.set(9, 3, 2, log(style.wood().stripped(), Direction.Axis.Z));
		plan.set(9, 3, 3, log(style.wood().stripped(), Direction.Axis.Z));
		treasure(5, 1, 5, Direction.NORTH, "workshop");
		hang(3, 3, 5);
		plan.set(3, 4, 5, log(style.beam(), Direction.Axis.X));
	}

	/** A pond with a bridge, a tree and raked gravel. */
	private void pondGarden(boolean japan) {
		int w = 13, d = 11;
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				double pond = Math.hypot((x - 7.5) / 4.2, (z - 6.0) / 2.9) + plan.roll(x, 0, z, 40) * 0.12;
				boolean edge = x == 0 || x == w - 1 || z == 0 || z == d - 1;
				ground(x, z, pond < 1 ? Blocks.WATER.defaultBlockState() : pond < 1.25 ? style.foot().at(plan.patch(x, 0, z, 1)) : japan && x < 5 ? Blocks.GRAVEL.defaultBlockState()
					: Blocks.MOSS_BLOCK.defaultBlockState());
				if (pond < 1) {
					plan.set(x, -1, z, plan.roll(x, 0, z, 44) < 0.4 ? Blocks.CLAY : Blocks.GRAVEL);
					if (plan.roll(x, 1, z, 45) < 0.12) {
						plan.set(x, 1, z, Blocks.LILY_PAD);
					}
				} else if (edge) {
					if (japan) {
						plan.set(x, 1, z, z == 0 && Math.abs(x - 3) < 2 ? Blocks.AIR.defaultBlockState() : Blocks.BAMBOO_FENCE.defaultBlockState());
					} else {
						for (int y = 0; y <= 2; y++) {
							plan.set(x, y, z, y == 0 ? style.foot().at(0.5) : style.upper().at(plan.patch(x, y, z, 3)));
						}
						plan.set(x, 3, z, HousePlan.slab(style.roofSlabs()[0], false));
					}
				} else if (pond >= 1.25 && !(japan && x < 5) && plan.roll(x, 1, z, 46) < 0.25) {
					plan.set(x, 1, z, plan.roll(x, 1, z, 47) < 0.4 ? Blocks.FERN : plan.roll(x, 1, z, 47) < 0.7 ? Blocks.AZALEA : Blocks.PINK_PETALS);
				}
			}
		}
		// A humped bridge.
		for (int z = 2; z <= 10; z++) {
			int y = z == 2 || z == 10 ? 1 : 1;
			boolean rise = z == 3 || z == 9;
			if (z < 3 || z > 9) {
				continue;
			}
			plan.set(8, y, z, rise ? HousePlan.stair(style.trim().stairs(), z == 3 ? Direction.SOUTH : Direction.NORTH, false) : HousePlan.slab(style.trim().slab(), true));
			if (!rise) {
				for (int x : new int[] {7, 9}) {
					plan.set(x, 1, z, HousePlan.slab(style.trim().slab(), true));
					plan.set(x, 2, z, style.fence());
				}
			}
		}
		if (japan) {
			for (int[] rock : new int[][] {{2, 4}, {3, 7}}) {
				plan.set(rock[0], 1, rock[1], Blocks.MOSSY_COBBLESTONE);
				plan.set(rock[0] + 1, 1, rock[1], HousePlan.slab(Blocks.MOSSY_COBBLESTONE_SLAB, false));
			}
			tree(11, 9, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 4);
			torii(3, 0);
			stoneLantern(5, 0, 2);
		} else {
			moonGate(4, 0);
			tree(11, 9, Blocks.JUNGLE_LOG, Blocks.AZALEA_LEAVES, 4);
			stoneLantern(2, 0, 8);
		}
	}

	private void tree(int x, int z, Block trunk, Block leaves, int high) {
		plan.set(x, 0, z, Blocks.GRASS_BLOCK);
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				for (int dy = -1; dy <= 1; dy++) {
					if (Math.abs(dx) + Math.abs(dz) + Math.abs(dy) * 1.5 < 3.3 - plan.roll(x + dx, dy, z + dz, 48) * 0.8) {
						plan.add(x + dx, high + dy, z + dz, leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true).setValue(LeavesBlock.DISTANCE, 1));
					}
				}
			}
		}
		for (int y = 1; y <= high; y++) {
			plan.set(x, y, z, trunk);
		}
	}

	/** Vines on frames, and a tub to tread the grapes. */
	private void vineyard() {
		for (int x = 0; x <= 12; x++) {
			for (int z = 0; z <= 9; z++) {
				boolean row = x % 3 == 0 && x < 10 && z > 0;
				ground(x, z, (row ? Blocks.ROOTED_DIRT : plan.patch(x, 0, z, 4) < 0.5 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK).defaultBlockState());
				if (row) {
					plan.set(x, 1, z, z % 3 == 0 ? style.wood().fence() : Blocks.FLOWERING_AZALEA_LEAVES);
					plan.set(x, 2, z, (plan.roll(x, 2, z, 40) < 0.3 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
					if (z % 3 != 0) {
						plan.set(x, 1, z, Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
					}
				}
			}
		}
		for (int dx = 0; dx <= 2; dx++) {
			for (int dz = 0; dz <= 2; dz++) {
				boolean rim = dx != 1 || dz != 1;
				plan.set(10 + dx, 1, 5 + dz, rim ? HousePlan.shutter(style.wood().trapdoor(), dx == 0 ? Direction.WEST : dx == 2 ? Direction.EAST : dz == 0 ? Direction.NORTH : Direction.SOUTH)
					: Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.PURPLE).defaultBlockState());
			}
		}
		for (int z = 1; z <= 2; z++) {
			plan.set(12, 1, z, log(style.wood().stripped(), Direction.Axis.X));
			plan.set(11, 1, z, log(style.wood().stripped(), Direction.Axis.X));
		}
		plan.set(11, 2, 1, log(style.wood().stripped(), Direction.Axis.X));
		treasure(12, 1, 3, Direction.WEST, "pantry");
	}

	/** Two ovens for pots, and the pots. */
	private void kiln() {
		ground(0, 0, 12, 8, Blocks.PACKED_MUD);
		for (int cx : new int[] {3, 9}) {
			dome(cx, 5, 2.5, 1, style.lower());
			for (int y = 3; y <= 5; y++) {
				plan.set(cx, y, 5, y == 5 ? Blocks.CAMPFIRE.defaultBlockState() : style.chimneyWall().defaultBlockState());
			}
			plan.set(cx, 4, 5, style.lower().at(0.5));
			plan.set(cx, 1, 3, Blocks.AIR);
			plan.set(cx, 1, 4, facing(Blocks.FURNACE, Direction.NORTH));
			plan.set(cx, 2, 3, HousePlan.stair(style.lintel(), Direction.SOUTH, true));
		}
		for (int[] pot : new int[][] {{0, 1}, {1, 1}, {6, 5}, {6, 6}, {11, 1}, {12, 2}, {12, 1}, {6, 7}}) {
			plan.set(pot[0], 1, pot[1], plan.roll(pot[0], 1, pot[1], 41) < 0.6 ? Blocks.DECORATED_POT.defaultBlockState() : Blocks.DYED_TERRACOTTA.pick(style.color()).defaultBlockState());
		}
		plan.set(6, 1, 1, Blocks.CLAY);
		plan.set(5, 1, 1, Blocks.CLAY);
		treasure(6, 1, 8, Direction.NORTH, "workshop");
	}

	/** Cloth from pole to pole over rugs and wares. */
	private void bazaar() {
		int w = 13, d = 9;
		for (int x = 0; x < w; x++) {
			for (int z = 0; z < d; z++) {
				ground(x, z, style.paving().at(plan.patch(x, 0, z, 4)));
				int bay = x / 4 + z / 4 * 3;
				if (x % 4 != 0 || z % 4 != 0) {
					Block cloth = Blocks.WOOL_SLAB.pick(bay % 3 == 0 ? style.color() : bay % 3 == 1 ? style.color2() : net.minecraft.world.item.DyeColor.WHITE);
					boolean sag = x % 4 == 2 && z % 4 == 2;
					plan.set(x, 4, z, HousePlan.slab(cloth, !sag));
					plan.add(x, 1, z, x % 4 == 2 && z % 4 == 3 ? Blocks.DECORATED_POT.defaultBlockState() : x % 4 != 0 && z % 4 == 1 ? Blocks.CARPET.pick(bay % 2 == 0 ? style.color2() : style.color()).defaultBlockState()
						: Blocks.AIR.defaultBlockState());
				} else {
					for (int y = 1; y <= 4; y++) {
						plan.set(x, y, z, style.fence());
					}
				}
			}
		}
		plan.set(2, 1, 6, Blocks.MELON);
		plan.set(3, 1, 6, Blocks.HAY_BLOCK);
		plan.set(6, 1, 6, style.wool());
		plan.set(7, 1, 6, Blocks.WOOL.pick(style.color2()));
		plan.set(10, 1, 6, Blocks.COPPER_BLOCK.weathering().pick(net.minecraft.world.level.block.WeatheringCopper.WeatherState.UNAFFECTED));
		treasure(11, 1, 6, Direction.NORTH, "workshop");
		for (int x = 2; x < w; x += 4) {
			hang(x, 3, 4);
			plan.set(x, 4, 4, Blocks.WOOL.pick(style.color()));
		}
		plan.dwellers.put(new BlockPos(6, 1, 3), EntityTypes.VILLAGER);
	}

	/** Nets and fish in the wind. */
	private void racks() {
		ground(0, 0, 10, 6, Blocks.COARSE_DIRT);
		for (int z : new int[] {1, 4}) {
			for (int x = 1; x <= 9; x++) {
				if (x % 4 == 1) {
					for (int y = 1; y <= 3; y++) {
						plan.set(x, y, z, style.fence());
					}
				} else {
					plan.set(x, 3, z, style.fence());
					plan.set(x, 2, z, x % 4 == 2 ? Blocks.DRIED_KELP_BLOCK : x % 4 == 3 ? Blocks.COBWEB : Blocks.AIR);
				}
			}
		}
		plan.set(0, 1, 6, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
		treasure(1, 1, 6, Direction.NORTH, "pantry");
		// A boat turned over to mend it.
		for (int x = 5; x <= 8; x++) {
			plan.set(x, 1, 6, x == 5 ? HousePlan.stair(style.plankStairs(), Direction.EAST, false) : x == 8 ? HousePlan.stair(style.plankStairs(), Direction.WEST, false) : style.planks().defaultBlockState());
		}
	}

	/** A deck in the crown of a tree. */
	private void treehouse() {
		Block log = style.wood().log();
		int c = 4, deck = 9;
		for (int y = 0; y <= deck + 7; y++) {
			for (int dx = 0; dx <= 1; dx++) {
				for (int dz = 0; dz <= 1; dz++) {
					plan.set(c + dx, y, c + dz, log);
					plan.foot(c + dx, c + dz);
				}
			}
		}
		for (int x = 0; x <= 9; x++) {
			for (int z = 0; z <= 9; z++) {
				if (x < c || x > c + 1 || z < c || z > c + 1) {
					plan.set(x, deck, z, style.planks());
				}
				boolean edge = x == 0 || x == 9 || z == 0 || z == 9;
				if (edge) {
					plan.set(x, deck + 1, z, style.fence());
					if ((x == 0 || x == 9) && (z == 0 || z == 9)) {
						plan.set(x, deck + 2, z, Blocks.LANTERN);
					}
				}
			}
		}
		for (int[] beam : new int[][] {{3, 4}, {6, 5}}) {
			for (int i = 0; i <= 2; i++) {
				int x = beam[0] < c ? beam[0] - i : beam[0] + i;
				plan.set(x, deck - 1, beam[1], log(log, Direction.Axis.X));
			}
		}
		for (int dx = -5; dx <= 6; dx++) {
			for (int dz = -5; dz <= 6; dz++) {
				for (int dy = -3; dy <= 3; dy++) {
					double far = Math.sqrt((dx - 0.5) * (dx - 0.5) + (dz - 0.5) * (dz - 0.5) + dy * dy * 4) + plan.roll(dx, dy, dz, 49);
					if (far < 5.6) {
						plan.add(c + dx, deck + 7 + dy, c + dz, Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true).setValue(LeavesBlock.DISTANCE, 1));
					}
				}
			}
		}
		for (int y = 1; y <= deck; y++) {
			plan.set(c, y, c - 1, Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.NORTH));
		}
		treasure(8, deck + 1, 8, Direction.NORTH, "workshop");
		plan.set(7, deck + 1, 8, Blocks.HAY_BLOCK);
	}

	/** Old stones in a ring. Nobody knows who put them up. */
	private void stones() {
		int c = 6;
		for (int x = 0; x <= 12; x++) {
			for (int z = 0; z <= 12; z++) {
				double far = Math.hypot(x - c, z - c);
				if (far < 6.4) {
					ground(x, z, (far < 1.6 ? Blocks.CHISELED_STONE_BRICKS : plan.patch(x, 0, z, 4) < 0.25 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState());
				}
			}
		}
		for (int i = 0; i < 9; i++) {
			double turn = Math.PI * 2 * i / 9;
			int x = (int) Math.round(c + Math.cos(turn) * 5), z = (int) Math.round(c + Math.sin(turn) * 5), high = i == 4 ? 1 : 2 + pick(100 + i, 3);
			for (int y = 0; y <= high; y++) {
				plan.set(x, y, z, HouseStyle.Mix.of("stone 40 mossy_cobblestone 25 andesite 25 tuff 10").at(plan.patch(x, y, z, 3)));
			}
			if (i % 3 == 0) {
				plan.set(x, high + 1, z, HousePlan.slab(Blocks.STONE_SLAB, false));
			}
		}
		plan.set(c, 1, c, Blocks.MOSSY_COBBLESTONE);
		plan.set(c, 2, c, Blocks.SOUL_CAMPFIRE);
	}

	/** Figures cut from ice, lit from inside. */
	private void carving() {
		ground(0, 0, 10, 8, Blocks.SNOW_BLOCK);
		for (int cx : new int[] {2, 8}) {
			for (int y = 1; y <= 5; y++) {
				int r = y == 1 ? 1 : 0;
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						plan.set(cx + dx, y, 4 + dz, y == 1 ? Blocks.PACKED_ICE : y == 3 ? Blocks.SEA_LANTERN : Blocks.BLUE_ICE);
					}
				}
			}
			plan.set(cx, 6, 4, Blocks.PACKED_ICE_BRICK_WALL);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				plan.set(cx + side.getStepX(), 4, 4 + side.getStepZ(), HousePlan.stair(Blocks.PACKED_ICE_BRICK_STAIRS, side.getOpposite(), true));
			}
		}
		// A bear, more or less.
		plan.set(5, 1, 6, Blocks.PACKED_ICE);
		plan.set(5, 1, 4, Blocks.PACKED_ICE);
		for (int z = 4; z <= 6; z++) {
			plan.set(5, 2, z, Blocks.PACKED_ICE);
			plan.set(5, 3, z, z == 6 ? HousePlan.slab(Blocks.PACKED_ICE_BRICK_SLAB, false) : Blocks.PACKED_ICE.defaultBlockState());
		}
		plan.set(5, 3, 3, Blocks.SNOW_BRICKS);
		plan.set(5, 2, 3, HousePlan.stair(Blocks.SNOW_BRICK_STAIRS, Direction.SOUTH, true));
	}

	/** A pit with cut blocks and a crane. */
	private void quarry() {
		for (int x = 0; x <= 10; x++) {
			for (int z = 0; z <= 8; z++) {
				int deep = x < 2 || x > 8 || z < 2 || z > 7 ? 0 : x < 4 || z < 4 ? 1 : 2;
				plan.foot(x, z);
				for (int y = -3; y <= 2; y++) {
					plan.set(x, y, z, y <= -deep ? style.lower().at(plan.patch(x, y, z, 3)) : Blocks.AIR.defaultBlockState());
				}
			}
		}
		for (int y = 1; y <= 5; y++) {
			plan.set(1, y, 1, style.trim().log());
		}
		for (int i = 1; i <= 4; i++) {
			plan.set(1 + i, 5, 1 + i, style.trim().log());
			plan.set(i, 5, 1 + i, style.fence());
		}
		plan.set(5, 4, 5, Blocks.IRON_CHAIN);
		plan.set(5, 3, 5, Blocks.IRON_CHAIN);
		plan.set(5, 2, 5, Blocks.IRON_CHAIN);
		plan.set(5, 1, 5, style.lintelSlab() == null ? style.lower().at(0.5) : style.lower().at(0.5));
		for (int[] block : new int[][] {{9, 1}, {9, 2}, {10, 1}, {10, 6}, {0, 7}}) {
			plan.set(block[0], 1, block[1], style.lower().at(plan.roll(block[0], 1, block[1], 3)));
		}
		plan.set(9, 2, 1, style.lower().at(0.6));
		treasure(10, 1, 4, Direction.WEST, "workshop");
	}

	private void mushrooms() {
		ground(0, 0, 10, 8, Blocks.PODZOL);
		for (int x = 0; x <= 10; x++) {
			for (int z = 0; z <= 8; z++) {
				boolean bed = x % 4 != 3 && z > 0 && z < 8 && x < 11;
				if (bed) {
					plan.set(x, 0, z, Blocks.MYCELIUM);
					if (plan.roll(x, 1, z, 40) < 0.55) {
						plan.set(x, 1, z, x / 4 % 2 == 0 ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM);
					}
				}
				if (x % 4 != 3) {
					plan.set(x, 4, z, HousePlan.slab(Blocks.WOOL_SLAB.pick(z % 2 == 0 ? style.color() : style.color2()), false));
				}
			}
		}
		for (int x : new int[] {0, 2, 4, 6, 8, 10}) {
			for (int z : new int[] {0, 8}) {
				for (int y = 1; y <= 3; y++) {
					plan.set(x, y, z, style.fence());
				}
			}
		}
		plan.set(3, 1, 8, Blocks.SHROOMLIGHT);
		plan.set(7, 1, 8, Blocks.SHROOMLIGHT);
	}

	/** Heat from below, used for iron. */
	private void lava() {
		ground(0, 0, 8, 8, Blocks.POLISHED_BLACKSTONE);
		for (int x = 2; x <= 6; x++) {
			for (int z = 3; z <= 7; z++) {
				boolean rim = x == 2 || x == 6 || z == 3 || z == 7;
				plan.set(x, 0, z, Blocks.BLACKSTONE);
				plan.set(x, 1, z, rim ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.LAVA);
				if (rim && (x == 2 || x == 6) && (z == 3 || z == 7)) {
					for (int y = 2; y <= 4; y++) {
						plan.set(x, y, z, Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
					}
				}
			}
		}
		for (int x = 1; x <= 7; x++) {
			for (int z = 2; z <= 8; z++) {
				boolean out = x == 1 || x == 7 || z == 2 || z == 8;
				Direction in = z == 2 ? Direction.SOUTH : z == 8 ? Direction.NORTH : x == 1 ? Direction.EAST : Direction.WEST;
				if (out) {
					plan.set(x, 5, z, HousePlan.stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, in, false));
				} else if (x == 2 || x == 6 || z == 3 || z == 7) {
					plan.set(x, 5, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
					plan.set(x, 6, z, HousePlan.stair(Blocks.BLACKSTONE_STAIRS, z == 3 ? Direction.SOUTH : z == 7 ? Direction.NORTH : x == 2 ? Direction.EAST : Direction.WEST, false));
				}
			}
		}
		plan.set(4, 1, 2, Blocks.ANVIL);
		plan.set(1, 1, 5, Blocks.SMITHING_TABLE);
		treasure(7, 1, 1, Direction.NORTH, "smith");
	}

	/** Crystals grown in a bed of stones, glowing at night. */
	private void crystals() {
		int c = 5;
		for (int x = 0; x <= 10; x++) {
			for (int z = 0; z <= 10; z++) {
				double far = Math.hypot(x - c, z - c);
				if (far < 5.5) {
					ground(x, z, (far < 2.4 ? Blocks.CALCITE : far < 3.4 ? Blocks.SMOOTH_BASALT : Blocks.MOSS_BLOCK).defaultBlockState());
					if (far >= 3.4 && plan.roll(x, 1, z, 40) < 0.4) {
						plan.set(x, 1, z, plan.roll(x, 1, z, 41) < 0.5 ? Blocks.ALLIUM : Blocks.BLUE_ORCHID);
					}
				}
			}
		}
		for (int[] spike : new int[][] {{0, 0, 5}, {1, 0, 3}, {0, 1, 3}, {-1, 0, 2}, {0, -1, 2}, {1, 1, 1}, {-2, 1, 1}}) {
			for (int y = 1; y <= spike[2]; y++) {
				plan.set(c + spike[0], y, c + spike[1], y == 2 && spike[2] > 3 ? Blocks.SEA_LANTERN : Blocks.AMETHYST_BLOCK);
			}
			plan.set(c + spike[0], spike[2] + 1, c + spike[1], Blocks.AMETHYST_CLUSTER);
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			plan.set(c + side.getStepX() * 4, 1, c + side.getStepZ() * 4, HousePlan.stair(style.lintel(), side, false));
		}
	}

	/** Logs to sit on round a great fire. */
	private void bonfire() {
		int c = 6;
		for (int x = 0; x <= 12; x++) {
			for (int z = 0; z <= 12; z++) {
				double far = Math.hypot(x - c, z - c);
				if (far < 6.3) {
					ground(x, z, (far < 2.2 ? Blocks.TUFF : plan.patch(x, 0, z, 4) < 0.6 ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT).defaultBlockState());
				}
			}
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				plan.set(c + dx, 1, c + dz, dx == 0 && dz == 0 ? Blocks.HAY_BLOCK.defaultBlockState() : dx != 0 && dz != 0 ? style.foot().at(0.4) : Blocks.CAMPFIRE.defaultBlockState());
			}
		}
		plan.set(c, 2, c, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true));
		for (Direction side : Direction.Plane.HORIZONTAL) {
			for (int i = -1; i <= 1; i++) {
				Direction along = side.getClockWise();
				plan.set(c + side.getStepX() * 4 + along.getStepX() * i, 1, c + side.getStepZ() * 4 + along.getStepZ() * i, log(style.wood().stripped(), along.getAxis()));
			}
		}
		// Drums, and poles with cloth.
		for (int[] at : new int[][] {{2, 2}, {10, 2}, {2, 10}, {10, 10}}) {
			for (int y = 1; y <= 4; y++) {
				plan.set(at[0], y, at[1], style.fence());
			}
			plan.set(at[0], 5, at[1], Blocks.WOOL.pick(at[0] == at[1] ? style.color() : style.color2()));
		}
	}

	private void orchard() {
		ground(0, 0, 12, 10, Blocks.GRASS_BLOCK);
		boolean maple = style.name().equals("maple");
		for (int[] at : new int[][] {{2, 2}, {6, 3}, {10, 2}, {2, 7}, {6, 8}, {10, 7}}) {
			tree(at[0], at[1], maple ? Blocks.CHERRY_LOG : Blocks.OAK_LOG, maple ? Blocks.OAK_LEAVES : Blocks.FLOWERING_AZALEA_LEAVES, 4 + pick(at[0] * 3 + at[1], 2));
			plan.dwellers.remove(new BlockPos(at[0], 1, at[1]));
			if (maple) {
				// A tap in the trunk and a pot under it.
				plan.set(at[0], 1, at[1] - 1, Blocks.DECORATED_POT);
				plan.set(at[0], 2, at[1] - 1, Blocks.TRIPWIRE_HOOK.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
			}
		}
		for (int x = 0; x <= 12; x++) {
			for (int z : new int[] {0, 10}) {
				plan.set(x, 1, z, x == 6 && z == 0 ? style.trim().gate().defaultBlockState() : style.fence().defaultBlockState());
			}
		}
		for (int z = 1; z < 10; z++) {
			plan.set(0, 1, z, style.fence());
			plan.set(12, 1, z, style.fence());
		}
		plan.set(4, 1, 5, Blocks.HAY_BLOCK);
		treasure(8, 1, 5, Direction.NORTH, "pantry");
	}
}
