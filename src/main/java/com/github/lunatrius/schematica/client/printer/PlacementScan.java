package com.github.lunatrius.schematica.client.printer;

import com.github.lunatrius.core.util.vector.Vector3i;
import com.github.lunatrius.schematica.util.PlacementCube;

/** The normal eye-centered scan and optional feet-centered extension, each clipped to the schematic. */
final class PlacementScan {

    enum Step {
        NEXT,
        STOP,
        REQUESTED
    }

    interface Visitor {

        Step visit(int x, int y, int z, boolean extended);
    }

    private boolean waiting;
    private int next;

    boolean waiting() {
        return waiting;
    }

    void complete() {
        waiting = false;
    }

    void reset() {
        waiting = false;
        next = 0;
    }

    boolean visit(Vector3i legacy, Vector3i feet, int radius, int width, int height, int length, int layer,
        Visitor visitor) {
        if (waiting) return false;
        Box normal = new Box(legacy, PlacementCube.DEFAULT_RADIUS, width, height, length, layer);
        Box extra = PlacementCube.enabled(radius) ? new Box(feet, radius, width, height, length, layer) : null;
        int count = normal.size + (extra == null ? 0 : extra.size);
        for (int i = 0; i < count; i++) {
            int index = (next + i) % count;
            boolean extended = index >= normal.size;
            Box box = extended ? extra : normal;
            int cell = extended ? index - normal.size : index;
            int y = box.y + cell / (box.depth * box.width);
            int x = box.x + (cell / box.depth) % box.width;
            int z = box.z + cell % box.depth;
            if (extended && PlacementCube.inLegacyScan(legacy, x, y, z)) continue;
            Step step = visitor.visit(x, y, z, extended);
            if (step != Step.NEXT) {
                // Advance even after a local denial or a vanilla click rolled back by a claim.
                if (extra != null) next = index + 1;
                waiting = step == Step.REQUESTED;
                return false;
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
    }
}
