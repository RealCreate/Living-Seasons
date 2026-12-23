package net.livingseasons.client.compat;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** A texture whose pixels are worked out while the game runs. */
public final class PaintedTexture implements AutoCloseable {
	public final Identifier id;
	private final int width;
	private final int height;
	private final TextureResources texture;

	public PaintedTexture(Identifier id, int width, int height) {
		this.id = id;
		this.width = width;
		this.height = height;
		GpuTexture gpu = RenderSystem.getDevice().createTexture(id::toString, 5, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
		texture = new TextureResources(gpu, RenderSystem.getDevice().createTextureView(gpu), RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST));
		Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
	}

	/** @param pixels ARGB, row by row */
	public void paint(int[] pixels) {
		try (NativeImage image = new NativeImage(width, height, false)) {
			for (int i = 0; i < pixels.length; i++) {
				image.setPixel(i % width, i / width, pixels[i]);
			}
			image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture.texture());
		}
	}

	@Override
	public void close() {
		Minecraft.getInstance().getTextureManager().release(id);
		texture.close();
	}
}
