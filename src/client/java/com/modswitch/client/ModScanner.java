package com.modswitch.client;

import com.modswitch.ModSwitch;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ModScanner {

    

    private static final String FABRIC_API_ID =
            "fabric-api";

    private ModScanner() {
    }

    public static List<ModFile> scan() {

        Path modsDirectory =
                ModPaths.getModsDirectory();

        if (!Files.isDirectory(
                modsDirectory
        )) {

            return List.of();
        }

        List<ModFile> result =
                new ArrayList<>();

        try (
                var files =
                        Files.list(
                                modsDirectory
                        )
        ) {

            files
                    .filter(
                            Files::isRegularFile
                    )
                    .filter(
                            ModScanner::isManagedFile
                    )
                    .sorted()
                    .forEach(
                            path -> addScannedMod(
                                    result,
                                    path
                            )
                    );

        } catch (IOException exception) {

            ModSwitch.LOGGER.warn(
                    "ModSwitch could not scan the mods directory: "
                            + modsDirectory
            );

            ModSwitch.LOGGER.warn("Details:", exception);
        }

        /*
         * Keep valid and invalid entries deterministic.
         */
        result.sort(
                Comparator.comparing(
                        ModFile::getName,
                        String.CASE_INSENSITIVE_ORDER
                )
        );

        return List.copyOf(
                result
        );
    }

    /*
     * ============================================================
     * ADD SCANNED MOD
     * ============================================================
     */

    private static void addScannedMod(
            List<ModFile> result,
            Path path
    ) {

        ModFile mod =
                ModMetadataReader.read(
                        path
                );

        /*
         * A metadata read failure now returns an INVALID ModFile,
         * rather than disappearing from the scanner.
         */
        if (mod == null) {

            mod =
                    ModFile.invalid(
                            path,
                            Lang.trs("modswitch.error.metadata_unreadable")
                    );
        }

        /*
         * ========================================================
         * INVALID
         * ========================================================
         *
         * Invalid files remain visible so the user can understand
         * why a JAR cannot be managed.
         */
        if (mod.getState() ==
                ModState.INVALID) {

            result.add(
                    mod
            );

            return;
        }

        /*
         * ========================================================
         * FABRIC API
         * ========================================================
         *
         * Fabric API is needed by many mods (including Mod Menu),
         * so it is hidden from this screen to avoid breaking an
         * install by accident.
         *
         * It remains on disk and remains discoverable through
         * FabricLoader for dependency validation.
         */
        if (FABRIC_API_ID.equalsIgnoreCase(
                mod.getId()
        )) {

            return;
        }

        /*
         * ========================================================
         * MODSWITCH
         * ========================================================
         *
         * ModSwitch itself remains visible but protected.
         */
        if (ModSwitch.MOD_ID.equalsIgnoreCase(
                mod.getId()
        )) {

            mod.setState(
                    ModState.PROTECTED
            );

            result.add(
                    mod
            );

            return;
        }

        /*
         * ========================================================
         * NORMAL MOD
         * ========================================================
         */

        boolean disabled =
                isDisabledFile(
                        path
                );

        mod.setState(
                disabled
                        ? ModState.DISABLED
                        : ModState.ENABLED
        );

        result.add(
                mod
        );
    }

    private static boolean isManagedFile(
            Path path
    ) {

        return path != null
                && path.getFileName() != null
                && (
                ModSwitchFileOperations.isEnabledJarName(
                        path.getFileName().toString()
                )
                        || ModSwitchFileOperations.isDisabledJarName(
                        path.getFileName().toString()
                )
        );
    }

    private static boolean isDisabledFile(
            Path path
    ) {

        return path != null
                && path.getFileName() != null
                && ModSwitchFileOperations.isDisabledJarName(
                path.getFileName().toString()
        );
    }
}
