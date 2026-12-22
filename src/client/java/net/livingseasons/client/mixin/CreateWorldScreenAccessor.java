package net.livingseasons.client.mixin;

import com.mojang.datafixers.util.Pair;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.WorldDataConfiguration;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.nio.file.Path;
import java.util.function.Consumer;

/** Lets the world settings page load the terrain again with the new choices, as picking data packs does. */
@Mixin(CreateWorldScreen.class)
public interface CreateWorldScreenAccessor {
	@Invoker("getDataPackSelectionSettings")
	@Nullable Pair<Path, PackRepository> livingseasons$packs(WorldDataConfiguration config);

	@Invoker("applyNewPackConfig")
	void livingseasons$reload(PackRepository packs, WorldDataConfiguration config, Consumer<WorldDataConfiguration> onAbort);
}
