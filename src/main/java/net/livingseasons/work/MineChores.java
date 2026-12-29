package net.livingseasons.work;

import net.livingseasons.people.HomeVillages;
import net.livingseasons.work.Mine.Dig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** What miners do: dig the shaft and the levels of a mine, and when there is nothing left to dig, work on the walls. */
final class MineChores {
	/** Of these they bring only so many. The rest is left as waste, or the storehouse would hold nothing else. */
	private static final Set<Item> STONES = Set.of(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.GRAVEL, Items.SAND, Items.RED_SAND, Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.TUFF, Items.CLAY_BALL,
		Items.CALCITE, Items.SANDSTONE, Items.RED_SANDSTONE, Items.FLINT);
	private static final int PLENTY = 512;

	private MineChores() {
	}

	static void look(Site site, Consumer<Chore> found) {
		Works works = site.works();
		Mine mine = works == null ? null : works.mine(site.post.pos());
		if (mine == null) {
			return;
		}
		int levels = mine.levels(site.level);
		Rank open = null;
		for (int branch = 0; branch <= levels; branch++) {
			Dig dig = mine.next(site.level, branch);
			if (dig != null) {
				found.accept(new Digging(mine, dig));
				open = open == null || dig.from().compareTo(open) < 0 ? dig.from() : open;
			}
		}
		RandomSource random = site.level.getRandom();
		for (int i = 0; i < 6; i++) {
			int deepest = 0;
			while (deepest < levels && mine.dug(deepest + 1) > 1) {
				deepest++;
			}
			if (deepest == 0) {
				return;
			}
			int floor = 1 + random.nextInt(deepest);
			found.accept(new Quarry(mine, floor, 1 + random.nextInt(mine.dug(floor) - 1), open));
		}
	}

	private static void earn(Hand hand, ItemStack stack) {
		if (STONES.contains(stack.getItem())) {
			Store store = hand.store();
			if (store != null && store.count(stack.getItem()) >= Math.max(PLENTY, hand.works().orders().getOrDefault(stack.getItem(), 0))) {
				return;
			}
			hand.carry(stack);
		} else {
			hand.earn(stack);
		}
	}

