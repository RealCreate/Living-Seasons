package com.yungnickyoung.minecraft.yungsapi.autoregister;

import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegister;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegisterCommand;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.AutoRegisterSoundEvent;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.FeatureCodec;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructurePlacementCodec;
import com.yungnickyoung.minecraft.yungsapi.api.autoregister.StructureProcessorCodec;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.advancements.triggers.CriterionTrigger;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Registers what is annotated with {@link AutoRegister}.
 *
 * <p>Changed for Living Seasons: the original works on several mod loaders and finds classes with the Reflections
 * library. This only knows Fabric, looks through our own jar, and can register just what the ported mods use.</p>
 */
public class AutoRegistrationManager {
    /** The mod whose jar all ported code is in. */
    private static final String JAR = "livingseasons_yungs";

    /**
     * Registers all {@link AutoRegister} annotated fields in a package, then invokes its {@link AutoRegister} annotated methods.
     *
     * @param packageName Name of a package containing {@link AutoRegister} annotated fields and/or methods.
     *                    All subpackages are scanned too.
     */
    public static void initAutoRegPackage(String packageName) {
        List<Class<?>> classes = findAnnotatedClasses(packageName);
        try {
            for (Class<?> clazz : classes) {
                String modId = clazz.getAnnotation(AutoRegister.class).value();
                for (Field field : clazz.getDeclaredFields()) {
                    if (field.isAnnotationPresent(AutoRegister.class)) {
                        field.setAccessible(true);
                        register(Identifier.fromNamespaceAndPath(modId, field.getAnnotation(AutoRegister.class).value()), field.get(null));
                    }
                }
            }
            for (Class<?> clazz : classes) {
                for (Method method : clazz.getDeclaredMethods()) {
                    if (method.isAnnotationPresent(AutoRegister.class)) {
                        method.setAccessible(true);
                        method.invoke(null);
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not register what is in " + packageName, e);
        }
    }

    private static void register(Identifier id, Object object) {
        switch (object) {
            case StructureType<?> type -> Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id, type);
            case StructurePoolElementType<?> type -> Registry.register(BuiltInRegistries.STRUCTURE_POOL_ELEMENT, id, type);
            case StructurePieceType type -> Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id, type);
            case StructureProcessorCodec type -> Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, id, type.codec());
            case StructurePlacementCodec type -> Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, id, type.codec());
            case FeatureCodec type -> Registry.register(BuiltInRegistries.FEATURE_TYPE, id, type.codec());
            case CriterionTrigger<?> trigger -> Registry.register(BuiltInRegistries.TRIGGER_TYPES, id, trigger);
            case AutoRegisterSoundEvent sound -> {
                SoundEvent event = SoundEvent.createVariableRangeEvent(id);
                sound.setSupplier(() -> event);
                Registry.register(BuiltInRegistries.SOUND_EVENT, id, event);
            }
            case AutoRegisterCommand command -> CommandRegistrationCallback.EVENT.register(command::invokeHandler);
            case null, default -> throw new IllegalStateException("Don't know how to register " + id + ": " + object);
        }
    }

    private static List<Class<?>> findAnnotatedClasses(String packageName) {
        String folder = packageName.replace('.', '/');
        Path root = FabricLoader.getInstance().getModContainer(JAR)
                .flatMap(mod -> mod.findPath(folder))
                .orElseThrow(() -> new IllegalStateException("No package " + packageName));
        List<Class<?>> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            List<String> names = files.map(file -> root.relativize(file).toString().replace('\\', '/'))
                    .filter(name -> name.endsWith(".class"))
                    .map(name -> packageName + "." + name.substring(0, name.length() - 6).replace('/', '.'))
                    .sorted()
                    .toList();
            for (String name : names) {
                Class<?> clazz = Class.forName(name, false, AutoRegistrationManager.class.getClassLoader());
                if (clazz.isAnnotationPresent(AutoRegister.class)) {
                    found.add(clazz);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
        return found;
    }
}
