package net.livingseasons.client.people;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.PaintedTexture;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.people.Person;
import net.livingseasons.people.Step;
import net.livingseasons.work.BuildPayloads.GrowAsk;
import net.livingseasons.work.BuildPayloads.GrowPage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

/** How a village grows: what its next step takes on the left page, and the map with its border on the right. */
public final class GrowScreen extends BookScreen {
	private static final int MAP_X = RIGHT + 11, MAP_Y = 37, MAP = 140;
	private GrowPage page;
	private @Nullable PaintedTexture texture;
	/** The border as it is drawn right now, and the sides that are being moved: 1 west, 2 east, 4 north, 8 south, 16 all of it. */
	private int[] border = new int[4];
	private int drags;
	private double grabX, grabZ;
	private int[] grabbed = new int[4];

	GrowScreen(GrowPage page) {
		super(Component.translatable("livingseasons.grow"));
		take(page);
	}

	private void take(GrowPage fresh) {
		page = fresh;
		BoundingBox b = fresh.border();
		border = new int[] {b.minX(), b.minZ(), b.maxX() + 1, b.maxZ() + 1};
	}

	void update(GrowPage fresh) {
		take(fresh);
		if (texture != null) {
			texture.paint(land());
		}
		rebuildWidgets();
	}

	@Override
	void build() {
		if (texture == null) {
			texture = new PaintedTexture(LivingSeasons.id("village_map"), GrowPage.SIZE, GrowPage.SIZE);
			texture.paint(land());
		}
		if (page.homesWanted() > 0) {
			Step next = Step.values()[page.step().ordinal() + 1];
			WordButton grow = new WordButton(LEFT + 11, 190, 140, Component.translatable("livingseasons.grow.up", Component.translatable(next.key())), Seals.GREEN, () -> WorkPages.ask(new GrowAsk(GrowAsk.Wish.UP)),
				plain(Component.translatable("livingseasons.grow.up.about")));
			grow.active = page.isReady() || minecraft.player.isCreative();
			addRenderableWidget(grow);
		}
		addRenderableWidget(new WordButton(RIGHT + 41, 190, 80, Component.translatable("livingseasons.grow.show"), BLUE, () -> {
			WorkPages.ask(new GrowAsk(GrowAsk.Wish.SHOW));
			onClose();
		}, plain(Component.translatable("livingseasons.grow.show.about"))));
	}

	/** The map in the colors of the book. */
	private int[] land() {
		int[] out = new int[GrowPage.SIZE * GrowPage.SIZE];
		for (int i = 0; i < out.length; i++) {
			int c = page.map().length == out.length && page.map()[i] != 0 ? MapColor.getColorFromPackedId(page.map()[i]) | 0xFF000000 : 0xFFC9AE80;
			out[i] = ARGB.srgbLerp(0.22f, c, 0xFFDCC79A) | 0xFF000000;
		}
		for (int i = 0; i < page.houses().size(); i++) {
			house(out, page.houses().get(i), i < page.built() ? 0xFF8C2F24 : 0xFF5A4028, i < page.built() ? 0xFFC8694A : 0xFF9A7650);
		}
		page.sites().forEach(s -> house(out, s, 0xFF7A5A10, 0xFFF2C14E));
		return out;
	}

	private void house(int[] out, BoundingBox b, int edge, int roof) {
		int x0 = (b.minX() - page.mapX()) / page.scale(), x1 = (b.maxX() - page.mapX()) / page.scale(), z0 = (b.minZ() - page.mapZ()) / page.scale(), z1 = (b.maxZ() - page.mapZ()) / page.scale();
		for (int z = Math.max(0, z0); z <= Math.min(GrowPage.SIZE - 1, z1); z++) {
			for (int x = Math.max(0, x0); x <= Math.min(GrowPage.SIZE - 1, x1); x++) {
				boolean rim = x == x0 || x == x1 || z == z0 || z == z1;
				out[z * GrowPage.SIZE + x] = rim ? edge : roof;
			}
		}
	}

	private float mapX(double x) {
		return (float) (MAP_X + (x - page.mapX()) / page.scale() * MAP / GrowPage.SIZE);
	}

