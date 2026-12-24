package com.sablednah.crawlspace.fabric;

import com.sablednah.crawlspace.CrawlSpace;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * NeoForge's {@code getPersistentData()}: a tag of ours, saved with a mob or a spawner. A Fabric data attachment,
 * kept on the server and never sent to a client.
 */
public final class Persist {

    private static final AttachmentType<CompoundTag> DATA = AttachmentRegistry.createPersistent(
            ResourceLocation.fromNamespaceAndPath(CrawlSpace.MODID, "data"), CompoundTag.CODEC);

    private Persist() {
    }

    /** Registers the attachment; must run before a world loads, or what was saved is dropped. */
    static void init() {
    }

    /** The live tag: write to it directly. A block entity still needs its {@code setChanged()}. */
    public static CompoundTag of(AttachmentTarget holder) {
        return holder.getAttachedOrCreate(DATA, CompoundTag::new);
    }
}
