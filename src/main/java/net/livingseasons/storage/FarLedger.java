package net.livingseasons.storage;

import net.livingseasons.backpack.Backpacks;
import net.livingseasons.backpack.PackTier;
import net.livingseasons.deeds.Deeds;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** The way from a backpack to the ledger that its wearer used last. Better backpacks reach further, and the best one everywhere. */
public final class FarLedger {
	/** How far each level of a backpack reaches, in blocks. 0 is the whole world, -1 all worlds. */
	private static final int[] REACH = {32, 64, 128, 256, 0, -1};
	private static final int WAIT = 100;

	public enum What {
		OPEN, UNLOAD, REFILL
	}

	private record Waiting(What what, @Nullable Container pack, long until) {
	}

	private static final Map<UUID, Waiting> WAITING = new HashMap<>();

	private FarLedger() {
	}

	public static int reach(PackTier tier) {
		return REACH[tier.ordinal()];
	}

	static boolean reaches(ServerPlayer player, GlobalPos at) {
		PackTier tier = Backpacks.tier(Backpacks.worn(player));
		if (tier == null) {
			return false;
		}
		int reach = reach(tier);
		return reach < 0 || player.level().dimension() == at.dimension() && (reach == 0 || player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(at.pos())) <= (double) reach * reach);
	}

	/** @param pack what is in the open backpack, for loading and unloading */
	public static void ask(ServerPlayer player, What what, @Nullable Container pack) {
		GlobalPos at = player.getAttached(Vaults.MINE);
		if (at == null) {
			player.sendSystemMessage(Component.translatable("livingseasons.storage.far.none"), true);
			return;
		}
		if (!reaches(player, at)) {
			player.sendSystemMessage(Component.translatable("livingseasons.storage.far.reach"), true);
			return;
		}
		// The land there may be asleep. It wakes up within a moment.
		WAITING.put(player.getUUID(), new Waiting(what, pack, player.level().getServer().getTickCount() + WAIT));
	}

	static void tick(MinecraftServer server) {
		for (Iterator<Map.Entry<UUID, Waiting>> i = WAITING.entrySet().iterator(); i.hasNext(); ) {
			Map.Entry<UUID, Waiting> e = i.next();
			ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
			GlobalPos at = player == null ? null : player.getAttached(Vaults.MINE);
			ServerLevel level = at == null ? null : server.getLevel(at.dimension());
			if (level == null || !player.isAlive() || server.getTickCount() > e.getValue().until) {
				i.remove();
				continue;
			}
			if (!level.isLoaded(at.pos())) {
				if (server.getTickCount() % 20 == 0 || e.getValue().until - server.getTickCount() >= WAIT - 1) {
					Net.wake(level, at.pos());
				}
				continue;
			}
			i.remove();
			if (!(level.getBlockEntity(at.pos()) instanceof LedgerEntity ledger)) {
				player.removeAttached(Vaults.MINE);
				player.sendSystemMessage(Component.translatable("livingseasons.storage.far.none"), true);
			} else if (Vaults.may(player, ledger.owner())) {
				if (e.getValue().what == What.OPEN) {
					LedgerMenu.open(player, level, at.pos(), null, true);
				} else if (e.getValue().pack != null && e.getValue().pack.stillValid(player)) {
					Net net = ledger.net();
					if (net != null) {
						move(player, net, e.getValue().pack, e.getValue().what == What.UNLOAD);
					}
				}
			}
		}
	}

	/** Puts everything from a backpack into the storage, or fills up every stack in it. */
	private static void move(ServerPlayer player, Net net, Container pack, boolean unload) {
		long moved = 0;
		for (int i = 0; i < pack.getContainerSize(); i++) {
			ItemStack stack = pack.getItem(i);
			if (stack.isEmpty()) {
				continue;
			}
			ItemVariant what = ItemVariant.of(stack);
			long n = unload ? net.put(what, stack.getCount()) : net.take(what, stack.getMaxStackSize() - stack.getCount());
			if (n > 0) {
				pack.setItem(i, unload && n == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount((int) (stack.getCount() + (unload ? -n : n))));
				moved += n;
			}
		}
		pack.setChanged();
		Deeds.add(player, unload ? "storage_unloaded" : "storage_refilled", (int) moved);
		player.sendSystemMessage(Component.translatable(unload ? "livingseasons.storage.unloaded" : "livingseasons.storage.refilled", moved), true);
		player.level().playSound(null, player.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.6f, unload ? 0.8f : 1.2f);
	}

	static void clear() {
		WAITING.clear();
	}
}