	private float mapZ(double z) {
		return (float) (MAP_Y + (z - page.mapZ()) / page.scale() * MAP / GrowPage.SIZE);
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.translatable("livingseasons.grow"), LEFT);
		Seals.centered(g, font, Component.literal(page.town()), LEFT + PAGE_W / 2, 42, Seals.INK);
		Seals.centered(g, font, Component.translatable(page.step().key()), LEFT + PAGE_W / 2, 53, Seals.GOLD_INK);
		if (page.homesWanted() == 0) {
			text(g, Component.translatable("livingseasons.grow.city"), LEFT + 6, 72, PAGE_W - 12, Seals.INK, 8);
		} else {
			g.text(font, Component.translatable("livingseasons.grow.wants", Component.translatable(Step.values()[page.step().ordinal() + 1].key())), LEFT + 6, 70, Seals.FADED, false);
			int y = 83;
			y = need(g, y, new ItemStack(Items.OAK_DOOR), Component.translatable("livingseasons.grow.homes", Math.min(page.homes(), page.homesWanted()), page.homesWanted()), page.homes() >= page.homesWanted());
			if (page.moodWanted() > 0) {
				boolean happy = page.mood() >= page.moodWanted();
				mood(g, LEFT + 10, y + 4, Person.feeling(page.mood()));
				g.text(font, Component.translatable("livingseasons.grow.mood", page.mood(), page.moodWanted()), LEFT + 28, y + 5, happy ? Seals.GREEN : Seals.INK, false);
				check(g, y, happy);
				y += 18;
			}
			for (GrowPage.Need n : page.needs()) {
				y = need(g, y, new ItemStack(n.model().icon), Component.translatable(n.model().key()), n.there());
			}
		}
		title(g, Component.translatable("livingseasons.grow.border"), RIGHT);
		if (texture != null) {
			g.fill(MAP_X - 2, MAP_Y - 2, MAP_X + MAP + 2, MAP_Y + MAP + 2, 0xFF6B5232);
			g.pose().pushMatrix();
			g.pose().translate(MAP_X, MAP_Y);
			g.pose().scale(MAP / (float) GrowPage.SIZE, MAP / (float) GrowPage.SIZE);
			ClientCompat.blit(g, texture.id, 0, 0, 0, 0, GrowPage.SIZE, GrowPage.SIZE, GrowPage.SIZE, GrowPage.SIZE);
			g.pose().popMatrix();
			int x0 = Math.round(mapX(border[0])), x1 = Math.round(mapX(border[2])), z0 = Math.round(mapZ(border[1])), z1 = Math.round(mapZ(border[3]));
			int ink = drags != 0 ? 0xFFFFE27A : 0xFFB3261E;
			g.fill(x0, z0, x1, z1, 0x18FFE27A);
			for (int i = 0; i < 2; i++) {
				g.outline(x0 - i, z0 - i, x1 - x0 + 2 * i, z1 - z0 + 2 * i, ink);
			}
			// Something to hold on to in the middle of every side.
			for (int[] at : new int[][] {{x0, (z0 + z1) / 2}, {x1, (z0 + z1) / 2}, {(x0 + x1) / 2, z0}, {(x0 + x1) / 2, z1}}) {
				g.fill(at[0] - 3, at[1] - 3, at[0] + 3, at[1] + 3, ink);
				g.fill(at[0] - 2, at[1] - 2, at[0] + 2, at[1] + 2, 0xFFFFF3D0);
			}
			if (minecraft.player != null) {
				float px = mapX(minecraft.player.getX()), pz = mapZ(minecraft.player.getZ());
				if (px > MAP_X + 2 && px < MAP_X + MAP - 2 && pz > MAP_Y + 2 && pz < MAP_Y + MAP - 2) {
					g.fill((int) px - 2, (int) pz - 2, (int) px + 2, (int) pz + 2, 0xFF1E3E78);
					g.fill((int) px - 1, (int) pz - 1, (int) px + 1, (int) pz + 1, 0xFFFFFFFF);
				}
			}
		}
		Seals.centered(g, font, Component.translatable("livingseasons.grow.size", border[2] - border[0], border[3] - border[1], page.widestX(), page.widestZ()), RIGHT + PAGE_W / 2, 180, Seals.FADED);
	}

	private int need(GuiGraphicsExtractor g, int y, ItemStack icon, Component text, boolean there) {
		g.item(icon, LEFT + 7, y);
		g.text(font, Seals.cut(font, text.getString(), PAGE_W - 48), LEFT + 28, y + 5, there ? Seals.GREEN : Seals.INK, false);
		check(g, y, there);
		return y + 18;
	}

	/** A tick for what is there, and an empty box for what is not. */
	private void check(GuiGraphicsExtractor g, int y, boolean there) {
		int x = LEFT + PAGE_W - 17;
		g.outline(x, y + 4, 9, 9, there ? Seals.GREEN : Seals.FADED);
		if (there) {
			for (int[] p : new int[][] {{2, 4}, {3, 5}, {4, 6}, {5, 4}, {6, 3}, {7, 1}}) {
				g.fill(x + p[0], y + 3 + p[1], x + p[0] + 1, y + 5 + p[1], Seals.GREEN);
			}
		}
	}

	// --- Moving the border ---

	private double landX(double x) {
		return page.mapX() + ((x - originX) / scale - MAP_X) * GrowPage.SIZE / MAP * page.scale();
	}

	private double landZ(double y) {
		return page.mapZ() + ((y - originY) / scale - MAP_Y) * GrowPage.SIZE / MAP * page.scale();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		double bx = (event.x() - originX) / scale, by = (event.y() - originY) / scale;
		if (event.isLeftMouse() && bx >= MAP_X - 4 && bx <= MAP_X + MAP + 4 && by >= MAP_Y - 4 && by <= MAP_Y + MAP + 4) {
			double near = 7.0 * GrowPage.SIZE / MAP * page.scale(), x = landX(event.x()), z = landZ(event.y());
			drags = 0;
			boolean inX = x > border[0] - near && x < border[2] + near, inZ = z > border[1] - near && z < border[3] + near;
			if (inX && inZ) {
				drags |= Math.abs(x - border[0]) < near ? 1 : Math.abs(x - border[2]) < near ? 2 : 0;
				drags |= Math.abs(z - border[1]) < near ? 4 : Math.abs(z - border[3]) < near ? 8 : 0;
				if (drags == 0) {
					drags = 16;
				}
				grabX = x;
				grabZ = z;
				grabbed = border.clone();
				return true;
			}
		}
		return super.mouseClicked(event, twice);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (drags == 0) {
			return super.mouseDragged(event, dx, dy);
		}
		int x = (int) Math.round(landX(event.x()) - grabX), z = (int) Math.round(landZ(event.y()) - grabZ);
		BoundingBox least = page.least();
		border = grabbed.clone();
		if ((drags & 16) != 0) {
			x = Math.clamp(x, least.maxX() + 1 - grabbed[2], Math.max(least.maxX() + 1 - grabbed[2], least.minX() - grabbed[0]));
			z = Math.clamp(z, least.maxZ() + 1 - grabbed[3], Math.max(least.maxZ() + 1 - grabbed[3], least.minZ() - grabbed[1]));
			border = new int[] {grabbed[0] + x, grabbed[1] + z, grabbed[2] + x, grabbed[3] + z};
			return true;
		}
		// Never into the village, and no longer than it may be.
		if ((drags & 1) != 0) {
			border[0] = Math.clamp(grabbed[0] + x, Math.min(least.minX(), border[2] - page.widestX()), least.minX());
		} else if ((drags & 2) != 0) {
			border[2] = Math.clamp(grabbed[2] + x, least.maxX() + 1, Math.max(least.maxX() + 1, border[0] + page.widestX()));
		}
		if ((drags & 4) != 0) {
			border[1] = Math.clamp(grabbed[1] + z, Math.min(least.minZ(), border[3] - page.widestZ()), least.minZ());
		} else if ((drags & 8) != 0) {
			border[3] = Math.clamp(grabbed[3] + z, least.maxZ() + 1, Math.max(least.maxZ() + 1, border[1] + page.widestZ()));
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (drags != 0) {
			drags = 0;
			if (!Arrays.equals(border, grabbed)) {
				WorkPages.ask(new GrowAsk(GrowAsk.Wish.BORDER, border[0], border[1], border[2] - 1, border[3] - 1));
			}
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public void removed() {
		super.removed();
		if (texture != null) {
			texture.close();
			texture = null;
		}
	}
}
