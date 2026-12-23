package com.modswitch.client;

/**
 * Shared error-message formatting.
 *
 * Standalone on purpose: it is also loaded by the separate helper JVM,
 * so it must not depend on Minecraft, Fabric or Gson.
 */
public final class ErrorMessages {

    private ErrorMessages() {
    }

    public static String of(
            Throwable throwable
    ) {

        if (throwable == null) {

            return "Unknown error";
        }

        String message =
                throwable.getMessage();

        if (message == null
                || message.isBlank()) {

            return throwable
                    .getClass()
                    .getSimpleName();
        }

        return message;
    }
}
