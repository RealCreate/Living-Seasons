package net.livingseasons.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import noobanidus.mods.lootr.common.api.interfaces.IHasOpeners;

/** With the mod Lootr, chests with loot turn into its own chests: everybody finds something else in them, and they never empty. */
public final class PersonalChests {
	private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("lootr");

	private PersonalChests() {
	}

	public static boolean is(BlockState state) {
		return INSTALLED && state.hasBlockEntity() && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("lootr");
	}

	/** Whether this player has already had what is in it for them. */
	public static boolean isOpenedBy(BlockEntity chest, ServerPlayer player) {
		return INSTALLED && Lootr.isOpenedBy(chest, player);
	}

	/** Only loaded with Lootr. */
	private static final class Lootr {
		static boolean isOpenedBy(BlockEntity chest, ServerPlayer player) {
			return chest instanceof IHasOpeners openers && openers.hasServerOpened(player);
		}
	}
}
