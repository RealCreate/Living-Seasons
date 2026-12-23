package com.yungnickyoung.minecraft.travelerstitles;

import com.yungnickyoung.minecraft.travelerstitles.render.TitleRenderManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

/** Only loaded on clients. */
public class TravelersTitlesClient implements ClientModInitializer {
    public static final TitleRenderManager TITLES = new TitleRenderManager();

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(TITLES::clientTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TITLES.reset());
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, TravelersTitlesCommon.id("titles"), TITLES);
    }
}
