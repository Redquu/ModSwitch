package com.modswitch.client;

import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ChangePlan {

    private final List<ModFile> mods;
    private final DependencyGraph dependencyGraph;

    private final AffectedModsResolver affectedModsResolver;
    private final RequiredModsResolver requiredModsResolver;

    /*
     * Desired state for the current plan.
     *
     * PENDING_DISABLE:
     *     final state = DISABLED
     *
     * PENDING_ENABLE:
     *     final state = ENABLED
     */
    private final Map<ModFile, ModState> desiredStates =
            new LinkedHashMap<>();

    public ChangePlan(
            List<ModFile> mods,
            DependencyGraph dependencyGraph
    ) {
        this.mods =
                List.copyOf(
                        mods
                );

        this.dependencyGraph =
                dependencyGraph;

        this.affectedModsResolver =
                new AffectedModsResolver(
                        dependencyGraph
                );

        this.requiredModsResolver =
                new RequiredModsResolver(
                        dependencyGraph
                );
    }

    /*
     * ============================================================
     * DESIRED STATE
     * ============================================================
     */

    public void setDesiredState(
            ModFile mod,
            ModState state
    ) {

        if (mod == null) {
            return;
        }

        if (state != ModState.PENDING_DISABLE
                && state != ModState.PENDING_ENABLE) {

            throw new IllegalArgumentException(
                    "Only pending states may be stored in ChangePlan."
            );
        }

        desiredStates.put(
                mod,
                state
        );
    }

    public void clearDesiredState(
            ModFile mod
    ) {

        if (mod == null) {
            return;
        }

        desiredStates.remove(
                mod
        );
    }

    public void clearAllDesiredStates() {

        desiredStates.clear();
    }

    public boolean hasChanges() {

        return !desiredStates.isEmpty();
    }

    public int size() {

        return desiredStates.size();
    }

    public Map<ModFile, ModState>
    getDesiredStates() {

        return Map.copyOf(
                desiredStates
        );
    }

    /*
     * ============================================================
     * EFFECTIVE / FINAL STATE
     * ============================================================
     *
     * This is the central source of truth.
     *
     * Dependency, conflict and break validation must use this
     * instead of reading ModFile.state directly.
     */

    public ModState getEffectiveState(
            ModFile mod
    ) {

        if (mod == null) {
            return ModState.INVALID;
        }

        ModState desired =
                desiredStates.get(
                        mod
                );

        if (desired != null) {

            if (desired ==
                    ModState.PENDING_DISABLE) {

                return ModState.DISABLED;
            }

            if (desired ==
                    ModState.PENDING_ENABLE) {

                return ModState.ENABLED;
            }
        }

        return switch (mod.getState()) {

            case PENDING_DISABLE ->
                    ModState.DISABLED;

            case PENDING_ENABLE ->
                    ModState.ENABLED;

            default ->
                    mod.getState();
        };
    }

    public boolean willBeEnabled(
            ModFile mod
    ) {

        return getEffectiveState(
                mod
        ) == ModState.ENABLED;
    }

    /*
     * ============================================================
     * AFFECTED / REQUIRED
     * ============================================================
     */

    public List<ModFile> getAffectedMods(
            ModFile target
    ) {

        if (target == null) {
            return List.of();
        }

        return affectedModsResolver.collect(
                target,
                this
        );
    }

    public List<ModFile> getRequiredMods(
            ModFile target
    ) {

        if (target == null) {
            return List.of();
        }

        return requiredModsResolver.collect(
                target,
                this
        );
    }

    /*
     * ============================================================
     * CONFLICTS
     * ============================================================
     */

    public List<ModFile> getConflictingMods(
            ModFile target
    ) {

        if (target == null
                || !willBeEnabled(
                target
        )) {

            return List.of();
        }

        List<ModFile> result =
                new ArrayList<>();

        for (ModFile candidate :
                mods) {

            if (candidate == null
                    || candidate == target
                    || !willBeEnabled(
                    candidate
            )) {

                continue;
            }

            if (hasConflict(
                    target,
                    candidate
            )) {

                result.add(
                        candidate
                );
            }
        }

        return result.stream()
                .distinct()
                .toList();
    }

    public boolean hasConflict(
            ModFile first,
            ModFile second
    ) {

        if (first == null
                || second == null
                || first == second) {

            return false;
        }

        return declaresConflict(
                first,
                second
        )
                || declaresConflict(
                second,
                first
        );
    }

    private boolean declaresConflict(
            ModFile source,
            ModFile target
    ) {

        if (source == null
                || target == null
                || source == target) {

            return false;
        }

        List<String> directRanges =
                source.getConflicts()
                        .get(
                                target.getId()
                        );

        if (directRanges != null) {

            return matchesConflictRanges(
                    target,
                    directRanges
            );
        }

        for (Map.Entry<String, List<String>> entry :
                source.getConflicts()
                        .entrySet()) {

            String conflictId =
                    entry.getKey();

            if (!target.getProvides()
                    .contains(
                            conflictId
                    )) {

                continue;
            }

            if (matchesConflictRanges(
                    target,
                    entry.getValue()
            )) {

                return true;
            }
        }

        return false;
    }

    private boolean matchesConflictRanges(
            ModFile target,
            List<String> ranges
    ) {

        if (ranges == null
                || ranges.isEmpty()) {

            return true;
        }

        return matchesAnyVersionRange(
                target.getVersion(),
                ranges
        );
    }

    /*
     * ============================================================
     * BREAKS
     * ============================================================
     */

    public List<ModFile> getBreakingMods(
            ModFile target
    ) {

        if (target == null
                || !willBeEnabled(
                target
        )) {

            return List.of();
        }

        List<ModFile> result =
                new ArrayList<>();

        for (ModFile candidate :
                mods) {

            if (candidate == null
                    || candidate == target
                    || !willBeEnabled(
                    candidate
            )) {

                continue;
            }

            if (declaresBreak(
                    target,
                    candidate
            )
                    || declaresBreak(
                    candidate,
                    target
            )) {

                result.add(
                        candidate
                );
            }
        }

        return result.stream()
                .distinct()
                .toList();
    }

    public boolean declaresBreak(
            ModFile source,
            ModFile target
    ) {

        if (source == null
                || target == null
                || source == target) {

            return false;
        }

        List<String> ranges =
                source.getBreaks()
                        .get(
                                target.getId()
                        );

        if (ranges != null) {

            return matchesAnyVersionRange(
                    target.getVersion(),
                    ranges
            );
        }

        for (Map.Entry<String, List<String>> entry :
                source.getBreaks()
                        .entrySet()) {

            if (!target.getProvides()
                    .contains(
                            entry.getKey()
                    )) {

                continue;
            }

            if (matchesAnyVersionRange(
                    target.getVersion(),
                    entry.getValue()
            )) {

                return true;
            }
        }

        return false;
    }

    /*
     * ============================================================
     * VERSION RANGE
     * ============================================================
     */

    private boolean matchesAnyVersionRange(
            String versionString,
            List<String> ranges
    ) {

        if (versionString == null
                || versionString.isBlank()) {

            return false;
        }

        if (ranges == null
                || ranges.isEmpty()) {

            return false;
        }

        final Version version;

        try {

            version =
                    Version.parse(
                            versionString
                    );

        } catch (
                VersionParsingException exception
        ) {

            return false;
        }

        for (String range :
                ranges) {

            if (range == null
                    || range.isBlank()) {

                continue;
            }

            try {

                VersionPredicate predicate =
                        VersionPredicate.parse(
                                range
                        );

                if (predicate.test(
                        version
                )) {

                    return true;
                }

            } catch (
                    VersionParsingException exception
            ) {
                /*
                 * Another OR-entry may still be valid.
                 */
            }
        }

        return false;
    }

    /*
     * ============================================================
     * LOCAL CHANGE VALIDATION
     * ============================================================
     *
     * Used by ChangeManager when the user directly enables or
     * disables one specific mod.
     *
     * We still reuse the complete validator so there is only one
     * implementation of dependency/conflict/version rules.
     *
     * However, only issues directly concerning the changed mod
     * are returned to the caller.
     *
     * This prevents unrelated problems such as:
     *
     *     BetterF3 -> fabric
     *     Polytone -> fabric
     *
     * from appearing when the user is trying to enable:
     *
     *     Ukus Armor HUD
     */
    public ValidationResult validateChange(
            ModFile target
    ) {

        if (target == null) {

            return new ValidationResult(
                    false,
                    List.of(
                            ValidationIssue.fileError(
                                    null,
                                    Lang.trs("modswitch.error.no_mod")
                            )
                    )
            );
        }

        ValidationResult global =
                validateFinalConfiguration();

        List<ValidationIssue> relevant =
                global.issues()
                        .stream()
                        .filter(
                                issue ->
                                        issue != null
                                                && (
                                                issue.source() == target
                                                        || issue.target() == target
                                        )
                        )
                        .distinct()
                        .toList();

        return new ValidationResult(
                relevant.isEmpty(),
                relevant
        );
    }

    /*
     * ============================================================
     * FINAL CONFIGURATION
     * ============================================================
     */

    public ValidationResult
    validateFinalConfiguration() {

        List<ValidationIssue> issues =
                new ArrayList<>();

        /*
         * --------------------------------------------------------
         * DUPLICATE IDS
         * --------------------------------------------------------
         */

        if (dependencyGraph != null
                && dependencyGraph.hasDuplicateIds()) {

            for (String duplicateId :
                    dependencyGraph.getDuplicateIds()) {

                ModFile first =
                        dependencyGraph.getMod(
                                duplicateId
                        );

                ModFile second =
                        findAnotherModWithId(
                                duplicateId,
                                first
                        );

                String message;

                if (first != null
                        && second != null) {

                    message =
                            Lang.trs("modswitch.error.duplicate_id_files", duplicateId, first.getFileName(), second.getFileName());

                } else {

                    message =
                            Lang.trs("modswitch.error.duplicate_id_multiple", duplicateId);
                }

                issues.add(
                        ValidationIssue.fileError(
                                first,
                                message
                        )
                );
            }
        }

        /*
         * --------------------------------------------------------
         * REQUIRED DEPENDENCIES
         * --------------------------------------------------------
         *
         * Iterate over the original metadata so missing dependencies
         * can be detected.
         */

        for (ModFile mod :
                mods) {

            if (mod == null
                    || !willBeEnabled(
                    mod
            )) {

                continue;
            }

            for (Map.Entry<String, List<String>> dependencyEntry :
                    mod.getDepends()
                            .entrySet()) {

                String dependencyId =
                        dependencyEntry.getKey();

                List<String> ranges =
                        dependencyEntry.getValue();

                /*
                 * Managed provider.
                 */
                ModFile provider =
                        dependencyGraph.getProvider(
                                dependencyId,
                                mod
                        );

                if (provider != null) {

                    if (!willBeEnabled(
                            provider
                    )) {

                        issues.add(
                                ValidationIssue.required(
                                        mod,
                                        provider,
                                        ranges
                                )
                        );

                        continue;
                    }

                    if (!matchesRequiredDependencyRanges(
                            provider.getVersion(),
                            ranges
                    )) {

                        issues.add(
                                ValidationIssue.requiredVersion(
                                        mod,
                                        provider,
                                        ranges
                                )
                        );
                    }

                    continue;
                }

                /*
                 * External provider.
                 */
                if (dependencyGraph
                        .isKnownExternalDependency(
                                dependencyId
                        )) {

                    String externalVersion =
                            dependencyGraph
                                    .getExternalDependencyVersion(
                                            dependencyId
                                    );

                    /*
                     * No version restriction.
                     */
                    if (ranges == null
                            || ranges.isEmpty()) {

                        continue;
                    }

                    /*
                     * The dependency exists, but its version could
                     * not be determined safely.
                     */
                    if (externalVersion == null
                            || externalVersion.isBlank()) {

                        issues.add(
                                ValidationIssue.externalVersion(
                                        mod,
                                        dependencyId
                                )
                        );

                        continue;
                    }

                    if (!matchesRequiredDependencyRanges(
                            externalVersion,
                            ranges
                    )) {

                        issues.add(
                                ValidationIssue.externalVersionMismatch(
                                        mod,
                                        dependencyId,
                                        externalVersion,
                                        ranges
                                )
                        );
                    }

                    continue;
                }

                /*
                 * Truly missing dependency.
                 */
                issues.add(
                        ValidationIssue.missingDependency(
                                mod,
                                dependencyId,
                                ranges
                        )
                );
            }
        }

        /*
         * --------------------------------------------------------
         * CONFLICTS
         * --------------------------------------------------------
         */

        for (int i = 0;
             i < mods.size();
             i++) {

            ModFile first =
                    mods.get(
                            i
                    );

            if (first == null
                    || !willBeEnabled(
                    first
            )) {

                continue;
            }

            for (int j = i + 1;
                 j < mods.size();
                 j++) {

                ModFile second =
                        mods.get(
                                j
                        );

                if (second == null
                        || !willBeEnabled(
                        second
                )) {

                    continue;
                }

                if (!hasConflict(
                        first,
                        second
                )) {

                    continue;
                }

                issues.add(
                        ValidationIssue.conflict(
                                first,
                                second
                        )
                );
            }
        }

        /*
         * --------------------------------------------------------
         * BREAKS
         * --------------------------------------------------------
         */

        for (ModFile source :
                mods) {

            if (source == null
                    || !willBeEnabled(
                    source
            )) {

                continue;
            }

            for (ModFile target :
                    mods) {

                if (target == null
                        || source == target
                        || !willBeEnabled(
                        target
                )) {

                    continue;
                }

                if (!declaresBreak(
                        source,
                        target
                )) {

                    continue;
                }

                issues.add(
                        ValidationIssue.breaks(
                                source,
                                target
                        )
                );
            }
        }

        List<ValidationIssue> uniqueIssues =
                issues.stream()
                        .distinct()
                        .toList();

        return new ValidationResult(
                uniqueIssues.isEmpty(),
                uniqueIssues
        );
    }

    /*
     * ============================================================
     * DEPENDENCY VERSION MATCHING
     * ============================================================
     */

    private boolean matchesRequiredDependencyRanges(
            String versionString,
            List<String> ranges
    ) {

        if (ranges == null
                || ranges.isEmpty()) {

            return true;
        }

        return matchesAnyVersionRange(
                versionString,
                ranges
        );
    }

    /*
     * ============================================================
     * FIND DUPLICATE ID
     * ============================================================
     */

    private ModFile findAnotherModWithId(
            String id,
            ModFile excluded
    ) {

        if (id == null) {
            return null;
        }

        for (ModFile mod :
                mods) {

            if (mod == null
                    || mod == excluded) {

                continue;
            }

            if (id.equals(
                    mod.getId()
            )) {

                return mod;
            }
        }

        return null;
    }

    /*
     * ============================================================
     * DISABLE SELECTION
     * ============================================================
     */

    public SelectionValidationResult
    validateDisableSelection(
            ModFile root,
            List<ModFile> selectedAffected
    ) {

        if (root == null) {

            return new SelectionValidationResult(
                    false,
                    List.of(
                            Lang.trs("modswitch.error.no_mod")
                    )
            );
        }

        Map<ModFile, ModState> backup =
                new LinkedHashMap<>(
                        desiredStates
                );

        try {

            desiredStates.put(
                    root,
                    ModState.PENDING_DISABLE
            );

            if (selectedAffected != null) {

                for (ModFile mod :
                        selectedAffected) {

                    if (mod == null) {
                        continue;
                    }

                    desiredStates.put(
                            mod,
                            ModState.PENDING_DISABLE
                    );
                }
            }

            ValidationResult validation =
                    validateFinalConfiguration();

            return new SelectionValidationResult(
                    validation.valid(),
                    validation.errors()
            );

        } finally {

            restoreDesiredStates(
                    backup
            );
        }
    }

    /*
     * ============================================================
     * ENABLE SELECTION
     * ============================================================
     */

    public SelectionValidationResult
    validateEnableSelection(
            ModFile root,
            List<ModFile> selectedRequired
    ) {

        if (root == null) {

            return new SelectionValidationResult(
                    false,
                    List.of(
                            Lang.trs("modswitch.error.no_mod")
                    )
            );
        }

        Map<ModFile, ModState> backup =
                new LinkedHashMap<>(
                        desiredStates
                );

        try {

            desiredStates.put(
                    root,
                    ModState.PENDING_ENABLE
            );

            if (selectedRequired != null) {

                for (ModFile mod :
                        selectedRequired) {

                    if (mod == null) {
                        continue;
                    }

                    desiredStates.put(
                            mod,
                            ModState.PENDING_ENABLE
                    );
                }
            }

            ValidationResult validation =
                    validateFinalConfiguration();

            return new SelectionValidationResult(
                    validation.valid(),
                    validation.errors()
            );

        } finally {

            restoreDesiredStates(
                    backup
            );
        }
    }

    /*
     * ============================================================
     * OPERATIONS VALIDATION
     * ============================================================
     */

    public ValidationResult
    validateOperations() {

        List<ValidationIssue> issues =
                new ArrayList<>();

        /*
         * IMPORTANT:
         *
         * Apply Changes uses the FULL validation.
         *
         * Unlike validateChange(), this intentionally checks
         * the entire final configuration.
         */
        ValidationResult configuration =
                validateFinalConfiguration();

        issues.addAll(
                configuration.issues()
        );

        Map<String, ModFile> targets =
                new LinkedHashMap<>();

        for (Map.Entry<ModFile, ModState> entry :
                desiredStates.entrySet()) {

            ModFile mod =
                    entry.getKey();

            ModState state =
                    entry.getValue();

            if (mod == null
                    || state == null) {

                continue;
            }

            String fileName =
                    mod.getFileName();

            

            String target;

            /*
             * DISABLE
             */
            if (state ==
                    ModState.PENDING_DISABLE) {

                if (!ModSwitchFileOperations.isEnabledJarName(fileName)) {

                    issues.add(
                            ValidationIssue.fileError(
                                    mod,
                                    Lang.trs("modswitch.error.not_enabled_jar", mod.getName())
                            )
                    );

                    continue;
                }

                target = ModSwitchFileOperations.disabledNameFor(fileName);

            } else {

                /*
                 * ENABLE
                 */
                if (!ModSwitchFileOperations.isDisabledJarName(fileName)) {

                    issues.add(
                            ValidationIssue.fileError(
                                    mod,
                                    Lang.trs("modswitch.error.not_disabled_jar", mod.getName())
                            )
                    );

                    continue;
                }

                target = ModSwitchFileOperations.enabledNameFor(fileName);
            }

            ModFile previous =
                    targets.putIfAbsent(
                            target,
                            mod
                    );

            if (previous != null) {

                issues.add(
                        ValidationIssue.fileError(
                                mod,
                                Lang.trs("modswitch.error.same_target", previous.getName(), mod.getName())
                        )
                );
            }
        }

        List<ValidationIssue> uniqueIssues =
                issues.stream()
                        .distinct()
                        .toList();

        return new ValidationResult(
                uniqueIssues.isEmpty(),
                uniqueIssues
        );
    }

    /*
     * ============================================================
     * CHANGES
     * ============================================================
     */

    public List<Change> getChanges() {

        List<Change> result =
                new ArrayList<>();

        for (Map.Entry<ModFile, ModState> entry :
                desiredStates.entrySet()) {

            ModFile mod =
                    entry.getKey();

            ModState before =
                    getOriginalState(
                            mod
                    );

            ModState after =
                    getEffectiveState(
                            mod
                    );

            if (before == after) {
                continue;
            }

            result.add(
                    new Change(
                            mod,
                            before,
                            after
                    )
            );
        }

        return List.copyOf(
                result
        );
    }

    private ModState getOriginalState(
            ModFile mod
    ) {

        return switch (mod.getState()) {

            case PENDING_DISABLE ->
                    ModState.ENABLED;

            case PENDING_ENABLE ->
                    ModState.DISABLED;

            default ->
                    mod.getState();
        };
    }

    /*
     * ============================================================
     * RESTORE
     * ============================================================
     */

    private void restoreDesiredStates(
            Map<ModFile, ModState> backup
    ) {

        desiredStates.clear();

        desiredStates.putAll(
                backup
        );
    }

    /*
     * ============================================================
     * CHANGE
     * ============================================================
     */

    public record Change(
            ModFile mod,
            ModState before,
            ModState after
    ) {
    }

    /*
     * ============================================================
     * VALIDATION ISSUE
     * ============================================================
     */

    public record ValidationIssue(
            Type type,
            ModFile source,
            ModFile target,
            String message
    ) {

        public static ValidationIssue required(
                ModFile source,
                ModFile target,
                List<String> ranges
        ) {

            String message =
                    Lang.trs(
                            "modswitch.issue.requires_enabled",
                            source.getName(),
                            target.getName()
                    );

            if (ranges != null
                    && !ranges.isEmpty()) {

                message +=
                        Lang.trs(
                                "modswitch.issue.version_suffix",
                                formatRanges(
                                        ranges
                                )
                        );
            }

            return new ValidationIssue(
                    Type.REQUIRED,
                    source,
                    target,
                    message
            );
        }

        public static ValidationIssue required(
                ModFile source,
                ModFile target
        ) {

            return required(
                    source,
                    target,
                    List.of()
            );
        }

        public static ValidationIssue requiredVersion(
                ModFile source,
                ModFile target,
                List<String> ranges
        ) {

            return new ValidationIssue(
                    Type.REQUIRED_VERSION,
                    source,
                    target,
                    Lang.trs(
                            "modswitch.issue.requires_version",
                            source.getName(),
                            target.getName(),
                            formatRanges(
                                    ranges
                            ),
                            target.getVersion()
                    )
            );
        }

        public static ValidationIssue missingDependency(
                ModFile source,
                String dependencyId,
                List<String> ranges
        ) {

            String message =
                    Lang.trs(
                            "modswitch.issue.missing_dependency",
                            source.getName(),
                            dependencyId
                    );

            if (ranges != null
                    && !ranges.isEmpty()) {

                message +=
                        Lang.trs(
                                "modswitch.issue.version_suffix",
                                formatRanges(
                                        ranges
                                )
                        );
            }

            return new ValidationIssue(
                    Type.MISSING,
                    source,
                    null,
                    message
            );
        }

        public static ValidationIssue externalVersion(
                ModFile source,
                String dependencyId
        ) {

            return new ValidationIssue(
                    Type.EXTERNAL_VERSION,
                    source,
                    null,
                    Lang.trs(
                            "modswitch.issue.version_unknown",
                            source.getName(),
                            dependencyId
                    )
            );
        }

        public static ValidationIssue externalVersionMismatch(
                ModFile source,
                String dependencyId,
                String installedVersion,
                List<String> ranges
        ) {

            return new ValidationIssue(
                    Type.EXTERNAL_VERSION,
                    source,
                    null,
                    Lang.trs(
                            "modswitch.issue.requires_version",
                            source.getName(),
                            dependencyId,
                            formatRanges(
                                    ranges
                            ),
                            installedVersion
                    )
            );
        }

        public static ValidationIssue conflict(
                ModFile first,
                ModFile second
        ) {

            return new ValidationIssue(
                    Type.CONFLICT,
                    first,
                    second,
                    Lang.trs(
                            "modswitch.issue.conflicts",
                            first.getName(),
                            second.getName()
                    )
            );
        }

        public static ValidationIssue breaks(
                ModFile source,
                ModFile target
        ) {

            return new ValidationIssue(
                    Type.BREAKS,
                    source,
                    target,
                    Lang.trs(
                            "modswitch.issue.breaks",
                            source.getName(),
                            target.getName(),
                            target.getVersion()
                    )
            );
        }

        public static ValidationIssue fileError(
                ModFile source,
                String message
        ) {

            return new ValidationIssue(
                    Type.FILE,
                    source,
                    null,
                    message
            );
        }

        private static String formatRanges(
                List<String> ranges
        ) {

            if (ranges == null
                    || ranges.isEmpty()) {

                return "";
            }

            return String.join(
                    Lang.trs("modswitch.issue.ranges_or"),
                    ranges
            );
        }

        public enum Type {
            REQUIRED,
            REQUIRED_VERSION,
            MISSING,
            EXTERNAL_VERSION,
            CONFLICT,
            BREAKS,
            FILE
        }
    }

    /*
     * ============================================================
     * VALIDATION RESULT
     * ============================================================
     */

    public record ValidationResult(
            boolean valid,
            List<ValidationIssue> issues
    ) {

        public List<String> errors() {

            return issues.stream()
                    .map(
                            ValidationIssue::message
                    )
                    .distinct()
                    .toList();
        }
    }

    /*
     * ============================================================
     * SELECTION VALIDATION
     * ============================================================
     */

    public record SelectionValidationResult(
            boolean valid,
            List<String> errors
    ) {
    }
}