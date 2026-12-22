package net.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.client.worldgen.WorldSettingsEditor;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Turns on the Customize button for the Default world type while our terrain is on. */
@Mixin(WorldCreationUiState.class)
public class WorldCreationUiStateMixin {
	@ModifyReturnValue(method = "getPresetEditor", at = @At("RETURN"))
	private @Nullable PresetEditor livingseasons$customize(@Nullable PresetEditor vanilla) {
		return vanilla != null ? vanilla : WorldSettingsEditor.forState((WorldCreationUiState) (Object) this);
	}
}
