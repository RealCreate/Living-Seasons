package net.livingseasons.storage;

import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What a craft pipe does: it reads its scrolls and works at every crafting table and furnace it touches. */
final class CraftWork {
	static final int SCROLLS = 9;
	private static final int EVERY = 5, ROUNDS = 2, BATCH = 8;

	private final PipeEntity pipe;
	final SimpleContainer scrolls = new SimpleContainer(SCROLLS) {
		@Override
		public void setChanged() {
			super.setChanged();
			pipe.set();
		}

		@Override
		public boolean stillValid(net.minecraft.world.entity.player.Player player) {
			return net.minecraft.world.Container.stillValidBlockEntity(pipe, player);
		}
	};

	CraftWork(PipeEntity pipe) {
		this.pipe = pipe;
	}

	private List<Pattern> patterns() {
		List<Pattern> out = new ArrayList<>();
		for (ItemStack scroll : scrolls.getItems()) {
			Pattern pattern = scroll.get(Vaults.PATTERN);
			if (pattern != null) {
				out.add(pattern);
			}
		}
		return out;
	}

	private int tables(ServerLevel level) {
		int n = 0;
		for (Direction side : Direction.values()) {
			n += PipeBlock.open(pipe.getBlockState(), side) && level.getBlockState(pipe.getBlockPos().relative(side)).is(Blocks.CRAFTING_TABLE) ? 1 : 0;
		}
		return n;
	}

	private List<Direction> furnaces(ServerLevel level) {
		List<Direction> out = new ArrayList<>();
		for (Direction side : Direction.values()) {
			if (PipeBlock.open(pipe.getBlockState(), side) && level.getBlockEntity(pipe.getBlockPos().relative(side)) instanceof AbstractFurnaceBlockEntity) {
				out.add(side);
			}
		}
		return out;
	}

	void offerTo(Net net) {
		ServerLevel level = (ServerLevel) pipe.getLevel();
		boolean table = tables(level) > 0, furnace = !furnaces(level).isEmpty();
		for (Pattern pattern : patterns()) {
			if (pattern.smelt() ? furnace : table) {
				net.skills.putIfAbsent(pattern.result(), new Net.Skill(pattern, this));
			}
		}
	}

	void tick(ServerLevel level) {
		if ((level.getGameTime() + pipe.getBlockPos().hashCode()) % EVERY != 0 || scrolls.isEmpty()) {
			return;
		}
		Net net = Nets.at(level, pipe.getBlockPos(), pipe.owner());
		if (net == null) {
			return;
		}
		List<Crafts.Job> jobs = Crafts.jobs(net);
		if (jobs.isEmpty()) {
			return;
		}
		List<Pattern> patterns = patterns();
		int rounds = tables(level) * ROUNDS;
		List<Direction> furnaces = furnaces(level);
		for (Crafts.Job job : jobs) {
			for (Crafts.Step step : job.steps) {
				if (step.done() || !patterns.contains(step.pattern)) {
					continue;
				}
				if (step.pattern.smelt()) {
					for (Direction side : furnaces) {
						cook(level, net, job, step, side);
					}
				} else {
					while (rounds > 0 && job.ready(step) > 0 && craft(level, job, step)) {
						rounds--;
					}
				}
			}
		}
	}

	private boolean craft(ServerLevel level, Crafts.Job job, Crafts.Step step) {
		List<ItemStack> over = new ArrayList<>();
		ItemStack made = step.pattern.craft(level, over);
		if (made.isEmpty() || !step.pattern.result().matches(made)) {
			// The recipe is not what it was when the scroll was written. The order can only be called off.
			return false;
		}
		for (Map.Entry<ItemVariant, Long> need : step.pattern.needs().entrySet()) {
			job.add(need.getKey(), -need.getValue());
		}
		job.add(ItemVariant.of(made), made.getCount());
		over.forEach(s -> job.add(ItemVariant.of(s), s.getCount()));
		step.left--;
		job.moved(level.getServer());
		var at = pipe.getBlockPos();
		level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(made)), at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, 2, 0.1, 0.1, 0.1, 0.02);
		return true;
	}

	private void cook(ServerLevel level, Net net, Crafts.Job job, Crafts.Step step, Direction side) {
		var at = pipe.getBlockPos().relative(side);
		if (!(level.getBlockEntity(at) instanceof AbstractFurnaceBlockEntity furnace)) {
			return;
		}
		Pattern pattern = step.pattern;
		if (step.cooking > 0) {
			Storage<ItemVariant> out = ItemStorage.SIDED.find(level, at, Direction.DOWN);
			if (out != null) {
				try (Transaction t = Transaction.openOuter()) {
					long n = out.extract(pattern.result(), step.cooking * pattern.count(), t) / pattern.count();
					t.abort();
					if (n > 0) {
						try (Transaction again = Transaction.openOuter()) {
							out.extract(pattern.result(), n * pattern.count(), again);
							again.commit();
						}
						job.add(pattern.result(), n * pattern.count());
						step.cooking -= n;
						job.moved(level.getServer());
					}
				}
			}
		}
		ItemVariant raw = pattern.grid().getFirst();
		long n = Math.min(BATCH, job.ready(step));
		if (n > 0 && furnace.getItem(0).getCount() < BATCH && works(level, furnace, pattern)) {
			Storage<ItemVariant> in = ItemStorage.SIDED.find(level, at, Direction.UP);
			if (in != null) {
				try (Transaction t = Transaction.openOuter()) {
					n = in.insert(raw, n, t);
					t.commit();
				}
				if (n > 0) {
					job.add(raw, -n);
					step.left -= n;
					step.cooking += n;
					job.moved(level.getServer());
				}
			}
		}
		// Without fuel nothing happens, so it brings some coal along.
		if (step.cooking > 0 && furnace.getItem(1).isEmpty() && !furnace.getItem(0).isEmpty()) {
			for (ItemVariant fuel : List.of(ItemVariant.of(Items.COAL), ItemVariant.of(Items.CHARCOAL))) {
				long got = net.take(fuel, 1);
				if (got > 0) {
					furnace.setItem(1, fuel.toStack((int) got));
					furnace.setChanged();
					break;
				}
			}
		}
	}

	/** A blast furnace melts no sand, and a smoker no iron. */
	private static boolean works(ServerLevel level, AbstractFurnaceBlockEntity furnace, Pattern pattern) {
		ItemStack raw = pattern.grid().getFirst().toStack();
		ItemStack made = furnace instanceof BlastFurnaceBlockEntity ? Pattern.smelted(level, raw, RecipeType.BLASTING)
			: furnace instanceof SmokerBlockEntity ? Pattern.smelted(level, raw, RecipeType.SMOKING) : Pattern.smelted(level, raw, RecipeType.SMELTING);
		return pattern.result().matches(made);
	}

	void load(ValueInput input) {
		NonNullList<ItemStack> in = NonNullList.withSize(SCROLLS, ItemStack.EMPTY);
		ContainerHelper.loadAllItems(input, in);
		for (int i = 0; i < SCROLLS; i++) {
			scrolls.getItems().set(i, in.get(i));
		}
	}

	void save(ValueOutput output) {
		ContainerHelper.saveAllItems(output, scrolls.getItems());
	}
}
