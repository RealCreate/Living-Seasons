package net.livingseasons.client.backpack;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.livingseasons.backpack.Backpacks;
import net.livingseasons.backpack.PackLook;
import net.livingseasons.backpack.PackPayloads;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.skills.SkillsClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import org.jspecify.annotations.Nullable;

/** Backpacks on the client: how they look on a back, the key that opens one, and the button beside the inventory. */
public final class PackClient {
	private static KeyMapping key;

	private PackClient() {
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void init() {
		ModelLayerRegistry.registerModelLayer(PackLayer.LAYER, PackLayer::create);
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (type == EntityTypes.PLAYER && ((LivingEntityRenderer<?, ?, ?>) renderer).getModel() instanceof HumanoidModel<?>) {
				((LivingEntityRenderLayerRegistrationCallback.RegistrationHelper) helper).register(new PackLayer((RenderLayerParent) renderer, context));
			}
		});
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN, Backpacks.MENU, PackScreen::new);
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.backpack", InputConstants.KEY_N, SkillsClient.CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (key.consumeClick()) {
				if (client.player != null && ClientCompat.screen(client) == null) {
					open();
				}
			}
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof InventoryScreen inventory && client.player != null) {
				Screens.getWidgets(screen).add(new Opener(inventory));
			}
		});
	}

	static boolean matches(KeyEvent event) {
		return key.matches(event);
	}

	static Component keyName() {
		return key.getTranslatedKeyMessage();
	}

	private static void open() {
		if (ClientPlayNetworking.canSend(PackPayloads.Do.TYPE)) {
			ClientPlayNetworking.send(PackPayloads.Do.of(PackPayloads.Ask.OPEN));
		}
	}

	public static void extract(Entity entity, EntityRenderState state) {
		show(state, entity instanceof Player player ? Backpacks.look(player) : null);
	}

	static void show(EntityRenderState state, @Nullable PackLook look) {
		state.setData(PackLayer.LOOK, look);
	}

	/** Whether a backpack hangs where a cape would. */
	public static boolean covers(EntityRenderState state) {
		return state.getDataOrDefault(PackLayer.LOOK, null) != null;
	}

	/** The item, as it looks on the back. */
	static ItemStack icon(PackLook look) {
		ItemStack stack = new ItemStack(Backpacks.ITEMS.get(look.tier()));
		if ((look.cloth() & 0xffffff) != look.tier().cloth) {
			stack.set(DataComponents.DYED_COLOR, new DyedItemColor(look.cloth() & 0xffffff));
		}
		return stack;
	}

	/** Beside the player in the inventory: there only with a backpack on. */
	private static final class Opener extends DrawnButton {
		private final AbstractContainerScreen<?> screen;

		Opener(AbstractContainerScreen<?> screen) {
			super(0, 0, 18, 18, Component.translatable("livingseasons.backpack.open"));
			this.screen = screen;
			setTooltip(Tooltip.create(Component.translatable("livingseasons.backpack.open.key", keyName())));
			place();
		}

		private void place() {
			// The recipe book moves the inventory to the side.
			var at = (net.livingseasons.client.mixin.ContainerScreenAccessor) screen;
			setPosition(at.livingseasons$left() + 77, at.livingseasons$top() + 43);
			visible = Minecraft.getInstance().player != null && Backpacks.look(Minecraft.getInstance().player) != null;
		}

		@Override
		public boolean isMouseOver(double x, double y) {
			place();
			return super.isMouseOver(x, y);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			open();
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			place();
			PackLook look = Backpacks.look(Minecraft.getInstance().player);
			if (look == null) {
				return;
			}
			int x = getX(), y = getY();
			g.fill(x, y, x + 18, y + 18, 0xFF373737);
			g.fill(x + 1, y + 1, x + 18, y + 18, 0xFFFFFFFF);
			g.fill(x + 1, y + 1, x + 17, y + 17, isHovered() || isFocused() ? 0xFFF6D676 : 0xFF8B8B8B);
			g.item(icon(look), x + 1, y + 1);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
