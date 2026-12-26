package com.github.lunatrius.schematica.client.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.creativemd.creativecore.common.packet.PacketHandler;
import com.creativemd.littletiles.client.render.LittleTilesBlockRenderHelper;
import com.creativemd.littletiles.common.blocks.BlockTile;
import com.creativemd.littletiles.common.items.ItemBlockTiles;
import com.creativemd.littletiles.common.material.LittleMaterial;
import com.creativemd.littletiles.common.packet.LittlePlacePacket;
import com.creativemd.littletiles.common.tileentity.TileEntityLittleTiles;
import com.creativemd.littletiles.common.utils.LittleTile;
import com.creativemd.littletiles.common.utils.LittleTileBlock;
import com.creativemd.littletiles.common.utils.LittleTileBlockColored;
import com.creativemd.littletiles.common.utils.LittleTileBlockPos;
import com.creativemd.littletiles.common.utils.LittleTileCutoutInfo;
import com.creativemd.littletiles.common.utils.LittleTilePlaceMode;
import com.creativemd.littletiles.common.utils.LittleTilePreview;
import com.creativemd.littletiles.common.utils.LittleTileTileEntity;
import com.creativemd.littletiles.common.utils.LittleTilesCubeObject;
import com.creativemd.littletiles.common.utils.PlacementHelper;
import com.creativemd.littletiles.common.utils.PlacementSetting;
import com.creativemd.littletiles.common.utils.small.LittleTileBox;
import com.creativemd.littletiles.common.utils.small.LittleTileSize;
import com.creativemd.littletiles.common.utils.small.LittleTileVec;

/** Tiles are compared by material, colour, shape and size. An item also remembers the spot its tile came from. */
public final class LittleTilesSupport {

    private static final String[] SPOT_TAGS = { "cVecx", "cVecy", "cVecz", "bSize", "bBox0minX", "bBox0minY",
        "bBox0minZ", "bBox0maxX", "bBox0maxY", "bBox0maxZ" };
    private static final ForgeDirection[] SIDES = { ForgeDirection.UP, ForgeDirection.SOUTH, ForgeDirection.EAST };

    private LittleTilesSupport() {}

    public static boolean isTileBlock(Block block) {
        return block instanceof BlockTile;
    }

    public static boolean isTileItem(ItemStack stack) {
        return stack.getItem() instanceof ItemBlockTiles && stack.hasTagCompound();
    }

    public static boolean itemsMatch(ItemStack stack, ItemStack target) {
        if (!isTileItem(stack)) {
            return false;
        }
        final LittleTileSize size = LittleTilePreview.getSizeFromNBT(stack.getTagCompound());
        final LittleTileSize targetSize = LittleTilePreview.getSizeFromNBT(target.getTagCompound());
        // Describing an item copies its data, and Materials compares every tile with every row.
        return size != null && targetSize != null
            && size.sizeX == targetSize.sizeX
            && size.sizeY == targetSize.sizeY
            && size.sizeZ == targetSize.sizeZ
            && describe(stack).equals(describe(target));
    }

    private static NBTTagCompound describe(ItemStack stack) {
        final NBTTagCompound tag = (NBTTagCompound) stack.getTagCompound()
            .copy();
        LittleMaterial.migrateNBT(tag);
        final LittleTileSize size = LittleTilePreview.getSizeFromNBT(tag);
        for (String key : SPOT_TAGS) {
            tag.removeTag(key);
        }
        if (size != null) {
            size.writeToNBT("size", tag);
        }
        return tag;
    }

    /** Structures such as doors are items of their own, and tiles with a tile entity carry data an item can't. */
    private static boolean isPrintable(LittleTile tile) {
        return tile instanceof LittleTileBlock && !(tile instanceof LittleTileTileEntity) && !tile.isStructureBlock;
    }

    /** LittleTiles refuses materials such as unregistered blocks. */
    public static boolean isPlaceable(ItemStack stack) {
        return PlacementHelper.hasOnlyValidMaterials(stack);
    }

    /** The tile added last, or null. A block update from the server replaces every tile with a new object. */
    public static LittleTile getLastTile(TileEntity placed) {
        final List<LittleTile> tiles = getTiles(placed);
        return tiles.isEmpty() ? null : tiles.get(tiles.size() - 1);
    }

    public static boolean isSameObject(TileEntity placed, LittleTile tile) {
        return getTiles(placed).stream()
            .anyMatch(other -> other == tile);
    }

    private static List<LittleTile> getTiles(TileEntity tile) {
        return tile instanceof TileEntityLittleTiles tiles ? new ArrayList<>(tiles.getTiles()) : new ArrayList<>();
    }

    /** The tiles of one block that the other block doesn't have. */
    public static List<LittleTile> getUnmatchedTiles(TileEntity tile, TileEntity other) {
        final List<LittleTile> unmatched = getTiles(tile);
        final List<LittleTile> candidates = getTiles(other);
        unmatched.removeIf(target -> removeMatch(candidates, target));
        return unmatched;
    }

