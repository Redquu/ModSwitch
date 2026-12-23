package com.modswitch.client;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

public final class ModSwitchFileOperations {

    /*
     * Suffix appended to a mod JAR while ModSwitch keeps it disabled:
     *
     *     example.jar  <->  example.jar.modswitch-disabled
     */
    public static final String DISABLED_SUFFIX =
            ".modswitch-disabled";

    private static final String JAR_SUFFIX =
            ".jar";

    private static final int MOVE_ATTEMPTS = 6;

    private static final long MOVE_RETRY_DELAY_MS = 500L;

    private ModSwitchFileOperations() {
    }

    /*
     * ============================================================
     * FILE NAMES
     * ============================================================
     *
     * Single source of truth for the enabled <-> disabled naming.
     */

    public static boolean isEnabledJarName(
            String fileName
    ) {

        return fileName != null
                && fileName.toLowerCase(Locale.ROOT)
                .endsWith(JAR_SUFFIX);
    }

    public static boolean isDisabledJarName(
            String fileName
    ) {

        return fileName != null
                && fileName.toLowerCase(Locale.ROOT)
                .endsWith(JAR_SUFFIX + DISABLED_SUFFIX);
    }

    public static String disabledNameFor(
            String enabledFileName
    ) {

        return enabledFileName + DISABLED_SUFFIX;
    }

    public static String enabledNameFor(
            String disabledFileName
    ) {

        return disabledFileName.substring(
                0,
                disabledFileName.length()
                        - DISABLED_SUFFIX.length()
        );
    }

    /*
     * ============================================================
     * SHA-256
     * ============================================================
     */

    public static String sha256(
            Path file
    ) throws IOException {

        if (file == null) {

            throw new IOException(
                    "File is null."
            );
        }

        final MessageDigest digest;

        try {

            digest =
                    MessageDigest.getInstance(
                            "SHA-256"
                    );

        } catch (NoSuchAlgorithmException exception) {

            throw new IOException(
                    "SHA-256 is not available.",
                    exception
            );
        }

        try (
                InputStream input =
                        Files.newInputStream(
                                file
                        )
        ) {

            byte[] buffer =
                    new byte[8192];

            int read;

            while (
                    (read =
                            input.read(
                                    buffer
                            )
                    ) != -1
            ) {

                digest.update(
                        buffer,
                        0,
                        read
                );
            }
        }

        return java.util.HexFormat.of()
                .formatHex(
                        digest.digest()
                );
    }

    /*
     * ============================================================
     * SAFE PATH
     * ============================================================
     */

    public static Path resolveSafePath(
            Path modsDirectory,
            String fileName
    ) throws IOException {

        if (modsDirectory == null) {

            throw new IOException(
                    "Mods directory is unavailable."
            );
        }

        if (fileName == null
                || fileName.isBlank()) {

            throw new IOException(
                    "File name is empty."
            );
        }

        Path file;

        try {

            file =
                    Path.of(
                            fileName
                    );

        } catch (Exception exception) {

            throw new IOException(
                    "Invalid file name.",
                    exception
            );
        }

        /*
         * Absolute paths are forbidden.
         */
        if (file.isAbsolute()) {

            throw new IOException(
                    "Absolute paths are not allowed."
            );
        }

        /*
         * Only a single filename is allowed.
         */
        if (file.getNameCount() != 1) {

            throw new IOException(
                    "Only file names are allowed."
            );
        }

        Path directory =
                modsDirectory
                        .toAbsolutePath()
                        .normalize();

        Path resolved =
                directory
                        .resolve(
                                file
                        )
                        .normalize();

        if (!resolved.startsWith(
                directory
        )) {

            throw new IOException(
                    "Path escapes the mods directory."
            );
        }

        return resolved;
    }

    /*
     * ============================================================
     * ALREADY COMPLETED
     * ============================================================
     *
     * The rename already happened when the source is gone and the
     * target is a regular file. When the queue carries a SHA-256,
     * the target must also match it.
     *
     * Queues written without a fingerprint keep the old
     * "source missing + target exists" behaviour.
     */

    public static boolean isAlreadyCompleted(
            Path modsDirectory,
            String sourceFile,
            String targetFile,
            String expectedSha256
    ) {

        try {

            Path source =
                    resolveSafePath(
                            modsDirectory,
                            sourceFile
                    );

            Path target =
                    resolveSafePath(
                            modsDirectory,
                            targetFile
                    );

            if (Files.exists(
                    source
            )) {

                return false;
            }

            if (!Files.isRegularFile(
                    target
            )) {

                return false;
            }

            if (expectedSha256 == null
                    || expectedSha256.isBlank()) {

                return true;
            }

            return sha256(
                    target
            ).equalsIgnoreCase(
                    expectedSha256
            );

        } catch (Exception exception) {

            return false;
        }
    }

    /*
     * ============================================================
     * MOVE
     * ============================================================
     *
     * Never overwrites an existing target.
     */

    public static void moveSafely(
            Path source,
            Path target
    ) throws IOException {

        if (source == null
                || target == null) {

            throw new IOException(
                    "Source or target is unavailable."
            );
        }

        if (source.equals(
                target
        )) {

            throw new IOException(
                    "Source and target are identical."
            );
        }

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

        /*
         * Never overwrite an existing target.
         */
        if (Files.exists(
                target
        )) {

            throw new IOException(
                    "Target file already exists."
            );
        }

        /*
         * On Windows the JAR may stay locked for a moment after the
         * game exits (antivirus, indexer). Retry transient failures.
         */
        IOException last = null;

        for (int attempt = 1;
             attempt <= MOVE_ATTEMPTS;
             attempt++) {

            try {

                moveOnce(
                        source,
                        target
                );

                return;

            } catch (FileAlreadyExistsException
                     | NoSuchFileException exception) {

                throw exception;

            } catch (FileSystemException exception) {

                last = exception;
            }

            if (attempt < MOVE_ATTEMPTS) {

                try {

                    Thread.sleep(
                            MOVE_RETRY_DELAY_MS
                    );

                } catch (InterruptedException exception) {

                    Thread.currentThread()
                            .interrupt();

                    throw new IOException(
                            "Interrupted while retrying file move.",
                            exception
                    );
                }
            }
        }

        throw last;
    }

    private static void moveOnce(
            Path source,
            Path target
    ) throws IOException {

        try {

            Files.move(
                    source,
                    target,
                    StandardCopyOption.ATOMIC_MOVE
            );

        } catch (AtomicMoveNotSupportedException exception) {

            /*
             * ATOMIC_MOVE is unavailable on this filesystem.
             *
             * Still do NOT use REPLACE_EXISTING.
             */
            Files.move(
                    source,
                    target
            );
        }
    }
}