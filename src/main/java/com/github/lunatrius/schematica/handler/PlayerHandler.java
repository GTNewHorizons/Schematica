package com.github.lunatrius.schematica.handler;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.lunatrius.schematica.network.PacketHandler;
import com.github.lunatrius.schematica.network.message.MessageCapabilities;
import com.github.lunatrius.schematica.reference.Mods;
import com.github.lunatrius.schematica.reference.Reference;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public class PlayerHandler {

    public static final PlayerHandler INSTANCE = new PlayerHandler();

    private PlayerHandler() {}

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP player) {
            boolean allowAE2 = ConfigurationHandler.allowAE2 && Mods.AE2;
            if (!player.mcServer.isDedicatedServer() && !allowAE2) return;
            try {
                PacketHandler.INSTANCE.sendTo(
                    new MessageCapabilities(
                        ConfigurationHandler.printerEnabled,
                        ConfigurationHandler.saveEnabled,
                        ConfigurationHandler.loadEnabled).withAE2(allowAE2),
                    player);
            } catch (Exception ex) {
                Reference.logger.error("Failed to send capabilities!", ex);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof EntityPlayerMP player
            && player.ticksExisted % 20 == 0) MaterialSource.deliverPending(player);
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP player) {
            DownloadHandler.INSTANCE.cancelDownload(player);
        }
    }
}
