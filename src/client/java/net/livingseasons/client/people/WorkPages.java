package net.livingseasons.client.people;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.work.WorkPayloads.BoardAsk;
import net.livingseasons.work.WorkPayloads.BoardPage;
import net.livingseasons.work.WorkPayloads.PostPage;
import net.livingseasons.work.WorkPayloads.StoreAsk;
import net.livingseasons.work.WorkPayloads.StorePage;
import net.livingseasons.work.WorkPayloads.WorkerPage;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Opens the pages of the storehouse and the workers when the server sends them. */
public final class WorkPages {
	private WorkPages() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(StorePage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof StoreScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new StoreScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(BoardPage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof BoardScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new BoardScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(WorkerPage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof WorkerScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new WorkerScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(PostPage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof PostScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new PostScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(net.livingseasons.work.TradePayloads.TradePage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof TradeScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new TradeScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(net.livingseasons.work.TradePayloads.RoostPage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof RoostScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new RoostScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(net.livingseasons.work.WallPayloads.WallPage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof WallScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new WallScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(net.livingseasons.people.FamilyPayloads.FamilyPage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof FamiliesScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new FamiliesScreen(page));
			}
		});
	}

	static void ask(CustomPacketPayload what) {
		if (ClientPlayNetworking.canSend(what.type())) {
			ClientPlayNetworking.send(what);
		}
	}

	static StoreAsk openStore() {
		return new StoreAsk(StoreAsk.Wish.OPEN, ItemStack.EMPTY, 0);
	}

	static BoardAsk openBoard() {
		return new BoardAsk(Items.AIR, -1);
	}
}
