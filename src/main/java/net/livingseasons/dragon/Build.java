package net.livingseasons.dragon;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * How a dragon is built, as far as its movement has to know. Lengths are in pixels of its model, 16 to a block, unless it says blocks.
 * The numbers of the species come from tools/dragon/build_species.py, which writes them beside the shape.
 *
 * @param scale how large a grown one is, beside the hatched dragon
 * @param middle how high the middle of its body is, in blocks. It turns around it in the air
 * @param legs 4, 2 for one that walks on its hind legs, or 0
 * @param front how far ahead of its middle the front feet stand
 * @param hind how far behind it the hind feet stand
 * @param aside how far to the side they stand
 * @param ankle how high the ankles are over the soles
 * @param belly how high the lowest part of its trunk is
 * @param crouch how far its body hangs down on its feet
 * @param stride how long its steps are: 1 for the hatched dragon
 * @param stance how far its body rises in front when it stands, in radians
 * @param neckFrom how far ahead of the middle its neck begins
 * @param neckLength how long its neck is
 * @param tailFrom how far behind the middle its tail begins
 * @param tailBones how many bones its tail has
 * @param tailBone how long one of them is
 * @param mouthAhead where its mouth is when it stands, in blocks ahead of its middle
 * @param mouthUp and over the ground
 * @param mouthFar how far ahead its mouth is in the air, in blocks
 * @param seatUp how high over its middle a rider sits, in blocks
 * @param seatBack how far ahead of its middle a rider sits, in blocks
 * @param wide how wide its trunk is: 1 for the hatched dragon
 */
public record Build(float scale, float middle, int legs, float front, float hind, float aside, float ankle, float belly, float crouch, float stride, float stance, float neckFrom, float neckLength, float tailFrom, int tailBones, float tailBone,
	float mouthAhead, float mouthUp, float mouthFar, float seatUp, float seatBack, float wide) {
	/** The one from the dragon egg, and the elder dragon. */
	public static final Build HATCHED = new Build(1, 1.7f, 4, 14.5f, 9, 7.75f, 2, 11.5f, 4, 1, 0, 18, 36, 14, 8, 9, 3.2f, 2.65f, 3.7f, 0.4f, 0.05f, 1);

	/** How low it goes to lie on its belly, and to sit on its haunches. */
	public float lies() {
		return belly + 0.5f;
	}

	public float sits() {
		return lies() * 2 / 3;
	}

	/** How far ahead a foot stands. Legs 0 and 1 are the hind ones, left and right, and 2 and 3 the front ones. */
	float ahead(int leg) {
		return leg < 2 ? -hind : front;
	}

	/** Reads what the tool has written. Both sides of the game have this file, because it is no part of a resource pack. */
	public static Build read(String species) {
		try (InputStream in = Build.class.getResourceAsStream("/assets/livingseasons/dragon/" + species + ".json")) {
			JsonObject b = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("build");
			return new Build(f(b, "scale"), f(b, "middle"), (int) f(b, "legs"), f(b, "front"), f(b, "hind"), f(b, "aside"), f(b, "ankle"), f(b, "belly"), f(b, "crouch"), f(b, "stride"), f(b, "stance"), f(b, "neck_from"), f(b, "neck_length"),
				f(b, "tail_from"), (int) f(b, "tail_bones"), f(b, "tail_bone"), f(b, "mouth_ahead"), f(b, "mouth_up"), f(b, "mouth_far"), f(b, "seat_up"), f(b, "seat_back"), f(b, "wide"));
		} catch (IOException e) {
			throw new IllegalStateException("The shape of the dragon " + species + " is missing from the mod's file", e);
		}
	}

	private static float f(JsonObject from, String name) {
		return from.get(name).getAsFloat();
	}
}
