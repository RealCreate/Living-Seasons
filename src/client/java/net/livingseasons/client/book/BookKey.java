package net.livingseasons.client.book;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.book.OpenBooks;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.skills.SkillsClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

/** Opens the book with B. */
public final class BookKey {
	private static KeyMapping key;

	private BookKey() {
	}

	public static void init() {
		// The name of the older quest book, so that players keep the key they chose.
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.band", InputConstants.KEY_B, SkillsClient.CATEGORY));
		ClientPlayNetworking.registerGlobalReceiver(OpenBooks.Contents.TYPE, (payload, context) -> OpenBook.contents(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			OpenBook.contents(null);
			MapPages.forget();
		}));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (key.consumeClick()) {
				open(client, null);
			}
		});
	}

	static boolean matches(KeyEvent event) {
		return key != null && key.matches(event);
	}

	/** @param part where to open it, or null for where it was open the last time */
	public static void open(Minecraft client, OpenBook.Part part) {
		if (client.player != null && ClientCompat.screen(client) == null) {
			ClientCompat.setScreen(client, new OpenBook(part));
		}
	}
}
