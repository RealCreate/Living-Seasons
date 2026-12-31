package net.livingseasons.client.band;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.livingseasons.band.Ally;
import net.livingseasons.band.Role;
import net.livingseasons.client.band.FighterModel.Gear;
import net.livingseasons.client.band.FighterModel.State;
import net.livingseasons.halls.HallGuard;
import net.livingseasons.warband.Clan;
import net.livingseasons.robbers.Robber;
import net.livingseasons.warband.Marauder;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;

import org.joml.Quaternionf;

import java.util.EnumSet;
import java.util.Set;

/** Companions, soldiers, marauders, robbers and the guards of the halls. */
public abstract class FighterRenderer<T extends Mob> extends HumanoidMobRenderer<T, State, FighterModel> {
	static final Identifier PLAIN = texture("band/footman_0");
	private static final Identifier MARK = texture("band/mark");
	private static final Identifier EMBER_GLOW = texture("band/ember_glow");

	private FighterRenderer(EntityRendererProvider.Context context) {
		super(context, new FighterModel(), 0.5f);
		addLayer(new HumanoidArmorLayer<>(this, ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new), context.getEquipmentRenderer()));
		addLayer(new RenderLayer<State, FighterModel>(this) {
			@Override
			public void submit(PoseStack pose, SubmitNodeCollector out, int light, State state, float yRot, float xRot) {
				if (state.glow != null && !state.isInvisible) {
					out.order(1).submitModel(getParentModel(), state, pose, RenderTypes.eyes(state.glow), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
				}
			}
		});
	}

	@SuppressWarnings("unchecked")
	static void init() {
		var registry = (WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER;
		EntityRenderers.register(registry, Ally.TYPE, Allies::new);
		EntityRenderers.register(registry, Marauder.TYPE, Marauders::new);
		EntityRenderers.register(registry, Robber.TYPE, Robbers::new);
		EntityRenderers.register(registry, HallGuard.TYPE, HallGuards::new);
	}

	static Identifier texture(String name) {
		return LivingSeasons.id("textures/entity/" + name + ".png");
	}

	/** The sheet of someone in a band, 128x64 with the face at 8,8 and what is over it at 40,8. */
	/** The face of someone, eight pixels wide, and what they wear around it. */
	public static void face(GuiGraphicsExtractor g, Role role, int look, int x, int y, int size) {
		Identifier texture = texture(role, look);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size, size);
		ClientCompat.blit(g, texture, 0, 0, 8, 8, 8, 8, 128, 64);
		ClientCompat.blit(g, texture, 0, 0, 40, 8, 8, 8, 128, 64);
		g.pose().popMatrix();
	}

	static Identifier texture(Role role, int look) {
		return texture("band/" + role.getSerializedName() + (role.companion ? "" : "_" + Math.floorMod(look, Ally.LOOKS)));
	}

	static Set<Gear> gear(Role role) {
		return switch (role) {
			case ROWAN -> EnumSet.of(Gear.CAPE, Gear.PADS);
			case TOLK -> EnumSet.of(Gear.CAPE);
			case WREN -> EnumSet.of(Gear.HAT, Gear.QUIVER);
			case MAREN, EMBER -> EnumSet.of(Gear.CAPE, Gear.ROBE);
			case BJORN -> EnumSet.of(Gear.CAPE, Gear.PADS, Gear.BEARD);
			case FOOTMAN -> EnumSet.noneOf(Gear.class);
			case ARCHER -> EnumSet.of(Gear.QUIVER);
		};
	}

	static Set<Gear> gear(Clan clan, Marauder.Rank rank) {
		Set<Gear> gear = switch (rank) {
			case BLADE -> EnumSet.noneOf(Gear.class);
			case ARCHER -> EnumSet.of(Gear.QUIVER);
			case BRUTE -> EnumSet.of(Gear.PADS);
			case CAPTAIN -> EnumSet.of(Gear.PADS, Gear.HORNS, Gear.BANNER);
			case WARLORD -> EnumSet.of(Gear.PADS, Gear.HORNS, Gear.CAPE, Gear.BEARD);
		};
		if (clan == Clan.FROST && rank == Marauder.Rank.BRUTE) {
			gear.add(Gear.BEARD);
		} else if (clan == Clan.THORN && rank == Marauder.Rank.BRUTE) {
			gear.add(Gear.HORNS);
		}
		return gear;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return state.texture;
	}

