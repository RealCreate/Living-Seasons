package net.livingseasons.client.people;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.PaintedTexture;
import net.livingseasons.work.BuildPayloads.GrowPage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

/** A page with the map of the village on its right side. */
abstract class MapScreen extends BookScreen {
	static final int MAP_X = RIGHT + 11, MAP_Y = 37, MAP = 140;
	GrowPage page;
	private @Nullable PaintedTexture texture;

	MapScreen(Component title, GrowPage page) {
		super(title);
		this.page = page;
	}

	/** Draws the map anew. */
	void paint() {
		if (texture == null) {
			texture = new PaintedTexture(LivingSeasons.id("village_map"), GrowPage.SIZE, GrowPage.SIZE);
		}
		texture.paint(land());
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

	float mapX(double x) {
		return (float) (MAP_X + (x - page.mapX()) / page.scale() * MAP / GrowPage.SIZE);
	}

	float mapZ(double z) {
		return (float) (MAP_Y + (z - page.mapZ()) / page.scale() * MAP / GrowPage.SIZE);
	}

	double landX(double x) {
		return page.mapX() + ((x - originX) / scale - MAP_X) * GrowPage.SIZE / MAP * page.scale();
	}

	double landZ(double y) {
		return page.mapZ() + ((y - originY) / scale - MAP_Y) * GrowPage.SIZE / MAP * page.scale();
	}

	/** @return whether there is a map */
	boolean drawMap(GuiGraphicsExtractor g) {
		if (texture == null) {
			return false;
		}
		g.fill(MAP_X - 2, MAP_Y - 2, MAP_X + MAP + 2, MAP_Y + MAP + 2, 0xFF6B5232);
		g.pose().pushMatrix();
		g.pose().translate(MAP_X, MAP_Y);
		g.pose().scale(MAP / (float) GrowPage.SIZE, MAP / (float) GrowPage.SIZE);
		ClientCompat.blit(g, texture.id, 0, 0, 0, 0, GrowPage.SIZE, GrowPage.SIZE, GrowPage.SIZE, GrowPage.SIZE);
		g.pose().popMatrix();
		return true;
	}

	/** A white dot where the player is. */
	void drawYou(GuiGraphicsExtractor g) {
		if (minecraft.player == null) {
			return;
		}
		float px = mapX(minecraft.player.getX()), pz = mapZ(minecraft.player.getZ());
		if (px > MAP_X + 2 && px < MAP_X + MAP - 2 && pz > MAP_Y + 2 && pz < MAP_Y + MAP - 2) {
			g.fill((int) px - 2, (int) pz - 2, (int) px + 2, (int) pz + 2, 0xFF1E3E78);
			g.fill((int) px - 1, (int) pz - 1, (int) px + 1, (int) pz + 1, 0xFFFFFFFF);
		}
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
