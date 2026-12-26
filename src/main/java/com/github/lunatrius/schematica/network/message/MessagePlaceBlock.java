package com.github.lunatrius.schematica.network.message;

import java.io.IOException;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.lunatrius.schematica.handler.ConfigurationHandler;
import com.github.lunatrius.schematica.reference.Constants;
import com.github.lunatrius.schematica.util.PlacementCube;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** An ordinary block click beyond normal reach. Vanilla handles it once the server's own limits allow it. */
public class MessagePlaceBlock implements IMessage, IMessageHandler<MessagePlaceBlock, IMessage> {

    private static final Map<EntityPlayer, int[]> attempts = new WeakHashMap<>();
    private int dimension;
    private C08PacketPlayerBlockPlacement click;

    public MessagePlaceBlock() {}

    public MessagePlaceBlock(int dimension, C08PacketPlayerBlockPlacement click) {
        this.dimension = dimension;
        this.click = click;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        dimension = buf.readInt();
        click = new C08PacketPlayerBlockPlacement();
        try {
            click.readPacketData(new PacketBuffer(buf));
        } catch (IOException e) {
            throw new IllegalArgumentException("Malformed placement request", e);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimension);
        try {
            click.writePacketData(new PacketBuffer(buf));
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not write placement request", e);
        }
    }

    @Override
    public IMessage onMessage(MessagePlaceBlock message, MessageContext ctx) {
        // In 1.7.10 non-priority FML packets run in the server tick, in order with C09, look and sneak changes.
        message.handle(ctx.getServerHandler().playerEntity);
        // Ordered after the block and slot updates, even on rejection.
        return new MessagePlacementComplete();
    }

    private void handle(EntityPlayerMP player) {
        // Other sides mean "use the held item in the air".
        if (player.dimension != dimension || click.func_149568_f() > 5) return;
        final boolean allowed = takeBudget(player, player.mcServer.getTickCounter()) && canPlace(player);
        final ItemInWorldManager manager = player.theItemInWorldManager;
        final double reach = manager.getBlockReachDistance();
        // canPlace checked the distance. With no reach, vanilla only sends the client its corrections.
        manager.setBlockReachDistance(allowed ? 2 * PlacementCube.MAX_RADIUS : -1);
        try {
            player.playerNetServerHandler.processPlayerBlockPlacement(click);
        } finally {
            manager.setBlockReachDistance(reach);
        }
        // Vanilla stays silent when nothing was consumed, but the client already predicted that it was.
        // Creative predicts no change, and this could overwrite a stack it has since put in the same slot.
        final ItemStack held = player.inventory.getCurrentItem();
        if (!player.capabilities.isCreativeMode && ItemStack.areItemStacksEqual(held, click.func_149574_g())) {
            player.playerNetServerHandler.sendPacket(
                new S2FPacketSetSlot(0, Constants.Inventory.SlotOffset.HOTBAR + player.inventory.currentItem, held));
        }
    }

    static boolean takeBudget(EntityPlayer player, int tick) {
        final int[] used = attempts.computeIfAbsent(player, key -> new int[2]);
        if (used[0] != tick) {
            used[0] = tick;
            used[1] = 0;
        }
        return used[1]++ < ConfigurationHandler.placementsPerTick;
    }

    boolean canPlace(EntityPlayer player) {
        final int radius = ConfigurationHandler.placementRadius;
        final ItemStack held = player.getHeldItem(), sent = click.func_149574_g();
        // Damageable items are tools. The printer only uses those within normal reach.
        if (!ConfigurationHandler.printerEnabled || !PlacementCube.enabled(radius)
            || held == null
            || sent == null
            || !held.isItemEqual(sent)
            || held.isItemStackDamageable()) return false;

        final World world = player.worldObj;
        final int x = click.func_149576_c(), y = click.func_149571_d(), z = click.func_149570_e();
        if (!canBuild(player, radius, x, y, z)) return false;
        if (world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) return true;
        // Never open or use a distant block.
        if (!player.isSneaking() || held.getItem()
            .doesSneakBypassUse(world, x, y, z, player)) return false;
        final ForgeDirection face = ForgeDirection.getOrientation(click.func_149568_f());
        return canBuild(player, radius, x + face.offsetX, y + face.offsetY, z + face.offsetZ);
    }

    private static boolean canBuild(EntityPlayer player, int radius, int x, int y, int z) {
        // Includes vanilla spawn protection.
        return PlacementCube.contains(player, radius, x, y, z) && player.worldObj.canMineBlock(player, x, y, z);
    }
}
