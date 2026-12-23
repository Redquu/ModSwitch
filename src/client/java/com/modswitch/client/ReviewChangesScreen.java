package com.modswitch.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Final confirmation before the changes are queued.
 *
 * Two sections (disabled / enabled), one row per mod with its icon
 * and the reason it is changing, then the resulting totals.
 */
public final class ReviewChangesScreen extends Screen {

    private static final int PANEL_WIDTH = 440;
    private static final int LIST_TOP = 34;
    private static final int BUTTONS_MARGIN = 30;
    private static final int SUMMARY_GAP = 12;
    private static final int PADDING = 8;
    private static final int HEADER_HEIGHT = 20;
    private static final int ROW_HEIGHT = 28;
    private static final int ROW_GAP = 2;
    private static final int ICON_SIZE = 24;
    private static final int SCROLLBAR_WIDTH = 5;

    private static final int COLOR_DISABLE = 0xFFFF8A80;
    private static final int COLOR_ENABLE = 0xFF97C459;

    private final Screen parent;
    private final Runnable onConfirm;
    private final int finalEnabled;
    private final int finalDisabled;
    private final int alreadyDisabled;
    private final List<Item> items = new ArrayList<>();

    private double scrollAmount = 0.0;
    private int listX;
    private int listY;
    private int listWidth;
    private int listHeight;
    private int contentHeight;
    private int summaryY;
    private boolean draggingScrollbar = false;
    private double dragOffset = 0.0;

    private record Item(
            boolean header,
            String text,
            int color,
            ModFile mod,
            String tag,
            boolean dependency
    ) {
    }

    public ReviewChangesScreen(
            Screen parent,
            List<ChangePlan.Change> changes,
            Map<ModFile, ModFile> causes,
            int finalEnabled,
            int finalDisabled,
            Runnable onConfirm
    ) {

        super(
                Lang.tr(
                        "screen.modswitch.review_changes"
                )
        );

        this.parent = parent;
        this.onConfirm = onConfirm;
        this.finalEnabled = finalEnabled;
        this.finalDisabled = finalDisabled;

        List<ChangePlan.Change> disables =
                new ArrayList<>();

        List<ChangePlan.Change> enables =
                new ArrayList<>();

        for (ChangePlan.Change change : changes) {

            if (change == null
                    || change.mod() == null) {

                continue;
            }

            if (change.after() == ModState.DISABLED) {

                disables.add(
                        change
                );

            } else if (change.after() == ModState.ENABLED) {

                enables.add(
                        change
                );
            }
        }

        this.alreadyDisabled =
                Math.max(
                        0,
                        finalDisabled
                                - disables.size()
                );

        addSection(
                "screen.modswitch.review.will_disable",
                COLOR_DISABLE,
                disables,
                causes,
                "screen.modswitch.review.requires"
        );

        addSection(
                "screen.modswitch.review.will_enable",
                COLOR_ENABLE,
                enables,
                causes,
                "screen.modswitch.review.required_by"
        );
    }

    private void addSection(
            String titleKey,
            int color,
            List<ChangePlan.Change> section,
            Map<ModFile, ModFile> causes,
            String causeKey
    ) {

        if (section.isEmpty()) {

            return;
        }

        this.items.add(
                new Item(
                        true,
                        Lang.trs(
                                titleKey,
                                section.size()
                        ),
                        color,
                        null,
                        null,
                        false
                )
        );

        for (ChangePlan.Change change : section) {

            ModFile cause =
                    causes.get(
                            change.mod()
                    );

            String tag =
                    cause == null
                            ? Lang.trs(
                            "screen.modswitch.review.chosen"
                    )
                            : Lang.trs(
                            causeKey,
                            cause.getName()
                    );

            this.items.add(
                    new Item(
                            false,
                            null,
                            color,
                            change.mod(),
                            tag,
                            cause != null
                    )
            );
        }
    }

    /*
     * The "disabled earlier" line is only worth showing when it is
     * not zero.
     */
    private boolean showsEarlierLine() {

        return this.alreadyDisabled > 0;
    }

