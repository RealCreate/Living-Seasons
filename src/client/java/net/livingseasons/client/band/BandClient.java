package net.livingseasons.client.band;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.band.BandPayloads;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.skills.SkillsClient;
import net.livingseasons.client.villagers.VillageCard;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** What players see of the quest line, their band and the armies: the book (B), the cards at the edge, and everyone's looks. */
public final class BandClient {
	private BandClient() {
	}

	public static void init() {
		FighterRenderer.init();
		KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.band", InputConstants.KEY_B, SkillsClient.CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (key.consumeClick()) {
				open(client);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(BandPayloads.Open.TYPE, (payload, context) -> open(context.client()));
		ClientPlayNetworking.registerGlobalReceiver(BandPayloads.News.TYPE, (payload, context) -> VillageCard.show(payload));
	}

	private static void open(Minecraft client) {
		if (client.player != null && ClientCompat.screen(client) == null) {
			ClientCompat.setScreen(client, new BandScreen());
		}
	}
}
