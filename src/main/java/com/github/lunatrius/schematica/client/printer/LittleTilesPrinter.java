package com.github.lunatrius.schematica.client.printer;

import java.util.concurrent.TimeUnit;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.creativemd.littletiles.common.utils.LittleTile;
import com.github.lunatrius.schematica.client.compat.LittleTilesSupport;
import com.github.lunatrius.schematica.handler.ConfigurationHandler;

final class LittleTilesPrinter {

    private static final long ACK_TIMEOUT = TimeUnit.SECONDS.toNanos(5);

    private LittleTile predicted;
    private int x, y, z;
    private long sentAt;

    /**
     * Whether the last placed tile is still the client's prediction. The server answers every tile with an update of
     * the held slot, which would undo later changes to that slot, and sends the block after those.
     */
    boolean isWaiting(World world) {
        if (this.predicted != null && (System.nanoTime() - this.sentAt >= ACK_TIMEOUT
            || !LittleTilesSupport.isSameObject(world.getTileEntity(this.x, this.y, this.z), this.predicted))) {
            this.predicted = null;
        }
        return this.predicted != null;
    }

    /** Places the missing tiles of one block, stopping after the first unless placing instantly. */
    boolean place(PrinterInteraction interaction, TileEntity schematic, int x, int y, int z) {
        final World world = interaction.world;
        final TileEntity existing = world.getTileEntity(x, y, z);
        if (!LittleTilesSupport.isPlaceModeSafe(interaction.player)
            || (existing == null && ConfigurationHandler.placeAdjacent
                && interaction.findSupports(x, y, z).length == 0)) {
            return false;
        }
        boolean placed = false;
        for (LittleTile tile : LittleTilesSupport.getMissingTiles(schematic, existing)) {
            final ItemStack item = tile.getDrop();
            if (LittleTilesSupport.isPlaceable(item) && LittleTilesSupport.hasSpace(world.getTileEntity(x, y, z), tile)
                && interaction.selectItem(item)
                && interaction
                    .useHeldItem(held -> LittleTilesSupport.place(interaction.player, held, world, x, y, z, tile))) {
                placed = true;
                this.predicted = LittleTilesSupport.getLastTile(world.getTileEntity(x, y, z));
                this.x = x;
                this.y = y;
                this.z = z;
                this.sentAt = System.nanoTime();
                if (!ConfigurationHandler.placeInstantly) {
                    break;
                }
            }
        }
        return placed;
    }
}
