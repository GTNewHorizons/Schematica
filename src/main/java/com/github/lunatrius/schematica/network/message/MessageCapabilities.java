package com.github.lunatrius.schematica.network.message;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.printer.SchematicPrinter;
import com.github.lunatrius.schematica.handler.DownloadHandler;
import com.github.lunatrius.schematica.proxy.ClientProxy;
import com.github.lunatrius.schematica.reference.Reference;
import com.github.lunatrius.schematica.util.PlacementCube;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class MessageCapabilities implements IMessage, IMessageHandler<MessageCapabilities, IMessage> {

    public boolean isPrinterEnabled;
    public boolean isSaveEnabled;
    public boolean isLoadEnabled;
    private int downloadProtocolVersion;
    // Optional tagged byte pairs follow the legacy flags and download version.
    private static final int PLACEMENT_WITH_ACK = 0xC2;
    private int placementRadius = PlacementCube.DEFAULT_RADIUS;

    public int placementRadius() {
        return isPrinterEnabled && PlacementCube.enabled(placementRadius) ? placementRadius
            : PlacementCube.DEFAULT_RADIUS;
    }

    public MessageCapabilities withPlacementRadius(int radius) {
        placementRadius = radius;
        return this;
    }

    public MessageCapabilities() {
        this(false, false, false);
    }

    public MessageCapabilities(boolean isPrinterEnabled, boolean isSaveEnabled, boolean isLoadEnabled) {
        this.isPrinterEnabled = isPrinterEnabled;
        this.isSaveEnabled = isSaveEnabled;
        this.isLoadEnabled = isLoadEnabled;
        this.downloadProtocolVersion = DownloadHandler.PROTOCOL_VERSION;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.isPrinterEnabled = buf.readBoolean();
        this.isSaveEnabled = buf.readBoolean();
        this.isLoadEnabled = buf.readBoolean();
        this.downloadProtocolVersion = buf.isReadable() ? buf.readUnsignedByte() : 0;
        placementRadius = PlacementCube.DEFAULT_RADIUS;
        while (buf.readableBytes() >= 2) {
            int tag = buf.readUnsignedByte();
            int value = buf.readUnsignedByte();
            if (tag == PLACEMENT_WITH_ACK) placementRadius = value;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(this.isPrinterEnabled);
        buf.writeBoolean(this.isSaveEnabled);
        buf.writeBoolean(this.isLoadEnabled);
        buf.writeByte(this.downloadProtocolVersion);
        if (PlacementCube.enabled(placementRadius())) {
            buf.writeByte(PLACEMENT_WITH_ACK);
            buf.writeByte(placementRadius);
        }
    }

    @Override
    public IMessage onMessage(MessageCapabilities message, MessageContext ctx) {
        if (ClientProxy.isPendingReset) {
            Schematica.proxy.resetSettings();
            ClientProxy.isPendingReset = false;
        }

        DownloadHandler.INSTANCE.serverProtocolVersion = message.downloadProtocolVersion;
        SchematicPrinter.INSTANCE.setEnabled(message.isPrinterEnabled);
        SchematicPrinter.INSTANCE.setPlacementRadius(message.placementRadius());
        Schematica.proxy.isSaveEnabled = message.isSaveEnabled;
        Schematica.proxy.isLoadEnabled = message.isLoadEnabled;

        Reference.logger.info(
            "Server capabilities{printer={}, save={}, load={}}",
            message.isPrinterEnabled,
            message.isSaveEnabled,
            message.isLoadEnabled);

        return null;
    }
}
