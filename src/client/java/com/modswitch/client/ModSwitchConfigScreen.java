package com.modswitch.client;

import com.modswitch.ModSwitch;
import java.io.IOException;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class ModSwitchConfigScreen extends Screen {

    private static final int MARGIN = 18;
    private static final int TOP = 58;
    private static final int BOTTOM = 64;
    private static final int PANEL_GAP = 10;

    private static final int ACTION_BUTTON_HEIGHT = 22;

    private final Screen parent;

    private List<ModFile> mods =
            new ArrayList<>();

    private ModList modList;
    private ModFile selectedMod;

    private DependencyGraph dependencyGraph;
    private ChangeManager changeManager;

    private Button applyButton;

    private double detailsScroll = 0.0;
    private int detailsContentHeight = 0;

    public ModSwitchConfigScreen(
            Screen parent
    ) {
        super(
                Lang.tr(
                        "screen.modswitch.title"
                )
        );

        this.parent = parent;
    }

    @Override
    protected void init() {

        /*
         * Do not recreate ChangeManager here.
         *
         * Minecraft may call init() again after returning from
         * child screens.
         *
         * Keeping the same instance preserves the current draft.
         */
        if (this.changeManager == null) {

            this.mods =
                    new ArrayList<>(
                            ModScanner.scan()
                    );

            this.dependencyGraph =
                    new DependencyGraph(
                            this.mods
                    );

            this.changeManager =
                    new ChangeManager(
                            this.mods,
                            this.dependencyGraph
                    );
        }

        /*
         * Restore the selected file by path.
         *
         * We intentionally do not use the mod ID here because an
         * INVALID ModFile may not have an ID at all.
         */
        if (this.selectedMod != null) {

            Path selectedFile =
                    this.selectedMod.getFile();

            ModFile restored =
                    null;

            for (ModFile mod :
                    this.mods) {

                if (mod == null) {
                    continue;
                }

                if (Objects.equals(
                        mod.getFile(),
                        selectedFile
                )) {

                    restored =
                            mod;

                    break;
                }
            }

            this.selectedMod =
                    restored;
        }

        /*
         * Select first mod by default.
         */
        if (this.selectedMod == null
                && !this.mods.isEmpty()) {

            this.selectedMod =
                    this.mods.getFirst();
        }

        rebuildDetailsHeight();

        int contentHeight =
                this.height
                        - TOP
                        - BOTTOM;

        /*
         * ========================================================
         * HEADER
         * ========================================================
         */

        StringWidget title =
                new StringWidget(
                        Lang.tr(
                                "screen.modswitch.title"
                        ),
                        this.font
                );

        title.setPosition(
                MARGIN,
                18
        );

        this.addRenderableWidget(
                title
        );

        StringWidget count =
                new StringWidget(
                        Component.literal(
                                buildHeaderStatus()
                        ),
                        this.font
                );

        count.setPosition(
                MARGIN,
                34
        );

        this.addRenderableWidget(
                count
        );

        addStuckQueueNotice();

        /*
         * ========================================================
         * MOD LIST
         * ========================================================
         */

        int totalWidth =
                this.width
                        - MARGIN * 2;

        int leftWidth =
                (int) (
                        totalWidth * 0.52
                );

        this.modList =
                new ModList(
                        this.minecraft,
                        leftWidth,
                        contentHeight,
                        TOP,
                        this::selectMod
                );

        this.modList.setX(
                MARGIN
        );

        for (ModFile mod :
                this.mods) {

            this.modList.addMod(
                    mod
            );
        }

        /*
         * Keep the selected entry synchronized with the
         * details panel.
         */
        if (this.selectedMod != null) {

            for (ModList.Entry entry :
                    this.modList.children()) {

                if (entry.getMod() ==
                        this.selectedMod) {

                    this.modList.setSelected(
                            entry
                    );

                    break;
                }
            }
        }

        this.addRenderableWidget(
                this.modList
        );

        /*
         * ========================================================
         * APPLY
         * ========================================================
         */

        this.applyButton =
                Button.builder(
                        Lang.tr(
                                "screen.modswitch.apply_changes"
                        ),
                        button ->
                                applyChangesPreview()
                ).bounds(
                        MARGIN,
                        this.height - 30,
                        160,
                        20
                ).build();

        updateApplyButton();

        this.addRenderableWidget(
                this.applyButton
        );

        /*
         * ========================================================
         * BACK
         * ========================================================
         */

        this.addRenderableWidget(
                Button.builder(
                        CommonComponents.GUI_BACK,
                        button ->
                                attemptClose()
                ).bounds(
                        this.width
                                - MARGIN
                                - 160,
                        this.height - 30,
                        160,
                        20
                ).build()
        );
    }

    /*
     * ============================================================
     * APPLY BUTTON
     * ============================================================
     */

    /*
     * ============================================================
     * STUCK QUEUE
     * ============================================================
     *
     * The helper could not apply the queued changes (for example a
     * file in the mods folder was changed by hand). Without this the
     * player would see nothing and the queue would never run.
     *
     * Only shown when a queue exists AND the helper recorded a
     * failure, so a normal "waiting for the game to close" queue
     * never triggers it.
     */
    private void addStuckQueueNotice() {

        Path pendingFile =
                PendingChanges.getFile();

        List<String> errors =
                QueueStatus.readError(
                        pendingFile
                );

        if (errors.isEmpty()) {

            return;
        }

        if (!Files.isRegularFile(
                pendingFile
        )) {

            /*
             * Stale record: the queue is already gone.
             */
            QueueStatus.clearError(
                    pendingFile
            );

            return;
        }

        int buttonWidth =
                130;

        int buttonX =
                this.width
                        - MARGIN
                        - buttonWidth;

        this.addRenderableWidget(
                Button.builder(
                        Lang.tr(
                                "screen.modswitch.stuck_queue.clear"
                        ),
                        button ->
                                confirmClearQueue()
                ).bounds(
                        buttonX,
                        20,
                        buttonWidth,
                        20
                ).build()
        );

        String shown =
                Lang.trs(
                        "screen.modswitch.stuck_queue.warning",
                        errors.getFirst()
                );

        int maxWidth =
                this.width
                        - MARGIN * 2;

        if (this.font.width(
                shown
        ) > maxWidth) {

            shown =
                    this.font.plainSubstrByWidth(
                            shown,
                            maxWidth
                                    - this.font.width(
                                    "..."
                            )
                    )
                            + "...";
        }

        StringWidget warning =
                new StringWidget(
                        Component.literal(
                                shown
                        ).withStyle(
                                style ->
                                        style.withColor(
                                                0xFF5555
                                        )
                        ),
                        this.font
                );

        warning.setPosition(
                MARGIN,
                46
        );

        warning.setTooltip(
                Tooltip.create(
                        Component.literal(
                                Lang.trs(
                                        "screen.modswitch.stuck_queue.tooltip",
                                        String.join(
                                                "\n",
                                                errors
                                        )
                                )
                        )
                )
        );

        this.addRenderableWidget(
                warning
        );
    }

    private void confirmClearQueue() {

        this.minecraft.setScreen(
                new ConfirmScreen(
                        confirmed -> {

                            if (!confirmed) {

                                this.minecraft.setScreen(
                                        this
                                );

                                return;
                            }

                            try {

                                PendingChanges.clear();

                            } catch (IOException exception) {

                                ModSwitch.LOGGER.warn(
                                        "Could not clear the pending queue:",
                                        exception
                                );
                            }

                            /*
                             * Rebuild everything from disk so the list
                             * matches the files that are really there.
                             */
                            this.minecraft.setScreen(
                                    new ModSwitchConfigScreen(
                                            this.parent
                                    )
                            );
                        },
                        Lang.tr(
                                "screen.modswitch.stuck_queue.confirm_title"
                        ),
                        Lang.tr(
                                "screen.modswitch.stuck_queue.confirm_message"
                        ),
                        Lang.tr(
                                "screen.modswitch.stuck_queue.confirm_yes"
                        ),
                        CommonComponents.GUI_CANCEL
                )
        );
    }

    private void updateApplyButton() {

        if (this.applyButton == null
                || this.changeManager == null) {

            return;
        }

        /*
         * Only NEW unsaved draft changes can be applied here.
         *
         * Already queued changes are cancelled using the action
         * button for the selected mod.
         */
        this.applyButton.active =
                this.changeManager
                        .hasDraftChanges();
    }

    /*
     * ============================================================
     * HEADER
     * ============================================================
     */

    private String buildHeaderStatus() {

        int total =
                this.mods.size();

        int changes =
                this.changeManager
                        .getChangeCount();

        if (changes <= 0) {

            return Lang.trs(
                    "screen.modswitch.header.mods",
                    total
            );
        }

        if (this.changeManager
                .hasDraftChanges()) {

            return Lang.trs(
                    "screen.modswitch.header.planned",
                    total,
                    changes
            );
        }

        return Lang.trs(
                "screen.modswitch.header.queued",
                total,
                changes
        );
    }

    /*
     * ============================================================
     * SELECTION
     * ============================================================
     */

    private void selectMod(
            ModFile mod
    ) {

        this.selectedMod =
                mod;

        this.detailsScroll =
                0.0;

        rebuildDetailsHeight();
    }

    /*
     * ============================================================
     * ACTION BUTTON
     * ============================================================
     */

    private void handleActionButton() {

        if (this.selectedMod == null) {
            return;
        }

        /*
         * INVALID is diagnostic-only.
         */
        if (this.changeManager
                .isInvalid(
                        this.selectedMod
                )) {

            showInvalidMod(
                    this.selectedMod
            );

            return;
        }

        /*
         * QUEUED OPERATION HAS ABSOLUTE PRIORITY.
         */
        if (this.changeManager
                .isQueuedChange(
                        this.selectedMod
                )) {

            cancelQueuedChange();

            return;
        }

        /*
         * DRAFT OPERATION HAS THE NEXT PRIORITY.
         */
        ModState plannedState =
                this.changeManager
                        .getPlan()
                        .getDesiredStates()
                        .get(
                                this.selectedMod
                        );

        /*
         * Pending Disable draft -> cancel draft.
         */
        if (plannedState ==
                ModState.PENDING_DISABLE) {

            requestEnableFromPendingDisable();

            return;
        }

        /*
         * Pending Enable draft -> cancel draft.
         */
        if (plannedState ==
                ModState.PENDING_ENABLE) {

            requestDisableFromPendingEnable();

            return;
        }

        /*
         * No queued operation and no draft operation.
         *
         * Use the actual filesystem state.
         */
        ModState state =
                this.selectedMod.getState();

        if (state ==
                ModState.ENABLED) {

            requestDisable();

            return;
        }

        if (state ==
                ModState.DISABLED) {

            requestEnable();

            return;
        }

        /*
         * Protected / Invalid:
         * no normal action.
         */
    }

    /*
     * ============================================================
     * INVALID MOD
     * ============================================================
     */

    private void showInvalidMod(
            ModFile mod
    ) {

        if (mod == null) {
            return;
        }

        StringBuilder message =
                new StringBuilder();

        message.append(
                Lang.trs(
                        "screen.modswitch.invalid.could_not_read"
                )
        );

        message.append(
                "\n\n"
        );

        message.append(
                Lang.trs(
                        "screen.modswitch.file_label"
                )
        );

        message.append(
                "\n"
        );

        message.append(
                mod.getFileName()
        );

        String error =
                mod.getErrorMessage();

        if (error != null
                && !error.isBlank()) {

            message.append(
                    "\n\n"
            );

            message.append(
                    Lang.trs(
                            "screen.modswitch.invalid.reason"
                    )
            );

            message.append(
                    "\n"
            );

            message.append(
                    error
            );
        }

        message.append(
                "\n\n"
        );

        message.append(
                Lang.trs(
                        "screen.modswitch.invalid.not_modified"
                )
        );

        this.minecraft.setScreen(
                new ConfirmScreen(
                        ignored ->
                                this.minecraft.setScreen(
                                        this
                                ),

                        Lang.tr(
                                "screen.modswitch.invalid_mod"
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
     * CANCEL QUEUED CHANGE
     * ============================================================
     */

    private void cancelQueuedChange() {

        if (this.selectedMod == null) {
            return;
        }

        this.minecraft.setScreen(
                new ConfirmScreen(
                        confirmed -> {

                            if (!confirmed) {

                                this.minecraft.setScreen(
                                        this
                                );

                                return;
                            }

                            ChangeManager.CancelQueuedResult result;

                            try {

                                result =
                                        this.changeManager
                                                .cancelQueuedChange(
                                                        this.selectedMod
                                                );

                            } catch (RuntimeException exception) {

                                showError(
                                        Lang.trs(
                                                "screen.modswitch.queue.cancel_failed"
                                        )
                                                + "\n\n"
                                                + ErrorMessages.of(
                                                exception
                                        )
                                );

                                return;
                            }

                            /*
                             * SUCCESS
                             */
                            if (result.success()) {

                                refreshAfterStateChange();

                                this.minecraft.setScreen(
                                        this
                                );

                                return;
                            }

                            /*
                             * BLOCKED BY VALIDATION
                             */
                            if (result.blocked()) {

                                showQueuedCancelBlocked(
                                        result
                                );

                                return;
                            }

                            /*
                             * NOT FOUND
                             */
                            if (result.status() ==
                                    ChangeManager
                                            .CancelQueuedResult.Status
                                            .NOT_FOUND) {

                                showError(
                                        result.message() == null
                                                ? Lang.trs(
                                                "screen.modswitch.queue.not_found"
                                        )
                                                : result.message()
                                );

                                return;
                            }

                            /*
                             * ACTUAL ERROR
                             */
                            showError(
                                    result.message() == null
                                            ? Lang.trs(
                                            "screen.modswitch.queue.cancel_failed"
                                    )
                                            : result.message()
                            );
                        },

                        Lang.tr(
                                "screen.modswitch.cancel_pending_title"
                        ),

                        Lang.tr(
                                "screen.modswitch.cancel_pending_question"
                        ),

                        Lang.tr(
                                "screen.modswitch.cancel_pending"
                        ),

                        CommonComponents.GUI_CANCEL
                )
        );
    }

    /*
     * ============================================================
     * BLOCKED QUEUED CANCEL
     * ============================================================
     */

    private void showQueuedCancelBlocked(
            ChangeManager.CancelQueuedResult result
    ) {

        StringBuilder message =
                new StringBuilder();

        message.append(
                Lang.trs(
                        "screen.modswitch.cancel_pending_blocked"
                )
        );

        if (result.issues().isEmpty()) {

            message.append(
                    Lang.trs(
                            "screen.modswitch.validation.result_invalid"
                    )
            );

        } else {

            for (ChangePlan.ValidationIssue issue :
                    result.issues()) {

                appendValidationIssue(
                        message,
                        issue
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
                                "screen.modswitch.cannot_cancel_pending"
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
     * PENDING DISABLE -> ENABLE
     * ============================================================
     */

    private void requestEnableFromPendingDisable() {

        if (this.selectedMod == null) {
            return;
        }

        List<ModFile> required =
                this.changeManager
                        .getRequiredMods(
                                this.selectedMod
                        );

        if (!required.isEmpty()) {

            showRequiredModsWarning(
                    required
            );

            return;
        }

        this.changeManager
                .cancelDraftChange(
                        this.selectedMod
                );

        refreshAfterStateChange();
    }

    /*
     * ============================================================
     * PENDING ENABLE -> DISABLE
     * ============================================================
     */

    private void requestDisableFromPendingEnable() {

        if (this.selectedMod == null) {
            return;
        }

        this.changeManager
                .cancelDraftChange(
                        this.selectedMod
                );

        refreshAfterStateChange();
    }

    /*
     * ============================================================
     * DISABLE
     * ============================================================
     */

    private void requestDisable() {

        if (this.selectedMod == null
                || this.changeManager.isInvalid(
                this.selectedMod
        )
                || this.changeManager.isProtected(
                this.selectedMod
        )) {

            return;
        }

        List<ModFile> affected =
                this.changeManager
                        .getAffectedMods(
                                this.selectedMod
                        );

        /*
         * No affected managed mods.
         */
        if (affected.isEmpty()) {

            ChangeManager.ActionResult result =
                    this.changeManager
                            .tryRequestDisable(
                                    this.selectedMod
                            );

            if (!result.success()) {

                showActionValidationError(
                        Lang.trs(
                                "screen.modswitch.cannot_disable",
                                this.selectedMod.getName()
                        ),
                        result
                );

                return;
            }

            refreshAfterStateChange();

            return;
        }

        StringBuilder message =
                new StringBuilder();

        message.append(
                Lang.trs(
                        "screen.modswitch.required_by_list"
                )
        );

        int shown = 0;

        for (ModFile mod :
                affected) {

            if (shown >= 8) {
                break;
            }

            message.append(
                    Lang.trs(
                            "screen.modswitch.bullet",
                            mod.getName()
                    )
            );

            shown++;
        }

        if (affected.size() > shown) {

            message.append(
                    Lang.trs(
                            "screen.modswitch.more",
                            affected.size() - shown
                    )
            );
        }

        message.append(
                "\n"
        );

        message.append(
                Lang.trs(
                        "screen.modswitch.affected.message",
                        this.selectedMod.getName()
                )
        );

        this.minecraft.setScreen(
                new ConfirmScreen(
                        confirmed -> {

                            if (!confirmed) {

                                this.minecraft.setScreen(
                                        this
                                );

                                return;
                            }

                            this.minecraft.setScreen(
                                    new AffectedModsScreen(
                                            this,
                                            this.selectedMod,
                                            this.changeManager,
                                            affected
                                    )
                            );
                        },

                        Lang.tr(
                                "screen.modswitch.cannot_disable",
                                this.selectedMod.getName()
                        ),

                        Component.literal(
                                message.toString()
                        ),

                        Lang.tr(
                                "screen.modswitch.review_affected"
                        ),

                        CommonComponents.GUI_CANCEL
                )
        );
    }

    /*
     * ============================================================
     * ENABLE
     * ============================================================
     */

    private void requestEnable() {

        if (this.selectedMod == null
                || this.changeManager.isInvalid(
                this.selectedMod
        )
                || this.changeManager.isProtected(
                this.selectedMod
        )) {

            return;
        }

        List<ModFile> required =
                this.changeManager
                        .getRequiredMods(
                                this.selectedMod
                        );

        /*
         * No disabled managed dependencies.
         */
        if (required.isEmpty()) {

            ChangeManager.ActionResult result =
                    this.changeManager
                            .tryRequestEnable(
                                    this.selectedMod
                            );

            if (!result.success()) {

                showActionValidationError(
                        Lang.trs(
                                "screen.modswitch.cannot_enable",
                                this.selectedMod.getName()
                        ),
                        result
                );

                return;
            }

            refreshAfterStateChange();

            return;
        }

        showRequiredModsWarning(
                required
        );
    }

    /*
     * ============================================================
     * REQUIRED MODS WARNING
     * ============================================================
     */

    private void showRequiredModsWarning(
            List<ModFile> required
    ) {

        StringBuilder message =
                new StringBuilder();

        message.append(
                Lang.trs(
                        "screen.modswitch.required_list"
                )
        );

        int shown = 0;

        for (ModFile mod :
                required) {

            if (shown >= 8) {
                break;
            }

            message.append(
                    Lang.trs(
                            "screen.modswitch.bullet",
                            mod.getName()
                    )
            );

            shown++;
        }

        if (required.size() > shown) {

            message.append(
                    Lang.trs(
                            "screen.modswitch.more",
                            required.size() - shown
                    )
            );
        }

        message.append(
                "\n"
        );

        message.append(
                Lang.trs(
                        "screen.modswitch.required.message"
                )
        );

        this.minecraft.setScreen(
                new ConfirmScreen(
                        confirmed -> {

                            if (!confirmed) {

                                this.minecraft.setScreen(
                                        this
                                );

                                return;
                            }

                            this.minecraft.setScreen(
                                    new RequiredModsScreen(
                                            this,
                                            this.selectedMod,
                                            this.changeManager,
                                            required
                                    )
                            );
                        },

                        Lang.tr(
                                "screen.modswitch.cannot_enable",
                                this.selectedMod.getName()
                        ),

                        Component.literal(
                                message.toString()
                        ),

                        Lang.tr(
                                "screen.modswitch.review_required"
                        ),

                        CommonComponents.GUI_CANCEL
                )
        );
    }

    /*
     * ============================================================
     * REFRESH
     * ============================================================
     */

    private void refreshAfterStateChange() {

        rebuildDetailsHeight();

        updateApplyButton();
    }

    /*
     * ============================================================
     * APPLY CHANGES
     * ============================================================
     */

    private void applyChangesPreview() {

        if (!this.changeManager
                .hasDraftChanges()) {

            return;
        }

        ChangePlan.ValidationResult validation =
                this.changeManager
                        .validateOperations();

        if (!validation.valid()) {

            showValidationResult(
                    Lang.trs(
                            "screen.modswitch.cannot_apply"
                    ),
                    validation
            );

            return;
        }

        List<ChangePlan.Change> plannedChanges =
                this.changeManager
                        .getPlan()
                        .getChanges();

        if (plannedChanges.isEmpty()) {

            return;
        }

        int[] counts =
                countFinalStates();

        this.minecraft.setScreen(
                new ReviewChangesScreen(
                        this,
                        plannedChanges,
                        this.changeManager.explainChanges(
                                plannedChanges
                        ),
                        counts[0],
                        counts[1],
                        this::armChanges
                )
        );
    }

    private int[] countFinalStates() {

        int enabled = 0;
        int disabled = 0;

        for (ModFile mod : this.mods) {

            if (mod == null
                    || this.changeManager.isInvalid(
                    mod
            )) {

                continue;
            }

            ModState finalState =
                    this.changeManager
                            .getPlan()
                            .getEffectiveState(
                                    mod
                            );

            if (finalState == ModState.ENABLED) {

                enabled++;

            } else if (finalState == ModState.DISABLED) {

                disabled++;
            }
        }

        return new int[] {
                enabled,
                disabled
        };
    }

    /*
     * ============================================================
     * ARM CHANGES
     * ============================================================
     */

    private void armChanges() {

        ChangePlan.ValidationResult validation =
                this.changeManager
                        .validateOperations();

        if (!validation.valid()) {

            showValidationResult(
                    Lang.trs(
                            "screen.modswitch.cannot_apply"
                    ),
                    validation
            );

            return;
        }

        try {

            this.changeManager.arm();

        } catch (RuntimeException exception) {

            showError(
                    Lang.trs(
                            "screen.modswitch.queue.failed_prefix"
                    )
                            + ErrorMessages.of(
                            exception
                    )
            );

            return;
        }

        updateApplyButton();

        showRestartPrompt();
    }

    /*
     * ============================================================
     * CLOSE
     * ============================================================
     */

    private void attemptClose() {

        /*
         * Queued changes are already persistent.
         */
        if (!this.changeManager
                .hasDraftChanges()) {

            this.minecraft.setScreen(
                    this.parent
            );

            return;
        }

        /*
         * Unsaved draft exists.
         */
        this.minecraft.setScreen(
                new ConfirmScreen(
                        discard -> {

                            if (discard) {

                                this.changeManager
                                        .discardDraft();

                                this.minecraft.setScreen(
                                        this.parent
                                );

                            } else {

                                this.minecraft.setScreen(
                                        this
                                );
                            }
                        },

                        Lang.tr(
                                "screen.modswitch.unsaved_changes"
                        ),

                        Lang.tr(
                                "screen.modswitch.unsaved_question"
                        ),

                        Lang.tr(
                                "screen.modswitch.discard"
                        ),

                        CommonComponents.GUI_CANCEL
                )
        );
    }

    @Override
    public void onClose() {
        attemptClose();
    }

    /*
     * ============================================================
     * VALIDATION DISPLAY
     * ============================================================
     */

    private void showActionValidationError(
            String title,
            ChangeManager.ActionResult result
    ) {

        if (result == null
                || result.issues().isEmpty()) {

            showError(
                    title
                            + "\n\n"
                            + Lang.trs(
                            "screen.modswitch.validation.generic"
                    )
            );

            return;
        }

        StringBuilder message =
                new StringBuilder();

        for (ChangePlan.ValidationIssue issue :
                result.issues()) {

            appendValidationIssue(
                    message,
                    issue
            );
        }

        this.minecraft.setScreen(
                new ConfirmScreen(
                        ignored ->
                                this.minecraft.setScreen(
                                        this
                                ),

                        Component.literal(
                                title
                        ),

                        Component.literal(
                                message.toString()
                        ),

                        CommonComponents.GUI_OK,
                        CommonComponents.GUI_OK
                )
        );
    }

    private void showValidationResult(
            String title,
            ChangePlan.ValidationResult result
    ) {

        if (result == null
                || result.issues().isEmpty()) {

            showError(
                    title
                            + "\n\n"
                            + Lang.trs(
                            "screen.modswitch.validation.generic"
                    )
            );

            return;
        }

        StringBuilder message =
                new StringBuilder();

        for (ChangePlan.ValidationIssue issue :
                result.issues()) {

            appendValidationIssue(
                    message,
                    issue
            );
        }

        this.minecraft.setScreen(
                new ConfirmScreen(
                        ignored ->
                                this.minecraft.setScreen(
                                        this
                                ),

                        Component.literal(
                                title
                        ),

                        Component.literal(
                                message.toString()
                        ),

                        CommonComponents.GUI_OK,
                        CommonComponents.GUI_OK
                )
        );
    }

    private void appendValidationIssue(
            StringBuilder message,
            ChangePlan.ValidationIssue issue
    ) {

        if (issue == null) {
            return;
        }

        String heading =
                switch (issue.type()) {

                    case REQUIRED ->
                            Lang.trs(
                                    "screen.modswitch.validation.required"
                            );

                    case REQUIRED_VERSION ->
                            Lang.trs(
                                    "screen.modswitch.validation.required_version"
                            );

                    case MISSING ->
                            Lang.trs(
                                    "screen.modswitch.validation.missing"
                            );

                    case EXTERNAL_VERSION ->
                            Lang.trs(
                                    "screen.modswitch.validation.external"
                            );

                    case CONFLICT ->
                            Lang.trs(
                                    "screen.modswitch.validation.conflict"
                            );

                    case BREAKS ->
                            Lang.trs(
                                    "screen.modswitch.validation.breaks"
                            );

                    case FILE ->
                            Lang.trs(
                                    "screen.modswitch.validation.file"
                            );
                };

        message.append(
                heading
        );

        message.append(
                "\n"
        );

        message.append(
                issue.message()
        );

        message.append(
                "\n\n"
        );
    }

        private void showError(
            String message
    ) {

        this.minecraft.setScreen(
                new ConfirmScreen(
                        ignored ->
                                this.minecraft.setScreen(
                                        this
                                ),

                        Lang.tr(
                                "screen.modswitch.error"
                        ),

                        Component.literal(
                                message
                        ),

                        CommonComponents.GUI_OK,
                        CommonComponents.GUI_OK
                )
        );
    }

    /*
     * ============================================================
     * RESTART
     * ============================================================
     */

    private void showRestartPrompt() {

        this.minecraft.setScreen(
                new ConfirmScreen(
                        restart -> {

                            if (restart) {

                                this.minecraft.stop();

                            } else {

                                this.minecraft.setScreen(
                                        this
                                );
                            }
                        },

                        Lang.tr(
                                "screen.modswitch.restart_required"
                        ),

                        Lang.tr(
                                "screen.modswitch.restart.message"
                        ),

                        Lang.tr(
                                "screen.modswitch.restart_now"
                        ),

                        Lang.tr(
                                "screen.modswitch.later"
                        )
                )
        );
    }

    /*
     * ============================================================
     * DISPLAY STATE
     * ============================================================
     *
     * Actual filesystem state:
     *
     *     ModFile.state
     *
     * Future state represented by a queued operation:
     *
     *     ChangePlan.getEffectiveState()
     *
     * The latter is used for the visible status and action button.
     */

    private ModState getDisplayState(
            ModFile mod
    ) {

        if (mod == null) {
            return ModState.INVALID;
        }

        /*
         * Invalid is always invalid.
         */
        if (mod.getState() ==
                ModState.INVALID
                || (
                this.changeManager != null
                        && this.changeManager.isInvalid(
                        mod
                )
        )) {

            return ModState.INVALID;
        }

        /*
         * Protected state is always authoritative.
         *
         * A protected mod must never be displayed as pending.
         */
        if (this.changeManager != null
                && this.changeManager.isProtected(
                mod
        )) {

            return ModState.PROTECTED;
        }

        if (this.changeManager != null
                && this.changeManager
                .isQueuedChange(
                        mod
                )) {

            ModState effective =
                    this.changeManager
                            .getPlan()
                            .getEffectiveState(
                                    mod
                            );

            if (effective ==
                    ModState.DISABLED
                    && mod.getState() ==
                    ModState.ENABLED) {

                return ModState.PENDING_DISABLE;
            }

            if (effective ==
                    ModState.ENABLED
                    && mod.getState() ==
                    ModState.DISABLED) {

                return ModState.PENDING_ENABLE;
            }
        }

        /*
         * Draft states are represented directly by ModFile.state.
         */
        return mod.getState();
    }

    /*
     * ============================================================
     * STATE TEXT
     * ============================================================
     */

    private String getStateText(
            ModState state
    ) {

        return switch (state) {

            case ENABLED ->
                    Lang.trs(
                            "screen.modswitch.enabled"
                    );

            case DISABLED ->
                    Lang.trs(
                            "screen.modswitch.disabled"
                    );

            case PROTECTED ->
                    Lang.trs(
                            "screen.modswitch.protected"
                    );

            case PENDING_ENABLE ->
                    Lang.trs(
                            "screen.modswitch.pending_enable"
                    );

            case PENDING_DISABLE ->
                    Lang.trs(
                            "screen.modswitch.pending_disable"
                    );

            case INVALID ->
                    Lang.trs(
                            "screen.modswitch.invalid"
                    );
        };
    }

    /*
     * ============================================================
     * STATE COLOR
     * ============================================================
     */

    private int getStateColor(
            ModState state
    ) {

        return switch (state) {

            case ENABLED ->
                    0xFF55FF55;

            case DISABLED ->
                    0xFFFF5555;

            case PROTECTED ->
                    0xFFFFFF55;

            case PENDING_ENABLE,
                 PENDING_DISABLE ->
                    0xFFFFAA55;

            case INVALID ->
                    0xFFFF5555;
        };
    }

    /*
     * ============================================================
     * GEOMETRY
     * ============================================================
     */

    private int getDetailsX() {

        int totalWidth =
                this.width
                        - MARGIN * 2;

        int leftWidth =
                (int) (
                        totalWidth * 0.52
                );

        return MARGIN
                + leftWidth
                + PANEL_GAP;
    }

    private int getDetailsY() {
        return TOP;
    }

    private int getDetailsWidth() {

        return this.width
                - getDetailsX()
                - MARGIN;
    }

    private int getDetailsHeight() {

        return this.height
                - TOP
                - BOTTOM;
    }

    private int getDetailsTextWidth() {

        return getDetailsWidth()
                - 28;
    }

    /*
     * ============================================================
     * DETAILS SIZE
     * ============================================================
     */

    private void rebuildDetailsHeight() {

        if (this.selectedMod == null) {

            this.detailsContentHeight =
                    0;

            this.detailsScroll =
                    0.0;

            return;
        }

        /*
         * Invalid mods use a much smaller dedicated details view.
         */
        if (this.selectedMod.getState() ==
                ModState.INVALID
                || (
                this.changeManager != null
                        && this.changeManager.isInvalid(
                        this.selectedMod
                )
        )) {

            int width =
                    getDetailsTextWidth();

            int height =
                    14;

            height += 20;
            height += 20;
            height +=
                    ACTION_BUTTON_HEIGHT
                            + 10;

            height += 18;
            height += 18;

            String error =
                    this.selectedMod
                            .getErrorMessage();

            if (error != null
                    && !error.isBlank()) {

                List<FormattedCharSequence> lines =
                        this.font.split(
                                Component.literal(
                                        error
                                ),
                                width
                        );

                height += 18;
                height +=
                        lines.size() * 10;
                height += 12;
            }

            this.detailsContentHeight =
                    height;

            clampDetailsScroll();

            return;
        }

        int width =
                getDetailsTextWidth();

        int height =
                14;

        height += 20;
        height += 20;
        height += 20;

        height +=
                ACTION_BUTTON_HEIGHT
                        + 10;

        height += 18;
        height += 18;

        /*
         * Description.
         */
        if (!this.selectedMod
                .getDescription()
                .isBlank()) {

            List<FormattedCharSequence> lines =
                    this.font.split(
                            Component.literal(
                                    this.selectedMod
                                            .getDescription()
                            ),
                            width
                    );

            height += 18;
            height +=
                    lines.size() * 10;
            height += 12;
        }

        /*
         * Authors.
         */
        if (!this.selectedMod
                .getAuthors()
                .isEmpty()) {

            String authors =
                    String.join(
                            ", ",
                            this.selectedMod
                                    .getAuthors()
                    );

            List<FormattedCharSequence> lines =
                    this.font.split(
                            Component.literal(
                                    authors
                            ),
                            width
                    );

            height += 18;
            height +=
                    lines.size() * 10;
            height += 12;
        }

        /*
         * Depends.
         */
        height += dependencyHeight(
                this.selectedMod
                        .getDepends(),
                width
        );

        /*
         * Required by.
         */
        List<ModFile> requiredBy =
                this.dependencyGraph == null
                        ? List.of()
                        : this.dependencyGraph
                        .getDirectDependents(
                                this.selectedMod
                        );

        if (!requiredBy.isEmpty()) {

            height += 24;
            height +=
                    requiredBy.size() * 11;
            height += 10;
        }

        /*
         * Recommends.
         */
        height += dependencyHeight(
                this.selectedMod
                        .getRecommends(),
                width
        );

        /*
         * Suggests.
         */
        height += dependencyHeight(
                this.selectedMod
                        .getSuggests(),
                width
        );

        /*
         * Conflicts.
         */
        height += dependencyHeight(
                this.selectedMod
                        .getConflicts(),
                width
        );

        /*
         * Breaks.
         */
        height += dependencyHeight(
                this.selectedMod
                        .getBreaks(),
                width
        );

        this.detailsContentHeight =
                height;

        clampDetailsScroll();
    }

    private int dependencyHeight(
            Map<String, List<String>> dependencies,
            int width
    ) {

        if (dependencies.isEmpty()) {
            return 0;
        }

        int height =
                24;

        for (Map.Entry<String, List<String>> entry :
                dependencies.entrySet()) {

            String text =
                    entry.getValue()
                            .isEmpty()
                            ? entry.getKey()
                            : entry.getKey()
                            + "  "
                            + String.join(
                            " OR ",
                            entry.getValue()
                    );

            List<FormattedCharSequence> lines =
                    this.font.split(
                            Component.literal(
                                    text
                            ),
                            width - 8
                    );

            height += Math.max(
                    10,
                    lines.size() * 10
            );
        }

        return height + 8;
    }

    private void clampDetailsScroll() {

        int visibleHeight =
                getDetailsHeight();

        int maxScroll =
                Math.max(
                        0,
                        this.detailsContentHeight
                                - visibleHeight
                );

        this.detailsScroll =
                Math.max(
                        0,
                        Math.min(
                                this.detailsScroll,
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

        if (event.button() == 0
                && isActionButtonHovered(
                event.x(),
                event.y()
        )) {

            /*
             * Protected and invalid buttons intentionally consume
             * their click and show diagnostics where appropriate.
             */
            if (this.selectedMod != null
                    && this.changeManager != null
                    && (
                    this.changeManager.isProtected(
                            this.selectedMod
                    )
                            || this.changeManager.isInvalid(
                            this.selectedMod
                    )
            )) {

                handleActionButton();

                return true;
            }

            handleActionButton();

            return true;
        }

        return super.mouseClicked(
                event,
                doubleClick
        );
    }

    private boolean isActionButtonHovered(
            double mouseX,
            double mouseY
    ) {

        if (this.selectedMod == null) {
            return false;
        }

        int panelX =
                getDetailsX();

        int panelY =
                getDetailsY();

        int width =
                getDetailsTextWidth();

        int buttonX =
                panelX + 14;

        int buttonY =
                panelY
                        + 14
                        - (int)
                        this.detailsScroll
                        + 60;

        return mouseX >= buttonX
                && mouseX <=
                buttonX + width
                && mouseY >= buttonY
                && mouseY <=
                buttonY
                        + ACTION_BUTTON_HEIGHT;
    }

    @Override
    public boolean mouseScrolled(
            double mouseX,
            double mouseY,
            double horizontalScroll,
            double verticalScroll
    ) {

        int panelX =
                getDetailsX();

        int panelY =
                getDetailsY();

        int panelWidth =
                getDetailsWidth();

        int panelHeight =
                getDetailsHeight();

        if (mouseX >= panelX
                && mouseX <=
                panelX + panelWidth
                && mouseY >= panelY
                && mouseY <=
                panelY + panelHeight) {

            int maxScroll =
                    Math.max(
                            0,
                            this.detailsContentHeight
                                    - panelHeight
                    );

            if (maxScroll > 0) {

                this.detailsScroll -=
                        verticalScroll * 18.0;

                clampDetailsScroll();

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

        renderDetailsPanel(
                guiGraphics,
                mouseX,
                mouseY
        );
    }

    private void renderDetailsPanel(
            GuiGraphics guiGraphics,
            int mouseX,
            int mouseY
    ) {

        int panelX =
                getDetailsX();

        int panelY =
                getDetailsY();

        int panelWidth =
                getDetailsWidth();

        int panelHeight =
                getDetailsHeight();

        /*
         * Background.
         */
        guiGraphics.fill(
                panelX,
                panelY,
                panelX + panelWidth,
                panelY + panelHeight,
                0xFF1B1B1B
        );

        /*
         * Border.
         */
        guiGraphics.fill(
                panelX,
                panelY,
                panelX + panelWidth,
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
                panelX + panelWidth - 1,
                panelY,
                panelX + panelWidth,
                panelY + panelHeight,
                0xFF3A3A3A
        );

        guiGraphics.fill(
                panelX,
                panelY + panelHeight - 1,
                panelX + panelWidth,
                panelY + panelHeight,
                0xFF3A3A3A
        );

        /*
         * Empty state.
         */
        if (this.selectedMod == null) {

            guiGraphics.drawCenteredString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.select_mod"
                    ),
                    panelX
                            + panelWidth / 2,
                    panelY
                            + panelHeight / 2,
                    0xFFFFFFFF
            );

            return;
        }

        guiGraphics.enableScissor(
                panelX,
                panelY,
                panelX + panelWidth,
                panelY + panelHeight
        );

        int x =
                panelX + 14;

        int width =
                getDetailsTextWidth();

        int y =
                panelY
                        + 14
                        - (int)
                        this.detailsScroll;

        /*
         * ========================================================
         * INVALID
         * ========================================================
         */

        ModState displayState =
                getDisplayState(
                        this.selectedMod
                );

        if (displayState ==
                ModState.INVALID) {

            guiGraphics.drawString(
                    this.font,
                    Component.literal(
                            StringUtil
                                    .truncateStringIfNecessary(
                                            this.selectedMod
                                                    .getName(),
                                            width,
                                            true
                                    )
                    ),
                    x,
                    y,
                    0xFFFFFFFF
            );

            y += 20;

            /*
             * Invalid files do not have a trustworthy ID.
             */
            guiGraphics.drawString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.file",
                            StringUtil
                                    .truncateStringIfNecessary(
                                            this.selectedMod
                                                    .getFileName(),
                                            width - 30,
                                            true
                                    )
                    ),
                    x,
                    y,
                    0xFFBDBDBD
            );

            y += 20;

            guiGraphics.drawString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.status_invalid"
                    ),
                    x,
                    y,
                    getStateColor(
                            ModState.INVALID
                    )
            );

            y += 20;

            renderActionButton(
                    guiGraphics,
                    mouseX,
                    mouseY,
                    x,
                    y,
                    width
            );

            y +=
                    ACTION_BUTTON_HEIGHT
                            + 10;

            String sizeText =
                    Lang.trs(
                            "screen.modswitch.size_unknown"
                    );

            try {

                long bytes =
                        Files.size(
                                this.selectedMod.getFile()
                        );

                double megabytes =
                        bytes
                                / 1024.0
                                / 1024.0;

                sizeText =
                        Lang.trs(
                                "screen.modswitch.size_mb",
                                megabytes
                        );

            } catch (Exception ignored) {
            }

            guiGraphics.drawString(
                    this.font,
                    Component.literal(
                            sizeText
                    ),
                    x,
                    y,
                    0xFF8F8F8F
            );

            y += 24;

            guiGraphics.drawString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.problem"
                    ),
                    x,
                    y,
                    0xFFFFFFFF
            );

            y += 14;

            String error =
                    this.selectedMod
                            .getErrorMessage();

            if (error == null
                    || error.isBlank()) {

                error =
                        Lang.trs("modswitch.error.metadata_unreadable");
            }

            List<FormattedCharSequence> lines =
                    this.font.split(
                            Component.literal(
                                    error
                            ),
                            width
                    );

            for (FormattedCharSequence line :
                    lines) {

                guiGraphics.drawString(
                        this.font,
                        line,
                        x,
                        y,
                        0xFFFF7777
                );

                y += 10;
            }

            y += 12;

            guiGraphics.drawString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.invalid.not_modified"
                    ),
                    x,
                    y,
                    0xFFAAAAAA
            );

            guiGraphics.disableScissor();

            renderDetailsScrollbar(
                    guiGraphics,
                    panelX,
                    panelY,
                    panelWidth,
                    panelHeight
            );

            return;
        }

        /*
         * ========================================================
         * NORMAL MOD
         * ========================================================
         */

        /*
         * NAME
         */
        guiGraphics.drawString(
                this.font,
                Component.literal(
                        StringUtil
                                .truncateStringIfNecessary(
                                        this.selectedMod
                                                .getName(),
                                        width,
                                        true
                                )
                ),
                x,
                y,
                0xFFFFFFFF
        );

        y += 20;

        /*
         * ID + VERSION
         */
        guiGraphics.drawString(
                this.font,
                Component.literal(
                        StringUtil
                                .truncateStringIfNecessary(
                                        this.selectedMod
                                                .getId()
                                                + "  •  "
                                                + this.selectedMod
                                                .getVersion(),
                                        width,
                                        true
                                )
                ),
                x,
                y,
                0xFF8F8F8F
        );

        y += 20;

        /*
         * STATUS
         */
        guiGraphics.drawString(
                this.font,
                Lang.tr(
                        "screen.modswitch.status",
                        getStateText(
                                displayState
                        )
                ),
                x,
                y,
                getStateColor(
                        displayState
                )
        );

        y += 20;

        /*
         * ACTION
         */
        renderActionButton(
                guiGraphics,
                mouseX,
                mouseY,
                x,
                y,
                width
        );

        y +=
                ACTION_BUTTON_HEIGHT
                        + 10;

        /*
         * FILE
         */
        guiGraphics.drawString(
                this.font,
                Lang.tr(
                        "screen.modswitch.file",
                        StringUtil
                                .truncateStringIfNecessary(
                                        this.selectedMod
                                                .getFileName(),
                                        width,
                                        true
                                )
                ),
                x,
                y,
                0xFFBDBDBD
        );

        y += 18;

        /*
         * SIZE
         */
        String sizeText =
                Lang.trs(
                        "screen.modswitch.size_unknown"
                );

        try {

            long bytes =
                    Files.size(
                            this.selectedMod.getFile()
                    );

            double megabytes =
                    bytes
                            / 1024.0
                            / 1024.0;

            sizeText =
                    Lang.trs(
                            "screen.modswitch.size_mb",
                            megabytes
                    );

        } catch (Exception ignored) {
        }

        guiGraphics.drawString(
                this.font,
                Component.literal(
                        sizeText
                ),
                x,
                y,
                0xFF8F8F8F
        );

        y += 24;

        /*
         * DESCRIPTION
         */
        if (!this.selectedMod
                .getDescription()
                .isBlank()) {

            guiGraphics.drawString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.description"
                    ),
                    x,
                    y,
                    0xFFFFFFFF
            );

            y += 14;

            List<FormattedCharSequence> lines =
                    this.font.split(
                            Component.literal(
                                    this.selectedMod
                                            .getDescription()
                            ),
                            width
                    );

            for (FormattedCharSequence line :
                    lines) {

                guiGraphics.drawString(
                        this.font,
                        line,
                        x,
                        y,
                        0xFFCCCCCC
                );

                y += 10;
            }

            y += 12;
        }

        /*
         * AUTHORS
         */
        if (!this.selectedMod
                .getAuthors()
                .isEmpty()) {

            guiGraphics.drawString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.authors"
                    ),
                    x,
                    y,
                    0xFFFFFFFF
            );

            y += 14;

            String authors =
                    String.join(
                            ", ",
                            this.selectedMod
                                    .getAuthors()
                    );

            List<FormattedCharSequence> lines =
                    this.font.split(
                            Component.literal(
                                    authors
                            ),
                            width
                    );

            for (FormattedCharSequence line :
                    lines) {

                guiGraphics.drawString(
                        this.font,
                        line,
                        x,
                        y,
                        0xFF999999
                );

                y += 10;
            }

            y += 12;
        }

        /*
         * DEPENDS
         */
        y =
                renderDependencySection(
                        guiGraphics,
                        Lang.trs(
                                "screen.modswitch.depends"
                        ),
                        this.selectedMod
                                .getDepends(),
                        x,
                        y,
                        width
                );

        /*
         * REQUIRED BY
         */
        List<ModFile> requiredBy =
                this.dependencyGraph == null
                        ? List.of()
                        : this.dependencyGraph
                        .getDirectDependents(
                                this.selectedMod
                        );

        if (!requiredBy.isEmpty()) {

            guiGraphics.drawString(
                    this.font,
                    Lang.tr(
                            "screen.modswitch.required_by"
                    ),
                    x,
                    y,
                    0xFFFFFFFF
            );

            y += 14;

            for (ModFile dependent :
                    requiredBy) {

                guiGraphics.drawString(
                        this.font,
                        Component.literal(
                                "• "
                                        + dependent.getName()
                        ),
                        x + 8,
                        y,
                        0xFFAAAAAA
                );

                y += 11;
            }

            y += 10;
        }

        /*
         * RECOMMENDS
         */
        y =
                renderDependencySection(
                        guiGraphics,
                        Lang.trs(
                                "screen.modswitch.recommends"
                        ),
                        this.selectedMod
                                .getRecommends(),
                        x,
                        y,
                        width
                );

        /*
         * SUGGESTS
         */
        y =
                renderDependencySection(
                        guiGraphics,
                        Lang.trs(
                                "screen.modswitch.suggests"
                        ),
                        this.selectedMod
                                .getSuggests(),
                        x,
                        y,
                        width
                );

        /*
         * CONFLICTS
         */
        y =
                renderDependencySection(
                        guiGraphics,
                        Lang.trs(
                                "screen.modswitch.conflicts"
                        ),
                        this.selectedMod
                                .getConflicts(),
                        x,
                        y,
                        width
                );

        /*
         * BREAKS
         */
        renderDependencySection(
                guiGraphics,
                Lang.trs(
                        "screen.modswitch.breaks"
                ),
                this.selectedMod
                        .getBreaks(),
                x,
                y,
                width
        );

        guiGraphics.disableScissor();

        renderDetailsScrollbar(
                guiGraphics,
                panelX,
                panelY,
                panelWidth,
                panelHeight
        );
    }

    /*
     * ============================================================
     * DEPENDENCY SECTIONS
     * ============================================================
     */

    private int renderDependencySection(
            GuiGraphics guiGraphics,
            String title,
            Map<String, List<String>> dependencies,
            int x,
            int y,
            int width
    ) {

        if (dependencies.isEmpty()) {
            return y;
        }

        guiGraphics.drawString(
                this.font,
                Component.literal(
                        title
                ),
                x,
                y,
                0xFFFFFFFF
        );

        y += 14;

        for (Map.Entry<String, List<String>> entry :
                dependencies.entrySet()) {

            String text;

            if (entry.getValue()
                    .isEmpty()) {

                text =
                        entry.getKey();

            } else {

                text =
                        entry.getKey()
                                + "  "
                                + String.join(
                                " OR ",
                                entry.getValue()
                        );
            }

            text =
                    StringUtil
                            .truncateStringIfNecessary(
                                    text,
                                    width - 8,
                                    true
                            );

            guiGraphics.drawString(
                    this.font,
                    Component.literal(
                            text
                    ),
                    x + 8,
                    y,
                    0xFF999999
            );

            y += 11;
        }

        return y + 10;
    }

    /*
     * ============================================================
     * ACTION BUTTON RENDER
     * ============================================================
     */

    private void renderActionButton(
            GuiGraphics guiGraphics,
            int mouseX,
            int mouseY,
            int x,
            int y,
            int width
    ) {

        /*
         * Use the exact same state that is shown above.
         */
        ModState state =
                getDisplayState(
                        this.selectedMod
                );

        boolean queued =
                this.changeManager
                        .isQueuedChange(
                                this.selectedMod
                        );

        String text;

        /*
         * Invalid state has absolute priority.
         */
        if (state ==
                ModState.INVALID) {

            text =
                    Lang.trs(
                            "screen.modswitch.invalid"
                    );

        } else if (state ==
                ModState.PROTECTED) {

            text =
                    Lang.trs(
                            "screen.modswitch.protected"
                    );

        } else if (queued) {

            text =
                    Lang.trs(
                            "screen.modswitch.cancel_pending"
                    );

        } else if (
                state ==
                        ModState.PENDING_DISABLE) {

            text =
                    Lang.trs(
                            "screen.modswitch.enable"
                    );

        } else if (
                state ==
                        ModState.PENDING_ENABLE) {

            text =
                    Lang.trs(
                            "screen.modswitch.disable"
                    );

        } else if (
                state ==
                        ModState.DISABLED) {

            text =
                    Lang.trs(
                            "screen.modswitch.enable"
                    );

        } else {

            text =
                    Lang.trs(
                            "screen.modswitch.disable"
                    );
        }

        boolean enabled =
                state != ModState.PROTECTED
                        && state != ModState.INVALID;

        boolean hovered =
                mouseX >= x
                        && mouseX <=
                        x + width
                        && mouseY >= y
                        && mouseY <=
                        y + ACTION_BUTTON_HEIGHT;

        int background;

        if (!enabled) {

            background =
                    0xFF252525;

        } else if (hovered) {

            background =
                    0xFF4A4A4A;

        } else {

            background =
                    0xFF353535;
        }

        guiGraphics.fill(
                x,
                y,
                x + width,
                y + ACTION_BUTTON_HEIGHT,
                background
        );

        /*
         * Only active buttons receive the hover border.
         */
        if (enabled && hovered) {

            /*
             * Top.
             */
            guiGraphics.fill(
                    x,
                    y,
                    x + width,
                    y + 1,
                    0xFFFFFFFF
            );

            /*
             * Bottom.
             */
            guiGraphics.fill(
                    x,
                    y + ACTION_BUTTON_HEIGHT - 1,
                    x + width,
                    y + ACTION_BUTTON_HEIGHT,
                    0xFFFFFFFF
            );

            /*
             * Left.
             */
            guiGraphics.fill(
                    x,
                    y,
                    x + 1,
                    y + ACTION_BUTTON_HEIGHT,
                    0xFFFFFFFF
            );

            /*
             * Right.
             */
            guiGraphics.fill(
                    x + width - 1,
                    y,
                    x + width,
                    y + ACTION_BUTTON_HEIGHT,
                    0xFFFFFFFF
            );
        }

        guiGraphics.drawCenteredString(
                this.font,
                Component.literal(
                        text
                ),
                x + width / 2,
                y + 7,
                enabled
                        ? 0xFFFFFFFF
                        : 0xFF777777
        );
    }

    /*
     * ============================================================
     * DETAILS SCROLLBAR
     * ============================================================
     */

    private void renderDetailsScrollbar(
            GuiGraphics guiGraphics,
            int panelX,
            int panelY,
            int panelWidth,
            int panelHeight
    ) {

        if (this.detailsContentHeight
                <= panelHeight) {

            return;
        }

        int scrollbarX =
                panelX
                        + panelWidth
                        - 5;

        int scrollbarHeight =
                Math.max(
                        24,
                        (int) (
                                panelHeight
                                        * (
                                        (double)
                                                panelHeight
                                                / this.detailsContentHeight
                                )
                        )
                );

        int maxScroll =
                this.detailsContentHeight
                        - panelHeight;

        int travel =
                panelHeight
                        - scrollbarHeight;

        int scrollbarY =
                panelY
                        + (
                        maxScroll == 0
                                ? 0
                                : (int) (
                                travel
                                        * (
                                        this.detailsScroll
                                                / maxScroll
                                )
                        )
                );

        /*
         * Track.
         */
        guiGraphics.fill(
                scrollbarX,
                panelY,
                scrollbarX + 3,
                panelY + panelHeight,
                0xFF191919
        );

        /*
         * Thumb.
         */
        guiGraphics.fill(
                scrollbarX,
                scrollbarY,
                scrollbarX + 3,
                scrollbarY + scrollbarHeight,
                0xFF777777
        );
    }
}