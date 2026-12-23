package com.modswitch.client;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public final class ModFile {

    private final Path file;
    private final String id;
    private final String name;
    private final String version;
    private final String description;
    private final String iconPath;

    private final List<String> authors;
    private final List<String> provides;

    private final Map<String, List<String>> depends;
    private final Map<String, List<String>> recommends;
    private final Map<String, List<String>> suggests;
    private final Map<String, List<String>> conflicts;
    private final Map<String, List<String>> breaks;

    /*
     * Set when the metadata could not be read correctly.
     *
     * Valid mods have a null error message.
     */
    private final String errorMessage;

    private ModState state;

    /*
     * ============================================================
     * NORMAL MOD
     * ============================================================
     */

    public ModFile(
            Path file,
            String id,
            String name,
            String version,
            String description,
            String iconPath,
            List<String> authors,
            List<String> provides,
            Map<String, List<String>> depends,
            Map<String, List<String>> recommends,
            Map<String, List<String>> suggests,
            Map<String, List<String>> conflicts,
            Map<String, List<String>> breaks,
            ModState state
    ) {
        this(
                file,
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
                state,
                null
        );
    }

    /*
     * ============================================================
     * INTERNAL CONSTRUCTOR
     * ============================================================
     */

    private ModFile(
            Path file,
            String id,
            String name,
            String version,
            String description,
            String iconPath,
            List<String> authors,
            List<String> provides,
            Map<String, List<String>> depends,
            Map<String, List<String>> recommends,
            Map<String, List<String>> suggests,
            Map<String, List<String>> conflicts,
            Map<String, List<String>> breaks,
            ModState state,
            String errorMessage
    ) {
        this.file =
                file;

        this.id =
                id;

        this.name =
                name;

        this.version =
                version;

        this.description =
                description;

        this.iconPath =
                iconPath;

        this.authors =
                authors == null
                        ? List.of()
                        : List.copyOf(
                        authors
                );

        this.provides =
                provides == null
                        ? List.of()
                        : List.copyOf(
                        provides
                );

        this.depends =
                depends == null
                        ? Map.of()
                        : Map.copyOf(
                        depends
                );

        this.recommends =
                recommends == null
                        ? Map.of()
                        : Map.copyOf(
                        recommends
                );

        this.suggests =
                suggests == null
                        ? Map.of()
                        : Map.copyOf(
                        suggests
                );

        this.conflicts =
                conflicts == null
                        ? Map.of()
                        : Map.copyOf(
                        conflicts
                );

        this.breaks =
                breaks == null
                        ? Map.of()
                        : Map.copyOf(
                        breaks
                );

        this.state =
                state == null
                        ? ModState.INVALID
                        : state;

        this.errorMessage =
                errorMessage;
    }

    /*
     * ============================================================
     * INVALID MOD
     * ============================================================
     *
     * Used when the file exists, but ModSwitch could not safely
     * interpret its Fabric metadata.
     */

    public static ModFile invalid(
            Path file,
            String message
    ) {

        String fileName;

        if (file != null
                && file.getFileName() != null) {

            fileName =
                    file.getFileName()
                            .toString();

        } else {

            fileName =
                    "Unknown file";
        }

        String safeMessage =
                message == null
                        || message.isBlank()
                        ? "Could not read Fabric mod metadata."
                        : message;

        return new ModFile(
                file,
                null,
                fileName,
                "unknown",
                "",
                null,
                List.of(),
                List.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                ModState.INVALID,
                safeMessage
        );
    }

    /*
     * ============================================================
     * FILE
     * ============================================================
     */

    public Path getFile() {
        return file;
    }

    public String getFileName() {

        if (file == null
                || file.getFileName() == null) {

            return "Unknown file";
        }

        return file.getFileName()
                .toString();
    }

    /*
     * ============================================================
     * METADATA
     * ============================================================
     */

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getVersion() {
        return version;
    }

    public String getDescription() {
        return description;
    }

    public String getIconPath() {
        return iconPath;
    }

    public List<String> getAuthors() {
        return authors;
    }

    public List<String> getProvides() {
        return provides;
    }

    public Map<String, List<String>> getDepends() {
        return depends;
    }

    public Map<String, List<String>> getRecommends() {
        return recommends;
    }

    public Map<String, List<String>> getSuggests() {
        return suggests;
    }

    public Map<String, List<String>> getConflicts() {
        return conflicts;
    }

    public Map<String, List<String>> getBreaks() {
        return breaks;
    }

    /*
     * ============================================================
     * STATE
     * ============================================================
     */

    public ModState getState() {
        return state;
    }

    public void setState(
            ModState state
    ) {

        this.state =
                state == null
                        ? ModState.INVALID
                        : state;
    }

    /*
     * ============================================================
     * VALIDITY
     * ============================================================
     */

    public boolean isValid() {

        return state !=
                ModState.INVALID;
    }

    public String getErrorMessage() {

        return errorMessage;
    }
}