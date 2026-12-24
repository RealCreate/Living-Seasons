package net.livingseasons.client.band;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.band.BandPayloads;
import net.livingseasons.client.book.BookKey;
import net.livingseasons.client.book.OpenBook;
import net.livingseasons.client.villagers.VillageCard;

/** What players see of the quest line, their band and the armies: the book (B), the cards at the edge, and everyone's looks. */
public final class BandClient {
	private BandClient() {
	}

	public static void init() {
		FighterRenderer.init();
		BookKey.init();
		ClientPlayNetworking.registerGlobalReceiver(BandPayloads.Open.TYPE, (payload, context) -> BookKey.open(context.client(), OpenBook.Part.BAND));
		ClientPlayNetworking.registerGlobalReceiver(BandPayloads.News.TYPE, (payload, context) -> VillageCard.show(payload));
	}
}
