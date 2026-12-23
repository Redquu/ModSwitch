package com.modswitch.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Records why the helper could not apply the pending queue, so the UI
 * can tell the player instead of failing silently.
 *
 * Standalone on purpose (java.nio only): it runs inside the separate
 * helper JVM as well as inside Minecraft.
 *
 * The file lives next to pending.json:
 *
 *     config/modswitch/last_error.txt
 *
 * One error per line. Absent file = no known failure.
 */
public final class QueueStatus {

    private static final String ERROR_FILE_NAME =
            "last_error.txt";

    private static final int MAX_LINES =
            20;

    private static final int MAX_LINE_LENGTH =
            500;

    private QueueStatus() {
    }

    public static Path errorFile(
            Path pendingFile
    ) {

        return pendingFile.resolveSibling(
                ERROR_FILE_NAME
        );
    }

    public static void writeError(
            Path pendingFile,
            List<String> errors
    ) {

        if (pendingFile == null
                || errors == null) {

            return;
        }

        List<String> lines =
                new ArrayList<>();

        for (String error : errors) {

            if (error == null
                    || error.isBlank()) {

                continue;
            }

            String oneLine =
                    error.replace(
                                    '\r',
                                    ' '
                            )
                            .replace(
                                    '\n',
                                    ' '
                            )
                            .trim();

            if (oneLine.length() > MAX_LINE_LENGTH) {

                oneLine =
                        oneLine.substring(
                                0,
                                MAX_LINE_LENGTH
                        );
            }

            lines.add(
                    oneLine
            );

            if (lines.size() >= MAX_LINES) {

                break;
            }
        }

        if (lines.isEmpty()) {

            lines.add(
                    "Unknown error."
            );
        }

        try {

            Files.write(
                    errorFile(
                            pendingFile
                    ),
                    lines,
                    StandardCharsets.UTF_8
            );

        } catch (IOException ignored) {

            /*
             * Best effort: the queue itself is untouched and
             * helper.log still has the details.
             */
        }
    }

    public static void clearError(
            Path pendingFile
    ) {

        if (pendingFile == null) {

            return;
        }

        try {

            Files.deleteIfExists(
                    errorFile(
                            pendingFile
                    )
            );

        } catch (IOException ignored) {
        }
    }

    /*
     * Returns the recorded errors, or an empty list when there is
     * no recorded failure.
     */
    public static List<String> readError(
            Path pendingFile
    ) {

        if (pendingFile == null) {

            return List.of();
        }

        try {

            Path file =
                    errorFile(
                            pendingFile
                    );

            if (!Files.isRegularFile(
                    file
            )) {

                return List.of();
            }

            List<String> lines =
                    new ArrayList<>();

            for (String line :
                    Files.readAllLines(
                            file,
                            StandardCharsets.UTF_8
                    )) {

                if (!line.isBlank()) {

                    lines.add(
                            line.trim()
                    );
                }
            }

            return List.copyOf(
                    lines
            );

        } catch (IOException exception) {

            return List.of();
        }
    }
}
