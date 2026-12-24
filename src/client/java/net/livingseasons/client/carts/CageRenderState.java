package net.livingseasons.client.carts;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Everything about a cage that its drawing depends on. */
public class CageRenderState extends EntityRenderState {
	TextureAtlasSprite wood;
	TextureAtlasSprite iron;
	TextureAtlasSprite hay;
	TextureAtlasSprite rope;
	float width;
	float height;
	float depth;
	float yaw;
	float pitch;
	/** Where the ropes are tied to whoever carries it, from the middle of its floor and turned with it. Null when it does not hang. */
	@Nullable Vec3 knot;
	float hurtTime;
	int hurtDir;
	float damage;
	boolean far;
}
