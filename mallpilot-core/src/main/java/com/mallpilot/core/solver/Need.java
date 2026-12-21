package com.mallpilot.core.solver;

import java.util.List;

/**
 * One thing the user wants to do, e.g. "try headphones", with the stores that can satisfy it.
 *
 * @param group      a name the order constraints refer to, e.g. "headphones"
 * @param candidates store ids that can satisfy this need; the solver picks exactly one
 * @param dwellMin   minutes spent inside, not counting the queue; null means use the store's default
 */
public record Need(String group, List<String> candidates, Integer dwellMin) {

    public Need {
        if (group == null || group.isBlank()) {
            throw new IllegalArgumentException("need.group is required");
        }
        if (candidates == null || candidates.isEmpty()) {
            throw new IllegalArgumentException("need " + group + " has no candidate stores");
        }
        candidates = List.copyOf(candidates);
        if (dwellMin != null && dwellMin < 0) {
            throw new IllegalArgumentException("need " + group + " has negative dwellMin");
        }
    }
}
