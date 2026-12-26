package com.github.lunatrius.schematica.util;

import net.minecraft.entity.player.EntityPlayer;

import com.github.lunatrius.core.util.vector.Vector3i;

/** Shared geometry. The server always uses its own radius and player position. */
public final class PlacementCube {

    public static final int DEFAULT_RADIUS = 3;
    public static final int MAX_RADIUS = 16;
    public static final int DEFAULT_PER_TICK = 64;
    public static final int MAX_PER_TICK = 255;

    private PlacementCube() {}

    public static boolean enabled(int radius) {
        return radius > DEFAULT_RADIUS && radius <= MAX_RADIUS;
    }

    public static boolean inLegacyScan(Vector3i center, int x, int y, int z) {
        return Math.abs(center.x - x) <= DEFAULT_RADIUS && Math.abs(center.y - y) <= DEFAULT_RADIUS
            && Math.abs(center.z - z) <= DEFAULT_RADIUS;
    }

    public static boolean contains(EntityPlayer player, int radius, int x, int y, int z) {
        return Math.abs(Math.floor(player.posX) - x) <= radius
            && Math.abs(Math.floor(player.boundingBox.minY) - y) <= radius
            && Math.abs(Math.floor(player.posZ) - z) <= radius;
    }

    // C08 checks the clicked block, not the destination. Even a legacy corner can have a distant support.
    public static boolean beyondNormalReach(EntityPlayer player, int x, int y, int z) {
        double dx = x + 0.5 - player.posX;
        double dy = y + 0.5 - player.boundingBox.minY;
        double dz = z + 0.5 - player.posZ;
        return dx * dx + dy * dy + dz * dz >= 6 * 6;
    }
}