	private static void chips(Hand hand, Vec3 at, BlockState state) {
		hand.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y, at.z, 6, 0.3, 0.3, 0.3, 0.05);
		state.getSounds(hand.level).hitSound().ifPresent(sound -> hand.level.playSound(null, BlockPos.containing(at), sound.value(), SoundSource.NEUTRAL, 0.5f, 0.8f));
	}

	private static final class Digging extends Chore {
		private final Mine mine;
		private final Dig dig;
		private int next;

		Digging(Mine mine, Dig dig) {
			super(dig.branch() == 0 ? "dig_shaft" : "dig_tunnel", dig.cells().getFirst(), 20 + dig.cells().size() * 14, 4 + dig.cells().size() / 3, Math.max(1, dig.cells().size() / 5), null);
			this.mine = mine;
			this.dig = dig;
			from = dig.from();
			reach = 3;
		}

		@Override
		boolean ready(Hand hand) {
			Mine now = hand.works().mines().stream().filter(m -> m.top().equals(mine.top())).findFirst().orElse(null);
			return now != null && now.dug(dig.branch()) == dig.count();
		}

		@Override
		boolean begin(Hand hand) {
			next = 0;
			return true;
		}

		@Override
		Vec3 where() {
			return dig.stand();
		}

		@Override
		void during(Hand hand, int tick, int all) {
			if (tick % 8 == 0 && next < dig.cells().size()) {
				BlockPos pos = dig.cells().get(next);
				BlockState state = hand.level.getBlockState(pos);
				if (!state.isAir()) {
					chips(hand, Vec3.atCenterOf(pos), state);
				}
			}
			while (next < dig.cells().size() && next * all < tick * dig.cells().size()) {
				take(hand, dig.cells().get(next++));
			}
		}

		private void take(Hand hand, BlockPos pos) {
			ServerLevel level = hand.level;
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || !Mine.canDig(level, pos)) {
				return;
			}
			mine.seal(level, pos);
			if (state.getFluidState().isEmpty()) {
				Block.getDrops(state, level, pos, null, hand.self, hand.fittingTool()).forEach(drop -> earn(hand, drop));
				level.destroyBlock(pos, false, hand.self);
			} else {
				level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}
			for (Direction d : Direction.values()) {
				vein(hand, pos.relative(d));
			}
		}

		/** Ore that shows in a wall is taken with all that hangs together, and the hole is filled again. */
		private void vein(Hand hand, BlockPos from) {
			ArrayDeque<BlockPos> open = new ArrayDeque<>(List.of(from));
			for (int n = 0; n < 24 && !open.isEmpty(); ) {
				BlockPos pos = open.poll();
				BlockState state = hand.level.getBlockState(pos);
				if (!mine.covers(pos) || !Mine.isOre(state) || !Mine.canDig(hand.level, pos)) {
					continue;
				}
				n++;
				Block.getDrops(state, hand.level, pos, null, hand.self, hand.fittingTool()).forEach(drop -> earn(hand, drop));
				hand.level.setBlockAndUpdate(pos, Mine.rubble(pos));
				for (Direction d : Direction.values()) {
					open.add(pos.relative(d));
				}
			}
		}

		@Override
		void finish(Hand hand) {
			while (next < dig.cells().size()) {
				take(hand, dig.cells().get(next++));
			}
			mine.furnish(hand.level, dig);
			// Someone else may have dug on another level meanwhile.
			Works works = hand.works();
			Mine now = works.mines().stream().filter(m -> m.top().equals(mine.top())).findFirst().orElse(mine).done(dig.branch(), dig.count() + 1);
			works.with(now).save(hand.level.getServer());
			hand.site.again();
			if (dig.branch() > 0 && dig.count() + 1 == Mine.LEVEL) {
				HomeVillages.residents(hand.level.getServer(), hand.town()).forEach(p -> net.livingseasons.deeds.Deeds.max(p, "max/mine", now.finished()));
			}
		}
	}

	/** Never runs dry, but gives less than new rock. */
	private static final class Quarry extends Chore {
		private final Vec3 stand;
		private final int floor;
		private final Rank digs;

		Quarry(Mine mine, int floor, int piece, Rank digs) {
			super("quarry", BlockPos.containing(mine.inTunnel(floor, piece)), 170, 5, 1, null);
			this.floor = floor;
			this.digs = digs;
			stand = mine.inTunnel(floor, piece);
			from = Mine.rank(floor);
		}

		@Override
		Vec3 where() {
			return stand;
		}

		/** Only for those who have nothing to dig. */
		@Override
		boolean ready(Hand hand) {
			return digs == null || hand.rank().compareTo(digs) < 0 || hand.chore == this;
		}

		@Override
		void during(Hand hand, int tick, int all) {
			if (tick % 10 == 0) {
				chips(hand, stand.add(0, 1.2, 0).add(hand.self.getLookAngle().multiply(0.8, 0, 0.8)), hand.level.getBlockState(BlockPos.containing(stand).below()));
			}
		}

		@Override
		void finish(Hand hand) {
			RandomSource random = hand.level.getRandom();
			int y = at.getY();
			earn(hand, new ItemStack(Mine.rubble(at).getBlock(), 3 + random.nextInt(3)));
			float roll = random.nextFloat();
			Item[] finds = {Items.COAL, Items.RAW_COPPER, Items.RAW_IRON, Items.RAW_GOLD, Items.REDSTONE, Items.LAPIS_LAZULI, Items.DIAMOND};
			// The deeper, the better. Diamonds stay something to look for yourself.
			float[] chances = {y > 0 ? 0.22f : 0.06f, y > 0 ? 0.1f : 0.04f, 0.16f, y < 30 ? 0.05f : 0.01f, y < 16 ? 0.08f : 0, y < 40 ? 0.04f : 0, y < 0 && hand.rank() == Rank.MASTER ? 0.003f : 0};
			for (int i = 0; i < finds.length; i++) {
				roll -= chances[i];
				if (roll < 0) {
					int most = finds[i] == Items.DIAMOND ? 1 : finds[i] == Items.REDSTONE || finds[i] == Items.LAPIS_LAZULI ? 5 : 2;
					hand.earn(new ItemStack(finds[i], 1 + random.nextInt(most)));
					break;
				}
			}
		}
	}

	/** Up to the daylight at the end of the day. */
	static Chore climb(Mine mine) {
		return new Chore("climb", BlockPos.containing(mine.entrance()), 2, 0, 0, null) {
			@Override
			boolean ready(Hand hand) {
				return true;
			}

			@Override
			boolean must() {
				return true;
			}

			@Override
			Vec3 where() {
				return mine.entrance();
			}

			@Override
			void finish(Hand hand) {
				// If the way was blocked, they are helped up.
				if (mine.isInside(hand.self.position())) {
					hand.self.snapTo(mine.entrance());
				}
			}
		};
	}
}
