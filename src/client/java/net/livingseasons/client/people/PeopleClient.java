package net.livingseasons.client.people;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.villagers.CounterButton;
import net.livingseasons.people.Looks;
import net.livingseasons.people.PeoplePayloads.Choice;
import net.livingseasons.people.PeoplePayloads.Counter;
import net.livingseasons.people.PeoplePayloads.HomeAsk;
import net.livingseasons.people.PeoplePayloads.HomePage;
import net.livingseasons.people.PeoplePayloads.Page;
import net.livingseasons.people.PeoplePayloads.Say;
import net.livingseasons.people.Person;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.EntityTypes;

/** How the people of the villages look, and the pages for talking with them and for the village where you live. */
public final class PeopleClient {
	/** Goes with the picture of a villager that is about to be drawn. */
	/**
	 * @param office 1 for a mayor, 2 for their partner, see {@link net.livingseasons.people.Mayors}
	 * @param helmet what it is made of, or empty
	 * @param swing  from 0 to 1, how far a stroke of work is
	 * @param arms   0 when they are folded, 1 when a sword is in the hand, 2 for a bow, 3 for one that is drawn
	 * @param held   what is in the hand, if the arms aren't folded
	 */
	public record Shown(Person person, int office, String helmet, String armor, float swing, int arms, net.minecraft.client.renderer.item.@org.jspecify.annotations.Nullable ItemStackRenderState held) {
	}

	public static final RenderStateDataKey<Shown> SHOWN = RenderStateDataKey.create(() -> "livingseasons person");

	static final Identifier PARTS = LivingSeasons.id("textures/gui/people/parts.png");

	/** Whom the open trading window belongs to, or -1. */
	private static int counter = -1;

	private PeopleClient() {
	}

