package net.livingseasons.worldgen.end;

import net.livingseasons.end.EndBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BiFunction;

/** What earlier times have left in the End. */
final class EndRuins {
	private EndRuins() {
	}

	private static Block brick(RandomSource random) {
		return random.nextInt(5) == 0 ? EndBlocks.VOIDSTONE : EndBlocks.VOIDSTONE_BRICKS;
	}

	/** A tower with a dome that stands open towards the sky, and a great telescope in the gap. */
	static Blueprint observatory(RandomSource random) {
		Blueprint b = new Blueprint();
		int r = 7, top = 21;
		for (int y = -1; y <= top; y++) {
			int level = y;
			Blueprint.disc(y < 3 ? r + 1 : r, (x, z, inside) -> {
				boolean floor = level == -1 || level == 7 || level == 14 || level == top;
				if (inside < 1) {
					boolean rib = Math.floorMod((int) Math.round(Math.atan2(z, x) / (Math.PI / 6)), 2) == 0 && level % 7 != 0;
					boolean window = !rib && level > 0 && (level % 7 == 3 || level % 7 == 4 || level % 7 == 5) && level < top;
					b.set(x, level, z, window ? Blocks.STAINED_GLASS.pick(DyeColor.BLUE) : rib ? Blocks.PURPUR_PILLAR : level % 7 == 0 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.END_STONE_BRICKS);
				} else if (floor) {
					b.set(x, level, z, level == top ? EndBlocks.VOIDSTONE_BRICKS : EndBlocks.DUSKWOOD.planks);
				} else {
					b.air(x, level, z);
				}
			});
		}
		// Winding stairs along the wall.
		for (int i = 0; i <= (top + 1) * 3; i++) {
			double a = Math.PI / 2 + i * 0.165;
			int y = i / 3;
			for (double d = 3.6; d <= 5.6; d += 0.5) {
				int x = (int) Math.round(Math.cos(a) * d), z = (int) Math.round(Math.sin(a) * d);
				if (y <= top) {
					b.set(x, y - (i % 3 == 0 ? 1 : 0), z, Blueprint.slab(EndBlocks.VOIDSTONE_BRICK_SLAB, i % 3 != 1));
				}
				for (int up = 1; up <= 3; up++) {
					if (y + up <= top + 3) {
						b.air(x, y + up, z);
					}
				}
			}
		}
		for (int y = 0; y < 3; y++) {
			for (int x = -1; x <= 1; x++) {
				b.air(x, y, -r - 1);
				b.air(x, y, -r);
			}
		}
		b.fill(-1, 3, -r - 1, 1, 3, -r - 1, EndBlocks.CHISELED_VOIDSTONE);
		// The dome, broken open on one side.
		for (int y = 1; y <= 8; y++) {
			double size = Math.sqrt(Math.max(0, 8.2 * 8.2 - y * y));
			int level = y;
			Blueprint.disc(size, (x, z, inside) -> {
				boolean gap = z < 0 && Math.abs(x) <= 2;
				boolean rib = x == 0 || z == 0 || Math.abs(Math.abs(x) - Math.abs(z)) < 1;
				if (!gap && inside < 1.25 && (rib || random.nextInt(9) > 0)) {
					b.set(x, top + level, z, rib ? EndBlocks.AMBERWOOD.wood : Blocks.STAINED_GLASS.pick(DyeColor.CYAN));
				} else {
					b.air(x, top + level, z);
				}
			});
		}
		b.line(0, top + 2, 3, 0, top + 9, -9, 1.1, (p, axis) -> Blocks.COPPER_BLOCK.waxed().pick(net.minecraft.world.level.block.WeatheringCopper.WeatherState.UNAFFECTED).defaultBlockState());
		b.line(0, top + 9, -9, 0, top + 10, -10, 1.5, (p, axis) -> EndBlocks.AZURE_CRYSTAL.defaultBlockState());
		b.line(0, top + 1, 2, 0, top + 3, 1, 0.6, (p, axis) -> EndBlocks.CHISELED_VOIDSTONE.defaultBlockState());
		for (int y : new int[]{0, 8, 15}) {
			b.set(0, y + 5 > top ? top - 1 : y + 5, 0, EndBlocks.STAR_LAMP);
		}
		for (int i = 0; i < 9; i++) {
			// Shelves that have lost most of their books.
			b.set(-2 + i % 5, 8 + i / 5, 2, random.nextInt(3) == 0 ? Blocks.CHISELED_BOOKSHELF : Blocks.BOOKSHELF);
		}
		b.set(1, 0, 1, Blocks.CARTOGRAPHY_TABLE);
		b.set(-1, 0, 1, Blocks.LECTERN);
		b.chest(0, 15, 2, Direction.NORTH, "end_observatory");
		b.chest(-3, top + 1, 3, Direction.NORTH, "end_home");
		b.guest(0, 8, 0, "void_stalker");
		b.guest(1, 15, 0, "void_stalker");
		b.footings(-1, Blocks.END_STONE_BRICKS.defaultBlockState());
		return b;
	}

