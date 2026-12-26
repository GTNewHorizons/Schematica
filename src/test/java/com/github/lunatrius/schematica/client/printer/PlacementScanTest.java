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
            return PlacementScan.Step.NEXT;
        };
        assertTrue(scan.visit(eyes, feet, 4, 1, 80, 1, -1, collect));
        assertEquals(Arrays.asList(63, 64, 65, 66, 67, 68, 69), normal);
        assertEquals(Arrays.asList(60, 61, 62), extra);
        normal.clear();
        extra.clear();
        assertTrue(scan.visit(eyes, feet, 4, 1, 80, 1, 61, collect));
        assertTrue(normal.isEmpty());
        assertEquals(Arrays.asList(61), extra);
        extra.clear();
        assertTrue(scan.visit(eyes, feet, 4, 1, 80, 1, 69, collect));
        assertEquals(Arrays.asList(69), normal);
        assertTrue(extra.isEmpty());
    }

    @Test
    public void localDenialEndsPassWithoutWaitingOrStarvingNextCell() {
        List<Integer> attempts = new ArrayList<>();
        PlacementScan.Visitor deny = (x, y, z, extended) -> {
            attempts.add(x);
            return PlacementScan.Step.STOP;
        };
        for (int i = 0; i < 5; i++) {
            assertFalse(scan.visit(eyes, feet, 4, 5, 80, 1, 64, deny));
            assertFalse(scan.waiting());
            assertEquals(i + 1, attempts.size());
        }
        assertEquals(Arrays.asList(0, 1, 2, 3, 4), attempts);
    }

    @Test
    public void noReuseBeforeCompletionAndNoStarvationAfterDenial() {
        List<Integer> clicks = new ArrayList<>();
        PlacementScan.Visitor click = (x, y, z, extended) -> {
            clicks.add(x);
            return PlacementScan.Step.REQUESTED;
        };
        scan.visit(eyes, feet, 4, 2, 80, 1, 61, click);
        assertTrue(scan.waiting());
        scan.visit(eyes, feet, 4, 2, 80, 1, 61, click);
        assertEquals(Arrays.asList(0), clicks);
        scan.complete();
        scan.visit(eyes, feet, 4, 2, 80, 1, 61, click);
        assertEquals(Arrays.asList(0, 1), clicks);
        scan.reset();
        assertFalse(scan.waiting());
    }
}
