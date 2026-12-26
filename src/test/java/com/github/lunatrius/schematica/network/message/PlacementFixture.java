package com.github.lunatrius.schematica.network.message;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.world.BlockEvent;

import com.github.lunatrius.core.util.vector.Vector3i;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.handler.ConfigurationHandler;
import com.github.lunatrius.schematica.util.PlacementCube;
import com.github.lunatrius.schematica.world.storage.Schematic;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.common.eventhandler.EventPriority;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PlacementFixture extends SchematicWorld {

    private boolean deny;
    private int protectedX = -1;
    private int events;

    private PlacementFixture() {
        super(new Schematic(null, 16, 16, 16));
    }

    @Override
    public boolean blockExists(int x, int y, int z) {
        return x >= 0 && x < 16 && z >= 0 && z < 16 && y >= 0 && y < 16;
    }

    @Override
    public boolean canMineBlock(EntityPlayer player, int x, int y, int z) {
        return protectedX != x;
    }

    @Override
    public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
        if (captureBlockSnapshots) capturedBlockSnapshots.add(BlockSnapshot.getBlockSnapshot(this, x, y, z, flags));
        return super.setBlock(x, y, z, block, meta, flags);
    }

    @Override
    public void markAndNotifyBlock(int x, int y, int z, Chunk chunk, Block oldBlock, Block newBlock, int flags) {}

    public static void run() throws ReflectiveOperationException {
        ByteBuf bytes = Unpooled.buffer();
        MessageCapabilities capabilities = new MessageCapabilities();
        new MessageCapabilities(true, true, true).withPlacementRadius(8)
            .toBytes(bytes);
        capabilities.fromBytes(bytes);
        assertEquals(8, capabilities.placementRadius());
        for (int length : new int[] { 3, 4, 5 }) {
            capabilities.fromBytes(bytes.slice(0, length));
            assertEquals(3, capabilities.placementRadius());
        }
        assertEquals(
            3,
            capabilities.withPlacementRadius(255)
                .placementRadius());
        PlacementFixture world = new PlacementFixture();
        EntityPlayer player = new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "Builder")) {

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
        player.yOffset = 0;
        player.setPosition(0.5, 64, 0.5);
        Vector3i eye = new Vector3i(0, 65, 0);
        assertTrue(PlacementCube.inLegacyScan(eye, 0, 68, 0));
        assertFalse(PlacementCube.inLegacyScan(eye, 0, 61, 0));
        assertTrue(PlacementCube.inLegacyScan(eye, 3, 67, 3));
        assertTrue(PlacementCube.beyondNormalReach(player, 4, 67, 3));
        assertFalse(PlacementCube.beyondNormalReach(player, 3, 67, 3));
        assertTrue(PlacementCube.beyondNormalReach(player, 3, 69, 3));
        assertFalse(PlacementCube.contains(player, 4, 3, 69, 3));
        assertFalse(PlacementCube.beyondNormalReach(player, 2, 68, 3));
        assertFalse(PlacementCube.supported(new ItemStack(Blocks.ladder)));
        assertFalse(PlacementCube.matchesPlacement(world, 1, 2, 3, new ItemStack(Blocks.dirt), Blocks.farmland, 0, 1));
        ItemStack pillar = new ItemStack(Blocks.quartz_block, 1, 2);
        assertTrue(PlacementCube.supported(pillar));
        assertFalse(PlacementCube.matchesPlacement(world, 1, 2, 3, pillar, Blocks.quartz_block, 3, 1));
        assertTrue(PlacementCube.matchesPlacement(world, 1, 2, 3, pillar, Blocks.quartz_block, 3, 5));
        assertFalse(PlacementCube.supported(new ItemStack(Blocks.chest)));
        assertFalse(PlacementCube.supported(new ItemStack(Blocks.pumpkin)));
        assertTrue(PlacementCube.supported(new ItemStack(Blocks.wool)));
        world.setBlock(8, 1, 1, Blocks.snow_layer, 7, 3);
        assertFalse(PlacementCube.validSupport(world, 8, 1, 1));
        player.setPosition(1.5, 2, 1.5);
        player.setSneaking(true);
        player.inventory.mainInventory[0] = new ItemStack(Blocks.stone, 1);
        world.setBlock(8, 2, 1, Blocks.dirt);
        assertTrue(player.getDistanceSq(8.5, 2.5, 1.5) > 36);
        new MessagePlaceBlock(player, 8, 2, 1, 5).toBytes(bytes.clear());
        MessagePlaceBlock request = new MessagePlaceBlock();
        request.fromBytes(bytes);
        assertFalse(request.place(player, 16));
        ConfigurationHandler.placementRadius = 7;
        assertFalse(request.place(player, 16)); // support inside, destination outside
        ConfigurationHandler.placementRadius = 8;
        ConfigurationHandler.printerEnabled = false;
        assertFalse(request.place(player, 16));
        ConfigurationHandler.printerEnabled = true;
        player.dimension++;
        assertFalse(request.place(player, 16));
        player.dimension--;
        player.inventory.mainInventory[0] = new ItemStack(Blocks.dirt);
        assertFalse(request.place(player, 16));
        player.inventory.mainInventory[0] = new ItemStack(Blocks.stone);
        for (int x : new int[] { 8, 9 }) {
            world.protectedX = x;
            assertFalse(request.place(player, 16));
        }
        world.protectedX = -1;
        assertFalse(request.place(player, 2));
        assertFalse(new MessagePlaceBlock(player, 8, 2, 1, 255).place(player, 16));
        // No active mod container in the headless loader; attach directly to Forge's place listener list.
        Field busId = EventBus.class.getDeclaredField("busID");
        busId.setAccessible(true);
        BlockEvent.PlaceEvent.class.getConstructor()
            .newInstance()
            .getListenerList()
            .register(busId.getInt(MinecraftForge.EVENT_BUS), EventPriority.NORMAL, event -> {
                world.events++;
                if (world.deny) event.setCanceled(true);
            });
        world.deny = true;
        player.inventoryContainer.detectAndSendChanges();
        assertNotNull(request.handle(player, 122, 16)); // denial also unlocks the client
        assertEquals(1, world.events);
        assertSame(Blocks.air, world.getBlock(9, 2, 1));
        assertEquals(1, player.getHeldItem().stackSize);
        world.deny = false;
        player.inventory.mainInventory[0] = new ItemStack(Blocks.stone, 2);
        player.inventoryContainer.detectAndSendChanges();
        assertNotNull(request.handle(player, 123, 16));
        assertSame(Blocks.stone, world.getBlock(9, 2, 1));
        // The container queued the slot change before returning the reply to FML.
        assertEquals(1, ((ItemStack) player.inventoryContainer.inventoryItemStacks.get(36)).stackSize);
        assertFalse(request.place(player, 16)); // already occupied
        world.setBlock(9, 2, 1, Blocks.air);
        assertNotNull(request.handle(player, 123, 16));
        assertSame(Blocks.air, world.getBlock(9, 2, 1));
        assertEquals(1, player.getHeldItem().stackSize);
        assertNotNull(request.handle(player, 124, 16));
        assertNull(player.getHeldItem());
        player.inventory.mainInventory[0] = new ItemStack(Blocks.stone);
        player.capabilities.isCreativeMode = true;
        world.setBlock(9, 2, 1, Blocks.air);
        assertTrue(request.place(player, 16));
        assertSame(Blocks.stone, world.getBlock(9, 2, 1));
        assertEquals(1, player.getHeldItem().stackSize);
        bytes.release();
    }
}
