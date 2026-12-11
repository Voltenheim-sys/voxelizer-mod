package com.voxelizer.registry;

import com.voxelizer.VoxelizerMod;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, VoxelizerMod.MODID);

    /**
     * Voxel placement size per player (1, 2, 4 or 8). Kept on the player rather than the voxel
     * stack so voxels of one material keep stacking. Not saved: both sides start at 1 after
     * joining and change together, since the cycle runs on client and server alike.
     */
    public static final Supplier<AttachmentType<Integer>> PLACE_SIZE =
            ATTACHMENTS.register("place_size", () -> AttachmentType.builder(() -> 1).build());

    /** Voxel placement shape per player, a {@link com.voxelizer.block.ToolShape} ordinal. Same rules as PLACE_SIZE. */
    public static final Supplier<AttachmentType<Integer>> PLACE_SHAPE =
            ATTACHMENTS.register("place_shape", () -> AttachmentType.builder(() -> 0).build());

    private ModAttachments() {}
}
