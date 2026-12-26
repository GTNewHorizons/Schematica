package com.github.lunatrius.schematica.client.printer;

import java.util.HashMap;
import java.util.Map;

/** One candidate per printer pass. Prioritize untried keys, then retry the oldest miss first. */
final class WirelessRequests {

    private final Map<Integer, Integer> attempts = new HashMap<>();
    private int tick;
    private int nextSend;
    private boolean waiting;
    private int interval = 4;
    private int candidate = -1;
    private int demand;
    private int oldest;

    // Replacing a schematic resets priorities, not an outstanding inventory transaction.
    void clear() {
        attempts.clear();
        nextSend = 0;
        interval = 4;
        candidate = -1;
    }

    boolean begin(int now) {
        // Discard old attempts on respawn or after five seconds without requests.
        if (now < tick || (nextSend != 0 && now - nextSend > 100)) clear();
        tick = now;
        candidate = -1;
        oldest = Integer.MAX_VALUE;
        return !waiting;
    }

    void missing(int key) {
        if (tick < nextSend) return;
        Integer previous = attempts.get(key);
        if (previous != null && tick - previous < 20) return;
        int priority = previous == null ? Integer.MIN_VALUE : previous;
        if (priority < oldest) {
            candidate = key;
            oldest = priority;
            demand = 1;
        } else if (key == candidate) {
            demand++;
        }
    }

    void found(int key) {
        attempts.remove(key);
        if (candidate == key) {
            candidate = -1;
            oldest = Integer.MAX_VALUE;
        }
    }

    // Slow the entire queue, so a slower server doesn't reject the same keys on each pass.
    void complete(boolean busy) {
        waiting = false;
        if (busy) {
            interval = Math.min(20, interval * 2);
            nextSend = tick + interval;
        }
    }

    // Only count eligible cells for the selected item in this pass; never prefetch the whole schematic.
    int amount(int limit) {
        return candidate < 0 ? 0 : Math.min(limit, demand);
    }

    int take() {
        int key = candidate;
        if (key >= 0) {
            waiting = true;
            attempts.put(key, tick);
            nextSend = tick + interval;
            candidate = -1;
        }
        return key;
    }
}
