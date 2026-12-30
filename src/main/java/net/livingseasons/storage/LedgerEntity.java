package net.livingseasons.storage;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Whose ledger it is, and where hoppers put things into the storage. */
public class LedgerEntity extends BlockEntity implements Owned {
	private record Coming(ItemVariant what, long count) {
		private static final Codec<Coming> CODEC = RecordCodecBuilder.create(i -> i.group(ItemVariant.CODEC.fieldOf("item").forGetter(Coming::what), Codec.LONG.fieldOf("count").forGetter(Coming::count)).apply(i, Coming::new));
	}

	private @Nullable UUID owner;
	private final List<Coming> coming = new ArrayList<>();
	final Storage<ItemVariant> inlet = new Inlet<>(1024) {
		@Override
		long room(ItemVariant what) {
			Net net = net();
			long waiting = 0;
			for (Coming c : coming) {
				waiting += c.count;
			}
			return net == null ? 0 : Math.max(0, net.room(what, 1024 + waiting) - waiting);
		}

		@Override
		void arrive(ItemVariant what, long n) {
			// It is stored on the next tick: right now a hopper is not done with it yet.
			coming.add(new Coming(what, n));
			setChanged();
		}
	};

	public LedgerEntity(BlockPos pos, BlockState state) {
		super(Vaults.LEDGER_ENTITY, pos, state);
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

	@Nullable Net net() {
		return level instanceof ServerLevel server ? Nets.at(server, worldPosition, owner) : null;
	}

	void tick(ServerLevel level) {
		if (!coming.isEmpty()) {
			Net net = net();
			for (Coming c : coming) {
				long in = net == null ? 0 : net.put(c.what, c.count);
				if (in < c.count) {
					LedgerMenu.drop(level, worldPosition.above(), c.what, c.count - in);
				}
			}
			coming.clear();
			setChanged();
		}
		if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) {
			Crafts.finish(this);
		}
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (level instanceof ServerLevel server) {
			coming.forEach(c -> LedgerMenu.drop(server, pos, c.what, c.count));
			coming.clear();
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
		coming.clear();
		input.listOrEmpty("coming", Coming.CODEC).stream().forEach(coming::add);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
		if (!coming.isEmpty()) {
			ValueOutput.TypedOutputList<Coming> list = output.list("coming", Coming.CODEC);
			coming.forEach(list::add);
		}
	}
}