    private int summaryHeight() {

        return showsEarlierLine()
                ? 37
                : 25;
    }

    @Override
    protected void init() {

        int panelX =
                (this.width - PANEL_WIDTH) / 2;

        this.listX =
                panelX + PADDING;

        this.listY =
                LIST_TOP;

        this.listWidth =
                PANEL_WIDTH
                        - PADDING * 2
                        - SCROLLBAR_WIDTH
                        - 4;

        int total = 0;

        for (Item item : this.items) {

            total +=
                    item.header()
                            ? HEADER_HEIGHT
                            : ROW_HEIGHT + ROW_GAP;
        }

        this.contentHeight = total;

        int buttonsBottomY =
                this.height - BUTTONS_MARGIN;

        int maxListHeight =
                buttonsBottomY
                        - SUMMARY_GAP
                        - summaryHeight()
                        - SUMMARY_GAP
                        - LIST_TOP;

        /*
         * Short lists shrink to fit; long ones fill the screen and
         * scroll.
         */
        this.listHeight =
                Math.max(
                        ROW_HEIGHT,
                        Math.min(
                                this.contentHeight,
                                maxListHeight
                        )
                );

        /*
         * Summary and buttons stay near the bottom of the screen,
         * even when the list is short.
         */
        this.summaryY =
                buttonsBottomY
                        - SUMMARY_GAP
                        - summaryHeight();

        int buttonsY =
                buttonsBottomY;

        clampScroll();

        int buttonWidth =
                (PANEL_WIDTH - 8) / 2;

        this.addRenderableWidget(
                Button.builder(
                        Lang.tr(
                                "screen.modswitch.apply_changes"
                        ),
                        button ->
                                this.onConfirm.run()
                ).bounds(
                        panelX,
                        buttonsY,
                        buttonWidth,
                        20
                ).build()
        );

        this.addRenderableWidget(
                Button.builder(
                        CommonComponents.GUI_CANCEL,
                        button ->
                                onClose()
                ).bounds(
                        panelX
                                + buttonWidth
                                + 8,
                        buttonsY,
                        buttonWidth,
                        20
                ).build()
        );
    }

    @Override
    public void onClose() {

        if (this.minecraft != null) {

            this.minecraft.setScreen(
                    this.parent
            );
        }
    }

    private int getMaxScroll() {

        return Math.max(
                0,
                this.contentHeight
                        - this.listHeight
        );
    }

    private void clampScroll() {

        this.scrollAmount =
                Math.max(
                        0.0,
                        Math.min(
                                this.scrollAmount,
                                getMaxScroll()
                        )
                );
    }

    @Override
    public boolean mouseScrolled(
            double mouseX,
            double mouseY,
            double horizontalScroll,
            double verticalScroll
    ) {

        if (getMaxScroll() > 0) {

            this.scrollAmount -=
                    verticalScroll * 24.0;

            clampScroll();

            return true;
        }

        return super.mouseScrolled(
                mouseX,
                mouseY,
                horizontalScroll,
                verticalScroll
        );
    }

