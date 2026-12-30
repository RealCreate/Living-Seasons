package net.livingseasons.client.people;

import net.livingseasons.LivingSeasons;
import net.livingseasons.people.Looks;
import net.livingseasons.people.Person;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.npc.BabyVillagerModel;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;

/** What people wear over the body of the game's villager. Positions on the sheets must match tools/people/build_people.py. */
final class PersonModels {
	static final ModelLayerLocation DRESS = layer("dress"), TUNIC = layer("tunic"), SMALL = layer("small_clothes"), HAIR = layer("hair"), SMALL_HAIR = layer("small_hair"), GEAR = layer("gear"), ARMS = layer("arms");

	private PersonModels() {
	}

	private static ModelLayerLocation layer(String name) {
		return new ModelLayerLocation(LivingSeasons.id("person"), name);
	}

	/** The game's villager without a head, and with a wide hem. */
	static LayerDefinition dress() {
		MeshDefinition mesh = VillagerModel.createNoHatModel();
		mesh.getRoot().getChild("body").addOrReplaceChild("hem", CubeListBuilder.create().texOffs(0, 0).addBox(-5, 18.4f, -4, 10, 5, 8, new CubeDeformation(0.1f)), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	static LayerDefinition tunic() {
		return LayerDefinition.create(VillagerModel.createNoHatModel(), 64, 64);
	}

	static LayerDefinition small() {
		return LayerDefinition.create(BabyVillagerModel.createNoHatModel(), 64, 64);
	}

	static LayerDefinition hair() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition head = body(mesh, 0);
		box(head, "cap_w", 0, 0, -4, -10, -4, 8, 10, 8, 0.28f);
		box(head, "cap_m", 32, 0, -4, -10, -4, 8, 10, 8, 0.24f);
		box(head, "back", 0, 18, -4.5f, -4, 3.4f, 9, 9, 2, 0);
		box(head, "lock_r", 22, 18, -4.9f, -6, -2.5f, 1, 8, 4, 0);
		box(head, "lock_l", 22, 18, 3.9f, -6, -2.5f, 1, 8, 4, 0);
		box(head, "braid", 32, 18, -1, -3, 4, 2, 10, 2, 0.2f);
		box(head, "braid_r", 32, 18, -5, -3, -3.4f, 2, 10, 2, 0);
		box(head, "braid_l", 32, 18, 3, -3, -3.4f, 2, 10, 2, 0);
		box(head, "bun", 40, 18, -2, -8, 4, 4, 4, 3, 0.1f);
		box(head, "tail", 54, 18, -1, -7, 4, 2, 6, 2, 0.1f);
		box(head, "long_beard", 0, 30, -3.5f, -1.6f, -5.1f, 7, 6, 1, 0.1f);
		box(head, "short_beard", 16, 30, -4, -3, -4, 8, 3, 6, 0.3f);
		box(head, "moustache", 44, 30, -3, -1.9f, -5.3f, 6, 1, 1, 0);
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** A top hat, a helmet, and what is worn over the clothes: a chain of office, a sash or armor. */
	static LayerDefinition gear() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition head = body(mesh, 0);
		box(head, "brim", 0, 0, -6, -9.6f, -6, 12, 1, 12, 0.05f);
		box(head, "crown", 0, 14, -4, -17, -4, 8, 8, 8, 0.6f);
		box(head, "helmet", 32, 14, -4, -10, -4, 8, 6, 8, 0.75f);
		// The sleeves of the robe, a little wider than those below.
		mesh.getRoot().addOrReplaceChild("arms", CubeListBuilder.create().texOffs(44, 22).addBox(-8, -2, -2, 4, 8, 4, new CubeDeformation(0.3f)).texOffs(44, 22).mirror().addBox(4, -2, -2, 4, 8, 4, new CubeDeformation(0.3f)),
			PartPose.offsetAndRotation(0, 3, -1, -0.75f, 0, 0));
		mesh.getRoot().addOrReplaceChild("plate", CubeListBuilder.create().texOffs(0, 38).addBox(-4, 0, -3, 8, 20, 6, new CubeDeformation(0.75f)), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** Arms that aren't folded, from the same places on the sheets as those that are. */
	static LayerDefinition arms() {
		MeshDefinition mesh = new MeshDefinition();
		body(mesh, 0);
		mesh.getRoot().addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(44, 22).addBox(-3, -2, -2, 4, 8, 4).texOffs(40, 38).addBox(-3, 6, -2, 4, 4, 4), PartPose.offset(-5, 2, 0));
		mesh.getRoot().addOrReplaceChild("left_arm", CubeListBuilder.create().mirror().texOffs(44, 22).addBox(-1, -2, -2, 4, 8, 4).texOffs(40, 38).addBox(-1, 6, -2, 4, 4, 4), PartPose.offset(5, 2, 0));
		return LayerDefinition.create(mesh, 64, 64);
	}

	static final class Arms extends VillagerModel {
		private final ModelPart right, left;

		Arms(ModelPart root) {
			super(root);
			right = root.getChild("right_arm");
			left = root.getChild("left_arm");
		}

		@Override
		public void setupAnim(VillagerRenderState state) {
			super.setupAnim(state);
			PeopleClient.Shown shown = state.getData(PeopleClient.SHOWN);
			if (shown == null) {
				return;
			}
			float walk = net.minecraft.util.Mth.cos(state.walkAnimationPos * 0.6662f) * state.walkAnimationSpeed, turn = state.yRot * net.minecraft.util.Mth.DEG_TO_RAD, nod = state.xRot * net.minecraft.util.Mth.DEG_TO_RAD;
			if (shown.arms() == 3) {
				right.yRot = -0.1f + turn;
				right.xRot = -net.minecraft.util.Mth.HALF_PI + nod;
				left.xRot = -0.94f + nod;
				left.yRot = turn - 0.4f;
				left.zRot = net.minecraft.util.Mth.HALF_PI;
				return;
			}
			right.xRot = -walk - 0.25f;
			left.xRot = walk;
			if (shown.swing() > 0 && shown.arms() == 1) {
				right.xRot = -2.2f + 1.9f * shown.swing();
			}
		}

		void toHand(com.mojang.blaze3d.vertex.PoseStack pose) {
			root.translateAndRotate(pose);
			right.translateAndRotate(pose);
		}
	}

	/** The model is drawn when the frame ends, so there is one for each way it can look. */
	static final class Gear {
		private final Piece[] pieces = new Piece[3];

		Gear(ModelPart root) {
			for (int i = 0; i < pieces.length; i++) {
				pieces[i] = new Piece(root, i);
			}
		}

		VillagerModel showing(int what) {
			return pieces[what];
		}
	}

	private static final class Piece extends VillagerModel {
		private final ModelPart head, plate, sleeves;
		private final int what;

		Piece(ModelPart root, int what) {
			super(root);
			head = root.getChild("head");
			plate = root.getChild("plate");
			sleeves = root.getChild("arms");
			this.what = what;
		}

		@Override
		public void setupAnim(VillagerRenderState state) {
			super.setupAnim(state);
			head.getChild("brim").visible = what == 0;
			head.getChild("crown").visible = what == 0;
			head.getChild("helmet").visible = what == 1;
			plate.visible = what != 1;
			PeopleClient.Shown shown = state.getData(PeopleClient.SHOWN);
			sleeves.visible = what == 0 && (shown == null || shown.arms() == 0);
			if (what == 0 && shown != null && shown.office() == 2) {
				head.getChild("brim").visible = false;
				head.getChild("crown").visible = false;
			}
		}
	}

	static LayerDefinition smallHair() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition head = body(mesh, 16);
		box(head, "cap_w", 0, 44, -4, -8, -3.5f, 8, 8, 7, 0.22f);
		box(head, "cap_m", 30, 44, -4, -8, -3.5f, 8, 8, 7, 0.2f);
		box(head, "tail_r", 44, 33, -6, -6, -0.5f, 2, 5, 2, 0);
		box(head, "tail_l", 44, 33, 4, -6, -0.5f, 2, 5, 2, 0);
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** The parts that the model of a villager must have, all of them empty. */
	private static PartDefinition body(MeshDefinition mesh, float y) {
		for (String part : new String[]{"right_leg", "left_leg", "arms"}) {
			mesh.getRoot().addOrReplaceChild(part, CubeListBuilder.create(), PartPose.ZERO);
		}
		return mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create(), PartPose.offset(0, y, 0));
	}

	private static void box(PartDefinition head, String name, int u, int v, float x, float y, float z, int w, int h, int d, float grow) {
		head.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d, new CubeDeformation(grow)), PartPose.ZERO);
	}

	/** Hair turns with the head. Which parts are there depends on who wears it. */
	static final class Hair extends VillagerModel {
		private final ModelPart head;
		private final boolean small;

		Hair(ModelPart root, boolean small) {
			super(root);
			head = root.getChild("head");
			this.small = small;
		}

		@Override
		public void setupAnim(VillagerRenderState state) {
			super.setupAnim(state);
			PeopleClient.Shown shown = state.getData(PeopleClient.SHOWN);
			if (shown == null) {
				return;
			}
			Person person = shown.person();
			int style = Looks.style(person.look());
			show("cap_w", person.woman());
			if (small) {
				show("cap_m", !person.woman());
				show("tail_r", person.woman() && style < 5);
				show("tail_l", person.woman() && style < 5);
				return;
			}
			boolean woman = person.woman();
			show("cap_m", !woman && style != 5);
			show("back", woman ? style == 0 || style == 4 : style == 4);
			show("lock_r", woman && (style == 0 || style == 7));
			show("lock_l", woman && (style == 0 || style == 7));
			show("bun", woman && (style == 1 || style == 6));
			show("braid", woman && style == 2);
			show("braid_r", woman && style == 3);
			show("braid_l", woman && style == 3);
			show("tail", woman ? style == 5 : style == 6);
			show("long_beard", !woman && (style == 2 || style == 5));
			show("short_beard", !woman && (style == 1 || style == 2 || style == 4 || style == 5));
			show("moustache", !woman && (style == 3 || style == 2));
		}

		private void show(String part, boolean visible) {
			head.getChild(part).visible = visible;
		}
	}
}
