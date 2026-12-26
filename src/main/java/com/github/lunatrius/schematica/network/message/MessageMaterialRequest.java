package com.github.lunatrius.schematica.network.message;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.lunatrius.schematica.handler.ConfigurationHandler;
import com.github.lunatrius.schematica.handler.MaterialSource;
import com.github.lunatrius.schematica.handler.WirelessStock;
import com.github.lunatrius.schematica.reference.Mods;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class MessageMaterialRequest implements IMessage, IMessageHandler<MessageMaterialRequest, IMessage> {

    public static final int MAX_ROWS = 64;
    public static final int QUERY = -1;
    // Printer replies use negative tokens; Materials queries use nonnegative ones.
    static final int BUSY = -1, COMPLETE = -2;
    private static final Map<EntityPlayerMP, Integer> lastRequest = new WeakHashMap<>();
    // Queries send a token, withdrawals an amount.
    private int tokenOrAmount, slot;
    private int[] keys;

    public MessageMaterialRequest() {}

    public MessageMaterialRequest(int tokenOrAmount, int slot, int... keys) {
        this.tokenOrAmount = tokenOrAmount;
        this.slot = slot;
        this.keys = keys;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() < 6) return;
        tokenOrAmount = buf.readInt();
        slot = buf.readByte();
        int count = buf.readUnsignedByte();
        if (count > MAX_ROWS || count == 0 || (slot != QUERY && count != 1) || buf.readableBytes() < 4 * count) return;
        keys = new int[count];
        for (int i = 0; i < count; i++) keys[i] = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(tokenOrAmount)
            .writeByte(slot)
            .writeByte(keys.length);
        for (int key : keys) buf.writeInt(key);
    }

    @Override
    public IMessage onMessage(MessageMaterialRequest request, MessageContext ctx) {
        // Forge 1.7.10 dispatches ordinary (non-priority) packets on the server tick.
        EntityPlayerMP player = ctx.getServerHandler().playerEntity;
        if (request.keys == null || request.slot < QUERY || request.slot >= player.inventory.mainInventory.length)
            return null;
        int tick = player.mcServer.getTickCounter();
        Integer previous = lastRequest.get(player);
        if (previous != null && tick - previous >= 0 && tick - previous < 4) {
            return new MessageMaterialStock(request.slot == QUERY ? request.tokenOrAmount : BUSY, request.keys, null);
        }
        lastRequest.put(player, tick);
        MaterialSource source = null;
        if (Mods.AE2 && ConfigurationHandler.allowAE2
            && ConfigurationHandler.printerEnabled
            && player.isEntityAlive()
            && !player.isPlayerSleeping()
            && !player.capabilities.isCreativeMode
            && player.openContainer == player.inventoryContainer) {
            source = WirelessStock.open(player);
        }
        if (request.slot == QUERY) return new MessageMaterialStock(request.tokenOrAmount, request.keys, source);
        if (source != null) source.supply(player, request.keys[0], request.slot, request.tokenOrAmount);
        // Ordered after the slot update, including when no stock was available.
        return new MessageMaterialStock(COMPLETE, request.keys, null);
    }
}
