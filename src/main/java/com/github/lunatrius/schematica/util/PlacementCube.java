package com.github.lunatrius.schematica.util;

import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBookshelf;
import net.minecraft.block.BlockCarpet;
import net.minecraft.block.BlockClay;
import net.minecraft.block.BlockColored;
import net.minecraft.block.BlockCompressed;
import net.minecraft.block.BlockDirt;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockGlowstone;
import net.minecraft.block.BlockHardenedClay;
import net.minecraft.block.BlockHay;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockNetherrack;
import net.minecraft.block.BlockNewLog;
import net.minecraft.block.BlockObsidian;
import net.minecraft.block.BlockOldLog;
import net.minecraft.block.BlockOre;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockQuartz;
import net.minecraft.block.BlockSandStone;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.BlockStainedGlassPane;
import net.minecraft.block.BlockStone;
import net.minecraft.block.BlockStoneBrick;
import net.minecraft.block.BlockWall;
import net.minecraft.block.BlockWood;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBlockWithMetadata;
import net.minecraft.item.ItemCloth;
import net.minecraft.item.ItemColored;
import net.minecraft.item.ItemMultiTexture;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fluids.IFluidBlock;

import com.github.lunatrius.core.util.vector.Vector3i;
import com.google.common.collect.ImmutableSet;

/** Shared geometry and ItemBlock rules. The server always uses its own radius and world. */
public final class PlacementCube {

    public static final int DEFAULT_RADIUS = 3;
    public static final int MAX_RADIUS = 16;

    // ItemBlock delegates to block callbacks, some of which mutate other cells before Forge can cancel
    // placement (e.g. double chests and pumpkin golems). Only allow known single-cell implementations.
    private static final Set<Class<?>> SINGLE_CELL = ImmutableSet.<Class<?>>of(
        Block.class,
        BlockBookshelf.class,
        BlockCarpet.class,
        BlockClay.class,
        BlockColored.class,
        BlockCompressed.class,
        BlockDirt.class,
        BlockFence.class,
        BlockGlass.class,
        BlockGlowstone.class,
        BlockHardenedClay.class,
        BlockHay.class,
        BlockNetherrack.class,
        BlockNewLog.class,
        BlockObsidian.class,
        BlockOldLog.class,
        BlockOre.class,
        BlockPane.class,
        BlockQuartz.class,
        BlockSandStone.class,
        BlockStainedGlass.class,
        BlockStainedGlassPane.class,
        BlockStone.class,
        BlockStoneBrick.class,
        BlockWall.class,
        BlockWood.class);

    private PlacementCube() {}

    public static boolean enabled(int radius) {
        return radius > DEFAULT_RADIUS && radius <= MAX_RADIUS;
    }

    public static boolean inLegacyScan(Vector3i center, int x, int y, int z) {
        return Math.abs(center.x - x) <= DEFAULT_RADIUS && Math.abs(center.y - y) <= DEFAULT_RADIUS
            && Math.abs(center.z - z) <= DEFAULT_RADIUS;
    }

    public static boolean contains(EntityPlayer player, int radius, int x, int y, int z) {
        return Math.abs(Math.floor(player.posX) - x) <= radius
            && Math.abs(Math.floor(player.boundingBox.minY) - y) <= radius
            && Math.abs(Math.floor(player.posZ) - z) <= radius;
    }

    // C08 checks the clicked block, not the destination. Even a legacy corner can have a distant support.
    public static boolean beyondNormalReach(EntityPlayer player, int x, int y, int z) {
        double dx = x + 0.5 - player.posX;
        double dy = y + 0.5 - player.boundingBox.minY;
        double dz = z + 0.5 - player.posZ;
        return dx * dx + dy * dy + dz * dz >= 6 * 6;
    }

    // Only classes inheriting ItemBlock's standard use/offset logic. Never dispatch tools or custom item actions.
    public static boolean supported(ItemStack stack) {
        Class<?> type = stack.getItem()
            .getClass();
        if (type != ItemBlock.class && type != ItemMultiTexture.class
            && type != ItemBlockWithMetadata.class
            && type != ItemCloth.class
            && type != ItemColored.class) return false;
        return supported(((ItemBlock) stack.getItem()).field_150939_a);
    }

    public static boolean supported(Block block) {
        return SINGLE_CELL.contains(block.getClass());
    }

    // A picked item may place a different block (farmland -> dirt), or orient itself by the face.
    // For the vetted blocks only the side and item metadata affect the result, not the hit coordinates.
    public static boolean matchesPlacement(World world, int x, int y, int z, ItemStack stack, Block target,
        int metadata, int side) {
        if (!(stack.getItem() instanceof ItemBlock item) || item.field_150939_a != target) return false;
        int damage = item.getMetadata(stack.getItemDamage());
        return target.onBlockPlaced(world, x, y, z, side, 0.5F, 0.5F, 0.5F, damage) == metadata;
    }

    public static boolean validSupport(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        return !block.isAir(world, x, y, z) && !block.isReplaceable(world, x, y, z)
            && block != Blocks.vine
            && block != Blocks.tallgrass
            && block != Blocks.deadbush
            && block != Blocks.snow_layer
            && !(block instanceof IFluidBlock)
            && !(block instanceof BlockLiquid);
    }
}
