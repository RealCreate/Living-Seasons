package net.livingseasons.client.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.sprite.Material;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.function.Supplier;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface LayerRenderStateAccessor {
	@Accessor("quads")
	ItemQuads livingseasons$quads();

	@Accessor("usesBlockLight")
	boolean livingseasons$usesBlockLight();

	@Accessor("particleMaterial")
	Material.@Nullable Baked livingseasons$particleMaterial();

	@Accessor("itemTransform")
	ItemTransform livingseasons$itemTransform();

	@Accessor("localTransform")
	Matrix4f livingseasons$localTransform();

	@Accessor("extents")
	Supplier<Vector3fc[]> livingseasons$extents();
}
