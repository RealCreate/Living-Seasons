#!/usr/bin/env python3
"""Copies one of YUNG's mods into this folder and does the mechanical part of moving it from 26.1.2 to 26.4.

    python3 yungs/tools/port.py <checkout of YUNGs-Mods> <mod folder> <our folder>
    python3 yungs/tools/port.py ~/YUNGs-Mods YUNGs-Better-Mineshafts mineshafts

What is left after this has to be done by hand: compile, fix, run data.py, and see the README for the rest.
"""
import re
import shutil
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent.parent


COLOURS = 'WHITE|ORANGE|MAGENTA|LIGHT_BLUE|YELLOW|LIME|PINK|GRAY|LIGHT_GRAY|CYAN|PURPLE|BLUE|BROWN|GREEN|RED|BLACK'
# Coloured blocks are kept together, 16 at a time: Blocks.WHITE_WOOL is Blocks.WOOL.white().
COLOURED = {'WOOL': 'WOOL', 'CARPET': 'CARPET', 'BED': 'BED', 'BANNER': 'BANNER', 'WALL_BANNER': 'WALL_BANNER',
            'STAINED_GLASS': 'STAINED_GLASS', 'STAINED_GLASS_PANE': 'STAINED_GLASS_PANE', 'TERRACOTTA': 'DYED_TERRACOTTA',
            'GLAZED_TERRACOTTA': 'GLAZED_TERRACOTTA', 'CONCRETE': 'CONCRETE', 'CONCRETE_POWDER': 'CONCRETE_POWDER',
            'CANDLE': 'DYED_CANDLE', 'CANDLE_CAKE': 'DYED_CANDLE_CAKE', 'SHULKER_BOX': 'DYED_SHULKER_BOX'}


def colour(match):
    name = re.sub(r'_(.)', lambda m: m.group(1).upper(), match.group(1).lower())
    return f'Blocks.{COLOURED[match.group(2)]}.{name}()'


def names(text):
    """Things that only have another name or place now."""
    text = re.sub(r'\bBlocks\.(' + COLOURS + ')_(' + '|'.join(sorted(COLOURED, key=len, reverse=True)) + r')\b', colour, text)
    text = re.sub(r'\bMth\.clamp\(', 'Math.clamp(', text)
    text = re.sub(r'new BlockPos\((\w+|blockInfoGlobal\.pos\(\)(?:\.relative\([\w.]+\(\)\))?)\)', r'\1.immutable()', text)
    # Processors are told where a block was in the template, not which one it was.
    text = re.sub(r'(StructureProcessor\b(?:.|\n)*?processBlock\((?:[^)]*?)BlockPos \w+,\s*BlockPos \w+,\s*)StructureTemplate\.StructureBlockInfo blockInfoLocal,',
                  r'\1BlockPos templatePos,', text)
    text = text.replace('markPosForPostprocessing', 'markPosForPostProcessing')
    if re.search(r'BlockTags\.(COAL|DIAMOND|EMERALD|LAPIS|REDSTONE)_ORES', text):
        text = re.sub(r'BlockTags\.((?:COAL|DIAMOND|EMERALD|LAPIS|REDSTONE)_ORES)\b', r'BlockItemTags.\1.block()', text)
        text = text.replace('import net.minecraft.tags.BlockTags;', 'import net.minecraft.tags.BlockItemTags;\nimport net.minecraft.tags.BlockTags;')
    text = re.sub(r'\bStructurePieceAccessor\b', 'StructurePiecesBuilder', text)
    text = text.replace('levelgen.structure.StructurePiecesBuilder;', 'levelgen.structure.pieces.StructurePiecesBuilder;')
    text = text.replace('net.minecraft.advancements.CriterionTrigger;', 'net.minecraft.advancements.triggers.CriterionTrigger;')
    text = re.sub(r'([sS]tructureManager|[tT]emplateManager)(\.|::)getOrCreate\b', r'\1\2getOrEmpty', text)
    if text.count('import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;\n') > 1:
        text = text.replace('import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;\n', '', 1)
    if len(re.findall(r'\bMth\b', text)) == 1:
        text = re.sub(r'import net\.minecraft\.util\.Mth;\n', '', text)
    return text


