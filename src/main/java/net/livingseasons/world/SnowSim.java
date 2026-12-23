package net.livingseasons.world;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.worldgen.roads.VillageRoads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/** Snow falling, stacking, drifting, sliding off roofs, crushing flat roofs, and melting. */
public final class SnowSim {
	private SnowSim() {
	}

	/** Snow is falling on this column. */
	public static void snowfall(ServerLevel level, int x, int z, RandomSource random) {
		SeasonsConfig cfg = SeasonsConfig.INSTANCE;
		SnowColumn col = SnowColumn.at(level, x, z);

		// Roads are kept clear, also of snow that fell before they were.
		if (col.layers > 0 && col.layers > VillageRoads.snowLimit(level, col.base)) {
			SnowColumn.setLayers(level, col.base, col.layers);
			return;
		}

		// Steep roofs: snow can't sit on stairs, it slides down to the eaves.
		BlockState groundState = level.getBlockState(col.ground());
		if (groundState.getBlock() instanceof StairBlock && groundState.getValue(StairBlock.HALF) == Half.BOTTOM) {
			if (cfg.steepRoofShedding) {
				shedOffRoof(level, col.ground(), groundState, random);
			}
			return;
		}

		// Bare winter trees: only a dusting stays on the branches, the rest falls through to the forest floor.
		boolean inForest = false;
		if (isBareCanopy(level, col)) {
			SnowColumn floor = SnowColumn.floorUnderCanopy(level, x, z, col.base);
			// Only a few twigs hold a little snow. The choice is fixed per spot, so the dusting
			// doesn't slowly spread to every treetop over a long winter.
			boolean holdsDusting = SeasonClock.hash01(x, col.ground().getY(), z) < 0.12f;
			// Snow that landed while the leaves were still on slides off once they drop.
			int keep = holdsDusting ? 1 : 0;
			if (col.layers > keep) {
				int extra = col.layers - keep;
				SnowColumn.setLayers(level, col.base, keep);
				if (floor != null) {
					addLayers(level, floor, extra, cfg.maxSnowLayers);
				}
				return;
			}
			if (holdsDusting && col.layers == 0) {
				addLayers(level, col, 1, 1);
				return;
			}
			col = floor;
			if (col == null) {
				return;
			}
			inForest = true;
		}

		float wind = SeasonClock.windStrength();
		// Trees break the wind, so snow lies evenly on the forest floor.
		if (cfg.windDrifts && wind > 0.35f && !inForest) {
			int surface = col.base.getY() + col.layers / 8;
			boolean sheltered = Wind.isSheltered(level, x, z, surface, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
			if (!sheltered) {
				// Exposed to the wind: snow gets blown off this side...
				if (col.layers > 0 && random.nextFloat() < wind * 0.3f) {
					SnowColumn.setLayers(level, col.base, col.layers - 1);
				}
				if (random.nextFloat() < wind * 0.8f) {
					// ...and piles up in the lee of the next wall downwind.
					BlockPos drift = Wind.findDrift(level, x, z, 10, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
					if (drift != null) {
						SnowColumn target = SnowColumn.at(level, drift.getX(), drift.getZ());
						if (isBareCanopy(level, target)) {
							target = SnowColumn.floorUnderCanopy(level, drift.getX(), drift.getZ(), target.base);
						}
						if (target != null) {
							addLayers(level, target, random.nextFloat() < wind ? 2 : 1, cfg.maxDriftLayers);
						}
					}
					return;
				}
			}
		}
		addSettled(level, col, cfg.maxSnowLayers);
	}

	/**
	 * Falling snow settles: a flake landing on a bump rolls into a lower neighbouring spot, so plain
	 * snowfall builds an even blanket instead of a speckled one. Wind drifts don't use this.
	 */
	private static void addSettled(ServerLevel level, SnowColumn col, int cap) {
		SnowColumn best = col;
		int bestSurface = col.surfaceLayers() - 1;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			int nx = col.base.getX() + d.getStepX();
			int nz = col.base.getZ() + d.getStepZ();
			SnowColumn n = SnowColumn.at(level, nx, nz);
			if (Math.abs(n.base.getY() - col.base.getY()) > 1) {
				continue;
			}
			if (isBareCanopy(level, n)) {
				n = SnowColumn.floorUnderCanopy(level, nx, nz, n.base);
				if (n == null || n.base.getY() != col.base.getY()) {
					continue;
				}
			}
			if (n.layers >= cap || (n.layers == 0 && !SnowColumn.canHoldSnow(level, n.base))) {
				continue;
			}
			if (n.surfaceLayers() < bestSurface) {
				bestSurface = n.surfaceLayers();
				best = n;
			}
		}
		if (!addLayers(level, best, 1, cap) && best != col) {
			addLayers(level, col, 1, cap);
		}
	}

	/** Is this column's snow sitting on the leaves of a tree that is losing or has lost its leaves? */
	private static boolean isBareCanopy(ServerLevel level, SnowColumn col) {
		BlockPos g = col.ground();
		BlockState state = level.getBlockState(g);
		// Once most of the leaves have turned and are dropping, snow sifts through instead of piling on top.
		return state.getBlock() instanceof LeavesBlock && Climate.isDeciduous(state) && !state.getValue(LeavesBlock.PERSISTENT)
			&& Climate.leafStage(level, g, SeasonClock.leafJitter(g.getX(), g.getY(), g.getZ())) > 0.6f;
	}

	/** Add snow to a column. Returns true if anything was added. */
	public static boolean addLayers(ServerLevel level, SnowColumn col, int amount, int cap) {
		if (col.layers >= cap || amount <= 0) {
			return false;
		}
		BlockPos top = col.base.above(col.layers / 8);
		// Torches, lanterns, fires and campfires keep the snow off.
		if (level.getBrightness(LightLayer.BLOCK, top) >= 10) {
			return false;
		}
		if (col.layers == 0 && !SnowColumn.canHoldSnow(level, col.base)) {
			return false;
		}
		if (!Climate.isFreezing(level, top)) {
			return false;
		}
		int target = Math.min(cap, col.layers + amount);
		int placed = SnowColumn.setLayers(level, col.base, target);
		if (placed <= col.layers) {
			return false;
		}
		if (placed >= 8 && col.layers < 8 && SeasonsConfig.INSTANCE.roofCollapse) {
			tryCollapseRoof(level, col.base, level.getRandom());
		}
		if (SeasonsConfig.INSTANCE.avalanches) {
			Avalanches.checkSlide(level, col.base.getX(), col.base.getZ());
		}
		return true;
	}

	/** Follow a stair roof downhill and dump the snow off the edge, right where the door usually is. */
	private static void shedOffRoof(ServerLevel level, BlockPos stairPos, BlockState stairState, RandomSource random) {
		Direction down = stairState.getValue(StairBlock.FACING).getOpposite();
		BlockPos.MutableBlockPos p = stairPos.mutable();
		for (int i = 0; i < 16; i++) {
			p.move(down);
			int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ());
			BlockState below = level.getBlockState(new BlockPos(p.getX(), h - 1, p.getZ()));
			if (below.getBlock() instanceof StairBlock && below.getValue(StairBlock.HALF) == Half.BOTTOM) {
				Direction next = below.getValue(StairBlock.FACING).getOpposite();
				if (next != down.getOpposite()) {
					down = next;
				}
				p.setY(h - 1);
				continue;
			}
			// Off the roof edge: land here. Roof snow comes down in heaps.
			SnowColumn landing = SnowColumn.at(level, p.getX(), p.getZ());
			if (addLayers(level, landing, 1 + random.nextInt(2), SeasonsConfig.INSTANCE.maxDriftLayers)) {
				if (random.nextInt(3) == 0) {
					Sounds.snow(level, landing.base, 0.6f, 0.8f);
				}
			}
			return;
		}
	}

