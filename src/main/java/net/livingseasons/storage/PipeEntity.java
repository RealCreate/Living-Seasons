package net.livingseasons.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.livingseasons.work.Storehouse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** What a pipe knows: what is on its way in it, and how it was set. */
public class PipeEntity extends BlockEntity implements Owned {
	/** More than this and nothing else comes in. */
	private static final int ROOM = 24;
	private static final int RETRY = 5;
	/** How long something may be on its way before a stock pipe asks for it again. */
	private static final int LOST = 2400;

	/** What a stock pipe should have in its chest. */
	public record Want(ItemVariant what, int count) {
		static final Codec<Want> CODEC = RecordCodecBuilder.create(i -> i.group(
			ItemVariant.CODEC.fieldOf("what").forGetter(Want::what), Codec.INT.fieldOf("count").forGetter(Want::count)).apply(i, Want::new));
	}

	private record Coming(ItemVariant what, long count, long until) {
	}

	private final List<Parcel> parcels = new ArrayList<>();
	private int shut;
	private @Nullable UUID owner;
	private Filter filter = Filter.ALL;
	/** For sorting: what goes to which side. */
	private final Filter[] sides = {Filter.ALL, Filter.ALL, Filter.ALL, Filter.ALL, Filter.ALL, Filter.ALL};
	private List<Want> wants = List.of();
	/** Whether a stock pipe has things made that are not there. */
	private boolean makes;
	private final List<Coming> coming = new ArrayList<>();
	private int cooldown, turn;
	/** What a spout has gathered for its next bucket. */
	private FluidVariant pool = FluidVariant.blank();
	private long pooled;
	final @Nullable CraftWork craft;
	private final @Nullable Storage<ItemVariant> itemInlet;
	private final @Nullable Storage<FluidVariant> fluidInlet;

	public PipeEntity(BlockPos pos, BlockState state) {
		super(Vaults.PIPE, pos, state);
		craft = kind() == PipeKind.CRAFT ? new CraftWork(this) : null;
		itemInlet = kind().fluid() ? null : new Inlet<>(64) {
			@Override
			long room(ItemVariant what) {
				return hasRoom() ? what.toStack().getMaxStackSize() : 0;
			}

			@Override
			void arrive(ItemVariant what, long n) {
				arrives(Parcel.of(what, n));
			}
		};
		fluidInlet = !kind().fluid() ? null : new Inlet<>(FluidConstants.BUCKET) {
			@Override
			long room(FluidVariant what) {
				return hasRoom() ? FluidConstants.BUCKET : 0;
			}

			@Override
			void arrive(FluidVariant what, long n) {
				arrives(Parcel.of(what, n));
			}
		};
	}

	public PipeKind kind() {
		return ((PipeBlock) getBlockState().getBlock()).kind;
	}

	@Override
	public @Nullable UUID owner() {
		return owner;
	}

	void belongsTo(ServerPlayer player) {
		owner = player.getUUID();
		Nets.changed();
		setChanged();
	}

	GlobalPos place() {
		return GlobalPos.of(level.dimension(), worldPosition);
	}

	@Nullable Storage<ItemVariant> itemInlet() {
		return itemInlet;
	}

	@Nullable Storage<FluidVariant> fluidInlet() {
		return fluidInlet;
	}

	boolean isShut(Direction side) {
		return (shut >> side.ordinal() & 1) != 0;
	}

	void shut(Direction side, boolean on) {
		shut = on ? shut | 1 << side.ordinal() : shut & ~(1 << side.ordinal());
		setChanged();
	}

	// --- How it is set ---

	public Filter filter() {
		return filter;
	}

	void filter(Filter filter) {
		this.filter = filter;
		set();
	}

	public Filter side(Direction side) {
		return sides[side.ordinal()];
	}

	void side(Direction side, Filter filter) {
		sides[side.ordinal()] = filter;
		set();
	}

	List<Want> wants() {
		return wants;
	}

	void wants(List<Want> wants) {
		this.wants = List.copyOf(wants);
		set();
	}

	boolean makes() {
		return makes;
	}

	void makes(boolean on) {
		makes = on;
		set();
	}

	void set() {
		setChanged();
		if (kind().smart()) {
			Nets.changed();
		}
	}

	// --- What is on its way ---

