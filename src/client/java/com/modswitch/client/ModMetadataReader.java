package com.modswitch.client;

import com.modswitch.ModSwitch;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public final class ModMetadataReader {

    private ModMetadataReader() {
    }

    public static ModFile read(
            Path jarFile
    ) {

        if (jarFile == null) {

            return ModFile.invalid(
                    null,
                    Lang.trs("modswitch.error.metadata_path")
            );
        }

        try (
                JarFile jar =
                        new JarFile(
                                jarFile.toFile()
                        )
        ) {

            JarEntry entry =
                    jar.getJarEntry(
                            "fabric.mod.json"
                    );

            if (entry == null) {

                return ModFile.invalid(
                        jarFile,
                        Lang.trs("modswitch.error.no_fabric_json")
                );
            }

            try (
                    InputStream input =
                            jar.getInputStream(
                                    entry
                            );

                    InputStreamReader reader =
                            new InputStreamReader(
                                    input,
                                    StandardCharsets.UTF_8
                            )
            ) {

                JsonElement parsed =
                        JsonParser.parseReader(
                                reader
                        );

                if (parsed == null
                        || !parsed.isJsonObject()) {

                    return ModFile.invalid(
                            jarFile,
                            Lang.trs("modswitch.error.fabric_json_not_object")
                    );
                }

                JsonObject json =
                        parsed.getAsJsonObject();

                String id =
                        getString(
                                json,
                                "id",
                                null
                        );

                if (id == null
                        || id.isBlank()) {

                    return ModFile.invalid(
                            jarFile,
                            Lang.trs("modswitch.error.fabric_json_no_id")
                    );
                }

                String name =
                        getString(
                                json,
                                "name",
                                id
                        );

                String version =
                        getString(
                                json,
                                "version",
                                "unknown"
                        );

                String description =
                        getString(
                                json,
                                "description",
                                ""
                        );

                String iconPath =
                        readIconPath(
                                json
                        );

                List<String> authors =
                        readAuthors(
                                json
                        );

                List<String> provides =
                        readStringArray(
                                json,
                                "provides"
                        );

                Map<String, List<String>> depends =
                        readDependencies(
                                json,
                                "depends"
                        );

                Map<String, List<String>> recommends =
                        readDependencies(
                                json,
                                "recommends"
                        );

                Map<String, List<String>> suggests =
                        readDependencies(
                                json,
                                "suggests"
                        );

                Map<String, List<String>> conflicts =
                        readDependencies(
                                json,
                                "conflicts"
                        );

                Map<String, List<String>> breaks =
                        readDependencies(
                                json,
                                "breaks"
                        );

                return new ModFile(
                        jarFile,
                        id,
                        name,
                        version,
                        description,
                        iconPath,
                        authors,
                        provides,
                        depends,
                        recommends,
                        suggests,
                        conflicts,
                        breaks,
                        ModState.ENABLED
                );
            }

        } catch (Exception exception) {

            String message =
                    exception.getMessage();

            if (message == null
                    || message.isBlank()) {

                message =
                        exception
                                .getClass()
                                .getSimpleName();
            }

            ModSwitch.LOGGER.warn(
                    "ModSwitch could not read: "
                            + jarFile.getFileName()
                            + " - "
                            + message
            );

            return ModFile.invalid(
                    jarFile,
                    Lang.trs("modswitch.error.metadata_read", message)
            );
        }
    }

    /*
     * ============================================================
     * STRING
     * ============================================================
     */

    private static String getString(
            JsonObject object,
            String key,
            String fallback
    ) {

        JsonElement element =
                object.get(
                        key
                );

        if (element == null
                || element.isJsonNull()) {

            return fallback;
        }

        if (!element.isJsonPrimitive()) {

            return fallback;
        }

        try {

            return element.getAsString();

        } catch (Exception exception) {

            return fallback;
        }
    }

    /*
     * ============================================================
     * ICON
     * ============================================================
     */

    private static String readIconPath(
            JsonObject json
    ) {

        JsonElement icon =
                json.get(
                        "icon"
                );

        if (icon == null
                || icon.isJsonNull()) {

            return null;
        }

        /*
         * Simple form:
         *
         * "icon": "assets/modid/icon.png"
         */
        if (icon.isJsonPrimitive()) {

            try {

                return icon.getAsString();

            } catch (Exception exception) {

                return null;
            }
        }

        /*
         * Multi-size form:
         *
         * "icon": {
         *     "16": "assets/modid/icon-16.png",
         *     "32": "assets/modid/icon-32.png",
         *     "128": "assets/modid/icon.png"
         * }
         */
        if (icon.isJsonObject()) {

            JsonObject icons =
                    icon.getAsJsonObject();

            String bestPath =
                    null;

            int bestSize =
                    Integer.MAX_VALUE;

            for (Map.Entry<String, JsonElement> entry :
                    icons.entrySet()) {

                if (!entry.getValue()
                        .isJsonPrimitive()) {

                    continue;
                }

                try {

                    int size =
                            Integer.parseInt(
                                    entry.getKey()
                            );

                    String path =
                            entry.getValue()
                                    .getAsString();

                    if (path == null
                            || path.isBlank()) {

                        continue;
                    }

                    if (size >= 32
                            && size < bestSize) {

                        bestSize =
                                size;

                        bestPath =
                                path;
                    }

                } catch (
                        NumberFormatException ignored
                ) {
                }
            }

            if (bestPath != null) {

                return bestPath;
            }

            /*
             * Fallback: first valid icon.
             */
            for (Map.Entry<String, JsonElement> entry :
                    icons.entrySet()) {

                JsonElement value =
                        entry.getValue();

                if (!value.isJsonPrimitive()) {

                    continue;
                }

                try {

                    String path =
                            value.getAsString();

                    if (path != null
                            && !path.isBlank()) {

                        return path;
                    }

                } catch (Exception ignored) {
                }
            }
        }

        return null;
    }

    /*
     * ============================================================
     * STRING ARRAY
     * ============================================================
     */

    private static List<String> readStringArray(
            JsonObject object,
            String key
    ) {

        JsonElement element =
                object.get(
                        key
                );

        if (element == null
                || !element.isJsonArray()) {

            return Collections.emptyList();
        }

        List<String> result =
                new ArrayList<>();

        for (JsonElement value :
                element.getAsJsonArray()) {

            if (!value.isJsonPrimitive()) {

                continue;
            }

            try {

                String string =
                        value.getAsString();

                if (string != null
                        && !string.isBlank()) {

                    result.add(
                            string
                    );
                }

            } catch (Exception ignored) {
            }
        }

        return List.copyOf(
                result
        );
    }

    /*
     * ============================================================
     * AUTHORS
     * ============================================================
     */

    private static List<String> readAuthors(
            JsonObject json
    ) {

        JsonElement authors =
                json.get(
                        "authors"
                );

        if (authors == null
                || !authors.isJsonArray()) {

            return Collections.emptyList();
        }

        List<String> result =
                new ArrayList<>();

        for (JsonElement author :
                authors.getAsJsonArray()) {

            if (author.isJsonPrimitive()) {

                try {

                    String name =
                            author.getAsString();

                    if (name != null
                            && !name.isBlank()) {

                        result.add(
                                name
                        );
                    }

                } catch (Exception ignored) {
                }

                continue;
            }

            if (author.isJsonObject()) {

                String name =
                        getString(
                                author.getAsJsonObject(),
                                "name",
                                ""
                        );

                if (!name.isBlank()) {

                    result.add(
                            name
                    );
                }
            }
        }

        return List.copyOf(
                result
        );
    }

    /*
     * ============================================================
     * DEPENDENCIES
     * ============================================================
     */

    private static Map<String, List<String>> readDependencies(
            JsonObject json,
            String key
    ) {

        JsonElement element =
                json.get(
                        key
                );

        if (element == null
                || !element.isJsonObject()) {

            return Collections.emptyMap();
        }

        Map<String, List<String>> result =
                new LinkedHashMap<>();

        for (Map.Entry<String, JsonElement> entry :
                element.getAsJsonObject()
                        .entrySet()) {

            String dependencyId =
                    entry.getKey();

            if (dependencyId == null
                    || dependencyId.isBlank()) {

                continue;
            }

            JsonElement value =
                    entry.getValue();

            if (value.isJsonPrimitive()) {

                try {

                    String range =
                            value.getAsString();

                    if (range != null) {

                        result.put(
                                dependencyId,
                                List.of(
                                        range
                                )
                        );
                    }

                } catch (Exception ignored) {
                }

            } else if (value.isJsonArray()) {

                List<String> ranges =
                        new ArrayList<>();

                for (JsonElement range :
                        value.getAsJsonArray()) {

                    if (!range.isJsonPrimitive()) {

                        continue;
                    }

                    try {

                        String valueString =
                                range.getAsString();

                        if (valueString != null) {

                            ranges.add(
                                    valueString
                            );
                        }

                    } catch (Exception ignored) {
                    }
                }

                result.put(
                        dependencyId,
                        List.copyOf(
                                ranges
                        )
                );
            }
        }

        return Map.copyOf(
                result
        );
    }
}