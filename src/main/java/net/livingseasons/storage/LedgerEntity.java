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
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Whose ledger it is, and where hoppers put things into the storage. */
public class LedgerEntity extends BlockEntity implements Owned {
	private @Nullable UUID owner;
	final Storage<ItemVariant> inlet = new Inlet<>(1024) {
		@Override
		long room(ItemVariant what) {
			Net net = net();
			return net == null ? 0 : net.room(what, 1024);
		}

		@Override
		void arrive(ItemVariant what, long n) {
			Net net = net();
			long in = net == null ? 0 : net.put(what, n);
			if (in < n) {
				LedgerMenu.drop((ServerLevel) level, worldPosition.above(), what, n - in);
			}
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
		if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) {
			Crafts.finish(this);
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
