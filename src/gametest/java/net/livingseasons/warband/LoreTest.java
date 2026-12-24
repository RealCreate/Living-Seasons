package net.livingseasons.warband;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.band.BandConfig;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Role;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.story.Lore;
import net.livingseasons.story.StoryBook;
import net.livingseasons.test.SmokeTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Function;

/** The torn pages: every text is there, pages come back for deeds, the hint leads on to the elder dragon, and all of it is saved. */
public class LoreTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		BandConfig.INSTANCE = new BandConfig();
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			context.runOnClient(mc -> {
				for (Lore.Page page : Lore.PAGES) {
					for (String part : List.of("", ".text", ".lost")) {
						if (!page.id().equals("empty") || !part.equals(".lost")) {
							check(Language.getInstance().has("livingseasons.lore." + page.id() + part), "No text for " + page.id() + part);
						}
					}
				}
				for (StoryBook.Chapter chapter : StoryBook.CHAPTERS) {
					check(Language.getInstance().has("livingseasons.lore.said." + chapter.id()), "Nobody speaks after " + chapter.id());
				}
			});
			waitFor(context, "empty", "fire");
			check(pages(context) == 1, "A new book has one page, not " + pages(context));
			context.waitTicks(20);
			context.takeScreenshot("lore_card");

			// The quest line gives a page, a new hint and a word from a companion for every chapter.
			on(server, p -> {
				Bands.join(p, Role.ROWAN, null);
				return 0;
			});
			for (StoryBook.Chapter chapter : StoryBook.CHAPTERS) {
				int n = StoryBook.CHAPTERS.indexOf(chapter);
				for (int i = 0; i < chapter.steps().size(); i++) {
					server.runCommand("story next @p");
				}
				String hint = n + 1 < 8 ? StoryBook.CHAPTERS.get(n + 1).id() : n + 1 == 8 ? "door" : "egg";
				waitFor(context, chapter.id(), hint);
				if (n == 0) {
					context.takeScreenshot("lore_said");
				}
			}
			check(pages(context) == 10, "Nine chapters and the first page, not " + pages(context));

			// On from there, by what players do.
			deed(server, "army/frost");
			waitFor(context, "frost", "egg");
			deed(server, "dragon_hatched");
			waitFor(context, "egg", "grow");
			give(server, "tide_memory");
			waitFor(context, "seven", "seven");
			give(server, "elder_chart");
			waitFor(context, "seven", "back");
			server.runCommand("clear @p");
			context.waitTicks(40);
			waitFor(context, "seven", "back"); // also when the chart lies in a chest
			deed(server, "elder/lair");
			waitFor(context, "sleeper", "first");
			deed(server, "elder/won");
			waitFor(context, "first", "horn");
			deed(server, "elder/ridden");
			waitFor(context, "wet", "pages");
			server.runCommand("lore @p find all");
			waitFor(context, "mines", "open");
			check(pages(context) == Lore.PAGES.size(), "Every page must be there");
			server.runCommand("kill @p");
			context.waitTicks(20);
			context.runOnClient(mc -> mc.player.respawn());
			context.waitTicks(20);
			check(pages(context) == Lore.PAGES.size(), "Pages must outlive their reader");
			save = sp.getWorldSave();
		}
		try (TestSingleplayerContext sp = save.open()) {
			context.waitTicks(20);
			check(pages(context) == Lore.PAGES.size(), "Pages must be saved");
			// Someone who has done a lot before there were pages gets one card for all of them.
			sp.getServer().runCommand("lore @p forget");
			waitFor(context, "wet", "pages");
			check(pages(context) == 16, "What was done before must count, not " + pages(context));
		}
	}

	private static int pages(ClientGameTestContext context) {
		return context.computeOnClient(mc -> (int) Lore.PAGES.stream().filter(p -> Lore.has(mc.player, p)).count());
	}

	private static void waitFor(ClientGameTestContext context, String page, String hint) {
		Lore.Page wanted = Lore.PAGES.stream().filter(p -> p.id().equals(page)).findFirst().orElseThrow();
		String seen = "";
		for (int i = 0; i < 40; i++) {
			context.waitTicks(5);
			seen = context.computeOnClient(mc -> Lore.has(mc.player, wanted) + " " + (Lore.hint(mc.player) != null
				&& Lore.hint(mc.player).getContents() instanceof TranslatableContents t && Language.getInstance().has(t.getKey()) ? t.getKey() : ""));
			if (seen.equals("true livingseasons.lore.hint." + hint)) {
				return;
			}
		}
		throw new AssertionError("Page " + page + " with hint " + hint + " expected, seen: " + seen);
	}

	private static void deed(TestServerContext server, String stat) {
		on(server, p -> {
			Deeds.max(p, stat, 1);
			return 0;
		});
	}

	private static void give(TestServerContext server, String item) {
		on(server, p -> p.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("livingseasons", item)))));
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> what) {
		return server.computeOnServer(s -> what.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
