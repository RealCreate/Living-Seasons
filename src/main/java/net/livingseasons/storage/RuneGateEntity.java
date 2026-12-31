package net.livingseasons.storage;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.livingseasons.runes.RuneNames;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One end of a way that runes keep open. Its name and its other end are in {@link GateBook}. */
public class RuneGateEntity extends BlockEntity implements Owned {
	private static final int NEAR = 96;

	private @Nullable UUID owner;

	public RuneGateEntity(BlockPos pos, BlockState state) {
		super(Vaults.GATE_ENTITY, pos, state);
	}

	@Override
	public @Nullable UUID owner() {
		return owner;
	}

	private GlobalPos at() {
		return GlobalPos.of(level.dimension(), worldPosition);
	}

	void placedBy(ServerPlayer player, boolean great) {
		owner = player.getUUID();
		GateBook book = GateBook.of(player.level().getServer());
		book.add(new GateBook.Gate(at(), RuneNames.name(player.level(), worldPosition, book.names()), owner, great, java.util.Optional.empty()));
		setChanged();
	}

	@Nullable GlobalPos other() {
		GateBook.Gate gate = level instanceof ServerLevel server ? GateBook.of(server.getServer()).get(at()) : null;
		return gate == null ? null : gate.other().orElse(null);
	}

	/** As long as someone is near one end, the other end stays awake, so that things arrive. */
	void tick(ServerLevel level) {
		if ((level.getGameTime() + worldPosition.hashCode()) % 20 != 0) {
			return;
		}
		GlobalPos other = other();
		if (other != null && level.hasNearbyAlivePlayer(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, NEAR)) {
			ServerLevel there = level.getServer().getLevel(other.dimension());
			if (there != null) {
				Net.wake(there, other.pos());
			}
			level.sendParticles(ParticleTypes.ENCHANT, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1, worldPosition.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0.3);
		}
	}

	private record Exit(@Nullable PipeEntity pipe, net.minecraft.core.@Nullable Direction side, @Nullable GlobalPos station) {
	}

	/** Where something comes out on the way to its target: a pipe with room, or the target itself. */
	private @Nullable Exit exit(Parcel parcel) {
		if (!(level instanceof ServerLevel server) || parcel.target == null) {
			return null;
		}
		MinecraftServer all = server.getServer();
		GlobalPos at = at();
		for (int i = 0; i < 64; i++) {
			Nets.Hop hop = Nets.next(all, at, parcel.target);
			if (hop == null) {
				return null;
			}
			at = hop.to();
			if (Nets.entity(all, at) instanceof PipeEntity pipe) {
				return pipe.hasRoom() ? new Exit(pipe, hop.side() == null ? null : hop.side().getOpposite(), null) : null;
			}
			if (at.equals(parcel.target)) {
				return new Exit(null, null, at);
			}
		}
		return null;
	}

	boolean takes(Parcel parcel) {
		return exit(parcel) != null;
	}

	/** Sends something through. False if it can't leave on the other side now. */
	boolean pass(Parcel parcel) {
		Exit exit = exit(parcel);
		if (exit == null) {
			return false;
		}
		if (exit.pipe != null) {
			Parcel copy = Parcel.of(parcel.item, parcel.amount);
			copy.speed = parcel.speed;
			copy.target = parcel.target;
			exit.pipe.accept(copy, exit.side);
			return true;
		}
		ServerLevel there = ((ServerLevel) level).getServer().getLevel(exit.station.dimension());
		Storage<ItemVariant> to = there == null ? null : ItemStorage.SIDED.find(there, exit.station.pos(), null);
		if (to == null) {
			return false;
		}
		try (Transaction t = Transaction.openOuter()) {
			// All or nothing: the rest would have nowhere to go.
			if (to.insert(parcel.item, parcel.amount, t) == parcel.amount) {
				t.commit();
				return true;
			}
			return false;
		}
	}

	void show(ServerPlayer player) {
		GateBook book = GateBook.of(player.level().getServer());
		GateBook.Gate here = book.get(at());
		if (here == null || !ServerPlayNetworking.canSend(player, StoragePayloads.Gates.TYPE)) {
			return;
		}
		List<StoragePayloads.End> ends = new ArrayList<>();
		for (GateBook.Gate gate : book.all()) {
			if (gate != here && gate.owner().equals(here.owner()) && ends.size() < 200) {
				ends.add(new StoragePayloads.End(gate.at(), gate.name(), gate.great(), here.fits(gate), gate.other().isPresent()));
			}
		}
		ServerPlayNetworking.send(player, new StoragePayloads.Gates(at(), here.name(), here.other(), ends));
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (level instanceof ServerLevel server) {
			GateBook.of(server.getServer()).remove(at());
		}
	}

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
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
	}
}