	/**
	 * Eight layers of snow on a flat, man-made roof with room underneath is too heavy:
	 * the roof caves in and the snow falls into the room.
	 */
	public static void tryCollapseRoof(ServerLevel level, BlockPos snowBase, RandomSource random) {
		BlockPos roof = snowBase.below();
		if (!isWeakRoof(level, roof)) {
			return;
		}
		int broken = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				p.set(roof.getX() + dx, roof.getY(), roof.getZ() + dz);
				boolean center = dx == 0 && dz == 0;
				if (!center) {
					if (random.nextInt(3) == 0 || !isWeakRoof(level, p)) {
						continue;
					}
					SnowColumn above = SnowColumn.at(level, p.above());
					if (above.layers < 5) {
						continue;
					}
				}
				BlockPos roofPos = p.immutable();
				level.destroyBlock(roofPos, true);
				dropSnowStack(level, roofPos.above());
				broken++;
			}
		}
		if (broken > 0) {
			Sounds.snow(level, roof, 1.5f, 0.6f);
			Deeds.near(level, roof, 16, "roof_fall");
		}
	}

	private static boolean isWeakRoof(ServerLevel level, BlockPos roof) {
		BlockState state = level.getBlockState(roof);
		if (state.isAir() || Climate.isNaturalGround(state) || state.getFluidState().getType() != Fluids.EMPTY) {
			return false;
		}
		float hardness = state.getDestroySpeed(level, roof);
		if (hardness < 0f || hardness >= 3.0f) {
			return false;
		}
		// Needs a room under it: open space within three blocks below.
		for (int i = 1; i <= 3; i++) {
			BlockState under = level.getBlockState(roof.below(i));
			if (under.getCollisionShape(level, roof.below(i)).isEmpty()) {
				return i >= 1 && hasFloorBelow(level, roof.below(i));
			}
			if (!under.isAir() && Climate.isNaturalGround(under)) {
				return false;
			}
		}
		return false;
	}

	private static boolean hasFloorBelow(ServerLevel level, BlockPos open) {
		for (int i = 1; i <= 6; i++) {
			if (!level.getBlockState(open.below(i)).getCollisionShape(level, open.below(i)).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** Turn a snow stack into falling blocks. */
	private static void dropSnowStack(ServerLevel level, BlockPos base) {
		BlockPos.MutableBlockPos p = base.mutable();
		for (int i = 0; i < 3; i++) {
			BlockState s = level.getBlockState(p);
			if (!s.is(Blocks.SNOW)) {
				return;
			}
			FallingBlockEntity.fall(level, p.immutable(), s);
			p.move(0, 1, 0);
		}
	}

	/** It's above freezing here: melt the snow, sunlit snow first. */
	public static void melt(ServerLevel level, int x, int z, RandomSource random, boolean raining) {
		SnowColumn top = SnowColumn.at(level, x, z);
		melt(level, top, random, raining);
		// Snow on the forest floor under the trees melts too (more slowly, it is in the shade).
		SnowColumn floor = SnowColumn.floorUnderCanopy(level, x, z, top.base);
		if (floor != null) {
			melt(level, floor, random, raining);
		}
	}

	private static void melt(ServerLevel level, SnowColumn col, RandomSource random, boolean raining) {
		if (col.layers == 0) {
			return;
		}
		BlockPos top = col.base.above((col.layers - 1) / 8);
		float temp = Climate.temperature(level, top);
		if (temp < Climate.FREEZING) {
			return;
		}
		float chance;
		if (Sun.isSunlit(level, top)) {
			chance = 1.0f;
		} else if (Sun.isDay(level)) {
			chance = 0.12f; // shadows keep their snow much longer
		} else {
			chance = 0.06f;
		}
		if (raining) {
			chance += 0.5f;
		}
		chance *= Math.clamp((temp - Climate.FREEZING) / 0.25f, 0.25f, 2.0f);
		if (random.nextFloat() >= chance) {
			return;
		}

		// A deep pile in a hollow melts into a pond.
		if (SeasonsConfig.INSTANCE.meltwaterAndFloods && col.layers >= 8 && random.nextInt(4) == 0 && isBasin(level, col.base)) {
			level.setBlock(col.base.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			level.setBlock(col.base.above(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			level.setBlockAndUpdate(col.base, Blocks.WATER.defaultBlockState());
			return;
		}
		SnowColumn.setLayers(level, col.base, col.layers - (temp > 0.5f ? 2 : 1));
	}

	/**
	 * A real hollow: the ground rises on at least three sides and nowhere drops lower, so meltwater
	 * has nowhere to run. Flat fields and slopes never qualify, so melting never floods the land.
	 */
	private static boolean isBasin(ServerLevel level, BlockPos pos) {
		BlockState below = level.getBlockState(pos.below());
		if (!Climate.isNaturalGround(below)) {
			return false;
		}
		int higher = 0;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX() + d.getStepX(), pos.getZ() + d.getStepZ());
			if (h < pos.getY()) {
				return false;
			}
			if (h > pos.getY()) {
				higher++;
			}
		}
		return higher >= 3;
	}
}
