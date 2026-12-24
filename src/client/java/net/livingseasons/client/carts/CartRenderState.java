package net.livingseasons.client.carts;

import net.livingseasons.carts.CartLook;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.Mule;

import java.util.List;

/** Everything about a cart that its drawing depends on. */
public class CartRenderState extends EntityRenderState {
	/** The trunk of an animal, for its harness: half its width, its belly and back above the ground, and its chest ahead of its middle. */
	record Girth(float half, float low, float high, float front) {
		static Girth of(Mob mob) {
			if (mob instanceof Llama) {
				return new Girth(0.375f, 0.75f, 1.375f, 0);
			}
			float size = mob instanceof Horse ? 1.1f : mob instanceof Donkey ? 0.87f : mob instanceof Mule ? 0.92f : 1;
			return new Girth(0.32f * size, 0.69f * size, 1.32f * size, 0.76f * size);
		}
	}

	/** A pair of animals in front of the first one, seen from the pivot of the shafts: to the left, the ground under it above the ground under the cart, ahead, and its turn in degrees. */
	record Pair(float x, float y, float z, float turn) {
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
	List<Girth> team = List.of();
	List<Pair> pairs = List.of();
	/** Animals or cages stand where the barrels would be. */
	boolean carrying;
	/** How high the ground under the animals is, seen from the ground under the cart. */
	float ahead;
	boolean reins;
	float hurtTime;
	int hurtDir;
	float damage;
	/** From far away the small parts are left out. */
	boolean far;
}
