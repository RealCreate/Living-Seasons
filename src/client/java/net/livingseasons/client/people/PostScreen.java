package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.work.Job;
import net.livingseasons.work.WorkPayloads.PostAsk;
import net.livingseasons.work.WorkPayloads.PostPage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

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
		for (int i = 0; i < Job.OUTSIDE.length; i++) {
			Job job = Job.OUTSIDE[i];
			addRenderableWidget(new ItemButton(LEFT + 8 + i * 32, 58, new ItemStack(job.icon), null, (right, shift) -> set(job, page.radius(), job != Job.FARMER)) {
				@Override
				java.util.List<Component> lines() {
					return java.util.List.of(gold(Component.translatable(job.key())), plain(Component.translatable(job.key() + ".place")));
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
		if (grows()) {
			String key = "livingseasons.post.grow." + page.job().getSerializedName();
			addRenderableWidget(new WordButton(LEFT + 8, 146, 146, Component.translatable(key + (page.grow() ? ".on" : ".off")), page.grow() ? Seals.GREEN : Seals.FADED, () -> set(page.job(), page.radius(), !page.grow()),
				plain(Component.translatable(key + ".about"))));
		}
		addRenderableWidget(new WordButton(RIGHT + 42, 192, 78, Component.translatable("livingseasons.board"), BLUE, () -> WorkPages.ask(WorkPages.openBoard()), plain(Component.translatable("livingseasons.board.about"))));
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.translatable("block.livingseasons.work_post"), LEFT);
		g.text(font, Component.translatable("livingseasons.post.job"), LEFT + 6, 44, Seals.FADED, false);
		g.text(font, Component.translatable("livingseasons.post.size"), LEFT + 6, 90, Seals.FADED, false);
		int wide = page.radius() * 2 + 1;
		Seals.centered(g, font, Component.translatable("livingseasons.post.blocks", wide, wide), LEFT + PAGE_W / 2, 109, Seals.INK);
		if (grows()) {
			g.text(font, Component.translatable("livingseasons.post.grow"), LEFT + 6, 132, Seals.FADED, false);
		}
		text(g, Component.translatable("livingseasons.post.edge"), LEFT + 6, 172, PAGE_W - 12, Seals.FADED, 4);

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
}
