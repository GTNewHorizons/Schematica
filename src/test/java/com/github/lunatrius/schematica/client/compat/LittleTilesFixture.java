package com.github.lunatrius.schematica.client.compat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;

import com.creativemd.littletiles.LittleTiles;
import com.creativemd.littletiles.common.items.ItemBlockTiles;
import com.creativemd.littletiles.common.tileentity.TileEntityLittleTiles;
import com.creativemd.littletiles.common.utils.LittleTile;
import com.creativemd.littletiles.common.utils.LittleTileBlock;
import com.creativemd.littletiles.common.utils.LittleTileBlockColored;
import com.creativemd.littletiles.common.utils.LittleTileBlockPos;
import com.creativemd.littletiles.common.utils.PlacementHelper;
import com.creativemd.littletiles.common.utils.small.LittleTileBox;
import com.creativemd.littletiles.utils.PreviewTile;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.world.storage.Schematic;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.registry.FMLControlledNamespacedRegistry;
import cpw.mods.fml.common.registry.GameData;

/** Checks placement against LittleTiles' own code, which works out where a click puts the held tile. */
public final class LittleTilesFixture {

    private static final int BLOCK_ID = 500;

    private final EntityPlayer player = new EntityPlayer(
        new SchematicWorld(new Schematic(null, 1, 1, 1)),
        new GameProfile(UUID.randomUUID(), "Builder")) {

        @Override
        public void addChatMessage(IChatComponent message) {}

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return false;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates();
        }
    };

    private LittleTilesFixture() {}

    public static void run() throws ReflectiveOperationException {
        final Method register = FMLControlledNamespacedRegistry.class
            .getDeclaredMethod("addObjectRaw", int.class, String.class, Object.class);
        register.setAccessible(true);
        register.invoke(GameData.getBlockRegistry(), BLOCK_ID, "littletiles:BlockLittleTiles", LittleTiles.blockTile);
        register.invoke(
            GameData.getItemRegistry(),
            BLOCK_ID,
            "littletiles:BlockLittleTiles",
            new ItemBlockTiles(LittleTiles.blockTile));
        LittleTile.registerLittleTile(LittleTileBlock.class, "BlockTileBlock");
        LittleTile.registerLittleTile(LittleTileBlockColored.class, "BlockTileColored");
        final LittleTilesFixture fixture = new LittleTilesFixture();
        fixture.comparesEveryTile();
        fixture.placesTilesExactly();
    }

    private void comparesEveryTile() {
        final TileEntityLittleTiles expected = block(
            tile(1, 0, 1, 4, 4, 4),
            tile(11, 0, 1, 4, 4, 4),
            tile(1, 0, 11, 4, 4, 4),
            colored(0, 8, 0, 16, 8, 16, 0xFF0000),
            slope(11, 0, 11, 4, 4, 4));
        final TileEntityLittleTiles placed = block(tile(11, 0, 1, 4, 4, 4), colored(0, 8, 0, 16, 8, 16, 0x0000FF));
        assertTrue(LittleTilesSupport.matches(copy(expected), expected));
        assertFalse(LittleTilesSupport.matches(null, expected));
        assertFalse(LittleTilesSupport.matches(placed, expected));
        assertFalse(LittleTilesSupport.matches(expected, placed)); // extra tiles are wrong too
        assertEquals(
            4,
            LittleTilesSupport.getMissingTiles(expected, placed)
                .size());

        final int[] counts = new int[2];
        final ItemStack small = tile(5, 5, 5, 4, 4, 4).getDrop();
        LittleTilesSupport.addMaterials(
            expected,
            placed,
            (stack, done) -> { if (LittleTilesSupport.itemsMatch(stack, small)) counts[done ? 1 : 0]++; });
        assertEquals(2, counts[0]);
        assertEquals(1, counts[1]);

        assertTrue(LittleTilesSupport.itemsMatch(hammered(4, 4, 4), small));
        assertFalse(LittleTilesSupport.itemsMatch(hammered(4, 4, 2), small));
        assertFalse(LittleTilesSupport.itemsMatch(slope(5, 5, 5, 4, 4, 4).getDrop(), small));
        assertFalse(LittleTilesSupport.itemsMatch(colored(5, 5, 5, 4, 4, 4, 1).getDrop(), small));
        assertFalse(LittleTilesSupport.itemsMatch(new ItemStack(Blocks.stone), small));

        assertFalse(LittleTilesSupport.hasSpace(placed, tile(0, 0, 0, 16, 16, 16)));
        assertTrue(LittleTilesSupport.hasSpace(placed, tile(1, 0, 1, 4, 4, 4)));
    }

    private void placesTilesExactly() {
        for (int size = 1; size <= 16; size++) {
            for (int min = 0; min + size <= 16; min++) {
                final int other = 16 - size - min;
                final LittleTile target = tile(min, other, min / 2, size, size, size);
                assertPlacedExactly(target, target.getDrop());
                assertPlacedExactly(target, hammered(size, size, size));
                assertPlacedExactly(target, tile(other, 0, other, size, size, size).getDrop());
            }
        }
        final LittleTile slope = slope(3, 7, 5, 8, 8, 8);
        assertPlacedExactly(slope, slope(0, 0, 0, 8, 8, 8).getDrop());

        final LittleTile offGrid = tile(6, 6, 6, 4, 4, 4);
        assertNull(LittleTilesSupport.findPosition(hammered(4, 4, 4), 4, 0, 0, 0, offGrid));
        assertNotNull(LittleTilesSupport.findPosition(offGrid.getDrop(), 4, 0, 0, 0, offGrid));
    }

    private void assertPlacedExactly(LittleTile target, ItemStack held) {
        final LittleTileBlockPos pos = LittleTilesSupport.findPosition(held, 1, 7, 70, -9, target);
        assertNotNull(pos);
        assertEquals(7, pos.getPosX());
        assertEquals(70, pos.getPosY());
        assertEquals(-9, pos.getPosZ());
        final List<PreviewTile> placed = PlacementHelper.getPreviewTiles(this.player, held, pos, true);
        assertEquals(1, placed.size());
        assertEquals(describe(target.boundingBox), describe(placed.get(0).box));
    }

    private static String describe(LittleTileBox box) {
        return box.minX + "," + box.minY + "," + box.minZ + "," + box.maxX + "," + box.maxY + "," + box.maxZ;
    }

    private static LittleTile tile(int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
        return load(save("BlockTileBlock", x, y, z, sizeX, sizeY, sizeZ));
    }

    private static LittleTile colored(int x, int y, int z, int sizeX, int sizeY, int sizeZ, int color) {
        final NBTTagCompound tag = save("BlockTileColored", x, y, z, sizeX, sizeY, sizeZ);
        tag.setInteger("color", color);
        return load(tag);
    }

    private static LittleTile slope(int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
        final NBTTagCompound tag = save("BlockTileBlock", x, y, z, sizeX, sizeY, sizeZ);
        tag.setByte("cutoutType", (byte) 1);
        tag.setInteger("cutoutSizeX", sizeX);
        tag.setInteger("cutoutSizeY", sizeY);
        tag.setInteger("cutoutSizeZ", sizeZ);
        return load(tag);
    }

    private static NBTTagCompound save(String id, int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
        final NBTTagCompound tag = new NBTTagCompound();
        tag.setString("tID", id);
        tag.setInteger("bSize", 1);
        new LittleTileBox(x, y, z, x + sizeX, y + sizeY, z + sizeZ).writeToNBT("bBox0", tag);
        tag.setString("block", "minecraft:planks");
        tag.setInteger("meta", 1);
        return tag;
    }

    private static LittleTile load(NBTTagCompound tag) {
        final LittleTile tile = LittleTile.CreateandLoadTile(new TileEntityLittleTiles(), null, tag);
        assertNotNull(tile);
        return tile;
    }

    /** The hammer's output has a size, but no spot of its own. */
    private static ItemStack hammered(int sizeX, int sizeY, int sizeZ) {
        final ItemStack stack = tile(0, 0, 0, sizeX, sizeY, sizeZ).getDrop();
        for (String key : new String[] { "cVecx", "cVecy", "cVecz", "bBox0minX", "bBox0minY", "bBox0minZ", "bBox0maxX",
            "bBox0maxY", "bBox0maxZ" }) {
            stack.getTagCompound()
                .removeTag(key);
        }
        stack.getTagCompound()
            .setInteger("bSize", 0);
        return stack;
    }

    private static TileEntityLittleTiles block(LittleTile... tiles) {
        final TileEntityLittleTiles block = new TileEntityLittleTiles();
        for (LittleTile tile : tiles) {
            block.getTiles()
                .add(tile);
        }
        return block;
    }

    private static TileEntityLittleTiles copy(TileEntityLittleTiles block) {
        final NBTTagCompound tag = new NBTTagCompound();
        for (int i = 0; i < block.getTiles()
            .size(); i++) {
            final NBTTagCompound tile = new NBTTagCompound();
            block.getTiles()
                .get(i)
                .saveTile(tile);
            tag.setTag("t" + i, tile);
        }
        tag.setInteger(
            "tilesCount",
            block.getTiles()
                .size());
        final TileEntityLittleTiles copy = new TileEntityLittleTiles();
        copy.readFromNBT(tag);
        return copy;
    }
}
