package com.github.lunatrius.schematica.handler;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.UUID;
import java.util.function.BiFunction;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;

import com.github.lunatrius.schematica.client.util.BlockList;
import com.github.lunatrius.schematica.client.util.BlockList.WrappedItemStack;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.network.message.MessageCapabilities;
import com.github.lunatrius.schematica.network.message.MessageMaterialStock;
import com.github.lunatrius.schematica.world.storage.Schematic;
import com.mojang.authlib.GameProfile;

import appeng.api.config.Actionable;
import appeng.api.config.SecurityPermissions;
import appeng.api.features.IWirelessTermHandler;
import appeng.api.implementations.tiles.IWirelessAccessPoint;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageHelper;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Real Minecraft stacks and AE2 PlayerSource, with a controllable grid and terminal instead of a running server. */
public final class WirelessFixture {

    private final SchematicWorld world = new SchematicWorld(new Schematic(null, 16, 16, 16));
    private final EntityPlayer player = new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "Builder")) {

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
    private boolean refuseCharge;
    private SecurityPermissions denied;
    private int extractable = 4, charge = 10;
    private IGrid grid;
    private IGridNode node;
    private IWirelessAccessPoint access;
    private IWirelessTermHandler terminal;

    private static <T> T stub(Class<T> type, BiFunction<String, Object[], Object> answer) {
        return type.cast(
            Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] { type },
                (proxy, method, args) -> answer.apply(method.getName(), args)));
    }

    private WirelessFixture() {
        player.inventory.mainInventory[1] = new ItemStack(Blocks.dirt);
        terminal = stub(IWirelessTermHandler.class, (name, args) -> switch (name) {
            case "hasInfinityPower" -> false;
            case "hasPower" -> charge >= (Double) args[1];
            case "usePower" -> {
                assertSame(player.inventory.mainInventory[1], args[2]);
                if (refuseCharge) yield false;
                charge -= ((Double) args[1]).intValue();
                yield charge >= 0;
            }
            default -> throw new AssertionError(name);
        });
        ISecurityGrid security = stub(ISecurityGrid.class, (name, args) -> args[0] == player && args[1] != denied);
        access = stub(IWirelessAccessPoint.class, (name, args) -> node);
        node = stub(IGridNode.class, (name, args) -> grid);
        IItemList<?> listing = stub(IItemList.class, (name, args) -> wrap(new ItemStack(Blocks.wool, extractable, 2)));
        IMEMonitor<?> monitor = stub(IMEMonitor.class, (name, args) -> {
            if (name.equals("getStorageList")) return listing;
            PlayerSource source = (PlayerSource) args[2];
            assertSame(player, source.player);
            assertSame(access, source.via);
            IAEItemStack request = (IAEItemStack) args[0];
            if (!request.getItemStack()
                .isItemEqual(new ItemStack(Blocks.wool, 1, 2))) return null;
            assertEquals("extractItems", name);
            // Two readable storage buses reach the same subnet. Only the listing deduplicates it.
            int count = (int) Math
                .min(request.getStackSize(), args[1] == Actionable.SIMULATE ? 2 * extractable : extractable);
            if (count == 0) return null;
            if (args[1] == Actionable.MODULATE) extractable -= count;
            return wrap(new ItemStack(Blocks.wool, count, 2));
        });
        IStorageGrid storage = stub(IStorageGrid.class, (name, args) -> monitor);
        grid = stub(IGrid.class, (name, args) -> {
            if (args[0] == ISecurityGrid.class) return security;
            if (args[0] == IStorageGrid.class) return storage;
            throw new AssertionError(name);
        });
    }

    private static IAEItemStack wrap(ItemStack stack) {
        return stub(IAEItemStack.class, (name, args) -> switch (name) {
            case "getItemStack" -> stack.copy();
            case "getStackSize" -> (long) stack.stackSize;
            default -> throw new AssertionError(name);
        });
    }

    private MaterialSource connect() {
        IStorageHelper stacks = stub(IStorageHelper.class, (name, args) -> wrap((ItemStack) args[0]));
        return WirelessStock.connect(player, terminal, player.inventory.mainInventory[1], access, stacks);
    }

    private void refresh(WrappedItemStack row) {
        BlockList.refreshInventory(Collections.singletonList(row), player);
        ByteBuf reply = Unpooled.buffer();
        new MessageMaterialStock(1, new int[] { row.wirelessKey() }, connect()).toBytes(reply);
        MessageMaterialStock decoded = new MessageMaterialStock();
        decoded.fromBytes(reply);
        decoded.toBytes(reply.clear());
        assertEquals(1, reply.readInt());
        row.wireless = reply.readUnsignedByte() == 0 ? -1 : reply.readInt();
        reply.release();
    }

    public static void run() {
        ByteBuf buf = Unpooled.buffer();
        new MessageCapabilities(true, true, true).withAE2(true)
            .toBytes(buf);
        MessageCapabilities caps = new MessageCapabilities();
        caps.fromBytes(buf);
        assertTrue(caps.allowsAE2);
        caps.fromBytes(buf.slice(0, 4));
        assertFalse(caps.allowsAE2);
        buf.release();
        new WirelessFixture().checkStock();
    }

    public static void batchStock() {
        WirelessFixture fixture = new WirelessFixture();
        fixture.checkBatch();
    }

    private void checkBatch() {
        int key = MaterialSource.key(new ItemStack(Blocks.wool, 1, 2));
        extractable = charge = 112;
        connect().supply(player, key, 5, Integer.MAX_VALUE);
        assertEquals(64, player.inventory.mainInventory[5].stackSize);
        connect().supply(player, key, 6, 16); // delayed duplicate
        assertNull(player.inventory.mainInventory[6]);
        assertEquals(48, extractable);
        assertEquals(48, charge);
        player.inventory.mainInventory[5] = null;
        charge = 3;
        connect().supply(player, key, 5, 16);
        assertEquals(3, player.inventory.mainInventory[5].stackSize);
        assertEquals(45, extractable);
        assertEquals(0, charge);
        player.inventory.mainInventory[5] = null;
        // A charged terminal that won't debit still delivers, and doesn't block the next pull.
        refuseCharge = true;
        charge = 10;
        for (int i = 0; i < 2; i++) {
            player.inventory.mainInventory[5] = null;
            extractable = 7;
            connect().supply(player, key, 5, 16);
            assertEquals(7, player.inventory.mainInventory[5].stackSize);
            assertEquals(0, extractable);
        }
    }

    private void checkStock() {
        ItemStack wool = new ItemStack(Blocks.wool, 1, 2);
        int key = MaterialSource.key(wool);
        ItemStack tagged = wool.copy();
        tagged.setTagCompound(new NBTTagCompound());
        assertEquals(-1, MaterialSource.key(tagged));
        WrappedItemStack cover = new WrappedItemStack(wool);
        cover.total++; // attachment only, no ordinary placement
        assertEquals(-1, cover.wirelessKey());
        assertEquals(1, cover.missing());
        WrappedItemStack mixed = new WrappedItemStack(wool, 0, 1);
        mixed.total++; // one ordinary placement and one cover
        refresh(mixed);
        assertEquals(4, mixed.wireless);
        assertEquals(1, mixed.missing());
        tagged.getTagCompound()
            .setInteger("custom", 1);
        player.inventory.mainInventory[2] = tagged;
        refresh(mixed);
        assertEquals(1, mixed.inventory);
        assertEquals(1, mixed.missing()); // loose and wireless stock cannot both fill the same block
        WrappedItemStack row = new WrappedItemStack(wool, 3, 11);
        player.inventory.mainInventory[2] = new ItemStack(Blocks.wool, 2, 2);
        refresh(row);
        refresh(row);
        assertEquals(2, row.inventory);
        assertEquals(4, row.wireless);
        assertEquals(2, row.missing());
        assertEquals(10, charge);
        MaterialSource source = connect();
        assertNotNull(source);
        assertEquals(0, source.available(MaterialSource.key(new ItemStack(Blocks.wool, 1, 1))));
        source.supply(player, key, 5, 16);
        assertNull(player.inventory.mainInventory[5]);
        assertEquals(4, extractable);
        denied = SecurityPermissions.EXTRACT;
        refresh(row);
        assertEquals(-1, row.wireless);
        assertEquals(6, row.missing());
        denied = SecurityPermissions.INJECT; // nothing is ever put back
        assertNotNull(connect());
        denied = null;
        charge = 0;
        assertNull(connect());
        charge = 2;
        refresh(row);
        assertEquals(4, row.wireless); // real stock, not what the terminal can pay for
        charge = 10;
        player.inventory.mainInventory[2] = new ItemStack(Blocks.dirt);
        source = connect();
        source.supply(player, key, 2, 16);
        assertEquals(4, extractable);
        source.supply(player, key, 5, 1);
        source.supply(player, key, 6, 1);
        assertNull(player.inventory.mainInventory[6]);
        assertEquals(1, player.inventory.mainInventory[5].stackSize);
        assertEquals(3, extractable);
        assertEquals(9, charge);
        refresh(row);
        assertEquals(1, row.inventory);
        assertEquals(3, row.wireless);
        assertEquals(4, row.missing());
        extractable = 0;
        player.inventory.mainInventory[5] = null;
        source.supply(player, key, 5, 1);
        assertNull(player.inventory.mainInventory[5]);
        assertEquals(9, charge);
    }
}
