package net.livingseasons.client.storage;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.storage.CofferItem;
import net.livingseasons.storage.Flow;
import net.livingseasons.storage.LedgerMenu;
import net.livingseasons.storage.PipeEntity;
import net.livingseasons.storage.StoragePayloads;
import net.livingseasons.storage.Vaults;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Everything about the far away storage that players see. */
public final class StorageClient {
	/** The gem on a coffer. */
	private record Gem() implements ItemTintSource {
		private static final MapCodec<Gem> CODEC = MapCodec.unit(new Gem());

		@Override
		public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
			return 0xFF000000 | CofferItem.light(stack);
		}

		@Override
		public MapCodec<Gem> type() {
			return CODEC;
		}
	}

	private StorageClient() {
	}

	@SuppressWarnings("unchecked")
	public static void init() {
		var renderers = (WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER;
		BlockEntityRenderers.register(renderers, Vaults.PIPE, PipeRenderer::new);
		BlockEntityRenderers.register(renderers, Vaults.VAULT_ENTITY, VaultRenderer::new);
		BlockEntityRenderers.register(renderers, Vaults.CASK_ENTITY, context -> new CaskRenderer());
		var screens = (WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN;
		MenuScreens.register(screens, Vaults.PIPE_MENU, PipeScreen::new);
		MenuScreens.register(screens, Vaults.VAULT_MENU, VaultScreen::new);
		MenuScreens.register(screens, Vaults.LEDGER_MENU, LedgerScreen::new);
		Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, LivingSeasons.id("coffer"), Gem.CODEC);

		ClientPlayNetworking.registerGlobalReceiver(Flow.Steps.TYPE, (payload, context) -> {
			ClientLevel level = context.client().level;
			if (level != null) {
				for (Flow.Step step : payload.steps()) {
					if (level.getBlockEntity(step.pipe()) instanceof PipeEntity pipe) {
						Flow.show(pipe, step.parcel());
					}
				}
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(StoragePayloads.Lines.TYPE, (payload, context) -> {
			LedgerMenu menu = menu(payload.menu());
			if (menu != null) {
				menu.show(payload);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(StoragePayloads.State.TYPE, (payload, context) -> {
			LedgerMenu menu = menu(payload.menu());
			if (menu != null) {
				menu.state = payload;
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(StoragePayloads.Planned.TYPE, (payload, context) -> {
			LedgerMenu menu = menu(payload.menu());
			if (menu != null) {
				menu.planned = payload;
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(StoragePayloads.Gates.TYPE, (payload, context) -> {
			if (ClientCompat.screen(context.client()) instanceof GateScreen screen) {
				screen.update(payload);
			} else {
				ClientCompat.setScreen(context.client(), new GateScreen(payload));
			}
		});
	}

	private static @Nullable LedgerMenu menu(int id) {
		return Minecraft.getInstance().player != null && Minecraft.getInstance().player.containerMenu instanceof LedgerMenu menu && menu.containerId == id ? menu : null;
	}
}
