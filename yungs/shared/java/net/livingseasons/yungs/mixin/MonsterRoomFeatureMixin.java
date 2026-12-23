package net.livingseasons.yungs.mixin;

import com.yungnickyoung.minecraft.betterdungeons.BetterDungeonsCommon;
import net.livingseasons.yungs.Yungs;
import net.minecraft.world.level.levelgen.feature.MonsterRoomFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Better Dungeons takes the place of vanilla's monster rooms. The original mod takes them out of the biomes, but that
 * would also happen in worlds without its dungeons, and would shift the random numbers of the features after them.
 */
@Mixin(MonsterRoomFeature.class)
public class MonsterRoomFeatureMixin {
	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void livingseasons$replaced(CallbackInfoReturnable<Boolean> cir) {
		if (Yungs.has(Yungs.DUNGEONS) && BetterDungeonsCommon.CONFIG.general.removeVanillaDungeons) {
			cir.setReturnValue(false);
		}
	}
}
