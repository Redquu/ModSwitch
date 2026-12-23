package com.modswitch.client;

import com.modswitch.ModSwitch;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ChangeManager {

    private final List<ModFile> mods;
    private final DependencyGraph dependencyGraph;
    private final ChangePlan plan;

    /*
     * Original state before the current unsaved draft touched
     * a mod.
     */
    private final Map<ModFile, ModState> draftOriginalStates =
            new LinkedHashMap<>();

    /*
     * Real state before an already queued persistent operation.
     *
     * This map describes the current filesystem state.
     * It does NOT make ModFile.state PENDING_*.
     */
    private final Map<ModFile, ModState> queuedOriginalStates =
            new LinkedHashMap<>();

    public ChangeManager(
            List<ModFile> mods,
            DependencyGraph dependencyGraph
    ) {
        this.mods =
                List.copyOf(
                        mods
                );

        this.dependencyGraph =
                dependencyGraph;

        this.plan =
                new ChangePlan(
                        this.mods,
                        this.dependencyGraph
                );

        loadQueuedChanges();
    }

    /*
     * ============================================================
     * ACCESS
     * ============================================================
     */

    public ChangePlan getPlan() {
        return this.plan;
    }

    public boolean hasDraftChanges() {
        return !this.draftOriginalStates.isEmpty();
    }

    public boolean hasChanges() {
        return this.plan.hasChanges();
    }

    public int getChangeCount() {
        return this.plan.size();
    }

    /*
     * ============================================================
     * STATE GUARDS
     * ============================================================
     */

    public boolean isInvalid(
            ModFile mod
    ) {

        return mod != null
                && (
                mod.getState() ==
                        ModState.INVALID
                        || !mod.isValid()
        );
    }

    public boolean isProtected(
            ModFile mod
    ) {

        return mod != null
                && (
                mod.getState() ==
                        ModState.PROTECTED
                        || ModSwitch.MOD_ID.equalsIgnoreCase(
                        mod.getId()
                )
        );
    }

    private ChangePlan.ValidationIssue
    invalidModIssue(
            ModFile mod
    ) {

        String name =
                mod == null
                        ? Lang.trs("modswitch.error.requested_file")
                        : mod.getFileName();

        String details =
                mod != null
                        && mod.getErrorMessage() != null
                        && !mod.getErrorMessage().isBlank()
                        ? "\n\n" + Lang.trs("modswitch.error.invalid_mod_reason", mod.getErrorMessage())
                        : "";

        return new ChangePlan.ValidationIssue(
                ChangePlan.ValidationIssue.Type.FILE,
                mod,
                null,
                Lang.trs("modswitch.error.invalid_mod", name) + details
        );
    }

    private ChangePlan.ValidationIssue
    protectedIssue(
            ModFile mod
    ) {

        String name =
                mod == null
                        ? Lang.trs("modswitch.error.requested_mod")
                        : mod.getName();

        return new ChangePlan.ValidationIssue(
                ChangePlan.ValidationIssue.Type.FILE,
                mod,
                null,
                Lang.trs("modswitch.error.protected_mod", name)
        );
    }

    /*
     * ============================================================
     * DISABLE
     * ============================================================
     */

    public void requestDisable(
            ModFile mod
    ) {

        if (mod == null
                || isInvalid(mod)
                || isProtected(mod)) {

            return;
        }

        requestDisableInternal(
                mod
        );
    }

    private void requestDisableInternal(
            ModFile mod
    ) {

        if (mod == null
                || isInvalid(mod)
                || isProtected(mod)) {

            return;
        }

        rememberDraftState(
                mod
        );

        plan.setDesiredState(
                mod,
                ModState.PENDING_DISABLE
        );

        mod.setState(
                ModState.PENDING_DISABLE
        );
    }

    public void requestDisableChain(
            List<ModFile> modsToDisable
    ) {

        if (modsToDisable == null) {
            return;
        }

        for (ModFile mod :
                modsToDisable) {

            requestDisableInternal(
                    mod
            );
        }
    }

    /*
     * ============================================================
     * ENABLE
     * ============================================================
     */

    public void requestEnable(
            ModFile mod
    ) {

        if (mod == null
                || isInvalid(mod)
                || isProtected(mod)) {

            return;
        }

        requestEnableInternal(
                mod
        );
    }

    private void requestEnableInternal(
            ModFile mod
    ) {

        if (mod == null
                || isInvalid(mod)
                || isProtected(mod)) {

            return;
        }

        rememberDraftState(
                mod
        );

        plan.setDesiredState(
                mod,
                ModState.PENDING_ENABLE
        );

        mod.setState(
                ModState.PENDING_ENABLE
        );
    }

    public void requestEnableChain(
            List<ModFile> modsToEnable
    ) {

        if (modsToEnable == null) {
            return;
        }

        for (ModFile mod :
                modsToEnable) {

            requestEnableInternal(
                    mod
            );
        }
    }

    /*
     * ============================================================
     * REQUIRED MODS
     * ============================================================
     */

    public void requestEnableRequired(
            ModFile mod
    ) {

        if (mod == null
                || isInvalid(mod)
                || isProtected(mod)) {

            return;
        }

        /*
         * Pending Disable created by the current draft:
         *
         * Enabled
         * -> Pending Disable
         * -> Required by another mod
         *
         * should simply become:
         *
         * Enabled
         */
        if (mod.getState() ==
                ModState.PENDING_DISABLE
                && isDraftChange(
                mod
        )) {

            cancelDraftChange(
                    mod
            );

            return;
        }

        requestEnableInternal(
                mod
        );
    }

    public void requestEnableRequiredChain(
            List<ModFile> modsToEnable
    ) {

        if (modsToEnable == null) {
            return;
        }

        for (ModFile mod :
                modsToEnable) {

            requestEnableRequired(
                    mod
            );
        }
    }

    /*
     * ============================================================
     * SAFE DIRECT ACTION
     * ============================================================
     */

    public ActionResult tryRequestDisable(
            ModFile mod
    ) {

        if (mod == null) {

            return new ActionResult(
                    false,
                    List.of(
                            invalidIssue(
                                    Lang.trs("modswitch.error.no_mod")
                            )
                    )
            );
        }

        if (isInvalid(
                mod
        )) {

            return new ActionResult(
                    false,
                    List.of(
                            invalidModIssue(
                                    mod
                            )
                    )
            );
        }

        if (isProtected(
                mod
        )) {

            return new ActionResult(
                    false,
                    List.of(
                            protectedIssue(
                                    mod
                            )
                    )
            );
        }

        ModState previousState =
                mod.getState();

        ModState previousDesired =
                plan.getDesiredStates()
                        .get(
                                mod
                        );

        Map<ModFile, ModState> originalPlan =
                new LinkedHashMap<>(
                        plan.getDesiredStates()
                );

        requestDisableInternal(
                mod
        );

        /*
         * Direct action validation only reports issues related
         * to the affected change.
         *
         * Complete configuration validation still happens when
         * Apply is pressed.
         */
        ChangePlan.ValidationResult validation =
                plan.validateChange(
                        mod
                );

        if (!validation.valid()) {

            restoreSingleOperation(
                    mod,
                    previousState,
                    previousDesired,
                    originalPlan
            );

            return new ActionResult(
                    false,
                    validation.issues()
            );
        }

        return new ActionResult(
                true,
                List.of()
        );
    }

    public ActionResult tryRequestEnable(
            ModFile mod
    ) {

        if (mod == null) {

            return new ActionResult(
                    false,
                    List.of(
                            invalidIssue(
                                    Lang.trs("modswitch.error.no_mod")
                            )
                    )
            );
        }

        if (isInvalid(
                mod
        )) {

            return new ActionResult(
                    false,
                    List.of(
                            invalidModIssue(
                                    mod
                            )
                    )
            );
        }

        if (isProtected(
                mod
        )) {

            return new ActionResult(
                    false,
                    List.of(
                            protectedIssue(
                                    mod
                            )
                    )
            );
        }

        ModState previousState =
                mod.getState();

        ModState previousDesired =
                plan.getDesiredStates()
                        .get(
                                mod
                        );

        Map<ModFile, ModState> originalPlan =
                new LinkedHashMap<>(
                        plan.getDesiredStates()
                );

        requestEnableInternal(
                mod
        );

        /*
         * Direct action validation only reports issues related
         * to the affected change.
         *
         * Complete configuration validation still happens when
         * Apply is pressed.
         */
        ChangePlan.ValidationResult validation =
                plan.validateChange(
                        mod
                );

        if (!validation.valid()) {

            restoreSingleOperation(
                    mod,
                    previousState,
                    previousDesired,
                    originalPlan
            );

            return new ActionResult(
                    false,
                    validation.issues()
            );
        }

        return new ActionResult(
                true,
                List.of()
        );
    }

    private void restoreSingleOperation(
            ModFile mod,
            ModState previousState,
            ModState previousDesired,
            Map<ModFile, ModState> originalPlan
    ) {

        mod.setState(
                previousState
        );

        plan.clearDesiredState(
                mod
        );

        for (Map.Entry<ModFile, ModState> entry :
                originalPlan.entrySet()) {

            plan.setDesiredState(
                    entry.getKey(),
                    entry.getValue()
            );
        }

        if (previousDesired != null) {

            plan.setDesiredState(
                    mod,
                    previousDesired
            );
        }
    }

    private ChangePlan.ValidationIssue invalidIssue(
            String message
    ) {

        return new ChangePlan.ValidationIssue(
                ChangePlan.ValidationIssue.Type.FILE,
                null,
                null,
                message
        );
    }

    private ChangePlan.SelectionValidationResult
    invalidSelection(
            ModFile mod
    ) {

        return new ChangePlan.SelectionValidationResult(
                false,
                List.of(
                        invalidModIssue(
                                mod
                        ).message()
                )
        );
    }

    private ChangePlan.SelectionValidationResult
    protectedSelection(
            ModFile mod
    ) {

        return new ChangePlan.SelectionValidationResult(
                false,
                List.of(
                        protectedIssue(
                                mod
                        ).message()
                )
        );
    }

    /*
     * ============================================================
     * WHY IS THIS MOD CHANGING?
     * ============================================================
     *
     * Maps a changed mod to the OTHER changed mod that explains it:
     *
     *  - disabled because a mod it depends on is also being disabled
     *  - enabled because a mod that needs it is also being enabled
     *
     * Mods with no entry were simply chosen by the player.
     */
    public Map<ModFile, ModFile> explainChanges(
            List<ChangePlan.Change> changes
    ) {

        Map<ModFile, ModState> after =
                new LinkedHashMap<>();

        for (ChangePlan.Change change : changes) {

            if (change != null
                    && change.mod() != null) {

                after.put(
                        change.mod(),
                        change.after()
                );
            }
        }

        Map<ModFile, ModFile> causes =
                new LinkedHashMap<>();

        for (Map.Entry<ModFile, ModState> entry :
                after.entrySet()) {

            ModFile mod =
                    entry.getKey();

            ModState state =
                    entry.getValue();

            List<ModFile> candidates =
                    state == ModState.DISABLED
                            ? dependencyGraph.getDirectDependencies(
                            mod
                    )
                            : dependencyGraph.getDirectDependents(
                            mod
                    );

            for (ModFile candidate : candidates) {

                if (candidate != mod
                        && after.get(
                        candidate
                ) == state) {

                    causes.put(
                            mod,
                            candidate
                    );

                    break;
                }
            }
        }

        /*
         * Mutual dependency: keep one of the pair as "chosen" so the
         * list never claims that nothing was selected.
         */
        for (Map.Entry<ModFile, ModFile> entry :
                new ArrayList<>(
                        causes.entrySet()
                )) {

            ModFile cause =
                    entry.getValue();

            if (causes.get(
                    cause
            ) == entry.getKey()) {

                causes.remove(
                        entry.getKey()
                );
            }
        }

        return causes;
    }

    /*
     * ============================================================
     * DEPENDENCIES
     * ============================================================
     */

    public List<ModFile> getAffectedMods(
            ModFile mod
    ) {

        if (mod == null
                || isInvalid(mod)) {

            return List.of();
        }

        return plan.getAffectedMods(
                mod
        );
    }

    public List<ModFile> getRequiredMods(
            ModFile mod
    ) {

        if (mod == null
                || isInvalid(mod)) {

            return List.of();
        }

        return plan.getRequiredMods(
                mod
        );
    }

    public List<ModFile> getConflictingMods(
            ModFile mod
    ) {

        if (mod == null
                || isInvalid(mod)) {

            return List.of();
        }

        return plan.getConflictingMods(
                mod
        );
    }

    public List<ModFile> getBreakingMods(
            ModFile mod
    ) {

        if (mod == null
                || isInvalid(mod)) {

            return List.of();
        }

        return plan.getBreakingMods(
                mod
        );
    }

    /*
     * ============================================================
     * VALIDATION
     * ============================================================
     */

    public ChangePlan.SelectionValidationResult
    validateDisableSelection(
            ModFile root,
            List<ModFile> selectedAffected
    ) {

        if (isInvalid(
                root
        )) {

            return invalidSelection(
                    root
            );
        }

        if (isProtected(
                root
        )) {

            return protectedSelection(
                    root
            );
        }

        if (selectedAffected != null) {

            for (ModFile mod :
                    selectedAffected) {

                if (isInvalid(
                        mod
                )) {

                    return invalidSelection(
                            mod
                    );
                }

                if (isProtected(
                        mod
                )) {

                    return protectedSelection(
                            mod
                    );
                }
            }
        }

        return plan.validateDisableSelection(
                root,
                selectedAffected
        );
    }

    public ChangePlan.SelectionValidationResult
    validateEnableSelection(
            ModFile root,
            List<ModFile> selectedRequired
    ) {

        if (isInvalid(
                root
        )) {

            return invalidSelection(
                    root
            );
        }

        if (isProtected(
                root
        )) {

            return protectedSelection(
                    root
            );
        }

        if (selectedRequired != null) {

            for (ModFile mod :
                    selectedRequired) {

                if (isInvalid(
                        mod
                )) {

                    return invalidSelection(
                            mod
                    );
                }

                if (isProtected(
                        mod
                )) {

                    return protectedSelection(
                            mod
                    );
                }
            }
        }

        return plan.validateEnableSelection(
                root,
                selectedRequired
        );
    }

    public ChangePlan.ValidationResult
    validateFinalConfiguration() {

        return plan.validateFinalConfiguration();
    }

    public ChangePlan.ValidationResult
    validateOperations() {

        return plan.validateOperations();
    }

    /*
     * ============================================================
     * CANCEL DRAFT
     * ============================================================
     */

    public void cancelDraftChange(
            ModFile mod
    ) {

        if (mod == null) {
            return;
        }

        ModState original =
                draftOriginalStates.remove(
                        mod
                );

        if (original == null) {

            restoreQueuedPlanFor(
                    mod
            );

            return;
        }

        /*
         * A protected or invalid mod must never be turned into a
         * normal state by draft cancellation.
         */
        if (!isProtected(
                mod
        )
                && !isInvalid(
                mod
        )) {

            mod.setState(
                    original
            );
        }

        plan.clearDesiredState(
                mod
        );

        restoreQueuedPlanFor(
                mod
        );
    }

    /*
     * ============================================================
     * CANCEL QUEUED CHANGE
     * ============================================================
     */

    public CancelQueuedResult
    cancelQueuedChange(
            ModFile mod
    ) {

        if (mod == null) {

            return CancelQueuedResult.notFound(
                    Lang.trs("modswitch.error.no_mod")
            );
        }

        if (isInvalid(
                mod
        )) {

            return CancelQueuedResult.error(
                    invalidModIssue(
                            mod
                    ).message()
            );
        }

        if (isProtected(
                mod
        )) {

            return CancelQueuedResult.error(
                    protectedIssue(
                            mod
                    ).message()
            );
        }

        PendingChanges.Operation operation =
                findQueuedOperation(
                        mod
                );

        if (operation == null) {

            return CancelQueuedResult.notFound(
                    Lang.trs("modswitch.error.no_queued_change", mod.getName())
            );
        }

        Map<ModFile, ModState> desiredBackup =
                new LinkedHashMap<>(
                        plan.getDesiredStates()
                );

        Map<ModFile, ModState> queuedBackup =
                new LinkedHashMap<>(
                        queuedOriginalStates
                );

        ModState modStateBackup =
                mod.getState();

        try {

            /*
             * Temporarily remove the queued operation.
             */
            queuedOriginalStates.remove(
                    mod
            );

            plan.clearDesiredState(
                    mod
            );

            /*
             * Restore the actual state represented by the
             * filesystem.
             */
            if ("disable".equals(
                    operation.action()
            )) {

                mod.setState(
                        ModState.ENABLED
                );

            } else if ("enable".equals(
                    operation.action()
            )) {

                mod.setState(
                        ModState.DISABLED
                );

            } else {

                rollbackQueuedCancel(
                        desiredBackup,
                        queuedBackup,
                        mod,
                        modStateBackup
                );

                return CancelQueuedResult.error(
                        "Unknown queued operation: "
                                + operation.action()
                );
            }

            /*
             * Validate the hypothetical configuration.
             */
            ChangePlan.ValidationResult validation =
                    plan.validateFinalConfiguration();

            if (!validation.valid()) {

                rollbackQueuedCancel(
                        desiredBackup,
                        queuedBackup,
                        mod,
                        modStateBackup
                );

                return CancelQueuedResult.blocked(
                        validation.issues()
                );
            }

            /*
             * Persist cancellation.
             */
            boolean removed =
                    PendingChanges.cancelOperation(
                            operation
                    );

            if (!removed) {

                rollbackQueuedCancel(
                        desiredBackup,
                        queuedBackup,
                        mod,
                        modStateBackup
                );

                return CancelQueuedResult.error(
                        Lang.trs("modswitch.error.queue_remove_failed")
                );
            }

            return CancelQueuedResult.ok();

        } catch (IOException exception) {

            rollbackQueuedCancel(
                    desiredBackup,
                    queuedBackup,
                    mod,
                    modStateBackup
            );

            return CancelQueuedResult.error(
                    Lang.trs("modswitch.error.cancel_failed", ErrorMessages.of(exception))
            );

        } catch (RuntimeException exception) {

            rollbackQueuedCancel(
                    desiredBackup,
                    queuedBackup,
                    mod,
                    modStateBackup
            );

            return CancelQueuedResult.error(
                    ErrorMessages.of(
                            exception
                    )
            );
        }
    }

    /*
     * ============================================================
     * ROLLBACK
     * ============================================================
     */

    private void rollbackQueuedCancel(
            Map<ModFile, ModState> desiredBackup,
            Map<ModFile, ModState> queuedBackup,
            ModFile mod,
            ModState modStateBackup
    ) {

        plan.clearAllDesiredStates();

        for (Map.Entry<ModFile, ModState> entry :
                desiredBackup.entrySet()) {

            plan.setDesiredState(
                    entry.getKey(),
                    entry.getValue()
            );
        }

        queuedOriginalStates.clear();

        queuedOriginalStates.putAll(
                queuedBackup
        );

        mod.setState(
                modStateBackup
        );
    }

    /*
     * ============================================================
     * FIND QUEUED OPERATION
     * ============================================================
     */

    private PendingChanges.Operation
    findQueuedOperation(
            ModFile mod
    ) {

        try {

            PendingChanges.Loaded loaded =
                    PendingChanges.load();

            if (loaded == null
                    || loaded.operations() == null) {

                return null;
            }

            for (PendingChanges.Operation operation :
                    loaded.operations()) {

                if (operation == null) {
                    continue;
                }

                if (operation.file()
                        .equals(
                                mod.getFileName()
                        )) {

                    return operation;
                }
            }

            return null;

        } catch (IOException exception) {

            throw new RuntimeException(
                    Lang.trs("modswitch.error.read_pending"),
                    exception
            );
        }
    }

    /*
     * ============================================================
     * DISCARD DRAFT
     * ============================================================
     */

    public void discardDraft() {

        for (Map.Entry<ModFile, ModState> entry :
                new ArrayList<>(
                        draftOriginalStates.entrySet()
                )) {

            ModFile mod =
                    entry.getKey();

            if (!isProtected(
                    mod
            )
                    && !isInvalid(
                    mod
            )) {

                mod.setState(
                        entry.getValue()
                );
            }

            plan.clearDesiredState(
                    mod
            );
        }

        draftOriginalStates.clear();

        restoreQueuedPlan();
    }

    /*
     * ============================================================
     * APPLY / ARM
     * ============================================================
     */

    public void arm() {

        ChangePlan.ValidationResult validation =
                plan.validateOperations();

        if (!validation.valid()) {

            throw new IllegalStateException(
                    String.join(
                            "\n",
                            validation.errors()
                    )
            );
        }

        List<PendingChanges.Operation> operations =
                buildOperations();

        if (operations.isEmpty()) {
            return;
        }

        try {

            PendingChanges.save(
                    operations,
                    true
            );

            PendingChanges.launchHelper(
                    operations
            );

            /*
             * The draft is now persistent.
             */
            draftOriginalStates.clear();

            queuedOriginalStates.clear();

            /*
             * Filesystem is still unchanged until the helper
             * performs the operations.
             */
            for (PendingChanges.Operation operation :
                    operations) {

                ModFile mod =
                        findModByFileName(
                                operation.file()
                        );

                if (mod == null
                        || isProtected(
                        mod
                )
                        || isInvalid(
                        mod
                )) {

                    continue;
                }

                if ("disable".equals(
                        operation.action()
                )) {

                    queuedOriginalStates.put(
                            mod,
                            ModState.ENABLED
                    );

                    mod.setState(
                            ModState.ENABLED
                    );

                    plan.setDesiredState(
                            mod,
                            ModState.PENDING_DISABLE
                    );

                } else if ("enable".equals(
                        operation.action()
                )) {

                    queuedOriginalStates.put(
                            mod,
                            ModState.DISABLED
                    );

                    mod.setState(
                            ModState.DISABLED
                    );

                    plan.setDesiredState(
                            mod,
                            ModState.PENDING_ENABLE
                    );
                }
            }

        } catch (IOException exception) {

            throw new RuntimeException(
                    Lang.trs("modswitch.error.arm"),
                    exception
            );
        }
    }

    /*
     * ============================================================
     * MOD LOOKUP
     * ============================================================
     */

    private List<PendingChanges.Operation>
    buildOperations() {

        List<PendingChanges.Operation> operations =
                new ArrayList<>();

        for (Map.Entry<ModFile, ModState> entry :
                plan.getDesiredStates()
                        .entrySet()) {

            ModFile mod =
                    entry.getKey();

            ModState state =
                    entry.getValue();

            if (mod == null
                    || state == null
                    || isProtected(
                    mod
            )
                    || isInvalid(
                    mod
            )) {

                continue;
            }

            String fileName =
                    mod.getFileName();

            final String action;
            final String target;

            if (state == ModState.PENDING_DISABLE
                    && ModSwitchFileOperations
                    .isEnabledJarName(
                            fileName
                    )) {

                action = "disable";

                target =
                        ModSwitchFileOperations
                                .disabledNameFor(
                                        fileName
                                );

            } else if (state == ModState.PENDING_ENABLE
                    && ModSwitchFileOperations
                    .isDisabledJarName(
                            fileName
                    )) {

                action = "enable";

                target =
                        ModSwitchFileOperations
                                .enabledNameFor(
                                        fileName
                                );

            } else {

                continue;
            }

            final String sha256;

            try {

                sha256 =
                        ModSwitchFileOperations
                                .sha256(
                                        mod.getFile()
                                );

            } catch (IOException exception) {

                throw new IllegalStateException(
                        "Could not calculate SHA-256 for "
                                + fileName,
                        exception
                );
            }

            operations.add(
                    new PendingChanges.Operation(
                            action,
                            fileName,
                            target,
                            sha256
                    )
            );
        }

        return List.copyOf(
                operations
        );
    }

    private ModFile findModByFileName(
            String fileName
    ) {

        if (fileName == null) {
            return null;
        }

        for (ModFile mod :
                mods) {

            if (mod == null) {
                continue;
            }

            if (mod.getFileName()
                    .equals(
                            fileName
                    )) {

                return mod;
            }
        }

        return null;
    }

    /*
     * ============================================================
     * DRAFT BOOKKEEPING
     * ============================================================
     */

    private void rememberDraftState(
            ModFile mod
    ) {

        if (mod == null
                || isProtected(
                mod
        )
                || isInvalid(
                mod
        )) {

            return;
        }

        draftOriginalStates.putIfAbsent(
                mod,
                normalizeState(
                        mod.getState()
                )
        );
    }

    private ModState normalizeState(
            ModState state
    ) {

        if (state == null) {
            return ModState.INVALID;
        }

        return switch (state) {

            case PENDING_DISABLE ->
                    ModState.ENABLED;

            case PENDING_ENABLE ->
                    ModState.DISABLED;

            default ->
                    state;
        };
    }

    /*
     * ============================================================
     * LOAD + RECONCILE QUEUED CHANGES
     * ============================================================
     */

    private void loadQueuedChanges() {

        try {

            PendingChanges.Loaded loaded =
                    PendingChanges.load();

            if (loaded == null
                    || loaded.operations() == null
                    || loaded.operations().isEmpty()) {

                return;
            }

            List<PendingChanges.Operation> operations =
                    new ArrayList<>(
                            loaded.operations()
                    );

            for (PendingChanges.Operation operation :
                    operations) {

                if (operation == null) {
                    continue;
                }

                /*
                 * FIRST:
                 * check the actual filesystem.
                 */
                if (isOperationAlreadyCompleted(
                        operation
                )) {

                    try {

                        PendingChanges.cancelOperation(
                                operation
                        );

                    } catch (IOException exception) {

                        ModSwitch.LOGGER.warn(
                                "ModSwitch: Could not remove completed "
                                        + "pending operation for "
                                        + operation.file()
                        );

                        ModSwitch.LOGGER.warn("Details:", exception);
                    }

                    continue;
                }

                /*
                 * SECOND:
                 * find the mod.
                 */
                ModFile mod =
                        findModByFileName(
                                operation.file()
                        );

                if (mod == null) {
                    continue;
                }

                /*
                 * Protected or invalid mods must never become
                 * pending.
                 */
                if (isProtected(
                        mod
                )
                        || isInvalid(
                        mod
                )) {

                    ModSwitch.LOGGER.warn(
                            "ModSwitch: Ignoring queued operation for "
                                    + "protected/invalid mod "
                                    + mod.getFileName()
                    );

                    continue;
                }

                /*
                 * STILL PENDING: DISABLE
                 */
                if ("disable".equals(
                        operation.action()
                )) {

                    queuedOriginalStates.put(
                            mod,
                            ModState.ENABLED
                    );

                    mod.setState(
                            ModState.ENABLED
                    );

                    plan.setDesiredState(
                            mod,
                            ModState.PENDING_DISABLE
                    );

                    continue;
                }

                /*
                 * STILL PENDING: ENABLE
                 */
                if ("enable".equals(
                        operation.action()
                )) {

                    queuedOriginalStates.put(
                            mod,
                            ModState.DISABLED
                    );

                    mod.setState(
                            ModState.DISABLED
                    );

                    plan.setDesiredState(
                            mod,
                            ModState.PENDING_ENABLE
                    );
                }
            }

        } catch (Exception exception) {

            ModSwitch.LOGGER.warn(
                    "ModSwitch: Could not load pending changes."
            );

            ModSwitch.LOGGER.warn("Details:", exception);
        }
    }

    /*
     * ============================================================
     * RESTORE QUEUED PLAN
     * ============================================================
     */

    private boolean isOperationAlreadyCompleted(
            PendingChanges.Operation operation
    ) {

        if (operation == null) {

            return false;
        }

        return ModSwitchFileOperations.isAlreadyCompleted(
                ModPaths.getModsDirectory(),
                operation.file(),
                operation.target(),
                operation.sha256()
        );
    }

    private void restoreQueuedPlan() {

        for (ModFile mod :
                queuedOriginalStates.keySet()) {

            if (mod == null
                    || isProtected(
                    mod
            )
                    || isInvalid(
                    mod
            )) {

                continue;
            }

            if (draftOriginalStates.containsKey(
                    mod
            )) {

                continue;
            }

            PendingChanges.Operation operation =
                    findQueuedOperation(
                            mod
                    );

            if (operation == null) {
                continue;
            }

            restoreQueuedPlanForOperation(
                    mod,
                    operation
            );
        }
    }

    private void restoreQueuedPlanFor(
            ModFile mod
    ) {

        if (mod == null
                || isProtected(
                mod
        )
                || isInvalid(
                mod
        )) {

            return;
        }

        if (!queuedOriginalStates.containsKey(
                mod
        )) {

            return;
        }

        PendingChanges.Operation operation =
                findQueuedOperation(
                        mod
                );

        if (operation == null) {
            return;
        }

        restoreQueuedPlanForOperation(
                mod,
                operation
        );
    }

    private void restoreQueuedPlanForOperation(
            ModFile mod,
            PendingChanges.Operation operation
    ) {

        if ("disable".equals(
                operation.action()
        )) {

            plan.setDesiredState(
                    mod,
                    ModState.PENDING_DISABLE
            );

        } else if ("enable".equals(
                operation.action()
        )) {

            plan.setDesiredState(
                    mod,
                    ModState.PENDING_ENABLE
            );
        }
    }

    /*
     * ============================================================
     * STATE INFORMATION
     * ============================================================
     */

    public boolean isDraftChange(
            ModFile mod
    ) {

        return mod != null
                && draftOriginalStates.containsKey(
                mod
        );
    }

    public boolean isQueuedChange(
            ModFile mod
    ) {

        return mod != null
                && queuedOriginalStates.containsKey(
                mod
        );
    }

    /*
     * ============================================================
     * ACTION RESULT
     * ============================================================
     */

    public record ActionResult(
            boolean success,
            List<ChangePlan.ValidationIssue> issues
    ) {

        public List<String> errors() {

            return issues.stream()
                    .map(
                            ChangePlan.ValidationIssue::message
                    )
                    .distinct()
                    .toList();
        }
    }

    /*
     * ============================================================
     * CANCEL QUEUED RESULT
     * ============================================================
     */

    public record CancelQueuedResult(
            Status status,
            List<ChangePlan.ValidationIssue> issues,
            String message
    ) {

        public enum Status {
            SUCCESS,
            BLOCKED,
            NOT_FOUND,
            ERROR
        }

        public static CancelQueuedResult ok() {

            return new CancelQueuedResult(
                    Status.SUCCESS,
                    List.of(),
                    null
            );
        }

        public static CancelQueuedResult blocked(
                List<ChangePlan.ValidationIssue> issues
        ) {

            return new CancelQueuedResult(
                    Status.BLOCKED,
                    issues == null
                            ? List.of()
                            : List.copyOf(
                            issues
                    ),
                    null
            );
        }

        public static CancelQueuedResult notFound(
                String message
        ) {

            return new CancelQueuedResult(
                    Status.NOT_FOUND,
                    List.of(),
                    message
            );
        }

        public static CancelQueuedResult error(
                String message
        ) {

            return new CancelQueuedResult(
                    Status.ERROR,
                    List.of(),
                    message
            );
        }

        public boolean success() {

            return status ==
                    Status.SUCCESS;
        }

        public boolean blocked() {

            return status ==
                    Status.BLOCKED;
        }

        public List<String> errors() {

            return issues.stream()
                    .map(
                            ChangePlan.ValidationIssue::message
                    )
                    .distinct()
                    .toList();
        }
    }
}