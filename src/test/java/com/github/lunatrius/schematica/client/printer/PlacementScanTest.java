package com.github.lunatrius.schematica.client.printer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.github.lunatrius.core.util.vector.Vector3i;

public class PlacementScanTest {

    private final PlacementScan scan = new PlacementScan();
    private final Vector3i eyes = new Vector3i(0, 66, 0);
    private final Vector3i feet = new Vector3i(0, 64, 0);

    @Test
    public void scanIncludesOriginalActionsAndClipsExtraCellsToLayer() {
        List<Integer> normal = new ArrayList<>();
        List<Integer> extra = new ArrayList<>();
        PlacementScan.Visitor collect = (x, y, z, extended) -> {
            (extended ? extra : normal).add(y);
            return false;
        };
        assertTrue(scan.visit(eyes, feet, 4, 1, 80, 1, -1, 1, collect));
        assertEquals(Arrays.asList(63, 64, 65, 66, 67, 68, 69), normal);
        assertEquals(Arrays.asList(60, 61, 62), extra);
        normal.clear();
        extra.clear();
        assertTrue(scan.visit(eyes, feet, 4, 1, 80, 1, 61, 1, collect));
        assertTrue(normal.isEmpty());
        assertEquals(Arrays.asList(61), extra);
        extra.clear();
        assertTrue(scan.visit(eyes, feet, 4, 1, 80, 1, 69, 1, collect));
        assertEquals(Arrays.asList(69), normal);
        assertTrue(extra.isEmpty());
    }

    @Test
    public void nearbyAndExtendedCellsTakeTurnsWhileBothEndThePass() {
        List<Integer> visited = new ArrayList<>();
        PlacementScan.Visitor stop = (x, y, z, extended) -> {
            visited.add(x);
            return true;
        };
        for (int i = 0; i < 7; i++) assertFalse(scan.visit(eyes, feet, 4, 5, 80, 1, 64, 1, stop));
        // Only x = 4 is outside the normal scan.
        assertEquals(Arrays.asList(0, 4, 1, 4, 2, 4, 3), visited);
    }

    @Test
    public void limitCountsLocalDenialsAndWaitsForEveryReply() {
        List<Integer> cells = new ArrayList<>();
        PlacementScan.Visitor alternate = (x, y, z, extended) -> {
            cells.add(x);
            scan.attempt();
            if (x % 2 == 0) scan.sent();
            return false;
        };
        assertFalse(scan.visit(eyes, feet, 4, 5, 80, 1, 61, 3, alternate));
        assertEquals(Arrays.asList(0, 1, 2), cells);
        scan.complete();
        assertTrue(scan.waiting());
        scan.complete();
        assertFalse(scan.waiting());
        assertFalse(scan.visit(eyes, feet, 4, 5, 80, 1, 61, 3, alternate));
        assertEquals(Arrays.asList(0, 1, 2, 3, 4, 0), cells);
        assertTrue(scan.waiting());
        scan.reset();
        assertFalse(scan.waiting());
    }

    @Test
    public void nearbyCellsAreNotHeldUpByExtendedOnes() {
        List<Integer> normal = new ArrayList<>();
        PlacementScan.Visitor visitor = (x, y, z, extended) -> {
            if (extended) scan.attempt();
            else normal.add(y);
            return false;
        };
        for (int i = 1; i <= 3; i++) {
            assertFalse(scan.visit(eyes, feet, 4, 1, 80, 1, -1, 1, visitor));
            assertEquals(7 * i, normal.size());
        }
    }
}
