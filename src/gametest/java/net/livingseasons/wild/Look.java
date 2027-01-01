package net.livingseasons.wild;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Pictures of the animals where they live. */
final class Look {
	private static final int WIDE = 1280, HIGH = 720;
	private final ClientGameTestContext context;
	private final TestServerContext server;
	private final List<WildAnimal> cast = new ArrayList<>();
	private BlockPos wood, spot;
	/** Whether a picture wants water behind it instead of trees. */
	private boolean coast;
	/** Whether nothing at all may stand before those in the picture. */
	private boolean clearing;
	private Runnable later = () -> { };
	/** From the spot to the camera, and to its left. */
	private Vec3 front, left;

	Look(ClientGameTestContext context, TestServerContext server) {
		this.context = context;
		this.server = server;
	}

	void run() {
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(9);
			mc.options.fov().set(40);
		});
		context.getInput().resizeWindow(WIDE, HIGH);
		context.getInput().pressKey(InputConstants.KEY_F1);
		cmd("gamerule spawn_mobs false");
		wood = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.FOREST) || b.is(net.minecraft.world.level.biome.Biomes.FLOWER_FOREST), p.blockPosition(), 6000, 32, 64).getFirst());
		go(wood, 20);
		context.waitTicks(200);
		cold();
		river();
		warm();
		high();
		sea();
		scene("deer", "spring 5", 2200, 5, 7.5, 1.5, () -> {
			add(WildAnimals.DEER, 0.8, 0, 70, a -> a.setKind(Deer.STAG));
			add(WildAnimals.DEER, -2.2, -1.5, 110, a -> {
				a.setKind(Deer.HIND);
				a.act(Deer.GRAZE, 0);
			});
			add(WildAnimals.DEER, -1.2, 1.4, 60, a -> {
				a.setKind(Deer.HIND);
				a.setAge(-20000);
			});
			add(WildAnimals.DEER, 3.2, -3, -80, a -> a.setKind(Deer.HIND));
		});
		scene("roar", "fall 4", 1200, 4, 5.5, 1.1, () -> add(WildAnimals.DEER, 0, 0, 60, a -> later = () -> a.act(Deer.ROAR, 0)));
		scene("bear", "summer 4", 2200, 4, 6, 1.4, () -> {
			add(WildAnimals.BEAR, 0.5, 0, 50, a -> { });
			add(WildAnimals.BEAR, -1.8, 0.9, 30, a -> a.setAge(-20000));
		});
		scene("bear_rise", "fall 4", 2200, 3, 7, 1.4, () -> add(WildAnimals.BEAR, 0, 0, 25, a -> a.act(Bear.RISE, 0)));
		scene("squirrel", "fall 4", 2200, 2, 2.6, 0.5, () -> {
			add(WildAnimals.SQUIRREL, 0.35, 0, 65, a -> a.act(Squirrel.EAT, 0));
			add(WildAnimals.SQUIRREL, -0.6, -0.5, 100, a -> a.act(Squirrel.DIG, 0));
		});
		climber();
		scene("hedgehog", "summer 4", 11500, 2, 2.2, 0.45, () -> {
			add(WildAnimals.HEDGEHOG, 0.35, 0.1, 50, a -> { });
			add(WildAnimals.HEDGEHOG, -0.45, -0.2, 0, a -> a.act(Hedgehog.CURL, 0));
		});
		scene("songbirds", "summer 4", 2200, 3, 4, 1.75, () -> {
			Direction along = Direction.getApproximateNearest(left);
			WildTest.on(server, s -> {
				for (int i = -2; i <= 2; i++) {
					s.level().setBlockAndUpdate(spot.relative(along, i), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, along.getAxis()));
				}
				return 0;
			});
			int[] order = {5, 0, 4, 8, 2, 6, 7, 1, 9, 3};
			for (int i = 0; i < 10; i++) {
				int n = i;
				add(WildAnimals.SONGBIRD, 0, 0, i % 2 == 0 ? 38 : -34, a -> {
					a.setKind(order[n]);
					a.setPos(Vec3.atBottomCenterOf(spot).add(0, 1, 0).add(Vec3.atLowerCornerOf(along.getUnitVec3i()).scale(n * 0.46 - 2.07)));
					if (n % 4 == 1) {
						a.act(Songbird.SING, 0);
					}
				});
			}
		});
		scene("coats_deer", "summer 4", 2200, 5, 8.5, 1.5, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.DEER, -3.3 + i * 2.2, -0.5 * (i % 2), 38, i, Deer.STAG);
			}
		});
		scene("coats_bear", "summer 4", 2200, 5, 8.5, 1.5, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.BEAR, -3.3 + i * 2.2, -0.9 * (i % 2), 28, i, 0);
			}
		});
		scene("coats_squirrel", "summer 4", 2200, 2, 2.9, 0.6, () -> {
			for (int i = 0; i < 4; i++) {
				int act = i % 2 == 0 ? Squirrel.EAT : 0;
				coat(WildAnimals.SQUIRREL, -1.05 + i * 0.7, -0.15 * (i % 2), 62, i, 0).act(act, 0);
			}
		});
		scene("coats_hedgehog", "summer 4", 11500, 2, 2.7, 0.6, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.HEDGEHOG, -1 + i * 0.66, -0.15 * (i % 2), 48, i, 0);
			}
		});
		scene("coats_goose", "spring 5", 2200, 3, 5, 0.9, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.WILD_GOOSE, -1.9 + i * 1.25, -0.3 * (i % 2), 60, i, 0);
			}
		});
		scene("coats_stork", "spring 5", 2200, 3, 5, 1.1, () -> {
			coat(WildAnimals.STORK, -0.9, 0, 55, 0, 0);
			coat(WildAnimals.STORK, 0.8, -0.2, 50, 1, 0);
		});
		scene("owl", "summer 4", 12300, 3, 4.6, 2.1, () -> {
			Direction back = Direction.getApproximateNearest(front.scale(-1).add(left.scale(0.1))), along = back.getClockWise();
			front = back.getOpposite().getUnitVec3();
			WildTest.on(server, p -> {
				var b = p.level();
				for (BlockPos q : BlockPos.betweenClosed(spot.relative(along, -2).relative(back, 1), spot.relative(along, 2).relative(back, -7).above(4))) {
					b.setBlockAndUpdate(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				}
				for (int i = -2; i <= 2; i++) {
					for (int y = 0; y < 4; y++) {
						b.setBlockAndUpdate(spot.relative(along, i).relative(back, 1).above(y), (Math.abs(i) == 2 ? net.minecraft.world.level.block.Blocks.SPRUCE_LOG : net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS).defaultBlockState());
					}
					for (int k = -1; k <= 1; k++) {
						b.setBlockAndUpdate(spot.relative(along, i).relative(back, k).above(4), net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState());
					}
				}
				b.setBlockAndUpdate(spot, net.minecraft.world.level.block.Blocks.HAY_BLOCK.defaultBlockState());
				b.setBlockAndUpdate(spot.relative(along), net.minecraft.world.level.block.Blocks.HAY_BLOCK.defaultBlockState());
				b.setBlockAndUpdate(spot.relative(along).above(), net.minecraft.world.level.block.Blocks.HAY_BLOCK.defaultBlockState());
				b.setBlockAndUpdate(spot.relative(along, -1), net.minecraft.world.level.block.Blocks.LANTERN.defaultBlockState());
				return 0;
			});
			for (int i = 0; i < 2; i++) {
				int n = i;
				add(WildAnimals.BARN_OWL, 0, 0, i == 0 ? 15 : -25, a -> {
					a.setCoat(n);
					a.setPos(Vec3.atBottomCenterOf(spot.relative(along, n).above(n + 1)));
					if (n == 1) {
						later = () -> a.act(BarnOwl.SCREECH, 0);
					}
				});
			}
		});
		den();
		geese();
		village();
		film("film_deer", "summer 4", 5, 9, 1.6, 100, () -> {
			for (int i = 0; i < 4; i++) {
				int n = i;
				add(WildAnimals.DEER, new double[]{-3, -5.1, -4.4, -7}[i], new double[]{0.4, -1.2, 1.6, 0.6}[i], 90, a -> {
					a.setKind(n == 1 ? Deer.STAG : Deer.HIND);
					if (n == 2) {
						a.setAge(-20000);
					}
				});
			}
		}, t -> cast.forEach(a -> step(a, t < 68 ? 1.35 : 8)));
		film("film_bear", "fall 4", 4, 7.5, 1.6, 170, () -> add(WildAnimals.BEAR, -3.2, 0, 90, a -> { }), t -> {
			WildAnimal b = cast.getFirst();
			if (t < 62) {
				step(b, 1.15);
			} else if (t < 72) {
				face(b, 90 - (t - 61) * 6);
			} else if (t == 72) {
				b.act(Bear.RISE, 100);
			}
		});
		film("film_squirrel", "fall 4", 3, 4.4, 1.2, 100, () -> {
			Direction d = trunk();
			add(WildAnimals.SQUIRREL, 0, 0, 0, a -> {
				Vec3 v = Vec3.atBottomCenterOf(spot).add(d.getUnitVec3().scale(4));
				a.setPos(v.x, spot.getY(), v.z);
				a.setYRot(d.getOpposite().toYRot());
				a.act(Squirrel.EAT, 0);
			});
		}, t -> {
			Squirrel q = (Squirrel) cast.getFirst();
			double far = q.position().subtract(Vec3.atBottomCenterOf(spot)).horizontalDistance();
			if (t == 28) {
				q.act(0, 0);
			} else if (t > 34 && far > 0.74) {
				step(q, Math.min(3.6, (far - 0.72) * 20));
			} else if (t > 34) {
				if (!q.isClimbing()) {
					q.go(Squirrel.Way.UP);
				}
				q.setPos(q.getX(), q.getY() + 0.15, q.getZ());
			}
		});
	}

	/** A bare trunk in the middle, and the side of it that can be seen best. */
	private Direction trunk() {
		WildTest.on(server, p -> {
			for (int y = 0; y < 9; y++) {
				p.level().setBlockAndUpdate(spot.above(y), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
			}
			return 0;
		});
		Direction d = Direction.getApproximateNearest(front.add(left.scale(0.6)));
		return Math.abs(d.getUnitVec3().dot(front)) > 0.9 ? Direction.getApproximateNearest(left) : d;
	}

	/** On over the ground, that many blocks a second. */
	private static void step(WildAnimal a, double speed) {
		Vec3 v = a.position().add(Vec3.directionFromRotation(0, a.getYRot()).scale(speed / 20));
		int ground = a.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, net.minecraft.util.Mth.floor(v.x), net.minecraft.util.Mth.floor(v.z));
		a.setPos(v.x, a.getY() + Math.clamp(ground - a.getY(), -0.25, 0.25), v.z);
	}

	private void cold() {
		if (java.util.stream.Stream.of("moose", "moose_calf", "coats_moose", "hare", "snowy", "penguins", "penguin_chicks", "seals", "puffins").noneMatch(n -> n.matches(WildTest.SCENES))) {
			return;
		}
		BlockPos home = wood;
		clearing = true;
		wood = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.TAIGA), p.blockPosition(), 6000, 32, 64).getFirst());
		go(wood, 20);
		context.waitTicks(200);
		scene("moose", "fall 4", 2200, 4, 8.5, 1.9, () -> add(WildAnimals.MOOSE, 0, 0, -40, a -> a.setKind(Moose.BULL)));
		scene("moose_calf", "summer 4", 2200, 4, 6.5, 1.4, () -> {
			add(WildAnimals.MOOSE, 0.6, -0.4, 60, a -> a.setKind(Moose.COW));
			add(WildAnimals.MOOSE, -1.6, 0.9, 40, a -> a.setAge(-20000));
		});
		wood = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS), p.blockPosition(), 6000, 32, 64).getFirst());
		go(wood, 20);
		context.waitTicks(200);
		scene("coats_moose", "winter 4", 2200, 5, 12, 2.4, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.MOOSE, -4.8 + i * 3.2, -0.8 * (i % 2), 38, i, Moose.BULL);
			}
		});
		scene("hare", "winter 4", 2200, 2, 2.8, 0.55, () -> {
			add(WildAnimals.ARCTIC_HARE, 0.5, 0, 50, a -> a.act(ArcticHare.UP, 0));
			add(WildAnimals.ARCTIC_HARE, -0.6, -0.2, 65, a -> a.setCoat(1));
		});
		scene("snowy", "winter 4", 2200, 2, 3.2, 0.7, () -> {
			for (int i = 0; i < 3; i++) {
				coat(WildAnimals.SNOWY_OWL, -0.95 + i * 0.95, -0.2 * (i % 2), 18 - i * 14, i, 0);
			}
		});
		coast = true;
		wood = WildTest.on(server, p -> p.level().findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.FROZEN_OCEAN), p.blockPosition(), 6000, 32, 64).getFirst());
		go(wood, 20);
		context.waitTicks(200);
		scene("penguins", "winter 4", 2200, 3, 4.6, 0.9, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.PENGUIN, -1.65 + i * 1.1, -0.25 * (i % 2), 40 - i * 22, i, 0);
			}
		});
		scene("penguin_chicks", "winter 4", 2200, 2, 3.4, 0.8, () -> {
			add(WildAnimals.PENGUIN, 0.5, -0.2, 35, a -> a.setCoat(0));
			add(WildAnimals.PENGUIN, -0.4, 0.3, 15, a -> a.setAge(-20000));
			add(WildAnimals.PENGUIN, -1, 0, -20, a -> a.setAge(-20000));
		});
		scene("seals", "winter 4", 2200, 3, 4.6, 0.9, () -> {
			add(WildAnimals.SEAL, 0.9, -0.5, 55, a -> a.setCoat(0));
			add(WildAnimals.SEAL, -1.2, -0.6, -50, a -> a.setCoat(2));
			add(WildAnimals.SEAL, -0.1, 0.7, 30, a -> a.setAge(-20000));
		});
		scene("puffins", "summer 4", 2200, 2, 2.4, 0.5, () -> {
			add(WildAnimals.PUFFIN, 0.45, 0, 45, a -> a.setKind(Puffin.FISH));
			add(WildAnimals.PUFFIN, -0.4, -0.15, -40, a -> { });
		});
		coast = clearing = false;
		wood = home;
		go(wood, 20);
		context.waitTicks(100);
	}

	/** A pond with reeds, low in front, in a real forest. Animals lie on it, or stand at its edge. */
	private void pond(int depth) {
		WildTest.on(server, p -> {
			var b = p.level();
			for (BlockPos q : BlockPos.betweenClosed(spot.offset(-12, 0, -12), spot.offset(12, 0, 12))) {
				Vec3 d = Vec3.atBottomCenterOf(q).subtract(Vec3.atBottomCenterOf(spot));
				double along = d.dot(front), side = d.dot(this.left), wave = Math.sin(side * 1.3) * 0.5;
				if (along > 3.2 || along < -5 + wave || Math.abs(side) > 7.5) {
					continue;
				}
				for (int y = -1; y >= -depth - 1; y--) {
					b.setBlock(q.above(y), (y < -depth ? net.minecraft.world.level.block.Blocks.DIRT : net.minecraft.world.level.block.Blocks.WATER).defaultBlockState(), 2 | 16);
				}
				for (int y = 0; y < 3; y++) {
					b.setBlock(q.above(y), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
				}
			}
			for (BlockPos q : BlockPos.betweenClosed(spot.offset(-12, 0, -12), spot.offset(12, 0, 12))) {
				Vec3 d = Vec3.atBottomCenterOf(q).subtract(Vec3.atBottomCenterOf(spot));
				var on = b.getBlockState(q.below());
				if (d.dot(front) < -4 && q.hashCode() % 3 != 0 && (on.is(BlockTags.DIRT) || on.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) && b.getBlockState(q).isAir() && net.minecraft.world.level.block.Blocks.SUGAR_CANE.defaultBlockState().canSurvive(b, q)) {
					for (int y = 0; y < 1 + Math.abs(q.hashCode() % 2); y++) {
						b.setBlock(q.above(y), net.minecraft.world.level.block.Blocks.SUGAR_CANE.defaultBlockState(), 2 | 16);
					}
				}
			}
			return 0;
		});
	}

	/** Lies on the water, or as deep in it. */
	private void afloat(EntityType<? extends WildAnimal> type, double side, double near, float turn, double deep, Consumer<WildAnimal> set) {
		add(type, side, near, turn, a -> {
			set.accept(a);
			a.setPos(a.getX(), spot.getY() - 0.11 - (a instanceof Waterfowl w ? w.draft() : deep), a.getZ());
		});
	}

	private void land(net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> biome) {
		wood = WildTest.on(server, p -> { // the most even one of several
			ServerLevel level = p.level();
			var land = level.getChunkSource();
			BlockPos best = null;
			int least = Integer.MAX_VALUE;
			for (int i = 0; i < 10; i++) {
				BlockPos from = new BlockPos((int) (Math.cos(i * 0.63) * (600 + i * 350)), 70, (int) (Math.sin(i * 0.63) * (600 + i * 350)));
				var found = level.findClosestBiome3d(b -> b.is(biome), from, 6000, 32, 64);
				if (found == null) {
					continue;
				}
				for (int k = 0; k < 9; k++) {
					BlockPos at = found.getFirst().offset((k % 3 - 1) * 60, 0, (k / 3 - 1) * 60);
					if (k != 4 && !level.getUncachedBiome(at.getX() >> 2, at.getY() >> 2, at.getZ() >> 2).is(biome)) {
						continue;
					}
					int low = 999, high = -999;
					for (int x = -40; x <= 40; x += 16) {
						for (int z = -40; z <= 40; z += 16) {
							int y = land.getGenerator().getFirstFreeHeight(at.getX() + x, at.getZ() + z, Heightmap.Types.OCEAN_FLOOR_WG, level, land.randomState());
							low = Math.min(low, y);
							high = Math.max(high, y);
						}
					}
					int bad = high - low + (low < 63 ? 20 : 0);
					if (bad < least) {
						least = bad;
						best = at;
					}
				}
			}
			WildTest.log("land " + best + " uneven " + least);
			return best;
		});
		go(wood, 20);
		context.waitTicks(200);
	}

	/** No bushes between their legs or before the camera. */
	private void bushes() {
		WildTest.on(server, p -> {
			for (BlockPos q : BlockPos.betweenClosed(spot.offset(-16, -1, -16), spot.offset(16, 5, 16))) {
				if (p.level().getBlockState(q).is(BlockTags.LEAVES)) {
					p.level().setBlockAndUpdate(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				}
			}
			return 0;
		});
	}

	/** The mountains and the woods. */
	private void high() {
		if (java.util.stream.Stream.of("eagles", "eagle_fly", "woodpeckers", "badgers", "badger_sleep", "raccoons", "raccoon_wash", "lynx", "lynx_family", "boars", "boar_threat", "coats_eagle", "coats_badger", "coats_raccoon", "coats_lynx", "coats_boar", "coats_boarlet").noneMatch(n -> n.matches(WildTest.SCENES))) {
			return;
		}
		BlockPos home = wood;
		clearing = true;
		land(net.minecraft.world.level.biome.Biomes.FOREST);
		scene("woodpeckers", "summer 4", 2200, 3, 2.9, 1.5, () -> {
			bushes();
			Direction along = Direction.getApproximateNearest(left);
			left = Vec3.atLowerCornerOf(along.getUnitVec3i());
			Direction to = front.dot(Vec3.atLowerCornerOf(along.getClockWise().getUnitVec3i())) > 0 ? along.getClockWise() : along.getCounterClockWise();
			front = Vec3.atLowerCornerOf(to.getUnitVec3i());
			for (int i = 0; i < 4; i++) {
				int n = i;
				BlockPos trunk = spot.relative(along, i < 2 ? 1 : -1);
				Direction side = i % 2 == 0 ? to : i < 2 ? along.getOpposite() : along;
				WildTest.on(server, s -> {
					for (int y = -1; y < 6; y++) {
						s.level().setBlockAndUpdate(trunk.above(y), net.minecraft.world.level.block.Blocks.SPRUCE_LOG.defaultBlockState());
					}
					return 0;
				});
				coat(WildAnimals.WOODPECKER, 0, 0, 0, i, 0);
				WildTest.on(server, s -> {
					Woodpecker w = (Woodpecker) cast.get(n);
					w.setPos(Vec3.atBottomCenterOf(trunk).add(side.getStepX() * 0.7, n % 2 == 0 ? 0.75 : 1.5, side.getStepZ() * 0.7));
					w.hold(side.getOpposite());
					return 0;
				});
			}
		});
		scene("badgers", "summer 4", 12300, 3, 4, 1, () -> {
			add(WildAnimals.BADGER, 0.7, -0.2, 50, a -> { });
			add(WildAnimals.BADGER, -1, -0.6, -60, a -> {
				a.setCoat(1);
				a.act(Badger.DIG, 0);
			});
			add(WildAnimals.BADGER, -0.4, 0.8, 70, a -> a.setAge(-20000));
		});
		scene("badger_sleep", "fall 4", 2200, 2, 2.8, 0.8, () -> add(WildAnimals.BADGER, 0, 0, -50, a -> a.act(Badger.SLEEP, 0)));
		scene("raccoons", "fall 4", 2200, 3, 3.6, 0.9, () -> {
			add(WildAnimals.RACCOON, 0.8, 0, 35, a -> a.act(Raccoon.EAT, 0));
			add(WildAnimals.RACCOON, -0.5, -0.4, -20, a -> {
				a.setCoat(2);
				a.act(Raccoon.UP, 0);
			});
			add(WildAnimals.RACCOON, -1.3, 0.6, -60, a -> a.setAge(-20000));
		});
		scene("boars", "fall 4", 2200, 5, 7, 1.6, () -> {
			add(WildAnimals.BOAR, 1.9, -1.2, 50, a -> a.act(Boar.ROOT, 0));
			add(WildAnimals.BOAR, -1.3, -0.5, 60, a -> {
				a.setKind(Boar.SOW);
				a.setCoat(2);
			});
			for (int i = 0; i < 4; i++) {
				add(WildAnimals.BOAR, -2.2 + i * 0.95, 1.1 + 0.4 * (i % 2), 65, a -> a.setAge(-20000));
			}
		});
		scene("boar_threat", "summer 4", 2200, 3, 4.5, 1.1, () -> add(WildAnimals.BOAR, 0, 0, 30, a -> a.act(Boar.THREAT, 0)));
		scene("coats_badger", "summer 4", 2200, 5, 4.4, 1, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.BADGER, -2.1 + i * 1.5, -0.3 * (i % 2), 38, i, 0);
			}
		});
		scene("coats_raccoon", "summer 4", 2200, 5, 4.2, 1, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.RACCOON, -1.72 + i * 1.15, -0.3 * (i % 2), 38, i, 0);
			}
		});
		scene("coats_boar", "summer 4", 2200, 5, 7, 1.5, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.BOAR, -3.3 + i * 2.3, -0.3 * (i % 2), 38, i, 0);
			}
		});
		scene("coats_boarlet", "summer 4", 2200, 5, 4, 0.9, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.BOAR, -1.42 + i * 0.95, -0.3 * (i % 2), 38, i, 0).setAge(-20000);
			}
		});
		scene("raccoon_wash", "summer 4", 2200, 6, 3.6, 1, () -> {
			bushes();
			pond(1);
			WildTest.on(server, p -> { // it stands on the bank
				for (BlockPos q : BlockPos.betweenClosed(spot.offset(-12, -1, -12), spot.offset(12, -1, 12))) {
					if (Vec3.atBottomCenterOf(q).subtract(Vec3.atBottomCenterOf(spot)).dot(left) < 0.1 && !p.level().getFluidState(q).isEmpty()) {
						p.level().setBlockAndUpdate(q, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
					}
				}
				return 0;
			});
			add(WildAnimals.RACCOON, 0.25, 0, -75, a -> a.act(Raccoon.WASH, 0));
		});
		land(net.minecraft.world.level.biome.Biomes.TAIGA);
		scene("coats_lynx", "summer 4", 2200, 5, 5, 1.2, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.LYNX, -2.10 + i * 1.4, -0.3 * (i % 2), 38, i, 0);
			}
		});
		scene("coats_eagle", "summer 4", 2200, 5, 4.2, 1.1, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.EAGLE, -1.80 + i * 1.2, -0.3 * (i % 2), 38, i, 0);
			}
		});
		scene("lynx", "winter 5", 2200, 4, 4.6, 1.1, () -> {
			add(WildAnimals.LYNX, 0.5, 0, 35, a -> a.act(Lynx.SIT, 0));
			add(WildAnimals.LYNX, -1.5, -1, -55, a -> {
				a.setCoat(1);
				a.act(Lynx.STALK, 0);
			});
		});
		scene("lynx_family", "summer 4", 2200, 3, 3.8, 1, () -> {
			add(WildAnimals.LYNX, 0.7, -0.3, 40, a -> a.act(Lynx.WASH, 0));
			add(WildAnimals.LYNX, -0.5, 0.2, -50, a -> a.setAge(-20000));
			add(WildAnimals.LYNX, -1.1, -0.5, 30, a -> {
				a.setAge(-20000);
				a.act(Lynx.SIT, 0);
			});
		});
		land(net.minecraft.world.level.biome.Biomes.WINDSWEPT_HILLS);
		scene("eagles", "summer 4", 2200, 2, 3.4, 1, () -> {
			add(WildAnimals.EAGLE, 0.6, -0.2, 35, a -> a.setCoat(1));
			add(WildAnimals.EAGLE, -0.8, 0, -40, a -> {
				a.setKind(Eagle.FISH);
				a.act(Eagle.EAT, 0);
			});
		});
		scene("eagle_fly", "summer 4", 2200, 2, 6, 3, () -> {
			add(WildAnimals.EAGLE, 0.9, 1, 60, a -> {
				((Eagle) a).setFlying(true);
				a.setPos(a.position().add(0, 2.1, 0));
			});
			add(WildAnimals.EAGLE, -2, -1, 70, a -> {
				a.setCoat(1);
				a.setKind(Eagle.FISH);
				((Eagle) a).setFlying(true);
				a.setPos(a.position().add(0, 2.8, 0));
			});
		});
		clearing = false;
		wood = home;
		go(wood, 20);
		context.waitTicks(100);
	}

	/** The warm lands: the savanna, a pond in it, and the jungle. */
	private void warm() {
		if (java.util.stream.Stream.of("elephants", "elephant_shower", "giraffes", "giraffe_drink", "zebras", "lions", "rhino", "flamingos", "toucans", "peacock", "coats_elephant", "coats_giraffe", "coats_zebra", "coats_lion").noneMatch(n -> n.matches(WildTest.SCENES))) {
			return;
		}
		BlockPos home = wood;
		clearing = true;
		land(net.minecraft.world.level.biome.Biomes.SAVANNA);
		scene("elephants", "summer 4", 2200, 6, 14, 2.6, () -> {
			bushes();
			add(WildAnimals.ELEPHANT, 2.2, -1.5, 55, a -> a.setKind(Elephant.BULL));
			add(WildAnimals.ELEPHANT, -3.2, -2, -50, a -> {
				a.setKind(Elephant.COW);
				a.setCoat(1);
			});
			add(WildAnimals.ELEPHANT, -1.2, 2.2, 40, a -> a.setAge(-20000));
		});
		scene("elephant_shower", "summer 4", 2200, 5, 11, 2.6, () -> {
			pond(1);
			afloat(WildAnimals.ELEPHANT, -1, -0.5, 75, 0.85, a -> {
				a.setKind(Elephant.COW);
				a.setNoAi(false);
				a.act(Elephant.SPRAY, 110);
			});
			afloat(WildAnimals.ELEPHANT, 2.6, 0.5, -60, 0.85, a -> a.setAge(-20000));
		});
		scene("giraffes", "summer 4", 2200, 5, 14, 3.2, () -> {
			add(WildAnimals.GIRAFFE, 1.6, -0.5, 50, a -> { });
			add(WildAnimals.GIRAFFE, -2.8, -2.5, -55, a -> a.setCoat(1));
			add(WildAnimals.GIRAFFE, -0.9, 1.6, 40, a -> a.setAge(-20000));
		});
		scene("giraffe_drink", "summer 4", 2200, 6, 9, 1.9, () -> {
			bushes();
			pond(1);
			WildTest.on(server, p -> { // the bank on one side is nearer
				for (BlockPos q : BlockPos.betweenClosed(spot.offset(-12, -1, -12), spot.offset(12, -1, 12))) {
					if (Vec3.atBottomCenterOf(q).subtract(Vec3.atBottomCenterOf(spot)).dot(left) < -1.2 && !p.level().getFluidState(q).isEmpty()) {
						p.level().setBlockAndUpdate(q, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
					}
				}
				return 0;
			});
			add(WildAnimals.GIRAFFE, 2.7, 0, -75, a -> {
				a.setCoat(2);
				a.act(Giraffe.DRINK, 0);
			});
		});
		scene("zebras", "summer 4", 2200, 5, 9, 1.7, () -> {
			add(WildAnimals.ZEBRA, 1.2, -0.3, 55, a -> { });
			add(WildAnimals.ZEBRA, -2, -1.6, -60, a -> a.act(Zebra.GRAZE, 0));
			add(WildAnimals.ZEBRA, 3.2, -2.8, -40, a -> a.setCoat(1));
			add(WildAnimals.ZEBRA, -0.8, 1.5, 50, a -> a.setAge(-20000));
		});
		scene("lions", "summer 4", 2200, 4, 7.5, 1.4, () -> {
			add(WildAnimals.LION, 1.1, -0.6, 35, a -> later = () -> a.act(Lion.ROAR, 0));
			add(WildAnimals.LION, -1.7, -0.4, -45, a -> {
				a.setKind(Lion.FEMALE);
				a.act(Lion.LIE, 0);
			});
			add(WildAnimals.LION, -0.3, 1.5, 30, a -> a.setAge(-20000));
		});
		scene("rhino", "summer 4", 2200, 4, 8.5, 1.5, () -> {
			add(WildAnimals.RHINO, 0.5, -0.3, 48, a -> { });
			add(WildAnimals.RHINO, -2.1, 1, 35, a -> a.setAge(-20000));
		});
		scene("coats_elephant", "summer 4", 2200, 7, 17, 3, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.ELEPHANT, -6.6 + i * 4.4, -0.8 * (i % 2), 35, i, i % 2);
			}
		});
		scene("coats_giraffe", "summer 4", 2200, 5, 14, 3.3, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.GIRAFFE, -4 + i * 2.6, -0.8 * (i % 2), 40, i, 0);
			}
		});
		scene("coats_zebra", "summer 4", 2200, 5, 9, 1.7, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.ZEBRA, -3.2 + i * 2.1, -0.6 * (i % 2), 42, i, 0);
			}
		});
		scene("coats_lion", "summer 4", 2200, 5, 9, 1.6, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.LION, -3.3 + i * 2.2, -0.6 * (i % 2), 32, i, i == 2 ? 1 : 0);
			}
		});
		scene("flamingos", "summer 4", 2200, 4, 7, 1.5, () -> {
			pond(1);
			int[] coats = {0, 1, 2, 0, 3, 0, 1, 2};
			for (int i = 0; i < 8; i++) {
				int n = i;
				afloat(WildAnimals.FLAMINGO, -3 + i * 0.9, i % 3 * -1.2 - 0.4, i % 2 == 0 ? 50 : -55, 0.85, a -> {
					a.setCoat(coats[n]);
					if (n % 4 != 1) {
						a.act(n % 4 == 2 ? Flamingo.FEED : n == 3 ? Flamingo.ONE : Flamingo.HIGH, 0);
					}
				});
			}
		});
		land(net.minecraft.world.level.biome.Biomes.JUNGLE);
		scene("toucans", "summer 4", 6000, 2, 3.2, 1.5, () -> {
			bushes();
			Direction along = Direction.getApproximateNearest(left);
			left = Vec3.atLowerCornerOf(along.getUnitVec3i());
			front = Vec3.atLowerCornerOf((front.dot(Vec3.atLowerCornerOf(along.getClockWise().getUnitVec3i())) > 0 ? along.getClockWise() : along.getCounterClockWise()).getUnitVec3i());
			WildTest.on(server, s -> {
				for (int i = -2; i <= 2; i++) {
					s.level().setBlockAndUpdate(spot.relative(along, i), net.minecraft.world.level.block.Blocks.JUNGLE_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, along.getAxis()));
				}
				return 0;
			});
			for (int i = 0; i < 4; i++) {
				int n = i;
				coat(WildAnimals.TOUCAN, 0, 0, i % 2 == 0 ? 40 : -40, i, 0);
				WildTest.on(server, s -> {
					cast.get(n).setPos(Vec3.atBottomCenterOf(spot).add(0, 1, 0).add(Vec3.atLowerCornerOf(along.getUnitVec3i()).scale(n * 0.8 - 1.2)));
					return 0;
				});
			}
		});
		land(net.minecraft.world.level.biome.Biomes.SPARSE_JUNGLE);
		scene("peacock", "spring 5", 2200, 3, 5.2, 1.3, () -> {
			add(WildAnimals.PEACOCK, 0.5, -0.4, 14, a -> a.act(Peafowl.FAN, 0));
			add(WildAnimals.PEACOCK, -1.5, 0.3, 60, a -> a.setKind(Peafowl.HEN));
		});
		clearing = false;
		wood = home;
		go(wood, 20);
		context.waitTicks(100);
	}

	private void river() {
		if (java.util.stream.Stream.of("crocodile", "crocodile_water", "coats_crocodile", "otters", "otter_float", "beaver", "coats_duck", "ducks", "swans", "herons", "kingfishers").noneMatch(n -> n.matches(WildTest.SCENES))) {
			return;
		}
		clearing = true;
		scene("coats_crocodile", "summer 4", 2200, 5, 9, 2.2, () -> {
			for (int i = 0; i < 4; i++) {
				coat(WildAnimals.CROCODILE, -3.6 + i * 2.4, -0.6 * (i % 2), 30, i, 0);
			}
		});
		scene("crocodile", "summer 4", 2200, 3, 6.5, 1.2, () -> {
			add(WildAnimals.CROCODILE, 0.4, 0, 50, a -> a.act(Crocodile.GAPE, 0));
			add(WildAnimals.CROCODILE, -1.9, 0.9, 40, a -> a.setAge(-20000));
		});
		scene("crocodile_water", "summer 4", 2200, 7, 5.5, 1, () -> {
			pond(2);
			afloat(WildAnimals.CROCODILE, 0.3, -1, 35, 0.5, a -> { });
		});
		scene("otters", "summer 4", 2200, 2, 3.4, 0.7, () -> {
			coat(WildAnimals.OTTER, 0.9, -0.1, 45, 0, 0);
			add(WildAnimals.OTTER, -0.2, -0.4, 20, a -> {
				a.setCoat(1);
				a.act(Otter.STAND, 0);
			});
			coat(WildAnimals.OTTER, -1.2, 0.1, -50, 2, 0);
		});
		scene("otter_float", "summer 4", 2200, 7, 3.6, 1.3, () -> {
			pond(2);
			afloat(WildAnimals.OTTER, 0, -0.6, 60, 0.1, a -> {
				a.setKind(Otter.FISH);
				a.act(Otter.FLOAT, 0);
			});
		});
		scene("beaver", "fall 4", 2200, 3, 4, 0.9, () -> {
			WildTest.on(server, p -> {
				BlockPos t = BlockPos.containing(Vec3.atBottomCenterOf(spot).add(left.scale(-0.9)));
				for (int y = 0; y < 7; y++) {
					p.level().setBlockAndUpdate(t.above(y), net.minecraft.world.level.block.Blocks.BIRCH_LOG.defaultBlockState());
				}
				return 0;
			});
			add(WildAnimals.BEAVER, -0.35, 0.1, 90, a -> a.act(Beaver.GNAW, 0));
			add(WildAnimals.BEAVER, -1.5, 0.3, -40, a -> {
				a.setCoat(2);
				a.setKind(Beaver.STICK);
			});
		});
		scene("coats_duck", "spring 5", 2200, 2, 3.4, 0.8, () -> {
			for (int i = 0; i < 6; i++) {
				coat(WildAnimals.DUCK, -1.55 + i * 0.62, -0.3 * (i % 2), 50, i / 2, i % 2 == 0 ? Duck.DRAKE : Duck.HEN);
			}
		});
		scene("ducks", "spring 5", 2200, 7, 4.4, 1.2, () -> {
			pond(2);
			afloat(WildAnimals.DUCK, 0.9, -0.6, 60, 0, a -> a.setKind(Duck.HEN));
			for (int i = 0; i < 4; i++) {
				afloat(WildAnimals.DUCK, 0.1 - i * 0.42, -0.5 + 0.2 * (i % 2), 65, 0, a -> a.setAge(-20000));
			}
			afloat(WildAnimals.DUCK, -0.4, -1.9, 50, 0, a -> a.setKind(Duck.DRAKE));
		});
		scene("swans", "spring 5", 2200, 7, 6, 1.5, () -> {
			pond(2);
			for (int i = 0; i < 3; i++) {
				int n = i;
				afloat(WildAnimals.SWAN, -1.9 + i * 1.8, -1 - 0.5 * (i % 2), 60 - i * 15, 0, a -> {
					a.setCoat(n);
					if (n == 0) {
						a.act(Swan.PROUD, 0);
					}
				});
			}
			afloat(WildAnimals.SWAN, -0.8, 0.3, 60, 0, a -> a.setAge(-20000));
			afloat(WildAnimals.SWAN, -1.5, 0.5, 60, 0, a -> a.setAge(-20000));
		});
		scene("herons", "summer 4", 2200, 7, 5.5, 1.5, () -> {
			pond(1);
			for (int i = 0; i < 3; i++) {
				int n = i;
				afloat(WildAnimals.HERON, -1.6 + i * 1.6, -0.9 - 0.4 * (i % 2), 50 - i * 25, 0.89, a -> {
					a.setCoat(n);
					if (n == 1) {
						a.setKind(Heron.FISH);
					}
				});
			}
		});
		scene("kingfishers", "summer 4", 2200, 2, 2, 1.2, () -> {
			Direction along = Direction.getApproximateNearest(left);
			WildTest.on(server, s -> {
				for (int i = -2; i <= 2; i++) {
					s.level().setBlockAndUpdate(spot.relative(along, i), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, along.getAxis()));
				}
				return 0;
			});
			for (int i = 0; i < 3; i++) {
				int n = i;
				add(WildAnimals.KINGFISHER, 0, 0, new int[]{-35, 35, 45}[i], a -> {
					a.setCoat(n);
					a.setKind(n == 1 ? Kingfisher.FISH : 0);
					a.setPos(Vec3.atBottomCenterOf(spot).add(0, 1, 0).add(Vec3.atLowerCornerOf(along.getUnitVec3i()).scale(n * 0.55 - 0.55)));
				});
			}
		});
		clearing = false;
	}

	private static final int OPEN = 0, FLOOR = 1, TOP = 2;

	private void sea() {
		var warm = List.of(net.minecraft.world.level.biome.Biomes.WARM_OCEAN);
		var mild = List.of(net.minecraft.world.level.biome.Biomes.DEEP_LUKEWARM_OCEAN, net.minecraft.world.level.biome.Biomes.DEEP_OCEAN);
		water("sea_humpback", mild, "winter 4", 6000, 20, OPEN, 19, 1, () -> {
			swim(WildAnimals.HUMPBACK_WHALE, 0, -2, -1, 55, a -> { });
			swim(WildAnimals.HUMPBACK_WHALE, 3.5, 1.5, 3, 55, a -> a.setAge(-20000));
		});
		water("sea_blue", mild, "summer 4", 6000, 24, OPEN, 24, 1, () -> swim(WildAnimals.BLUE_WHALE, 0, -2, 0, 55, a -> { }));
		water("sea_sperm", mild, "summer 4", 6000, 24, OPEN, 20, 0, () -> {
			swim(WildAnimals.SPERM_WHALE, 2, -2, 1, 50, a -> { });
			swim(WildAnimals.SPERM_WHALE, -4, -9, -3, 60, a -> a.setCoat(1));
		});
		water("sea_orcas", mild, "summer 4", 6000, 18, OPEN, 13, 1, () -> {
			swim(WildAnimals.ORCA, 2.5, 0, 0.5, 55, a -> { });
			swim(WildAnimals.ORCA, -2, -2, -0.5, 60, a -> a.setKind(Whale.COW));
			swim(WildAnimals.ORCA, -2.5, 1.5, 1.6, 60, a -> a.setAge(-20000));
			swim(WildAnimals.ORCA, 0, -7, 2, 50, a -> {
				a.setKind(Whale.COW);
				a.setCoat(1);
			});
		});
		water("sea_great_white", mild, "summer 4", 6000, 16, OPEN, 9, 0.5, () -> {
			swim(WildAnimals.GREAT_WHITE_SHARK, 0.5, 0, 0, 40, a -> { });
			swim(WildAnimals.GREAT_WHITE_SHARK, -4, -7, 1, 60, a -> a.setCoat(2));
		});
		water("sea_hammerheads", warm, "summer 4", 6000, 10, OPEN, 8, 0.5, () -> {
			for (int i = 0; i < 3; i++) {
				int n = i;
				swim(WildAnimals.HAMMERHEAD_SHARK, 2.4 - i * 2.4, -1.5 * i, 0.9 * i - 0.5, 50, a -> a.setCoat(n % 2));
			}
		});
		water("sea_reef", warm, "summer 4", 6000, 12, OPEN, 7, 2, () -> {
			swim(WildAnimals.REEF_SHARK, 1.3, 1, 0.3, 50, a -> { });
			swim(WildAnimals.REEF_SHARK, -1.4, 0, -0.4, 65, a -> a.setCoat(1));
			swim(WildAnimals.EAGLE_RAY, 0.3, -2.5, 0.2, 35, a -> { });
		});
		water("sea_whale_shark", warm, "summer 4", 6000, 12, OPEN, 15, 0.5, () -> swim(WildAnimals.WHALE_SHARK, 0, 0, -0.5, 50, a -> { }));
		water("sea_mantas", warm, "summer 4", 6000, 12, OPEN, 11, 5, () -> {
			swim(WildAnimals.MANTA_RAY, 2.6, 1, 0, 30, a -> { });
			swim(WildAnimals.MANTA_RAY, -3, -2.5, 0, 45, a -> a.setCoat(1));
		});
		water("sea_stingrays", warm, "summer 4", 6000, 6, FLOOR, 5, 2.4, () -> {
			swim(WildAnimals.STINGRAY, 1, 0, 0.5, 40, a -> { });
			swim(WildAnimals.STINGRAY, -1.2, 0.2, 0, 70, a -> {
				a.setCoat(1);
				a.act(Ray.HIDE, 0);
			});
		});
		water("sea_jellyfish", mild, "summer 4", 6000, 14, OPEN, 6, 0, () -> {
			swim(WildAnimals.LIONS_MANE_JELLYFISH, 1, -0.5, 0.4, 20, a -> { });
			double[][] at = {{-1.6, 0.5, 0.6}, {-2.6, -1, -0.4}, {-0.7, 1, -0.9}, {2.8, 0, -0.6}};
			for (int i = 0; i < 4; i++) {
				int n = i;
				swim(WildAnimals.MOON_JELLYFISH, at[i][0], at[i][1], at[i][2], 0, a -> a.setCoat(n % 2));
			}
		});
		water("sea_night", mild, "summer 4", 18000, 14, OPEN, 5, 0, () -> {
			double[][] at = {{-1.6, 0.5, 0.3}, {-2.4, -2, -0.9}, {-0.5, 0.8, -0.9}, {1.7, 0, -0.5}, {0.8, -1, 0.9}, {2.6, -3, 0.9}};
			for (int i = 0; i < 6; i++) {
				int n = i;
				swim(WildAnimals.NIGHT_LIGHT_JELLYFISH, at[i][0], at[i][1], at[i][2], 0, a -> a.setCoat(n % 3 == 2 ? 1 : 0));
			}
		});
		water("sea_seahorses", warm, "summer 4", 6000, 6, FLOOR, 3.4, 0.9, () -> {
			for (int i = 0; i < 6; i++) {
				int n = i;
				swim(WildAnimals.SEAHORSE, 1.55 - i * 0.62, -0.5 * (i % 2), 0.25, i % 2 == 0 ? 60 : -60, a -> {
					a.setCoat(n);
					if (n > 3) {
						a.act(Seahorse.HOLD, 0);
					}
				});
			}
		});
		// These do it by themselves.
		live("sea_breach", mild, "winter 4", 20, WildAnimals.HUMPBACK_WHALE, 26, 5, w -> w.leapIn(1), w -> w.stage() == Whale.Stage.AIR && w.getDeltaMovement().y < 0.16);
		live("sea_leap", mild, "summer 4", 18, WildAnimals.ORCA, 15, 3, w -> w.leapIn(1), w -> w.stage() == Whale.Stage.AIR && w.getDeltaMovement().y < 0.1);
		live("sea_blow", mild, "summer 4", 22, WildAnimals.BLUE_WHALE, 26, 6, w -> w.breatheIn(1), w -> w.act() == Whale.BLOW && w.motion != null && (w.tickCount & 1) == 0 && w.actLeft() < 9);
		live("sea_fluke", mild, "summer 4", 22, WildAnimals.HUMPBACK_WHALE, 20, 4, w -> w.breatheIn(1), w -> w.act() == Whale.FLUKE && w.actLeft() < 42);
		live("sea_spy", mild, "summer 4", 18, WildAnimals.ORCA, 10, 2, Whale::lookAround, w -> w.act() == Whale.SPY && w.actLeft() < 60);
	}

	/** A picture in the sea: in the open water, over the ground, or at the surface. */
	private void water(String name, List<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>> where, String season, int time, int deep, int mode, double far, double up, Runnable set) {
		if (!name.matches(WildTest.SCENES)) {
			return;
		}
		cmd("season set " + season, "time set " + time, "kill @e[type=!player]");
		place(where, deep, mode, far);
		if (time < 12000) {
			cmd("effect give @a night_vision infinite 0 true");
		}
		set.run();
		Vec3 middle = Vec3.atCenterOf(spot);
		hold(90, p -> look(p, middle.add(front.scale(far)).add(0, up, 0), middle.add(0, mode == FLOOR ? 0.4 : 0, 0)));
		context.takeScreenshot(TestScreenshotOptions.of("wild_look_" + name).withSize(WIDE, HIGH));
		cmd("effect clear @a");
		clear();
	}

	private BlockPos sea;
	private List<?> seaOf;

	private void place(List<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>> where, int deep, int mode, double far) {
		if (seaOf != where) {
			seaOf = where;
			sea = WildTest.on(server, p -> {
				var found = p.level().findClosestBiome3d(b -> where.stream().anyMatch(b::is), p.blockPosition(), 6400, 64, 64);
				WildTest.check(found != null, "no " + where);
				return found.getFirst();
			});
		}
		go(sea, 12);
		context.waitTicks(160);
		boolean ok = WildTest.on(server, p -> {
			var random = net.minecraft.util.RandomSource.create(5);
			var level = p.level();
			double most = -1e9;
			for (int i = 0; i < 4000; i++) {
				int x = sea.getX() + random.nextInt(161) - 80, z = sea.getZ() + random.nextInt(161) - 80;
				SeaAnimal.Water w = SeaAnimal.water(level, x, z);
				if (w == null || w.deep() < deep || where.stream().noneMatch(level.getBiome(new BlockPos(x, (int) w.surface(), z))::is)) {
					continue;
				}
				double turn = random.nextInt(8) * Math.PI / 4, score = mode == FLOOR ? -Math.abs(w.deep() - 11) * 0.4 : -Math.abs(w.deep() - deep - 4) * 0.1;
				Vec3 f = new Vec3(Math.cos(turn), 0, Math.sin(turn));
				int y = mode == FLOOR ? w.bottom() : mode == TOP ? (int) w.surface() : (int) w.surface() - Math.min(10, deep / 2);
				for (double d = -12; d <= far + 2; d += 2) {
					for (int side = -6; side <= 6; side += 3) {
						SeaAnimal.Water q = SeaAnimal.water(level, (int) Math.floor(x + f.x * d - f.z * side * 0.8), (int) Math.floor(z + f.z * d + f.x * side * 0.8));
						if (where.size() == 1 && q != null && d < 1) { // a reef behind them
							var on = level.getBlockState(new BlockPos((int) Math.floor(x + f.x * d - f.z * side * 0.8), q.bottom(), (int) Math.floor(z + f.z * d + f.x * side * 0.8)));
							score += on.is(BlockTags.CORALS) || on.is(BlockTags.CORAL_BLOCKS) || level.getBlockState(new BlockPos((int) Math.floor(x + f.x * d - f.z * side * 0.8), q.bottom() - 1, (int) Math.floor(z + f.z * d + f.x * side * 0.8))).is(BlockTags.CORAL_BLOCKS) ? 3 : 0;
						}
						score -= q == null ? 20 : mode == FLOOR ? d > -5 ? Math.abs(q.bottom() - y) * (d > 0 ? 1.2 : 0.4) : 0 : Math.max(0, q.bottom() + 4 - y) * 2;
					}
				}
				if (score > most) {
					most = score;
					spot = new BlockPos(x, y, z);
					front = f;
					left = new Vec3(f.z, 0, -f.x);
				}
			}
			for (BlockPos q : BlockPos.betweenClosed(spot.offset(-28, mode == FLOOR ? 0 : -7, -28), spot.offset(28, 18, 28))) { // nothing in front of them
				Vec3 d = Vec3.atCenterOf(q).subtract(Vec3.atCenterOf(spot));
				if (d.dot(front) > -5 && Math.abs(d.dot(left)) < 12 && level.getBlockState(q).getCollisionShape(level, q).isEmpty() && level.getBlockState(q).is(net.minecraft.world.level.block.Blocks.KELP) | level.getBlockState(q).is(net.minecraft.world.level.block.Blocks.KELP_PLANT)) {
					level.setBlock(q, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 2 | 16);
				}
			}
			for (BlockPos q : mode == FLOOR ? BlockPos.betweenClosed(spot.offset(-12, 0, -12), spot.offset(12, 12, 12)) : List.<BlockPos>of()) { // and no coral either
				Vec3 d = Vec3.atCenterOf(q).subtract(Vec3.atCenterOf(spot));
				if (d.dot(front) > -2.5 && d.dot(front) < far + 2 && Math.abs(d.dot(left)) < 4.5 && level.getFluidState(q.above()).is(net.minecraft.tags.FluidTags.WATER)) {
					level.setBlock(q, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 2 | 16);
				}
			}
			WildTest.log("sea spot " + spot + " " + most);
			return most > -1e9;
		});
		WildTest.check(ok, "nowhere deep enough");
	}

	private void swim(EntityType<? extends WildAnimal> type, double side, double near, double high, float turn, Consumer<WildAnimal> set) {
		WildTest.on(server, p -> {
			WildAnimal a = type.create(p.level(), EntitySpawnReason.EVENT);
			a.setNoAi(true);
			set.accept(a);
			Vec3 v = Vec3.atCenterOf(spot).add(left.scale(-side)).add(front.scale(near));
			a.snapTo(v.x, v.y + high - a.getBbHeight() / 2, v.z, 0, 0);
			face(a, turn);
			a.setPersistenceRequired();
			p.level().addFreshEntity(a);
			cast.add(a);
			return 0;
		});
	}

	/** One that lives, seen from above the water when it does something. */
	private void live(String name, List<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>> where, String season, int deep, EntityType<Whale> type, double far, double up, Consumer<Whale> start, java.util.function.Predicate<Whale> now) {
		if (!name.matches(WildTest.SCENES)) {
			return;
		}
		cmd("season set " + season, "time set 2200", "kill @e[type=!player]");
		place(where, deep, OPEN, far);
		double top = WildTest.on(server, p -> SeaAnimal.water(p.level(), spot.getX(), spot.getZ()).surface());
		swim(type, 0, 0, 0, 70, a -> { });
		Whale w = (Whale) cast.getFirst();
		WildTest.on(server, p -> {
			w.setNoAi(false);
			start.accept(w);
			return 0;
		});
		for (int i = 0; i < 1600; i++) {
			int n = i;
			boolean done = WildTest.on(server, p -> {
				if (n % 500 == 499 && w.stage() == Whale.Stage.SWIM) {
					start.accept(w);
				}
				Vec3 m = w.position();
				Vec3 beside = new Vec3(-w.forward().z, 0, w.forward().x);
				if (beside.dot(front) < 0) {
					beside = beside.scale(-1);
				}
				look(p, new Vec3(m.x, top, m.z).add(beside.scale(far)).add(0, up, 0), new Vec3(m.x, Math.max(m.y + 1, top), m.z));
				return now.test(w);
			});
			context.waitTick();
			if (done) {
				context.takeScreenshot(TestScreenshotOptions.of("wild_look_" + name).withSize(WIDE, HIGH));
				clear();
				return;
			}
		}
		WildTest.check(false, name + " never happened: " + w.stage() + w.position());
	}

	/** A picture every tick. The camera stays, and turns after the first of the cast. */
	private void film(String name, String season, int radius, double far, double up, int ticks, Runnable set, java.util.function.IntConsumer act) {
		if (!name.matches(WildTest.SCENES)) {
			return;
		}
		cmd("season set " + season, "time set 2200", "kill @e[type=!player]");
		go(wood, 20);
		WildTest.on(server, p -> {
			find(p.level(), radius, far, up);
			return 0;
		});
		set.run();
		Vec3 from = Vec3.atBottomCenterOf(spot).add(front.scale(far)).add(0, up, 0), middle = Vec3.atBottomCenterOf(spot).add(0, up * 0.6, 0);
		Vec3[] aim = {middle};
		for (int i = -40; i < ticks; i++) {
			int t = i;
			WildTest.on(server, p -> {
				if (t >= 0) {
					act.accept(t);
				}
				cast.forEach(a -> a.setOnGround(true));
				Vec3 who = cast.getFirst().position().add(0, up * 0.5, 0);
				aim[0] = aim[0].lerp(middle.lerp(who, name.equals("film_squirrel") ? 0.6 : 0.4), t < -1 ? 1 : 0.15);
				look(p, from, aim[0]);
				return 0;
			});
			context.waitTick();
			if (t >= 0) {
				context.takeScreenshot(TestScreenshotOptions.of(String.format("%s_%03d", name, t)).withSize(960, 540));
			}
		}
		clear();
	}

	private void den() {
		if (!"den".matches(WildTest.SCENES)) {
			return;
		}
		scene("den", "winter 5", 2500, 4, 6.5, 1.6, () -> {
			WildTest.on(server, p -> {
				for (BlockPos b : BlockPos.betweenClosed(spot.offset(-4, 0, -4), spot.offset(4, 4, 4))) {
					Vec3 d = Vec3.atBottomCenterOf(b).subtract(Vec3.atBottomCenterOf(spot)).add(front.scale(1.2));
					double along = d.dot(front), side = d.dot(left), up = b.getY() - spot.getY();
					boolean rock = along * along / 9 + side * side / 14 + up * up / 11 < 1.05, hollow = along > -1.4 && Math.abs(side) < 2 - up * 0.3 && up < 2;
					if (rock && !hollow) {
						p.level().setBlockAndUpdate(b, (b.hashCode() % 3 == 0 ? net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE : net.minecraft.world.level.block.Blocks.STONE).defaultBlockState());
					}
				}
				return 0;
			});
			add(WildAnimals.BEAR, 0, 0, 65, a -> {
				Vec3 v = Vec3.atBottomCenterOf(spot).add(front.scale(-0.7));
				a.setPos(v.x, spot.getY(), v.z);
				a.act(Bear.SLEEP, 0);
			});
		});
	}

	/** One runs up a tree, by itself. */
	private void climber() {
		if (!"climber".matches(WildTest.SCENES)) {
			return;
		}
		scene("climber", "summer 4", 2200, 3, 4, 1.6, () -> {
			WildTest.on(server, p -> {
				for (int y = 0; y < 9; y++) {
					p.level().setBlockAndUpdate(spot.above(y), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
				}
				return 0;
			});
			for (int i = 0; i < 2; i++) {
				int n = i;
				add(WildAnimals.SQUIRREL, 0, 0, 0, a -> {
					Direction d = Direction.getApproximateNearest(front.add(left.scale(0.1)));
					d = n == 0 ? d : d.getClockWise().getUnitVec3().dot(front) > 0 ? d.getClockWise() : d.getCounterClockWise();
					a.setPos(spot.getX() + 0.5 + d.getStepX() * 0.72, spot.getY() + 1.2 + n * 0.8, spot.getZ() + 0.5 + d.getStepZ() * 0.72);
					a.setYRot(d.getOpposite().toYRot());
					((Squirrel) a).go(n == 0 ? Squirrel.Way.UP : Squirrel.Way.DOWN);
				});
			}
		});
	}

	private void geese() {
		if (!"geese".matches(WildTest.SCENES)) {
			return;
		}
		cmd("season set fall 4", "time set 11200", "gamerule spawn_mobs true");
		go(wood, 25);
		context.waitTicks(120);
		cmd("kill @e[type=!player]");
		WildTest.on(server, p -> WildSpawns.flock(p.level(), p, true));
		for (int i = 0; i < 60; i++) {
			context.waitTicks(8);
			int n = i;
			boolean there = WildTest.on(server, p -> {
				List<WildGoose> all = p.level().getEntitiesOfClass(WildGoose.class, p.getBoundingBox().inflate(200), WildGoose::isMigrating);
				if (all.isEmpty()) {
					return false;
				}
				Vec3 first = all.stream().map(g -> g.position()).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / all.size()).add(0, 0, 2);
				look(p, new Vec3(first.x - 7, first.y - 9, first.z + 11), first);
				return n > 8;
			});
			if (there) {
				context.waitTicks(1);
				context.takeScreenshot(TestScreenshotOptions.of("wild_look_geese").withSize(WIDE, HIGH));
				Vec3[] from = {null};
				for (int k = 0; k < 46; k++) {
					WildTest.on(server, p -> {
						List<WildGoose> all = p.level().getEntitiesOfClass(WildGoose.class, p.getBoundingBox().inflate(200), WildGoose::isMigrating);
						Vec3 mid = all.stream().map(g -> g.position()).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / Math.max(1, all.size()));
						if (from[0] == null) {
							from[0] = mid.add(-9, -11, 17);
						}
						look(p, from[0], mid);
						return 0;
					});
					context.waitTick();
					context.takeScreenshot(TestScreenshotOptions.of(String.format("film_geese_%03d", k)).withSize(960, 540));
				}
				break;
			}
		}
		cmd("gamerule spawn_mobs false");
	}

	private void village() {
		if (!"village".matches(WildTest.SCENES)) {
			return;
		}
		BlockPos village = WildTest.on(server, p -> p.level().findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 60, false));
		cmd("season set spring 6", "time set 2000", "gamerule spawn_mobs true", "gamemode creative @a");
		go(village, 25);
		WildTest.on(server, p -> {
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
			return 0;
		});
		for (int i = 0; i < 80 && WildTest.on(server, p -> nest(p) == null); i++) {
			context.waitTicks(20);
		}
		StorkNest nest = WildTest.on(server, Look::nest);
		WildTest.check(nest != null, "no nest");
		cmd("gamerule spawn_mobs false", "gamemode spectator @a");
		WildTest.on(server, p -> {
			for (Stork s : p.level().getEntitiesOfClass(Stork.class, nest.getBoundingBox().inflate(200))) {
				s.discard();
			}
			front = new Vec3(0.75, 0, 0.66);
			for (double a = 0; a < 6.3; a += 0.4) { // where nothing stands before it
				Vec3 d = new Vec3(Math.cos(a), 0.28, Math.sin(a)).normalize();
				if (p.level().clip(new ClipContext(nest.position().add(0, 0.8, 0), nest.position().add(d.scale(16)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
					front = d;
					break;
				}
			}
			return 0;
		});
		spot = nest.blockPosition();
		left = new Vec3(front.z, 0, -front.x);
		for (int i = 0; i < 3; i++) {
			int n = i;
			add(WildAnimals.STORK, 0, 0, 0, a -> {
				a.setPos(nest.position().add(left.scale(n == 2 ? 0 : n == 0 ? 0.45 : -0.45)).add(0, StorkNest.HIGH, 0));
				face(a, n == 0 ? 60 : n == 1 ? -70 : 10);
				if (n == 2) {
					a.setAge(-20000);
					a.setPos(a.position().add(front.x * 0.4, 0, front.z * 0.4));
				} else if (n == 0) {
					a.act(Stork.CLATTER, 0);
				}
			});
		}
		for (int i = 0; i < 2; i++) {
			double far = i == 0 ? 6 : 13;
			hold(40, p -> look(p, nest.position().add(front.scale(far)).add(0, 0.6, 0), nest.position().add(0, i(far), 0)));
			context.takeScreenshot(TestScreenshotOptions.of("wild_look_stork" + i).withSize(WIDE, HIGH));
		}
		WildTest.on(server, p -> {
			cast.get(0).act(0, 0);
			return 0;
		});
		for (int k = 0; k < 90; k++) {
			int n = k;
			WildTest.on(server, p -> {
				if (n == 20 || n == 26) {
					cast.get(n == 20 ? 0 : 1).act(Stork.CLATTER, 54);
				}
				cast.forEach(a -> a.setOnGround(true));
				look(p, nest.position().add(front.scale(6)).add(0, 0.6, 0), nest.position().add(0, 0.9, 0));
				return 0;
			});
			context.waitTick();
			context.takeScreenshot(TestScreenshotOptions.of(String.format("film_stork_%03d", k)).withSize(960, 540));
		}
		clear();
	}

	private static double i(double far) {
		return far > 8 ? 0 : 0.9;
	}

	private static StorkNest nest(ServerPlayer p) {
		return p.level().getEntitiesOfClass(StorkNest.class, p.getBoundingBox().inflate(150)).stream().findFirst().orElse(null);
	}

	private void scene(String name, String season, int time, int radius, double far, double up, Runnable set) {
		if (!name.matches(WildTest.SCENES)) {
			return;
		}
		cmd("season set " + season, "time set " + time, "kill @e[type=!player]");
		go(wood, 20);
		WildTest.on(server, p -> {
			find(p.level(), radius, far, up);
			return 0;
		});
		set.run();
		hold(70, p -> look(p, Vec3.atBottomCenterOf(spot).add(front.scale(far)).add(0, up, 0), Vec3.atBottomCenterOf(spot).add(0, up * 0.62, 0)));
		context.takeScreenshot(TestScreenshotOptions.of("wild_look_" + name).withSize(WIDE, HIGH));
		for (int i = 1; i < 5 && name.equals("snowy"); i++) { // they look here and there
			context.waitTicks(23);
			context.takeScreenshot(TestScreenshotOptions.of("wild_look_" + name + i).withSize(WIDE, HIGH));
		}
		clear();
	}

	private void hold(int ticks, Consumer<ServerPlayer> camera) {
		for (int i = 0; i < ticks; i++) {
			int n = i;
			WildTest.on(server, p -> {
				if (n == ticks - 26) {
					later.run();
				}
				cast.forEach(a -> a.setOnGround(true));
				camera.accept(p);
				return 0;
			});
			context.waitTick();
		}
	}

	private static void look(ServerPlayer p, Vec3 from, Vec3 to) {
		Vec3 d = to.subtract(from);
		p.connection.teleport(from.x, from.y - p.getEyeHeight(), from.z, (float) (Math.atan2(d.z, d.x) * 180 / Math.PI) - 90, (float) (-Math.atan2(d.y, d.horizontalDistance()) * 180 / Math.PI));
	}

	/** Even ground among trees with a free view of it. */
	private void find(ServerLevel level, int radius, double far, double up) {
		double most = -1e9;
		var random = net.minecraft.util.RandomSource.create(7);
		for (int i = 0; i < 3000; i++) {
			int x = wood.getX() + random.nextInt(141) - 70, z = wood.getZ() + random.nextInt(141) - 70;
			if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
				continue;
			}
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos p = new BlockPos(x, y, z);
			var on = level.getBlockState(p.below());
			if (!level.getFluidState(p).isEmpty() || level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)) {
				continue;
			}
			boolean shore = coast && (on.is(BlockTags.ICE) || on.is(BlockTags.SNOW) || on.is(BlockTags.SAND) || on.is(BlockTags.BASE_STONE_OVERWORLD));
			if (!shore && !level.getBlockState(p.below()).is(BlockTags.DIRT) && !level.getBlockState(p.below()).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) {
				continue;
			}
			double score = 0;
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					score -= 3 * Math.abs(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - y);
				}
			}
			if (score < most) {
				continue;
			}
			for (int k = 0; k < 8; k++) {
				double a = k * Math.PI / 4;
				Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a)), mid = Vec3.atBottomCenterOf(p).add(0, 0.6, 0);
				var hit = level.clip(new ClipContext(mid.add(d.scale(far + 1)).add(0, up, 0), mid, ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty()));
				if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS || clearing && !isClear(level, mid, d, radius, far, up)) {
					continue;
				}
				int trees = 0;
				for (int r = 4; r < 20; r += 2) {
					for (int s = -6; s <= 6; s += 2) {
						Vec3 b = mid.add(d.scale(-r)).add(d.z * s, 1.5, -d.x * s);
						if (coast) {
							BlockPos q = BlockPos.containing(b);
							trees += level.getFluidState(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q).below()).isEmpty() ? 0 : 2;
							continue;
						}
						trees += level.getBlockState(BlockPos.containing(b)).is(BlockTags.LOGS) ? 3 : level.getBlockState(BlockPos.containing(b).above(4)).is(BlockTags.LEAVES) ? 1 : 0;
					}
				}
				if (score + trees > most) {
					most = score + trees;
					spot = p;
					front = d;
					left = new Vec3(d.z, 0, -d.x);
				}
			}
		}
		if (clearing) { // no ferns before their legs
			for (BlockPos q : BlockPos.betweenClosed(spot.offset(-9, -2, -9), spot.offset(9, 3, 9))) {
				var there = level.getBlockState(q);
				if (there.getCollisionShape(level, q).isEmpty() && level.getFluidState(q).isEmpty() && !there.is(net.minecraft.world.level.block.Blocks.SNOW)) {
					level.setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
				}
			}
		}
		if (clearing && !coast && net.livingseasons.season.SeasonClock.season() == net.livingseasons.season.Season.WINTER) { // the first snow of the year has fallen
			for (BlockPos q : BlockPos.betweenClosed(spot.offset(-40, 0, -40), spot.offset(40, 0, 40))) {
				BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q);
				var snow = net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState();
				if (level.getBlockState(top).canBeReplaced() && !level.getBlockState(top).is(snow.getBlock()) && level.getFluidState(top).isEmpty() && snow.canSurvive(level, top)) {
					level.setBlockAndUpdate(top, snow);
				}
			}
		}
		while (!level.getBlockState(spot).getCollisionShape(level, spot).isEmpty()) { // deep snow
			spot = spot.above();
		}
		WildTest.log("spot " + spot + " " + most);
	}

	private static boolean isClear(ServerLevel level, Vec3 mid, Vec3 d, int radius, double far, double up) {
		Vec3 eye = mid.add(d.scale(far + 1)).add(0, up, 0);
		for (int s = -radius; s <= radius; s++) {
			for (int h = 0; h < 3; h++) {
				Vec3 to = mid.add(d.z * s, h * up * 0.6, -d.x * s);
				if (level.clip(new ClipContext(eye, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty())).getType() != net.minecraft.world.phys.HitResult.Type.MISS && level.clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty())).getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
					return false;
				}
			}
		}
		return true;
	}

	/** So far to the left of the picture's middle and so far to the front. */
	private Vec3 at(double side, double near) {
		Vec3 v = Vec3.atBottomCenterOf(spot).add(left.scale(-side)).add(front.scale(near));
		return new Vec3(v.x, WildTest.<Double>on(server, p -> {
			BlockPos q = p.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(v));
			double y = q.getY();
			for (var shape = p.level().getBlockState(q).getCollisionShape(p.level(), q); !shape.isEmpty(); q = q.above(), shape = p.level().getBlockState(q).getCollisionShape(p.level(), q)) {
				y = q.getY() + shape.max(Direction.Axis.Y);
			}
			return y;
		}), v.z);
	}

	/** Turned that many degrees away from the camera. */
	private <T extends WildAnimal> void add(EntityType<T> type, double side, double near, float turn, Consumer<WildAnimal> set) {
		Vec3 at = at(side, near);
		WildTest.on(server, p -> {
			T a = type.create(p.level(), EntitySpawnReason.EVENT);
			a.setNoAi(true);
			a.snapTo(at.x, at.y, at.z, 0, 0);
			face(a, turn);
			a.setPersistenceRequired();
			set.accept(a);
			a.yBodyRot = a.yHeadRot = a.getYRot();
			a.setOnGround(true);
			p.level().addFreshEntity(a);
			cast.add(a);
			return 0;
		});
	}

	private <T extends WildAnimal> WildAnimal coat(EntityType<T> type, double side, double near, float turn, int coat, int kind) {
		add(type, side, near, turn, a -> {
			a.setKind(kind);
			a.setCoat(coat);
		});
		return cast.getLast();
	}

	private void face(WildAnimal a, float turn) {
		a.setYRot((float) (Math.atan2(front.z, front.x) * 180 / Math.PI) - 90 + turn);
		a.yBodyRot = a.yHeadRot = a.getYRot();
	}

	private void clear() {
		WildTest.on(server, p -> {
			cast.forEach(WildAnimal::discard);
			cast.clear();
			later = () -> { };
			return 0;
		});
	}

	private void go(BlockPos at, int up) {
		WildTest.on(server, p -> {
			p.level().getChunk(at);
			p.teleportTo(p.level(), at.getX() + 0.5, p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) + up, at.getZ() + 0.5, java.util.Set.of(), 0, 30, true);
			return 0;
		});
		context.waitTicks(60);
	}

	private void cmd(String... commands) {
		for (String c : commands) {
			server.runCommand(c);
		}
	}
}
