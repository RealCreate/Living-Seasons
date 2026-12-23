package net.livingseasons.worldgen.end;

import net.livingseasons.end.EndBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** The houses of the End's people: eight-sided towers of pale stone with tall pointed roofs, each made for what its owner does. */
final class EndHouses {
	/** What the walls, frames and roofs of a village are made of. */
	record Look(EndBlocks.Wood wood, Block wall, Block roof, Block roofSlab, Block glass) {
		static Look of(int kind) {
			return switch (kind % 3) {
				case 0 -> new Look(EndBlocks.DUSKWOOD, Blocks.END_STONE_BRICKS, Blocks.PURPUR_BLOCK, Blocks.PURPUR_SLAB, Blocks.STAINED_GLASS.pick(DyeColor.MAGENTA));
				case 1 -> new Look(EndBlocks.AMBERWOOD, Blocks.END_STONE_BRICKS, EndBlocks.AMBERWOOD.planks, EndBlocks.AMBERWOOD.slab, Blocks.STAINED_GLASS.pick(DyeColor.ORANGE));
				default -> new Look(EndBlocks.DUSKWOOD, Blocks.END_STONE_BRICKS, EndBlocks.VOIDSTONE_BRICKS, EndBlocks.VOIDSTONE_BRICK_SLAB, Blocks.STAINED_GLASS.pick(DyeColor.LIGHT_BLUE));
			};
		}
	}

	private EndHouses() {
	}

	/** @param kind forager, dragon_keeper, crystal_carver, dragonsmith, elder or home */
	static Blueprint house(String kind, Look look, RandomSource random) {
		int r = switch (kind) {
			case "elder" -> 6;
			case "dragonsmith", "dragon_keeper" -> 5;
			default -> 4;
		};
		int wall = kind.equals("elder") ? 6 : 4;
		Blueprint b = new Blueprint();
		shell(b, r, wall, look);
		switch (kind) {
			case "forager" -> forager(b, r, look);
			case "dragon_keeper" -> keeper(b, r, look);
			case "crystal_carver" -> carver(b, r, look);
			case "dragonsmith" -> smith(b, r, look);
			case "elder" -> elder(b, r, wall, look);
			default -> home(b, r, look, random);
		}
		if (!kind.equals("home")) {
			b.guest(0, 0, -1, kind);
		}
		b.footings(-1, Blocks.END_STONE_BRICKS.defaultBlockState());
		return b;
	}

