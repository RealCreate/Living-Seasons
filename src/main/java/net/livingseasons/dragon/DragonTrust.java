package net.livingseasons.dragon;

import net.livingseasons.wishes.Bond;
import net.livingseasons.wishes.VillageDragons;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;

/** For everything that a player can only do with a dragon that lets them, such as putting it on a cart. */
public final class DragonTrust {
	private DragonTrust() {
	}

	/** Whether this dragon is theirs, or was won over by them and is on its way to its village. */
	public static boolean trusts(Entity dragon, Player player) {
		if (!(dragon instanceof TamableAnimal pet)) {
			return false;
		}
		Bond bond = VillageDragons.bond(dragon);
		return bond == null ? pet.isTame() && pet.isOwnedBy(player) : bond.stage() == Bond.Stage.LED && bond.friend().equals(player.getUUID());
	}
}
