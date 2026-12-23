package net.livingseasons.client.villagers;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.livingseasons.caravans.CaravanNews;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.client.skills.SkillsClient;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.VillagePayloads;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Everything of the villages that players see: the card at the edge, the bar above the trades, and the quest book (V). */
public final class VillagesClient {
	/** The size of the trading window of the game. */
	private static final int WINDOW_W = 276;
	private static final int WINDOW_H = 166;

	/** Whom the open trading window belongs to. */
	private static VillagePayloads.@Nullable Counter counter;

	private VillagesClient() {
	}

	public static void init() {
		KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.villages", InputConstants.KEY_V, SkillsClient.CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (key.consumeClick()) {
				if (client.player != null && ClientCompat.screen(client) == null) {
					ClientCompat.setScreen(client, new VillageScreen(null));
				}
			}
		});
		ClientCompat.registerVillageCard();
		ClientPlayNetworking.registerGlobalReceiver(VillagePayloads.News.TYPE, (payload, context) -> VillageCard.show(payload));
		ClientPlayNetworking.registerGlobalReceiver(CaravanNews.TYPE, (payload, context) -> VillageCard.show(payload));
		ClientPlayNetworking.registerGlobalReceiver(VillagePayloads.Counter.TYPE, (payload, context) -> {
			VillageArt.levels = payload.levels();
			counter = payload;
			if (ClientCompat.screen(context.client()) instanceof MerchantScreen screen) {
				addTag(screen);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(VillagePayloads.Offers.TYPE, (payload, context) -> {
			VillageArt.levels = payload.levels();
			Screen open = ClientCompat.screen(context.client());
			if (open instanceof VillageScreen screen && screen.isMaster()) {
				screen.update(payload);
			} else if (open == null || open instanceof MerchantScreen) {
				ClientCompat.setScreen(context.client(), new VillageScreen(payload));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			VillageCard.reset();
			counter = null;
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof MerchantScreen) {
				ScreenEvents.remove(screen).register(s -> counter = null);
				// The game keeps the widgets when the window changes its size.
				ScreenEvents.beforeExtract(screen).register((s, g) -> Screens.getWidgets(s).forEach(w -> {
					if (w instanceof Tag tag) {
						tag.place(s);
					}
				}));
				ScreenEvents.afterExtract(screen).register((s, g) -> drawBar(client, s, g));
				addTag(screen);
			}
		});
	}

	static VillagePayloads.@Nullable Counter counter() {
		return counter;
	}

	private static void addTag(Screen screen) {
		if (counter != null && counter.villager() >= 0 && Screens.getWidgets(screen).stream().noneMatch(w -> w instanceof Tag)) {
			Tag tag = new Tag(counter.villager(), counter.waiting());
			tag.place(screen);
			Screens.getWidgets(screen).add(tag);
		}
	}

	/** Above the window: what this village thinks of you. */
	private static void drawBar(Minecraft client, Screen screen, GuiGraphicsExtractor g) {
		int top = (screen.height - WINDOW_H) / 2 - 22;
		if (counter == null || top < 0 || TradingPage.on()) {
			return;
		}
		Standing standing = VillageArt.standing(counter.points());
		int x = (screen.width - WINDOW_W) / 2;
		g.fill(x, top, x + WINDOW_W, top + 20, 0xFF341A10);
		g.fill(x + 1, top + 1, x + WINDOW_W - 1, top + 19, 0xFFD8C093);
		g.fill(x + 1, top + 1, x + WINDOW_W - 1, top + 2, 0xFFF0DEB8);
		VillageArt.smallArms(g, x + 5, top + 3, standing);
		Component name = Seals.heading(client.font, Component.literal(counter.town()), 100);
		g.text(client.font, name, x + 23, top + 6, Seals.INK, false);
		VillageArt.bar(g, x + 130, top + 7, 138, 7, counter.points());
	}

	static void ask(VillagePayloads.Wish wish, int villager, String quest) {
		if (ClientPlayNetworking.canSend(VillagePayloads.Ask.TYPE)) {
			ClientPlayNetworking.send(new VillagePayloads.Ask(wish, villager, quest));
		}
	}

	/** The scroll at the side of the trading window. */
	private static final class Tag extends DrawnButton {
		private final int villager;
		private final boolean waiting;

		Tag(int villager, boolean waiting) {
			super(0, 0, 28, 24, Component.translatable("livingseasons.village.quests"));
			this.villager = villager;
			this.waiting = waiting;
			setTooltip(Tooltip.create(getMessage()));
		}

		/** At the head of our page, or at the side of the game's own window. */
		void place(Screen screen) {
			boolean page = TradingPage.on();
			setPosition((screen.width - WINDOW_W) / 2 + WINDOW_W - (page ? 34 : 4), (screen.height - WINDOW_H) / 2 + (page ? -21 : 12));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			ask(VillagePayloads.Wish.OPEN, villager, "");
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			VillageArt.tag(g, getX(), getY(), isHovered() || isFocused());
			if (waiting) {
				VillageScreen.seal(g, getX() + 19, getY() - 4);
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