	/** The bones of a dragon larger than any that lives today, half sunk into the ground. */
	static Blueprint bones(RandomSource random) {
		Blueprint b = new Blueprint();
		BiFunction<BlockPos, Direction.Axis, BlockState> bone = (p, axis) ->
			random.nextInt(9) == 0 ? Blocks.CALCITE.defaultBlockState() : Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
		double[] px = new double[41], py = new double[41], pz = new double[41];
		for (int i = 0; i <= 40; i++) {
			// From the neck to the tip of the tail.
			double t = i / 40.0;
			px[i] = 9 * Math.sin(t * 4.2) * t;
			pz[i] = -16 + 46 * t;
			py[i] = i < 26 ? 7.5 + 2.5 * Math.sin(Math.min(1, t * 1.6) * Math.PI) : 7.5 - (i - 26) * 0.55;
			if (i > 0) {
				b.line(px[i - 1], py[i - 1], pz[i - 1], px[i], py[i], pz[i], i < 24 ? 1.1 : i < 33 ? 0.8 : 0.4, bone);
			}
			if (i % 2 == 0 && i < 32) {
				b.line(px[i], py[i], pz[i], px[i], py[i] + (i < 20 ? 2.6 : 1.6), pz[i] + 0.8, 0.4, bone);
			}
		}
		for (int i = 5; i <= 21; i += 2) {
			double size = 6.2 * Math.sin((i - 3) / 20.0 * Math.PI) + 1.5;
			for (int s = -1; s <= 1; s += 2) {
				if (random.nextInt(8) == 0) {
					continue;
				}
				double ox = px[i], oy = py[i], oz = pz[i], lx = ox, ly = oy;
				int end = 5 + random.nextInt(3);
				for (int k = 1; k <= end; k++) {
					double a = k / 7.0 * Math.PI * 0.92, nx = ox + s * size * Math.sin(a), ny = oy - (oy + 1.5) * (1 - Math.cos(a)) / 2 * 1.1;
					b.line(lx, ly, oz, nx, ny, oz, 0.55, bone);
					lx = nx;
					ly = ny;
				}
			}
		}
		// The wings lie spread out on the ground.
		for (int s = -1; s <= 1; s += 2) {
			double sx = s * 15, sz = -6 + random.nextInt(4);
			b.line(px[6], py[6], pz[6], s * 8, 9, -10, 0.9, bone);
			b.line(s * 8, 9, -10, sx, 1, sz, 0.8, bone);
			for (int f = 0; f < 4; f++) {
				double a = 0.2 + f * 0.45;
				b.line(sx, 1, sz, sx + s * Math.cos(a) * (13 - f * 1.5), 0, sz + Math.sin(a) * (14 - f), 0.4, bone);
			}
		}
		// The skull, with open jaws towards the north.
		b.line(px[0], py[0], pz[0], 0, 5, -20, 1, bone);
		for (int z = -31; z <= -20; z++) {
			double wide = z > -25 ? 3.6 : 3.6 - (-25 - z) * 0.32;
			int w = (int) Math.round(wide), high = z > -25 ? 8 : 6 - (-25 - z) / 3;
			for (int x = -w; x <= w; x++) {
				b.set(x, 0, z, bone.apply(null, Direction.Axis.Z));
				b.set(x, 3, z, bone.apply(null, Direction.Axis.Z));
				b.set(x, high, z, bone.apply(null, Direction.Axis.Z));
				if (Math.abs(x) == w) {
					for (int y = 4; y < high; y++) {
						b.set(x, y, z, bone.apply(null, Direction.Axis.Y));
					}
				} else {
					for (int y = 4; y < high; y++) {
						b.air(x, y, z);
					}
				}
				if (z > -22) {
					b.set(x, 1, z, bone.apply(null, Direction.Axis.Y));
					b.set(x, 2, z, bone.apply(null, Direction.Axis.Y));
				} else if (Math.abs(x) == w && Math.floorMod(z, 2) == 0) {
					b.set(x, 2, z, Blocks.QUARTZ_PILLAR);
					b.set(x, 1, z, Blocks.END_ROD);
				}
			}
		}
		for (int s = -1; s <= 1; s += 2) {
			// Eyes that still glow, and horns.
			b.set(s * 4, 6, -23, EndBlocks.ROSE_CRYSTAL);
			b.set(s * 4, 5, -23, Blocks.CRYING_OBSIDIAN);
			b.line(s * 3, 8, -21, s * 6, 12, -15, 0.8, bone);
			b.line(s * 6, 12, -15, s * 6, 15, -12, 0.4, bone);
		}
		b.chest(0, 4, -22, Direction.NORTH, "end_bones");
		b.guest(0, 1, -4, "void_stalker");
		b.guest(2, 1, 4, "void_stalker");
		return b;
	}

