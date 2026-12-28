package net.livingseasons.client.carts;

import net.livingseasons.carts.CartLook;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import java.util.List;

/** Everything about a cart that its drawing depends on. */
public class CartRenderState extends EntityRenderState {
	/** Who has the reins: nobody, someone with a hand for each, or a trader with folded arms. */
	enum Hands {
		NONE, HELD, FOLDED
	}

	CartLook look = CartLook.DEFAULT;
	TextureAtlasSprite wood;
	TextureAtlasSprite metal;
	TextureAtlasSprite cloth;
	TextureAtlasSprite stripes;
	TextureAtlasSprite leather;
	TextureAtlasSprite fur;
	TextureAtlasSprite lamp;
	TextureAtlasSprite barrelSide;
	TextureAtlasSprite barrelTop;
	TextureAtlasSprite sack;
	TextureAtlasSprite hay;
	TextureAtlasSprite hayTop;
	float yaw;
	float pitch;
	float lift;
	float steer;
	double rolled;
	int load;
	/** The harnessed animals, the left one first. */
	List<Harnessed> team = List.of();
	/** Animals or cages stand where the barrels would be. */
	boolean carrying;
	/** Rows of people who sit between the load. */
	int bedRows;
	Hands hands = Hands.NONE;
	/** Where the driver sits, to the left of the middle. */
	float driver;
	/** How much the reins swing from being cracked, 0 to 1. */
	float crack;
	float hurtTime;
	int hurtDir;
	float damage;
	/** From far away the small parts are left out. */
	boolean far;
}
