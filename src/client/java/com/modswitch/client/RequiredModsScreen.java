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

public final class RequiredModsScreen extends Screen {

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
    private final List<ModFile> requiredMods;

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

    public RequiredModsScreen(
            Screen parent,
            ModFile rootMod,
            ChangeManager changeManager,
            List<ModFile> requiredMods
    ) {
        super(
                Lang.tr(
                        "screen.modswitch.required.title"
                )
        );

        this.parent =
                parent;

        this.rootMod =
                rootMod;

        this.changeManager =
                changeManager;

        this.requiredMods =
                List.copyOf(
                        requiredMods
                );

        /*
         * Safe default:
         *
         * Select every required mod.
         *
         * A required mod that is currently Pending Disable is
         * also selectable, because selecting it means that the
         * previous draft-disable operation will be cancelled.
         */
        for (ModFile mod :
                this.requiredMods) {

            selected.put(
                    mod,
                    true
            );
        }

        rebuildContentHeight();
    }

    /*
     * ============================================================
     * INIT
     * ============================================================
     */

    @Override
    protected void init() {

        int panelX =
                (this.width - PANEL_WIDTH) / 2;

        /*
         * Keep the same compact geometry as AffectedModsScreen.
         */
        this.listX =
                panelX + LIST_PADDING;

        this.listY =
                PANEL_TOP + 48;

        int bottomReserved =
                65;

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
         * ========================================================
         * BACK
         * ========================================================
         */

        this.addRenderableWidget(
                Button.builder(
                        CommonComponents.GUI_BACK,
                        button ->
                                this.minecraft.setScreen(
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
         * ========================================================
         * CONTINUE
         * ========================================================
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

    private void toggle(
            ModFile mod
    ) {

        selected.put(
                mod,
                !isSelected(
                        mod
                )
        );

        validateSelection();
    }

    private List<ModFile> getSelectedMods() {

        List<ModFile> result =
                new ArrayList<>();

        /*
         * Root is always enabled.
         */
        result.add(
                rootMod
        );

        for (ModFile mod :
                requiredMods) {

            if (isSelected(
                    mod
            )
                    && !result.contains(
                    mod
            )) {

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

        List<ModFile> selectedRequired =
                selectedMods.stream()
                        .filter(
                                mod ->
                                        mod != rootMod
                        )
                        .toList();

        ChangePlan.SelectionValidationResult validation =
                changeManager
                        .validateEnableSelection(
                                rootMod,
                                selectedRequired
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

        /*
         * Always validate one more time immediately before
         * modifying the ChangeManager.
         */
        validateSelection();

        if (!selectionValid) {

            showValidationError();

            return;
        }

        /*
         * IMPORTANT:
         *
         * Do NOT use requestEnableChain() here.
         *
         * A required mod can already be Pending Disable because
         * of an earlier action in the SAME draft.
         *
         * In that case selecting it means:
         *
         *     Pending Disable -> Enabled
         *
         * rather than:
         *
         *     Pending Disable -> Pending Enable
         */
        changeManager.requestEnableRequiredChain(
                getSelectedMods()
        );

        /*
         * Return directly to the parent ModSwitch screen.
         */
        this.minecraft.setScreen(
                this.parent
        );
    }

    /*
     * ============================================================
     * VALIDATION ERROR
     * ============================================================
     */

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
                                this.minecraft.setScreen(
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
     * SCROLL
     * ============================================================
     */

    private void rebuildContentHeight() {

        if (requiredMods.isEmpty()) {

            contentHeight =
                    0;

            return;
        }

        contentHeight =
                requiredMods.size()
                        * ROW_PITCH
                        - ROW_GAP;

        clampScroll();
    }

    private int getMaxScroll() {

        return Math.max(
                0,
                contentHeight
                        - listHeight
        );
    }

    private void clampScroll() {

        int maxScroll =
                getMaxScroll();

        scrollAmount =
                Math.max(
                        0.0,
                        Math.min(
                                scrollAmount,
                                maxScroll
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

        if (mouseX >= listX
                && mouseX
                <= listX + listWidth
                && mouseY >= listY
                && mouseY
                <= listY + listHeight) {

            if (contentHeight
                    > listHeight) {

                scrollAmount -=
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
     * MOUSE
     * ============================================================
     */

    @Override
    public boolean mouseClicked(
            MouseButtonEvent event,
            boolean doubleClick
    ) {

        if (event.button() == 0) {

            if (event.x() >= listX
                    && event.x()
                    <= listX + listWidth
                    && event.y() >= listY
                    && event.y()
                    <= listY + listHeight) {

                double localY =
                        event.y()
                                - listY
                                + scrollAmount;

                int index =
                        (int) (
                                localY
                                        / ROW_PITCH
                        );

                if (index >= 0
                        && index < requiredMods.size()) {

                    int rowOffset =
                            (int) (
                                    localY
                                            - (
                                            index
                                                    * ROW_PITCH
                                    )
                            );

                    /*
                     * Ignore the small gap between cards.
                     */
                    if (rowOffset >= ROW_HEIGHT) {
                        return true;
                    }

                    toggle(
                            requiredMods.get(
                                    index
                            )
                    );

                    return true;
                }
            }
        }

        return super.mouseClicked(
                event,
                doubleClick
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

        int panelX =
                (this.width
                        - PANEL_WIDTH) / 2;

        int panelY =
                PANEL_TOP;

        int panelHeight =
                this.height
                        - PANEL_TOP
                        - PANEL_BOTTOM;

        /*
         * ========================================================
         * PANEL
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
         * Border.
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
                        "screen.modswitch.required.enable",
                        rootMod.getName()
                ),
                this.width / 2,
                18,
                0xFFFFFFFF
        );

        guiGraphics.drawCenteredString(
                this.font,
                Lang.tr(
                        "screen.modswitch.required.subtitle"
                ),
                this.width / 2,
                38,
                0xFFAAAAAA
        );

        /*
         * ========================================================
         * ROOT CARD
         * ========================================================
         */

        int rootY =
                panelY + 12;

        int rootWidth =
                listWidth;

        int rootHeight =
                32;

        guiGraphics.fill(
                listX,
                rootY,
                listX + rootWidth,
                rootY + rootHeight,
                0xFF303030
        );

        guiGraphics.fill(
                listX,
                rootY,
                listX + rootWidth,
                rootY + 1,
                0xFF3A3A3A
        );

        guiGraphics.fill(
                listX,
                rootY + rootHeight - 1,
                listX + rootWidth,
                rootY + rootHeight,
                0xFF3A3A3A
        );

        guiGraphics.drawString(
                this.font,
                Lang.tr(
                        "screen.modswitch.required.root",
                        rootMod.getName()
                ),
                listX + 12,
                rootY + 10,
                0xFFFFFFFF
        );

        /*
         * ========================================================
         * SCROLLING LIST
         * ========================================================
         *
         * No separate dark background.
         */

        guiGraphics.enableScissor(
                listX,
                listY,
                listX + listWidth,
                listY + listHeight
        );

        renderRows(
                guiGraphics,
                mouseX,
                mouseY
        );

        guiGraphics.disableScissor();

        renderScrollbar(
                guiGraphics
        );

        renderSummary(
                guiGraphics,
                panelX
        );
    }

    /*
     * ============================================================
     * ROWS
     * ============================================================
     */

    private void renderRows(
            GuiGraphics guiGraphics,
            int mouseX,
            int mouseY
    ) {

        if (requiredMods.isEmpty()) {

            guiGraphics.drawCenteredString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.required.none"
                    ),
                    listX
                            + listWidth / 2,
                    listY + 10,
                    0xFFAAAAAA
            );

            return;
        }

        int firstRow =
                Math.max(
                        0,
                        (int) (
                                scrollAmount
                                        / ROW_PITCH
                        ) - 1
                );

        int visibleRows =
                listHeight
                        / ROW_PITCH
                        + 3;

        int lastRow =
                Math.min(
                        requiredMods.size(),
                        firstRow
                                + visibleRows
                );

        for (int index = firstRow;
             index < lastRow;
             index++) {

            ModFile mod =
                    requiredMods.get(
                            index
                    );

            int rowY =
                    listY
                            + index
                            * ROW_PITCH
                            - (int)
                            scrollAmount;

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
                isSelected(
                        mod
                );

        boolean hovered =
                mouseX >= listX
                        && mouseX
                        <= listX + listWidth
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

        guiGraphics.fill(
                listX,
                y,
                listX + listWidth,
                y + ROW_HEIGHT,
                background
        );

        if (isSelected) {

            guiGraphics.fill(
                    listX,
                    y,
                    listX + listWidth,
                    y + 1,
                    0xFF4A4A4A
            );
        }

        int checkboxX =
                listX + 10;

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

        guiGraphics.drawString(
                this.font,
                Component.literal(
                        truncate(
                                mod.getName(),
                                34
                        )
                ),
                listX + 34,
                y + 5,
                0xFFFFFFFF
        );

        guiGraphics.drawString(
                this.font,
                Component.literal(
                        truncate(
                                mod.getId(),
                                38
                        )
                ),
                listX + 34,
                y + 19,
                0xFF888888
        );

        guiGraphics.drawString(
                this.font,
                Lang.tr(
                        "screen.modswitch.enable"
                ),
                listX
                        + listWidth
                        - 50,
                y + 12,
                0xFFAAAAAA
        );
    }

    private void renderScrollbar(
            GuiGraphics guiGraphics
    ) {

        if (contentHeight
                <= listHeight) {

            return;
        }

        int scrollbarX =
                listX
                        + listWidth
                        + SCROLLBAR_GAP;

        int thumbHeight =
                Math.max(
                        28,
                        (int) (
                                listHeight
                                        * (
                                        (double)
                                                listHeight
                                                / contentHeight
                                )
                        )
                );

        int maxScroll =
                getMaxScroll();

        int travel =
                listHeight
                        - thumbHeight;

        int thumbY =
                listY
                        + (
                        maxScroll == 0
                                ? 0
                                : (int) (
                                travel
                                        * (
                                        scrollAmount
                                                / maxScroll
                                )
                        )
                );

        guiGraphics.fill(
                scrollbarX,
                listY,
                scrollbarX + SCROLLBAR_WIDTH,
                listY + listHeight,
                0xFF191919
        );

        guiGraphics.fill(
                scrollbarX,
                thumbY,
                scrollbarX + SCROLLBAR_WIDTH,
                thumbY + thumbHeight,
                0xFF777777
        );
    }

    private void renderSummary(
            GuiGraphics guiGraphics,
            int panelX
    ) {

        int selectedCount =
                0;

        for (ModFile mod :
                requiredMods) {

            if (isSelected(
                    mod
            )) {

                selectedCount++;
            }
        }

        guiGraphics.drawString(
                this.font,
                Lang.tr(
                        "screen.modswitch.selection.required",
                        selectedCount,
                        requiredMods.size()
                ),
                panelX + 10,
                this.height - 49,
                selectionValid
                        ? 0xFFAAAAAA
                        : 0xFFFF6666
        );

        if (!selectionValid
                && !selectionErrors.isEmpty()) {

            guiGraphics.drawString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.warning",
                            truncate(
                                    selectionErrors
                                            .getFirst(),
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