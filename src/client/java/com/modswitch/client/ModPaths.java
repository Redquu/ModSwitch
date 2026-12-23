package com.modswitch.client;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

public final class ModPaths {

    private static final String MODS_FOLDER_PROPERTY =
            "fabric.modsFolder";

    private ModPaths() {
    }

    /**
     * Returns the directory from which ModSwitch manages mod JARs.
     *
     * Fabric Loader allows the normal mods directory to be changed
     * using the fabric.modsFolder system property.
     *
     * Relative configured paths are resolved against the game
     * directory, matching the usual Fabric installation layout.
     */
    public static Path getModsDirectory() {

        String configured =
                System.getProperty(
                        MODS_FOLDER_PROPERTY
                );

        Path gameDirectory =
                FabricLoader.getInstance()
                        .getGameDir();

        Path modsDirectory;

        if (configured == null
                || configured.isBlank()) {

            modsDirectory =
                    gameDirectory.resolve(
                            "mods"
                    );

        } else {

            Path configuredPath =
                    Path.of(
                            configured
                    );

            if (configuredPath.isAbsolute()) {

                modsDirectory =
                        configuredPath;

            } else {

                modsDirectory =
                        gameDirectory.resolve(
                                configuredPath
                        );
            }
        }

        return modsDirectory
                .toAbsolutePath()
                .normalize();
    }
}