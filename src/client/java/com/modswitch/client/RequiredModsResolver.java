package com.modswitch.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class RequiredModsResolver {

    private final DependencyGraph graph;

    public RequiredModsResolver(
            DependencyGraph graph
    ) {
        this.graph = graph;
    }

    /**
     * Finds all managed mods that are required by the target
     * and are currently disabled.
     *
     * Example:
     *
     * Iris -> Sodium
     * Sodium -> ModA
     *
     * If Iris is enabled and Sodium/ModA are disabled,
     * enabling Iris returns:
     *
     * Sodium
     * ModA
     *
     * Minecraft / Fabric Loader are intentionally ignored
     * because they are not ModFile instances in our graph.
     */
    public List<ModFile> collect(
            ModFile target,
            ChangePlan plan
    ) {
        List<ModFile> result =
                new ArrayList<>();

        Set<ModFile> visited =
                new HashSet<>();

        ArrayDeque<ModFile> queue =
                new ArrayDeque<>();

        visited.add(target);
        queue.add(target);

        while (!queue.isEmpty()) {

            ModFile current =
                    queue.removeFirst();

            for (ModFile dependency :
                    graph.getDirectDependencies(current)) {

                if (!visited.add(dependency)) {
                    continue;
                }

                /*
                 * Already enabled:
                 * nothing needs to be added to the review.
                 */
                if (plan.getEffectiveState(dependency)
                        == ModState.ENABLED) {

                    continue;
                }

                /*
                 * Only disabled managed mods are relevant.
                 */
                result.add(dependency);

                /*
                 * This dependency may have dependencies of its own.
                 */
                queue.addLast(dependency);
            }
        }

        return List.copyOf(result);
    }

    /**
     * Returns only direct disabled managed dependencies.
     */
    public List<ModFile> collectDirect(
            ModFile target,
            ChangePlan plan
    ) {
        List<ModFile> result =
                new ArrayList<>();

        for (ModFile dependency :
                graph.getDirectDependencies(target)) {

            if (plan.getEffectiveState(dependency)
                    != ModState.ENABLED) {

                result.add(dependency);
            }
        }

        return List.copyOf(result);
    }
}