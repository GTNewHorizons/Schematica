package com.github.lunatrius.schematica.network.message;

import com.github.lunatrius.schematica.client.printer.SchematicPrinter;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** One request in flight per connection. This reply follows vanilla slot updates even on rejection. */
public class MessagePlacementComplete implements IMessage, IMessageHandler<MessagePlacementComplete, IMessage> {

    @Override
    public void fromBytes(ByteBuf buf) {}

    @Override
    public void toBytes(ByteBuf buf) {}

    @Override
    public IMessage onMessage(MessagePlacementComplete message, MessageContext ctx) {
        SchematicPrinter.INSTANCE.placementComplete();
        return null;
    }
}
