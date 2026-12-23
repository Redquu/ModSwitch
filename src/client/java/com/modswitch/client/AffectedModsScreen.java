package com.modswitch.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AffectedModsScreen extends Screen {

    private static final int PANEL_WIDTH = 420;

    private static final int PANEL_TOP = 58;
    private static final int PANEL_BOTTOM = 52;

    private static final int LIST_PADDING = 10;

    private static final int ROW_HEIGHT = 38;
    private static final int ROW_GAP = 4;
    private static final int ROW_PITCH =
            ROW_HEIGHT + ROW_GAP;

    private static final int SCROLLBAR_WIDTH = 5;
    private static final int SCROLLBAR_GAP = 5;

    private final Screen parent;
    private final ModFile rootMod;
    private final ChangeManager changeManager;

    private final List<ModFile> affectedMods;

    private final Map<ModFile, Boolean> selected =
            new HashMap<>();

    private double scrollAmount = 0.0;

    private int listX;
    private int listY;
    private int listWidth;
    private int listHeight;

    private int contentHeight;

    private boolean selectionValid = true;

    private List<String> selectionErrors =
            List.of();

    private Button continueButton;

    public AffectedModsScreen(
            Screen parent,
            ModFile rootMod,
            ChangeManager changeManager,
            List<ModFile> affectedMods
    ) {
        super(
                Lang.tr(
                        "screen.modswitch.affected.title"
                )
        );

        this.parent = parent;
        this.rootMod = rootMod;
        this.changeManager = changeManager;

        this.affectedMods =
                List.copyOf(
                        affectedMods
                );

        /*
         * Safe default:
         * every affected mod starts selected.
         */
        for (ModFile mod :
                this.affectedMods) {

            this.selected.put(
                    mod,
                    true
            );
        }

        rebuildContentHeight();
    }

    @Override
    protected void init() {

        int panelX =
                (this.width - PANEL_WIDTH) / 2;

        int panelY =
                PANEL_TOP;

        this.listX =
                panelX + LIST_PADDING;

        /*
         * Keep the list close to the root card.
         *
         * Root card:
         * panelY + 12 -> panelY + 44
         *
         * List:
         * panelY + 48
         */
        this.listY =
                PANEL_TOP + 48;

        int bottomReserved = 65;

        this.listWidth =
                PANEL_WIDTH
                        - LIST_PADDING * 2
                        - SCROLLBAR_WIDTH
                        - SCROLLBAR_GAP;

        this.listHeight =
                Math.max(
                        ROW_HEIGHT,
                        this.height
                                - this.listY
                                - bottomReserved
                );

        rebuildContentHeight();
        clampScroll();
        validateSelection();

        /*
         * Back
         */
        this.addRenderableWidget(
                Button.builder(
                        CommonComponents.GUI_BACK,
                        button ->
                                this.minecraft
                                        .setScreen(
                                                this.parent
                                        )
                ).bounds(
                        panelX,
                        this.height - 34,
                        150,
                        20
                ).build()
        );

        /*
         * Continue
         */
        this.continueButton =
                Button.builder(
                        Lang.tr(
                                "screen.modswitch.continue"
                        ),
                        button ->
                                continueSelection()
                ).bounds(
                        panelX
                                + PANEL_WIDTH
                                - 150,
                        this.height - 34,
                        150,
                        20
                ).build();

        this.continueButton.active =
                this.selectionValid;

        this.addRenderableWidget(
                this.continueButton
        );
    }

    /*
     * ============================================================
     * SELECTION
     * ============================================================
     */

    private boolean isSelected(
            ModFile mod
    ) {

        return selected.getOrDefault(
                mod,
                false
        );
    }

    private void setSelected(
            ModFile mod,
            boolean value
    ) {

        selected.put(
                mod,
                value
        );

        validateSelection();
    }

    private void toggle(
            ModFile mod
    ) {

        setSelected(
                mod,
                !isSelected(mod)
        );
    }

    private List<ModFile> getSelectedMods() {

        List<ModFile> result =
                new ArrayList<>();

        /*
         * Root is always disabled.
         */
        result.add(
                rootMod
        );

        for (ModFile mod :
                affectedMods) {

            if (isSelected(mod)
                    && !result.contains(mod)) {

                result.add(
                        mod
                );
            }
        }

        return List.copyOf(
                result
        );
    }

    /*
     * ============================================================
     * VALIDATION
     * ============================================================
     */

    private void validateSelection() {

        List<ModFile> selectedMods =
                getSelectedMods();

        ChangePlan.SelectionValidationResult validation =
                changeManager
                        .validateDisableSelection(
                                rootMod,
                                selectedMods.stream()
                                        .filter(
                                                mod ->
                                                        mod != rootMod
                                        )
                                        .toList()
                        );

        this.selectionValid =
                validation.valid();

        this.selectionErrors =
                validation.errors();

        if (this.continueButton != null) {

            this.continueButton.active =
                    this.selectionValid;
        }
    }

    /*
     * ============================================================
     * CONTINUE
     * ============================================================
     */

    private void continueSelection() {

        validateSelection();

        if (!this.selectionValid) {

            showValidationError();

            return;
        }

        List<ModFile> selectedMods =
                getSelectedMods();

        this.changeManager
                .requestDisableChain(
                        selectedMods
                );

        /*
         * Return to the ModSwitch config screen.
         */
        this.minecraft.setScreen(
                this.parent
        );
    }

    private void showValidationError() {

        StringBuilder message =
                new StringBuilder();

        if (selectionErrors.isEmpty()) {

            message.append(
                    Lang.trs(
                            "screen.modswitch.selection.unsafe"
                    )
            );

        } else {

            message.append(
                    Lang.trs(
                            "screen.modswitch.selection.cannot_continue"
                    )
            );

            for (String error :
                    selectionErrors) {

                message.append(
                        Lang.trs(
                                "screen.modswitch.bullet",
                                error
                        )
                );
            }
        }

        this.minecraft.setScreen(
                new ConfirmScreen(
                        ignored ->
                                this.minecraft
                                        .setScreen(
                                                this
                                        ),

                        Lang.tr(
                                "screen.modswitch.selection.invalid"
                        ),

                        Component.literal(
                                message.toString()
                        ),

                        CommonComponents.GUI_OK,
                        CommonComponents.GUI_OK
                )
        );
    }

    /*
     * ============================================================
     * CONTENT / SCROLL
     * ============================================================
     */

    private void rebuildContentHeight() {

        if (this.affectedMods.isEmpty()) {

            this.contentHeight = 0;

            return;
        }

        this.contentHeight =
                this.affectedMods.size()
                        * ROW_PITCH
                        - ROW_GAP;

        clampScroll();
    }

    private int getMaxScroll() {

        return Math.max(
                0,
                this.contentHeight
                        - this.listHeight
        );
    }

    private void clampScroll() {

        int maxScroll =
                getMaxScroll();

        this.scrollAmount =
                Math.max(
                        0.0,
                        Math.min(
                                this.scrollAmount,
                                maxScroll
                        )
                );
    }

    /*
     * ============================================================
     * MOUSE
     * ============================================================
     */

    @Override
    public boolean mouseClicked(
            MouseButtonEvent event,
            boolean doubleClick
    ) {

        if (event.button() == 0) {

            if (event.x() >= this.listX
                    && event.x()
                    <= this.listX + this.listWidth
                    && event.y() >= this.listY
                    && event.y()
                    <= this.listY + this.listHeight) {

                double localY =
                        event.y()
                                - this.listY
                                + this.scrollAmount;

                int index =
                        (int) (
                                localY
                                        / ROW_PITCH
                        );

                if (index >= 0
                        && index < this.affectedMods.size()) {

                    int rowOffset =
                            (int) (
                                    localY
                                            - (
                                            index
                                                    * ROW_PITCH
                                    )
                            );

                    /*
                     * Clicks inside the gap between cards
                     * do nothing.
                     */
                    if (rowOffset
                            >= ROW_HEIGHT) {

                        return true;
                    }

                    ModFile mod =
                            this.affectedMods.get(
                                    index
                            );

                    toggle(mod);

                    return true;
                }
            }
        }

        return super.mouseClicked(
                event,
                doubleClick
        );
    }

    @Override
    public boolean mouseScrolled(
            double mouseX,
            double mouseY,
            double horizontalScroll,
            double verticalScroll
    ) {

        /*
         * Scroll only inside the affected-mod list.
         */
        if (mouseX >= this.listX
                && mouseX
                <= this.listX + this.listWidth
                && mouseY >= this.listY
                && mouseY
                <= this.listY + this.listHeight) {

            if (this.contentHeight
                    > this.listHeight) {

                this.scrollAmount -=
                        verticalScroll
                                * ROW_PITCH
                                * 0.75;

                clampScroll();

                return true;
            }
        }

        return super.mouseScrolled(
                mouseX,
                mouseY,
                horizontalScroll,
                verticalScroll
        );
    }

    /*
     * ============================================================
     * RENDER
     * ============================================================
     */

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

        renderMainPanel(
                guiGraphics,
                mouseX,
                mouseY
        );
    }

    private void renderMainPanel(
            GuiGraphics guiGraphics,
            int mouseX,
            int mouseY
    ) {

        int panelX =
                (this.width - PANEL_WIDTH) / 2;

        int panelY =
                PANEL_TOP;

        int panelHeight =
                this.height
                        - PANEL_TOP
                        - PANEL_BOTTOM;

        /*
         * ========================================================
         * MAIN PANEL
         * ========================================================
         */

        guiGraphics.fill(
                panelX,
                panelY,
                panelX + PANEL_WIDTH,
                panelY + panelHeight,
                0xFF1B1B1B
        );

        /*
         * Border
         */
        guiGraphics.fill(
                panelX,
                panelY,
                panelX + PANEL_WIDTH,
                panelY + 1,
                0xFF3A3A3A
        );

        guiGraphics.fill(
                panelX,
                panelY,
                panelX + 1,
                panelY + panelHeight,
                0xFF3A3A3A
        );

        guiGraphics.fill(
                panelX + PANEL_WIDTH - 1,
                panelY,
                panelX + PANEL_WIDTH,
                panelY + panelHeight,
                0xFF3A3A3A
        );

        guiGraphics.fill(
                panelX,
                panelY + panelHeight - 1,
                panelX + PANEL_WIDTH,
                panelY + panelHeight,
                0xFF3A3A3A
        );

        /*
         * ========================================================
         * HEADER
         * ========================================================
         */

        guiGraphics.drawCenteredString(
                this.font,
                Lang.tr(
                        "screen.modswitch.affected.disable",
                        rootMod.getName()
                ),
                this.width / 2,
                18,
                0xFFFFFFFF
        );

        guiGraphics.drawCenteredString(
                this.font,
                Lang.tr(
                        "screen.modswitch.affected.subtitle"
                ),
                this.width / 2,
                38,
                0xFFAAAAAA
        );

        /*
         * ========================================================
         * ROOT MOD CARD
         * ========================================================
         */

        int rootX =
                this.listX;

        int rootY =
                panelY + 12;

        int rootWidth =
                this.listWidth;

        int rootHeight = 32;

        guiGraphics.fill(
                rootX,
                rootY,
                rootX + rootWidth,
                rootY + rootHeight,
                0xFF303030
        );

        /*
         * Root card border.
         */
        guiGraphics.fill(
                rootX,
                rootY,
                rootX + rootWidth,
                rootY + 1,
                0xFF3A3A3A
        );

        guiGraphics.fill(
                rootX,
                rootY + rootHeight - 1,
                rootX + rootWidth,
                rootY + rootHeight,
                0xFF3A3A3A
        );

        guiGraphics.drawString(
                this.font,
                Lang.tr(
                        "screen.modswitch.affected.root",
                        rootMod.getName()
                ),
                rootX + 12,
                rootY + 10,
                0xFFFFFFFF
        );

        /*
         * ========================================================
         * SCROLLING LIST
         * ========================================================
         */

        guiGraphics.enableScissor(
                this.listX,
                this.listY,
                this.listX + this.listWidth,
                this.listY + this.listHeight
        );

        renderRows(
                guiGraphics,
                mouseX,
                mouseY
        );

        guiGraphics.disableScissor();

        /*
         * ========================================================
         * SCROLLBAR
         * ========================================================
         */

        renderScrollbar(
                guiGraphics
        );

        /*
         * ========================================================
         * SUMMARY
         * ========================================================
         */

        renderSelectionSummary(
                guiGraphics,
                panelX
        );
    }

    private void renderRows(
            GuiGraphics guiGraphics,
            int mouseX,
            int mouseY
    ) {

        if (this.affectedMods.isEmpty()) {

            guiGraphics.drawCenteredString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.affected.none"
                    ),
                    this.listX
                            + this.listWidth / 2,
                    this.listY + 10,
                    0xFFAAAAAA
            );

            return;
        }

        int firstRow =
                Math.max(
                        0,
                        (int) (
                                this.scrollAmount
                                        / ROW_PITCH
                        ) - 1
                );

        int visibleRows =
                this.listHeight
                        / ROW_PITCH
                        + 3;

        int lastRow =
                Math.min(
                        this.affectedMods.size(),
                        firstRow
                                + visibleRows
                );

        for (int index = firstRow;
             index < lastRow;
             index++) {

            ModFile mod =
                    this.affectedMods.get(
                            index
                    );

            int rowY =
                    this.listY
                            + index
                            * ROW_PITCH
                            - (int)
                            this.scrollAmount;

            renderRow(
                    guiGraphics,
                    mod,
                    rowY,
                    mouseX,
                    mouseY
            );
        }
    }

    private void renderRow(
            GuiGraphics guiGraphics,
            ModFile mod,
            int y,
            int mouseX,
            int mouseY
    ) {

        boolean isSelected =
                isSelected(mod);

        boolean hovered =
                mouseX >= this.listX
                        && mouseX
                        <= this.listX + this.listWidth
                        && mouseY >= y
                        && mouseY
                        <= y + ROW_HEIGHT;

        int background;

        if (hovered) {

            background =
                    isSelected
                            ? 0xFF464646
                            : 0xFF383838;

        } else {

            background =
                    isSelected
                            ? 0xFF343434
                            : 0xFF252525;
        }

        /*
         * Card.
         */
        guiGraphics.fill(
                this.listX,
                y,
                this.listX + this.listWidth,
                y + ROW_HEIGHT,
                background
        );

        /*
         * Very subtle selected outline.
         */
        if (isSelected) {

            guiGraphics.fill(
                    this.listX,
                    y,
                    this.listX + this.listWidth,
                    y + 1,
                    0xFF4A4A4A
            );
        }

        /*
         * Checkbox.
         */
        int checkboxX =
                this.listX + 10;

        int checkboxY =
                y + 9;

        guiGraphics.fill(
                checkboxX,
                checkboxY,
                checkboxX + 15,
                checkboxY + 15,
                0xFF111111
        );

        if (isSelected) {

            guiGraphics.fill(
                    checkboxX,
                    checkboxY,
                    checkboxX + 15,
                    checkboxY + 1,
                    0xFFFFFFFF
            );

            guiGraphics.fill(
                    checkboxX,
                    checkboxY + 14,
                    checkboxX + 15,
                    checkboxY + 15,
                    0xFFFFFFFF
            );

            guiGraphics.fill(
                    checkboxX,
                    checkboxY,
                    checkboxX + 1,
                    checkboxY + 15,
                    0xFFFFFFFF
            );

            guiGraphics.fill(
                    checkboxX + 14,
                    checkboxY,
                    checkboxX + 15,
                    checkboxY + 15,
                    0xFFFFFFFF
            );

            guiGraphics.fill(
                    checkboxX + 4,
                    checkboxY + 4,
                    checkboxX + 11,
                    checkboxY + 11,
                    0xFFFFFFFF
            );
        }

        /*
         * Name.
         */
        guiGraphics.drawString(
                this.font,
                Component.literal(
                        truncate(
                                mod.getName(),
                                34
                        )
                ),
                this.listX + 34,
                y + 5,
                0xFFFFFFFF
        );

        /*
         * ID.
         */
        guiGraphics.drawString(
                this.font,
                Component.literal(
                        truncate(
                                mod.getId(),
                                38
                        )
                ),
                this.listX + 34,
                y + 19,
                0xFF888888
        );

        /*
         * Action label.
         */
        guiGraphics.drawString(
                this.font,
                Lang.tr(
                        "screen.modswitch.disable"
                ),
                this.listX
                        + this.listWidth
                        - 55,
                y + 12,
                0xFFAAAAAA
        );
    }

    private void renderScrollbar(
            GuiGraphics guiGraphics
    ) {

        if (this.contentHeight
                <= this.listHeight) {

            return;
        }

        int scrollbarX =
                this.listX
                        + this.listWidth
                        + SCROLLBAR_GAP;

        int trackHeight =
                this.listHeight;

        int thumbHeight =
                Math.max(
                        28,
                        (int) (
                                trackHeight
                                        * (
                                        (double)
                                                this.listHeight
                                                / this.contentHeight
                                )
                        )
                );

        int maxScroll =
                getMaxScroll();

        int travel =
                trackHeight
                        - thumbHeight;

        int thumbY =
                this.listY
                        + (
                        maxScroll == 0
                                ? 0
                                : (int) (
                                travel
                                        * (
                                        this.scrollAmount
                                                / maxScroll
                                )
                        )
                );

        /*
         * Track.
         */
        guiGraphics.fill(
                scrollbarX,
                this.listY,
                scrollbarX + SCROLLBAR_WIDTH,
                this.listY + trackHeight,
                0xFF151515
        );

        /*
         * Thumb.
         */
        guiGraphics.fill(
                scrollbarX,
                thumbY,
                scrollbarX + SCROLLBAR_WIDTH,
                thumbY + thumbHeight,
                0xFF777777
        );
    }

    private void renderSelectionSummary(
            GuiGraphics guiGraphics,
            int panelX
    ) {

        int selectedCount =
                0;

        for (ModFile mod :
                this.affectedMods) {

            if (isSelected(mod)) {
                selectedCount++;
            }
        }

        guiGraphics.drawString(
                this.font,
                Lang.tr(
                        "screen.modswitch.selection.affected",
                        selectedCount,
                        this.affectedMods.size()
                ),
                panelX + 10,
                this.height - 49,
                this.selectionValid
                        ? 0xFFAAAAAA
                        : 0xFFFF6666
        );

        if (!this.selectionValid
                && !this.selectionErrors.isEmpty()) {

            guiGraphics.drawString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.warning",
                            truncate(
                                    this.selectionErrors.getFirst(),
                                    52
                            )
                    ),
                    panelX + 175,
                    this.height - 49,
                    0xFFFF6666
            );
        }
    }

    private String truncate(
            String text,
            int maxCharacters
    ) {

        if (text == null) {
            return "";
        }

        if (text.length()
                <= maxCharacters) {

            return text;
        }

        if (maxCharacters <= 3) {

            return text.substring(
                    0,
                    maxCharacters
            );
        }

        return text.substring(
                0,
                maxCharacters - 3
        ) + "...";
    }
}