    public static List<LittleTile> getMissingTiles(TileEntity schematic, TileEntity placed) {
        final List<LittleTile> missing = getUnmatchedTiles(schematic, placed);
        missing.removeIf(tile -> !isPrintable(tile));
        return missing;
    }

    /** The box of every unmatched tile, relative to the block. */
    public static List<AxisAlignedBB> getUnmatchedBoxes(TileEntity tile, TileEntity other) {
        final List<AxisAlignedBB> boxes = new ArrayList<>();
        for (LittleTile unmatched : getUnmatchedTiles(tile, other)) {
            boxes.add(unmatched.boundingBox.getBox());
        }
        return boxes;
    }

    public static void renderMissingTiles(IBlockAccess schematic, TileEntity placed, Block block, int x, int y, int z,
        RenderBlocks renderer) {
        final ArrayList<LittleTilesCubeObject> cubes = new ArrayList<>();
        for (LittleTile tile : getUnmatchedTiles(schematic.getTileEntity(x, y, z), placed)) {
            cubes.addAll(tile.getRenderingCubes());
        }
        LittleTilesBlockRenderHelper.renderCubes(schematic, cubes, x, y, z, block, renderer, null);
    }

    public static void addMaterials(TileEntity schematic, TileEntity placed, BiConsumer<ItemStack, Boolean> add) {
        final List<LittleTile> actual = getTiles(placed);
        for (LittleTile tile : getTiles(schematic)) {
            if (isPrintable(tile)) {
                add.accept(tile.getDrop(), removeMatch(actual, tile));
            }
        }
    }

    private static boolean removeMatch(List<LittleTile> tiles, LittleTile target) {
        for (int i = 0; i < tiles.size(); i++) {
            if (isSameTile(tiles.get(i), target)) {
                tiles.remove(i);
                return true;
            }
        }
        return false;
    }

    private static boolean isSameTile(LittleTile tile, LittleTile target) {
        if (tile.getClass() != target.getClass() || !tile.boundingBox.equals(target.boundingBox)
            || !LittleTileCutoutInfo.sameCutout(tile.getCutoutInfo(), target.getCutoutInfo())) {
            return false;
        }
        if (tile instanceof LittleTileBlock block && target instanceof LittleTileBlock targetBlock
            && (block.block != targetBlock.block || block.meta != targetBlock.meta)) {
            return false;
        }
        return !(tile instanceof LittleTileBlockColored colored)
            || colored.color == ((LittleTileBlockColored) target).color;
    }

    /** The other place modes cut or overwrite neighbouring tiles. */
    public static boolean isPlaceModeSafe(EntityPlayer player) {
        return PlacementSetting.getPlaceMode(player) == LittleTilePlaceMode.NORMAL;
    }

    public static boolean hasSpace(TileEntity placed, LittleTile tile) {
        return !(placed instanceof TileEntityLittleTiles tiles)
            || tiles.isSpaceForLittleTile(tile.boundingBox, tile.getCutoutInfo());
    }

    /**
     * Places the held tile at the target's exact spot. LittleTiles sends its own packet, so the server doesn't use the
     * player's aim, and places what the player holds.
     */
    public static boolean place(EntityPlayer player, ItemStack held, World world, int x, int y, int z,
        LittleTile target) {
        final LittleTileBlockPos pos = findPosition(held, PlacementSetting.getGrid(player), x, y, z, target);
        if (pos == null || !((ItemBlockTiles) held.getItem())
            .placeBlockAt(player, held, world, pos, true, LittleTilePlaceMode.NORMAL)) {
            return false;
        }
        PacketHandler.sendPacketToServer(new LittlePlacePacket(null, pos, true));
        return true;
    }

    /**
     * Finds the click that puts the held tile exactly where the target is. A tile touches the clicked face. Along that
     * face it moves in grid steps from the spot saved in its item, so a coarse grid can't reach every position.
     */
    static LittleTileBlockPos findPosition(ItemStack held, int grid, int x, int y, int z, LittleTile target) {
        final NBTTagCompound tag = held.getTagCompound();
        final LittleTileVec spot = tag.hasKey("bBox0minX") ? new LittleTileBox("bBox0", tag).getMinVec()
            : new LittleTileVec(0, 0, 0);
        final LittleTileBox box = target.boundingBox;
        final LittleTileSize size = box.getSize();
        for (ForgeDirection side : SIDES) {
            int hitX = -1, hitY = -1, hitZ = -1;
            for (int hit = LittleTile.minPos; hit < LittleTile.maxPos; hit++) {
                final LittleTileBox result = PlacementHelper
                    .getTilesBox(size, new LittleTileBlockPos(x, y, z, hit, hit, hit, side), true, grid, spot);
                if (result.minX == box.minX) hitX = hit;
                if (result.minY == box.minY) hitY = hit;
                if (result.minZ == box.minZ) hitZ = hit;
            }
            if (hitX >= 0 && hitY >= 0 && hitZ >= 0) {
                return new LittleTileBlockPos(x, y, z, hitX, hitY, hitZ, side);
            }
        }
        return null;
    }
}
