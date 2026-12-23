package com.modswitch.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AffectedModsResolver {

    private final DependencyGraph graph;

    public AffectedModsResolver(
            DependencyGraph graph
    ) {
        this.graph = graph;
    }

    /**
     * Returns the complete chain of currently enabled managed
     * mods that directly or indirectly depends on the target.
     *
     * Example:
     *
     * Sodium <- Iris <- Iris Addon
     *
     * disabling Sodium returns:
     *
     * Iris
     * Iris Addon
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

            for (ModFile dependent :
                    graph.getDirectDependents(current)) {

                if (!visited.add(dependent)) {
                    continue;
                }

                /*
                 * If the mod is already planned for disable,
                 * it does not need to be presented again.
                 */
                if (plan.getEffectiveState(dependent)
                        != ModState.ENABLED) {

                    continue;
                }

                result.add(dependent);
                queue.addLast(dependent);
            }
        }

        return List.copyOf(result);
    }

    /**
     * Returns only the first dependency level.
     */
    public List<ModFile> collectDirect(
            ModFile target,
            ChangePlan plan
    ) {
        List<ModFile> result =
                new ArrayList<>();

        for (ModFile dependent :
                graph.getDirectDependents(target)) {

            if (plan.getEffectiveState(dependent)
                    == ModState.ENABLED) {

                result.add(dependent);
            }
        }

        return List.copyOf(result);
    }
}