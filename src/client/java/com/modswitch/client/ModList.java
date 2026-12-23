package com.modswitch.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

public class ModList extends ObjectSelectionList<ModList.Entry> {

    private static final int ITEM_HEIGHT = 48;
    private static final int ICON_SIZE = 32;

    private final Consumer<ModFile> onModClicked;

    public ModList(
            Minecraft minecraft,
            int width,
            int height,
            int top,
            Consumer<ModFile> onModClicked
    ) {
        super(
                minecraft,
                width,
                height,
                top,
                ITEM_HEIGHT
        );

        this.onModClicked = onModClicked;
    }

    public void addMod(
            ModFile mod
    ) {

        if (mod == null) {
            return;
        }

        Entry entry =
                new Entry(
                        mod
                );

        this.addEntry(
                entry
        );

        /*
         * Automatically select the first mod.
         *
         * This guarantees that when ModSwitch opens,
         * the left list already has a visible selection
         * matching the details shown on the right.
         */
        if (this.getSelected() == null) {

            this.setSelected(
                    entry
            );
        }
    }

    /*
     * Convenience method for explicitly selecting a mod.
     *
     * ModSwitchConfigScreen can use this after rebuilding
     * the list or restoring a previously selected mod.
     */
    public void selectMod(
            ModFile mod
    ) {

        if (mod == null) {
            return;
        }

        for (Entry entry :
                this.children()) {

            if (entry.getMod() == mod
                    || entry.getMod()
                    .getId()
                    .equals(
                            mod.getId()
                    )) {

                this.setSelected(
                        entry
                );

                return;
            }
        }
    }

    /*
     * Disable Minecraft's default selection rendering.
     *
     * We draw our own selection border inside renderContent().
     */
    @Override
    protected void renderSelection(
            GuiGraphics guiGraphics,
            Entry entry,
            int backgroundColor
    ) {
        // Intentionally empty.
    }

    public class Entry
            extends ObjectSelectionList.Entry<Entry> {

        private final ModFile mod;

        public Entry(
                ModFile mod
        ) {
            this.mod = mod;
        }

        public ModFile getMod() {
            return this.mod;
        }

        @Override
        public void renderContent(
                GuiGraphics guiGraphics,
                int mouseX,
                int mouseY,
                boolean hovered,
                float partialTick
        ) {

            int x =
                    this.getX();

            int y =
                    this.getY();

            int width =
                    this.getWidth();

            int height =
                    this.getHeight();

            int cardBottom =
                    y + height - 2;

            boolean selected =
                    ModList.this.getSelected() == this;

            int backgroundColor;

            if (selected) {

                backgroundColor =
                        0xFF383838;

            } else if (hovered) {

                backgroundColor =
                        0xFF2D2D2D;

            } else {

                backgroundColor =
                        0xFF202020;
            }

            /*
             * Card background.
             */
            guiGraphics.fill(
                    x,
                    y,
                    x + width,
                    cardBottom,
                    backgroundColor
            );

            /*
             * Selection border.
             *
             * Exactly 1 pixel on every side.
             */
            if (selected) {

                int borderColor =
                        0xFFFFFFFF;

                /*
                 * Top.
                 */
                guiGraphics.fill(
                        x,
                        y,
                        x + width,
                        y + 1,
                        borderColor
                );

                /*
                 * Bottom.
                 */
                guiGraphics.fill(
                        x,
                        cardBottom - 1,
                        x + width,
                        cardBottom,
                        borderColor
                );

                /*
                 * Left.
                 */
                guiGraphics.fill(
                        x,
                        y,
                        x + 1,
                        cardBottom,
                        borderColor
                );

                /*
                 * Right.
                 */
                guiGraphics.fill(
                        x + width - 1,
                        y,
                        x + width,
                        cardBottom,
                        borderColor
                );
            }

            /*
             * Keep all card contents inside the card.
             */
            guiGraphics.enableScissor(
                    x,
                    y,
                    x + width,
                    cardBottom
            );

            /*
             * ====================================================
             * ICON
             * ====================================================
             */

            int iconBoxX =
                    x + 8;

            int iconBoxY =
                    y + (
                            height
                                    - ICON_SIZE
                    ) / 2;

            ModIconRenderer.draw(
                    guiGraphics,
                    this.mod,
                    iconBoxX,
                    iconBoxY,
                    ICON_SIZE
            );

            /*
             * ====================================================
             * TEXT AREA
             * ====================================================
             */

            int textX =
                    iconBoxX
                            + ICON_SIZE
                            + 10;

            int textWidth =
                    Math.max(
                            20,
                            width
                                    - (
                                    textX - x
                            )
                                    - 10
                    );

            /*
             * Name.
             *
             * This is mod metadata, not a ModSwitch UI string,
             * so it intentionally remains literal.
             */
            String name =
                    truncateToWidth(
                            this.mod.getName(),
                            textWidth
                    );

            guiGraphics.drawString(
                    Minecraft.getInstance().font,
                    Component.literal(
                            name
                    ),
                    textX,
                    y + 7,
                    0xFFFFFFFF
            );

            /*
             * ID + version.
             *
             * These values come directly from the mod metadata.
             */
            String info =
                    truncateToWidth(
                            this.mod.getId()
                                    + "  •  "
                                    + this.mod.getVersion(),
                            textWidth
                    );

            guiGraphics.drawString(
                    Minecraft.getInstance().font,
                    Component.literal(
                            info
                    ),
                    textX,
                    y + 20,
                    0xFF999999
            );

            /*
             * Description.
             *
             * This is also mod-provided metadata.
             */
            String description =
                    this.mod.getDescription().isBlank()
                            ? this.mod.getFileName()
                            : this.mod.getDescription();

            String preview =
                    truncateToWidth(
                            description,
                            textWidth
                    );

            guiGraphics.drawString(
                    Minecraft.getInstance().font,
                    Component.literal(
                            preview
                    ),
                    textX,
                    y + 32,
                    0xFF777777
            );

            guiGraphics.disableScissor();
        }

        /*
         * ========================================================
         * TEXT HELPERS
         * ========================================================
         */

        private String truncateToWidth(
                String text,
                int maxWidth
        ) {

            if (text == null
                    || text.isEmpty()) {

                return "";
            }

            Minecraft minecraft =
                    Minecraft.getInstance();

            if (minecraft.font.width(
                    text
            ) <= maxWidth) {

                return text;
            }

            int ellipsisWidth =
                    minecraft.font.width(
                            "..."
                    );

            int availableWidth =
                    Math.max(
                            1,
                            maxWidth - ellipsisWidth
                    );

            String shortened =
                    minecraft.font.plainSubstrByWidth(
                            text,
                            availableWidth
                    );

            return shortened
                    + "...";
        }

        /*
         * ========================================================
         * MOUSE
         * ========================================================
         */

        @Override
        public boolean mouseClicked(
                MouseButtonEvent event,
                boolean doubleClick
        ) {

            if (event.button() == 0
                    && this.isMouseOver(
                    event.x(),
                    event.y()
            )) {

                /*
                 * Update Minecraft's actual list selection first.
                 */
                ModList.this.setSelected(
                        this
                );

                /*
                 * Then notify ModSwitchConfigScreen so the details
                 * panel follows the selected entry.
                 */
                ModList.this.onModClicked
                        .accept(
                                this.mod
                        );

                return true;
            }

            return super.mouseClicked(
                    event,
                    doubleClick
            );
        }

        @Override
        public Component getNarration() {

            return Component.translatable(
                    "screen.modswitch.mod_list.narration",
                    this.mod.getName(),
                    this.mod.getVersion()
            );
        }
    }
}