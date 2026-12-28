package net.livingseasons.client.band;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** The shape of a player with the nose of a villager, and all that companions, soldiers and marauders wear on top. tools/band/build_band.py draws them. */
final class FighterModel extends HumanoidModel<FighterModel.State> {
	/** What not everyone wears. */
	enum Gear {
		CAPE, PADS, BEARD, HORNS, QUIVER, ROBE, HAT, BANNER
	}

	static final class State extends HumanoidRenderState {
		Set<Gear> gear = EnumSet.noneOf(Gear.class);
		Identifier texture = FighterRenderer.PLAIN;
		@Nullable Identifier glow;
		boolean marked;
	}

	private final Map<Gear, ModelPart[]> parts = new EnumMap<>(Gear.class);
	private final ModelPart cape;
	private final ModelPart cloth;

	FighterModel() {
		super(shape().bakeRoot());
		cape = body.getChild("cape");
		ModelPart pole = body.getChild("pole");
		cloth = pole.getChild("cloth");
		parts.put(Gear.CAPE, new ModelPart[]{cape});
		parts.put(Gear.PADS, new ModelPart[]{rightArm.getChild("pad"), leftArm.getChild("pad")});
		parts.put(Gear.BEARD, new ModelPart[]{head.getChild("beard")});
		parts.put(Gear.HORNS, new ModelPart[]{head.getChild("right_horn"), head.getChild("left_horn")});
		parts.put(Gear.QUIVER, new ModelPart[]{body.getChild("quiver")});
		parts.put(Gear.ROBE, new ModelPart[]{rightLeg.getChild("robe"), leftLeg.getChild("robe")});
		parts.put(Gear.HAT, new ModelPart[]{head.getChild("brim"), head.getChild("crown"), head.getChild("feather")});
		parts.put(Gear.BANNER, new ModelPart[]{pole});
	}

	private static CubeListBuilder box(int u, int v, float x, float y, float z, float w, float h, float d) {
		return CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d);
	}

	private static LayerDefinition shape() {
		MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
		PartDefinition head = mesh.getRoot().getChild("head");
		head.addOrReplaceChild("nose", box(24, 0, -1, -3, -6, 2, 4, 2), PartPose.ZERO);
		head.addOrReplaceChild("beard", box(110, 0, -4, 0, 0, 8, 6, 1), PartPose.offsetAndRotation(0, -1.5f, -4.8f, 0.12f, 0, 0));
		head.addOrReplaceChild("right_horn", horn(false), PartPose.offsetAndRotation(-4, -7, 0, 0, 0, -0.9f));
		head.addOrReplaceChild("left_horn", horn(true), PartPose.offsetAndRotation(4, -7, 0, 0, 0, 0.9f));
		head.addOrReplaceChild("brim", box(0, 32, -6, -1, -6, 12, 1, 12), PartPose.offsetAndRotation(0, -6.6f, 0, -0.06f, 0, 0.08f));
		head.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(0, 46).addBox(-3, -5, -3, 6, 4, 6, new CubeDeformation(1.1f, 0.6f, 1.1f)), PartPose.offsetAndRotation(0, -6.6f, 0, -0.06f, 0, 0.08f));
		head.addOrReplaceChild("feather", box(64, 44, -0.5f, -5, 0, 1, 5, 8), PartPose.offsetAndRotation(4.3f, -8, -1, 0.35f, 0.15f, 0.1f));
		PartDefinition body = mesh.getRoot().getChild("body");
		body.addOrReplaceChild("cape", box(64, 0, -5, 0, 0, 10, 18, 1), PartPose.offset(0, 0, 2));
		body.addOrReplaceChild("quiver", box(98, 12, -1.5f, -5, 0, 3, 10, 3), PartPose.offsetAndRotation(0, 5, 2.1f, 0, 0, 0.6f));
		PartDefinition pole = body.addOrReplaceChild("pole", box(124, 8, -0.5f, -28, 0, 1, 34, 1), PartPose.offsetAndRotation(0, 4, 2.6f, -0.06f, 0, 0));
		pole.addOrReplaceChild("cloth", box(64, 22, -7, 0, 0, 14, 20, 1), PartPose.offset(0, -27, 1));
		for (String side : new String[]{"right", "left"}) {
			boolean left = side.equals("left");
			mesh.getRoot().getChild(side + "_arm").addOrReplaceChild("pad", CubeListBuilder.create().texOffs(88, 0).mirror(left).addBox(left ? -0.6f : -4.4f, -3.2f, -3, 5, 4, 6), PartPose.offsetAndRotation(0, 0, 0, 0, 0, left ? 0.12f : -0.12f));
			mesh.getRoot().getChild(side + "_leg").addOrReplaceChild("robe", CubeListBuilder.create().texOffs(94, 26).mirror(left).addBox(-2.5f, -0.5f, -2.5f, 5, 11, 5), PartPose.ZERO);
		}
		return LayerDefinition.create(mesh, 128, 64);
	}

	/** Out to the side, then up. */
	private static CubeListBuilder horn(boolean left) {
		return CubeListBuilder.create().texOffs(88, 12).mirror(left).addBox(-1, -5, -1, 2, 6, 2).addBox(left ? -2.6f : 0.6f, -8.5f, -1, 2, 6, 2, new CubeDeformation(-0.3f));
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		parts.forEach((gear, some) -> {
			for (ModelPart part : some) {
				part.visible = state.gear.contains(gear);
			}
		});
		float wind = Mth.sin(state.ageInTicks * 0.07f);
		cape.xRot = 0.1f + 0.03f * wind + Math.min(0.9f, state.walkAnimationSpeed * 0.75f);
		cloth.xRot = 0.05f + 0.05f * wind + Math.min(0.5f, state.walkAnimationSpeed * 0.4f);
		cloth.zRot = 0.02f * Mth.sin(state.ageInTicks * 0.05f);
	}
}
