package com.github.lunatrius.schematica.client.printer;

import com.github.lunatrius.core.util.vector.Vector3i;
import com.github.lunatrius.schematica.util.PlacementCube;

/** Visits the cells around the player's eyes, then the larger cube around their feet, clipped to the schematic. */
final class PlacementScan {

    interface Visitor {

        /** Returns true to end the pass. */
        boolean visit(int x, int y, int z, boolean extended);
    }

    private int attempts;
    private int pending;
    private int nextNormal, nextExtra;
    private boolean extraFirst;

    boolean waiting() {
        return pending > 0;
    }

    /** Counts a click beyond normal reach towards the limit, whether or not it gets sent. */
    void attempt() {
        attempts++;
    }

    /** The server answers every request. */
    void sent() {
        pending++;
    }

    int attempts() {
        return attempts;
    }

    void complete() {
        if (pending > 0) pending--;
    }

    void reset() {
        pending = nextNormal = nextExtra = 0;
        extraFirst = false;
    }

    /** Nearby cells go first, unless they ended the previous pass. Returns true when every cell was visited. */
    boolean visit(Vector3i legacy, Vector3i feet, int radius, int width, int height, int length, int layer, int limit,
        Visitor visitor) {
        attempts = 0;
        Box normal = new Box(legacy, PlacementCube.DEFAULT_RADIUS, width, height, length, layer);
        if (!PlacementCube.enabled(radius)) {
            for (int i = 0; i < normal.size; i++) {
                if (visitor.visit(normal.x(i), normal.y(i), normal.z(i), false)) return false;
            }
            return true;
        }
        Box extra = new Box(feet, radius, width, height, length, layer);
        boolean extended = extraFirst;
        extraFirst = false;
        for (int pass = 0; pass < 2; pass++, extended = !extended) {
            Box box = extended ? extra : normal;
            int start = extended ? nextExtra : nextNormal;
            for (int i = 0; i < box.size; i++) {
                int cell = (start + i) % box.size;
                int x = box.x(cell), y = box.y(cell), z = box.z(cell);
                if (extended && PlacementCube.inLegacyScan(legacy, x, y, z)) continue;
                int before = attempts;
                boolean stop = visitor.visit(x, y, z, extended);
                if (!stop && attempts == before) continue;
                // Advance even after a local denial or a vanilla click rolled back by a claim.
                if (extended) nextExtra = cell + 1;
                else nextNormal = cell + 1;
                if (stop || attempts >= limit) {
                    extraFirst = !extended;
                    return false;
                }
            }
        }
        return true;
    }

    private static final class Box {

        final int x, y, z, width, depth, size;

        Box(Vector3i center, int radius, int w, int h, int d, int layer) {
            x = Math.max(0, center.x - radius);
            y = Math.max(layer < 0 ? 0 : layer, center.y - radius);
            z = Math.max(0, center.z - radius);
            int top = layer < 0 ? h : Math.min(h, layer + 1);
            width = Math.max(0, Math.min(w, center.x + radius + 1) - x);
            depth = Math.max(0, Math.min(d, center.z + radius + 1) - z);
            size = width * depth * Math.max(0, Math.min(top, center.y + radius + 1) - y);
        }

        int x(int cell) {
            return x + (cell / depth) % width;
        }

        int y(int cell) {
            return y + cell / (depth * width);
        }

        int z(int cell) {
            return z + cell % depth;
        }
    }
}
