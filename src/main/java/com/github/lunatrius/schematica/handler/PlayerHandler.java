package com.github.lunatrius.schematica.handler;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.lunatrius.schematica.network.PacketHandler;
import com.github.lunatrius.schematica.network.message.MessageCapabilities;
import com.github.lunatrius.schematica.reference.Reference;
import com.github.lunatrius.schematica.util.PlacementCube;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;

public class PlayerHandler {

    public static final PlayerHandler INSTANCE = new PlayerHandler();

    private PlayerHandler() {}

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP player) {
            if (!player.mcServer.isDedicatedServer() && !PlacementCube.enabled(ConfigurationHandler.placementRadius))
                return;
            try {
                PacketHandler.INSTANCE.sendTo(
                    new MessageCapabilities(
                        ConfigurationHandler.printerEnabled,
                        ConfigurationHandler.saveEnabled,
                        ConfigurationHandler.loadEnabled).withPlacementLimits(
                            ConfigurationHandler.placementRadius,
                            ConfigurationHandler.placementsPerTick),
                    player);
            } catch (Exception ex) {
                Reference.logger.error("Failed to send capabilities!", ex);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP player) {
            DownloadHandler.INSTANCE.cancelDownload(player);
        }
    }
}
