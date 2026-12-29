package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.band.Role;
import net.livingseasons.chat.NameColors;
import net.livingseasons.chat.NameColors.Shade;
import net.livingseasons.chat.Voices;
import net.livingseasons.client.compat.ClientCompat;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.TreeMap;

import static net.livingseasons.test.RunestoneTest.check;
import static net.livingseasons.test.RunestoneTest.on;

/** The chat: names are bold with a colon, everyone who talks has a color of their own, and players pick theirs beside the chat. */
public class ChatTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		check(new HashSet<>(Voices.COLORS.values()).size() == Voices.COLORS.size(), "Everyone who talks needs their own color");
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> mc.options.guiScale().set(3));
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("time set noon");
			context.waitTicks(40);
			TestCompat.clearToasts(context);
			String name = on(server, p -> p.getPlainTextName());
			String before = on(server, p -> ChatType.bind(ChatType.CHAT, p).decorate(Component.literal("Hi")).getString());
			check(before.equals(name + ": Hi"), "A name must stand before a colon, not " + before);

			context.getInput().pressKey(InputConstants.KEY_T);
			context.waitTicks(3);
			context.getInput().typeChars("Hello");
			context.waitTicks(2);
			click(context, -4 - 8, -30 + 8);
			context.takeScreenshot("chat_palette");
			// The pink one: the last of the first row.
			click(context, -4 - 136 + 4 + 7 * 16 + 8, -32 - 54 + 18 + 8);
			context.waitTicks(4);
			check(on(server, NameColors::of) == Shade.PINK, "The color must be pink, not " + on(server, NameColors::of));
			check(context.computeOnClient(mc -> NameColors.of(mc.player)) == Shade.PINK, "The player must see it too");
			context.getInput().typeChars(" there");
			context.waitTicks(2);
			context.takeScreenshot("chat_palette_pink");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(3);
			Component shown = on(server, p -> ChatType.bind(ChatType.CHAT, p).name());
			check(shown.getStyle().isBold() && shown.getStyle().getColor().getValue() == Shade.PINK.color, "The name must be bold and pink: " + shown);
			check(on(server, p -> p.getTabListDisplayName()) != null, "The list of players must have the color too");

			on(server, p -> {
				for (Role role : new Role[]{Role.ROWAN, Role.TOLK, Role.WREN, Role.MAREN, Role.BJORN, Role.EMBER}) {
					p.sendSystemMessage(Voices.say(role, Component.translatable("livingseasons.band." + role.getSerializedName() + ".hello")));
				}
				return 0;
			});
			open(context, "chat_companions");
			on(server, p -> {
				new TreeMap<>(Voices.COLORS).forEach((who, color) -> {
					if (!who.equals("footman") && !who.equals("archer") && java.util.Arrays.stream(Role.values()).noneMatch(r -> r.getSerializedName().equals(who))) {
						p.sendSystemMessage(Voices.say(Component.literal(who), color, Component.literal("Good day to you, traveler!")));
					}
				});
				return 0;
			});
			open(context, "chat_trades");

			server.runCommand("execute as @p run namecolor gold");
			check(on(server, NameColors::of) == Shade.GOLD, "The command must work");
			server.runCommand("execute as @p run namecolor nonsense");
			check(on(server, NameColors::of) == Shade.GOLD, "An unknown color changes nothing");
			server.runCommand("kill @p");
			context.waitTicks(10);
			context.runOnClient(mc -> mc.player.respawn());
			context.waitTicks(20);
			check(on(server, NameColors::of) == Shade.GOLD, "The color must stay after a death");
			server.runCommand("execute as @p run namecolor white");
			check(on(server, p -> p.getDisplayName().getStyle().getColor()) == null, "White is how the game has it");
		}
	}

	private static void open(ClientGameTestContext context, String name) {
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new ChatScreen("", false)));
		context.waitTicks(4);
		TestCompat.clearToasts(context);
		context.waitTick();
		context.takeScreenshot(name);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		context.waitTicks(2);
	}

	/** Clicks a place counted from the lower right corner. */
	private static void click(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			var screen = ClientCompat.screen(mc);
			double gui = mc.getWindow().getScreenWidth() / (double) screen.width;
			return new double[]{(screen.width + x) * gui, (screen.height + y) * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}
}