	/** The arena of the Crystal Colossus. */
	static Blueprint sanctum(RandomSource random) {
		Blueprint b = new Blueprint();
		int r = 19;
		Blueprint.disc(r, (x, z, inside) -> {
			for (int y = 0; y <= 15; y++) {
				b.air(x, y, z);
			}
			double d = Math.hypot(x, z), a = Math.atan2(z, x);
			boolean ring = Math.abs(d - 13) < 0.6 || Math.abs(d - 6) < 0.6, ray = d > 6 && d < 13 && Math.abs(Math.sin(a * 4)) < 0.09;
			b.set(x, -1, z, ring || ray ? random.nextInt(4) == 0 ? EndBlocks.CHISELED_VOIDSTONE : Blocks.PURPUR_BLOCK : inside < 1 ? EndBlocks.VOIDSTONE_BRICKS : brick(random));
			b.set(x, -2, z, EndBlocks.VOIDSTONE);
		});
		// Below, the floor narrows down into a root of rock.
		for (int i = 0; i < 12; i++) {
			int y = -3 - i;
			Blueprint.disc(r * (1 - i / 12.0) * 0.96, (x, z, inside) -> b.set(x, y, z, random.nextInt(14) == 0 ? EndBlocks.AZURE_CRYSTAL : EndBlocks.VOIDSTONE));
		}
		for (int i = 0; i < 10; i++) {
			double a = (i + 0.5) * Math.PI / 5, x = Math.cos(a) * 16.5, z = Math.sin(a) * 16.5;
			boolean broken = random.nextInt(3) == 0;
			int high = broken ? 3 + random.nextInt(4) : 10;
			b.line(x, 0, z, x, high, z, 1.1, (p, axis) -> (p.getY() == 0 || p.getY() == 9 ? EndBlocks.CHISELED_VOIDSTONE : brick(random)).defaultBlockState());
			if (!broken) {
				// Ribs of crystal that lean together above the altar.
				double lx = x, ly = high + 1, lz = z;
				for (int k = 1; k <= 6; k++) {
					double t = k / 7.0, nx = x * (1 - t * t * 0.85), nz = z * (1 - t * t * 0.85), ny = high + 1 + 8 * Math.sin(t * Math.PI / 2);
					Block crystal = i % 2 == 0 ? EndBlocks.AZURE_CRYSTAL : EndBlocks.ROSE_CRYSTAL;
					b.line(lx, ly, lz, nx, ny, nz, 0.7, (p, axis) -> crystal.defaultBlockState());
					lx = nx;
					ly = ny;
					lz = nz;
				}
			}
		}
		b.fill(-1, -1, -1, 1, -1, 1, EndBlocks.CHISELED_VOIDSTONE);
		b.set(0, 0, 0, EndBlocks.STAR_ALTAR);
		// Steps on four sides, for whoever comes from below.
		for (int side = 0; side < 4; side++) {
			int dx = side == 1 ? 1 : side == 3 ? -1 : 0, dz = side == 0 ? -1 : side == 2 ? 1 : 0;
			for (int i = 0; i < 7; i++) {
				for (int w = -2; w <= 2; w++) {
					int x = dx * (r + 1 + i) + (dx == 0 ? w : 0), z = dz * (r + 1 + i) + (dz == 0 ? w : 0);
					b.set(x, -1 - i, z, Blueprint.stairs(EndBlocks.VOIDSTONE_BRICK_STAIRS, side == 0 ? Direction.SOUTH : side == 1 ? Direction.WEST : side == 2 ? Direction.NORTH : Direction.EAST, false));
					b.set(x, -2 - i, z, EndBlocks.VOIDSTONE_BRICKS);
					for (int y = -i; y < 4; y++) {
						b.air(x, y, z);
					}
				}
			}
		}
		b.chest(15, 0, 0, Direction.WEST, "end_sanctum");
		b.chest(-15, 0, 0, Direction.EAST, "end_sanctum");
		for (int i = 0; i < 4; i++) {
			b.guest((int) (11 * Math.cos(i * 1.57 + 0.5)), 0, (int) (11 * Math.sin(i * 1.57 + 0.5)), "shardling");
		}
		return b;
	}