	public List<Parcel> parcels() {
		return parcels;
	}

	boolean hasRoom() {
		return parcels.size() < ROOM;
	}

	/** Out of a hopper or a machine that is not done with it yet, so where it goes is decided on the next tick. */
	private void arrives(Parcel parcel) {
		parcel.progress = parcel.speed / 2;
		parcel.fresh = true;
		parcels.add(parcel);
		setChanged();
	}

	/** Something comes in from a side, or appears here. */
	void accept(Parcel parcel, @Nullable Direction from) {
		parcel.from = from;
		parcel.to = null;
		parcel.progress = from == null ? parcel.speed / 2 : 0;
		parcel.held = false;
		PipeKind kind = kind();
		if (kind == PipeKind.GOLDEN) {
			parcel.speed = Math.max(Parcel.FASTEST, parcel.speed - 4);
		} else if (parcel.speed < Parcel.NORMAL && kind != PipeKind.DRAGON && (level.getGameTime() + parcel.id) % 3 == 0) {
			parcel.speed++;
		}
		parcels.add(parcel);
		decide(parcel);
		if (parcel.to == null) {
			// Rather one that waits with a hundred things than a hundred that wait with one.
			for (Parcel other : parcels) {
				if (other != parcel && other.to == null && other.same(parcel) && other.target == null && parcel.target == null
					&& (other.item.isBlank() ? other.amount + parcel.amount <= FluidConstants.BUCKET : other.amount + parcel.amount <= other.item.toStack().getMaxStackSize())) {
					other.amount += parcel.amount;
					parcels.remove(parcel);
					break;
				}
			}
		}
		setChanged();
	}

	void serverTick(ServerLevel level, BlockState state) {
		PipeKind kind = kind();
		if (kind.pulls()) {
			pull(level);
		} else if (kind == PipeKind.STOCK) {
			stock(level);
		} else if (craft != null) {
			craft.tick(level);
		}
		if (parcels.isEmpty()) {
			return;
		}
		boolean moved = false;
		for (Parcel parcel : List.copyOf(parcels)) {
			if (parcel.fresh) {
				parcel.fresh = false;
				parcels.remove(parcel);
				accept(parcel, null);
				continue;
			}
			if (parcel.to == null) {
				if (parcel.progress < parcel.speed / 2) {
					parcel.progress++;
				} else if ((level.getGameTime() + parcel.id) % RETRY == 0) {
					decide(parcel);
				}
				continue;
			}
			if (parcel.progress < parcel.speed) {
				parcel.progress++;
				if (kind.destroys() && parcel.progress >= parcel.speed / 2) {
					burn(level, parcel);
					moved = true;
				}
				continue;
			}
			if (!parcel.held || (level.getGameTime() + parcel.id) % RETRY == 0) {
				moved |= leave(level, parcel);
			}
		}
		if (moved) {
			setChanged();
		}
	}

	private void burn(ServerLevel level, Parcel parcel) {
		remove(parcel);
		Vec3 at = Vec3.atCenterOf(worldPosition);
		level.sendParticles(parcel.item.isBlank() ? ParticleTypes.CLOUD : ParticleTypes.SMALL_FLAME, at.x, at.y + 0.2, at.z, 3, 0.1, 0.1, 0.1, 0.01);
	}

	private void remove(Parcel parcel) {
		parcels.remove(parcel);
		if (parcel.held || parcel.to == null) {
			Flow.gone(this, parcel);
		}
	}

	/** Chooses the side where something goes out. If there is none it can take now, it waits in the middle. */
	private void decide(Parcel parcel) {
		if (!(level instanceof ServerLevel server)) {
			return;
		}
		Direction to = kind().destroys() ? parcel.from == null ? Direction.UP : parcel.from.getOpposite() : way(server, parcel);
		if (to == null && parcel.to == null && parcel.progress > 0) {
			return;
		}
		parcel.to = to;
		Flow.moves(this, parcel);
	}