    @Override
    public void render(
            GuiGraphics guiGraphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {

        super.render(
                guiGraphics,
                mouseX,
                mouseY,
                partialTick
        );

        guiGraphics.drawCenteredString(
                this.font,
                this.title,
                this.width / 2,
                14,
                0xFFFFFFFF
        );

        int panelX =
                (this.width - PANEL_WIDTH) / 2;

        guiGraphics.fill(
                panelX,
                this.listY - 4,
                panelX + PANEL_WIDTH,
                this.listY
                        + this.listHeight
                        + 4,
                0xE0101010
        );

        guiGraphics.enableScissor(
                this.listX,
                this.listY,
                this.listX + this.listWidth,
                this.listY + this.listHeight
        );

        renderItems(
                guiGraphics
        );

        guiGraphics.disableScissor();

        renderScrollbar(
                guiGraphics,
                mouseX,
                mouseY
        );

        renderSummary(
                guiGraphics
        );
    }

    /*
     * ============================================================
     * SCROLLBAR (drawn, clickable and draggable)
     * ============================================================
     */

    private int scrollbarX() {

        return this.listX
                + this.listWidth
                + 4;
    }

    private int thumbHeight() {

        return Math.max(
                24,
                (int) (
                        (double) this.listHeight
                                * this.listHeight
                                / this.contentHeight
                )
        );
    }

    private int thumbTravel() {

        return Math.max(
                1,
                this.listHeight
                        - thumbHeight()
        );
    }

    private int thumbY() {

        int max =
                getMaxScroll();

        if (max <= 0) {

            return this.listY;
        }

        return this.listY
                + (int) (
                thumbTravel()
                        * this.scrollAmount
                        / max
        );
    }

    private boolean isOverScrollbar(
            double mouseX,
            double mouseY
    ) {

        /*
         * A little wider than the drawn bar so it is easy to hit.
         */
        return getMaxScroll() > 0
                && mouseX >= scrollbarX() - 3
                && mouseX <= scrollbarX()
                + SCROLLBAR_WIDTH + 3
                && mouseY >= this.listY
                && mouseY <= this.listY
                + this.listHeight;
    }

    private void scrollToThumbTop(
            double thumbTop
    ) {

        double fraction =
                (thumbTop - this.listY)
                        / thumbTravel();

        this.scrollAmount =
                fraction * getMaxScroll();

        clampScroll();
    }

    @Override
    public boolean mouseClicked(
            MouseButtonEvent event,
            boolean doubleClick
    ) {

        if (event.button() == 0
                && isOverScrollbar(
                event.x(),
                event.y()
        )) {

            int thumbTop =
                    thumbY();

            boolean onThumb =
                    event.y() >= thumbTop
                            && event.y() <= thumbTop
                            + thumbHeight();

            if (onThumb) {

                this.dragOffset =
                        event.y() - thumbTop;

            } else {

                /*
                 * Click on the track: jump there with the thumb
                 * centred on the cursor, then keep dragging.
                 */
                this.dragOffset =
                        thumbHeight() / 2.0;

                scrollToThumbTop(
                        event.y() - this.dragOffset
                );
            }

            this.draggingScrollbar = true;

            return true;
        }

        return super.mouseClicked(
                event,
                doubleClick
        );
    }

    @Override
    public boolean mouseDragged(
            MouseButtonEvent event,
            double dragX,
            double dragY
    ) {

        if (this.draggingScrollbar) {

            scrollToThumbTop(
                    event.y() - this.dragOffset
            );

            return true;
        }

        return super.mouseDragged(
                event,
                dragX,
                dragY
        );
    }

    @Override
    public boolean mouseReleased(
            MouseButtonEvent event
    ) {

        if (this.draggingScrollbar) {

            this.draggingScrollbar = false;

            return true;
        }

        return super.mouseReleased(
                event
        );
    }

    private void renderScrollbar(
            GuiGraphics guiGraphics,
            int mouseX,
            int mouseY
    ) {

        if (getMaxScroll() <= 0) {

            return;
        }

        int x =
                scrollbarX();

        int thumbTop =
                thumbY();

        boolean active =
                this.draggingScrollbar
                        || isOverScrollbar(
                        mouseX,
                        mouseY
                );

        guiGraphics.fill(
                x,
                this.listY,
                x + SCROLLBAR_WIDTH,
                this.listY + this.listHeight,
                0xFF151515
        );

        guiGraphics.fill(
                x,
                thumbTop,
                x + SCROLLBAR_WIDTH,
                thumbTop + thumbHeight(),
                active
                        ? 0xFFAAAAAA
                        : 0xFF777777
        );
    }

    private void renderItems(
            GuiGraphics guiGraphics
    ) {

        int y =
                this.listY
                        - (int) this.scrollAmount;

        for (Item item : this.items) {

            int height =
                    item.header()
                            ? HEADER_HEIGHT
                            : ROW_HEIGHT;

            int pitch =
                    item.header()
                            ? HEADER_HEIGHT
                            : ROW_HEIGHT + ROW_GAP;

            boolean visible =
                    y + height > this.listY
                            && y < this.listY + this.listHeight;

            if (visible) {

                if (item.header()) {

                    renderHeader(
                            guiGraphics,
                            item,
                            y
                    );

                } else {

                    renderRow(
                            guiGraphics,
                            item,
                            y
                    );
                }
            }

            y += pitch;
        }
    }

    private void renderHeader(
            GuiGraphics guiGraphics,
            Item item,
            int y
    ) {

        guiGraphics.fill(
                this.listX + 2,
                y + 6,
                this.listX + 10,
                y + 14,
                item.color()
        );

        guiGraphics.drawString(
                this.font,
                Component.literal(
                        item.text()
                ),
                this.listX + 16,
                y + 6,
                item.color()
        );
    }

    private void renderRow(
            GuiGraphics guiGraphics,
            Item item,
            int y
    ) {

        int right =
                this.listX + this.listWidth;

        guiGraphics.fill(
                this.listX,
                y,
                right,
                y + ROW_HEIGHT,
                0xFF252525
        );

        ModIconRenderer.draw(
                guiGraphics,
                item.mod(),
                this.listX + 4,
                y + (ROW_HEIGHT - ICON_SIZE) / 2,
                ICON_SIZE
        );

        String tag =
                item.tag();

        int tagWidth =
                this.font.width(
                        tag
                ) + 10;

        int tagMax =
                this.listWidth / 2;

        if (tagWidth > tagMax) {

            tag =
                    this.font.plainSubstrByWidth(
                            tag,
                            tagMax
                                    - 10
                                    - this.font.width(
                                    "..."
                            )
                    )
                            + "...";

            tagWidth =
                    this.font.width(
                            tag
                    ) + 10;
        }

        int tagX =
                right
                        - tagWidth
                        - 6;

        guiGraphics.fill(
                tagX,
                y + 8,
                tagX + tagWidth,
                y + 20,
                item.dependency()
                        ? 0xFF6B4A12
                        : 0xFF1F4E79
        );

        guiGraphics.drawString(
                this.font,
                Component.literal(
                        tag
                ),
                tagX + 5,
                y + 10,
                item.dependency()
                        ? 0xFFFAC775
                        : 0xFFB5D4F4
        );

        int textX =
                this.listX
                        + 4
                        + ICON_SIZE
                        + 8;

        int textWidth =
                Math.max(
                        20,
                        tagX
                                - textX
                                - 8
                );

        String name =
                this.font.plainSubstrByWidth(
                        mod(item).getName(),
                        textWidth
                );

        guiGraphics.drawString(
                this.font,
                Component.literal(
                        name
                ),
                textX,
                y + 5,
                0xFFFFFFFF
        );

        guiGraphics.drawString(
                this.font,
                Component.literal(
                        this.font.plainSubstrByWidth(
                                mod(item).getVersion(),
                                textWidth
                        )
                ),
                textX,
                y + 16,
                0xFF888888
        );
    }

    private static ModFile mod(
            Item item
    ) {

        return item.mod();
    }

    private void renderSummary(
            GuiGraphics guiGraphics
    ) {

        int centerX =
                this.width / 2;

        int y =
                this.summaryY;

        guiGraphics.drawCenteredString(
                this.font,
                Lang.tr(
                        "screen.modswitch.review.after_restart",
                        this.finalEnabled,
                        this.finalDisabled
                ),
                centerX,
                y,
                0xFFFFFFFF
        );

        int next =
                y + 16;

        if (showsEarlierLine()) {

            guiGraphics.drawCenteredString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.review.already_disabled",
                            this.alreadyDisabled
                    ),
                    centerX,
                    y + 12,
                    0xFF888888
            );

            next =
                    y + 28;
        }

        guiGraphics.drawCenteredString(
                this.font,
                Lang.tr(
                        "screen.modswitch.preview.files_after_close"
                ),
                centerX,
                next,
                0xFFFAC775
        );
    }
}
