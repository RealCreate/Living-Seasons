package net.livingseasons.client.ships;

import net.livingseasons.ships.ShipLook;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Everything about a ship that its drawing depends on. */
public class ShipRenderState extends EntityRenderState {
	ShipLook look = ShipLook.DEFAULT;
	TextureAtlasSprite wood;
	TextureAtlasSprite metal;
	TextureAtlasSprite iron;
	TextureAtlasSprite sail;
	TextureAtlasSprite stripes;
	TextureAtlasSprite rope;
	TextureAtlasSprite lamp;
	TextureAtlasSprite barrelSide;
	TextureAtlasSprite barrelTop;
	TextureAtlasSprite hay;
	TextureAtlasSprite hayTop;
	float yaw;
	float pitch;
	float roll;
	float lift;
	/** Blocks gone so far. */
	double gone;
	/** Someone rows it. */
	boolean rowed;
	/** 1 with the sails set, 0 with them rolled up. */
	float sails;
	/** 1 with the masts laid down. */
	float down;
	int load;
	/** Animals or cages stand where the barrels would be. */
	boolean carrying;
	float hurtTime;
	int hurtDir;
	float damage;
	/** From far away the small parts are left out. */
	boolean far;
}
