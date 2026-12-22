package net.livingseasons.client.worldgen;

import com.mojang.datafixers.util.Pair;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.mixin.CreateWorldScreenAccessor;
import net.livingseasons.worldgen.LivingWorlds;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;

/** Connects the world settings page to the world creation screen. */
public final class WorldSettingsEditor {
	private WorldSettingsEditor() {
	}

	public static @Nullable PresetEditor forState(WorldCreationUiState state) {
		Holder<WorldPreset> preset = state.getWorldType().preset();
		boolean ours = state.getSettings().dataConfiguration().dataPacks().getEnabled().contains(LivingWorlds.PACK);
		if (!ours || preset == null || !preset.is(WorldPresets.NORMAL)) {
			return null;
		}
		return (parent, context) -> new WorldSettingsScreen(parent, WorldSettings.picked(), picked -> apply(parent, picked));
	}

	private static void apply(CreateWorldScreen parent, WorldSettings picked) {
		WorldSettings before = WorldSettings.picked();
		if (picked.equals(before)) {
			ClientCompat.setScreen(Minecraft.getInstance(), parent);
			return;
		}
		WorldSettings.pick(picked);
		WorldDataConfiguration config = parent.getUiState().getSettings().dataConfiguration();
		CreateWorldScreenAccessor screen = (CreateWorldScreenAccessor) parent;
		Pair<Path, PackRepository> packs = screen.livingseasons$packs(config);
		if (packs == null) {
			WorldSettings.pick(before);
			ClientCompat.setScreen(Minecraft.getInstance(), parent);
			return;
		}
		screen.livingseasons$reload(packs.getSecond(), config, back -> {
			WorldSettings.pick(before);
			ClientCompat.setScreen(Minecraft.getInstance(), parent);
		});
	}
}
