package com.voxelizer.client;

import com.voxelizer.block.VoxelRenderData;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

/**
 * The voxel_space block model. Draws the voxels from the block entity's snapshot as part of the
 * normal chunk mesh, so Sodium, Iris shaders and Sable sub-levels treat it like any block.
 * Falls back to the placeholder model when no snapshot is available yet.
 */
public final class VoxelSpaceModel implements IDynamicBakedModel {
    private final BakedModel fallback;

    public VoxelSpaceModel(BakedModel fallback) {
        this.fallback = fallback;
    }

    @Nullable
    private static VoxelMesher.Mesh mesh(ModelData data) {
        VoxelRenderData rd = data.get(VoxelRenderData.PROPERTY);
        return rd == null ? null : VoxelMesher.get(rd);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                                    ModelData data, @Nullable RenderType renderType) {
        VoxelMesher.Mesh mesh = mesh(data);
        if (mesh == null) return fallback.getQuads(state, side, rand, data, renderType);
        return mesh.get(renderType, side);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        VoxelMesher.Mesh mesh = mesh(data);
        return mesh == null ? fallback.getRenderTypes(state, rand, data) : mesh.renderTypes;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        VoxelMesher.Mesh mesh = mesh(data);
        return mesh == null || mesh.dominant == null ? fallback.getParticleIcon() : mesh.dominant.particle;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }

    @Override
    public boolean isGui3d() {
        return false;
    }

    @Override
    public boolean usesBlockLight() {
        return true;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @SuppressWarnings("deprecation")
    @Override
    public TextureAtlasSprite getParticleIcon() {
        return fallback.getParticleIcon();
    }

    @Override
    public ItemTransforms getTransforms() {
        return fallback.getTransforms();
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}
