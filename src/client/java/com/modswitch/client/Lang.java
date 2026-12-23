package com.modswitch.client;

import net.minecraft.network.chat.Component;

/**
 * Translation shortcuts shared by every screen and by validation logic,
 * so user-facing text follows the player's language.
 */
public final class Lang {

    private Lang() {
    }

    public static Component tr(
            String key,
            Object... args
    ) {

        return Component.translatable(
                key,
                args
        );
    }

    public static String trs(
            String key,
            Object... args
    ) {

        return tr(
                key,
                args
        ).getString();
    }
}