	public static void init() {
		ModelLayerRegistry.registerModelLayer(PersonModels.DRESS, PersonModels::dress);
		ModelLayerRegistry.registerModelLayer(PersonModels.TUNIC, PersonModels::tunic);
		ModelLayerRegistry.registerModelLayer(PersonModels.SMALL, PersonModels::small);
		ModelLayerRegistry.registerModelLayer(PersonModels.HAIR, PersonModels::hair);
		ModelLayerRegistry.registerModelLayer(PersonModels.GEAR, PersonModels::gear);
		ModelLayerRegistry.registerModelLayer(PersonModels.ARMS, PersonModels::arms);
		ModelLayerRegistry.registerModelLayer(PersonModels.SMALL_HAIR, PersonModels::smallHair);
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (type == EntityTypes.VILLAGER && renderer instanceof VillagerRenderer villagers) {
				helper.register(new Clothes(villagers, context));
			}
		});
		WorkPages.init();
		BuildPages.init();
		RescueScreen.listen();
		ClientPlayNetworking.registerGlobalReceiver(Page.TYPE, (payload, context) -> {
			Screen open = ClientCompat.screen(context.client());
			if (open instanceof PersonScreen screen) {
				screen.update(payload);
			} else if (open == null || open instanceof MerchantScreen) {
				ClientCompat.setScreen(context.client(), new PersonScreen(payload));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(HomePage.TYPE, (payload, context) -> {
			if (ClientCompat.screen(context.client()) instanceof HomeScreen screen) {
				screen.update(payload);
			} else {
				ClientCompat.setScreen(context.client(), new HomeScreen(payload));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Counter.TYPE, (payload, context) -> {
			counter = payload.villager();
			if (ClientCompat.screen(context.client()) instanceof MerchantScreen screen) {
				addTag(screen);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> counter = -1);
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof MerchantScreen) {
				ScreenEvents.remove(screen).register(s -> counter = -1);
				addTag(screen);
			}
		});
	}

	/** Jobs of other mods are shown by their id. */
	/** What a villager does for a living, or that it is a child. */
	public static Component job(Villager villager) {
		return job(villager.isBaby() ? "child" : villager.getVillagerData().profession().unwrapKey().map(k -> k.identifier().getPath()).orElse("none"));
	}

	static Component job(String job) {
		return Component.translatableWithFallback("livingseasons.job." + job, job.replace('_', ' '));
	}

	private static final java.util.List<String> METALS = java.util.List.of("leather", "copper", "chainmail", "iron", "golden", "diamond", "netherite");

	/** What a piece of armor looks like on people. Everything that we don't know looks like the hardest. */
	public static String metal(net.minecraft.world.item.ItemStack stack) {
		if (stack.isEmpty()) {
			return "";
		}
		String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return METALS.stream().filter(path::startsWith).findFirst().orElse("netherite");
	}

	static Identifier texture(String name) {
		return LivingSeasons.id("textures/entity/people/" + name + ".png");
	}

	private static String kind(Person person, boolean baby) {
		return baby ? person.woman() ? "g" : "b" : person.woman() ? "w" : "m";
	}

	/** The body, without clothes and hair. */
	public static Identifier skin(Person person, boolean baby) {
		return skin(person.woman(), person.look(), baby);
	}

	private static Identifier skin(boolean woman, int look, boolean baby) {
		return texture("skin_" + (baby ? woman ? "g" : "b" : woman ? "w" : "m") + "_" + Looks.skin(look) + "_" + (Looks.face(look) & 3));
	}

	/** The face of someone, eight pixels wide, with their hair. */
	static void face(GuiGraphicsExtractor g, boolean woman, boolean baby, int look, int x, int y) {
		Identifier skin = skin(woman, look, baby), hair = texture("hair_" + Looks.hair(look, baby));
		int d = baby ? 7 : 8;
		ClientCompat.blit(g, skin, x, y, d, d + (baby ? 0 : 1), 8, 8, 64, 64);
		ClientCompat.blit(g, skin, x + 3, y + 5, baby ? 24 : 26, baby ? 1 : 3, 2, baby ? 2 : 3, 64, 64);
		int style = Looks.style(look);
		if (!baby && !woman && (style == 1 || style == 2 || style == 4 || style == 5)) {
			ClientCompat.blit(g, hair, x, y + 6, 22, 37, 8, 2, 64, 64);
		}
		if (baby) {
			ClientCompat.blit(g, hair, x, y, (woman ? 0 : 30) + d, 44 + d, 8, 8, 64, 64);
		} else if (woman || Looks.style(look) != 5) {
			ClientCompat.blit(g, hair, x, y, (woman ? 0 : 32) + d, d, 8, 8, 64, 64);
		}
	}

	// --- Clothes ---

	private static final class Clothes extends RenderLayer<VillagerRenderState, VillagerModel> {
		private final VillagerModel dress, tunic, small;
		private final PersonModels.Hair hair, smallHair;
		private final PersonModels.Gear gear;
		private final PersonModels.Arms arms;

		Clothes(RenderLayerParent<VillagerRenderState, VillagerModel> parent, EntityRendererProvider.Context context) {
			super(parent);
			dress = new VillagerModel(context.bakeLayer(PersonModels.DRESS));
			tunic = new VillagerModel(context.bakeLayer(PersonModels.TUNIC));
			small = new VillagerModel(context.bakeLayer(PersonModels.SMALL));
			hair = new PersonModels.Hair(context.bakeLayer(PersonModels.HAIR), false);
			gear = new PersonModels.Gear(context.bakeLayer(PersonModels.GEAR));
			arms = new PersonModels.Arms(context.bakeLayer(PersonModels.ARMS));
			smallHair = new PersonModels.Hair(context.bakeLayer(PersonModels.SMALL_HAIR), true);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, VillagerRenderState state, float yRot, float xRot) {
			Shown shown = state.getData(SHOWN);
			if (shown == null || state.isInvisible) {
				return;
			}
			Person person = shown.person();
			VillagerModel clothes = state.isBaby ? small : person.woman() ? dress : tunic;
			int overlay = LivingEntityRenderer.getOverlayCoords(state, 0);
			out.order(1).submitModel(clothes, state, pose, RenderTypes.entityCutout(texture("cloth_" + kind(person, state.isBaby) + "_" + Looks.cloth(person.look()))), light, overlay, state.outlineColor);
			out.order(1).submitModel(state.isBaby ? smallHair : hair, state, pose, RenderTypes.entityCutout(texture("hair_" + Looks.hair(person.look(), state.isBaby))), light, overlay, state.outlineColor);
			if (state.isBaby) {
				return;
			}
			if (shown.arms > 0) {
				out.order(1).submitModel(arms, state, pose, RenderTypes.entityCutout(skin(person, false)), light, overlay, state.outlineColor);
				out.order(2).submitModel(arms, state, pose, RenderTypes.entityCutout(texture("cloth_" + kind(person, false) + "_" + Looks.cloth(person.look()))), light, overlay, state.outlineColor);
				if (shown.held != null && !shown.held.isEmpty()) {
					pose.pushPose();
					arms.setupAnim(state);
					arms.toHand(pose);
					pose.rotateDegrees(com.mojang.math.Axis.XP, -90);
					pose.rotateDegrees(com.mojang.math.Axis.YP, 180);
					pose.translate(1 / 16f, 2 / 16f, -10 / 16f);
					shown.held.submit(pose, out, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, state.outlineColor);
					pose.popPose();
				}
			}
			// One piece of the same model for each thing they wear, as each has its own sheet.
			String[] worn = {shown.office == 0 ? null : shown.office == 1 ? "office_mayor" : "office_partner", shown.helmet.isEmpty() || shown.office == 1 ? null : "armor_" + shown.helmet,
				shown.armor.isEmpty() ? null : "armor_" + shown.armor};
			for (int i = 0; i < worn.length; i++) {
				if (worn[i] != null) {
					out.order(2).submitModel(gear.showing(i), state, pose, RenderTypes.entityCutout(texture(worn[i])), light, overlay, state.outlineColor);
				}
			}
		}
	}

	// --- Talking to the server ---

	public static void say(int villager, Choice choice) {
		if (ClientPlayNetworking.canSend(Say.TYPE)) {
			ClientPlayNetworking.send(new Say(villager, choice));
		}
	}

	public static void ask(HomeAsk.Wish wish) {
		if (ClientPlayNetworking.canSend(HomeAsk.TYPE)) {
			ClientPlayNetworking.send(new HomeAsk(wish));
		}
	}

	private static void addTag(Screen screen) {
		if (counter >= 0 && Screens.getWidgets(screen).stream().noneMatch(w -> w instanceof Tag)) {
			Screens.getWidgets(screen).add(new Tag(counter));
			CounterButton.placeAll(screen);
		}
	}

	/** The speech bubble of the trading window. */
	private static final class Tag extends CounterButton {
		private final int villager;

		Tag(int villager) {
			super(0, Component.translatable("livingseasons.talk"), 0xFF2C4E8E, 24, 16, -2, 42);
			this.villager = villager;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			say(villager, Choice.OPEN);
		}

		@Override
		protected void picture(GuiGraphicsExtractor g, boolean lit) {
			ClientCompat.blit(g, PARTS, 0, 0, 0, lit ? 16 : 0, 24, 16, 64, 64);
		}
	}
}
