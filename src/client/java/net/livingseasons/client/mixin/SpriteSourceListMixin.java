package net.livingseasons.client.mixin;

import com.mojang.serialization.MapCodec;
import net.livingseasons.client.SeasonalLeaves;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Adds the seasonal copies of the leaf textures to the block atlas. */
@Mixin(SpriteSourceList.class)
public abstract class SpriteSourceListMixin {
	@Shadow
	@Final
	private List<SpriteSource> sources;

	@Inject(method = "load", at = @At("RETURN"))
	private static void livingseasons$seasonalLeaves(ResourceManager resources, Identifier atlas, CallbackInfoReturnable<SpriteSourceList> cir) {
		if (!atlas.equals(Identifier.withDefaultNamespace("blocks"))) {
			return;
		}
		((SpriteSourceListMixin) (Object) cir.getReturnValue()).sources.add(new SpriteSource() {
			@Override
			public void run(ResourceManager manager, Output output) {
				SeasonalLeaves.addSprites(manager, output);
			}

			@Override
			public MapCodec<? extends SpriteSource> codec() {
				throw new UnsupportedOperationException("never saved");
			}
		});
	}
}
