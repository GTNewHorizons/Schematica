package com.github.lunatrius.schematica.network.message;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;

import com.github.lunatrius.core.util.vector.Vector3i;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.handler.ConfigurationHandler;
import com.github.lunatrius.schematica.util.PlacementCube;
import com.github.lunatrius.schematica.world.storage.Schematic;
import com.mojang.authlib.GameProfile;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PlacementFixture extends SchematicWorld {

    private int protectedX = -1;

    private PlacementFixture() {
        super(new Schematic(null, 16, 16, 16));
    }

    @Override
    public boolean canMineBlock(EntityPlayer player, int x, int y, int z) {
        return protectedX != x;
    }

    public static void run() {
        ByteBuf bytes = Unpooled.buffer();
        MessageCapabilities capabilities = new MessageCapabilities();
        new MessageCapabilities(true, true, true).withPlacementLimits(8, 255)
            .toBytes(bytes);
        capabilities.fromBytes(bytes);
        assertEquals(8, capabilities.placementRadius());
        assertEquals(255, capabilities.placementsPerTick());
        for (int length : new int[] { 3, 4, 5 }) {
            capabilities.fromBytes(bytes.slice(0, length));
            assertEquals(3, capabilities.placementRadius());
        }
        assertEquals(
            3,
            capabilities.withPlacementLimits(255, 1)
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
        player.setPosition(1.5, 2, 1.5);
        player.setSneaking(true);
        player.inventory.mainInventory[0] = new ItemStack(Blocks.stone, 1);
        world.setBlock(8, 2, 1, Blocks.dirt);
        assertTrue(player.getDistanceSq(8.5, 2.5, 1.5) > 36);
        MessagePlaceBlock request = click(player, bytes, 8, 2, 1);
        assertFalse(request.canPlace(player)); // default radius
        ConfigurationHandler.placementRadius = 7;
        assertFalse(request.canPlace(player)); // support inside, destination outside
        ConfigurationHandler.placementRadius = 8;
        assertTrue(request.canPlace(player));
        ConfigurationHandler.printerEnabled = false;
        assertFalse(request.canPlace(player));
        ConfigurationHandler.printerEnabled = true;
        player.setSneaking(false);
        assertFalse(request.canPlace(player)); // would activate the block
        assertTrue(click(player, bytes, 8, 3, 1).canPlace(player)); // nothing to activate in air
        player.setSneaking(true);
        for (ItemStack other : new ItemStack[] { null, new ItemStack(Blocks.dirt) }) {
            player.inventory.mainInventory[0] = other;
            assertFalse(request.canPlace(player));
        }
        player.inventory.mainInventory[0] = new ItemStack(Items.flint_and_steel);
        assertFalse(click(player, bytes, 8, 2, 1).canPlace(player));
        player.inventory.mainInventory[0] = new ItemStack(Blocks.stone);
        for (int x : new int[] { 8, 9 }) {
            world.protectedX = x;
            assertFalse(request.canPlace(player));
        }
        world.protectedX = -1;
        for (Block block : new Block[] { Blocks.oak_stairs, Blocks.stone_slab, Blocks.chest, Blocks.sand }) {
            player.inventory.mainInventory[0] = new ItemStack(block);
            assertTrue(click(player, bytes, 8, 2, 1).canPlace(player));
        }
        ConfigurationHandler.placementsPerTick = 2;
        for (int tick : new int[] { 5, 6 }) {
            assertTrue(MessagePlaceBlock.takeBudget(player, tick));
            assertTrue(MessagePlaceBlock.takeBudget(player, tick));
            assertFalse(MessagePlaceBlock.takeBudget(player, tick));
        }
        bytes.release();
    }

    private static MessagePlaceBlock click(EntityPlayer player, ByteBuf bytes, int x, int y, int z) {
        new MessagePlaceBlock(
            player.dimension,
            new C08PacketPlayerBlockPlacement(x, y, z, 5, player.getHeldItem(), 1, 0.5F, 0.5F)).toBytes(bytes.clear());
        MessagePlaceBlock request = new MessagePlaceBlock();
        request.fromBytes(bytes);
        return request;
    }
}
