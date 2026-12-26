package com.github.lunatrius.schematica.client.printer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WirelessRequestsTest {

    @Test
    public void batchesOnlyMatchingDemandFromThisPass() {
        WirelessRequests queue = new WirelessRequests();
        queue.begin(0);
        queue.missing(7);
        for (int i = 0; i < 20; i++) queue.missing(8);
        queue.missing(7);
        assertEquals(2, queue.amount(16));
        assertEquals(1, queue.amount(1));
        assertEquals(7, queue.take());
        queue.complete(false);
        queue.begin(24);
        queue.missing(7);
        for (int i = 0; i < 19; i++) queue.missing(8);
        assertEquals(16, queue.amount(16));
        assertEquals(8, queue.take());
        queue.complete(false);
        queue.begin(48);
        queue.missing(7);
        assertEquals(1, queue.amount(16));
        queue.found(7);
        assertEquals(0, queue.amount(16));
    }

    @Test
    public void unavailableMaterialsCannotStarveLaterKeys() {
        for (int interval : new int[] { 3, 22 }) {
            WirelessRequests queue = new WirelessRequests();
            int sent = 0;
            for (int tick = 0; tick < 10 * interval; tick += interval) {
                queue.begin(tick);
                for (int key = 1; key <= 5; key++) queue.missing(key);
                int key = queue.take();
                if (key >= 0) {
                    assertEquals(sent++ % 5 + 1, key);
                    queue.complete(false);
                }
            }
            assertEquals(interval == 3 ? 5 : 10, sent);
        }
    }

    @Test
    public void slowerServerStillAcceptsEveryKey() {
        for (int scan : new int[] { 1, 3 }) {
            for (int delay : new int[] { 1, 9, 13 }) {
                WirelessRequests queue = new WirelessRequests();
                int accepted = 0, previous = -4;
                int reply = -1;
                boolean busy = false;
                for (int tick = 0; tick < 240; tick++) {
                    if (tick == reply) queue.complete(busy);
                    if (tick % scan != 0 || !queue.begin(tick)) continue;
                    for (int key = 1; key <= 4; key++) queue.missing(key);
                    int key = queue.take();
                    if (key < 0) continue;
                    int serverTick = tick / 2;
                    reply = tick + delay;
                    busy = serverTick - previous < 4;
                    if (!busy) {
                        previous = serverTick;
                        accepted |= 1 << key;
                    }
                }
                assertEquals(0b11110, accepted);
            }
        }
    }

    @Test
    public void resetsAgesOnRespawnAndHonorsInventoryAndThrottle() {
        WirelessRequests queue = new WirelessRequests();
        queue.begin(72000);
        queue.missing(7);
        assertEquals(7, queue.take());
        assertFalse(queue.begin(72120)); // even a long server stall must not unlock inventory swaps
        queue.clear(); // replacing the schematic is not a server acknowledgement
        assertFalse(queue.begin(0));
        queue.complete(false);
        assertTrue(queue.begin(0));
        queue.missing(7);
        assertEquals(7, queue.take());
        queue.complete(false);
        assertTrue(queue.begin(1));
        queue.missing(8);
        assertEquals(-1, queue.take());
        queue.begin(4);
        queue.missing(8);
        queue.found(8);
        assertEquals(-1, queue.take());
    }
}
