package com.github.lunatrius.schematica.nbt;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.Constants;

import codechicken.microblock.PostMicroblockClient;
import codechicken.microblock.TMicroOcclusionClient;
import codechicken.multipart.MultiPartRegistry;
import codechicken.multipart.MultipartGenerator;
import codechicken.multipart.MultipartHelper;
import codechicken.multipart.TMultiPart;
import codechicken.multipart.TileMultipart;

// Only loaded after ForgeMultipart.init() has verified FMP is present and supported.
final class ForgeMultipartCompat {

    private ForgeMultipartCompat() {}

    static TileEntity createPreviewTile(final NBTTagCompound tileEntityCompound) {
        final TileMultipart tile = MultipartHelper.createPreviewTileFromNBT(null, tileEntityCompound);
        return tile != null ? tile : createFallbackPreviewTile(tileEntityCompound);
    }

    // Factories without client preview support get their parts loaded through the regular NBT factory instead.
    private static TileMultipart createFallbackPreviewTile(final NBTTagCompound tileEntityCompound) {
        final NBTTagList partTags = tileEntityCompound.getTagList("parts", Constants.NBT.TAG_COMPOUND);
        final List<TMultiPart> parts = new ArrayList<>(partTags.tagCount());
        for (int i = 0; i < partTags.tagCount(); i++) {
            final NBTTagCompound partTag = partTags.getCompoundTagAt(i);
            final String partId = partTag.getString("id");
            final MultiPartRegistry.IPartFactory2 factory = MultiPartRegistry.getPartFactory(partId);
            if (factory == null) {
                return null;
            }

            TMultiPart part = factory.createPartForClientPreview(partId, partTag);
            if (part == null) {
                part = MultiPartRegistry.loadPart(partId, partTag);
            }
            if (part == null) {
                return null;
            }
            part.load(partTag);
            parts.add(part);
        }
        if (parts.isEmpty()) {
            return null;
        }

        final TileMultipart tile = MultipartGenerator.generateCompositeTile(null, parts, true);
        tile.readFromNBT(tileEntityCompound);
        tile.loadPartList(parts);
        for (TMultiPart part : parts) {
            if (part instanceof TMicroOcclusionClient occlusion) {
                occlusion.recalcBounds();
            } else if (part instanceof PostMicroblockClient post) {
                post.recalcBounds();
            }
        }
        return tile;
    }

    static TileEntity createServerTile(final NBTTagCompound tileEntityCompound) {
        return TileMultipart.createFromNBT(tileEntityCompound);
    }
}
