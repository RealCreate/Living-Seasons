package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.work.Job;
import net.livingseasons.work.WorkPayloads.PostAsk;
import net.livingseasons.work.WorkPayloads.PostPage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;

/** A work post: who works here, and how far their place reaches. */
public final class PostScreen extends BookScreen {
	private PostPage page;

	PostScreen(PostPage page) {
		super(Component.translatable("block.livingseasons.work_post"));
		this.page = page;
	}

	void update(PostPage fresh) {
		page = fresh;
		rebuildWidgets();
	}

	private void set(Job job, int radius, boolean grow) {
		WorkPages.ask(new PostAsk(page.pos(), job, Math.clamp(radius, 4, job.widest), grow));
	}

	/** Whether there is anything to choose about planting. */
	private boolean grows() {
		return page.job() == Job.FARMER || page.job() == Job.WOODCUTTER || page.job() == Job.HERDER;
	}

	@Override
	void build() {
		if (page.depth() >= 0) {
			addRenderableWidget(new WordButton(RIGHT + 42, 192, 78, Component.translatable("livingseasons.board"), BLUE, () -> WorkPages.ask(WorkPages.openBoard()), plain(Component.translatable("livingseasons.board.about"))));
			return;
		}
		List<Job> jobs = Arrays.stream(Job.OUTSIDE).filter(j -> j != Job.MINER).toList();
		for (int i = 0; i < jobs.size(); i++) {
			Job job = jobs.get(i);
			addRenderableWidget(new ItemButton(LEFT + 5 + i * 19, 58, new ItemStack(job.icon), null, (right, shift) -> set(job, page.radius(), job != Job.FARMER)) {
				@Override
				List<Component> lines() {
					return List.of(gold(Component.translatable(job.key())), plain(Component.translatable(job.key() + ".place")));
				}

				@Override
				void drawInBook(GuiGraphicsExtractor g) {
					super.drawInBook(g);
					if (job == page.job()) {
						g.outline(bookX, bookY, 18, 18, Seals.RED);
						g.outline(bookX - 1, bookY - 1, 20, 20, Seals.RED);
					}
				}
			});
		}
		addRenderableWidget(new WordButton(LEFT + 8, 104, 22, Component.literal("-"), Seals.RED, () -> set(page.job(), page.radius() - 2, page.grow())));
		addRenderableWidget(new WordButton(LEFT + 132, 104, 22, Component.literal("+"), Seals.GREEN, () -> set(page.job(), page.radius() + 2, page.grow())));
		if (page.job() == Job.TRADER || page.job() == Job.DRAGON_KEEPER) {
			boolean trade = page.job() == Job.TRADER;
			String key = trade ? "livingseasons.trade" : "livingseasons.roost";
			addRenderableWidget(new WordButton(LEFT + 8, 146, 146, Component.translatable(key), Seals.GREEN, () -> WorkPages.ask(trade ? new net.livingseasons.work.TradePayloads.TradeAsk() : new net.livingseasons.work.TradePayloads.RoostAsk(-1, -1)),
				plain(Component.translatable(key + ".about"))));
		}
		if (grows()) {
			String key = "livingseasons.post.grow." + page.job().getSerializedName();
			addRenderableWidget(new WordButton(LEFT + 8, 146, 146, Component.translatable(key + (page.grow() ? ".on" : ".off")), page.grow() ? Seals.GREEN : Seals.FADED, () -> set(page.job(), page.radius(), !page.grow()),
				plain(Component.translatable(key + ".about"))));
		}
		addRenderableWidget(new WordButton(RIGHT + 42, 192, 78, Component.translatable("livingseasons.board"), BLUE, () -> WorkPages.ask(WorkPages.openBoard()), plain(Component.translatable("livingseasons.board.about"))));
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		if (page.depth() >= 0) {
			mine(g);
		} else {
			place(g);
		}
		title(g, Component.translatable(page.job().key()), RIGHT);
		int y = text(g, Component.translatable(page.job().key() + ".place"), RIGHT + 6, 44, PAGE_W - 12, Seals.INK, 6) + 6;
		if (page.workers().isEmpty()) {
			text(g, Component.translatable("livingseasons.post.nobody"), RIGHT + 6, y, PAGE_W - 12, Seals.RED, 4);
			return;
		}
		g.text(font, Component.translatable("livingseasons.post.workers"), RIGHT + 6, y, Seals.FADED, false);
		y += 12;
		for (int i = 0; i < page.workers().size() && y < 180; i++, y += 10) {
			g.text(font, Seals.cut(font, page.workers().get(i), PAGE_W - 16), RIGHT + 10, y, Seals.INK, false);
		}
	}

	/** A drawing of the mine: its shaft as deep as it is, with the levels that are done. */
	private void mine(GuiGraphicsExtractor g) {
		title(g, Component.translatable("livingseasons.mine"), LEFT);
		int top = 48, high = 142, x = LEFT + 26, all = Math.max(1, page.levels() * 12);
		g.fill(LEFT + 6, top, LEFT + 60, top + high, 0xFF8E7D66);
		g.fill(LEFT + 6, top, LEFT + 60, top + 3, 0xFF6E8A48);
		int deep = Math.clamp((long) page.depth() * high / all, 0, high);
		g.fill(x, top, x + 14, top + deep, 0xFF2E2620);
		for (int i = 1; i <= page.levels(); i++) {
			int y = top + i * high / page.levels();
			if (page.depth() >= i * 12) {
				g.fill(i <= page.done() ? LEFT + 10 : LEFT + 20, y - 5, i <= page.done() ? LEFT + 56 : x, y - 1, 0xFF2E2620);
			}
			g.text(font, Component.literal(String.valueOf(i)), LEFT + 64, y - 9, i <= page.done() ? Seals.GREEN : Seals.FADED, false);
		}
		int y = text(g, Component.translatable("livingseasons.mine.depth", page.depth()), LEFT + 78, 50, PAGE_W - 80, Seals.INK, 3) + 5;
		y = text(g, Component.translatable("livingseasons.mine.levels", page.done(), page.levels()), LEFT + 78, y, PAGE_W - 80, Seals.INK, 3) + 5;
		text(g, Component.translatable("livingseasons.mine.about"), LEFT + 78, y, PAGE_W - 80, Seals.FADED, 11);
	}

	private void place(GuiGraphicsExtractor g) {
		title(g, Component.translatable("block.livingseasons.work_post"), LEFT);
		g.text(font, Component.translatable("livingseasons.post.job"), LEFT + 6, 44, Seals.FADED, false);
		g.text(font, Component.translatable("livingseasons.post.size"), LEFT + 6, 90, Seals.FADED, false);
		int wide = page.radius() * 2 + 1;
		Seals.centered(g, font, Component.translatable("livingseasons.post.blocks", wide, wide), LEFT + PAGE_W / 2, 109, Seals.INK);
		if (grows()) {
			g.text(font, Component.translatable("livingseasons.post.grow"), LEFT + 6, 132, Seals.FADED, false);
		}
		text(g, Component.translatable("livingseasons.post.edge"), LEFT + 6, 172, PAGE_W - 12, Seals.FADED, 4);
	}
}
