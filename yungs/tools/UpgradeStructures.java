import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;

/**
 * Upgrades every structure file in a folder to this game version, in place.
 *
 * The game does the same each time it first loads an old structure, on the server thread.
 * With hundreds of them that is a long wait when a world is made.
 */
public class UpgradeStructures {
	public static void main(String[] args) throws Exception {
		SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
		var fixer = DataFixers.getDataFixer();
		try (Stream<Path> files = Files.walk(Path.of(args[0]))) {
			files.filter(f -> f.toString().endsWith(".nbt")).toList().parallelStream().forEach(file -> {
				try {
					CompoundTag old = NbtIo.readCompressed(new ByteArrayInputStream(Files.readAllBytes(file)), NbtAccounter.unlimitedHeap());
					CompoundTag tag = DataFixTypes.STRUCTURE.updateToCurrentVersion(fixer, old, NbtUtils.getDataVersion(old, 500));
					NbtUtils.addCurrentDataVersion(tag);
					var out = new ByteArrayOutputStream();
					NbtIo.writeCompressed(tag, out);
					Files.write(file, out.toByteArray());
				} catch (Exception e) {
					throw new RuntimeException(file.toString(), e);
				}
			});
		}
	}
}
