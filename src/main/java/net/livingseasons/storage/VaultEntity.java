package net.livingseasons.storage;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The coffers in a vault. */
public class VaultEntity extends BlockEntity implements Container, Owned, ExtendedMenuProvider<BlockPos> {
	public static final int PLACES = 10;

	private final NonNullList<ItemStack> coffers = NonNullList.withSize(PLACES, ItemStack.EMPTY);
	private @Nullable UUID owner;
	private int signal;
	final Storage<ItemVariant> inlet = new Inlet<>(1024) {
		@Override
		long room(ItemVariant what) {
			long n = 0;
			for (CofferSource source : sources()) {
				n += source.wants(what) > 0 ? source.room(what) : 0;
			}
			return n;
		}

		@Override
		void arrive(ItemVariant what, long n) {
			long left = n;
			List<CofferSource> sources = new ArrayList<>(sources());
			sources.sort(java.util.Comparator.comparingInt(s -> -s.wants(what)));
			for (CofferSource source : sources) {
				left -= source.wants(what) > 0 ? source.put(what, left) : 0;
			}
		}
	};

	public VaultEntity(BlockPos pos, BlockState state) {
		super(Vaults.VAULT_ENTITY, pos, state);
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

	List<CofferSource> sources() {
		List<CofferSource> out = new ArrayList<>();
		if (level instanceof ServerLevel server) {
			GlobalPos at = GlobalPos.of(level.dimension(), worldPosition);
			for (ItemStack stack : coffers) {
				CofferTier tier = CofferItem.tier(stack);
				if (tier != null) {
					out.add(new CofferSource(at, CofferItem.contents(server.getServer(), stack), tier, stack.getOrDefault(Vaults.FILTER, Filter.ALL)));
				}
			}
		}
		return out;
	}

	/** Every second the lights show how full everything is. */
	void tick(ServerLevel level) {
		if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) {
			label(level);
		}
	}

	private void label(ServerLevel level) {
		boolean news = false;
		long count = 0, room = 0;
		for (ItemStack stack : coffers) {
			CofferTier tier = CofferItem.tier(stack);
			if (tier != null) {
				Vaults.Seal before = stack.get(Vaults.SEAL);
				CofferItem.label(level.getServer(), stack);
				Vaults.Seal now = stack.get(Vaults.SEAL);
				news |= !now.equals(before);
				count += now.count();
				room += tier.room;
			}
		}
		if (news) {
			setChanged();
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
		int s = count == 0 ? 0 : (int) (1 + 14 * count / room);
		if (s != signal) {
			signal = s;
			level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
			level.updateNeighbourForOutputSignal(worldPosition.above(), getBlockState().getBlock());
		}
	}

	int signal() {
		return signal;
	}

	void filled(ServerPlayer player) {
		int n = 0, elder = 0;
		for (ItemStack stack : coffers) {
			n += stack.isEmpty() ? 0 : 1;
			elder += CofferItem.tier(stack) == CofferTier.ELDER ? 1 : 0;
		}
		Deeds.max(player, "max/coffers", n);
		Deeds.max(player, "max/elder_coffers", elder);
	}

	// --- The places ---

	@Override
	public int getContainerSize() {
		return PLACES;
	}

	@Override
	public boolean isEmpty() {
		return coffers.stream().allMatch(ItemStack::isEmpty);
	}

	@Override
	public ItemStack getItem(int slot) {
		return coffers.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		return count <= 0 ? ItemStack.EMPTY : removeItemNoUpdate(slot);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		ItemStack out = coffers.set(slot, ItemStack.EMPTY);
		if (!out.isEmpty() && level instanceof ServerLevel server) {
			CofferItem.label(server.getServer(), out);
			swapped();
		}
		return out;
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		coffers.set(slot, stack);
		swapped();
	}

	private void swapped() {
		setChanged();
		if (level instanceof ServerLevel server) {
			Nets.changed();
			label(server);
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return CofferItem.tier(stack) != null;
	}

	@Override
	public int getMaxStackSize() {
		return 1;
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public void clearContent() {
		coffers.clear();
		swapped();
	}

	// --- The page ---

	@Override
	public BlockPos getScreenOpeningData(ServerPlayer player) {
		return worldPosition;
	}

	@Override
	public Component getDisplayName() {
		return getBlockState().getBlock().getName();
	}

	@Override
	public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
		return new VaultMenu(id, inventory, this);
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
		if (level instanceof ServerLevel server) {
			coffers.stream().filter(s -> !s.isEmpty()).forEach(s -> CofferItem.label(server.getServer(), s));
			Containers.dropContents(level, pos, this);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		coffers.clear();
		ContainerHelper.loadAllItems(input, coffers);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, coffers);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		return saveCustomOnly(registries);
	}
}
