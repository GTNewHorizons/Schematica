package com.github.lunatrius.schematica.world.schematic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.handler.ConfigurationHandler;
import com.github.lunatrius.schematica.network.message.MessageCapabilities;
import com.github.lunatrius.schematica.network.message.MessagePlaceBlock;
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

    static void run() throws ReflectiveOperationException {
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
        player.setPosition(1.5, 2, 1.5);
        player.setSneaking(true);
        player.inventory.mainInventory[0] = new ItemStack(Blocks.stone, 1);
        world.setBlock(8, 2, 1, Blocks.dirt);
        assertTrue(player.getDistanceSq(8.5, 2.5, 1.5) > 36);
        new MessagePlaceBlock(player, 8, 2, 1, 5, 0.5F).toBytes(bytes.clear());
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
        assertFalse(new MessagePlaceBlock(player, 8, 2, 1, 255, 0.5F).place(player, 16));
        assertFalse(new MessagePlaceBlock(player, 8, 2, 1, 5, Float.NaN).place(player, 16));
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
        assertFalse(request.place(player, 16));
        assertEquals(1, world.events);
        assertSame(Blocks.air, world.getBlock(9, 2, 1));
        assertEquals(1, player.getHeldItem().stackSize);
        world.deny = false;
        assertTrue(request.place(player, 16));
        assertSame(Blocks.stone, world.getBlock(9, 2, 1));
        assertNull(player.getHeldItem());
        assertFalse(request.place(player, 16));
        player.inventory.mainInventory[0] = new ItemStack(Blocks.stone);
        assertFalse(request.place(player, 16)); // already occupied
        player.capabilities.isCreativeMode = true;
        world.setBlock(9, 2, 1, Blocks.air);
        assertTrue(request.place(player, 16));
        assertSame(Blocks.stone, world.getBlock(9, 2, 1));
        assertEquals(1, player.getHeldItem().stackSize);
        bytes.release();
    }
}
