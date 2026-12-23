package net.livingseasons.worldgen.ground;

import net.livingseasons.mixin.StructureTemplateAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Which blocks of a structure template are written, and which of those are air. Read once per template. */
final class TemplateColumns {
	private static final Map<StructureTemplate, TemplateColumns> READ = Collections.synchronizedMap(new WeakHashMap<>());

	final int sizeX, sizeY, sizeZ;
	private final BitSet air;
	/** Lowest and highest written block of each column; lowest is above highest where nothing is written. */
	private final short[] lowest, highest;

	private TemplateColumns(StructureTemplate template) {
		Vec3i size = template.getSize();
		sizeX = size.getX();
		sizeY = size.getY();
		sizeZ = size.getZ();
		air = new BitSet(sizeX * sizeY * sizeZ);
		lowest = new short[sizeX * sizeZ];
		highest = new short[sizeX * sizeZ];
		Arrays.fill(lowest, Short.MAX_VALUE);
		Arrays.fill(highest, (short) -1);
		List<StructureTemplate.Palette> palettes = ((StructureTemplateAccessor) template).livingseasons$palettes();
		if (palettes.isEmpty()) {
			return;
		}
		for (StructureTemplate.StructureBlockInfo block : palettes.getFirst().blocks()) {
			BlockState state = block.state();
			if (state.is(Blocks.STRUCTURE_VOID)) {
				continue;
			}
			BlockPos at = block.pos();
			int column = at.getX() * sizeZ + at.getZ();
			lowest[column] = (short) Math.min(lowest[column], at.getY());
			highest[column] = (short) Math.max(highest[column], at.getY());
			if (state.isAir()) {
				air.set(column * sizeY + at.getY());
			}
		}
	}

	static TemplateColumns of(StructureTemplate template) {
		TemplateColumns columns = READ.get(template);
		if (columns == null) {
			columns = new TemplateColumns(template);
			READ.put(template, columns);
		}
		return columns;
	}

	boolean isWritten(int x, int z) {
		return highest[x * sizeZ + z] >= 0;
	}

	int lowest(int x, int z) {
		return lowest[x * sizeZ + z];
	}

	int highest(int x, int z) {
		return highest[x * sizeZ + z];
	}

	boolean isAir(int x, int y, int z) {
		return air.get((x * sizeZ + z) * sizeY + y);
	}
}
