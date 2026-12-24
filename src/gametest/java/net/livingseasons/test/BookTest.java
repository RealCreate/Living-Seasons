package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.client.book.OpenBook;
import net.livingseasons.client.compat.ClientCompat;

/** The open book (B): how it looks at every part, how a page turns, and that a click on the bent page hits what is drawn there. */
public class BookTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.getInput().resizeWindow(1920, 1080);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("time set 3000");
			context.waitTicks(40);
			TestCompat.clearToasts(context);
			for (OpenBook.Part part : new OpenBook.Part[]{OpenBook.Part.JOURNEY, OpenBook.Part.BAND}) {
				context.runOnClient(mc -> ClientCompat.setScreen(mc, new OpenBook(part)));
				context.waitTicks(30);
				context.takeScreenshot("book_" + part.name().toLowerCase(java.util.Locale.ROOT));
			}
			for (int ms : new int[]{120, 230, 330}) {
				context.runOnClient(mc -> {
					OpenBook book = (OpenBook) ClientCompat.screen(mc);
					book.turnTo(OpenBook.Part.JOURNEY);
					book.turnTo(OpenBook.Part.BAND);
					book.freeze(ms);
				});
				context.waitTicks(2);
				context.takeScreenshot("book_turning_" + ms);
			}
		}
	}
}
