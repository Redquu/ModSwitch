package com.modswitch.client;

import com.modswitch.ModSwitch;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public final class ModIconCache {

    private static final Map<Path, IconTexture> CACHE = new HashMap<>();

    /*
     * Files whose icon could not be loaded. Without this, ModList
     * would reopen the JAR on every frame for every visible row.
     */
    private static final Set<Path> FAILED = new HashSet<>();

    private static int nextTextureId = 0;

    private ModIconCache() {
    }

    public static IconTexture get(ModFile mod) {
        String iconPath = mod.getIconPath();

        if (iconPath == null || iconPath.isBlank()) {
            return null;
        }

        Path key = mod.getFile()
                .toAbsolutePath()
                .normalize();

        IconTexture cached = CACHE.get(key);

        if (cached != null) {
            return cached;
        }

        if (FAILED.contains(key)) {
            return null;
        }

        IconTexture loaded = load(mod);

        if (loaded != null) {
            CACHE.put(key, loaded);
        } else {
            FAILED.add(key);
        }

        return loaded;
    }

    private static IconTexture load(ModFile mod) {
        try (
                JarFile jar = new JarFile(
                        mod.getFile().toFile()
                )
        ) {
            JarEntry entry = findIconEntry(
                    jar,
                    mod.getIconPath()
            );

            if (entry == null) {
                return null;
            }

            try (InputStream input = jar.getInputStream(entry)) {
                NativeImage image = NativeImage.read(input);

                int width = image.getWidth();
                int height = image.getHeight();

                if (width <= 0 || height <= 0) {
                    image.close();
                    return null;
                }

                /*
                 * Sequential id: String.hashCode() of the path can
                 * collide and would silently replace another icon.
                 */
                String hash = Integer.toString(nextTextureId++);

                Identifier textureId =
                        Identifier.fromNamespaceAndPath(
                                "modswitch",
                                "mod_icon/" + hash
                        );

                DynamicTexture texture =
                        new DynamicTexture(
                                () -> "ModSwitch icon: " + mod.getId(),
                                image
                        );

                Minecraft.getInstance()
                        .getTextureManager()
                        .register(
                                textureId,
                                texture
                        );

                return new IconTexture(
                        textureId,
                        width,
                        height
                );
            }

        } catch (Exception exception) {
            ModSwitch.LOGGER.warn(
                    "ModSwitch: Could not load icon for "
                            + mod.getId()
            );

            ModSwitch.LOGGER.warn("Details:", exception);

            return null;
        }
    }

    private static JarEntry findIconEntry(
            JarFile jar,
            String iconPath
    ) {
        JarEntry entry = jar.getJarEntry(iconPath);

        if (entry != null) {
            return entry;
        }

        if (iconPath.startsWith("/")) {
            return jar.getJarEntry(
                    iconPath.substring(1)
            );
        }

        return null;
    }

    public record IconTexture(
            Identifier id,
            int width,
            int height
    ) {
    }
}