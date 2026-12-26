package com.github.lunatrius.schematica.network.message;

import net.minecraft.client.Minecraft;

import com.github.lunatrius.schematica.client.gui.control.GuiSchematicMaterials;
import com.github.lunatrius.schematica.client.printer.SchematicPrinter;
import com.github.lunatrius.schematica.handler.MaterialSource;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class MessageMaterialStock implements IMessage, IMessageHandler<MessageMaterialStock, IMessage> {

    private int token;
    private int[] counts;

    public MessageMaterialStock() {}

    public MessageMaterialStock(int token, int[] keys, MaterialSource source) {
        this.token = token;
        counts = new int[source == null ? 0 : keys.length];
        for (int i = 0; i < counts.length; i++) counts[i] = source.available(keys[i]);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() < 5) return;
        token = buf.readInt();
        int size = buf.readUnsignedByte();
        if (size > MessageMaterialRequest.MAX_ROWS || buf.readableBytes() < 4 * size) size = 0;
        counts = new int[size];
        for (int i = 0; i < size; i++) counts[i] = Math.max(0, buf.readInt());
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(token)
            .writeByte(counts.length);
        for (int count : counts) buf.writeInt(count);
    }

    @Override
    public IMessage onMessage(MessageMaterialStock reply, MessageContext ctx) {
        if (reply.counts == null) return null;
        if (reply.token < 0) {
            SchematicPrinter.INSTANCE.materialRequestComplete(reply.token == MessageMaterialRequest.BUSY);
        } else if (Minecraft.getMinecraft().currentScreen instanceof GuiSchematicMaterials screen) {
            screen.acceptStock(reply.token, reply.counts);
        }
        return null;
    }
}
