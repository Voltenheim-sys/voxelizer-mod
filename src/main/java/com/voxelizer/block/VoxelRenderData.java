package com.voxelizer.block;

import com.voxelizer.storage.VoxelStorage;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/**
 * An immutable snapshot of a space's voxels, handed to the client model through NeoForge
 * model data. Chunk meshing runs on worker threads, so the model must never read the live
 * block entity; it reads this copy instead. The client mesher caches its result in
 * {@link #meshCache}.
 */
public final class VoxelRenderData {
    public static final ModelProperty<VoxelRenderData> PROPERTY = new ModelProperty<>();

    private final VoxelStorage storage;
    /** Client-side mesh cache, typed as Object so this class stays safe on dedicated servers. */
    public volatile Object meshCache;

    public VoxelRenderData(VoxelStorage live) {
        this.storage = live.copy();
    }

    /** Do not modify. */
    public VoxelStorage storage() {
        return storage;
    }
}
