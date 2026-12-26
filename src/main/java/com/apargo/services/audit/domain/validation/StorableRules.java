package com.apargo.services.audit.domain.validation;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Blocks content MongoDB cannot store. Such an event fails the whole batch insert instead of only its own
 * record, so without these checks the batch would be retried for ever and block its partition.
 */
final class StorableRules {

    /** MongoDB supports 100 levels per document; the rest is left for the levels around the value. */
    static final int MAX_DEPTH = 90;

    private StorableRules() {
    }

    /** Checks a free-form value ({@code metadata}, a changed value, {@code error.details}). */
    static void checkValue(String field, Object value, List<String> problems) {
        String problem = problemOf(value, 1);
        if (problem != null) {
            problems.add(field + " " + problem);
        }
    }

    /** Dates are stored as epoch milliseconds, which cannot hold every {@link Instant}. */
    static void checkInstant(String field, Instant value, List<String> problems) {
        if (value == null) {
            return;
        }
        try {
            value.toEpochMilli();
        } catch (ArithmeticException e) {
            problems.add(field + " is out of range");
        }
    }

    private static String problemOf(Object value, int depth) {
        Collection<?> children;
        if (value instanceof Map<?, ?> map) {
            for (Object key : map.keySet()) {
                if (String.valueOf(key).indexOf('\0') >= 0) {
                    return "has a key with a null character";
                }
            }
            children = map.values();
        } else if (value instanceof Collection<?> collection) {
            children = collection;
        } else {
            return null;
        }
        if (depth > MAX_DEPTH) {
            return "is nested deeper than " + MAX_DEPTH + " levels";
        }
        for (Object child : children) {
            String problem = problemOf(child, depth + 1);
            if (problem != null) {
                return problem;
            }
        }
        return null;
    }
}
