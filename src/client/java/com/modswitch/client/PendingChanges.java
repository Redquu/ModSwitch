package com.modswitch.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class PendingChanges {

    private static final Gson GSON =
            new GsonBuilder()
                    .setPrettyPrinting()
                    .create();

    private static final String FILE_NAME =
            "pending.json";

    private static final long MAX_HELPER_LOG_BYTES =
            512L * 1024L;

    private PendingChanges() {
    }

    /*
     * ============================================================
     * FILE
     * ============================================================
     */

    public static Path getFile() {

        return FabricLoader.getInstance()
                .getConfigDir()
                .resolve("modswitch")
                .resolve(FILE_NAME);
    }

    /*
     * ============================================================
     * SAVE
     * ============================================================
     */

    public static void save(
            List<Operation> operations,
            boolean armed
    ) throws IOException {

        if (operations == null) {

            throw new IllegalArgumentException(
                    "operations cannot be null"
            );
        }

        Path file =
                getFile();

        Path parent =
                file.getParent();

        if (parent != null) {

            Files.createDirectories(
                    parent
            );
        }

        JsonObject root =
                new JsonObject();

        root.addProperty(
                "armed",
                armed
        );

        JsonArray array =
                new JsonArray();

        for (Operation operation :
                operations) {

            if (operation == null) {
                continue;
            }

            JsonObject json =
                    new JsonObject();

            json.addProperty(
                    "action",
                    operation.action()
            );

            json.addProperty(
                    "file",
                    operation.file()
            );

            json.addProperty(
                    "target",
                    operation.target()
            );

            /*
             * SHA-256 is optional for backwards compatibility with
             * older pending.json files.
             */
            if (operation.sha256() != null
                    && !operation.sha256().isBlank()) {

                json.addProperty(
                        "sha256",
                        operation.sha256()
                );
            }

            array.add(
                    json
            );
        }

        root.add(
                "operations",
                array
        );

        writeQueueAtomically(
                file,
                root
        );
    }

    /*
     * ============================================================
     * LOAD
     * ============================================================
     */

    public static Loaded load()
            throws IOException {

        return load(
                getFile()
        );
    }

    public static Loaded load(
            Path file
    ) throws IOException {

        if (file == null) {

            throw new IOException(
                    "Pending file is null."
            );
        }

        if (!Files.isRegularFile(
                file
        )) {

            return new Loaded(
                    false,
                    List.of()
            );
        }

        try (
                Reader reader =
                        Files.newBufferedReader(
                                file,
                                StandardCharsets.UTF_8
                        )
        ) {

            JsonObject root =
                    GSON.fromJson(
                            reader,
                            JsonObject.class
                    );

            if (root == null) {

                throw new IOException(
                        "Invalid pending.json."
                );
            }

            boolean armed =
                    root.has("armed")
                            && !root.get("armed")
                            .isJsonNull()
                            && root.get("armed")
                            .getAsBoolean();

            List<Operation> operations =
                    new ArrayList<>();

            if (root.has("operations")
                    && root.get("operations")
                    .isJsonArray()) {

                for (var element :
                        root.getAsJsonArray(
                                "operations"
                        )) {

                    if (!element.isJsonObject()) {

                        throw new IOException(
                                "pending.json contains an invalid operation."
                        );
                    }

                    JsonObject json =
                            element.getAsJsonObject();

                    if (!json.has("action")
                            || !json.has("file")
                            || !json.has("target")) {

                        throw new IOException(
                                "pending.json contains an operation "
                                        + "with a missing required field."
                        );
                    }

                    String action =
                            json.get("action")
                                    .getAsString();

                    String fileName =
                            json.get("file")
                                    .getAsString();

                    String target =
                            json.get("target")
                                    .getAsString();

                    if (action.isBlank()
                            || fileName.isBlank()
                            || target.isBlank()) {

                        throw new IOException(
                                "pending.json contains an operation "
                                        + "with an empty field."
                        );
                    }

                    String sha256 =
                            null;

                    /*
                     * SHA-256 is intentionally optional so older
                     * pending.json files can still be recovered.
                     */
                    if (json.has("sha256")
                            && !json.get("sha256")
                            .isJsonNull()) {

                        sha256 =
                                json.get("sha256")
                                        .getAsString();

                        if (sha256.isBlank()) {
                            sha256 = null;
                        }
                    }

                    operations.add(
                            new Operation(
                                    action,
                                    fileName,
                                    target,
                                    sha256
                            )
                    );
                }
            }

            return new Loaded(
                    armed,
                    List.copyOf(
                            operations
                    )
            );
        }
    }

    /*
     * ============================================================
     * CLEAR
     * ============================================================
     */

    public static void clear()
            throws IOException {

        clear(
                getFile()
        );
    }

    public static void clear(
            Path file
    ) throws IOException {

        if (file == null) {
            return;
        }

        Files.deleteIfExists(
                file
        );

        Files.deleteIfExists(
                file.resolveSibling(
                        file.getFileName()
                                + ".tmp"
                )
        );

        /*
         * A cleared queue has no failure to report.
         */
        QueueStatus.clearError(
                file
        );
    }

    /*
     * ============================================================
     * ARM
     * ============================================================
     */

    public static void arm()
            throws IOException {

        Loaded loaded =
                load();

        if (loaded.operations()
                .isEmpty()) {

            return;
        }

        save(
                loaded.operations(),
                true
        );
    }

    /*
     * ============================================================
     * CANCEL ONE OPERATION
     * ============================================================
     */

    public static boolean cancelOperation(
            Operation operation
    ) throws IOException {

        if (operation == null) {
            return false;
        }

        Loaded loaded =
                load();

        if (loaded.operations()
                .isEmpty()) {

            return false;
        }

        List<Operation> remaining =
                new ArrayList<>();

        boolean removed = false;

        for (Operation current :
                loaded.operations()) {

            if (!removed
                    && sameOperation(
                    current,
                    operation
            )) {

                removed = true;
                continue;
            }

            remaining.add(
                    current
            );
        }

        if (!removed) {
            return false;
        }

        if (remaining.isEmpty()) {

            clear();

            return true;
        }

        save(
                remaining,
                loaded.armed()
        );

        return true;
    }

    /*
     * ============================================================
     * CANCEL BY ACTION + FILE
     * ============================================================
     */

    public static boolean cancelOperation(
            String action,
            String file
    ) throws IOException {

        if (action == null
                || file == null) {

            return false;
        }

        Loaded loaded =
                load();

        for (Operation operation :
                loaded.operations()) {

            if (action.equals(
                    operation.action()
            )
                    && file.equals(
                    operation.file()
            )) {

                return cancelOperation(
                        operation
                );
            }
        }

        return false;
    }

    /*
     * ============================================================
     * LAUNCH HELPER
     * ============================================================
     */

    public static void launchHelper(
            List<Operation> operations
    ) throws IOException {

        if (operations == null
                || operations.isEmpty()) {

            return;
        }

        Path modsDirectory =
                ModPaths.getModsDirectory()
                        .toAbsolutePath()
                        .normalize();

        Path pendingFile =
                getFile()
                        .toAbsolutePath()
                        .normalize();

        long parentPid =
                ProcessHandle.current()
                        .pid();

        String javaExecutable =
                Path.of(
                                System.getProperty(
                                        "java.home"
                                ),
                                "bin",
                                isWindows()
                                        ? "java.exe"
                                        : "java"
                        )
                        .toAbsolutePath()
                        .normalize()
                        .toString();

        if (!Files.isRegularFile(
                Path.of(
                        javaExecutable
                )
        )) {

            throw new IOException(
                    "Java executable was not found: "
                            + javaExecutable
            );
        }

        String classPath =
                getHelperClassPath();

        if (classPath == null
                || classPath.isBlank()) {

            throw new IOException(
                    "Could not determine helper class path."
            );
        }

        List<String> command =
                new ArrayList<>();

        command.add(
                javaExecutable
        );

        command.add(
                "-cp"
        );

        command.add(
                classPath
        );

        command.add(
                ModSwitchProcessHelper.class
                        .getName()
        );

        /*
         * Parent PID.
         */
        command.add(
                Long.toString(
                        parentPid
                )
        );

        /*
         * Mods directory.
         */
        command.add(
                modsDirectory.toString()
        );

        /*
         * Pending file.
         */
        command.add(
                pendingFile.toString()
        );

        /*
         * The helper only reads args[0..2] and loads the queue from
         * pending.json itself. Passing every operation on the command
         * line was unused and could exceed the Windows command-line
         * limit (~32k characters) for large queues.
         */

        ProcessBuilder processBuilder =
                new ProcessBuilder(
                        command
                );

        processBuilder.redirectErrorStream(
                true
        );

        /*
         * Persistent helper log.
         */
        Path logFile =
                getFile()
                        .resolveSibling(
                                "helper.log"
                        );

        Path logParent =
                logFile.getParent();

        if (logParent != null) {

            Files.createDirectories(
                    logParent
            );
        }

        /*
         * Keep helper.log from growing without limit.
         */
        try {
            if (Files.isRegularFile(logFile)
                    && Files.size(logFile) > MAX_HELPER_LOG_BYTES) {

                Files.move(
                        logFile,
                        logFile.resolveSibling("helper.log.old"),
                        StandardCopyOption.REPLACE_EXISTING
                );
            }
        } catch (IOException ignored) {
        }

        processBuilder.redirectOutput(
                ProcessBuilder.Redirect.appendTo(
                        logFile.toFile()
                )
        );

        try {

            processBuilder.start();

        } catch (IOException exception) {

            throw new IOException(
                    "Could not start ModSwitch helper.",
                    exception
            );
        }
    }

    /*
     * ============================================================
     * HELPER CLASSPATH
     * ============================================================
     */

    private static String getHelperClassPath()
            throws IOException {

        try {

            return Path.of(
                            ModSwitchProcessHelper.class
                                    .getProtectionDomain()
                                    .getCodeSource()
                                    .getLocation()
                                    .toURI()
                    )
                    .toAbsolutePath()
                    .normalize()
                    .toString();

        } catch (
                URISyntaxException exception
        ) {

            throw new IOException(
                    "Could not determine helper class path.",
                    exception
            );
        }
    }

    /*
     * ============================================================
     * PLATFORM
     * ============================================================
     */

    private static boolean isWindows() {

        return System.getProperty(
                        "os.name",
                        ""
                )
                .toLowerCase()
                .contains(
                        "win"
                );
    }

    /*
     * ============================================================
     * ATOMIC WRITE
     * ============================================================
     */

    private static void writeQueueAtomically(
            Path file,
            JsonObject root
    ) throws IOException {

        Path temporary =
                file.resolveSibling(
                        FILE_NAME + ".tmp"
                );

        try (
                Writer writer =
                        Files.newBufferedWriter(
                                temporary,
                                StandardCharsets.UTF_8
                        )
        ) {

            GSON.toJson(
                    root,
                    writer
            );
        }

        try {

            Files.move(
                    temporary,
                    file,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
            );

        } catch (
                java.nio.file.AtomicMoveNotSupportedException exception
        ) {

            Files.move(
                    temporary,
                    file,
                    StandardCopyOption.REPLACE_EXISTING
            );
        }
    }

    /*
     * ============================================================
     * COMPARISON
     * ============================================================
     */

    private static boolean sameOperation(
            Operation first,
            Operation second
    ) {

        if (first == null
                || second == null) {

            return false;
        }

        return first.action()
                .equals(
                        second.action()
                )
                && first.file()
                .equals(
                        second.file()
                )
                && first.target()
                .equals(
                        second.target()
                )
                && Objects.equals(
                first.sha256(),
                second.sha256()
        );
    }

    /*
     * ============================================================
     * RECORDS
     * ============================================================
     */

    public record Operation(
            String action,
            String file,
            String target,
            String sha256
    ) {
    }

    public record Loaded(
            boolean armed,
            List<Operation> operations
    ) {
    }
}