def java(text):
    text = names(text)
    # Processors: an interface that hands out its codec, without a type object in between.
    text = re.sub(r'(class \w+(?:<[^{]*>)?) extends StructureProcessor implements ', r'\1 implements StructureProcessor, ', text)
    text = re.sub(r'(class \w+(?:<[^{]*>)?) extends StructureProcessor\b', r'\1 implements StructureProcessor', text)
    text = re.sub(r'(?:@Override\s+)?(?:protected|public) (?:@NotNull )?StructureProcessorType<\?> getType\(\) \{\s*return [\w.]+;\s*\}',
                  '@Override\n    public MapCodec<? extends StructureProcessor> codec() {\n        return CODEC;\n    }', text)
    text = re.sub(r'StructureProcessorType<\w+> (\w+)\s*=\s*\(\) -> ([\w.]+);', r'StructureProcessorCodec \1 = new StructureProcessorCodec(\2);', text)
    if 'StructureProcessorCodec' in text:
        text = text.replace('import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;',
                            'import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;')
    # Annotations from a library that is not there any more.
    text = re.sub(r'import javax\.annotation\.(ParametersAreNonnullByDefault|MethodsReturnNonnullByDefault);\n', '', text)
    text = re.sub(r'@(ParametersAreNonnullByDefault|MethodsReturnNonnullByDefault)\n', '', text)
    text = text.replace('import javax.annotation.Nullable;', 'import org.jspecify.annotations.Nullable;')
    # Renames.
    if re.search(r'\bWorldGenerationContext\b', text):
        text = text.replace('import net.minecraft.world.level.levelgen.WorldGenerationContext;', 'import net.minecraft.world.level.levelgen.VerticalAnchor;')
        text = re.sub(r'new WorldGenerationContext\(', 'VerticalAnchor.Context.from(', text)
    text = text.replace('ResourceOrTagKeyArgument', 'ResourceOrTagArgument')
    text = re.sub(r'\bEntityType\.([A-Z][A-Z_]+)\b', r'EntityTypes.\1', text)
    if 'EntityTypes.' in text and 'import net.minecraft.world.entity.EntityTypes;' not in text:
        text = re.sub(r'(package [^;]+;\n)', r'\1\nimport net.minecraft.world.entity.EntityTypes;', text, count=1)
    # Imports that nothing uses now.
    for name in ('StructureProcessorType', 'EntityType', 'StructureProcessorTypeModule'):
        if len(re.findall(r'\b' + name + r'\b', text)) == 1:
            text = re.sub(r'import [\w.]+\.' + name + r';\n', '', text)
    return text


def main():
    source, mod, name = Path(sys.argv[1]).expanduser() / sys.argv[2], sys.argv[2], sys.argv[3]
    to = HERE / name
    if to.exists():
        sys.exit(f'{to} is already there')
    for side in ('Common', 'Fabric'):
        shutil.copytree(source / side / 'src/main/java', to / 'java', dirs_exist_ok=True)
        shutil.copytree(source / side / 'src/main/resources', to / 'resources', dirs_exist_ok=True)
    resources = to / 'resources'
    for file in ['fabric.mod.json', 'pack.mcmeta', *[p.name for p in resources.glob('*.png')]]:
        (resources / file).unlink(missing_ok=True)
    # Other loaders' files, and tags that are kept together in shared/.
    for path in [*resources.glob('data/*/neoforge'), *resources.glob('data/*/forge'), resources / 'data/yungsapi',
                 resources / 'data/forge', resources / 'data/neoforge']:
        if path.exists():
            print('left out', path.relative_to(to))
            shutil.rmtree(path)
    # Settings screens need Cloth Config and Mod Menu. ConfigModule has the same settings with their defaults.
    for file in list((to / 'java').rglob('*.java')):
        text = file.read_text()
        if 'me.shedaniel' in text or 'com.terraformersmc' in text or re.search(r'implements ModInitializer', text):
            print('left out', file.relative_to(to))
            file.unlink()
        else:
            file.write_text(java(text))


if __name__ == '__main__':
    main()
