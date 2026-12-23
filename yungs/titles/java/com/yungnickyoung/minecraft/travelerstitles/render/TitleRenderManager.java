package com.yungnickyoung.minecraft.travelerstitles.render;

import com.yungnickyoung.minecraft.travelerstitles.TravelersTitlesCommon;
import com.yungnickyoung.minecraft.travelerstitles.module.ConfigModule;
import com.yungnickyoung.minecraft.travelerstitles.module.SoundModule;
import com.yungnickyoung.minecraft.travelerstitles.module.TagModule;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import org.jspecify.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

public class TitleRenderManager implements HudElement {
    private static final ConfigModule CONFIG = TravelersTitlesCommon.CONFIG;

    public final TitleRenderer<ResourceKey<Biome>> biomeTitleRenderer = new TitleRenderer<>(
            CONFIG.biomes.recentBiomeCacheSize,
            CONFIG.biomes.textFadeInTime,
            CONFIG.biomes.textDisplayTime,
            CONFIG.biomes.textFadeOutTime,
            CONFIG.biomes.textSize);
    public final TitleRenderer<ResourceKey<Level>> dimensionTitleRenderer = new TitleRenderer<>(
            1,
            CONFIG.dimensions.textFadeInTime,
            CONFIG.dimensions.textDisplayTime,
            CONFIG.dimensions.textFadeOutTime,
            CONFIG.dimensions.textSize);

    /** Living Seasons sets both: its own setting, and how much of the top of the screen its season dial takes. */
    private BooleanSupplier enabled = () -> true;
    private IntSupplier taken = () -> 0;

    private @Nullable ResourceKey<Level> lastDimension;
    private float partialTicks;

    public void setUp(BooleanSupplier enabled, IntSupplier taken) {
        this.enabled = enabled;
        this.taken = taken;
    }

    /** Forgets where the player has been, for the next world. */
    public void reset() {
        biomeTitleRenderer.reset();
        dimensionTitleRenderer.reset();
        lastDimension = null;
    }

    public void clientTick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.isPaused()) return;
        if (!enabled.getAsBoolean()) {
            reset();
            return;
        }

        dimensionTitleRenderer.tick();
        biomeTitleRenderer.tick();

        Level level = player.level();
        if (!level.isLoaded(player.blockPosition())) return;
        if (level.dimension() != lastDimension) {
            // Every biome counts as new again
            biomeTitleRenderer.reset();
            lastDimension = level.dimension();
        }
        updateDimensionTitle(level, player);
        updateBiomeTitle(level, player.blockPosition(), player);
    }

    @Override
    public void update(DeltaTracker deltaTracker) {
        partialTicks = deltaTracker.getGameTimeDeltaPartialTick(false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!enabled.getAsBoolean() || minecraft.getDebugOverlay().showDebugScreen()) return;

        // Between the season dial and the middle of the screen, where the player looks at things
        int top = Math.max(taken.getAsInt() + 6, guiGraphics.guiHeight() / 5);
        if (dimensionTitleRenderer.titleTimer > 0) {
            dimensionTitleRenderer.renderText(guiGraphics, minecraft.font, partialTicks, top);
        } else {
            biomeTitleRenderer.renderText(guiGraphics, minecraft.font, partialTicks, top);
        }
    }

    private void updateDimensionTitle(Level level, LocalPlayer player) {
        ResourceKey<Level> dimension = level.dimension();
        if (dimensionTitleRenderer.matchesAnyRecentEntry(d -> d == dimension)) return;

        dimensionTitleRenderer.addRecentEntry(dimension);
        String nameKey = Util.makeDescriptionId(TravelersTitlesCommon.MOD_ID, dimension.identifier());
        if (!Language.getInstance().has(nameKey)) return;

        dimensionTitleRenderer.displayTitle(Component.translatable(nameKey), color(nameKey));
        player.playSound(SoundModule.DIMENSION.get(), 1f, 1f);
    }

    private void updateBiomeTitle(Level level, BlockPos pos, LocalPlayer player) {
        // The dimension's own title comes first
        if (dimensionTitleRenderer.titleTimer > 0 || biomeTitleRenderer.cooldownTimer > 0) return;

        Holder<Biome> biome = level.getBiome(pos);
        ResourceKey<Biome> key = biome.unwrapKey().orElse(null);
        if (key == null || biomeTitleRenderer.matchesAnyRecentEntry(b -> b == key)) return;

        // A thick forest hides the sky as well, so what counts is whether any daylight gets here
        boolean isPlayerUnderground = level.dimensionType().hasSkyLight() && level.getBrightness(LightLayer.SKY, pos) == 0;
        if (isPlayerUnderground && CONFIG.biomes.onlyUpdateAtSurface && !biome.is(TagModule.IS_UNDERGROUND)) return;

        Identifier id = key.identifier();
        if (CONFIG.biomes.biomeBlacklist.contains(id.toString())) return;

        // A name made for these titles goes first
        String nameKey = Util.makeDescriptionId(TravelersTitlesCommon.MOD_ID + ".biome", id);
        if (!Language.getInstance().has(nameKey)) nameKey = Util.makeDescriptionId("biome", id);
        if (!Language.getInstance().has(nameKey)) return;

        biomeTitleRenderer.displayTitle(Component.translatable(nameKey), color(nameKey));
        biomeTitleRenderer.cooldownTimer = CONFIG.biomes.textCooldownTime;
        biomeTitleRenderer.addRecentEntry(key);
        player.playSound(SoundModule.BIOME.get(), 1f, 1f);
    }

    /** Translations can give a place its own colour. */
    private static @Nullable String color(String nameKey) {
        String colorKey = nameKey + ".color";
        return Language.getInstance().has(colorKey) ? Language.getInstance().getOrDefault(colorKey) : null;
    }
}
