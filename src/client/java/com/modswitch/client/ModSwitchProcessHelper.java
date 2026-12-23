package com.modswitch.client;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class ModSwitchProcessHelper {

    private static final long FILE_RELEASE_DELAY_MS =
            250L;

    private static final DateTimeFormatter LOG_TIME_FORMAT =
            DateTimeFormatter.ofPattern(
                    "yyyy-MM-dd HH:mm:ss"
            );

    private ModSwitchProcessHelper() {
    }

    public static void main(
            String[] args
    ) {

        /*
         * Expected:
         *
         * args[0] = Minecraft PID
         * args[1] = mods directory
         * args[2] = pending.json
         */
        if (args.length < 3) {

            logError(
                    "Invalid arguments."
            );

            return;
        }

        long parentPid;

        try {

            parentPid =
                    Long.parseLong(
                            args[0]
                    );

        } catch (NumberFormatException exception) {

            logError(
                    "Invalid parent PID: "
                            + args[0]
            );

            return;
        }

        Path modsDirectory;

        Path pendingFile;

        try {

            modsDirectory =
                    Path.of(
                                    args[1]
                            )
                            .toAbsolutePath()
                            .normalize();

            pendingFile =
                    Path.of(
                                    args[2]
                            )
                            .toAbsolutePath()
                            .normalize();

        } catch (Exception exception) {

            logError(
                    "Invalid paths: "
                            + ErrorMessages.of(
                            exception
                    )
            );

            return;
        }

        /*
         * ========================================================
         * SESSION START
         * ========================================================
         */

        logSessionStart(
                parentPid,
                modsDirectory,
                pendingFile
        );

        /*
         * ========================================================
         * ACQUIRE EXECUTION LOCK
         * ========================================================
         *
         * This is deliberately done BEFORE waiting for Minecraft.
         *
         * Only one ModSwitch helper may own the queue execution lock
         * at a time.
         *
         * If another helper is already alive, this helper exits
         * without touching the queue.
         */

        Path lockFile =
                pendingFile
                        .resolveSibling(
                                "helper.lock"
                        );

        try (
                HelperLock helperLock =
                        HelperLock.tryAcquire(
                                lockFile
                        )
        ) {

            if (helperLock == null) {

                logInfo(
                        "Another ModSwitch helper is already "
                                + "handling the pending queue."
                );

                return;
            }

            logInfo(
                    "Acquired pending queue execution lock."
            );

            /*
             * ====================================================
             * WAIT FOR MINECRAFT
             * ====================================================
             */

            logInfo(
                    "Waiting for Minecraft to exit..."
            );

            if (!waitForParent(
                    parentPid
            )) {

                logError(
                        "Could not safely wait for Minecraft."
                );

                logSessionEnd(
                        false,
                        0
                );

                return;
            }

            logInfo(
                    "Minecraft process has exited."
            );

            /*
             * Give the operating system a short moment to release
             * remaining file handles.
             */
            logInfo(
                    "Waiting "
                            + FILE_RELEASE_DELAY_MS
                            + " ms for file handles to be released..."
            );

            if (!waitForFileRelease()) {

                logError(
                        "Interrupted before pending changes could be applied."
                );

                logSessionEnd(
                        false,
                        0
                );

                return;
            }

            /*
             * ====================================================
             * EXECUTE
             * ====================================================
             */

            logInfo(
                    "Starting pending change execution."
            );

            PendingChangesExecutor.Result result;

            try {

                result =
                        PendingChangesExecutor.execute(
                                modsDirectory,
                                pendingFile
                        );

            } catch (Exception exception) {

                logError(
                        "Execution failed unexpectedly: "
                                + ErrorMessages.of(
                                exception
                        )
                );

                QueueStatus.writeError(
                        pendingFile,
                        List.of(
                                "Execution failed unexpectedly: "
                                        + ErrorMessages.of(
                                        exception
                                )
                        )
                );

                logSessionEnd(
                        false,
                        0
                );

                return;
            }

            /*
             * ====================================================
             * RESULT
             * ====================================================
             */

            if (!result.success()) {

                logError(
                        "Pending changes could not be fully applied."
                );

                logInfo(
                        "Operations completed in this run: "
                                + result.applied()
                );

                if (result.errors()
                        .isEmpty()) {

                    logError(
                            "The executor did not provide a detailed error."
                    );

                } else {

                    for (String error :
                            result.errors()) {

                        if (error == null
                                || error.isBlank()) {

                            continue;
                        }

                        logError(
                                error
                        );
                    }
                }

                /*
                 * pending.json remains intact so the remaining
                 * operations can be recovered later.
                 */
                QueueStatus.writeError(
                        pendingFile,
                        result.errors().isEmpty()
                                ? List.of(
                                "The executor did not provide a detailed error."
                        )
                                : result.errors()
                );

                logInfo(
                        "The remaining pending operations were retained "
                                + "for recovery."
                );

                logSessionEnd(
                        false,
                        result.applied()
                );

                return;
            }

            QueueStatus.clearError(
                    pendingFile
            );

            logInfo(
                    "Pending change execution completed successfully."
            );

            logInfo(
                    "Operations completed in this run: "
                            + result.applied()
            );

            logSessionEnd(
                    true,
                    result.applied()
            );

        } catch (IOException exception) {

            logError(
                    "Could not initialize helper lock: "
                            + ErrorMessages.of(
                            exception
                    )
            );

            logSessionEnd(
                    false,
                    0
            );
        }
    }

    /*
     * ============================================================
     * SESSION LOG
     * ============================================================
     */

    private static void logSessionStart(
            long parentPid,
            Path modsDirectory,
            Path pendingFile
    ) {

        logRaw(
                ""
        );

        logRaw(
                "============================================================"
        );

        logInfo(
                "ModSwitch helper started."
        );

        logInfo(
                "Minecraft PID: "
                        + parentPid
        );

        logInfo(
                "Mods directory: "
                        + modsDirectory
        );

        logInfo(
                "Pending file: "
                        + pendingFile
        );
    }

    private static void logSessionEnd(
            boolean success,
            int applied
    ) {

        logInfo(
                "Completed operations: "
                        + applied
        );

        logInfo(
                "Session result: "
                        + (
                        success
                                ? "SUCCESS"
                                : "FAILED / INCOMPLETE"
                )
        );

        logRaw(
                "============================================================"
        );

        logRaw(
                ""
        );
    }

    /*
     * ============================================================
     * WAIT FOR PARENT
     * ============================================================
     */

    private static boolean waitForParent(
            long parentPid
    ) {

        try {

            ProcessHandle parent =
                    ProcessHandle.of(
                                    parentPid
                            )
                            .orElse(null);

            /*
             * Minecraft is already gone.
             */
            if (parent == null) {

                logInfo(
                        "Minecraft process was not found; "
                                + "continuing with queued changes."
                );

                return true;
            }

            parent.onExit().get();

            return true;

        } catch (InterruptedException exception) {

            Thread.currentThread()
                    .interrupt();

            logError(
                    "Interrupted while waiting for Minecraft."
            );

            return false;

        } catch (Exception exception) {

            logError(
                    "Could not wait for Minecraft: "
                            + ErrorMessages.of(
                            exception
                    )
            );

            return false;
        }
    }

    /*
     * ============================================================
     * FILE RELEASE DELAY
     * ============================================================
     */

    private static boolean waitForFileRelease() {

        try {

            Thread.sleep(
                    FILE_RELEASE_DELAY_MS
            );

            return true;

        } catch (InterruptedException exception) {

            Thread.currentThread()
                    .interrupt();

            return false;
        }
    }

    /*
     * ============================================================
     * LOGGING
     * ============================================================
     */

    private static void logInfo(
            String message
    ) {

        logRaw(
                "[INFO ] "
                        + message
        );
    }

    private static void logError(
            String message
    ) {

        logRaw(
                "[ERROR] "
                        + message
        );
    }

    private static void logRaw(
            String message
    ) {

        String timestamp =
                LocalDateTime.now()
                        .format(
                                LOG_TIME_FORMAT
                        );

        System.out.println(
                "["
                        + timestamp
                        + "] "
                        + (
                        message == null
                                ? ""
                                : message
                )
        );
    }

    /*
     * ============================================================
     * HELPER LOCK
     * ============================================================
     *
     * The lock is an operating-system level file lock.
     *
     * This means:
     *
     *     helper A -> acquires lock
     *     helper B -> cannot acquire lock
     *
     * If helper A crashes, the OS automatically releases the lock.
     *
     * The lock file itself may remain on disk; only the lock matters.
     */

    private static final class HelperLock
            implements AutoCloseable {

        private final FileChannel channel;
        private final FileLock lock;

        private HelperLock(
                FileChannel channel,
                FileLock lock
        ) {
            this.channel =
                    channel;

            this.lock =
                    lock;
        }

        private static HelperLock tryAcquire(
                Path lockFile
        ) throws IOException {

            if (lockFile == null) {

                throw new IOException(
                        "Helper lock file is null."
                );
            }

            Path parent =
                    lockFile.getParent();

            if (parent != null) {

                Files.createDirectories(
                        parent
                );
            }

            FileChannel channel =
                    FileChannel.open(
                            lockFile,
                            StandardOpenOption.CREATE,
                            StandardOpenOption.WRITE
                    );

            try {

                FileLock lock;

                try {

                    lock =
                            channel.tryLock();

                } catch (
                        OverlappingFileLockException exception
                ) {

                    lock =
                            null;
                }

                if (lock == null) {

                    channel.close();

                    return null;
                }

                return new HelperLock(
                        channel,
                        lock
                );

            } catch (Exception exception) {

                try {

                    channel.close();

                } catch (IOException ignored) {
                }

                if (exception instanceof IOException ioException) {

                    throw ioException;
                }

                throw new IOException(
                        "Could not acquire helper lock.",
                        exception
                );
            }
        }

        @Override
        public void close() {

            try {

                lock.release();

            } catch (IOException ignored) {
            }

            try {

                channel.close();

            } catch (IOException ignored) {
            }
        }
    }
}