	/** A bowl of branches and bones on top of a needle of rock. */
	static Blueprint nest(RandomSource random) {
		Blueprint b = new Blueprint();
		Blueprint.disc(7, (x, z, inside) -> {
			for (int y = 0; y <= 9; y++) {
				b.air(x, y, z);
			}
			b.set(x, -1, z, EndBlocks.VOIDSTONE);
			b.set(x, -2, z, EndBlocks.VOIDSTONE);
			if (inside > 4) {
				b.set(x, -1, z, random.nextInt(3) == 0 ? Blocks.WOOL.pick(DyeColor.MAGENTA) : EndBlocks.CHORUS_MOSS);
			}
		});
		for (int y = -3; y >= -9; y--) {
			int level = y;
			Blueprint.disc(7 + (y + 2) * 0.55, (x, z, inside) -> b.set(x, level, z, EndBlocks.VOIDSTONE));
		}
		for (int i = 0; i < 46; i++) {
			double a = i * 2.4, d = 5.4 + random.nextDouble() * 1.6, up = random.nextInt(3), turn = a + 1.3 + random.nextDouble() * 0.7;
			Block wood = random.nextInt(6) == 0 ? Blocks.BONE_BLOCK : EndBlocks.DUSKWOOD.wood;
			b.line(Math.cos(a) * d, up, Math.sin(a) * d, Math.cos(a) * d + Math.cos(turn) * 4, up + random.nextInt(3) - 0.5, Math.sin(a) * d + Math.sin(turn) * 4, 0.3,
				(p, axis) -> wood.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis));
		}
		b.set(-2, 0, 1, EndBlocks.ROSE_CRYSTAL_CLUSTER);
		b.set(3, 0, -1, EndBlocks.AZURE_CRYSTAL_CLUSTER);
		b.chest(0, 0, 3, Direction.NORTH, "end_nest");
		b.guest(0, 0, 0, "dragon");
		return b;
	}

	/** Pieces of a road through the sky, with gaps to jump, glide or be blown across. */
	static Blueprint skyRuins(RandomSource random) {
		Blueprint b = new Blueprint();
		double x = 0, z = -30, turn = Math.PI / 2;
		int y = 0, stops = 5;
		for (int i = 0; i < stops; i++) {
			int cx = (int) Math.round(x), cz = (int) Math.round(z), cy = y;
			boolean last = i == stops - 1;
			double size = last ? 8 : 4.5 + random.nextInt(2);
			for (int k = 0; k < size; k++) {
				int down = -1 - k;
				Blueprint.disc(size * Math.sqrt(1 - k / size), (dx, dz, inside) -> {
					if (inside > 0.8 || random.nextInt(3) > 0) {
						b.set(cx + dx, cy + down, cz + dz, down == -1 ? brick(random) : random.nextInt(4) == 0 ? EndBlocks.VOIDSTONE : Blocks.END_STONE);
					}
				});
			}
			if (last) {
				temple(b, cx, cy, cz, random);
			} else {
				// An arch over the way, or what is left of it.
				int w = 3;
				for (int s = -1; s <= 1; s += 2) {
					int ax = cx + (int) Math.round(Math.cos(turn + Math.PI / 2) * w * s), az = cz + (int) Math.round(Math.sin(turn + Math.PI / 2) * w * s);
					int high = random.nextInt(3) == 0 ? 2 : 5;
					for (int up = 0; up < high; up++) {
						b.set(ax, cy + up, az, up == 0 ? EndBlocks.CHISELED_VOIDSTONE : Blocks.PURPUR_PILLAR);
					}
					if (high == 5) {
						b.set(ax, cy + 5, az, EndBlocks.STAR_LAMP);
					}
				}
				b.set(cx, cy - 1, cz, EndBlocks.GALE_VENT);
				if (i > 0) {
					b.guest(cx + 1, cy, cz + 1, i == 2 ? "void_stalker" : "shardling");
				}
				// A bridge that ends in the air.
				double reach = size + 5;
				for (double d = size - 0.5; d < reach; d += 0.5) {
					for (int s = -1; s <= 1; s++) {
						if (d < reach - 2 || random.nextInt(3) > 0) {
							b.set((int) Math.round(x + Math.cos(turn) * d + Math.cos(turn + Math.PI / 2) * s), cy - 1, (int) Math.round(z + Math.sin(turn) * d + Math.sin(turn + Math.PI / 2) * s), s == 0 ? EndBlocks.VOIDSTONE_BRICKS : EndBlocks.DUSKWOOD.planks);
						}
					}
				}
			}
			double far = 17 + random.nextInt(3);
			x += Math.cos(turn) * far;
			z += Math.sin(turn) * far;
			y += random.nextInt(7) - 1;
			turn += (random.nextDouble() - 0.5) * 0.9;
			turn = Math.clamp(turn, Math.PI / 2 - 0.6, Math.PI / 2 + 0.6);
		}
		return b;
	}

	private static void temple(Blueprint b, int cx, int cy, int cz, RandomSource random) {
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4 + 0.39;
			int px = cx + (int) Math.round(Math.cos(a) * 5.5), pz = cz + (int) Math.round(Math.sin(a) * 5.5), high = i % 3 == 1 ? 3 : 6;
			for (int up = 0; up < high; up++) {
				b.set(px, cy + up, pz, up == 0 || up == 5 ? EndBlocks.CHISELED_VOIDSTONE : Blocks.PURPUR_PILLAR);
			}
		}
		Blueprint.disc(6.5, (dx, dz, inside) -> {
			if (inside < 2.2 && random.nextInt(4) > 0) {
				b.set(cx + dx, cy + 6, cz + dz, Blueprint.slab(EndBlocks.VOIDSTONE_BRICK_SLAB, false));
			}
		});
		b.fill(cx - 1, cy, cz - 1, cx + 1, cy, cz + 1, EndBlocks.VOIDSTONE_BRICKS);
		b.chest(cx, cy + 1, cz, Direction.NORTH, "end_ruins");
		b.guest(cx + 3, cy, cz, "shardling");
		b.guest(cx - 3, cy, cz, "shardling");
		b.guest(cx, cy, cz + 3, "void_stalker");
	}

	/** A small roof over a runestone, where travellers rest. */
	static Blueprint shrine(RandomSource random) {
		Blueprint b = new Blueprint();
		EndHouses.Look look = EndHouses.Look.of(random.nextInt(3));
		Blueprint.disc(4, (x, z, inside) -> {
			for (int y = 0; y < 9; y++) {
				b.air(x, y, z);
			}
			b.set(x, -1, z, inside < 1 ? Blocks.END_STONE_BRICKS : x == 0 || z == 0 ? Blocks.PURPUR_BLOCK : EndBlocks.VOIDSTONE_BRICKS);
		});
		for (int x = -2; x <= 2; x += 4) {
			for (int z = -2; z <= 2; z += 4) {
				b.set(x, 0, z, EndBlocks.CHISELED_VOIDSTONE);
				for (int y = 1; y < 5; y++) {
					b.set(x, y, z, look.wood().fence);
				}
			}
		}
		// Two roofs, one above the other, with their corners turned up.
		for (int layer = 0; layer < 2; layer++) {
			int s = 4 - layer * 2, y = 5 + layer * 2;
			for (int x = -s; x <= s; x++) {
				for (int z = -s; z <= s; z++) {
					int edge = Math.max(Math.abs(x), Math.abs(z));
					boolean corner = Math.abs(x) == s && Math.abs(z) == s;
					if (edge == s) {
						b.set(x, corner ? y + 1 : y, z, Blueprint.slab(look.roofSlab(), false));
					} else {
						b.set(x, y, z, look.roof());
						b.set(x, y + 1, z, edge == s - 1 ? Blueprint.slab(look.roofSlab(), false) : look.roof().defaultBlockState());
					}
				}
			}
		}
		b.set(0, 9, 0, EndBlocks.STAR_LAMP);
		b.set(0, 10, 0, Blocks.END_ROD);
		b.set(-3, 0, 0, Blueprint.stairs(look.wood().stairs, Direction.WEST, false));
		b.set(3, 0, 0, Blueprint.stairs(look.wood().stairs, Direction.EAST, false));
		b.guest(0, 0, 0, "runestone_small");
		if (random.nextInt(2) == 0) {
			b.chest(0, 0, 3, Direction.NORTH, "end_shrine");
		}
		b.footings(-1, Blocks.END_STONE_BRICKS.defaultBlockState());
		return b;
	}
}