	private @Nullable Direction way(ServerLevel level, Parcel parcel) {
		BlockState state = getBlockState();
		PipeKind kind = kind();
		if (kind.smart() && parcel.target == null) {
			Net net = Nets.at(level, worldPosition, owner);
			parcel.target = net == null ? null : net.home(parcel.item);
		}
		if (parcel.target != null) {
			if (parcel.target.equals(place())) {
				for (Direction side : Direction.values()) {
					if (PipeBlock.open(state, side) && chest(level, side) && fits(level, side, parcel)) {
						return side;
					}
				}
				// Full by now: somewhere else, then.
				parcel.target = null;
				Net net = Nets.at(level, worldPosition, owner);
				GlobalPos home = net == null ? null : net.home(parcel.item);
				if (home != null && !home.equals(place())) {
					parcel.target = home;
				}
			}
			if (parcel.target != null) {
				Nets.Hop hop = Nets.next(level.getServer(), place(), parcel.target);
				if (hop != null && hop.side() != null) {
					return takes(level, hop.side(), parcel) ? hop.side() : null;
				}
				parcel.target = null;
			}
		}
		if (kind.guides()) {
			Direction to = state.getValue(PipeBlock.FACING);
			to = level.hasNeighborSignal(worldPosition) ? to.getOpposite() : to;
			if (PipeBlock.open(state, to)) {
				return takes(level, to, parcel) ? to : null;
			}
		}
		List<Direction> out = new ArrayList<>(6);
		int ways = 0;
		for (Direction side : Direction.values()) {
			if (PipeBlock.open(state, side)) {
				ways++;
				if (side != parcel.from) {
					out.add(side);
				}
			}
		}
		if (kind.sorts()) {
			List<Direction> named = out.stream().filter(s -> wants(s, parcel)).toList();
			if (named.isEmpty() && parcel.from != null && PipeBlock.open(state, parcel.from) && wants(parcel.from, parcel)) {
				named = List.of(parcel.from);
			}
			// What is named waits for its own side rather than to end up in the wrong chest.
			out = !named.isEmpty() ? new ArrayList<>(named) : new ArrayList<>(out.stream().filter(s -> sides[s.ordinal()].isEmpty()).toList());
			if (!named.isEmpty()) {
				Direction to = turn(level, out, parcel);
				if (to != null) {
					return to;
				}
				return parcel.from != null && chestTakes(level, parcel.from, parcel) ? parcel.from : null;
			}
		}
		if (kind.fills()) {
			List<Direction> chests = out.stream().filter(s -> chest(level, s)).toList();
			Direction to = turn(level, chests, parcel);
			if (to != null) {
				return to;
			}
		}
		Direction to = turn(level, out, parcel);
		if (to != null) {
			return to;
		}
		boolean waits = false;
		for (Direction side : out) {
			waits |= !chest(level, side);
		}
		if (waits) {
			// A pipe goes on there, it is only full.
			return null;
		}
		if (ways <= 1 && !kind.pulls() && !kind.smart() && parcel.from != null && (!kind.fluid() || kind.spouts())) {
			// An open end.
			return parcel.from.getOpposite();
		}
		return parcel.from != null && PipeBlock.open(state, parcel.from) && takes(level, parcel.from, parcel) ? parcel.from : null;
	}

	private boolean wants(Direction side, Parcel parcel) {
		Filter f = sides[side.ordinal()];
		return !f.isEmpty() && (parcel.item.isBlank() ? f.passes(parcel.fluid) : f.passes(parcel.item));
	}

	/** One after the other, so that everyone gets the same. */
	private @Nullable Direction turn(ServerLevel level, List<Direction> out, Parcel parcel) {
		for (int i = 0; i < out.size(); i++) {
			Direction side = out.get(Math.floorMod(turn + i, out.size()));
			if (takes(level, side, parcel)) {
				turn = Math.floorMod(turn + i + 1, out.size());
				return side;
			}
		}
		return null;
	}

	/** Whether there is something at a side that holds things, and not a pipe. */
	private boolean chest(ServerLevel level, Direction side) {
		return level.isLoaded(worldPosition.relative(side)) && !(level.getBlockState(worldPosition.relative(side)).getBlock() instanceof PipeBlock);
	}

	private boolean chestTakes(ServerLevel level, Direction side, Parcel parcel) {
		return PipeBlock.open(getBlockState(), side) && chest(level, side) && fits(level, side, parcel);
	}

