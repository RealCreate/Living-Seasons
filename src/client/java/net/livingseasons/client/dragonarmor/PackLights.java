package net.livingseasons.client.dragonarmor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.backpack.PackLook;
import net.livingseasons.backpack.PackTier;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** The light on backpacks of dragon scales: a gem for each kind on the flap, and pieces that float above the best of them. */
public final class PackLights extends ArmorOrnament {
	private static final int KINDS = DragonKind.values().length;

	private PackLights(PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		super(pose, out, light, overlay);
	}

	public static void draw(PackLook look, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		PackLights lights = new PackLights(pose, out, light, overlay);
		boolean elder = look.tier() == PackTier.ELDER;
		for (DragonKind kind : look.scales().kinds()) {
			int i = kind.ordinal();
			int color = EssenceLook.color(kind);
			// They stand in an arch over the clasp, like a crown. Those that rest are dark.
			float side = i - (KINDS - 1) / 2f;
			lights.push();
			lights.at.translate(side * (elder ? 1.45f : 1.28f), (elder ? 0.9f : 1.2f) + side * side * 0.19f, elder ? 8.9f : 7.9f);
			lights.gem(look.scales().works(kind) ? color : ARGB.linearLerp(0.75f, color, 0xFF000000), 0.62f);
			lights.pop();
		}
		if (elder) {
			float time = Util.getMillis() % 628319 / 1000f;
			for (int i = 0; i < 5; i++) {
				lights.push();
				lights.at.translate((i - 2) * 2.3f, -5.6f - (i % 2 == 0 ? 0.6f : 0) + (i - 2) * (i - 2) * 0.35f + Mth.sin(time * 1.6f + i * 1.9f) * 0.4f, 4.6f).rotateY(time * 0.8f + i);
				lights.blade(EssenceLook.elder(i / 5f), 0, 0, i == 2 ? 3f : 2.1f, 1.1f, 1.1f);
				lights.pop();
			}
		}
	}

	/** A cut stone that stands on its point, with a bright middle. */
	private void gem(int color, float size) {
		at.rotateZ(Mth.PI / 4);
		box(PALE_LIGHT, color, -size, -size, -0.35f, size, size, 0.45f);
		box(PALE_LIGHT, ARGB.linearLerp(0.6f, color, WHITE), -size * 0.45f, -size * 0.45f, 0.3f, size * 0.45f, size * 0.45f, 0.65f);
	}
}
