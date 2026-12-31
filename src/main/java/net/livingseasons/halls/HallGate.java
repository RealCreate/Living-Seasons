package net.livingseasons.halls;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** What can be seen of a hall from outside. The stairs go down in its middle, so every gate has a floor of 7 by 7 blocks around them. */
final class HallGate {
	private final HallPlan plan;
	private final HallStyle style;
	private final RandomSource random;

	HallGate(HallPlan plan, HallStyle style, RandomSource random) {
		this.plan = plan;
		this.style = style;
		this.random = random;
	}

	void draw() {
		// A firm floor, with a footing that the world makes longer where the ground falls away.
		for (int x = -7; x <= 7; x++) {
			for (int z = -7; z <= 7; z++) {
				if (Math.max(Math.abs(x), Math.abs(z)) >= 4 && Math.abs(x) + Math.abs(z) < 13) {
					plan.set(x, 0, z, style.floor(x, z));
					plan.set(x, -1, z, style.wall(0));
				}
			}
		}
		switch (plan.house) {
			case THORN -> keep();
			case CINDER -> forge();
			case HOLLOW -> chapel();
			case FROST -> spire();
			case CLOSED -> stones();
		}
		// Rail around the stairs, with the way in at the northwest.
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				if (Math.max(Math.abs(x), Math.abs(z)) == 4 && !(x <= -1 && z == -4) && !(z <= -2 && x == -4)) {
					plan.set(x, 1, z, style.rail());
				} else if (Math.max(Math.abs(x), Math.abs(z)) == 4) {
					plan.set(x, 0, z, style.trim());
				}
			}
		}
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				plan.set(x, 1, z, x == 0 && z == 0 ? style.carved() : style.slab(false));
			}
		}
		plan.set(0, 2, 0, style.brazier());
	}

	private void set(int x, int y, int z, BlockState state) {
		plan.set(x, y, z, state);
	}

	private void set(int x, int y, int z, Block block) {
		plan.set(x, y, z, block);
	}

	private boolean free(int x, int y, int z) {
		return plan.get(x, y, z) == null || plan.isAir(x, y, z);
	}

	/** Round walls of a tower, broken at the top, with openings to all four sides. */
	private void tower(double r, int high, int ruined, int doorHigh) {
		int reach = (int) Math.ceil(r) + 1;
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				double far = Math.hypot(x, z);
				if (far < r - 0.8 && far > 4) {
					for (int y = 1; y <= high; y++) {
						if (free(x, y, z)) {
							set(x, y, z, Blocks.AIR);
						}
					}
				}
				if (far < r - 0.8 || far > r + 0.7) {
					continue;
				}
				double a = Math.atan2(z, x);
				int top = high - (int) Math.round(ruined * (0.5 + 0.5 * Math.sin(a * 2 + style.seed % 7) + 0.25 * Math.sin(a * 5))) - random.nextInt(2);
				for (int y = -2; y <= top; y++) {
					boolean door = Math.min(Math.abs(x), Math.abs(z)) <= 1 && y > 0 && y <= (Math.min(Math.abs(x), Math.abs(z)) == 0 ? doorHigh : doorHigh - 1);
					boolean window = y >= 7 && y <= 8 && Math.floorMod(Math.round(a * 8 / Math.PI), 4) == 2;
					set(x, y, z, door ? Blocks.AIR.defaultBlockState() : window ? Blocks.IRON_BARS.defaultBlockState() : y == doorHigh + 1 && Math.min(Math.abs(x), Math.abs(z)) <= 1 ? style.carved() : style.wall(y));
				}
			}
		}
	}

	/** Thorn: the stump of a keep, and a tree that has grown out of it. */
	private void keep() {
		tower(8, 15, 8, 4);
		// Beams of a floor that is gone.
		for (int x = -7; x <= 7; x++) {
			for (int z : new int[]{-5, 5}) {
				if (Math.hypot(x, z) < 7.4 && random.nextFloat() < 0.85f) {
					set(x, 6, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
				}
			}
		}
		// The tree stands on the wall and leans over the stairs.
		double tx = 7.4, tz = 3.2;
		for (int y = -3; y <= 20; y++) {
			double k = y / 20.0, x = tx - 5 * k * k, z = tz - 2.4 * k, thick = 2 - 1.1 * k;
			for (int a = -2; a <= 2; a++) {
				for (int b = -2; b <= 2; b++) {
					if (Math.hypot(a, b) <= thick) {
						set((int) Math.round(x) + a, y, (int) Math.round(z) + b, Blocks.DARK_OAK_WOOD);
					}
				}
			}
		}
		for (int i = 0; i < 6; i++) {
			// Roots down the outer wall.
			double a = 0.1 + i * 0.22 - 0.3;
			for (int s = 0; s < 7; s++) {
				int x = (int) Math.round(Math.cos(a + s * 0.09 * (i - 2.5)) * (9.2 + s * 0.25)), z = (int) Math.round(Math.sin(a + s * 0.09 * (i - 2.5)) * (9.2 + s * 0.25));
				for (int y = 3 - s; y >= -s - 1; y--) {
					set(x, Math.max(-3, y), z, Blocks.DARK_OAK_WOOD);
				}
			}
		}
		crown(2.4, 21, 1, 6.5, 3.6);
		crown(6.5, 18, 5, 4, 2.6);
		crown(-2, 18.5, -2, 4.4, 2.6);
		crown(6, 19, -3, 3.8, 2.4);
		// Ivy on what is left of the walls.
		for (int x = -9; x <= 9; x++) {
			for (int z = -9; z <= 9; z++) {
				for (Direction d : Direction.Plane.HORIZONTAL) {
					if (random.nextFloat() < 0.3f && Math.hypot(x, z) > 8) {
						for (int y = 13 - random.nextInt(4), n = 3 + random.nextInt(6); n > 0 && y > 0; y--, n--) {
							BlockState behind = plan.get(x + d.getStepX(), y, z + d.getStepZ());
							if (free(x, y, z) && behind != null && behind.isSolidRender() && !behind.is(net.minecraft.tags.BlockTags.LEAVES)) {
								set(x, y, z, Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.getPropertyForFace(d), true));
							}
						}
					}
				}
			}
		}
	}

	private void crown(double cx, double cy, double cz, double r, double high) {
		for (int x = (int) (cx - r - 1); x <= cx + r + 1; x++) {
			for (int y = (int) (cy - high - 1); y <= cy + high + 1; y++) {
				for (int z = (int) (cz - r - 1); z <= cz + r + 1; z++) {
					double d = Math.pow((x - cx) / r, 2) + Math.pow((y - cy) / high, 2) + Math.pow((z - cz) / r, 2);
					if (d < 0.75 + 0.35 * random.nextDouble() && free(x, y, z)) {
						set(x, y, z, (random.nextFloat() < 0.13f ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.DARK_OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
					}
				}
			}
		}
	}

	/** Cinder: a square forge with a tall chimney at each back corner, and a roof of black stone. */
	private void forge() {
		int r = 7;
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				int edge = Math.max(Math.abs(x), Math.abs(z)), low = Math.min(Math.abs(x), Math.abs(z));
				boolean corner = low >= r - 1;
				plan.set(x, 0, z, plan.get(x, 0, z) == null ? style.floor(x, z) : plan.get(x, 0, z));
				for (int y = 1; y <= 7; y++) {
					if (edge == r) {
						boolean door = low <= 1 && y <= (low == 0 ? 4 : 3), window = low == 4 && y >= 3 && y <= 4;
						set(x, y, z, door ? Blocks.AIR.defaultBlockState() : window ? Blocks.IRON_BARS.defaultBlockState() : corner || low == 2 ? style.pillar() : low <= 1 && y == 5 ? style.carved() : style.wall(y));
					} else if (edge > 4 || y > 1) {
						set(x, y, z, Blocks.AIR);
					}
				}
				for (int y = -2; y < 0; y++) {
					set(x, y, z, plan.get(x, y, z) == null ? style.wall(0) : plan.get(x, y, z));
				}
				// A stepped roof with a hole for the smoke.
				int step = Math.min(3, r + 1 - edge);
				if (edge > 3) {
					set(x, 7 + step, z, edge == r ? style.rail() : style.wall(5));
					if (edge < r) {
						set(x, 6 + step, z, style.wall(5));
					}
				}
			}
		}
		for (int s = -1; s <= 1; s += 2) {
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					for (int y = -2; y <= 19; y++) {
						boolean hole = x == 0 && z == 0 && y > 3;
						set(s * 9 + x, y, 7 + z, hole ? Blocks.AIR.defaultBlockState() : y == 2 && x * s == -1 && z == 0 ? Blocks.SHROOMLIGHT.defaultBlockState() : y == 19 || y == 12 ? style.trim() : (Math.abs(x) + Math.abs(z) == 2 && y > 12) ? style.rail() : style.wall(y));
					}
				}
			}
			set(s * 9, 3, 7, Blocks.HAY_BLOCK);
			set(s * 9, 4, 7, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.SIGNAL_FIRE, true));
		}
		for (int x = -5; x <= 5; x += 10) {
			set(x, 1, 5, Blocks.BLAST_FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
			set(x, 1, -5, Blocks.ANVIL);
			set(x, 6, 0, style.lantern(true));
		}
		set(6, 1, 5, Blocks.COAL_BLOCK);
		set(-6, 1, 5, Blocks.CAULDRON);
	}

	/** Hollow: a chapel without a roof, and graves around it. */
	private void chapel() {
		int w = 6, l = 9;
		for (int x = -w; x <= w; x++) {
			for (int z = -l; z <= l; z++) {
				boolean side = Math.abs(x) == w, end = Math.abs(z) == l;
				for (int y = -2; y <= 0; y++) {
					if (plan.get(x, y, z) == null) {
						set(x, y, z, y == 0 ? style.floor(x, z) : style.wall(0));
					}
				}
				if (!side && !end) {
					for (int y = 1; y <= 12; y++) {
						if (Math.max(Math.abs(x), Math.abs(z)) > 4 || y > 1) {
							set(x, y, z, Blocks.AIR);
						}
					}
					continue;
				}
				int gable = end ? Math.min(13, 7 + (w - Math.abs(x))) : 7;
				int top = gable - (side ? random.nextInt(2) + (int) (2.5 * (1 + Math.sin(z * 0.7 + style.seed % 9))) : z > 0 ? random.nextInt(2) : random.nextInt(3) + 1);
				for (int y = 1; y <= top; y++) {
					boolean door = end && Math.abs(x) <= 1 && y <= (x == 0 ? 5 : 4);
					boolean window = side && Math.floorMod(z, 4) == 0 && Math.abs(z) < l - 1 && y >= 3 && y <= 5 || end && x == 0 && y >= 8 && y <= 10;
					set(x, y, z, door ? Blocks.AIR.defaultBlockState() : window ? Blocks.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.PURPLE).defaultBlockState() : side && Math.floorMod(z, 4) == 2 ? style.pillar() : end && Math.abs(x) <= 1 && y == 6 ? style.carved() : style.wall(y));
				}
				if (side && Math.floorMod(z, 4) == 2 && Math.abs(z) < l) {
					// Buttresses.
					for (int y = -2; y <= 4; y++) {
						set(x + Integer.signum(x), y, z, y == 4 ? style.stairs(x > 0 ? Direction.WEST : Direction.EAST, false) : style.wall(y));
					}
				}
			}
		}
		// Arches where the roof was.
		for (int z : new int[]{-6, 6}) {
			for (int x = -w + 1; x < w; x++) {
				if (random.nextFloat() < 0.85f) {
					set(x, 7 + w - Math.abs(x) - (Math.abs(x) == 0 ? 1 : 0), z, style.pillar());
				}
			}
			set(0, 11, z, Blocks.IRON_CHAIN);
			set(0, 10, z, style.lantern(true));
		}
		for (int i = 0; i < 14; i++) {
			int x = (random.nextBoolean() ? 1 : -1) * (9 + random.nextInt(5)), z = random.nextInt(9) * 3 - 12;
			plan.onGround(x, 0, z, Blocks.PODZOL.defaultBlockState());
			plan.onGround(x, 0, z + 1, Blocks.COARSE_DIRT.defaultBlockState());
			plan.onGround(x, 1, z, random.nextInt(3) == 0 ? Blocks.CHISELED_TUFF.defaultBlockState() : style.rail());
			if (random.nextInt(3) == 0) {
				plan.onGround(x, 1, z + 1, (random.nextBoolean() ? Blocks.DEAD_BUSH : Blocks.SOUL_LANTERN).defaultBlockState());
			}
		}
	}

	/** Frost: walls of ice with long splinters that lean outward. */
	private void spire() {
		tower(8, 9, 4, 4);
		for (int i = 0; i < 12; i++) {
			double a = (i + 0.5) * Math.PI / 6;
			if (Math.abs(Math.sin(2 * a)) < 0.45) {
				continue;
			}
			int long_ = 11 + random.nextInt(12);
			double lean = 0.12 + random.nextDouble() * 0.22;
			for (int y = -4; y < long_; y++) {
				double k = (double) y / long_, x = Math.cos(a) * (8.5 + y * lean), z = Math.sin(a) * (8.5 + y * lean), thick = 2.1 * (1 - k) + 0.2;
				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						int bx = (int) Math.round(x) + dx, bz = (int) Math.round(z) + dz;
						// Never into the doorways or the stairs.
						if (Math.hypot(dx, dz) <= thick && Math.hypot(bx, bz) > 6.6 && (y > 5 || Math.min(Math.abs(bx), Math.abs(bz)) > 2)) {
							set(bx, y, bz, Math.hypot(dx, dz) < thick - 1 || random.nextFloat() < 0.25f ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
						}
					}
				}
			}
		}
		for (Direction d : Direction.Plane.HORIZONTAL) {
			// A lamp frozen into each side of the doorways.
			Direction s = d.getClockWise();
			for (int k = -3; k <= 3; k += 6) {
				set(d.getStepX() * 7 + s.getStepX() * k, 3, d.getStepZ() * 7 + s.getStepZ() * k, Blocks.SEA_LANTERN);
			}
		}
	}

	/** Closed: four leaning stones, one for each house, around a dark hole with a gate over it. */
	private void stones() {
		for (int i = 0; i < 4; i++) {
			int sx = i == 0 || i == 1 ? 1 : -1, sz = i == 1 || i == 2 ? 1 : -1;
			House h = House.FOUR[i];
			for (int y = -3; y <= 13; y++) {
				int wide = y > 10 ? 1 : 2, lean = y / 4;
				for (int a = 0; a < 3; a++) {
					for (int b = 0; b < 3; b++) {
						if (a + b < wide + 2) {
							int x = sx * (8 - lean + a), z = sz * (8 - lean + b);
							boolean sign = y > 1 && y < 10 && y % 3 == 0 && a + b == 0;
							set(x, y, z, sign ? HallBlocks.CARVED.get(h).defaultBlockState() : random.nextFloat() < 0.2f ? Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState() : random.nextFloat() < 0.3f ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState());
						}
					}
				}
			}
			set(sx * 5, 1, sz * 6, HallBlocks.mural(i));
		}
		// The gate lies in the hole, one floor down is the way.
		java.util.List<net.minecraft.core.BlockPos> gate = new java.util.ArrayList<>();
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				if (Math.max(Math.abs(x), Math.abs(z)) > 1 && plan.isAir(x, 0, z)) {
					set(x, 0, z, HallBlocks.lid());
					gate.add(new net.minecraft.core.BlockPos(x, 0, z));
				}
			}
		}
		plan.bars.add(new HallPlan.Bars(-1, java.util.List.copyOf(gate)));
	}
}