	private boolean takes(ServerLevel level, Direction side, Parcel parcel) {
		BlockPos next = worldPosition.relative(side);
		if (!level.isLoaded(next)) {
			return false;
		}
		if (level.getBlockEntity(next) instanceof PipeEntity pipe) {
			if (!pipe.hasRoom()) {
				return false;
			}
			BlockState there = pipe.getBlockState();
			return !(pipe.kind().guides() && !level.hasNeighborSignal(next) && there.getValue(PipeBlock.FACING) == side.getOpposite());
		}
		if (parcel.target != null && level.getBlockEntity(next) instanceof RuneGateEntity gate) {
			return gate.takes(parcel);
		}
		return fits(level, side, parcel);
	}

	private boolean fits(ServerLevel level, Direction side, Parcel parcel) {
		try (Transaction t = Transaction.openOuter()) {
			return insert(level, side, parcel, t) > 0;
		}
	}

	private long insert(ServerLevel level, Direction side, Parcel parcel, TransactionContext t) {
		BlockPos next = worldPosition.relative(side);
		if (parcel.item.isBlank()) {
			Storage<FluidVariant> to = FluidStorage.SIDED.find(level, next, side.getOpposite());
			return to == null ? 0 : to.insert(parcel.fluid, parcel.amount, t);
		}
		Storage<ItemVariant> to = ItemStorage.SIDED.find(level, next, side.getOpposite());
		return to == null ? 0 : to.insert(parcel.item, parcel.amount, t);
	}

	/** At the end of this pipe. Tells whether something has changed. */
	private boolean leave(ServerLevel level, Parcel parcel) {
		Direction side = parcel.to;
		BlockPos next = worldPosition.relative(side);
		if (!PipeBlock.open(getBlockState(), side)) {
			if (!kind().smart() && !kind().pulls() && !level.getBlockState(next).isSolidRender()) {
				return eject(level, parcel, side);
			}
			return back(parcel);
		}
		if (!level.isLoaded(next)) {
			return hold(parcel);
		}
		if (level.getBlockEntity(next) instanceof PipeEntity pipe) {
			if (!pipe.hasRoom()) {
				return hold(parcel);
			}
			remove(parcel);
			pipe.accept(parcel, side.getOpposite());
			return true;
		}
		if (parcel.target != null && level.getBlockEntity(next) instanceof RuneGateEntity gate) {
			if (!gate.pass(parcel)) {
				return hold(parcel);
			}
			remove(parcel);
			return true;
		}
		long n;
		try (Transaction t = Transaction.openOuter()) {
			n = insert(level, side, parcel, t);
			t.commit();
		}
		if (n > 0) {
			arrived(parcel, n);
			parcel.amount -= n;
		}
		if (parcel.amount <= 0) {
			remove(parcel);
			return true;
		}
		return back(parcel);
	}

	private boolean hold(Parcel parcel) {
		if (!parcel.held) {
			parcel.held = true;
			Flow.moves(this, parcel);
		} else {
			// Perhaps there is another way by now.
			back(parcel);
		}
		return false;
	}

	/** It could not go out where it wanted to, so it turns around here. */
	private boolean back(Parcel parcel) {
		parcel.from = parcel.to;
		parcel.to = null;
		parcel.progress = 0;
		parcel.held = false;
		decide(parcel);
		return true;
	}

	/** Out of the open end into the world. */
	private boolean eject(ServerLevel level, Parcel parcel, Direction side) {
		BlockPos next = worldPosition.relative(side);
		if (!parcel.item.isBlank()) {
			ItemStack stack = parcel.item.toStack((int) Math.min(parcel.amount, parcel.item.toStack().getMaxStackSize()));
			if (kind().spouts()) {
				// Like a dispenser: arrows fly, seeds are sown, buckets are poured out.
				ItemStack left = dispense(level, side, stack.copyWithCount(1));
				parcel.amount--;
				if (!left.isEmpty()) {
					accept(Parcel.of(ItemVariant.of(left), left.getCount()), side);
				}
				if (parcel.amount > 0) {
					parcel.progress = Math.max(0, parcel.speed - 4);
					Flow.moves(this, parcel);
					return true;
				}
			} else {
				Vec3 at = Vec3.atCenterOf(worldPosition).relative(side, 0.6);
				ItemEntity lying = new ItemEntity(level, at.x, at.y - 0.12, at.z, stack);
				lying.setDeltaMovement(Vec3.ZERO.relative(side, 0.12));
				lying.setDefaultPickUpDelay();
				level.addFreshEntity(lying);
			}
			remove(parcel);
			return true;
		}
		// Fluids gather in the spout until there is a bucket of them.
		if (pooled > 0 && !pool.equals(parcel.fluid) || pooled >= FluidConstants.BUCKET && !pour(level, next)) {
			return hold(parcel);
		}
		pool = parcel.fluid;
		pooled += parcel.amount;
		remove(parcel);
		if (pooled >= FluidConstants.BUCKET) {
			pour(level, next);
		}
		return true;
	}

