package com.github.lunatrius.schematica.client.printer;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WirelessRequestsTest {

    @Test
    public void unavailableMaterialsCannotStarveLaterKeys() {
        for (int interval : new int[] { 3, 22 }) {
            WirelessRequests queue = new WirelessRequests();
            int sent = 0;
            for (int tick = 0; tick < 10 * interval; tick += interval) {
                queue.begin(tick);
                for (int key = 1; key <= 5; key++) queue.missing(key);
                int key = queue.take();
                if (key >= 0) assertEquals(sent++ % 5 + 1, key);
            }
            assertEquals(interval == 3 ? 5 : 10, sent);
        }
    }

    @Test
    public void slowerServerStillAcceptsEveryKey() {
        for (int scan : new int[] { 1, 3 }) {
            for (int delay : new int[] { 9, 13 }) {
                WirelessRequests queue = new WirelessRequests();
                int accepted = 0, previous = -4;
                boolean[] busy = new boolean[240];
                for (int tick = 0; tick < busy.length - delay; tick++) {
                    if (busy[tick]) queue.backOff();
                    if (tick % scan != 0) continue;
                    queue.begin(tick);
                    for (int key = 1; key <= 4; key++) queue.missing(key);
                    int key = queue.take();
                    if (key < 0) continue;
                    int serverTick = tick / 2;
                    if (serverTick - previous < 4) busy[tick + delay] = true;
                    else {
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
        queue.begin(0);
        queue.missing(7);
        assertEquals(7, queue.take());
        queue.begin(1);
        queue.missing(8);
        assertEquals(-1, queue.take());
        queue.begin(4);
        queue.missing(8);
        queue.found(8);
        assertEquals(-1, queue.take());
    }
}
