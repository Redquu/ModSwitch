package com.modswitch.client;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DependencyGraph {

    private final List<ModFile> mods;

    /*
     * Direct ID lookup.
     *
     * The first discovered mod remains the deterministic provider.
     * Duplicate IDs are tracked separately and reported by
     * ChangePlan.
     */
    private final Map<String, ModFile> modsById =
            new HashMap<>();

    /*
     * IDs that occur more than once.
     */
    private final Set<String> duplicateIds =
            new LinkedHashSet<>();

    public DependencyGraph(
            List<ModFile> mods
    ) {
        this.mods =
                List.copyOf(
                        mods
                );

        for (ModFile mod :
                this.mods) {

            if (mod == null
                    || mod.getId() == null
                    || mod.getId().isBlank()) {

                continue;
            }

            ModFile previous =
                    modsById.putIfAbsent(
                            mod.getId(),
                            mod
                    );

            if (previous != null) {

                duplicateIds.add(
                        mod.getId()
                );
            }
        }
    }

    /*
     * ============================================================
     * DIRECT ID LOOKUP
     * ============================================================
     */

    public ModFile getMod(
            String id
    ) {

        if (id == null
                || id.isBlank()) {

            return null;
        }

        return modsById.get(
                id
        );
    }

    /*
     * ============================================================
     * DUPLICATE IDS
     * ============================================================
     */

    public boolean hasDuplicateIds() {

        return !duplicateIds.isEmpty();
    }

    public Set<String> getDuplicateIds() {

        return Set.copyOf(
                duplicateIds
        );
    }

    /*
     * ============================================================
     * DIRECT DEPENDENTS
     * ============================================================
     */

    public List<ModFile> getDirectDependents(
            ModFile target
    ) {

        List<ModFile> result =
                new ArrayList<>();

        if (target == null) {
            return List.of();
        }

        for (ModFile mod :
                mods) {

            if (mod == null
                    || mod == target) {

                continue;
            }

            if (dependsOn(
                    mod,
                    target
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
     * DIRECT DEPENDENCIES
     * ============================================================
     *
     * Returns only managed ModFile dependencies.
     *
     * Unknown/external dependencies are intentionally not returned
     * here. Full dependency validation is handled by ChangePlan,
     * which also checks dependencies known by Fabric Loader.
     */

    public List<ModFile> getDirectDependencies(
            ModFile mod
    ) {

        List<ModFile> result =
                new ArrayList<>();

        if (mod == null) {
            return List.of();
        }

        for (String dependencyId :
                mod.getDepends().keySet()) {

            ModFile dependency =
                    getProvider(
                            dependencyId,
                            mod
                    );

            if (dependency != null) {

                result.add(
                        dependency
                );
            }
        }

        return result.stream()
                .distinct()
                .toList();
    }

    /*
     * ============================================================
     * PROVIDER LOOKUP
     * ============================================================
     *
     * Direct managed ID has priority.
     *
     * If no managed ModFile exists, a provides alias may still
     * resolve to a managed ModFile.
     */

    public ModFile getProvider(
            String id,
            ModFile excluding
    ) {

        if (id == null
                || id.isBlank()) {

            return null;
        }

        ModFile direct =
                modsById.get(
                        id
                );

        if (direct != null
                && direct != excluding) {

            return direct;
        }

        for (ModFile candidate :
                mods) {

            if (candidate == null
                    || candidate == excluding) {

                continue;
            }

            if (candidate.getProvides()
                    .contains(
                            id
                    )) {

                return candidate;
            }
        }

        return null;
    }

    /*
     * ============================================================
     * EXTERNAL DEPENDENCIES
     * ============================================================
     *
     * A dependency may be provided by Fabric Loader outside the set
     * of ModFile instances managed by ModSwitch.
     *
     * Examples:
     *
     *     minecraft
     *     fabricloader
     *     fabric
     *
     * The important part here is that Fabric Loader's own lookup is
     * used, so "provides" aliases are recognized correctly.
     */

    public boolean isKnownExternalDependency(
            String id
    ) {

        if (id == null
                || id.isBlank()) {

            return false;
        }

        /*
         * Java is provided by the runtime rather than by a
         * Fabric ModContainer.
         */
        if ("java".equalsIgnoreCase(
                id
        )) {

            return true;
        }

        return findExternalContainer(
                id
        ) != null;
    }

    /*
     * ============================================================
     * EXTERNAL DEPENDENCY VERSION
     * ============================================================
     *
     * Returns the version known by Fabric Loader.
     *
     * Importantly, getModContainer(id) is used rather than scanning
     * getAllMods() and comparing only metadata.getId().
     *
     * This means Fabric "provides" aliases are resolved too.
     */

    public String getExternalDependencyVersion(
            String id
    ) {

        if (id == null
                || id.isBlank()) {

            return null;
        }

        /*
         * Java runtime version.
         */
        if ("java".equalsIgnoreCase(
                id
        )) {

            return System.getProperty(
                    "java.specification.version"
            );
        }

        ModContainer container =
                findExternalContainer(
                        id
                );

        if (container == null
                || container.getMetadata() == null
                || container.getMetadata()
                .getVersion() == null) {

            return null;
        }

        return container.getMetadata()
                .getVersion()
                .getFriendlyString();
    }

    /*
     * ============================================================
     * FABRIC LOADER LOOKUP
     * ============================================================
     *
     * Fabric Loader's ModContainer lookup understands its own
     * dependency/provider model, including provides aliases.
     *
     * We deliberately do not treat a managed ModFile as an
     * "external" dependency here. Managed providers are resolved
     * by getProvider().
     */

    private ModContainer findExternalContainer(
            String id
    ) {

        try {

            ModContainer container =
                    FabricLoader.getInstance()
                            .getModContainer(
                                    id
                            )
                            .orElse(null);

            if (container == null
                    || container.getMetadata() == null) {

                return null;
            }

            /*
             * If the resolved container is one of our explicitly
             * managed ModFiles, let getProvider() handle it instead.
             *
             * This also keeps external lookup semantically separate
             * from the ModSwitch-managed graph.
             */
            String resolvedId =
                    container.getMetadata()
                            .getId();

            if (resolvedId != null
                    && modsById.containsKey(
                    resolvedId
            )) {

                return null;
            }

            return container;

        } catch (Exception ignored) {

            /*
             * If Fabric Loader cannot resolve the dependency,
             * it is not known to us as external.
             */
            return null;
        }
    }

    /*
     * ============================================================
     * ALL MODS
     * ============================================================
     */

    public List<ModFile> getAllMods() {

        return List.copyOf(
                mods
        );
    }

    /*
     * ============================================================
     * INTERNAL DEPENDENCY CHECK
     * ============================================================
     */

    private boolean dependsOn(
            ModFile dependent,
            ModFile target
    ) {

        if (dependent == null
                || target == null
                || dependent == target) {

            return false;
        }

        /*
         * Direct ID.
         */
        if (dependent.getDepends()
                .containsKey(
                        target.getId()
                )) {

            return true;
        }

        /*
         * Provides alias.
         */
        for (String dependencyId :
                dependent.getDepends().keySet()) {

            if (target.getProvides()
                    .contains(
                            dependencyId
                    )) {

                return true;
            }
        }

        return false;
    }
}