package com.modswitch.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

/**
 * Draws a mod icon (or a letter fallback) in a square box.
 *
 * Shared by the main list and the review screen so the logic
 * exists once.
 */
public final class ModIconRenderer {

    private ModIconRenderer() {
    }

    public static void draw(
            GuiGraphics guiGraphics,
            ModFile mod,
            int boxX,
            int boxY,
            int size
    ) {

        guiGraphics.fill(
                boxX,
                boxY,
                boxX + size,
                boxY + size,
                0xFF151515
        );

        ModIconCache.IconTexture icon =
                ModIconCache.get(
                        mod
                );

        if (icon == null
                || icon.width() <= 0
                || icon.height() <= 0) {

            drawFallback(
                    guiGraphics,
                    mod,
                    boxX,
                    boxY,
                    size
            );

            return;
        }

        int sourceWidth =
                icon.width();

        int sourceHeight =
                icon.height();

        float scale =
                Math.min(
                        (float) size
                                / sourceWidth,
                        (float) size
                                / sourceHeight
                );

        int drawWidth =
                Math.max(
                        1,
                        Math.round(
                                sourceWidth
                                        * scale
                        )
                );

        int drawHeight =
                Math.max(
                        1,
                        Math.round(
                                sourceHeight
                                        * scale
                        )
                );

        int drawX =
                boxX
                        + (
                        size
                                - drawWidth
                ) / 2;

        int drawY =
                boxY
                        + (
                        size
                                - drawHeight
                ) / 2;

        guiGraphics.blit(
                RenderPipelines.GUI_TEXTURED,
                icon.id(),
                drawX,
                drawY,
                0.0F,
                0.0F,
                drawWidth,
                drawHeight,
                sourceWidth,
                sourceHeight,
                sourceWidth,
                sourceHeight
        );
    }

    private static void drawFallback(
            GuiGraphics guiGraphics,
            ModFile mod,
            int boxX,
            int boxY,
            int size
    ) {

        String letter =
                "?";

        String name =
                mod == null
                        ? null
                        : mod.getName();

        if (name != null
                && !name.isBlank()) {

            letter =
                    name.substring(
                            0,
                            1
                    ).toUpperCase();
        }

        guiGraphics.drawCenteredString(
                Minecraft.getInstance().font,
                Component.literal(
                        letter
                ),
                boxX
                        + size / 2,
                boxY
                        + (size - 9) / 2,
                0xFFFFFFFF
        );
    }
}
