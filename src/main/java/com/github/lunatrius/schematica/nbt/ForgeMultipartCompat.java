package com.github.lunatrius.schematica.nbt;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import codechicken.multipart.MultipartHelper;
import codechicken.multipart.TileMultipart;

// Only loaded after ForgeMultipart.init() has verified FMP is present and supported.
final class ForgeMultipartCompat {

    private ForgeMultipartCompat() {}

    static TileEntity createPreviewTile(final NBTTagCompound tileEntityCompound) {
        return MultipartHelper.createPreviewTileFromNBT(null, tileEntityCompound);
    }

    static TileEntity createServerTile(final NBTTagCompound tileEntityCompound) {
        return TileMultipart.createFromNBT(tileEntityCompound);
    }
}
