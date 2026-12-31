package net.livingseasons.work;

import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.livingseasons.people.HomeVillages;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** Lets the pipes of a player reach the storehouse of their home village, through a storage pipe at its desk. */
public final class Storehouse {
	private Storehouse() {
	}

	public static boolean isDesk(BlockState state) {
		return state.is(Work.DESK);
	}

	/** All chests around a desk, if it is the one of the owner's home. */
	public static List<BlockPos> chests(ServerLevel level, BlockPos desk, @Nullable UUID owner) {
		ServerPlayer player = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
		if (player != null) {
			HomeVillages.Residence lives = HomeVillages.of(player);
			if (lives == null || !Works.of(level.getServer(), lives.town()).desk().map(desk::equals).orElse(false)) {
				return List.of();
			}
		}
		return List.copyOf(Store.around(level, desk));
	}

	/** One of these chests, or null if it is gone or nobody has looked into it yet. */
	public static @Nullable Storage<ItemVariant> open(ServerLevel level, BlockPos chest) {
		var box = Store.chest(level, chest);
		return box == null ? null : ContainerStorage.of(box, null);
	}
}
