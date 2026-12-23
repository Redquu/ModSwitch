package com.modswitch.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class PendingChangesExecutor {

    private PendingChangesExecutor() {
    }

    /*
     * ============================================================
     * EXECUTE
     * ============================================================
     *
     * IMPORTANT:
     *
     * This class is intentionally standalone.
     *
     * It does NOT use:
     *
     *     - FabricLoader
     *     - Gson
     *     - PendingChanges
     *
     * The helper runs in a separate JVM.
     */

    public static Result execute(
            Path modsDirectory,
            Path pendingFile
    ) {

        if (modsDirectory == null) {

            return failure(
                    "Mods directory is not available."
            );
        }

        if (pendingFile == null) {

            return failure(
                    "Pending file is not available."
            );
        }

        Path safeModsDirectory =
                modsDirectory
                        .toAbsolutePath()
                        .normalize();

        Path safePendingFile =
                pendingFile
                        .toAbsolutePath()
                        .normalize();

        /*
         * ========================================================
         * LOAD INITIAL QUEUE
         * ========================================================
         */

        QueueState initial;

        try {

            initial =
                    readQueue(
                            safePendingFile
                    );

        } catch (Exception exception) {

            return failure(
                    "Could not read pending.json: "
                            + ErrorMessages.of(
                            exception
                    )
            );
        }

        /*
         * No queue.
         */
        if (initial.operations()
                .isEmpty()) {

            return success(
                    0
            );
        }

        /*
         * Queue exists but is not armed.
         */
        if (!initial.armed()) {

            return success(
                    0
            );
        }

        /*
         * ========================================================
         * PREFLIGHT
         * ========================================================
         *
         * Validate the complete queue before changing any file.
         */

        List<String> preflightErrors =
                preflight(
                        safeModsDirectory,
                        initial.operations()
                );

        if (!preflightErrors.isEmpty()) {

            return new Result(
                    false,
                    0,
                    List.copyOf(
                            preflightErrors
                    )
            );
        }

        /*
         * ========================================================
         * JOURNALED EXECUTION
         * ========================================================
         */

        int applied = 0;

        List<String> errors =
                new ArrayList<>();

        while (true) {

            QueueState current;

            try {

                current =
                        readQueue(
                                safePendingFile
                        );

            } catch (Exception exception) {

                errors.add(
                        "Could not read pending.json: "
                                + ErrorMessages.of(
                                exception
                        )
                );

                break;
            }

            /*
             * Queue finished.
             */
            if (current.operations()
                    .isEmpty()) {

                break;
            }

            /*
             * Queue was disarmed.
             */
            if (!current.armed()) {

                break;
            }

            Operation operation =
                    current.operations()
                            .getFirst();

            try {

                executeOperation(
                        safeModsDirectory,
                        safePendingFile,
                        operation
                );

                applied++;

            } catch (Exception exception) {

                errors.add(
                        operation.file()
                                + " -> "
                                + operation.target()
                                + ": "
                                + ErrorMessages.of(
                                exception
                        )
                );

                /*
                 * Leave the failed operation in pending.json.
                 */
                break;
            }
        }

        /*
         * ========================================================
         * FINALIZATION
         * ========================================================
         */

        if (errors.isEmpty()) {

            try {

                QueueState remaining =
                        readQueue(
                                safePendingFile
                        );

                if (remaining.operations()
                        .isEmpty()) {

                    deleteQueueFiles(
                            safePendingFile
                    );
                }

            } catch (Exception exception) {

                errors.add(
                        "Could not finalize pending.json: "
                                + ErrorMessages.of(
                                exception
                        )
                );
            }
        }

        return new Result(
                errors.isEmpty(),
                applied,
                List.copyOf(
                        errors
                )
        );
    }

    /*
     * ============================================================
     * PREFLIGHT
     * ============================================================
     */

    private static List<String> preflight(
            Path modsDirectory,
            List<Operation> operations
    ) {

        List<String> errors =
                new ArrayList<>();

        Set<Path> sources =
                new HashSet<>();

        Set<Path> targets =
                new HashSet<>();

        for (Operation operation :
                operations) {

            if (operation == null) {

                errors.add(
                        "Pending queue contains a null operation."
                );

                continue;
            }

            String action =
                    operation.action();

            if (!"enable".equals(action)
                    && !"disable".equals(action)) {

                errors.add(
                        "Unknown operation: "
                                + action
                );

                continue;
            }

            Path source;

            Path target;

            try {

                source =
                        ModSwitchFileOperations.resolveSafePath(
                                modsDirectory,
                                operation.file()
                        );

                target =
                        ModSwitchFileOperations.resolveSafePath(
                                modsDirectory,
                                operation.target()
                        );

            } catch (Exception exception) {

                errors.add(
                        operation.file()
                                + " -> "
                                + operation.target()
                                + ": "
                                + ErrorMessages.of(
                                exception
                        )
                );

                continue;
            }

            /*
             * Source and target must differ.
             */
            if (source.equals(
                    target
            )) {

                errors.add(
                        operation.file()
                                + " -> "
                                + operation.target()
                                + ": source and target are identical."
                );

                continue;
            }

            /*
             * No duplicate source.
             */
            if (!sources.add(
                    source
            )) {

                errors.add(
                        "Multiple queued operations use the same "
                                + "source file: "
                                + operation.file()
                );
            }

            /*
             * No duplicate target.
             */
            if (!targets.add(
                    target
            )) {

                errors.add(
                        "Multiple queued operations use the same "
                                + "target file: "
                                + operation.target()
                );
            }

            try {

                /*
                 * If this exact operation was already completed,
                 * it can safely be reconciled later.
                 */
                if (isAlreadyCompleted(
                        modsDirectory,
                        operation
                )) {

                    continue;
                }

                if (!Files.exists(
                        source
                )) {

                    errors.add(
                            operation.file()
                                    + " -> "
                                    + operation.target()
                                    + ": source file does not exist."
                    );

                    continue;
                }

                if (!Files.isRegularFile(
                        source
                )) {

                    errors.add(
                            operation.file()
                                    + " -> "
                                    + operation.target()
                                    + ": source is not a regular file."
                    );

                    continue;
                }

                /*
                 * Verify the source before the actual rename.
                 *
                 * Older pending.json files without SHA-256 are
                 * still supported.
                 */
                try {

                    verifyFingerprint(
                            source,
                            operation.sha256()
                    );

                } catch (IOException exception) {

                    errors.add(
                            operation.file()
                                    + " -> "
                                    + operation.target()
                                    + ": "
                                    + exception.getMessage()
                    );

                    continue;
                }

                if (Files.exists(
                        target
                )) {

                    errors.add(
                            operation.file()
                                    + " -> "
                                    + operation.target()
                                    + ": target file already exists."
                    );
                }

            } catch (Exception exception) {

                errors.add(
                        operation.file()
                                + " -> "
                                + operation.target()
                                + ": "
                                + ErrorMessages.of(
                                exception
                        )
                );
            }
        }

        return List.copyOf(
                errors
        );
    }

    /*
     * ============================================================
     * READ QUEUE
     * ============================================================
     */

    private static QueueState readQueue(
            Path pendingFile
    ) throws IOException {

        if (!Files.isRegularFile(
                pendingFile
        )) {

            return new QueueState(
                    false,
                    List.of()
            );
        }

        String json =
                Files.readString(
                        pendingFile,
                        StandardCharsets.UTF_8
                );

        if (json.isBlank()) {

            throw new IOException(
                    "pending.json is empty."
            );
        }

        Object parsed =
                new JsonParser(
                        json
                ).parse();

        if (!(parsed instanceof Map<?, ?> root)) {

            throw new IOException(
                    "pending.json root must be an object."
            );
        }

        Object armedValue =
                root.get(
                        "armed"
                );

        if (!(armedValue instanceof Boolean armed)) {

            throw new IOException(
                    "pending.json is missing a valid 'armed' value."
            );
        }

        Object operationsValue =
                root.get(
                        "operations"
                );

        if (!(operationsValue instanceof List<?> list)) {

            throw new IOException(
                    "pending.json is missing a valid 'operations' array."
            );
        }

        List<Operation> operations =
                new ArrayList<>();

        for (Object element :
                list) {

            if (!(element instanceof Map<?, ?> object)) {

                throw new IOException(
                        "pending.json contains an invalid operation."
                );
            }

            String action =
                    requireString(
                            object,
                            "action"
                    );

            String file =
                    requireString(
                            object,
                            "file"
                    );

            String target =
                    requireString(
                            object,
                            "target"
                    );

            String sha256 =
                    optionalString(
                            object,
                            "sha256"
                    );

            if (action.isBlank()
                    || file.isBlank()
                    || target.isBlank()) {

                throw new IOException(
                        "pending.json contains an operation "
                                + "with an empty field."
                );
            }

            operations.add(
                    new Operation(
                            action,
                            file,
                            target,
                            sha256
                    )
            );
        }

        return new QueueState(
                armed,
                List.copyOf(
                        operations
                )
        );
    }

    /*
     * ============================================================
     * EXECUTE OPERATION
     * ============================================================
     */

    private static void executeOperation(
            Path modsDirectory,
            Path pendingFile,
            Operation operation
    ) throws IOException {

        if (operation == null) {

            throw new IOException(
                    "Operation is null."
            );
        }

        /*
         * If a previous helper process already performed the move,
         * reconcile the queue instead of moving anything again.
         */
        if (isAlreadyCompleted(
                modsDirectory,
                operation
        )) {

            removeCompletedOperation(
                    pendingFile,
                    operation
            );

            return;
        }

        Path source =
                ModSwitchFileOperations.resolveSafePath(
                        modsDirectory,
                        operation.file()
                );

        Path target =
                ModSwitchFileOperations.resolveSafePath(
                        modsDirectory,
                        operation.target()
                );

        if (!Files.exists(
                source
        )) {

            throw new IOException(
                    "Source file does not exist."
            );
        }

        if (!Files.isRegularFile(
                source
        )) {

            throw new IOException(
                    "Source is not a regular file."
            );
        }

        if (Files.exists(
                target
        )) {

            throw new IOException(
                    "Target file already exists."
            );
        }

        /*
         * Verify the exact file which is about to be moved.
         */
        verifyFingerprint(
                source,
                operation.sha256()
        );

        /*
         * Actual filesystem operation.
         */
        ModSwitchFileOperations.moveSafely(
                source,
                target
        );

        /*
         * Verify the resulting target after the move.
         *
         * This is especially useful for recovery and protects
         * against silently accepting an unexpected target.
         */
        verifyTargetAfterMove(
                target,
                operation.sha256()
        );

        /*
         * Journal commit.
         */
        removeCompletedOperation(
                pendingFile,
                operation
        );
    }

    private static boolean isAlreadyCompleted(
            Path modsDirectory,
            Operation operation
    ) {

        return operation != null
                && ModSwitchFileOperations.isAlreadyCompleted(
                modsDirectory,
                operation.file(),
                operation.target(),
                operation.sha256()
        );
    }

    /*
     * ============================================================
     * VERIFY SOURCE
     * ============================================================
     */

    private static void verifyFingerprint(
            Path file,
            String expectedSha256
    ) throws IOException {

        /*
         * Older queues remain supported.
         */
        if (expectedSha256 == null
                || expectedSha256.isBlank()) {

            return;
        }

        if (file == null) {

            throw new IOException(
                    "Cannot verify fingerprint: file is null."
            );
        }

        if (!Files.isRegularFile(
                file
        )) {

            throw new IOException(
                    "Cannot verify fingerprint: "
                            + "file is not a regular file."
            );
        }

        String actual =
                ModSwitchFileOperations.sha256(
                        file
                );

        if (!actual.equalsIgnoreCase(
                expectedSha256
        )) {

            throw new IOException(
                    "File fingerprint does not match "
                            + "the queued operation."
            );
        }
    }

    /*
     * ============================================================
     * VERIFY TARGET
     * ============================================================
     */

    private static void verifyTargetAfterMove(
            Path target,
            String expectedSha256
    ) throws IOException {

        /*
         * Nothing to verify for old queues.
         */
        if (expectedSha256 == null
                || expectedSha256.isBlank()) {

            return;
        }

        if (!Files.isRegularFile(
                target
        )) {

            throw new IOException(
                    "Target file is not a regular file "
                            + "after the move."
            );
        }

        String actual =
                ModSwitchFileOperations.sha256(
                        target
                );

        if (!actual.equalsIgnoreCase(
                expectedSha256
        )) {

            throw new IOException(
                    "Target fingerprint does not match "
                            + "the queued operation."
            );
        }
    }

    /*
     * ============================================================
     * REMOVE COMPLETED OPERATION
     * ============================================================
     */

    private static void removeCompletedOperation(
            Path pendingFile,
            Operation completed
    ) throws IOException {

        QueueState loaded =
                readQueue(
                        pendingFile
                );

        List<Operation> remaining =
                new ArrayList<>();

        boolean removed = false;

        for (Operation operation :
                loaded.operations()) {

            if (!removed
                    && sameOperation(
                    operation,
                    completed
            )) {

                removed = true;

                continue;
            }

            remaining.add(
                    operation
            );
        }

        /*
         * The operation may already have disappeared.
         */
        if (!removed) {
            return;
        }

        /*
         * Queue completely finished.
         */
        if (remaining.isEmpty()) {

            deleteQueueFiles(
                    pendingFile
            );

            return;
        }

        /*
         * Persist remaining operations only.
         */
        writeQueue(
                pendingFile,
                new QueueState(
                        loaded.armed(),
                        List.copyOf(
                                remaining
                        )
                )
        );
    }

    /*
     * ============================================================
     * WRITE QUEUE
     * ============================================================
     */

    private static void writeQueue(
            Path pendingFile,
            QueueState queue
    ) throws IOException {

        Path parent =
                pendingFile.getParent();

        if (parent != null) {

            Files.createDirectories(
                    parent
            );
        }

        StringBuilder json =
                new StringBuilder();

        json.append(
                "{\n"
        );

        json.append(
                "  \"armed\": "
        );

        json.append(
                queue.armed()
                        ? "true"
                        : "false"
        );

        json.append(
                ",\n"
        );

        json.append(
                "  \"operations\": ["
        );

        if (!queue.operations()
                .isEmpty()) {

            json.append(
                    "\n"
            );

            for (int i = 0;
                 i < queue.operations()
                         .size();
                 i++) {

                Operation operation =
                        queue.operations()
                                .get(
                                        i
                                );

                json.append(
                        "    {\n"
                );

                json.append(
                        "      \"action\": \""
                );

                json.append(
                        escapeJson(
                                operation.action()
                        )
                );

                json.append(
                        "\",\n"
                );

                json.append(
                        "      \"file\": \""
                );

                json.append(
                        escapeJson(
                                operation.file()
                        )
                );

                json.append(
                        "\",\n"
                );

                json.append(
                        "      \"target\": \""
                );

                json.append(
                        escapeJson(
                                operation.target()
                        )
                );

                if (operation.sha256() != null
                        && !operation.sha256().isBlank()) {

                    json.append(
                            "\",\n"
                    );

                    json.append(
                            "      \"sha256\": \""
                    );

                    json.append(
                            escapeJson(
                                    operation.sha256()
                            )
                    );

                    json.append(
                            "\"\n"
                    );

                } else {

                    json.append(
                            "\"\n"
                    );
                }

                json.append(
                        "    }"
                );

                if (i + 1 <
                        queue.operations()
                                .size()) {

                    json.append(
                            ","
                    );
                }

                json.append(
                        "\n"
                );
            }

            json.append(
                    "  "
            );
        }

        json.append(
                "]\n"
        );

        json.append(
                "}\n"
        );

        Path temporary =
                pendingFile.resolveSibling(
                        pendingFile.getFileName()
                                + ".tmp"
                );

        Files.writeString(
                temporary,
                json.toString(),
                StandardCharsets.UTF_8
        );

        try {

            Files.move(
                    temporary,
                    pendingFile,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
            );

        } catch (
                java.nio.file.AtomicMoveNotSupportedException exception
        ) {

            Files.move(
                    temporary,
                    pendingFile,
                    StandardCopyOption.REPLACE_EXISTING
            );
        }
    }

    /*
     * ============================================================
     * DELETE QUEUE
     * ============================================================
     */

    private static void deleteQueueFiles(
            Path pendingFile
    ) throws IOException {

        Files.deleteIfExists(
                pendingFile
        );

        Files.deleteIfExists(
                pendingFile.resolveSibling(
                        pendingFile.getFileName()
                                + ".tmp"
                )
        );
    }

    /*
     * ============================================================
     * JSON STRING
     * ============================================================
     */

    private static String escapeJson(
            String value
    ) {

        if (value == null) {
            return "";
        }

        StringBuilder result =
                new StringBuilder();

        for (int i = 0;
             i < value.length();
             i++) {

            char character =
                    value.charAt(
                            i
                    );

            switch (character) {

                case '"' ->
                        result.append(
                                "\\\""
                        );

                case '\\' ->
                        result.append(
                                "\\\\"
                        );

                case '\b' ->
                        result.append(
                                "\\b"
                        );

                case '\f' ->
                        result.append(
                                "\\f"
                        );

                case '\n' ->
                        result.append(
                                "\\n"
                        );

                case '\r' ->
                        result.append(
                                "\\r"
                        );

                case '\t' ->
                        result.append(
                                "\\t"
                        );

                default -> {

                    if (character < 0x20) {

                        result.append(
                                String.format(
                                        "\\u%04x",
                                        (int) character
                                )
                        );

                    } else {

                        result.append(
                                character
                        );
                    }
                }
            }
        }

        return result.toString();
    }

    /*
     * ============================================================
     * JSON VALUE HELPERS
     * ============================================================
     */

    private static String requireString(
            Map<?, ?> object,
            String key
    ) throws IOException {

        Object value =
                object.get(
                        key
                );

        if (!(value instanceof String string)) {

            throw new IOException(
                    "pending.json field '"
                            + key
                            + "' must be a string."
            );
        }

        return string;
    }

    private static String optionalString(
            Map<?, ?> object,
            String key
    ) throws IOException {

        Object value =
                object.get(
                        key
                );

        if (value == null) {

            return null;
        }

        if (!(value instanceof String string)) {

            throw new IOException(
                    "pending.json field '"
                            + key
                            + "' must be a string."
            );
        }

        return string.isBlank()
                ? null
                : string;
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
                && java.util.Objects.equals(
                first.sha256(),
                second.sha256()
        );
    }

    /*
     * ============================================================
     * RESULTS
     * ============================================================
     */

    private static Result success(
            int applied
    ) {

        return new Result(
                true,
                applied,
                List.of()
        );
    }

    private static Result failure(
            String message
    ) {

        return new Result(
                false,
                0,
                List.of(
                        message
                )
        );
    }

    /*
     * ============================================================
     * DATA
     * ============================================================
     */

    private record QueueState(
            boolean armed,
            List<Operation> operations
    ) {
    }

    private record Operation(
            String action,
            String file,
            String target,
            String sha256
    ) {
    }

    public record Result(
            boolean success,
            int applied,
            List<String> errors
    ) {
    }

    /*
     * ============================================================
     * MINIMAL JSON PARSER
     * ============================================================
     */

    private static final class JsonParser {

        private final String input;

        private int index;

        private JsonParser(
                String input
        ) {
            this.input =
                    input;

            this.index =
                    0;
        }

        private Object parse()
                throws IOException {

            skipWhitespace();

            Object value =
                    parseValue();

            skipWhitespace();

            if (index != input.length()) {

                throw error(
                        "Unexpected characters after JSON value."
                );
            }

            return value;
        }

        private Object parseValue()
                throws IOException {

            skipWhitespace();

            if (index >=
                    input.length()) {

                throw error(
                        "Unexpected end of JSON."
                );
            }

            char character =
                    input.charAt(
                            index
                    );

            return switch (character) {

                case '{' ->
                        parseObject();

                case '[' ->
                        parseArray();

                case '"' ->
                        parseString();

                case 't' ->
                        parseLiteral(
                                "true",
                                Boolean.TRUE
                        );

                case 'f' ->
                        parseLiteral(
                                "false",
                                Boolean.FALSE
                        );

                case 'n' ->
                        parseLiteral(
                                "null",
                                null
                        );

                default -> {

                    if (character == '-'
                            || isDigit(
                            character
                    )) {

                        yield parseNumber();

                    }

                    throw error(
                            "Unexpected character '"
                                    + character
                                    + "'."
                    );
                }
            };
        }

        private Map<String, Object>
        parseObject()
                throws IOException {

            java.util.LinkedHashMap<String, Object> object =
                    new java.util.LinkedHashMap<>();

            expect(
                    '{'
            );

            skipWhitespace();

            if (peek(
                    '}'
            )) {

                index++;

                return object;
            }

            while (true) {

                skipWhitespace();

                if (!peek(
                        '"'
                )) {

                    throw error(
                            "Object key must be a string."
                    );
                }

                String key =
                        parseString();

                skipWhitespace();

                expect(
                        ':'
                );

                Object value =
                        parseValue();

                object.put(
                        key,
                        value
                );

                skipWhitespace();

                if (peek(
                        '}'
                )) {

                    index++;

                    return object;
                }

                expect(
                        ','
                );
            }
        }

        private List<Object>
        parseArray()
                throws IOException {

            List<Object> array =
                    new ArrayList<>();

            expect(
                    '['
            );

            skipWhitespace();

            if (peek(
                    ']'
            )) {

                index++;

                return array;
            }

            while (true) {

                array.add(
                        parseValue()
                );

                skipWhitespace();

                if (peek(
                        ']'
                )) {

                    index++;

                    return array;
                }

                expect(
                        ','
                );
            }
        }

        private String parseString()
                throws IOException {

            expect(
                    '"'
            );

            StringBuilder result =
                    new StringBuilder();

            while (index <
                    input.length()) {

                char character =
                        input.charAt(
                                index++
                        );

                if (character == '"') {

                    return result.toString();
                }

                if (character == '\\') {

                    if (index >=
                            input.length()) {

                        throw error(
                                "Unterminated escape sequence."
                        );
                    }

                    char escaped =
                            input.charAt(
                                    index++
                            );

                    switch (escaped) {

                        case '"' ->
                                result.append(
                                        '"'
                                );

                        case '\\' ->
                                result.append(
                                        '\\'
                                );

                        case '/' ->
                                result.append(
                                        '/'
                                );

                        case 'b' ->
                                result.append(
                                        '\b'
                                );

                        case 'f' ->
                                result.append(
                                        '\f'
                                );

                        case 'n' ->
                                result.append(
                                        '\n'
                                );

                        case 'r' ->
                                result.append(
                                        '\r'
                                );

                        case 't' ->
                                result.append(
                                        '\t'
                                );

                        case 'u' -> {

                            if (index + 4 >
                                    input.length()) {

                                throw error(
                                        "Invalid unicode escape."
                                );
                            }

                            String hex =
                                    input.substring(
                                            index,
                                            index + 4
                                    );

                            try {

                                result.append(
                                        (char)
                                                Integer.parseInt(
                                                        hex,
                                                        16
                                                )
                                );

                            } catch (
                                    NumberFormatException exception
                            ) {

                                throw error(
                                        "Invalid unicode escape."
                                );
                            }

                            index += 4;
                        }

                        default ->
                                throw error(
                                        "Invalid escape sequence."
                                );
                    }

                    continue;
                }

                if (character < 0x20) {

                    throw error(
                            "Control character inside JSON string."
                    );
                }

                result.append(
                        character
                );
            }

            throw error(
                    "Unterminated JSON string."
            );
        }

        private Object parseLiteral(
                String literal,
                Object value
        ) throws IOException {

            if (!input.startsWith(
                    literal,
                    index
            )) {

                throw error(
                        "Invalid JSON literal."
                );
            }

            index +=
                    literal.length();

            return value;
        }

        private Number parseNumber()
                throws IOException {

            int start =
                    index;

            if (peek(
                    '-'
            )) {

                index++;
            }

            while (index <
                    input.length()
                    && isDigit(
                    input.charAt(
                            index
                    )
            )) {

                index++;
            }

            if (peek(
                    '.'
            )) {

                index++;

                if (index >=
                        input.length()
                        || !isDigit(
                        input.charAt(
                                index
                        )
                )) {

                    throw error(
                            "Invalid JSON number."
                    );
                }

                while (index <
                        input.length()
                        && isDigit(
                        input.charAt(
                                index
                        )
                )) {

                    index++;
                }
            }

            if (peek(
                    'e'
            )
                    || peek(
                    'E'
            )) {

                index++;

                if (peek(
                        '+'
                )
                        || peek(
                        '-'
                )) {

                    index++;
                }

                if (index >=
                        input.length()
                        || !isDigit(
                        input.charAt(
                                index
                        )
                )) {

                    throw error(
                            "Invalid JSON exponent."
                    );
                }

                while (index <
                        input.length()
                        && isDigit(
                        input.charAt(
                                index
                        )
                )) {

                    index++;
                }
            }

            String number =
                    input.substring(
                            start,
                            index
                    );

            try {

                if (number.contains(
                        "."
                )
                        || number.contains(
                        "e"
                )
                        || number.contains(
                        "E"
                )) {

                    return Double.parseDouble(
                            number
                    );
                }

                return Long.parseLong(
                        number
                );

            } catch (
                    NumberFormatException exception
            ) {

                throw error(
                        "Invalid JSON number."
                );
            }
        }

        private void skipWhitespace() {

            while (index <
                    input.length()) {

                char character =
                        input.charAt(
                                index
                        );

                if (!Character.isWhitespace(
                        character
                )) {

                    return;
                }

                index++;
            }
        }

        private void expect(
                char expected
        ) throws IOException {

            skipWhitespace();

            if (index >=
                    input.length()
                    || input.charAt(
                    index
            ) != expected) {

                throw error(
                        "Expected '"
                                + expected
                                + "'."
                );
            }

            index++;
        }

        private boolean peek(
                char expected
        ) {

            return index <
                    input.length()
                    && input.charAt(
                    index
            ) == expected;
        }

        private boolean isDigit(
                char character
        ) {

            return character >= '0'
                    && character <= '9';
        }

        private IOException error(
                String message
        ) {

            return new IOException(
                    message
                            + " Position: "
                            + index
            );
        }
    }
}