	@Override
	protected HumanoidModel.ArmPose getArmPose(T mob, HumanoidArm arm) {
		return arm == mob.getMainArm() && mob.isAggressive() && mob.getMainHandItem().is(Items.BOW) ? HumanoidModel.ArmPose.BOW_AND_ARROW : super.getArmPose(mob, arm);
	}

	/** A golden mark that turns above the head of someone who waits for a player. */
	private static final class Mark extends RenderLayer<State, FighterModel> {
		private final ModelPart sign;

		Mark(Allies parent) {
			super(parent);
			MeshDefinition mesh = new MeshDefinition();
			mesh.getRoot().addOrReplaceChild("mark", CubeListBuilder.create().texOffs(0, 0).addBox(-1.5f, -13, -1.5f, 3, 8, 3).texOffs(12, 0).addBox(-1.5f, -3.5f, -1.5f, 3, 3, 3), PartPose.ZERO);
			sign = LayerDefinition.create(mesh, 32, 16).bakeRoot();
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, State state, float yRot, float xRot) {
			if (!state.marked) {
				return;
			}
			pose.pushPose();
			pose.translate(0, -0.62f + Mth.sin(state.ageInTicks * 0.1f) * 0.05f, 0);
			pose.rotate(new Quaternionf().rotationY(state.ageInTicks * 0.06f));
			out.order(1).submitModelPart(sign, pose, RenderTypes.entityCutout(MARK), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
			pose.popPose();
		}
	}

	private static final class Allies extends FighterRenderer<Ally> {
		Allies(EntityRendererProvider.Context context) {
			super(context);
			addLayer(new Mark(this));
		}

		@Override
		public void extractRenderState(Ally ally, State state, float partial) {
			super.extractRenderState(ally, state, partial);
			state.texture = texture(ally.role(), ally.look());
			state.glow = ally.role() == Role.EMBER ? EMBER_GLOW : null;
			state.gear = gear(ally.role());
			state.marked = ally.isMarked();
		}
	}

	private static final class Marauders extends FighterRenderer<Marauder> {
		Marauders(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void extractRenderState(Marauder marauder, State state, float partial) {
			super.extractRenderState(marauder, state, partial);
			state.texture = texture("marauder/" + marauder.clan().id);
			state.glow = texture("marauder/" + marauder.clan().id + "_glow");
			state.gear = gear(marauder.clan(), marauder.rank());
		}
	}

	private static final class Robbers extends FighterRenderer<Robber> {
		Robbers(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void extractRenderState(Robber robber, State state, float partial) {
			super.extractRenderState(robber, state, partial);
			state.texture = texture("robber/" + switch (robber.rank()) {
				case CUTTHROAT -> "cutthroat_" + robber.look();
				case ARCHER -> "archer_" + robber.look();
				case CHIEF -> "chief";
			});
			state.gear = switch (robber.rank()) {
				case CUTTHROAT -> robber.look() == 1 ? EnumSet.of(Gear.PADS) : EnumSet.noneOf(Gear.class);
				case ARCHER -> EnumSet.of(Gear.QUIVER, Gear.CAPE);
				case CHIEF -> EnumSet.of(Gear.HAT, Gear.CAPE, Gear.PADS, Gear.BEARD);
			};
		}
	}

	/** Those who stayed behind in the halls of their houses. */
	private static final class HallGuards extends FighterRenderer<HallGuard> {
		HallGuards(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void extractRenderState(HallGuard guard, State state, float partial) {
			super.extractRenderState(guard, state, partial);
			state.texture = texture("hall_guard/" + guard.house().id);
			state.glow = texture("hall_guard/" + guard.house().id + "_glow");
			state.gear = switch (guard.rank()) {
				case BLADE -> EnumSet.of(Gear.PADS);
				case ARCHER -> EnumSet.of(Gear.QUIVER);
				case CHAMPION -> EnumSet.of(Gear.PADS, Gear.HORNS, Gear.CAPE);
			};
		}
	}
}