	private boolean pour(ServerLevel level, BlockPos next) {
		BlockState there = level.getBlockState(next);
		if (there.getFluidState().isSource() || !(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(pool.getFluid().getBucket()) instanceof BucketItem bucket) || !bucket.emptyContents(null, level, next, null)) {
			return false;
		}
		pooled -= FluidConstants.BUCKET;
		if (pooled <= 0) {
			pooled = 0;
			pool = FluidVariant.blank();
		}
		setChanged();
		return true;
	}

	/** Does what a dispenser would do with it, and gives back what is left. */
	private ItemStack dispense(ServerLevel level, Direction side, ItemStack stack) {
		BlockState as = Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, side);
		DispenserBlockEntity box = new DispenserBlockEntity(worldPosition, as);
		box.setLevel(level);
		var behaviors = stack.get(DataComponents.DISPENSE_BEHAVIOR);
		ItemStack left = DispenseBehavior.dispense(behaviors == null ? List.of() : behaviors.value(), new BlockSource(level, worldPosition, as, box), stack);
		Containers.dropContents(level, worldPosition, box);
		return left;
	}

	// --- Pulling ---

	private void pull(ServerLevel level) {
		if (--cooldown > 0) {
			return;
		}
		PipeKind kind = kind();
		cooldown = kind == PipeKind.FLUID_PULL ? 20 : 8;
		if (parcels.size() >= 6 || level.hasNeighborSignal(worldPosition)) {
			return;
		}
		BlockState state = getBlockState();
		for (int i = 0; i < 6; i++) {
			Direction side = Direction.from3DDataValue((turn + i) % 6);
			if (!PipeBlock.open(state, side) || !chest(level, side)) {
				continue;
			}
			Parcel got = kind == PipeKind.FLUID_PULL ? suck(level, side) : grab(level, side, kind == PipeKind.DRAGON ? 64 : 1);
			if (got != null) {
				turn = (side.get3DDataValue() + 1) % 6;
				got.speed = kind == PipeKind.DRAGON ? 6 : Parcel.NORMAL;
				accept(got, side);
				return;
			}
		}
		// Nothing there: no need to look that often.
		cooldown = 20;
	}

	private @Nullable Parcel grab(ServerLevel level, Direction side, int most) {
		Storage<ItemVariant> from = ItemStorage.SIDED.find(level, worldPosition.relative(side), side.getOpposite());
		if (from == null || !from.supportsExtraction()) {
			return null;
		}
		for (StorageView<ItemVariant> view : from.nonEmptyViews()) {
			ItemVariant what = view.getResource();
			if (!filter.passes(what)) {
				continue;
			}
			try (Transaction t = Transaction.openOuter()) {
				long n = view.extract(what, Math.min(most, what.toStack().getMaxStackSize()), t);
				if (n > 0) {
					t.commit();
					return Parcel.of(what, n);
				}
			}
		}
		return null;
	}

	private @Nullable Parcel suck(ServerLevel level, Direction side) {
		BlockPos next = worldPosition.relative(side);
		Storage<FluidVariant> from = FluidStorage.SIDED.find(level, next, side.getOpposite());
		if (from != null) {
			for (StorageView<FluidVariant> view : from.nonEmptyViews()) {
				FluidVariant what = view.getResource();
				if (!filter.passes(what)) {
					continue;
				}
				try (Transaction t = Transaction.openOuter()) {
					long n = view.extract(what, FluidConstants.BUCKET, t);
					if (n > 0) {
						t.commit();
						return Parcel.of(what, n);
					}
				}
			}
			return null;
		}
		FluidState there = level.getFluidState(next);
		if (!there.isSource() || !(level.getBlockState(next).getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) || !filter.passes(FluidVariant.of(there.getType()))) {
			return null;
		}
		int around = 0;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			around += level.getFluidState(next.relative(d)).isSourceOfType(there.getType()) ? 1 : 0;
		}
		// Water that would come back at once is left as it is, everything else is used up.
		if (!there.is(Fluids.WATER) || around < 2) {
			level.setBlock(next, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
		return Parcel.of(FluidVariant.of(there.getType()), FluidConstants.BUCKET);
	}

	// --- The network ---

	/** The chests at this pipe, without those halves of double chests that were there already. */
	private List<Direction> chests(ServerLevel level) {
		List<Direction> out = new ArrayList<>();
		for (Direction side : Direction.values()) {
			if (PipeBlock.open(getBlockState(), side) && chest(level, side) && !Vaults.isStation(level.getBlockState(worldPosition.relative(side)))) {
				out.add(side);
			}
		}
		return out;
	}

	/** Tells the network what this pipe has for it. */
	void offerTo(Net net, Set<Object> had) {
		ServerLevel level = (ServerLevel) this.level;
		PipeKind kind = kind();
		if (kind == PipeKind.STOCK) {
			net.stocks.add(this);
		} else if (craft != null) {
			craft.offerTo(net);
		}
		if (kind != PipeKind.OFFER && kind != PipeKind.MATCH && kind != PipeKind.STORAGE) {
			return;
		}
		boolean gives = kind != PipeKind.MATCH, takes = kind != PipeKind.OFFER, more = kind == PipeKind.MATCH;
		for (Direction side : chests(level)) {
			BlockPos next = worldPosition.relative(side);
			BlockState there = level.getBlockState(next);
			if (kind == PipeKind.STORAGE && Storehouse.isDesk(there)) {
				net.restless = true;
				for (BlockPos chest : Storehouse.chests(level, next, owner)) {
					if (had.add(GlobalPos.of(level.dimension(), chest))) {
						net.sources.add(new ChestSource(level, place(), () -> Storehouse.open(level, chest), filter, true, true, false));
					}
				}
				continue;
			}
			BlockPos one = next;
			if (there.getBlock() instanceof ChestBlock && there.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
				BlockPos other = next.relative(ChestBlock.getConnectedDirection(there));
				one = other.compareTo(next) < 0 ? other : next;
			}
			if (had.add((gives ? "from " : "to ") + level.dimension().identifier() + one.asLong())) {
				Direction in = side.getOpposite();
				net.sources.add(new ChestSource(level, place(), () -> level.isLoaded(next) ? ItemStorage.SIDED.find(level, next, in) : null, filter, gives, takes, more));
			}
		}
	}

	/** How many of these the chest of a stock pipe still lacks, without what is on its way. */
	long lacks(ItemVariant what) {
		if (!(level instanceof ServerLevel server)) {
			return 0;
		}
		for (Want want : wants) {
			if (want.what.equals(what)) {
				coming.removeIf(c -> c.until < server.getGameTime());
				return want.count - has(server, what) - coming.stream().filter(c -> c.what.equals(what)).mapToLong(Coming::count).sum();
			}
		}
		return 0;
	}

	private long has(ServerLevel level, ItemVariant what) {
		long n = 0;
		for (Direction side : chests(level)) {
			Storage<ItemVariant> chest = ItemStorage.SIDED.find(level, worldPosition.relative(side), side.getOpposite());
			if (chest != null) {
				for (StorageView<ItemVariant> view : chest.nonEmptyViews()) {
					n += view.getResource().equals(what) ? view.getAmount() : 0;
				}
			}
		}
		return n;
	}

	private void stock(ServerLevel level) {
		if (--cooldown > 0) {
			return;
		}
		cooldown = 20;
		if (wants.isEmpty() || level.hasNeighborSignal(worldPosition)) {
			return;
		}
		Net net = Nets.at(level, worldPosition, owner);
		if (net == null) {
			return;
		}
		for (Want want : wants) {
			long lacks = lacks(want.what);
			if (lacks <= 0) {
				continue;
			}
			long sent = net.send(want.what, lacks, place());
			if (sent > 0) {
				coming.add(new Coming(want.what, sent, level.getGameTime() + LOST));
			}
			if (makes && sent < lacks && net.count(want.what) <= 0) {
				Crafts.keep(net, want.what, lacks - sent);
			}
		}
	}

	/** Something has reached the chest here, so it is no longer on its way. */
	private void arrived(Parcel parcel, long n) {
		for (Iterator<Coming> i = coming.iterator(); i.hasNext() && !parcel.item.isBlank(); ) {
			Coming c = i.next();
			if (c.what.equals(parcel.item)) {
				i.remove();
				if (c.count > n) {
					coming.add(new Coming(c.what, c.count - n, c.until));
				}
				return;
			}
		}
	}

	// --- The client ---

	/** Moves everything along just like the server does, which only says something when a thing comes in or is stuck. */
	void clientTick() {
		for (int i = parcels.size() - 1; i >= 0; i--) {
			Parcel p = parcels.get(i);
			if (p.progress < (p.to == null ? p.speed / 2 : p.speed)) {
				p.progress++;
			} else if (p.to != null && !p.held) {
				parcels.remove(i);
			}
		}
	}

	// --- Saving ---

	@Override
	public void setRemoved() {
		super.setRemoved();
		if (level != null && !level.isClientSide()) {
			Nets.changed();
		}
	}

	@Override
	public void setLevel(Level level) {
		super.setLevel(level);
		if (!level.isClientSide()) {
			Nets.changed();
		}
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (level instanceof ServerLevel server) {
			for (Parcel parcel : parcels) {
				if (!parcel.item.isBlank()) {
					for (long left = parcel.amount; left > 0; ) {
						ItemStack stack = parcel.item.toStack((int) Math.min(left, parcel.item.toStack().getMaxStackSize()));
						left -= stack.getCount();
						Containers.dropItemStack(server, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
					}
				}
			}
			parcels.clear();
			if (craft != null) {
				Containers.dropContents(server, pos, craft.scrolls);
			}
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		parcels.clear();
		input.listOrEmpty("parcels", Parcel.CODEC).stream().forEach(parcels::add);
		input.getIntArray("ids").filter(ids -> ids.length == parcels.size()).ifPresent(ids -> {
			for (int i = 0; i < ids.length; i++) {
				parcels.get(i).id = ids[i];
			}
		});
		shut = input.getIntOr("shut", 0);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		filter = input.read("filter", Filter.CODEC).orElse(Filter.ALL);
		List<Filter> all = input.read("sides", Filter.CODEC.listOf()).orElse(List.of());
		for (int i = 0; i < 6; i++) {
			sides[i] = i < all.size() ? all.get(i) : Filter.ALL;
		}
		wants = input.read("wants", Want.CODEC.listOf()).orElse(List.of());
		makes = input.getBooleanOr("makes", false);
		pool = input.read("pool", FluidVariant.CODEC).orElse(FluidVariant.blank());
		pooled = input.getLongOr("pooled", 0);
		if (craft != null) {
			craft.load(input);
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (!parcels.isEmpty()) {
			ValueOutput.TypedOutputList<Parcel> list = output.list("parcels", Parcel.CODEC);
			parcels.forEach(list::add);
		}
		output.putInt("shut", shut);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
		if (!filter.equals(Filter.ALL)) {
			output.store("filter", Filter.CODEC, filter);
		}
		if (kind().sorts()) {
			output.store("sides", Filter.CODEC.listOf(), List.of(sides));
		}
		if (!wants.isEmpty()) {
			output.store("wants", Want.CODEC.listOf(), wants);
			output.putBoolean("makes", makes);
		}
		if (pooled > 0) {
			output.store("pool", FluidVariant.CODEC, pool);
			output.putLong("pooled", pooled);
		}
		if (craft != null) {
			craft.save(output);
		}
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** Others only see what is in it and which sides are shut. How it is set is told to those who open it. */
	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("shut", shut);
		if (!parcels.isEmpty()) {
			Parcel.CODEC.listOf().encodeStart(((net.minecraft.core.HolderLookup.Provider) registries).createSerializationContext(NbtOps.INSTANCE), parcels).result().ifPresent(t -> tag.put("parcels", t));
			tag.putIntArray("ids", parcels.stream().mapToInt(p -> p.id).toArray());
		}
		return tag;
	}
}
