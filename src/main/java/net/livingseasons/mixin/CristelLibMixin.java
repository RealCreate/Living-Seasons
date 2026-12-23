package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.CommandDispatcher;
import net.livingseasons.LivingSeasons;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Cristel Lib, which Towns and Towers needs, adds a command for pack makers. Up to 3.1.13 it does that in a way that
 * Minecraft 26.4 no longer accepts, and no world opens. Without that one command everything else of it works.
 */
@Pseudo
@Mixin(targets = "de.cristelknight.cristellib.CristelLibFabric", remap = false)
public class CristelLibMixin {
	@WrapMethod(method = "registerDumpPackCmd", require = 0)
	private static void livingseasons$skipBrokenCommand(CommandDispatcher<CommandSourceStack> dispatcher, Operation<Void> original) {
		try {
			original.call(dispatcher);
		} catch (UnsupportedOperationException e) {
			LivingSeasons.LOGGER.warn("Left out the command dump_runtime_pack of Cristel Lib, it does not work on this version of Minecraft");
		}
	}
}