	private static void shell(Blueprint b, int r, int wall, Look look) {
		// Room for people and steps in front, whatever the land looks like there.
		for (int x = -r - 1; x <= r + 1; x++) {
			for (int z = -r - 3; z <= r + 1; z++) {
				if (Blueprint.octagon(x, z, r + 1) || Math.abs(x) <= 1 && z < 0) {
					for (int y = 0; y < wall + 1; y++) {
						b.air(x, y, z);
					}
				}
			}
		}
		BlockState log = look.wood.log.defaultBlockState();
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				if (!Blueprint.octagon(x, z, r)) {
					continue;
				}
				boolean edge = !Blueprint.octagon(x + 1, z, r) || !Blueprint.octagon(x - 1, z, r) || !Blueprint.octagon(x, z + 1, r) || !Blueprint.octagon(x, z - 1, r);
				b.set(x, -1, z, edge ? look.wall : look.wood.planks);
				if (!edge) {
					continue;
				}
				boolean corner = Math.max(Math.abs(x), Math.abs(z)) == r && Math.abs(x) + Math.abs(z) == Math.round(r * 1.5);
				for (int y = 0; y < wall; y++) {
					b.set(x, y, z, corner ? log : look.wall.defaultBlockState());
				}
				b.set(x, wall, z, look.wood.planks);
			}
		}
		for (int side = 0; side < 4; side++) {
			// Tall windows in the middle of the three sides without a door.
			int dx = side == 1 ? 1 : side == 3 ? -1 : 0, dz = side == 0 ? -1 : side == 2 ? 1 : 0;
			if (side != 0) {
				for (int y = 1; y < wall - 1; y++) {
					b.set(dx * r, y, dz * r, look.glass);
				}
				b.set(dx * r, wall, dz * r, EndBlocks.STAR_LAMP);
			}
		}
		// The door, with a small step.
		for (int y = 0; y < 2; y++) {
			b.set(0, y, -r, look.wood.door.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, y == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));
			b.set(-1, y, -r, log);
			b.set(1, y, -r, log);
		}
		b.set(-1, 2, -r, log);
		b.set(1, 2, -r, log);
		b.set(0, 2, -r, EndBlocks.STAR_LAMP);
		for (int x = -1; x <= 1; x++) {
			b.set(x, -1, -r - 1, EndBlocks.VOIDSTONE_BRICKS);
		}
		roof(b, r, wall, look);
	}

	/** Wide eaves, then a slope that gets steeper up to a point. */
	private static void roof(Blueprint b, int r, int from, Look look) {
		int height = r * 2 + 1;
		for (int i = 0; i <= height; i++) {
			double t = (double) i / height, size = (r + 1.4) * Math.pow(1 - t, 1.55);
			int reach = (int) Math.ceil(size);
			for (int x = -reach; x <= reach; x++) {
				for (int z = -reach; z <= reach; z++) {
					double d = Math.max(Math.max(Math.abs(x), Math.abs(z)), (Math.abs(x) + Math.abs(z)) / 1.45);
					double next = (r + 1.4) * Math.pow(Math.max(0, 1 - (double) (i + 1) / height), 1.55);
					if (d <= size + 0.3 && (d > next - 0.8 || i > height - 3)) {
						if (i == 0 && d > r + 0.4) {
							b.set(x, from + 1, z, Blueprint.slab(look.roofSlab, false));
						} else {
							// Ribs of wood run up to the point, and one ring of light stone lies in the slope.
							boolean rib = x == 0 || z == 0 || Math.abs(x) == Math.abs(z);
							b.set(x, from + 1 + i, z, rib ? look.wood.planks : i == height / 3 ? Blocks.PURPUR_BLOCK : look.roof);
						}
					} else if (d <= size) {
						b.air(x, from + 1 + i, z);
					}
				}
			}
		}
		b.set(0, from + height + 2, 0, look.wood.fence);
		b.set(0, from + height + 3, 0, Blocks.END_ROD);
		// A lamp on a chain in the middle.
		b.set(0, from + height / 2, 0, Blocks.IRON_CHAIN);
		for (int y = from + height / 2 + 1; y < from + height; y++) {
			if (b.get(0, y, 0) == null || b.get(0, y, 0).isAir()) {
				b.set(0, y, 0, Blocks.IRON_CHAIN);
			}
		}
		b.set(0, from + height / 2 - 1, 0, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	private static void home(Blueprint b, int r, Look look, RandomSource random) {
		b.set(-2, 0, 1, Blueprint.slab(look.wood.slab, true));
		b.set(-2, 0, 2, Blueprint.slab(look.wood.slab, true));
		b.set(-1, 0, 2, Blocks.CARPET.pick(DyeColor.PURPLE));
		b.set(0, 0, 2, Blocks.CARPET.pick(DyeColor.PURPLE));
		b.set(2, 0, 2, Blocks.BARREL);
		b.set(3, 0, 1, Blocks.BOOKSHELF);
		b.set(3, 1, 1, random.nextBoolean() ? Blocks.POTTED_WARPED_ROOTS : Blocks.POTTED_ALLIUM);
		b.set(-3, 0, -1, Blueprint.stairs(look.wood.stairs, Direction.WEST, false));
		b.chest(2, 0, -2, Direction.NORTH, "end_home");
	}

	private static void forager(Blueprint b, int r, Look look) {
		for (int z = 0; z <= 2; z++) {
			for (int x : new int[]{-3, 3}) {
				b.set(x, -1, z, EndBlocks.STARLIT_TURF);
				b.set(x, 0, z, z == 1 ? EndBlocks.STARBLOOM : EndBlocks.GLOWCAP);
			}
		}
		for (int x : new int[]{-1, 0, 1}) {
			b.set(x, 0, 3, Blocks.BARREL);
			b.set(x, 3, 3, EndBlocks.LUMEN_VINES.defaultBlockState().setValue(BlockStateProperties.BERRIES, true));
			b.set(x, 2, 3, EndBlocks.LUMEN_VINES.defaultBlockState().setValue(BlockStateProperties.BERRIES, x == 0));
		}
		b.chest(2, 0, -2, Direction.NORTH, "end_home");
	}

	private static void keeper(Blueprint b, int r, Look look) {
		// A nest of leaves with an egg-shaped stone in it, and racks of food.
		for (int x = -2; x <= 2; x++) {
			for (int z = 0; z <= 3; z++) {
				double d = Math.hypot(x, z - 1.7);
				if (d < 2.4) {
					if (d > 1.3) {
						b.set(x, 0, z, Blocks.HAY_BLOCK);
					} else {
						b.set(x, 0, z, EndBlocks.DUSKWOOD.leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
					}
				}
			}
		}
		b.set(0, 1, 2, EndBlocks.ROSE_CRYSTAL_CLUSTER);
		for (int z = -1; z <= 1; z++) {
			b.set(-4, 0, z, Blocks.BARREL);
			b.set(4, 0, z, Blocks.SMOKER);
		}
		b.set(-4, 1, 0, Blocks.BONE_BLOCK);
		b.chest(3, 0, -2, Direction.NORTH, "end_home");
	}

	private static void carver(Blueprint b, int r, Look look) {
		b.set(-3, 0, 0, Blocks.STONECUTTER);
		b.set(-3, 0, 1, Blueprint.slab(look.wood.slab, true));
		b.set(-3, 1, 1, EndBlocks.AZURE_CRYSTAL_CLUSTER);
		b.set(0, 0, 3, EndBlocks.ROSE_CRYSTAL);
		b.set(0, 1, 3, EndBlocks.ROSE_CRYSTAL_CLUSTER);
		b.set(1, 0, 3, EndBlocks.AZURE_CRYSTAL);
		b.set(-1, 0, 3, EndBlocks.AZURE_CRYSTAL_CLUSTER);
		b.set(3, 0, 0, Blocks.GRINDSTONE);
		b.set(3, 0, 1, Blocks.BARREL);
		b.chest(2, 0, -2, Direction.NORTH, "end_home");
	}

	private static void smith(Blueprint b, int r, Look look) {
		Block forge = BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("livingseasons", "dragon_forge")).orElse(Blocks.SMITHING_TABLE);
		b.fill(-2, 0, 3, 2, 0, 3, EndBlocks.VOIDSTONE_BRICKS);
		b.set(-1, 0, 3, Blocks.BLAST_FURNACE);
		b.set(1, 0, 3, Blocks.BLAST_FURNACE);
		b.set(0, 0, 3, Blocks.SOUL_CAMPFIRE);
		b.set(0, 0, 1, forge);
		b.set(-3, 0, 0, Blocks.ANVIL);
		b.set(3, 0, 0, Blocks.SMITHING_TABLE);
		b.set(3, 0, 1, Blocks.CAULDRON);
		// The jaw of a dragon over the hearth.
		for (int x = -2; x <= 2; x++) {
			b.set(x, 3, 3, Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
		}
		b.set(-2, 2, 3, Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(BlockStateProperties.VERTICAL_DIRECTION, Direction.DOWN));
		b.set(2, 2, 3, Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(BlockStateProperties.VERTICAL_DIRECTION, Direction.DOWN));
		b.chest(-3, 0, -2, Direction.NORTH, "end_smith");
	}

	private static void elder(Blueprint b, int r, int wall, Look look) {
		for (int x = -3; x <= 3; x += 6) {
			for (int z = -2; z <= 3; z++) {
				b.set(x, 0, z, Blueprint.stairs(look.wood.stairs, x < 0 ? Direction.WEST : Direction.EAST, false));
			}
		}
		for (int x = -2; x <= 2; x++) {
			for (int y = 0; y < 4; y++) {
				if (x != 0) {
					b.set(x, y, 5, Blocks.BOOKSHELF);
				}
			}
			for (int z = -4; z <= 3; z++) {
				if (Math.abs(x) <= 1) {
					b.set(x, 0, z, Math.abs(x) == 1 ? Blocks.CARPET.pick(DyeColor.PURPLE) : Blocks.CARPET.pick(DyeColor.MAGENTA));
				}
			}
		}
		b.set(0, 0, 4, EndBlocks.CHISELED_VOIDSTONE);
		b.set(0, 1, 4, EndBlocks.STAR_LAMP);
		b.chest(4, 0, -3, Direction.NORTH, "end_elder");
	}

	/** The middle of a village: a floor of dark stone with a star in it, and a star that hangs between four tall arches. */
	static Blueprint square() {
		Blueprint b = new Blueprint();
		Blueprint.disc(8, (x, z, inside) -> {
			for (int y = 0; y < 15; y++) {
				if (y < 5 || inside > 1.5) {
					b.air(x, y, z);
				}
			}
			boolean star = Math.abs(x) * Math.abs(z) < 5 && inside > 0.8 || Math.abs(Math.abs(x) - Math.abs(z)) < 1 && Math.hypot(x, z) < 5;
			b.set(x, -1, z, star ? Blocks.PURPUR_BLOCK : inside < 1 ? Blocks.END_STONE_BRICKS : EndBlocks.VOIDSTONE_BRICKS);
		});
		for (int side = 0; side < 4; side++) {
			double a = Math.PI / 4 + side * Math.PI / 2;
			for (int i = 0; i <= 14; i++) {
				double t = i / 14.0, out = 6.2 * Math.cos(t * Math.PI / 2 * 0.86), y = 11 * Math.sin(t * Math.PI / 2 * 0.95);
				b.line(Math.cos(a) * out, y, Math.sin(a) * out, Math.cos(a) * out, y, Math.sin(a) * out, i < 5 ? 1 : 0.5, (p, axis) -> (p.getY() < 2 ? EndBlocks.VOIDSTONE_BRICKS : Blocks.PURPUR_BLOCK).defaultBlockState());
			}
			int lx = (int) Math.round(Math.cos(a) * 6.2), lz = (int) Math.round(Math.sin(a) * 6.2);
			b.set(lx, 0, lz, EndBlocks.CHISELED_VOIDSTONE);
		}
		for (int d = -2; d <= 2; d++) {
			b.set(d, 7, 0, EndBlocks.AZURE_CRYSTAL);
			b.set(0, 7 + d, 0, EndBlocks.AZURE_CRYSTAL);
			b.set(0, 7, d, EndBlocks.AZURE_CRYSTAL);
		}
		b.set(0, 7, 0, EndBlocks.STAR_LAMP);
		b.guest(0, 0, 0, "runestone_great");
		b.guest(3, 0, 1, "forager");
		b.footings(-1, Blocks.END_STONE_BRICKS.defaultBlockState());
		return b;
	}

	/** A way of dark brick from the square to a door, with lamps along it. Over a gap it turns into a bridge. */
	static Blueprint path(int dx, int dy, int dz, RandomSource random) {
		Blueprint b = new Blueprint();
		double length = Math.max(1, Math.hypot(dx, dz)), sx = -dz / length, sz = dx / length;
		for (double d = -1; d <= length + 0.5; d += 0.5) {
			double t = Math.clamp(d / length, 0.0, 1.0);
			int y = (int) Math.round(dy * t);
			for (double w = -1.4; w <= 1.4; w += 0.7) {
				int x = (int) Math.round(dx * d / length + sx * w), z = (int) Math.round(dz * d / length + sz * w);
				if (b.get(x, y - 1, z) != null) {
					continue;
				}
				b.set(x, y - 1, z, random.nextInt(5) == 0 ? Blocks.END_STONE_BRICKS : random.nextInt(9) == 0 ? Blocks.PURPUR_BLOCK : EndBlocks.VOIDSTONE_BRICKS);
				b.footings.put(new BlockPos(x, y - 2, z), Blocks.END_STONE.defaultBlockState());
				for (int up = 0; up < 4; up++) {
					if (b.get(x, y + up, z) == null) {
						b.air(x, y + up, z);
					}
				}
			}
		}
		int side = 1;
		for (double d = 3; d < length - 1; d += 7, side = -side) {
			int x = (int) Math.round(dx * d / length + sx * 2.6 * side), z = (int) Math.round(dz * d / length + sz * 2.6 * side), y = (int) Math.round(dy * d / length);
			b.set(x, y - 1, z, EndBlocks.VOIDSTONE_BRICKS);
			b.footings.put(new BlockPos(x, y - 2, z), Blocks.END_STONE.defaultBlockState());
			for (int up = 0; up < 3; up++) {
				b.set(x, y + up, z, EndBlocks.DUSKWOOD.fence);
			}
			b.set(x, y + 3, z, EndBlocks.STAR_LAMP);
		}
		return b;
	}
}
